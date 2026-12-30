package com.zenkit.reader.data

import com.zenkit.reader.domain.Book
import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.Chapter
import com.zenkit.reader.domain.content.ContentBlock
import com.zenkit.reader.domain.epub.EpubFormatException
import com.zenkit.reader.testing.EpubFixtures
import org.junit.After
import org.junit.Before
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ChapterContentLoaderTest {
    private lateinit var root: File
    private lateinit var fileStore: BookFileStore

    @Before
    fun setUp() {
        root = Files.createTempDirectory("reader-content-loader-test").toFile()
        fileStore = BookFileStore(root)
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun book(format: BookFormat, filePath: String) = Book(
        id = 1L,
        title = "测试书",
        author = "作者",
        format = format,
        fileName = filePath,
        filePath = filePath,
        encoding = if (format == BookFormat.EPUB) "EPUB 3" else "UTF-8",
        charCount = 100L,
        chapterCount = 1,
        importedAt = 1L,
        lastReadAt = null,
    )

    @Test
    fun loadsTxtChapterAsParagraphBlocks() {
        val content = "第一章 开始\n正文第一段。\n正文第二段。\n"
        val bytes = content.toByteArray(Charsets.UTF_8)
        fileStore.file("txt-book.txt").writeBytes(bytes)
        val chapter = Chapter(
            index = 0,
            title = "第一章 开始",
            startOffset = 0L,
            endOffset = bytes.size.toLong(),
            charCount = content.length,
        )

        val loaded = ChapterContentLoader(fileStore).load(book(BookFormat.TXT, "txt-book.txt"), chapter)

        val texts = loaded.content.blocks.filterIsInstance<ContentBlock.Text>().map { it.text }
        assertEquals(listOf("第一章 开始", "正文第一段。", "正文第二段。"), texts)
        assertEquals(content.length, loaded.content.charCount)
        assertTrue(loaded.resources.isEmpty())
    }

    @Test
    fun loadsEpubChapterAndKeepsExplicitImageDimensions() {
        val zip = EpubFixtures.epub3Zip()
        fileStore.file("epub-book.epub").writeBytes(zip)
        val chapter = Chapter(
            index = 0,
            title = "第一章 启程",
            startOffset = 0L,
            endOffset = 0L,
            charCount = 1,
            source = "OEBPS/Text/ch1.xhtml",
        )

        val loaded = ChapterContentLoader(
            fileStore = fileStore,
            imageSizeProbe = { 320 to 480 },
        ).load(book(BookFormat.EPUB, "epub-book.epub"), chapter)

        val image = loaded.content.blocks.filterIsInstance<ContentBlock.Image>().single()
        assertEquals("OEBPS/Images/pic.png", image.resource)
        assertEquals(120, image.width)
        assertEquals(80, image.height)
        assertContentEquals(EpubFixtures.PNG_BYTES, loaded.resources["OEBPS/Images/pic.png"])
        assertTrue(loaded.content.blocks.any { it is ContentBlock.Text })
        assertTrue(loaded.content.charCount > 0)
    }

    private fun singleImageEpub(vararg imageNames: String): Pair<Book, Chapter> {
        val imageTags = imageNames.joinToString("") { "<img src=\"../Images/$it\" alt=\"图\"/>" }
        val chapterXhtml = """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml"><body><p>前文</p>$imageTags</body></html>
"""
        val entries = EpubFixtures.singleChapterTexts(chapterXhtml)
            .mapValues { (_, value) -> value.toByteArray(Charsets.UTF_8) }
            .toMutableMap()
        imageNames.forEach { entries["OEBPS/Images/$it"] = EpubFixtures.PNG_BYTES }
        fileStore.file("img.epub").writeBytes(EpubFixtures.zipBytes(entries))
        val chapter = Chapter(
            index = 0,
            title = "单章书",
            startOffset = 0L,
            endOffset = 0L,
            charCount = 1,
            source = "OEBPS/Text/ch1.xhtml",
        )
        return book(BookFormat.EPUB, "img.epub") to chapter
    }

    @Test
    fun probesImageDimensionsWhenAttributesAreMissing() {
        val (epubBook, chapter) = singleImageEpub("probe.png")
        val loaded = ChapterContentLoader(
            fileStore = fileStore,
            imageSizeProbe = { bytes ->
                if (bytes.contentEquals(EpubFixtures.PNG_BYTES)) 320 to 480 else 0 to 0
            },
        ).load(epubBook, chapter)

        val image = loaded.content.blocks.filterIsInstance<ContentBlock.Image>().single()
        assertEquals("OEBPS/Images/probe.png", image.resource)
        assertEquals(320, image.width)
        assertEquals(480, image.height)
        assertContentEquals(EpubFixtures.PNG_BYTES, loaded.resources["OEBPS/Images/probe.png"])
        assertEquals(ContentBlock.Text::class, loaded.content.blocks.first()::class)
    }

    @Test
    fun oversizedImageIsSkippedButChapterStillLoads() {
        val (epubBook, chapter) = singleImageEpub("probe.png")
        val loaded = ChapterContentLoader(
            fileStore = fileStore,
            imageSizeProbe = { 320 to 480 },
            maxImageBytes = 4,
        ).load(epubBook, chapter)

        assertTrue(loaded.resources.isEmpty())
        val image = loaded.content.blocks.filterIsInstance<ContentBlock.Image>().single()
        assertEquals(0, image.width)
        assertEquals(0, image.height)
        assertTrue(loaded.content.blocks.any { it is ContentBlock.Text && it.text == "前文" })
    }

    @Test
    fun totalResourceBudgetSkipsImagesBeyondLimit() {
        val (epubBook, chapter) = singleImageEpub("one.png", "two.png")
        val loaded = ChapterContentLoader(
            fileStore = fileStore,
            imageSizeProbe = { 10 to 20 },
            maxTotalResourceBytes = EpubFixtures.PNG_BYTES.size,
        ).load(epubBook, chapter)

        assertEquals(setOf("OEBPS/Images/one.png"), loaded.resources.keys)
        val images = loaded.content.blocks.filterIsInstance<ContentBlock.Image>()
        assertEquals(listOf(10 to 20, 0 to 0), images.map { it.width to it.height })
    }

    @Test
    fun missingEpubChapterSourceFailsWithClearMessage() {
        fileStore.file("epub-book.epub").writeBytes(EpubFixtures.epub3Zip())
        val chapter = Chapter(
            index = 0,
            title = "缺失",
            startOffset = 0L,
            endOffset = 0L,
            charCount = 0,
            source = "OEBPS/Text/missing.xhtml",
        )
        val error = assertFailsWith<EpubFormatException> {
            ChapterContentLoader(fileStore).load(book(BookFormat.EPUB, "epub-book.epub"), chapter)
        }
        assertTrue(error.message.orEmpty().contains("EPUB 章节文件缺失"))
    }

    @Test
    fun epubChapterWithBlankSourceFails() {
        fileStore.file("epub-book.epub").writeBytes(EpubFixtures.epub3Zip())
        val chapter = Chapter(index = 0, title = "空", startOffset = 0L, endOffset = 0L, charCount = 0)
        val error = assertFailsWith<EpubFormatException> {
            ChapterContentLoader(fileStore).load(book(BookFormat.EPUB, "epub-book.epub"), chapter)
        }
        assertTrue(error.message.orEmpty().contains("EPUB 章节文件缺失"))
    }

    @Test
    fun loadsEpub3FixtureWithTextAndImage() {
        fileStore.file("full.epub").writeBytes(EpubFixtures.epub3Zip())
        val chapter = Chapter(
            index = 0,
            title = "第一章 启程",
            startOffset = 0L,
            endOffset = 0L,
            charCount = 1,
            source = "OEBPS/Text/ch1.xhtml",
        )
        val loaded = ChapterContentLoader(fileStore).load(book(BookFormat.EPUB, "full.epub"), chapter)
        val blocks = loaded.content.blocks
        assertIs<ContentBlock.Text>(blocks.first())
        assertEquals("第一章 启程", (blocks.first() as ContentBlock.Text).text)
        assertEquals(1, blocks.count { it is ContentBlock.Image })
        assertEquals(1, loaded.resources.size)
    }

    @Test
    fun loadForSearchMatchesFullLoadWithoutResources() {
        val loader = ChapterContentLoader(fileStore)
        val content = "第一章 开始\n正文第一段。\n"
        val bytes = content.toByteArray(Charsets.UTF_8)
        fileStore.file("txt-book.txt").writeBytes(bytes)
        val txtBook = book(BookFormat.TXT, "txt-book.txt")
        val txtChapter = Chapter(
            index = 0,
            title = "第一章 开始",
            startOffset = 0L,
            endOffset = bytes.size.toLong(),
            charCount = content.length,
        )
        assertEquals(loader.load(txtBook, txtChapter).content, loader.loadForSearch(txtBook, txtChapter))

        fileStore.file("full.epub").writeBytes(EpubFixtures.epub3Zip())
        val epubBook = book(BookFormat.EPUB, "full.epub")
        val epubChapter = Chapter(
            index = 0,
            title = "第一章 启程",
            startOffset = 0L,
            endOffset = 0L,
            charCount = 1,
            source = "OEBPS/Text/ch1.xhtml",
        )
        val full = loader.load(epubBook, epubChapter)
        assertEquals(full.content, loader.loadForSearch(epubBook, epubChapter))
        assertTrue(full.resources.isNotEmpty())
    }
}
