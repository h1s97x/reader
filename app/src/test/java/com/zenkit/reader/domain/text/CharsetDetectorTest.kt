package com.zenkit.reader.domain.text

import java.nio.charset.Charset
import kotlin.test.Test
import kotlin.test.assertEquals

class CharsetDetectorTest {
    private val gbk = Charset.forName("GBK")
    private val gb18030 = Charset.forName("GB18030")

    @Test
    fun emptySampleDefaultsToUtf8() {
        assertEquals(TextEncoding.UTF8, CharsetDetector.detect(ByteArray(0)))
        assertEquals(TextEncoding.UTF8, CharsetDetector.detect("中文".toByteArray(), 0))
    }

    @Test
    fun asciiIsUtf8() {
        assertEquals(TextEncoding.UTF8, CharsetDetector.detect("Hello, world!\nLine 2.\n".toByteArray(Charsets.US_ASCII)))
    }

    @Test
    fun utf8Chinese() {
        val bytes = "第一章 初遇\n这是一个用 UTF-8 保存的中文小说文本。\n".toByteArray(Charsets.UTF_8)
        assertEquals(TextEncoding.UTF8, CharsetDetector.detect(bytes))
    }

    @Test
    fun utf8WithBomIsDetected() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            "中文内容".toByteArray(Charsets.UTF_8)
        assertEquals(TextEncoding.UTF8_BOM, CharsetDetector.detect(bytes))
        assertEquals(3, TextEncoding.UTF8_BOM.bomLength)
    }

    @Test
    fun utf16WithBomIsDetected() {
        val text = "Chapter 1 中文标题"
        val le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)
        val be = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + text.toByteArray(Charsets.UTF_16BE)
        assertEquals(TextEncoding.UTF16_LE, CharsetDetector.detect(le))
        assertEquals(TextEncoding.UTF16_BE, CharsetDetector.detect(be))
        assertEquals(2, TextEncoding.UTF16_LE.bomLength)
        assertEquals(2, TextEncoding.UTF16_BE.bomLength)
    }

    @Test
    fun utf16WithoutBomIsHeuristicallyDetected() {
        val text = "Hello world, this is plain ASCII text in UTF-16."
        assertEquals(TextEncoding.UTF16_LE, CharsetDetector.detect(text.toByteArray(Charsets.UTF_16LE)))
        assertEquals(TextEncoding.UTF16_BE, CharsetDetector.detect(text.toByteArray(Charsets.UTF_16BE)))
    }

    @Test
    fun gbkChineseIsDetected() {
        val bytes = "第一章 初遇\n这是一个用GBK编码保存的中文小说文本。\n".toByteArray(gbk)
        assertEquals(TextEncoding.GBK, CharsetDetector.detect(bytes))
    }

    @Test
    fun gbkBytesThatAreValidUtf8AreStillTreatedAsGbk() {
        // 「联通」的 GBK 字节 C1 AA CD A8 恰好是合法 UTF-8（解成拉丁字母与组合符），
        // 靠文本合理性检查排除，避免误判成 UTF-8。
        val bytes = "联通".toByteArray(gbk)
        assertEquals(listOf(0xC1, 0xAA, 0xCD, 0xA8), bytes.map { it.toInt() and 0xFF })
        assertEquals(TextEncoding.GBK, CharsetDetector.detect(bytes))
    }

    @Test
    fun gb18030FourByteSequenceIsDetected() {
        val text = "第一章 𠀀𠀁测试GB18030四字节字符。\n"
        val bytes = text.toByteArray(gb18030)
        assertEquals(TextEncoding.GB18030, CharsetDetector.detect(bytes))
    }

    @Test
    fun truncatedUtf8SampleIsStillUtf8() {
        val full = "第一章 初遇\n这是一段中文文本，用来验证样本末尾截断。\n".toByteArray(Charsets.UTF_8)
        assertEquals(TextEncoding.UTF8, CharsetDetector.detect(full, full.size - 1))
    }

    @Test
    fun truncatedGbkSampleIsStillGbk() {
        val full = "第一章 初遇\n这是一个用GBK编码保存的中文小说文本。\n".toByteArray(gbk)
        assertEquals(TextEncoding.GBK, CharsetDetector.detect(full, full.size - 1))
    }

    @Test
    fun undecodableBytesFallBackToLossyUtf8() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x41)
        assertEquals(TextEncoding.UTF8_LOSSY, CharsetDetector.detect(bytes))
    }

    @Test
    fun encodingMetadataMatchesCharset() {
        assertEquals("UTF-8", TextEncoding.UTF8_BOM.charset.name())
        assertEquals("UTF-8", TextEncoding.UTF8.charset.name())
        assertEquals("GBK", TextEncoding.GBK.charset.name())
        assertEquals("GB18030", TextEncoding.GB18030.charset.name())
        assertEquals(0, TextEncoding.UTF8.bomLength)
        assertEquals(0, TextEncoding.GBK.bomLength)
    }
}
