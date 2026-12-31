package com.zenkit.reader.data

import com.zenkit.reader.domain.Book
import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.Chapter
import com.zenkit.reader.domain.online.CacheResult
import com.zenkit.reader.domain.online.OnlineSearchItem
import com.zenkit.reader.domain.online.OnlineSearchOutcome
import com.zenkit.reader.domain.online.OnlineSourceError
import com.zenkit.reader.domain.online.SourceEngine
import com.zenkit.reader.domain.online.SourceException

sealed interface OnlineAddOutcome {
    data class Success(val bookId: Long, val chapterCount: Int) : OnlineAddOutcome

    data class Failure(val message: String) : OnlineAddOutcome
}

/**
 * 在线书源业务：聚合启用的书源搜索、加入书架（拉取详情与目录）、按需加载并缓存章节、整本缓存与离线读取。
 */
class OnlineLibraryService(
    private val bookRepository: BookRepository,
    private val sourceRepository: SourceRepository,
    private val chapterDao: ChapterDao,
    private val onlineChapterDao: OnlineChapterDao,
    private val engine: SourceEngine,
    private val now: () -> Long = System::currentTimeMillis,
) {
    suspend fun search(keyword: String): OnlineSearchOutcome {
        val sources = sourceRepository.listSources().filter { it.enabled }
        if (sources.isEmpty()) {
            return OnlineSearchOutcome(
                errors = listOf(OnlineSourceError("书源", "没有启用的书源，请先在「书源管理」中导入并启用书源")),
            )
        }
        val items = ArrayList<OnlineSearchItem>()
        val errors = ArrayList<OnlineSourceError>()
        val seen = HashSet<String>()
        for (source in sources) {
            try {
                val found = engine.search(source, keyword.trim())
                for (item in found) {
                    if (seen.add("${item.sourceId}|${item.bookUrl}")) items.add(item)
                }
            } catch (e: Exception) {
                errors.add(OnlineSourceError(source.definition.name, e.message ?: "搜索失败，请稍后重试"))
            }
        }
        return OnlineSearchOutcome(items = items, errors = errors)
    }

    suspend fun addOnlineBook(item: OnlineSearchItem): OnlineAddOutcome {
        val source = sourceRepository.getSource(item.sourceId)
            ?: return OnlineAddOutcome.Failure("书源不存在或已删除，请重新搜索")
        if (bookRepository.findOnlineBook(source.id, item.bookUrl) != null) {
            return OnlineAddOutcome.Failure("这本书已在书架中")
        }
        val detail = runCatching { engine.fetchDetail(source, item.bookUrl) }.getOrNull()
        val title = detail?.title?.takeIf { it.isNotBlank() } ?: item.title
        val author = detail?.author?.takeIf { it.isNotBlank() } ?: item.author
        val chapters = try {
            engine.fetchChapters(source, item.bookUrl)
        } catch (e: Exception) {
            return OnlineAddOutcome.Failure("获取章节目录失败：${e.message ?: "请检查书源规则或网络"}")
        }
        if (chapters.isEmpty()) return OnlineAddOutcome.Failure("获取章节目录失败：目录为空")
        val timestamp = now()
        val book = Book(
            id = 0L,
            title = title,
            author = author,
            format = BookFormat.ONLINE,
            fileName = "",
            filePath = "",
            encoding = source.definition.name,
            charCount = 0L,
            chapterCount = chapters.size,
            importedAt = timestamp,
            lastReadAt = null,
            sourceId = source.id,
            bookUrl = item.bookUrl,
        )
        val domainChapters = chapters.mapIndexed { index, chapter ->
            Chapter(
                index = index,
                title = chapter.title,
                startOffset = 0L,
                endOffset = 0L,
                charCount = 0,
                source = chapter.url,
            )
        }
        val bookId = bookRepository.saveImportedBook(book, domainChapters)
        return OnlineAddOutcome.Success(bookId = bookId, chapterCount = chapters.size)
    }

    /** 读取缓存正文；没有缓存返回 null。 */
    suspend fun loadCachedText(bookId: Long, chapterIndex: Int): String? =
        onlineChapterDao.get(bookId, chapterIndex)?.text

    /**
     * 加载在线章节正文：本地缓存优先；未缓存时联网抓取并写入缓存、更新章节字符数。
     * 网络或规则失败统一抛 [SourceException]。
     */
    suspend fun loadChapterText(book: Book, chapter: Chapter): String {
        onlineChapterDao.get(book.id, chapter.index)?.let { return it.text }
        val sourceId = book.sourceId ?: throw SourceException("在线书籍缺少书源信息，请删除后重新添加")
        val source = sourceRepository.getSource(sourceId)
            ?: throw SourceException("书源不存在或已删除，无法加载在线章节")
        if (chapter.source.isBlank()) throw SourceException("在线章节地址缺失")
        val text = engine.fetchContent(source, chapter.source)
        onlineChapterDao.upsert(
            OnlineChapterEntity(
                bookId = book.id,
                chapterIndex = chapter.index,
                url = chapter.source,
                title = chapter.title,
                text = text,
                charCount = text.length,
                cachedAt = now(),
            ),
        )
        chapterDao.updateCharCount(book.id, chapter.index, text.length)
        return text
    }

    suspend fun cachedCount(bookId: Long): Int = onlineChapterDao.countForBook(bookId)

    /** 缓存整本：已缓存章节跳过，单章失败不中断其余章节，返回成功与失败明细。 */
    suspend fun cacheBook(
        bookId: Long,
        onProgress: suspend (cached: Int, total: Int) -> Unit = { _, _ -> },
    ): CacheResult {
        val book = bookRepository.getBook(bookId)
            ?: return CacheResult(total = 0, cached = 0, failures = listOf("书籍不存在或已删除"))
        if (book.format != BookFormat.ONLINE) {
            return CacheResult(total = 0, cached = 0, failures = listOf("仅在线书籍支持缓存"))
        }
        val chapters = bookRepository.getChapters(bookId)
        if (chapters.isEmpty()) return CacheResult(total = 0, cached = 0, failures = listOf("没有可缓存的章节"))
        val cachedIndexes = onlineChapterDao.getCachedIndexes(bookId).toMutableSet()
        var cached = chapters.count { it.index in cachedIndexes }
        val failures = ArrayList<String>()
        onProgress(cached, chapters.size)
        for (chapter in chapters) {
            if (chapter.index in cachedIndexes) continue
            try {
                loadChapterText(book, chapter)
                cachedIndexes.add(chapter.index)
                cached++
            } catch (e: Exception) {
                failures.add("第 ${chapter.index + 1} 章「${chapter.title}」：${e.message ?: "加载失败"}")
            }
            onProgress(cached, chapters.size)
        }
        return CacheResult(total = chapters.size, cached = cached, failures = failures)
    }
}
