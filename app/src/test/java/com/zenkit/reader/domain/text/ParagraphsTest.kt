package com.zenkit.reader.domain.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ParagraphsTest {
    @Test
    fun splitsParagraphsKeepingOffsets() {
        val text = "  第一段  \n\n第二段\r\n第三段\n\n"
        val paragraphs = Paragraphs.split(text)
        assertEquals(3, paragraphs.size)
        assertEquals(listOf(0, 1, 2), paragraphs.map { it.index })
        assertEquals(listOf("第一段", "第二段", "第三段"), paragraphs.map { it.text })
        assertEquals(listOf(0, 9, 14), paragraphs.map { it.startOffset })
        paragraphs.forEach { paragraph ->
            assertTrue(text.substring(paragraph.startOffset).trimStart().startsWith(paragraph.text))
        }
    }

    @Test
    fun skipsBlankAndWhitespaceLines() {
        val text = "\n \n\u3000\u3000\n甲\n   \n乙\n"
        val paragraphs = Paragraphs.split(text)
        assertEquals(listOf("甲", "乙"), paragraphs.map { it.text })
        assertEquals(text.indexOf("甲"), paragraphs[0].startOffset)
        assertEquals(text.indexOf("乙"), paragraphs[1].startOffset)
    }

    @Test
    fun emptyTextYieldsNoParagraphs() {
        assertTrue(Paragraphs.split("").isEmpty())
        assertTrue(Paragraphs.split("\n\r\n   \n").isEmpty())
    }

    @Test
    fun loneCrActsAsLineBreak() {
        val paragraphs = Paragraphs.split("甲\r乙\r\n丙")
        assertEquals(listOf("甲", "乙", "丙"), paragraphs.map { it.text })
        assertEquals(listOf(0, 2, 5), paragraphs.map { it.startOffset })
    }

    @Test
    fun paragraphIndexAtFindsContainingParagraph() {
        val paragraphs = Paragraphs.split("第一段\n第二段\n第三段")
        assertEquals(0, paragraphs[0].startOffset)
        assertEquals(0, Paragraphs.paragraphIndexAt(paragraphs, 0))
        assertEquals(0, Paragraphs.paragraphIndexAt(paragraphs, paragraphs[1].startOffset - 1))
        assertEquals(1, Paragraphs.paragraphIndexAt(paragraphs, paragraphs[1].startOffset))
        assertEquals(1, Paragraphs.paragraphIndexAt(paragraphs, paragraphs[1].startOffset + 1))
        assertEquals(2, Paragraphs.paragraphIndexAt(paragraphs, paragraphs[2].startOffset + 100))
        assertEquals(0, Paragraphs.paragraphIndexAt(emptyList(), 50))
    }

    @Test
    fun excerptKeepsShortTextAndCollapsesWhitespace() {
        assertEquals("短句", Paragraphs.excerpt("  短句  "))
        assertEquals("甲 乙 丙", Paragraphs.excerpt("甲\n\t乙\u3000丙"))
        assertEquals("", Paragraphs.excerpt("   "))
    }

    @Test
    fun excerptTruncatesWithEllipsis() {
        val long = "字".repeat(100)
        val excerpt = Paragraphs.excerpt(long)
        assertEquals("字".repeat(Paragraphs.EXCERPT_MAX_CHARS) + "…", excerpt)
        assertEquals(Paragraphs.EXCERPT_MAX_CHARS + 1, excerpt.length)
        assertEquals("甲乙…", Paragraphs.excerpt("甲乙丙丁", maxChars = 2))
    }

    @Test
    fun excerptNeverSplitsSurrogatePair() {
        val emoji = "\uD83D\uDE00"
        val text = "a$emoji" + "b".repeat(40)
        val excerpt = Paragraphs.excerpt(text, maxChars = 2)
        assertTrue(excerpt.endsWith("…"))
        val body = excerpt.removeSuffix("…")
        assertTrue(!Character.isHighSurrogate(body.last()))
        assertEquals("a", body)
    }
}
