package com.zenkit.reader.data

import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.BookReaderOverrides
import com.zenkit.reader.domain.PageTurnAnimation
import com.zenkit.reader.domain.ReaderFontSize
import com.zenkit.reader.domain.ReaderSettings
import com.zenkit.reader.domain.ThemeMode
import com.zenkit.reader.domain.backup.BackupBook
import com.zenkit.reader.domain.backup.BackupBookmark
import com.zenkit.reader.domain.backup.BackupData
import com.zenkit.reader.domain.backup.BackupGroup
import com.zenkit.reader.domain.backup.BackupProgress
import com.zenkit.reader.domain.backup.BackupSource
import com.zenkit.reader.domain.backup.ReadingBackupCodec
import com.zenkit.reader.domain.online.DemoBookSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackupManagerTest {
    private class Env(
        val books: FakeBookDao = FakeBookDao(),
        val progress: FakeProgressDao = FakeProgressDao(),
        val bookmarks: FakeBookmarkDao = FakeBookmarkDao(),
        val groups: FakeGroupDao = FakeGroupDao(),
        val sources: FakeSourceDao = FakeSourceDao(),
        val prefs: FakePreferencesDataStore = FakePreferencesDataStore(),
    ) {
        val settings = SettingsStore(prefs)
        fun manager(
            transaction: suspend (suspend () -> Unit) -> Unit = fakeTransaction(),
        ) = RoomBackupManager(
            bookDao = books,
            progressDao = progress,
            bookmarkDao = bookmarks,
            groupDao = groups,
            sourceDao = sources,
            settingsStore = settings,
            transaction = transaction,
            now = { 9_000L },
        )
    }

    private fun bookEntity(id: Long, title: String): BookEntity = BookEntity(
        id = id,
        title = title,
        author = "作者",
        format = BookFormat.TXT.name,
        fileName = "$title.txt",
        filePath = "f$id.txt",
        encoding = "UTF-8",
        charCount = 300L,
        chapterCount = 2,
        importedAt = 10L,
        lastReadAt = null,
    )

    private fun backupBook(
        title: String,
        progress: BackupProgress? = BackupProgress(1, 20, "摘录", 50f, 333L),
        bookmarks: List<BackupBookmark> = listOf(BackupBookmark(0, 5, "书签", 444L, "备注")),
        groupNames: List<String> = listOf("已读"),
        overrides: BookReaderOverrides? = BookReaderOverrides.fromSettings(ReaderSettings())
            .copy(fontSize = ReaderFontSize.LARGE, brightness = 0.55f),
    ): BackupBook = BackupBook(
        title = title,
        author = "作者",
        format = BookFormat.TXT,
        fileName = "$title.txt",
        bookUrl = "",
        encoding = "UTF-8",
        charCount = 300L,
        chapterCount = 2,
        importedAt = 10L,
        lastReadAt = 777L,
        progress = progress,
        bookmarks = bookmarks,
        groupNames = groupNames,
        overrides = overrides,
    )

    @Test
    fun exportThenImportRestoresProgressBookmarksGroupsOverridesSettingsAndSources() = runTest {
        val src = Env()
        src.books.insert(bookEntity(1L, "甲书"))
        src.books.insert(bookEntity(2L, "乙书"))
        src.books.updateLastReadAt(1L, 777L)
        src.progress.upsert(ReadingProgressEntity(1L, 1, 42, "摘录", 55.5f, 321L))
        src.bookmarks.insert(BookmarkEntity(bookId = 1L, chapterIndex = 0, charOffset = 7, excerpt = "标记", createdAt = 111L, note = "书签备注"))
        src.groups.insertGroup(BookGroupEntity(name = "已读", createdAt = 50L))
        src.groups.insertLink(BookGroupLinkEntity(bookId = 1L, groupId = src.groups.getGroups().single().id))
        src.settings.save(ReaderSettings(fontSize = ReaderFontSize.LARGE, themeMode = ThemeMode.DARK, pageTurnAnimation = PageTurnAnimation.FADE, volumeKeyPaging = true))
        src.settings.saveBookOverrides(1L, BookReaderOverrides.fromSettings(ReaderSettings()).copy(fontSize = ReaderFontSize.SMALL))
        src.sources.insert(
            BookSourceEntity(
                sourceKey = DemoBookSource.SOURCE_KEY,
                name = "示例书源",
                description = "",
                baseUrl = "https://example.com",
                definitionJson = DemoBookSource.JSON,
                enabled = true,
                builtInDemo = true,
                createdAt = 1L,
                updatedAt = 2L,
            ),
        )

        val exported = src.manager().exportBackup()
        val decoded = assertIs<com.zenkit.reader.domain.backup.BackupDecodeOutcome.Success>(ReadingBackupCodec.decode(exported))
        assertEquals(2, decoded.data.books.size)
        assertEquals(listOf("已读"), decoded.data.books.first { it.title == "甲书" }.groupNames)
        assertEquals(ReaderFontSize.LARGE, decoded.data.settings.fontSize)

        // 目标设备：已有同两本书，但没有进度/书签/分组/按书设置/书源；设置也还是默认。
        val dst = Env()
        dst.books.insert(bookEntity(1L, "甲书"))
        dst.books.insert(bookEntity(2L, "乙书"))
        val outcome = assertIs<BackupImportOutcome.Success>(dst.manager().importBackup(exported))
        assertEquals(2, outcome.summary.booksMatched)
        assertEquals(0, outcome.summary.booksSkipped)
        assertEquals(1, outcome.summary.progressRestored)
        assertEquals(1, outcome.summary.bookmarksRestored)
        assertEquals(1, outcome.summary.groupsRestored)
        assertEquals(1, outcome.summary.sourcesRestored)
        assertEquals(0, outcome.summary.sourcesSkipped)
        assertTrue(outcome.summary.describe().contains("恢复完成：匹配 2 本书"))

        val restoredSettings = dst.settings.settings.first()
        assertEquals(ThemeMode.DARK, restoredSettings.themeMode)
        assertEquals(PageTurnAnimation.FADE, restoredSettings.pageTurnAnimation)
        assertTrue(restoredSettings.volumeKeyPaging)
        val progress = assertNotNull(dst.progress.getProgress(1L))
        assertEquals(42, progress.charOffset)
        assertEquals(55.5f, progress.percent)
        assertEquals(777L, dst.books.getBook(1L)?.lastReadAt)
        val bookmark = dst.bookmarks.getAll().single()
        assertEquals("书签备注", bookmark.note)
        val group = dst.groups.getGroups().single()
        assertEquals("已读", group.name)
        assertEquals(50L, group.createdAt)
        assertEquals(listOf(BookGroupLinkEntity(1L, group.id)), dst.groups.getLinks())
        assertEquals(ReaderFontSize.SMALL, dst.settings.readBookOverrides(1L)?.fontSize)
        assertEquals(DemoBookSource.SOURCE_KEY, dst.sources.getSources().single().sourceKey)

        // 重复导入：书源已存在被跳过，组不重复创建，书签先清后插不叠加。
        val again = assertIs<BackupImportOutcome.Success>(dst.manager().importBackup(exported))
        assertEquals(1, again.summary.sourcesSkipped)
        assertEquals(0, again.summary.sourcesRestored)
        assertEquals(0, again.summary.groupsRestored)
        assertEquals(1, again.summary.bookmarksRestored)
        assertEquals(1, dst.bookmarks.getAll().size)
        assertEquals(1, dst.groups.getGroups().size)
        assertTrue(again.summary.describe().contains("重复或无效已跳过"))
    }

    @Test
    fun importSkipsUnmatchedBooksAndInvalidOrDuplicateSources() = runTest {
        val dst = Env()
        dst.books.insert(bookEntity(1L, "甲书"))
        dst.sources.insert(
            BookSourceEntity(
                sourceKey = "dup",
                name = "已有书源",
                description = "",
                baseUrl = "https://example.com",
                definitionJson = validSourceJson("dup"),
                enabled = true,
                builtInDemo = false,
                createdAt = 1L,
                updatedAt = 2L,
            ),
        )
        val backup = BackupData(
            settings = ReaderSettings(),
            groups = emptyList(),
            books = listOf(
                backupBook("甲书", groupNames = emptyList(), overrides = null),
                backupBook("本机没有的书"),
            ),
            sources = listOf(
                BackupSource("bad", "坏书源", "{not valid", true, false, 1L, 2L),
                BackupSource("dup", "重复书源", validSourceJson("dup"), true, false, 1L, 2L),
                BackupSource("fresh", "新书源", validSourceJson("fresh"), false, false, 5L, 6L),
            ),
        )
        val raw = ReadingBackupCodec.encode(backup, 1_000L)
        val outcome = assertIs<BackupImportOutcome.Success>(dst.manager().importBackup(raw))
        assertEquals(1, outcome.summary.booksMatched)
        assertEquals(1, outcome.summary.booksSkipped)
        assertEquals(1, outcome.summary.progressRestored)
        assertEquals(1, outcome.summary.bookmarksRestored)
        assertEquals(1, outcome.summary.sourcesRestored)
        assertEquals(2, outcome.summary.sourcesSkipped)
        val keys = dst.sources.getSources().map { it.sourceKey }.toSet()
        assertEquals(setOf("dup", "fresh"), keys)
        assertTrue(outcome.summary.describe().contains("跳过 1 本本机不存在的书"))
    }

    @Test
    fun importReplacesMatchedOverridesKeepsUnmatchedAndClearsWhenBackupHasNone() = runTest {
        val dst = Env()
        dst.books.insert(bookEntity(1L, "甲书"))
        dst.books.insert(bookEntity(2L, "乙书"))
        val stale = BookReaderOverrides.fromSettings(ReaderSettings()).copy(fontSize = ReaderFontSize.SMALL)
        dst.settings.saveBookOverrides(1L, stale)
        dst.settings.saveBookOverrides(2L, stale.copy(fontSize = ReaderFontSize.EXTRA_LARGE))

        val backup = BackupData(
            settings = ReaderSettings(),
            groups = emptyList(),
            books = listOf(
                backupBook("甲书", groupNames = emptyList(), overrides = null),
                backupBook("乙书", groupNames = emptyList(), overrides = BookReaderOverrides.fromSettings(ReaderSettings()).copy(fontSize = ReaderFontSize.LARGE)),
            ),
            sources = emptyList(),
        )
        val outcome = assertIs<BackupImportOutcome.Success>(dst.manager().importBackup(ReadingBackupCodec.encode(backup, 1_000L)))
        assertEquals(2, outcome.summary.booksMatched)
        assertNull(dst.settings.readBookOverrides(1L))
        assertEquals(ReaderFontSize.LARGE, dst.settings.readBookOverrides(2L)?.fontSize)
    }

    @Test
    fun invalidBackupFailsWithoutTouchingLocalData() = runTest {
        val dst = Env()
        dst.books.insert(bookEntity(1L, "甲书"))
        dst.settings.save(ReaderSettings(fontSize = ReaderFontSize.LARGE))
        val failure = assertIs<BackupImportOutcome.Failure>(dst.manager().importBackup("{\"format\":\"other\"}"))
        assertTrue(failure.message.isNotBlank())
        assertEquals(1, dst.books.getAllBooks().size)
        assertEquals(ReaderFontSize.LARGE, dst.settings.settings.first().fontSize)
    }

    @Test
    fun transactionFailureIsReportedWithReadableMessage() = runTest {
        val dst = Env()
        val manager = dst.manager(transaction = { throw IllegalStateException("磁盘写入失败") })
        val backup = BackupData(
            settings = ReaderSettings(fontSize = ReaderFontSize.LARGE),
            groups = listOf(BackupGroup("组", 1L)),
            books = emptyList(),
            sources = emptyList(),
        )
        val outcome = assertIs<BackupImportOutcome.Failure>(manager.importBackup(ReadingBackupCodec.encode(backup, 1_000L)))
        assertEquals("恢复失败：磁盘写入失败", outcome.message)
        assertTrue(dst.settings.settings.first().fontSize != ReaderFontSize.LARGE)
    }

    @Test
    fun transactionFailureWithoutMessageStillReadable() = runTest {
        val dst = Env()
        val manager = dst.manager(transaction = { throw RuntimeException() })
        val outcome = assertIs<BackupImportOutcome.Failure>(
            manager.importBackup(ReadingBackupCodec.encode(BackupData(ReaderSettings(), emptyList(), emptyList(), emptyList()), 1L)),
        )
        assertEquals("恢复失败：未知错误", outcome.message)
    }

    private fun validSourceJson(id: String): String = """
        {
          "format": "zenkit-reader-source",
          "version": 1,
          "id": "$id",
          "name": "书源$id",
          "baseUrl": "https://example.com",
          "search": {"url": "/s?q={{key}}", "list": ".item", "title": ".title"},
          "chapters": {"list": ".chapter"},
          "content": {"selector": "#content"}
        }
    """.trimIndent()
}
