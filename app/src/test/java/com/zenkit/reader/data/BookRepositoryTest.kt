package com.zenkit.reader.data

import com.zenkit.reader.domain.Locator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BookRepositoryTest {
    private lateinit var root: File
    private lateinit var fileStore: BookFileStore
    private lateinit var repository: RoomBookRepository

    @Before
    fun setUp() {
        root = Files.createTempDirectory("reader-repo-test").toFile()
        fileStore = BookFileStore(root)
        repository = fakeRepository(fileStore)
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun saveImportedBookAndReadItBack() = runTest {
        val bookId = repository.saveImportedBook(sampleBook(), sampleChapters())
        assertTrue(bookId > 0L)

        val shelf = repository.observeShelf().first()
        assertEquals(1, shelf.size)
        assertEquals(bookId, shelf[0].book.id)
        assertEquals("测试书", shelf[0].book.title)
        assertEquals("作者", shelf[0].book.author)
        assertNull(shelf[0].progress)
        assertEquals(0f, shelf[0].percent)
        assertNull(shelf[0].lastReadAt)
        assertEquals(0, shelf[0].chapterIndex)

        assertEquals(sampleChapters(), repository.getChapters(bookId))
        assertEquals("第二章", repository.getChapter(bookId, 1)?.title)
        assertEquals(60L, repository.getChapter(bookId, 1)?.startOffset)
        assertEquals(160L, repository.getChapter(bookId, 1)?.endOffset)
        assertNull(repository.getChapter(bookId, 9))
        assertEquals("测试书", repository.getBook(bookId)?.title)
        assertNull(repository.getBook(999L))
    }

    @Test
    fun saveProgressUpdatesShelfAndClampsPercent() = runTest {
        val bookId = repository.saveImportedBook(sampleBook(), sampleChapters())
        val locator = Locator(chapterIndex = 1, charOffset = 50, excerpt = "摘录")
        repository.saveProgress(bookId, locator, percent = 1.5f, now = 5_000L)

        val shelf = repository.observeShelf().first()
        assertEquals(1f, shelf[0].percent)
        assertEquals(5_000L, shelf[0].lastReadAt)
        assertEquals(1, shelf[0].chapterIndex)

        val progress = repository.observeProgress(bookId).first()
        assertNotNull(progress)
        assertEquals(locator, progress.locator)
        assertEquals(1f, progress.percent)
        assertEquals(5_000L, progress.updatedAt)
        assertEquals(5_000L, repository.getBook(bookId)?.lastReadAt)

        repository.saveProgress(bookId, Locator.START, percent = -0.5f, now = 6_000L)
        val updated = repository.observeProgress(bookId).first()
        assertEquals(0f, updated?.percent)
        assertEquals(6_000L, updated?.updatedAt)
        assertEquals(0, updated?.locator?.chapterIndex)
    }

    @Test
    fun deleteBookRemovesRowsAndFile() = runTest {
        val name = fileStore.allocateName()
        val file = fileStore.file(name)
        file.writeText("正文内容")
        assertTrue(file.exists())

        val bookId = repository.saveImportedBook(sampleBook(filePath = name), sampleChapters())
        repository.saveProgress(bookId, Locator(0, 10, "摘录"), 0.2f, 1_000L)
        repository.addBookmark(bookId, Locator(0, 10, "摘录"), 1_000L)

        repository.deleteBook(bookId)

        assertTrue(repository.observeShelf().first().isEmpty())
        assertNull(repository.getBook(bookId))
        assertTrue(repository.getChapters(bookId).isEmpty())
        assertNull(repository.observeProgress(bookId).first())
        assertTrue(repository.observeBookmarks(bookId).first().isEmpty())
        assertFalse(file.exists())
    }

    @Test
    fun deleteBookKeepsOtherBooks() = runTest {
        val first = repository.saveImportedBook(sampleBook(title = "第一本"), sampleChapters())
        val second = repository.saveImportedBook(sampleBook(title = "第二本"), sampleChapters())
        repository.deleteBook(first)
        val shelf = repository.observeShelf().first()
        assertEquals(listOf(second), shelf.map { it.book.id })
        assertEquals(2, repository.getChapters(second).size)
    }

    @Test
    fun bookmarksSortedAndDeleted() = runTest {
        val bookId = repository.saveImportedBook(sampleBook(), sampleChapters())
        val late = repository.addBookmark(bookId, Locator(1, 30, "第二章后部"), 100L)
        val early = repository.addBookmark(bookId, Locator(0, 10, "第一章中部"), 200L)
        val earliest = repository.addBookmark(bookId, Locator(0, 5, "第一章前部"), 300L)
        assertNotEquals(late.id, early.id)
        assertNotEquals(early.id, earliest.id)

        val list = repository.observeBookmarks(bookId).first()
        assertEquals(listOf(earliest.id, early.id, late.id), list.map { it.id })
        assertEquals("第一章前部", list[0].locator.excerpt)
        assertEquals(300L, list[0].createdAt)

        repository.deleteBookmark(early.id)
        val remaining = repository.observeBookmarks(bookId).first()
        assertEquals(listOf(earliest.id, late.id), remaining.map { it.id })
    }

    @Test
    fun bookmarkNoteCanBeUpdated() = runTest {
        val bookId = repository.saveImportedBook(sampleBook(), sampleChapters())
        val bookmark = repository.addBookmark(bookId, Locator(0, 10, "摘录"), 100L)
        assertEquals("", bookmark.note)

        repository.updateBookmarkNote(bookmark.id, "伏笔线索")
        val updated = repository.observeBookmarks(bookId).first().single()
        assertEquals("伏笔线索", updated.note)
        assertEquals(bookmark.locator, updated.locator)
    }

    @Test
    fun deleteBookClearsGroupMemberships() = runTest {
        val groupDao = FakeGroupDao()
        val groupRepo = RoomGroupRepository(groupDao, fakeTransaction())
        val bookRepo = fakeRepository(fileStore, groupDao = groupDao)
        val bookId = bookRepo.saveImportedBook(sampleBook(), sampleChapters())
        val group = (groupRepo.createGroup("已读", 10L) as GroupCreateOutcome.Created).group
        groupRepo.setBookGroup(bookId, group.id, true)
        assertEquals(setOf(group.id), groupRepo.observeMemberships().first()[bookId])

        bookRepo.deleteBook(bookId)
        assertTrue(groupRepo.observeMemberships().first().isEmpty())
        assertEquals(listOf(group.id), groupRepo.observeGroups().first().map { it.id })
    }
}
