package com.zenkit.reader.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books")
    fun observeBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books ORDER BY id ASC")
    suspend fun getAllBooks(): List<BookEntity>

    @Query("SELECT * FROM books WHERE id = :bookId")
    suspend fun getBook(bookId: Long): BookEntity?

    @Query("SELECT * FROM books WHERE sourceId = :sourceId AND bookUrl = :bookUrl LIMIT 1")
    suspend fun findOnlineBook(sourceId: Long, bookUrl: String): BookEntity?

    @Insert
    suspend fun insert(book: BookEntity): Long

    @Query("UPDATE books SET lastReadAt = :lastReadAt WHERE id = :bookId")
    suspend fun updateLastReadAt(bookId: Long, lastReadAt: Long)

    @Query("DELETE FROM books WHERE id = :bookId")
    suspend fun delete(bookId: Long)
}

@Dao
interface ChapterDao {
    @Query("SELECT * FROM chapters WHERE bookId = :bookId ORDER BY chapterIndex ASC")
    suspend fun getChapters(bookId: Long): List<ChapterEntity>

    @Query("SELECT * FROM chapters WHERE bookId = :bookId AND chapterIndex = :chapterIndex")
    suspend fun getChapter(bookId: Long, chapterIndex: Int): ChapterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(chapters: List<ChapterEntity>)

    @Query("UPDATE chapters SET charCount = :charCount WHERE bookId = :bookId AND chapterIndex = :chapterIndex")
    suspend fun updateCharCount(bookId: Long, chapterIndex: Int, charCount: Int)

    @Query("DELETE FROM chapters WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)
}

@Dao
interface ProgressDao {
    @Query("SELECT * FROM reading_progress")
    fun observeAll(): Flow<List<ReadingProgressEntity>>

    @Query("SELECT * FROM reading_progress ORDER BY bookId ASC")
    suspend fun getAll(): List<ReadingProgressEntity>

    @Query("SELECT * FROM reading_progress WHERE bookId = :bookId")
    fun observeProgress(bookId: Long): Flow<ReadingProgressEntity?>

    @Query("SELECT * FROM reading_progress WHERE bookId = :bookId")
    suspend fun getProgress(bookId: Long): ReadingProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: ReadingProgressEntity)

    @Query("DELETE FROM reading_progress WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY chapterIndex ASC, charOffset ASC, id ASC")
    fun observeBookmarks(bookId: Long): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks ORDER BY bookId ASC, chapterIndex ASC, charOffset ASC, id ASC")
    suspend fun getAll(): List<BookmarkEntity>

    @Insert
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Query("UPDATE bookmarks SET note = :note WHERE id = :bookmarkId")
    suspend fun updateNote(bookmarkId: Long, note: String)

    @Query("DELETE FROM bookmarks WHERE id = :bookmarkId")
    suspend fun delete(bookmarkId: Long)

    @Query("DELETE FROM bookmarks WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)
}

@Dao
interface GroupDao {
    @Query("SELECT * FROM book_groups ORDER BY createdAt ASC, id ASC")
    fun observeGroups(): Flow<List<BookGroupEntity>>

    @Query("SELECT * FROM book_groups ORDER BY createdAt ASC, id ASC")
    suspend fun getGroups(): List<BookGroupEntity>

    @Query("SELECT * FROM book_group_links")
    fun observeLinks(): Flow<List<BookGroupLinkEntity>>

    @Query("SELECT * FROM book_group_links")
    suspend fun getLinks(): List<BookGroupLinkEntity>

    @Query("SELECT * FROM book_groups WHERE name = :name LIMIT 1")
    suspend fun findGroupByName(name: String): BookGroupEntity?

    @Insert
    suspend fun insertGroup(group: BookGroupEntity): Long

    @Query("DELETE FROM book_groups WHERE id = :groupId")
    suspend fun deleteGroup(groupId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLink(link: BookGroupLinkEntity)

    @Query("DELETE FROM book_group_links WHERE bookId = :bookId AND groupId = :groupId")
    suspend fun deleteLink(bookId: Long, groupId: Long)

    @Query("DELETE FROM book_group_links WHERE bookId = :bookId")
    suspend fun deleteLinksForBook(bookId: Long)

    @Query("DELETE FROM book_group_links WHERE groupId = :groupId")
    suspend fun deleteLinksForGroup(groupId: Long)
}

@Dao
interface FontDao {
    @Query("SELECT * FROM custom_fonts ORDER BY importedAt ASC, id ASC")
    fun observeFonts(): Flow<List<CustomFontEntity>>

    @Query("SELECT * FROM custom_fonts WHERE id = :fontId")
    suspend fun getFont(fontId: Long): CustomFontEntity?

    @Insert
    suspend fun insert(font: CustomFontEntity): Long

    @Query("DELETE FROM custom_fonts WHERE id = :fontId")
    suspend fun delete(fontId: Long)
}

@Dao
interface SourceDao {
    @Query("SELECT * FROM book_sources ORDER BY builtInDemo DESC, createdAt ASC, id ASC")
    fun observeSources(): Flow<List<BookSourceEntity>>

    @Query("SELECT * FROM book_sources ORDER BY builtInDemo DESC, createdAt ASC, id ASC")
    suspend fun getSources(): List<BookSourceEntity>

    @Query("SELECT * FROM book_sources WHERE id = :sourceId")
    suspend fun getSource(sourceId: Long): BookSourceEntity?

    @Query("SELECT * FROM book_sources WHERE sourceKey = :sourceKey")
    suspend fun getSourceByKey(sourceKey: String): BookSourceEntity?

    @Query("SELECT COUNT(*) FROM book_sources")
    suspend fun count(): Int

    @Insert
    suspend fun insert(source: BookSourceEntity): Long

    @Update
    suspend fun update(source: BookSourceEntity)

    @Query("DELETE FROM book_sources WHERE id = :sourceId")
    suspend fun delete(sourceId: Long)
}

@Dao
interface OnlineChapterDao {
    @Query("SELECT * FROM online_chapters WHERE bookId = :bookId AND chapterIndex = :chapterIndex")
    suspend fun get(bookId: Long, chapterIndex: Int): OnlineChapterEntity?

    @Query("SELECT * FROM online_chapters WHERE bookId = :bookId ORDER BY chapterIndex ASC")
    suspend fun getForBook(bookId: Long): List<OnlineChapterEntity>

    @Query("SELECT chapterIndex FROM online_chapters WHERE bookId = :bookId")
    suspend fun getCachedIndexes(bookId: Long): List<Int>

    @Query("SELECT COUNT(*) FROM online_chapters WHERE bookId = :bookId")
    suspend fun countForBook(bookId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(chapter: OnlineChapterEntity)

    @Query("DELETE FROM online_chapters WHERE bookId = :bookId AND chapterIndex = :chapterIndex")
    suspend fun delete(bookId: Long, chapterIndex: Int)

    @Query("DELETE FROM online_chapters WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)
}
