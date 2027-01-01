package com.zenkit.reader.data

import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.epub.EpubParser
import com.zenkit.reader.domain.text.TxtBookIndexer
import com.zenkit.reader.testing.EpubFixtures
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EpubBookImporterTest {
    private lateinit var root: File
    private lateinit var fileStore: BookFileStore
    private lateinit var repository: RoomBookRepository
    private lateinit var importer: EpubBookImporter

    @Before
    fun setUp() {
        root = Files.createTempDirectory("reader-epub-import-test").toFile()
        fileStore = BookFileStore(root)
        repository = fakeRepository(fileStore)
        importer = EpubBookImporter(
            repository = repository,
            fileStore = fileStore,
            clock = { 1_234L },
        )
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun storedFiles(): List<File> = root.listFiles()?.toList().orEmpty()

    @Test
    fun importsEpub3BookWithChaptersAndMetadata() = runTest {
        val zip = EpubFixtures.epub3Zip()
        val outcome = importer.import("测试书.epub") { ByteArrayInputStream(zip) }
        val success = assertIs<ImportOutcome.Success>(outcome)
        assertEquals("测试 EPUB", success.title)
        assertEquals(2, success.chapterCount)
        assertEquals("EPUB 3", success.encoding)

        val book = repository.getBook(success.bookId)!!
        assertEquals("测试 EPUB", book.title)
        assertEquals("作者甲", book.author)
        assertEquals(BookFormat.EPUB, book.format)
        assertEquals("测试书.epub", book.fileName)
        assertEquals("EPUB 3", book.encoding)
        assertEquals(2, book.chapterCount)
        assertEquals(1_234L, book.importedAt)
        assertNull(book.lastReadAt)
        assertTrue(book.filePath.endsWith(".epub"))

        val stored = fileStore.file(book.filePath)
        assertTrue(stored.exists())
        assertContentEquals(zip, stored.readBytes())

        val chapters = repository.getChapters(book.id)
        assertEquals(listOf("第一章 启程", "第二章 归来"), chapters.map { it.title })
        assertEquals(
            listOf("OEBPS/Text/ch1.xhtml", "OEBPS/Text/ch2.xhtml"),
            chapters.map { it.source },
        )
        assertTrue(chapters.all { it.startOffset == 0L && it.endOffset == 0L && it.charCount > 0 })
        assertEquals(chapters.sumOf { it.charCount.toLong() }, book.charCount)

        val shelf = repository.observeShelf().first()
        assertEquals(1, shelf.size)
        assertNull(shelf[0].progress)
    }

    @Test
    fun importsEpub2WithNcxTitles() = runTest {
        val outcome = importer.import("旧书.epub") { ByteArrayInputStream(EpubFixtures.epub2Zip()) }
        val success = assertIs<ImportOutcome.Success>(outcome)
        assertEquals("旧格式 EPUB", success.title)
        assertEquals("EPUB 2", success.encoding)
        assertEquals(3, success.chapterCount)
        val chapters = repository.getChapters(success.bookId)
        assertEquals(listOf("卷一 起点", "第二章 标题", "第 3 章"), chapters.map { it.title })
    }

    @Test
    fun missingMetadataFallsBackToFileName() = runTest {
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <metadata/>
  <manifest>
    <item id="ch1" href="Text/ch1.xhtml" media-type="application/xhtml+xml"/>
  </manifest>
  <spine><itemref idref="ch1"/></spine>
</package>
"""
        val zip = EpubFixtures.zipTexts(
            mapOf(
                "META-INF/container.xml" to EpubFixtures.containerXml("OEBPS/content.opf"),
                "OEBPS/content.opf" to opf,
                "OEBPS/Text/ch1.xhtml" to "<html><body><p>正文。</p></body></html>",
            ),
        )
        val outcome = importer.import("《无名书》作者乙.epub") { ByteArrayInputStream(zip) }
        val success = assertIs<ImportOutcome.Success>(outcome)
        assertEquals("无名书", success.title)
        val book = repository.getBook(success.bookId)!!
        assertEquals("无名书", book.title)
        assertEquals("作者乙", book.author)
    }

    @Test
    fun brokenZipIsRejectedWithClearMessage() = runTest {
        val outcome = importer.import("坏书.epub") {
            ByteArrayInputStream("this is not a zip file".toByteArray())
        }
        val failure = assertIs<ImportOutcome.Failure>(outcome)
        assertEquals(EpubParser.MESSAGE_BAD_FILE, failure.reason)
        assertTrue(repository.observeShelf().first().isEmpty())
        assertTrue(storedFiles().isEmpty())
    }

    @Test
    fun zipWithoutContainerOrOpfIsRejected() = runTest {
        val zip = EpubFixtures.zipTexts(mapOf("mimetype" to "application/epub+zip", "readme.txt" to "hello"))
        val outcome = importer.import("空壳.epub") { ByteArrayInputStream(zip) }
        val failure = assertIs<ImportOutcome.Failure>(outcome)
        assertEquals(EpubParser.MESSAGE_BAD_FILE, failure.reason)
        assertTrue(storedFiles().isEmpty())
    }

    @Test
    fun drmEpubIsRejectedWithClearMessage() = runTest {
        val files = EpubFixtures.epub3Texts() + ("META-INF/encryption.xml" to EpubFixtures.DRM_ENCRYPTION_XML)
        val outcome = importer.import("加密.epub") { ByteArrayInputStream(EpubFixtures.zipTexts(files)) }
        val failure = assertIs<ImportOutcome.Failure>(outcome)
        assertEquals(EpubParser.MESSAGE_DRM, failure.reason)
        assertTrue(repository.observeShelf().first().isEmpty())
        assertTrue(storedFiles().isEmpty())
    }

    @Test
    fun epubWithoutReadableChaptersIsRejected() = runTest {
        val emptyBody = "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body><div> </div></body></html>"
        val zip = EpubFixtures.zipTexts(EpubFixtures.singleChapterTexts(emptyBody))
        val outcome = importer.import("无正文.epub") { ByteArrayInputStream(zip) }
        val failure = assertIs<ImportOutcome.Failure>(outcome)
        assertEquals(EpubParser.MESSAGE_EMPTY, failure.reason)
        assertTrue(repository.observeShelf().first().isEmpty())
        assertTrue(storedFiles().isEmpty())
    }

    @Test
    fun unreadableInputIsRejectedWithoutLeftovers() = runTest {
        val outcome = importer.import("打不开.epub") { null }
        val failure = assertIs<ImportOutcome.Failure>(outcome)
        assertEquals("无法读取所选文件", failure.reason)
        assertTrue(repository.observeShelf().first().isEmpty())
        assertTrue(storedFiles().isEmpty())
    }

    @Test
    fun inputThatThrowsMidwayLeavesNoPartialFile() = runTest {
        val outcome = importer.import("坏输入.epub") {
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
    fun oversizedEpubIsRejectedWithoutLeftovers() = runTest {
        val limited = EpubBookImporter(
            repository = repository,
            fileStore = fileStore,
            maxBytes = 512L,
        )
        val outcome = limited.import("太大.epub") { ByteArrayInputStream(EpubFixtures.epub3Zip()) }
        val failure = assertIs<ImportOutcome.Failure>(outcome)
        assertTrue(failure.reason.contains("超过"))
        assertTrue(failure.reason.contains("512"))
        assertTrue(repository.observeShelf().first().isEmpty())
        assertTrue(storedFiles().isEmpty())
    }

    @Test
    fun bookImporterDispatchesByExtension() = runTest {
        val txtImporter = TxtBookImporter(
            repository = repository,
            fileStore = fileStore,
            clock = { 1_000L },
            indexer = TxtBookIndexer(fallbackChunkChars = 200),
        )
        val dispatcher = BookImporter(txtImporter = txtImporter, epubImporter = importer)

        val epubOutcome = dispatcher.import("测试书.EPUB") { ByteArrayInputStream(EpubFixtures.epub3Zip()) }
        val epubSuccess = assertIs<ImportOutcome.Success>(epubOutcome)
        assertEquals("EPUB 3", epubSuccess.encoding)

        val txtOutcome = dispatcher.import("笔记.txt") {
            ByteArrayInputStream("第一章 开始\n内容。\n".toByteArray(Charsets.UTF_8))
        }
        val txtSuccess = assertIs<ImportOutcome.Success>(txtOutcome)
        assertEquals("UTF-8", txtSuccess.encoding)

        val formats = repository.observeShelf().first().map { it.book.format }.toSet()
        assertEquals(setOf(BookFormat.EPUB, BookFormat.TXT), formats)
    }

    @Test
    fun reportsMonotonicProgressAndCompletesWithKnownTotalBytes() = runTest {
        val zip = EpubFixtures.epub3Zip()
        val progress = mutableListOf<Float>()
        val outcome = importer.import("进度.epub", totalBytes = zip.size.toLong(), onProgress = { progress += it }) {
            ByteArrayInputStream(zip)
        }
        assertIs<ImportOutcome.Success>(outcome)
        assertTrue(progress.isNotEmpty())
        assertEquals(1f, progress.last())
        assertTrue(progress.all { it in 0f..1f })
        assertTrue(progress.zipWithNext().all { (a, b) -> b >= a })
        assertTrue(progress.any { it > 0.02f && it <= 0.6f })
    }

    @Test
    fun reportsProgressAndCompletesWhenTotalBytesUnknown() = runTest {
        val progress = mutableListOf<Float>()
        val outcome = importer.import("未知大小.epub", totalBytes = null, onProgress = { progress += it }) {
            ByteArrayInputStream(EpubFixtures.epub3Zip())
        }
        assertIs<ImportOutcome.Success>(outcome)
        assertEquals(1f, progress.last())
        assertTrue(progress.zipWithNext().all { (a, b) -> b >= a })
        assertTrue(progress.any { it in 0.01f..0.7f })
        assertTrue(progress.contains(1f))
    }
}
