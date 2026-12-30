package com.zenkit.reader.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShelfFilterTest {
    private fun shelf(id: Long, title: String, author: String? = null): ShelfBook = ShelfBook(
        book = Book(
            id = id,
            title = title,
            author = author,
            format = BookFormat.TXT,
            fileName = "$title.txt",
            filePath = "$id.txt",
            encoding = "UTF-8",
            charCount = 100L,
            chapterCount = 1,
            importedAt = id,
            lastReadAt = null,
        ),
        progress = null,
    )

    private val books = listOf(
        shelf(1, "斗破苍穹", "天蚕土豆"),
        shelf(2, "凡人修仙传", "忘语"),
        shelf(3, "The Three-Body Problem", "Cixin Liu"),
        shelf(4, "无名书"),
    )

    @Test
    fun emptyQueryAndNoGroupReturnsAllBooks() {
        assertEquals(books, ShelfFilter.filter(books, "  ", null, emptyMap()))
    }

    @Test
    fun matchesTitleAndAuthorCaseInsensitively() {
        assertEquals(listOf(1L), ShelfFilter.filter(books, "斗破", null, emptyMap()).map { it.book.id })
        assertEquals(listOf(2L), ShelfFilter.filter(books, "忘语", null, emptyMap()).map { it.book.id })
        assertEquals(listOf(3L), ShelfFilter.filter(books, "three-body", null, emptyMap()).map { it.book.id })
        assertEquals(listOf(3L), ShelfFilter.filter(books, "CIXIN", null, emptyMap()).map { it.book.id })
    }

    @Test
    fun multipleTokensMustAllMatch() {
        assertEquals(listOf(3L), ShelfFilter.filter(books, "three problem", null, emptyMap()).map { it.book.id })
        assertEquals(emptyList(), ShelfFilter.filter(books, "three 斗破", null, emptyMap()))
    }

    @Test
    fun filtersByGroupMembership() {
        val memberships = mapOf(1L to setOf(10L, 20L), 2L to setOf(20L), 3L to setOf(10L))
        assertEquals(listOf(1L, 3L), ShelfFilter.filter(books, "", 10L, memberships).map { it.book.id })
        assertEquals(listOf(1L, 2L), ShelfFilter.filter(books, "", 20L, memberships).map { it.book.id })
        assertEquals(emptyList(), ShelfFilter.filter(books, "", 30L, memberships))
    }

    @Test
    fun combinesQueryAndGroup() {
        val memberships = mapOf(3L to setOf(10L))
        assertEquals(listOf(3L), ShelfFilter.filter(books, "liu", 10L, memberships).map { it.book.id })
        assertEquals(emptyList(), ShelfFilter.filter(books, "斗破", 10L, memberships))
    }

    @Test
    fun groupNamesNormalizeAndValidate() {
        assertEquals("我的 分组", GroupNames.normalize("  我的   分组  "))
        assertEquals("分组名称不能为空", GroupNames.validate("   "))
        assertNull(GroupNames.validate("a".repeat(GroupNames.MAX_LENGTH)))
        assertEquals(
            "分组名称不能超过 ${GroupNames.MAX_LENGTH} 个字",
            GroupNames.validate("a".repeat(GroupNames.MAX_LENGTH + 1)),
        )
    }
}
