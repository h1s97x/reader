package com.zenkit.reader.domain.tts

import com.zenkit.reader.domain.content.BlockStyle
import com.zenkit.reader.domain.content.ContentBlock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TtsTextSegmenterTest {
    private fun textBlock(index: Int, start: Int, text: String): ContentBlock.Text =
        ContentBlock.Text(index = index, startOffset = start, text = text, style = BlockStyle())

    @Test
    fun segmentsEachTextBlockAndSkipsImagesAndBlanks() {
        val blocks = listOf(
            textBlock(0, 0, "第一段正文。"),
            ContentBlock.Image(index = 1, startOffset = 6, resource = "cover.png"),
            textBlock(2, 7, "   "),
            textBlock(3, 10, "第二段正文。"),
        )
        val segments = TtsTextSegmenter.segment(blocks)
        assertEquals(2, segments.size)
        assertEquals(TtsSegment(0, "第一段正文。", 0, 6), segments[0])
        assertEquals(TtsSegment(1, "第二段正文。", 10, 16), segments[1])
    }

    @Test
    fun longParagraphSplitsAtSentenceBoundaryAndKeepsOffsets() {
        val sentence = "这是一个用于测试切分的句子。"
        val text = sentence.repeat(12)
        val segments = TtsTextSegmenter.segment(listOf(textBlock(0, 100, text)), maxLength = 50)
        assertTrue(segments.size > 1)
        segments.forEach { segment ->
            assertTrue(segment.text.isNotBlank())
            assertTrue(segment.text.length <= 50)
            assertTrue(segment.text.endsWith("。"))
        }
        // 偏移连续、原文完整保留
        var expectedStart = 100
        segments.forEachIndexed { index, segment ->
            assertEquals(index, segment.index)
            assertEquals(expectedStart, segment.startOffset)
            assertEquals(segment.startOffset + segment.text.length, segment.endOffset)
            expectedStart = segment.endOffset
        }
        assertEquals(100 + text.length, segments.last().endOffset)
        assertEquals(text, segments.joinToString("") { it.text })
    }

    @Test
    fun longParagraphWithoutPunctuationFallsBackToHardLimitAndClause() {
        val noPunctuation = "甲".repeat(25)
        val hardSegments = TtsTextSegmenter.segment(listOf(textBlock(0, 0, noPunctuation)), maxLength = 10)
        assertEquals(listOf(10, 10, 5), hardSegments.map { it.text.length })
        assertEquals("甲".repeat(25), hardSegments.joinToString("") { it.text })

        val withComma = "甲".repeat(9) + "，" + "乙".repeat(9) + "，" + "丙".repeat(9)
        val clauseSegments = TtsTextSegmenter.segment(listOf(textBlock(0, 0, withComma)), maxLength = 12)
        assertTrue(clauseSegments.all { it.text.length <= 12 })
        assertTrue(clauseSegments.dropLast(1).all { it.text.endsWith("，") })
        assertEquals(withComma, clauseSegments.joinToString("") { it.text })
    }

    @Test
    fun longParagraphDoesNotSplitSurrogatePair() {
        val emoji = "😀"
        val text = "甲".repeat(9) + emoji + "乙"
        val segments = TtsTextSegmenter.segment(listOf(textBlock(0, 0, text)), maxLength = 10)
        assertEquals(text, segments.joinToString("") { it.text })
        segments.forEach { segment ->
            assertTrue(segment.text.isEmpty() || !segment.text.last().isHighSurrogate())
        }
    }

    @Test
    fun segmentIndexForOffsetMapsReadingPosition() {
        val blocks = listOf(
            textBlock(0, 0, "第一段。"),
            textBlock(1, 10, "第二段。"),
            textBlock(2, 20, "第三段。"),
        )
        val segments = TtsTextSegmenter.segment(blocks)
        assertEquals(0, TtsTextSegmenter.segmentIndexForOffset(segments, 0))
        assertEquals(0, TtsTextSegmenter.segmentIndexForOffset(segments, 3))
        assertEquals(1, TtsTextSegmenter.segmentIndexForOffset(segments, 4))
        assertEquals(1, TtsTextSegmenter.segmentIndexForOffset(segments, 10))
        assertEquals(2, TtsTextSegmenter.segmentIndexForOffset(segments, 25))
        assertEquals(2, TtsTextSegmenter.segmentIndexForOffset(segments, 999))
        assertEquals(0, TtsTextSegmenter.segmentIndexForOffset(emptyList(), 10))
    }

    @Test
    fun emptyOrImageOnlyChapterProducesNoSegments() {
        val blocks = listOf(ContentBlock.Image(index = 0, startOffset = 0, resource = "a.png"))
        assertTrue(TtsTextSegmenter.segment(blocks).isEmpty())
        assertTrue(TtsTextSegmenter.segment(emptyList()).isEmpty())
    }
}
