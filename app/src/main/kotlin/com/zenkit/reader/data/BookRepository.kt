package com.zenkit.reader.data

import com.zenkit.reader.domain.Book
import com.zenkit.reader.domain.Bookmark
import com.zenkit.reader.domain.Chapter
import com.zenkit.reader.domain.Locator
import com.zenkit.reader.domain.ReadingProgress
import com.zenkit.reader.domain.ShelfBook
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** 书架、章节索引、阅读进度与书签的统一数据入口（实现可有 Room / 内存两种）。 */
interface BookRepository {
    fun observeShelf(): Flow<List<ShelfBook>>

    fun observeProgress(bookId: Long): Flow<ReadingProgress?>

    fun observeBookmarks(bookId: Long): Flow<List<Bookmark>>

    suspend fun getBook(bookId: Long): Book?

    suspend fun findOnlineBook(sourceId: Long, bookUrl: String): Book?

    suspend fun getChapters(bookId: Long): List<Chapter>

    suspend fun getChapter(bookId: Long, chapterIndex: Int): Chapter?

    suspend fun saveImportedBook(book: Book, chapters: List<Chapter>): Long

    suspend fun saveProgress(bookId: Long, locator: Locator, percent: Float, now: Long)

    suspend fun deleteBook(bookId: Long)

    suspend fun addBookmark(bookId: Long, locator: Locator, now: Long): Bookmark

    suspend fun updateBookmarkNote(bookmarkId: Long, note: String)

    suspend fun deleteBookmark(bookmarkId: Long)
}

class RoomBookRepository(
    private val bookDao: BookDao,
    private val chapterDao: ChapterDao,
    private val progressDao: ProgressDao,
    private val bookmarkDao: BookmarkDao,
    private val groupDao: GroupDao,
    private val onlineChapterDao: OnlineChapterDao,
    private val fileStore: BookFileStore,
    private val transaction: suspend (suspend () -> Unit) -> Unit,
) : BookRepository {
    override fun observeShelf(): Flow<List<ShelfBook>> = combine(
        bookDao.observeBooks(),
        progressDao.observeAll(),
    ) { books, progress ->
        val byBook = progress.associateBy { it.bookId }
        books.map { entity -> ShelfBook(entity.toDomain(), byBook[entity.id]?.toDomain()) }
    }

    override fun observeProgress(bookId: Long): Flow<ReadingProgress?> =
        progressDao.observeProgress(bookId).map { it?.toDomain() }

    override fun observeBookmarks(bookId: Long): Flow<List<Bookmark>> =
        bookmarkDao.observeBookmarks(bookId).map { list -> list.map { it.toDomain() } }

    override suspend fun getBook(bookId: Long): Book? = bookDao.getBook(bookId)?.toDomain()

    override suspend fun findOnlineBook(sourceId: Long, bookUrl: String): Book? =
        bookDao.findOnlineBook(sourceId, bookUrl)?.toDomain()

    override suspend fun getChapters(bookId: Long): List<Chapter> =
        chapterDao.getChapters(bookId).map { it.toDomain() }

    override suspend fun getChapter(bookId: Long, chapterIndex: Int): Chapter? =
        chapterDao.getChapter(bookId, chapterIndex)?.toDomain()

    override suspend fun saveImportedBook(book: Book, chapters: List<Chapter>): Long {
        var bookId = 0L
        transaction {
            bookId = bookDao.insert(book.copy(id = 0).toEntity())
            chapterDao.insertAll(chapters.map { it.toEntity(bookId) })
        }
        return bookId
    }

    override suspend fun saveProgress(bookId: Long, locator: Locator, percent: Float, now: Long) {
        transaction {
            progressDao.upsert(
                ReadingProgress(
                    bookId = bookId,
                    locator = locator,
                    percent = percent.coerceIn(0f, 1f),
                    updatedAt = now,
                ).toEntity(),
            )
            bookDao.updateLastReadAt(bookId, now)
        }
    }

    override suspend fun deleteBook(bookId: Long) {
        val path = bookDao.getBook(bookId)?.filePath
        transaction {
            groupDao.deleteLinksForBook(bookId)
            bookmarkDao.deleteForBook(bookId)
            progressDao.deleteForBook(bookId)
            onlineChapterDao.deleteForBook(bookId)
            chapterDao.deleteForBook(bookId)
            bookDao.delete(bookId)
        }
        if (path != null) fileStore.delete(path)
    }

    override suspend fun addBookmark(bookId: Long, locator: Locator, now: Long): Bookmark {
        val entity = BookmarkEntity(
            bookId = bookId,
            chapterIndex = locator.chapterIndex,
            charOffset = locator.charOffset,
            excerpt = locator.excerpt,
            createdAt = now,
        )
        val id = bookmarkDao.insert(entity)
        return entity.copy(id = id).toDomain()
    }

    override suspend fun updateBookmarkNote(bookmarkId: Long, note: String) {
        bookmarkDao.updateNote(bookmarkId, note)
    }

    override suspend fun deleteBookmark(bookmarkId: Long) {
        bookmarkDao.delete(bookmarkId)
    }
}
