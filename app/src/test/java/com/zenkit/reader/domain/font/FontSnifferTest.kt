package com.zenkit.reader.domain.font

import kotlin.test.Test
import kotlin.test.assertEquals

class FontSnifferTest {
    private fun header(tag: Int, tableCount: Int, size: Int = 16): ByteArray =
        ByteArray(size).also {
            it[0] = (tag ushr 24).toByte()
            it[1] = (tag ushr 16).toByte()
            it[2] = (tag ushr 8).toByte()
            it[3] = tag.toByte()
            it[4] = (tableCount ushr 8).toByte()
            it[5] = tableCount.toByte()
        }

    @Test
    fun detectsTrueTypeAndOpenType() {
        assertEquals(FontSniffResult.Supported(FontFormat.TTF), FontSniffer.sniff(header(0x00010000, 12)))
        assertEquals(FontSniffResult.Supported(FontFormat.TTF), FontSniffer.sniff(header(0x74727565, 3)))
        assertEquals(FontSniffResult.Supported(FontFormat.OTF), FontSniffer.sniff(header(0x4F54544F, 8)))
    }

    @Test
    fun detectsCollectionSeparately() {
        assertEquals(FontSniffResult.Collection, FontSniffer.sniff(header(0x74746366, 2)))
    }

    @Test
    fun rejectsInvalidHeaders() {
        assertEquals(FontSniffResult.Invalid, FontSniffer.sniff(ByteArray(0)))
        assertEquals(FontSniffResult.Invalid, FontSniffer.sniff(ByteArray(11)))
        assertEquals(FontSniffResult.Invalid, FontSniffer.sniff("not a font!!".toByteArray()))
        assertEquals(FontSniffResult.Invalid, FontSniffer.sniff(header(0x00010000, 0)))
        assertEquals(FontSniffResult.Invalid, FontSniffer.sniff(header(0x4F54544F, 0)))
    }

    @Test
    fun formatExtensionAndLabel() {
        assertEquals("ttf", FontFormat.TTF.extension)
        assertEquals("otf", FontFormat.OTF.extension)
        assertEquals("TTF", FontFormat.TTF.label)
        assertEquals("OTF", FontFormat.OTF.label)
    }
}
