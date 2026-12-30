package com.zenkit.reader.domain.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChapterRulesTest {
    @Test
    fun matchesNumberedChapters() {
        assertEquals("第一章 初遇", ChapterRules.match("第一章 初遇"))
        assertEquals("第12章", ChapterRules.match("第12章"))
        assertEquals("第一百零三回 大结局", ChapterRules.match("第一百零三回 大结局"))
        assertEquals("第３章 全角数字", ChapterRules.match("第３章 全角数字"))
        assertEquals("第1节", ChapterRules.match("第1节"))
    }

    @Test
    fun matchesVolumeAndSpecialHeadings() {
        assertEquals("卷一 风起", ChapterRules.match("卷一 风起"))
        assertEquals("第二部 归途", ChapterRules.match("第二部 归途"))
        assertEquals("序章", ChapterRules.match("序章"))
        assertEquals("楔子", ChapterRules.match("楔子"))
        assertEquals("引子", ChapterRules.match("引子"))
        assertEquals("前言", ChapterRules.match("前言"))
        assertEquals("后记", ChapterRules.match("后记"))
        assertEquals("尾声", ChapterRules.match("尾声"))
        assertEquals("终章", ChapterRules.match("终章"))
        assertEquals("番外一 日常", ChapterRules.match("番外一 日常"))
        assertEquals("Chapter 12: Dawn", ChapterRules.match("Chapter 12: Dawn"))
        assertEquals("CHAPTER 3", ChapterRules.match("CHAPTER 3"))
    }

    @Test
    fun normalizesWhitespaceInTitle() {
        assertEquals("第一章 初遇", ChapterRules.match("  第一章    初遇  "))
        assertEquals("第一章 初遇", ChapterRules.match("　第一章　初遇　"))
        assertEquals("第一章 初遇", ChapterRules.match("第一章\t初遇"))
    }

    @Test
    fun rejectsProseSentences() {
        assertNull(ChapterRules.match("这是一个普通段落，没有章节。"))
        assertNull(ChapterRules.match("第一章 他走进房间。"))
        assertNull(ChapterRules.match("第一章 发生了什么！"))
        assertNull(ChapterRules.match("第一章 为什么？"))
        assertNull(ChapterRules.match("第一章 开始；然后结束"))
    }

    @Test
    fun rejectsOverlongLines() {
        val longTitle = "第一章 " + "很".repeat(ChapterRules.MAX_TITLE_LENGTH)
        assertNull(ChapterRules.match(longTitle))
        val okTitle = "第一章 " + "很".repeat(ChapterRules.MAX_TITLE_LENGTH - 4)
        assertEquals(ChapterRules.MAX_TITLE_LENGTH, okTitle.length)
        assertEquals(okTitle, ChapterRules.match(okTitle))
    }

    @Test
    fun rejectsTrailingPunctuationAndNonHeadings() {
        assertNull(ChapterRules.match("第一章："))
        assertNull(ChapterRules.match("第一章、"))
        assertNull(ChapterRules.match("卷轴"))
        assertNull(ChapterRules.match(""))
        assertNull(ChapterRules.match("   "))
        assertNull(ChapterRules.match("Chapter"))
        assertNull(ChapterRules.match("序章之后的故事"))
    }
}
