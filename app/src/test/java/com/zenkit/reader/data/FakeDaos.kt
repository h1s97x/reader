package com.zenkit.reader.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** 内存版 DAO，用于在纯 JVM 单测中验证 RoomBookRepository 的组合逻辑（不依赖 Android / Room 运行时）。 */
internal class FakeBookDao : BookDao {
    private val state = MutableStateFlow<List<BookEntity>>(emptyList())
    private var nextId = 1L

    override fun observeBooks(): Flow<List<BookEntity>> = state

    override suspend fun getAllBooks(): List<BookEntity> = state.value.sortedBy { it.id }

    override suspend fun getBook(bookId: Long): BookEntity? = state.value.firstOrNull { it.id == bookId }

    override suspend fun findOnlineBook(sourceId: Long, bookUrl: String): BookEntity? =
        state.value.firstOrNull { it.sourceId == sourceId && it.bookUrl == bookUrl }

    override suspend fun insert(book: BookEntity): Long {
        val id = if (book.id == 0L) nextId++ else book.id
        state.value = state.value.filterNot { it.id == id } + book.copy(id = id)
        return id
    }

    override suspend fun updateLastReadAt(bookId: Long, lastReadAt: Long) {
        state.value = state.value.map { if (it.id == bookId) it.copy(lastReadAt = lastReadAt) else it }
    }

    override suspend fun delete(bookId: Long) {
        state.value = state.value.filterNot { it.id == bookId }
    }
}

internal class FakeChapterDao : ChapterDao {
    private val state = MutableStateFlow<List<ChapterEntity>>(emptyList())

    override suspend fun getChapters(bookId: Long): List<ChapterEntity> =
        state.value.filter { it.bookId == bookId }.sortedBy { it.chapterIndex }

    override suspend fun getChapter(bookId: Long, chapterIndex: Int): ChapterEntity? =
        state.value.firstOrNull { it.bookId == bookId && it.chapterIndex == chapterIndex }

    override suspend fun insertAll(chapters: List<ChapterEntity>) {
        val keys = chapters.map { it.bookId to it.chapterIndex }.toSet()
        state.value = state.value.filterNot { (it.bookId to it.chapterIndex) in keys } + chapters
    }

    override suspend fun updateCharCount(bookId: Long, chapterIndex: Int, charCount: Int) {
        state.value = state.value.map {
            if (it.bookId == bookId && it.chapterIndex == chapterIndex) it.copy(charCount = charCount) else it
        }
    }

    override suspend fun deleteForBook(bookId: Long) {
        state.value = state.value.filterNot { it.bookId == bookId }
    }
}

internal class FakeProgressDao : ProgressDao {
    private val state = MutableStateFlow<List<ReadingProgressEntity>>(emptyList())

    override fun observeAll(): Flow<List<ReadingProgressEntity>> = state

    override suspend fun getAll(): List<ReadingProgressEntity> = state.value.sortedBy { it.bookId }

    override fun observeProgress(bookId: Long): Flow<ReadingProgressEntity?> =
        state.map { list -> list.firstOrNull { it.bookId == bookId } }

    override suspend fun getProgress(bookId: Long): ReadingProgressEntity? =
        state.value.firstOrNull { it.bookId == bookId }

    override suspend fun upsert(progress: ReadingProgressEntity) {
        state.value = state.value.filterNot { it.bookId == progress.bookId } + progress
    }

    override suspend fun deleteForBook(bookId: Long) {
        state.value = state.value.filterNot { it.bookId == bookId }
    }
}

internal class FakeBookmarkDao : BookmarkDao {
    private val state = MutableStateFlow<List<BookmarkEntity>>(emptyList())
    private var nextId = 1L

    override fun observeBookmarks(bookId: Long): Flow<List<BookmarkEntity>> =
        state.map { list ->
            list.filter { it.bookId == bookId }
                .sortedWith(compareBy({ it.chapterIndex }, { it.charOffset }, { it.id }))
        }

    override suspend fun getAll(): List<BookmarkEntity> = state.value.sortedWith(
        compareBy({ it.bookId }, { it.chapterIndex }, { it.charOffset }, { it.id }),
    )

    override suspend fun insert(bookmark: BookmarkEntity): Long {
        val id = nextId++
        state.value = state.value + bookmark.copy(id = id)
        return id
    }

    override suspend fun updateNote(bookmarkId: Long, note: String) {
        state.value = state.value.map { if (it.id == bookmarkId) it.copy(note = note) else it }
    }

    override suspend fun delete(bookmarkId: Long) {
        state.value = state.value.filterNot { it.id == bookmarkId }
    }

    override suspend fun deleteForBook(bookId: Long) {
        state.value = state.value.filterNot { it.bookId == bookId }
    }
}

internal class FakeGroupDao : GroupDao {
    private val groups = MutableStateFlow<List<BookGroupEntity>>(emptyList())
    private val links = MutableStateFlow<List<BookGroupLinkEntity>>(emptyList())
    private var nextId = 1L

    override fun observeGroups(): Flow<List<BookGroupEntity>> =
        groups.map { list -> list.sortedWith(compareBy({ it.createdAt }, { it.id })) }

    override suspend fun getGroups(): List<BookGroupEntity> =
        groups.value.sortedWith(compareBy({ it.createdAt }, { it.id }))

    override fun observeLinks(): Flow<List<BookGroupLinkEntity>> = links

    override suspend fun getLinks(): List<BookGroupLinkEntity> = links.value

    override suspend fun findGroupByName(name: String): BookGroupEntity? =
        groups.value.firstOrNull { it.name == name }

    override suspend fun insertGroup(group: BookGroupEntity): Long {
        if (groups.value.any { it.name == group.name }) throw IllegalStateException("duplicate group name")
        val id = nextId++
        groups.value = groups.value + group.copy(id = id)
        return id
    }

    override suspend fun deleteGroup(groupId: Long) {
        groups.value = groups.value.filterNot { it.id == groupId }
    }

    override suspend fun insertLink(link: BookGroupLinkEntity) {
        if (link !in links.value) links.value = links.value + link
    }

    override suspend fun deleteLink(bookId: Long, groupId: Long) {
        links.value = links.value.filterNot { it.bookId == bookId && it.groupId == groupId }
    }

    override suspend fun deleteLinksForBook(bookId: Long) {
        links.value = links.value.filterNot { it.bookId == bookId }
    }

    override suspend fun deleteLinksForGroup(groupId: Long) {
        links.value = links.value.filterNot { it.groupId == groupId }
    }
}

internal class FakeFontDao : FontDao {
    private val state = MutableStateFlow<List<CustomFontEntity>>(emptyList())
    private var nextId = 1L

    override fun observeFonts(): Flow<List<CustomFontEntity>> =
        state.map { list -> list.sortedWith(compareBy({ it.importedAt }, { it.id })) }

    override suspend fun getFont(fontId: Long): CustomFontEntity? = state.value.firstOrNull { it.id == fontId }

    override suspend fun insert(font: CustomFontEntity): Long {
        val id = nextId++
        state.value = state.value + font.copy(id = id)
        return id
    }

    override suspend fun delete(fontId: Long) {
        state.value = state.value.filterNot { it.id == fontId }
    }
}

internal class FakeSourceDao : SourceDao {
    private val state = MutableStateFlow<List<BookSourceEntity>>(emptyList())
    private var nextId = 1L

    override fun observeSources(): Flow<List<BookSourceEntity>> = state

    override suspend fun getSources(): List<BookSourceEntity> =
        state.value.sortedWith(compareByDescending<BookSourceEntity> { it.builtInDemo }.thenBy { it.createdAt }.thenBy { it.id })

    override suspend fun getSource(sourceId: Long): BookSourceEntity? = state.value.firstOrNull { it.id == sourceId }

    override suspend fun getSourceByKey(sourceKey: String): BookSourceEntity? =
        state.value.firstOrNull { it.sourceKey == sourceKey }

    override suspend fun count(): Int = state.value.size

    override suspend fun insert(source: BookSourceEntity): Long {
        val id = if (source.id == 0L) nextId++ else source.id
        state.value = state.value + source.copy(id = id)
        return id
    }

    override suspend fun update(source: BookSourceEntity) {
        state.value = state.value.map { if (it.id == source.id) source else it }
    }

    override suspend fun delete(sourceId: Long) {
        state.value = state.value.filterNot { it.id == sourceId }
    }
}

internal class FakeOnlineChapterDao : OnlineChapterDao {
    private val state = MutableStateFlow<List<OnlineChapterEntity>>(emptyList())

    override suspend fun get(bookId: Long, chapterIndex: Int): OnlineChapterEntity? =
        state.value.firstOrNull { it.bookId == bookId && it.chapterIndex == chapterIndex }

    override suspend fun getForBook(bookId: Long): List<OnlineChapterEntity> =
        state.value.filter { it.bookId == bookId }.sortedBy { it.chapterIndex }

    override suspend fun getCachedIndexes(bookId: Long): List<Int> =
        state.value.filter { it.bookId == bookId }.map { it.chapterIndex }.sorted()

    override suspend fun countForBook(bookId: Long): Int = state.value.count { it.bookId == bookId }

    override suspend fun upsert(chapter: OnlineChapterEntity) {
        state.value = state.value.filterNot { it.bookId == chapter.bookId && it.chapterIndex == chapter.chapterIndex } +
            chapter
    }

    override suspend fun delete(bookId: Long, chapterIndex: Int) {
        state.value = state.value.filterNot { it.bookId == bookId && it.chapterIndex == chapterIndex }
    }

    override suspend fun deleteForBook(bookId: Long) {
        state.value = state.value.filterNot { it.bookId == bookId }
    }
}

internal fun fakeTransaction(): suspend (suspend () -> Unit) -> Unit = { block -> block() }

internal fun fakeRepository(
    fileStore: BookFileStore,
    bookDao: FakeBookDao = FakeBookDao(),
    chapterDao: FakeChapterDao = FakeChapterDao(),
    progressDao: FakeProgressDao = FakeProgressDao(),
    bookmarkDao: FakeBookmarkDao = FakeBookmarkDao(),
    groupDao: FakeGroupDao = FakeGroupDao(),
    onlineChapterDao: FakeOnlineChapterDao = FakeOnlineChapterDao(),
): RoomBookRepository = RoomBookRepository(
    bookDao = bookDao,
    chapterDao = chapterDao,
    progressDao = progressDao,
    bookmarkDao = bookmarkDao,
    groupDao = groupDao,
    onlineChapterDao = onlineChapterDao,
    fileStore = fileStore,
    transaction = fakeTransaction(),
)

internal fun sampleBook(
    title: String = "测试书",
    filePath: String = "test.txt",
    importedAt: Long = 1_000L,
): com.zenkit.reader.domain.Book = com.zenkit.reader.domain.Book(
    id = 0L,
    title = title,
    author = "作者",
    format = com.zenkit.reader.domain.BookFormat.TXT,
    fileName = "$title.txt",
    filePath = filePath,
    encoding = "UTF-8",
    charCount = 300L,
    chapterCount = 2,
    importedAt = importedAt,
    lastReadAt = null,
)

internal fun sampleChapters(): List<com.zenkit.reader.domain.Chapter> = listOf(
    com.zenkit.reader.domain.Chapter(index = 0, title = "第一章", startOffset = 0L, endOffset = 60L, charCount = 100),
    com.zenkit.reader.domain.Chapter(index = 1, title = "第二章", startOffset = 60L, endOffset = 160L, charCount = 200),
)
