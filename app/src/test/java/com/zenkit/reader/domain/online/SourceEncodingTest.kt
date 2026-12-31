package com.zenkit.reader.domain.online

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SourceEncodingTest {
    private val sample = "中文编码测试 ABC"

    @Test
    fun decodesWithSourceCharsetOverride() {
        val bytes = encodeGbk(sample)
        assertEquals(sample, SourceEncoding.decode(bytes, "text/html; charset=UTF-8", "GBK"))
    }

    @Test
    fun decodesWithContentTypeCharsetWhenSourceUnset() {
        val bytes = encodeGbk(sample)
        assertEquals(sample, SourceEncoding.decode(bytes, "text/html; charset=gbk", null))
        assertEquals(sample, SourceEncoding.decode(bytes, "text/html; charset=\"GBK\"", null))
    }

    @Test
    fun defaultsToUtf8WhenNothingDeclared() {
        assertEquals(sample, SourceEncoding.decode(sample.toByteArray(Charsets.UTF_8), null, null))
        assertEquals(sample, SourceEncoding.decode(sample.toByteArray(Charsets.UTF_8), "text/html", "NOT-A-CHARSET"))
    }

    @Test
    fun detectsBomAndStripsIt() {
        val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + sample.toByteArray(Charsets.UTF_8)
        assertEquals(sample, SourceEncoding.decode(utf8Bom, null, null))
        val le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + sample.toByteArray(Charsets.UTF_16LE)
        assertEquals(sample, SourceEncoding.decode(le, null, null))
        val be = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + sample.toByteArray(Charsets.UTF_16BE)
        assertEquals(sample, SourceEncoding.decode(be, null, null))
        val utf8BomWithDeclared = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + sample.toByteArray(Charsets.UTF_8)
        assertEquals(sample, SourceEncoding.decode(utf8BomWithDeclared, "text/html; charset=UTF-8", "UTF-8"))
    }

    @Test
    fun malformedBytesAreReplacedInsteadOfFailing() {
        val bytes = byteArrayOf(0xC3.toByte(), 0x28.toByte(), 'A'.code.toByte())
        val decoded = SourceEncoding.decode(bytes, null, null)
        assertTrue(decoded.contains("A"))
        assertTrue(decoded.contains('\uFFFD'))
    }

    @Test
    fun charsetSupportCheck() {
        assertTrue(SourceEncoding.isSupported("GBK"))
        assertTrue(SourceEncoding.isSupported("utf-8"))
        assertFalse(SourceEncoding.isSupported("NO-SUCH-CHARSET"))
        assertFalse(SourceEncoding.isSupported("bad charset"))
    }
}
