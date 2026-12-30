package com.zenkit.reader.data

import com.zenkit.reader.domain.Book
import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.BookGroup
import com.zenkit.reader.domain.Bookmark
import com.zenkit.reader.domain.Chapter
import com.zenkit.reader.domain.CustomFont
import com.zenkit.reader.domain.Locator
import com.zenkit.reader.domain.ReadingProgress
import com.zenkit.reader.domain.font.FontFormat
import kotlin.test.Test
import kotlin.test.assertEquals

class EntityMappingTest {
    @Test
    fun bookRoundTrip() {
        val book = Book(
            id = 7L,
            title = "测试书",
            author = "作者",
            format = BookFormat.TXT,
            fileName = "测试书.txt",
            filePath = "uuid.txt",
            encoding = "GBK",
            charCount = 12_345L,
            chapterCount = 42,
            importedAt = 100L,
            lastReadAt = 200L,
        )
        assertEquals(book, book.toEntity().toDomain())
        assertEquals("TXT", book.toEntity().format)
    }

    @Test
    fun epubBookRoundTrip() {
        val book = Book(
            id = 8L,
            title = "EPUB 书",
            author = "作者乙",
            format = BookFormat.EPUB,
            fileName = "EPUB 书.epub",
            filePath = "uuid.epub",
            encoding = "EPUB 3",
            charCount = 300L,
            chapterCount = 2,
            importedAt = 110L,
            lastReadAt = null,
        )
        assertEquals(book, book.toEntity().toDomain())
        assertEquals("EPUB", book.toEntity().format)
    }

    @Test
    fun unknownFormatFallsBackToTxt() {
        val entity = BookEntity(
            id = 1L,
            title = "旧书",
            author = null,
            format = "PDF",
            fileName = "old.txt",
            filePath = "old.txt",
            encoding = "UTF-8",
            charCount = 0L,
            chapterCount = 0,
            importedAt = 1L,
            lastReadAt = null,
        )
        assertEquals(BookFormat.TXT, entity.toDomain().format)
    }

    @Test
    fun chapterRoundTripCarriesBookId() {
        val chapter = Chapter(index = 3, title = "第三章", startOffset = 100L, endOffset = 260L, charCount = 80)
        val entity = chapter.toEntity(bookId = 9L)
        assertEquals(9L, entity.bookId)
        assertEquals(3, entity.chapterIndex)
        assertEquals("", entity.source)
        assertEquals(chapter, entity.toDomain())
        assertEquals(160L, entity.toDomain().byteLength)
    }

    @Test
    fun chapterRoundTripCarriesEpubSource() {
        val chapter = Chapter(
            index = 0,
            title = "第一章",
            startOffset = 0L,
            endOffset = 0L,
            charCount = 50,
            source = "OEBPS/Text/chapter1.xhtml",
        )
        val entity = chapter.toEntity(bookId = 5L)
        assertEquals("OEBPS/Text/chapter1.xhtml", entity.source)
        assertEquals(chapter, entity.toDomain())
    }

    @Test
    fun readingProgressRoundTrip() {
        val progress = ReadingProgress(
            bookId = 4L,
            locator = Locator(chapterIndex = 2, charOffset = 15, excerpt = "摘录"),
            percent = 0.42f,
            updatedAt = 500L,
        )
        val entity = progress.toEntity()
        assertEquals(2, entity.chapterIndex)
        assertEquals(15, entity.charOffset)
        assertEquals("摘录", entity.excerpt)
        assertEquals(progress, entity.toDomain())
    }

    @Test
    fun bookmarkRoundTrip() {
        val bookmark = Bookmark(
            id = 11L,
            bookId = 4L,
            locator = Locator(chapterIndex = 1, charOffset = 9, excerpt = "书签摘录"),
            createdAt = 700L,
            note = "读到关键伏笔",
        )
        val entity = bookmark.toEntity()
        assertEquals("读到关键伏笔", entity.note)
        assertEquals(bookmark, entity.toDomain())
        assertEquals("", BookmarkEntity(bookId = 1L, chapterIndex = 0, charOffset = 0, excerpt = "", createdAt = 0L).note)
    }

    @Test
    fun groupAndFontRoundTrip() {
        val group = BookGroup(id = 3L, name = "玄幻", createdAt = 90L)
        assertEquals(group, BookGroupEntity(id = 3L, name = "玄幻", createdAt = 90L).toDomain())

        val font = CustomFont(
            id = 6L,
            name = "霞鹜文楷",
            fileName = "abc.otf",
            format = FontFormat.OTF,
            importedAt = 120L,
        )
        val entity = font.toEntity()
        assertEquals("OTF", entity.format)
        assertEquals(font, entity.toDomain())
        assertEquals(FontFormat.TTF, CustomFontEntity(id = 1L, name = "旧", fileName = "x.ttf", format = "WOFF", importedAt = 1L).toDomain().format)
    }
}
