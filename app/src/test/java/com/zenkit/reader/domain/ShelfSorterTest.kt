package com.zenkit.reader.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShelfSorterTest {
    private fun book(
        id: Long,
        title: String,
        author: String? = null,
        importedAt: Long = 0L,
        lastReadAt: Long? = null,
    ): ShelfBook {
        val entity = Book(
            id = id,
            title = title,
            author = author,
            format = BookFormat.TXT,
            fileName = "$title.txt",
            filePath = "$id.txt",
            encoding = "UTF-8",
            charCount = 100L,
            chapterCount = 1,
            importedAt = importedAt,
            lastReadAt = null,
        )
        val progress = lastReadAt?.let {
            ReadingProgress(bookId = id, locator = Locator(0, 0, ""), percent = 0.5f, updatedAt = it)
        }
        return ShelfBook(entity, progress)
    }

    @Test
    fun recentReadPutsUnreadLast() {
        val books = listOf(
            book(1, "甲", importedAt = 300L),
            book(2, "乙", importedAt = 100L, lastReadAt = 500L),
            book(3, "丙", importedAt = 200L, lastReadAt = 400L),
        )
        val sorted = ShelfSorter.sort(books, ShelfSort.RECENT_READ)
        assertEquals(listOf(2L, 3L, 1L), sorted.map { it.book.id })
    }

    @Test
    fun recentImportedSortsByImportTimeThenId() {
        val books = listOf(
            book(1, "甲", importedAt = 100L),
            book(2, "乙", importedAt = 300L),
            book(3, "丙", importedAt = 100L),
        )
        val sorted = ShelfSorter.sort(books, ShelfSort.RECENT_IMPORTED)
        assertEquals(listOf(2L, 3L, 1L), sorted.map { it.book.id })
    }

    @Test
    fun titleSortUsesChineseCollation() {
        val books = listOf(
            book(1, "雪中"),
            book(2, "阿Q"),
            book(3, "白鹿原"),
        )
        val sorted = ShelfSorter.sort(books, ShelfSort.TITLE)
        assertEquals(listOf("阿Q", "白鹿原", "雪中"), sorted.map { it.book.title })
    }

    @Test
    fun authorSortPutsMissingAuthorLast() {
        val books = listOf(
            book(1, "无作者", author = null),
            book(2, "乙书", author = "张三"),
            book(3, "甲书", author = "李四"),
            book(4, "丙书", author = "张三"),
        )
        val sorted = ShelfSorter.sort(books, ShelfSort.AUTHOR)
        assertEquals(listOf(3L, 4L, 2L, 1L), sorted.map { it.book.id })
    }

    @Test
    fun sortDoesNotMutateInputOrDropItems() {
        val books = listOf(book(1, "乙", importedAt = 1L), book(2, "甲", importedAt = 2L))
        val sorted = ShelfSorter.sort(books, ShelfSort.TITLE)
        assertEquals(listOf(1L, 2L), books.map { it.book.id })
        assertEquals(setOf(1L, 2L), sorted.map { it.book.id }.toSet())
        assertTrue(sorted.size == 2)
    }
}
