package com.zenkit.reader.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.zenkit.reader.domain.Book
import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.Bookmark
import com.zenkit.reader.domain.Chapter
import com.zenkit.reader.domain.Locator
import com.zenkit.reader.domain.ReadingProgress

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val author: String?,
    val format: String,
    val fileName: String,
    val filePath: String,
    val encoding: String,
    val charCount: Long,
    val chapterCount: Int,
    val importedAt: Long,
    val lastReadAt: Long?,
)

@Entity(tableName = "chapters", primaryKeys = ["bookId", "chapterIndex"])
data class ChapterEntity(
    val bookId: Long,
    val chapterIndex: Int,
    val title: String,
    val startOffset: Long,
    val endOffset: Long,
    val charCount: Int,
    /** EPUB 章节在压缩包内的条目路径；TXT 为空字符串。 */
    @ColumnInfo(defaultValue = "")
    val source: String = "",
)

@Entity(tableName = "reading_progress")
data class ReadingProgressEntity(
    @PrimaryKey val bookId: Long,
    val chapterIndex: Int,
    val charOffset: Int,
    val excerpt: String,
    val percent: Float,
    val updatedAt: Long,
)

@Entity(tableName = "bookmarks", indices = [Index("bookId")])
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val chapterIndex: Int,
    val charOffset: Int,
    val excerpt: String,
    val createdAt: Long,
)

fun BookEntity.toDomain(): Book = Book(
    id = id,
    title = title,
    author = author,
    format = runCatching { BookFormat.valueOf(format) }.getOrDefault(BookFormat.TXT),
    fileName = fileName,
    filePath = filePath,
    encoding = encoding,
    charCount = charCount,
    chapterCount = chapterCount,
    importedAt = importedAt,
    lastReadAt = lastReadAt,
)

fun Book.toEntity(): BookEntity = BookEntity(
    id = id,
    title = title,
    author = author,
    format = format.name,
    fileName = fileName,
    filePath = filePath,
    encoding = encoding,
    charCount = charCount,
    chapterCount = chapterCount,
    importedAt = importedAt,
    lastReadAt = lastReadAt,
)

fun ChapterEntity.toDomain(): Chapter = Chapter(
    index = chapterIndex,
    title = title,
    startOffset = startOffset,
    endOffset = endOffset,
    charCount = charCount,
    source = source,
)

fun Chapter.toEntity(bookId: Long): ChapterEntity = ChapterEntity(
    bookId = bookId,
    chapterIndex = index,
    title = title,
    startOffset = startOffset,
    endOffset = endOffset,
    charCount = charCount,
    source = source,
)

fun ReadingProgressEntity.toDomain(): ReadingProgress = ReadingProgress(
    bookId = bookId,
    locator = Locator(chapterIndex = chapterIndex, charOffset = charOffset, excerpt = excerpt),
    percent = percent,
    updatedAt = updatedAt,
)

fun ReadingProgress.toEntity(): ReadingProgressEntity = ReadingProgressEntity(
    bookId = bookId,
    chapterIndex = locator.chapterIndex,
    charOffset = locator.charOffset,
    excerpt = locator.excerpt,
    percent = percent,
    updatedAt = updatedAt,
)

fun BookmarkEntity.toDomain(): Bookmark = Bookmark(
    id = id,
    bookId = bookId,
    locator = Locator(chapterIndex = chapterIndex, charOffset = charOffset, excerpt = excerpt),
    createdAt = createdAt,
)

fun Bookmark.toEntity(): BookmarkEntity = BookmarkEntity(
    id = id,
    bookId = bookId,
    chapterIndex = locator.chapterIndex,
    charOffset = locator.charOffset,
    excerpt = locator.excerpt,
    createdAt = createdAt,
)
