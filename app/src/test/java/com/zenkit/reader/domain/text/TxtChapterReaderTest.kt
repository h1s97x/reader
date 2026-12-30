package com.zenkit.reader.domain.text

import com.zenkit.reader.domain.Chapter
import org.junit.After
import org.junit.Before
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TxtChapterReaderTest {
    private lateinit var root: File

    @Before
    fun setUp() {
        root = Files.createTempDirectory("reader-chapter-test").toFile()
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun buildBook(content: String): Pair<File, List<Chapter>> {
        val file = File(root, "book.txt")
        val out = ByteArrayOutputStream()
        val result = TxtBookIndexer().index(ByteArrayInputStream(content.toByteArray(Charsets.UTF_8)), out)
        file.writeBytes(out.toByteArray())
        val chapters = result.chapters.mapIndexed { index, indexed ->
            Chapter(
                index = index,
                title = indexed.title,
                startOffset = indexed.startByte,
                endOffset = indexed.endByte,
                charCount = indexed.charCount,
            )
        }
        return file to chapters
    }

    @Test
    fun readsOnlyRequestedChapter() {
        val content = "第一章 初遇\n第一段。\n第二段。\n第二章 再会\n新的内容。\n"
        val (file, chapters) = buildBook(content)
        val reader = TxtChapterReader(file)

        assertEquals("第一章 初遇\n第一段。\n第二段。\n", reader.read(chapters[0]))
        assertEquals("第二章 再会\n新的内容。\n", reader.read(chapters[1]))
        assertEquals(content, reader.read(chapters[0]) + reader.read(chapters[1]))
    }

    @Test
    fun readsGbkTranscodedChapter() {
        val content = "第一章 初遇\n这是GBK正文。\n第二章 再会\n结束。\n"
        val out = ByteArrayOutputStream()
        val result = TxtBookIndexer().index(
            ByteArrayInputStream(content.toByteArray(java.nio.charset.Charset.forName("GBK"))),
            out,
        )
        val file = File(root, "gbk.txt")
        file.writeBytes(out.toByteArray())
        val chapter = Chapter(
            index = 0,
            title = result.chapters[0].title,
            startOffset = result.chapters[0].startByte,
            endOffset = result.chapters[0].endByte,
            charCount = result.chapters[0].charCount,
        )
        assertEquals("第一章 初遇\n这是GBK正文。\n", TxtChapterReader(file).read(chapter))
    }

    @Test
    fun emptyChapterReturnsEmptyText() {
        val file = File(root, "empty.txt")
        file.writeText("")
        val chapter = Chapter(index = 0, title = "空", startOffset = 0L, endOffset = 0L, charCount = 0)
        assertEquals("", TxtChapterReader(file).read(chapter))
    }

    @Test
    fun missingFileThrowsIoException() {
        val missing = File(root, "nope.txt")
        val chapter = Chapter(index = 0, title = "第一章", startOffset = 0L, endOffset = 10L, charCount = 5)
        assertFailsWith<IOException> { TxtChapterReader(missing).read(chapter) }
    }

    @Test
    fun respectingMaxBytesLimitsRead() {
        val (file, chapters) = buildBook("第一章 初遇\n第一段。\n")
        val text = TxtChapterReader(file).read(chapters[0], maxBytes = 3)
        assertTrue(text.length <= 3)
        assertEquals("第一章".take(1), text)
    }
}
