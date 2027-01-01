package com.zenkit.reader.data

import com.zenkit.reader.domain.text.TxtBookIndexer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.charset.Charset
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TxtBookImporterTest {
    private lateinit var root: File
    private lateinit var fileStore: BookFileStore
    private lateinit var repository: RoomBookRepository
    private lateinit var importer: TxtBookImporter

    @Before
    fun setUp() {
        root = Files.createTempDirectory("reader-import-test").toFile()
        fileStore = BookFileStore(root)
        repository = fakeRepository(fileStore)
        importer = TxtBookImporter(
            repository = repository,
            fileStore = fileStore,
            clock = { 1_234L },
            indexer = TxtBookIndexer(fallbackChunkChars = 200),
        )
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun storedFiles(): List<File> = root.listFiles()?.toList().orEmpty()

    @Test
    fun importsUtf8WithChapters() = runTest {
        val content = "第一章 初遇\n第一段。\n第二章 再会\n新的内容。\n"
        val outcome = importer.import("《测试小说》作者甲.txt") {
            ByteArrayInputStream(content.toByteArray(Charsets.UTF_8))
        }
        val success = assertIs<ImportOutcome.Success>(outcome)
        assertEquals("测试小说", success.title)
        assertEquals(2, success.chapterCount)
        assertEquals("UTF-8", success.encoding)

        val shelf = repository.observeShelf().first()
        assertEquals(1, shelf.size)
        val book = shelf[0].book
        assertEquals(success.bookId, book.id)
        assertEquals("测试小说", book.title)
        assertEquals("作者甲", book.author)
        assertEquals("UTF-8", book.encoding)
        assertEquals(2, book.chapterCount)
        assertEquals(content.length.toLong(), book.charCount)
        assertEquals(1_234L, book.importedAt)
        assertNull(book.lastReadAt)
        assertNull(shelf[0].progress)

        val stored = fileStore.file(book.filePath)
        assertTrue(stored.exists())
        assertEquals(content, stored.readText(Charsets.UTF_8))

        val chapters = repository.getChapters(book.id)
        assertEquals(listOf("第一章 初遇", "第二章 再会"), chapters.map { it.title })
        val bytes = stored.readBytes()
        val firstBytes = bytes.copyOfRange(chapters[0].startOffset.toInt(), chapters[0].endOffset.toInt())
        val secondBytes = bytes.copyOfRange(chapters[1].startOffset.toInt(), chapters[1].endOffset.toInt())
        assertEquals("第一章 初遇\n第一段。\n", String(firstBytes, Charsets.UTF_8))
        assertEquals("第二章 再会\n新的内容。\n", String(secondBytes, Charsets.UTF_8))
        assertEquals(chapters[0].endOffset, chapters[1].startOffset)
    }

    @Test
    fun importsGbkAndTranscodesToUtf8() = runTest {
        val content = "第一章 初遇\n这是GBK编码的中文内容。\n第二章 再会\n另一段中文。\n"
        val outcome = importer.import("小说.txt") {
            ByteArrayInputStream(content.toByteArray(Charset.forName("GBK")))
        }
        val success = assertIs<ImportOutcome.Success>(outcome)
        assertEquals("GBK", success.encoding)
        assertEquals(2, success.chapterCount)
        val book = repository.getBook(success.bookId)!!
        assertEquals("小说", book.title)
        assertNull(book.author)
        val stored = fileStore.file(book.filePath)
        assertEquals(content, stored.readText(Charsets.UTF_8))
    }

    @Test
    fun emptyFileIsRejectedWithoutLeftovers() = runTest {
        val outcome = importer.import("空.txt") { ByteArrayInputStream(ByteArray(0)) }
        val failure = assertIs<ImportOutcome.Failure>(outcome)
        assertEquals("文件中没有可阅读的文本", failure.reason)
        assertTrue(repository.observeShelf().first().isEmpty())
        assertTrue(storedFiles().isEmpty())
    }

    @Test
    fun whitespaceOnlyFileIsRejectedWithoutLeftovers() = runTest {
        val outcome = importer.import("空白.txt") {
            ByteArrayInputStream("   \n\n \r\n  ".toByteArray(Charsets.UTF_8))
        }
        assertIs<ImportOutcome.Failure>(outcome)
        assertTrue(repository.observeShelf().first().isEmpty())
        assertTrue(storedFiles().isEmpty())
    }

    @Test
    fun unreadableInputIsRejected() = runTest {
        val outcome = importer.import("打不开.txt") { null }
        val failure = assertIs<ImportOutcome.Failure>(outcome)
        assertEquals("无法读取所选文件", failure.reason)
        assertTrue(storedFiles().isEmpty())
    }

    @Test
    fun inputThatThrowsMidwayLeavesNoPartialFile() = runTest {
        val outcome = importer.import("坏文件.txt") {
            object : InputStream() {
                private var served = 0
                override fun read(): Int {
                    if (served++ > 16) throw IOException("断开")
                    return 'a'.code
                }
            }
        }
        val failure = assertIs<ImportOutcome.Failure>(outcome)
        assertTrue(failure.reason.startsWith("导入失败"))
        assertTrue(repository.observeShelf().first().isEmpty())
        assertTrue(storedFiles().isEmpty())
    }

    @Test
    fun oversizedFileIsRejectedWithoutLeftovers() = runTest {
        val limited = TxtBookImporter(
            repository = repository,
            fileStore = fileStore,
            indexer = TxtBookIndexer(),
            maxBytes = 1024L,
        )
        val outcome = limited.import("太大.txt") { ByteArrayInputStream(ByteArray(4096) { 'a'.code.toByte() }) }
        val failure = assertIs<ImportOutcome.Failure>(outcome)
        assertTrue(failure.reason.contains("超过"))
        assertTrue(repository.observeShelf().first().isEmpty())
        assertTrue(storedFiles().isEmpty())
    }

    @Test
    fun bookWithoutHeadingsIsSplitIntoChunks() = runTest {
        val content = (1..40).joinToString("\n") { "第${it}行" + "字".repeat(20) } + "\n"
        val outcome = importer.import("无章节.txt") {
            ByteArrayInputStream(content.toByteArray(Charsets.UTF_8))
        }
        val success = assertIs<ImportOutcome.Success>(outcome)
        assertTrue(success.chapterCount > 1)
        val chapters = repository.getChapters(success.bookId)
        assertEquals(success.chapterCount, chapters.size)
        assertEquals("正文 1", chapters.first().title)
        assertTrue(chapters.all { it.startOffset >= 0L && it.endOffset > it.startOffset })
        assertTrue(chapters.all { it.charCount > 0 })
        assertEquals(content.length.toLong(), chapters.sumOf { it.charCount.toLong() })
        assertFalse(chapters.any { it.endOffset > content.toByteArray(Charsets.UTF_8).size.toLong() })
    }

    @Test
    fun reportsMonotonicProgressAndCompletesWithKnownTotalBytes() = runTest {
        val content = "第一章 初遇\n第一段内容。\n第二章 再会\n新的内容。\n"
        val bytes = content.toByteArray(Charsets.UTF_8)
        val progress = mutableListOf<Float>()
        val outcome = importer.import("进度.txt", totalBytes = bytes.size.toLong(), onProgress = { progress += it }) {
            ByteArrayInputStream(bytes)
        }
        assertIs<ImportOutcome.Success>(outcome)
        assertTrue(progress.isNotEmpty())
        assertEquals(1f, progress.last())
        assertTrue(progress.all { it in 0f..1f })
        assertTrue(progress.zipWithNext().all { (a, b) -> b >= a })
        assertTrue(progress.any { it > 0.02f && it <= 0.85f })
    }

    @Test
    fun reportsProgressAndCompletesWhenTotalBytesUnknown() = runTest {
        val content = "第一章 初遇\n第一段内容。\n"
        val progress = mutableListOf<Float>()
        val outcome = importer.import("未知大小.txt", totalBytes = null, onProgress = { progress += it }) {
            ByteArrayInputStream(content.toByteArray(Charsets.UTF_8))
        }
        assertIs<ImportOutcome.Success>(outcome)
        assertEquals(1f, progress.last())
        assertTrue(progress.zipWithNext().all { (a, b) -> b >= a })
        assertTrue(progress.any { it in 0.01f..0.85f })
        assertTrue(progress.contains(1f))
    }
}
