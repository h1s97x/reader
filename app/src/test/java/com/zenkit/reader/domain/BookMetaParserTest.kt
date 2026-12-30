package com.zenkit.reader.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class BookMetaParserTest {
    @Test
    fun parsesBookTitleStyleFileName() {
        assertEquals("三体" to "刘慈欣", BookMetaParser.parseFileName("《三体》刘慈欣.txt"))
        assertEquals("平凡的世界" to "路遥", BookMetaParser.parseFileName("《平凡的世界》 路遥 著.txt"))
        assertEquals("围城" to null, BookMetaParser.parseFileName("《围城》.txt"))
    }

    @Test
    fun parsesSeparatedFileName() {
        assertEquals("斗破苍穹" to "天蚕土豆", BookMetaParser.parseFileName("斗破苍穹 - 天蚕土豆.txt"))
        assertEquals("雪中悍刀行" to "烽火戏诸侯", BookMetaParser.parseFileName("雪中悍刀行 — 烽火戏诸侯.txt"))
        assertEquals("剑来" to "烽火戏诸侯", BookMetaParser.parseFileName("剑来_烽火戏诸侯.txt"))
        assertEquals("我的书" to "某某", BookMetaParser.parseFileName("我的书_作者：某某.txt"))
        assertEquals("我的书" to "某某", BookMetaParser.parseFileName("我的书 - 作者:某某.txt"))
    }

    @Test
    fun stripsPathAndSuffix() {
        assertEquals("书名" to null, BookMetaParser.parseFileName("书名.TXT"))
        assertEquals("书名" to null, BookMetaParser.parseFileName("书名.epub"))
        assertEquals("书名" to null, BookMetaParser.parseFileName("书名.EPUB"))
        assertEquals("书名" to null, BookMetaParser.parseFileName("/storage/emulated/0/Download/书名.txt"))
        assertEquals("书名" to null, BookMetaParser.parseFileName("C:\\books\\书名.txt"))
        assertEquals("notes" to null, BookMetaParser.parseFileName("notes"))
    }

    @Test
    fun blankFileNameFallsBackToUntitled() {
        assertEquals("未命名" to null, BookMetaParser.parseFileName(""))
        assertEquals("未命名" to null, BookMetaParser.parseFileName("   "))
        assertEquals("未命名" to null, BookMetaParser.parseFileName(".txt"))
    }
}

class ProgressCalculatorTest {
    private val chapters = listOf(
        Chapter(index = 0, title = "一", startOffset = 0L, endOffset = 10L, charCount = 100),
        Chapter(index = 1, title = "二", startOffset = 10L, endOffset = 20L, charCount = 100),
        Chapter(index = 2, title = "三", startOffset = 20L, endOffset = 40L, charCount = 200),
    )

    @Test
    fun percentWeightsByChapterChars() {
        assertEquals(0f, ProgressCalculator.percent(chapters, 0, 0))
        assertEquals(0.125f, ProgressCalculator.percent(chapters, 0, 50))
        assertEquals(0.5f, ProgressCalculator.percent(chapters, 1, 100))
        assertEquals(1f, ProgressCalculator.percent(chapters, 2, 200))
    }

    @Test
    fun percentClampsOutOfRangeInputs() {
        assertEquals(0f, ProgressCalculator.percent(chapters, -1, 0))
        assertEquals(0f, ProgressCalculator.percent(chapters, 0, -20))
        assertEquals(1f, ProgressCalculator.percent(chapters, 99, 0))
        assertEquals(1f, ProgressCalculator.percent(chapters, 2, 10_000))
        assertEquals(0f, ProgressCalculator.percent(emptyList(), 0, 0))
    }

    @Test
    fun percentLabelRoundsAndClamps() {
        assertEquals("0%", ProgressCalculator.percentLabel(0f))
        assertEquals("13%", ProgressCalculator.percentLabel(0.126f))
        assertEquals("50%", ProgressCalculator.percentLabel(0.5f))
        assertEquals("100%", ProgressCalculator.percentLabel(1f))
        assertEquals("100%", ProgressCalculator.percentLabel(1.5f))
        assertEquals("0%", ProgressCalculator.percentLabel(-0.2f))
    }
}
