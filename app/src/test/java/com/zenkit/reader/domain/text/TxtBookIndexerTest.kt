package com.zenkit.reader.domain.text

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TxtBookIndexerTest {
    private fun index(
        bytes: ByteArray,
        fallbackChunkChars: Int = TxtBookIndexer.DEFAULT_FALLBACK_CHUNK_CHARS,
        maxLineChars: Int = TxtBookIndexer.DEFAULT_MAX_LINE_CHARS,
    ): Pair<IndexResult, ByteArray> {
        val out = ByteArrayOutputStream()
        val result = TxtBookIndexer(fallbackChunkChars, maxLineChars)
            .index(ByteArrayInputStream(bytes), out)
        return result to out.toByteArray()
    }

    private fun utf8(text: String) = text.toByteArray(Charsets.UTF_8)

    private fun bytesOf(text: String) = text.toByteArray(Charsets.UTF_8).size.toLong()

    @Test
    fun splitsChaptersWithByteOffsets() {
        val content = "第一章 初遇\n第一段。\n第二段。\n第二章 再会\n新的内容。\n"
        val (result, out) = index(utf8(content))

        assertEquals(TextEncoding.UTF8, result.encoding)
        assertTrue(result.hasText)
        assertEquals(content.length.toLong(), result.charCount)
        assertEquals(bytesOf(content), result.byteCount)
        assertEquals(out.size.toLong(), result.byteCount)
        assertEquals(content, String(out, Charsets.UTF_8))

        assertEquals(2, result.chapters.size)
        val first = result.chapters[0]
        val second = result.chapters[1]
        assertEquals("第一章 初遇", first.title)
        assertEquals(0L, first.startByte)
        assertEquals(bytesOf("第一章 初遇\n第一段。\n第二段。\n"), first.endByte)
        assertEquals("第一段。\n第二段。\n".length + "第一章 初遇\n".length, first.charCount)
        assertEquals("第二章 再会", second.title)
        assertEquals(first.endByte, second.startByte)
        assertEquals(result.byteCount, second.endByte)
        assertEquals("第二章 再会\n新的内容。\n".length, second.charCount)
        assertEquals(result.charCount, first.charCount.toLong() + second.charCount)
    }

    @Test
    fun keepsPreambleAsBodyChapter() {
        val preamble = "简介：这是一本测试书。\n作者：甲\n\n"
        val content = preamble + "第一章 开始\n正文内容。\n"
        val (result, _) = index(utf8(content))
        assertEquals(2, result.chapters.size)
        assertEquals(TxtBookIndexer.PREAMBLE_TITLE, result.chapters[0].title)
        assertEquals(0L, result.chapters[0].startByte)
        assertEquals(bytesOf(preamble), result.chapters[0].endByte)
        assertEquals("第一章 开始", result.chapters[1].title)
        assertEquals(bytesOf(preamble), result.chapters[1].startByte)
        assertEquals(result.byteCount, result.chapters[1].endByte)
    }

    @Test
    fun dropsWhitespaceOnlyPreamble() {
        val preamble = "\n\n   \n\t\n"
        val content = preamble + "第一章 开始\n正文内容。\n"
        val (result, _) = index(utf8(content))
        assertEquals(1, result.chapters.size)
        assertEquals("第一章 开始", result.chapters[0].title)
        assertEquals(bytesOf(preamble), result.chapters[0].startByte)
        assertEquals(result.byteCount, result.chapters[0].endByte)
    }

    @Test
    fun splitsHeadinglessBookIntoChunks() {
        val content = (1..30).joinToString("\n") { "第${it}行：" + "字".repeat(15) } + "\n"
        val (result, out) = index(utf8(content), fallbackChunkChars = 120)

        assertTrue(result.chapters.size > 3, "expected several chunks, got ${result.chapters.size}")
        assertEquals("正文 1", result.chapters.first().title)
        assertEquals("正文 2", result.chapters[1].title)
        assertEquals(0L, result.chapters.first().startByte)
        assertEquals(result.byteCount, result.chapters.last().endByte)
        assertEquals(result.charCount, result.chapters.sumOf { it.charCount.toLong() })

        val text = String(out, Charsets.UTF_8)
        assertEquals(content, text)
        val pieces = result.chapters.map { it.startByte.toInt() until it.endByte.toInt() }
        pieces.forEachIndexed { i, range ->
            val chunkText = String(out.copyOfRange(range.first, range.last + 1), Charsets.UTF_8)
            assertTrue(chunkText.startsWith("第"), "chunk $i should start on a line boundary: $chunkText")
            assertTrue(chunkText.endsWith("\n"))
            if (i > 0) assertEquals(result.chapters[i - 1].endByte, result.chapters[i].startByte)
        }
        assertEquals(result.chapters.zipWithNext { a, b -> a.endByte == b.startByte }.all { it }, true)
        assertTrue(result.chapters.all { it.charCount <= 200 })
    }

    @Test
    fun singleChunkWithoutHeadingsIsNamedBody() {
        val (result, _) = index(utf8("只有一段正文，没有章节标题。\n"))
        assertEquals(1, result.chapters.size)
        assertEquals(TxtBookIndexer.FALLBACK_SINGLE_TITLE, result.chapters[0].title)
    }

    @Test
    fun transcodesGbkToUtf8() {
        val content = "第一章 初遇\n这是GBK正文。\n第二章 再会\n结束。\n"
        val (result, out) = index(content.toByteArray(Charset.forName("GBK")))
        assertEquals(TextEncoding.GBK, result.encoding)
        assertEquals(content, String(out, Charsets.UTF_8))
        assertEquals(listOf("第一章 初遇", "第二章 再会"), result.chapters.map { it.title })
    }

    @Test
    fun skipsUtf8Bom() {
        val content = "第一章 A\n内容。\n"
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val (result, out) = index(bom + utf8(content))
        assertEquals(TextEncoding.UTF8_BOM, result.encoding)
        assertEquals(content, String(out, Charsets.UTF_8))
        assertEquals("第一章 A", result.chapters.single().title)
        assertEquals(0L, result.chapters.single().startByte)
    }

    @Test
    fun normalizesCrlfAndLoneCr() {
        val crlf = "第一章 A\r\n第一行。\r\n第二章 B\r\n第二行。\r\n"
        val (resultCrlf, outCrlf) = index(utf8(crlf))
        assertEquals("第一章 A\n第一行。\n第二章 B\n第二行。\n", String(outCrlf, Charsets.UTF_8))
        assertEquals(listOf("第一章 A", "第二章 B"), resultCrlf.chapters.map { it.title })

        val loneCr = "第一章 A\r第一行。\r第二章 B\r第二行。"
        val (resultCr, outCr) = index(utf8(loneCr))
        assertEquals("第一章 A\n第一行。\n第二章 B\n第二行。\n", String(outCr, Charsets.UTF_8))
        assertEquals(listOf("第一章 A", "第二章 B"), resultCr.chapters.map { it.title })
        assertFalse(outCr.any { it == '\r'.code.toByte() })
    }

    @Test
    fun emptyStreamHasNoText() {
        val (result, out) = index(ByteArray(0))
        assertFalse(result.hasText)
        assertTrue(result.chapters.isEmpty())
        assertEquals(0L, result.charCount)
        assertEquals(0L, result.byteCount)
        assertEquals(0, out.size)
    }

    @Test
    fun whitespaceOnlyStreamHasNoText() {
        val (result, out) = index(utf8("   \n\n \t \n"))
        assertFalse(result.hasText)
        assertEquals("   \n\n \t \n", String(out, Charsets.UTF_8))
    }

    @Test
    fun splitsOverlongLineWithoutLosingContent() {
        val content = "甲".repeat(25) + "\n"
        val (result, out) = index(utf8(content), maxLineChars = 10)
        assertTrue(result.hasText)
        assertEquals(content, String(out, Charsets.UTF_8))
        assertEquals(content.length.toLong(), result.charCount)
        assertEquals(result.charCount, result.chapters.sumOf { it.charCount.toLong() })
    }

    @Test
    fun overlongHeadingLineIsNotTreatedAsHeading() {
        val content = "第一章 这是一个很长很长的标题\n正文。\n"
        val (result, out) = index(utf8(content), maxLineChars = 10)
        assertEquals(1, result.chapters.size)
        assertEquals(TxtBookIndexer.FALLBACK_SINGLE_TITLE, result.chapters[0].title)
        assertEquals(content, String(out, Charsets.UTF_8))
    }

    @Test
    fun neverSplitsSurrogatePair() {
        val content = "abcdefghi\uD83D\uDE00jkl\n"
        val (result, out) = index(utf8(content), maxLineChars = 10)
        assertEquals(content, String(out, Charsets.UTF_8))
        val text = String(out, Charsets.UTF_8)
        assertFalse(text.contains('\uFFFD'))
        assertEquals(content.length.toLong(), result.charCount)
    }

    @Test
    fun lastLineWithoutNewlineStillGetsTerminator() {
        val (result, out) = index(utf8("第一章 A\n没有换行结尾"))
        assertEquals("第一章 A\n没有换行结尾\n", String(out, Charsets.UTF_8))
        assertEquals(result.byteCount, result.chapters.single().endByte)
        assertEquals(result.byteCount, out.size.toLong())
    }
}
