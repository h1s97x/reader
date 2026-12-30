package com.zenkit.reader.domain.content

import com.zenkit.reader.domain.pagination.LayoutSpec
import com.zenkit.reader.domain.pagination.lineSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ContentBlockTest {
    @Test
    fun relativeSizeIsClamped() {
        assertEquals(0.6f, ContentTypography.relativeSize(BlockStyle(relativeSize = 0.1f)))
        assertEquals(2.5f, ContentTypography.relativeSize(BlockStyle(relativeSize = 4f)))
        assertEquals(1.5f, ContentTypography.relativeSize(BlockStyle(relativeSize = 1.5f)))
    }

    @Test
    fun fontSizeAndLineHeightFollowStyle() {
        val style = BlockStyle(relativeSize = 1.5f)
        assertEquals(27f, ContentTypography.fontSizePx(style, bodyFontSizePx = 18f))
        assertEquals(48.6f, ContentTypography.lineHeightPx(style, bodyFontSizePx = 18f, lineHeightMultiplier = 1.8f), 0.001f)
    }

    @Test
    fun firstLineIndentHonoursCssThenToggle() {
        val body = BlockStyle()
        assertEquals(20f, ContentTypography.firstLineIndentPx(body, bodyFontSizePx = 10f, indentBody = true))
        assertEquals(0f, ContentTypography.firstLineIndentPx(body, bodyFontSizePx = 10f, indentBody = false))

        val cssIndent = BlockStyle(indentEm = 3f)
        assertEquals(30f, ContentTypography.firstLineIndentPx(cssIndent, bodyFontSizePx = 10f, indentBody = false))
        assertEquals(0f, ContentTypography.firstLineIndentPx(BlockStyle(indentEm = 0f), bodyFontSizePx = 10f, indentBody = true))

        val heading = BlockStyle(relativeSize = 1.75f)
        assertEquals(0f, ContentTypography.firstLineIndentPx(heading, bodyFontSizePx = 10f, indentBody = true))

        val centered = BlockStyle(align = BlockAlign.CENTER)
        assertEquals(0f, ContentTypography.firstLineIndentPx(centered, bodyFontSizePx = 10f, indentBody = true))

        val huge = BlockStyle(indentEm = 99f)
        assertEquals(80f, ContentTypography.firstLineIndentPx(huge, bodyFontSizePx = 10f, indentBody = false))
    }

    @Test
    fun paragraphSpacingIsLargerForHeadings() {
        assertEquals(8f, ContentTypography.paragraphSpacingPx(BlockStyle(), 8f))
        assertEquals(9.6f, ContentTypography.paragraphSpacingPx(BlockStyle(relativeSize = 1.3f), 8f))
    }

    @Test
    fun layoutLineSpecCarriesStyleFields() {
        val layout = LayoutSpec(
            pageWidthPx = 100f,
            pageHeightPx = 200f,
            bodyFontSizePx = 10f,
            lineHeightMultiplier = 1.5f,
            paragraphSpacingPx = 0f,
            firstLineIndent = true,
        )
        val style = BlockStyle(
            relativeSize = 1.5f,
            bold = true,
            italic = true,
            underline = true,
            align = BlockAlign.END,
            indentEm = 2f,
        )
        val lineSpec = layout.lineSpec(style)
        assertEquals(15f, lineSpec.fontSizePx)
        assertEquals(22.5f, lineSpec.lineHeightPx)
        assertTrue(lineSpec.bold && lineSpec.italic && lineSpec.underline)
        assertEquals(BlockAlign.END, lineSpec.align)
        assertEquals(30f, lineSpec.firstLineIndentPx)
        assertEquals(0f, layout.lineSpec(style, applyIndent = false).firstLineIndentPx)
    }

    @Test
    fun outlineComputesEndClampAndExcerpt() {
        val blocks = listOf(
            ContentBlock.Text(index = 0, startOffset = 0, text = "第一段内容"),
            ContentBlock.Image(index = 1, startOffset = 5, resource = "a.png", alt = "插图说明"),
            ContentBlock.Text(index = 2, startOffset = 6, text = "第二段内容"),
        )
        assertEquals(11, ContentOutline.endOffset(blocks))
        assertEquals(0, ContentOutline.clampOffset(blocks, -3))
        assertEquals(11, ContentOutline.clampOffset(blocks, 99))
        assertEquals("第一段内容", ContentOutline.excerptAt(blocks, 0))
        assertEquals("第二段内容", ContentOutline.excerptAt(blocks, 6))
        assertEquals("插图说明", ContentOutline.excerptAt(blocks, 5))
        assertEquals(0, ContentOutline.endOffset(emptyList()))
        assertEquals(0, ContentOutline.clampOffset(emptyList(), 5))
        assertEquals("", ContentOutline.excerptAt(emptyList(), 0))
    }

    @Test
    fun imageWithoutAltFallsBackInExcerpt() {
        val blocks = listOf(ContentBlock.Image(index = 0, startOffset = 0, resource = "a.png"))
        assertEquals("［插图］", ContentOutline.excerptAt(blocks, 0))
    }

    @Test
    fun plainTextBuildsIndexedBlocks() {
        val content = ChapterContent.fromPlainText("第一段。\n\n第二段。\n")
        assertEquals(2, content.blocks.size)
        val first = content.blocks[0] as ContentBlock.Text
        val second = content.blocks[1] as ContentBlock.Text
        assertEquals(0, first.index)
        assertEquals("第一段。", first.text)
        assertEquals(1, second.index)
        assertEquals("第二段。", second.text)
        assertEquals(6, second.startOffset)
    }
}
