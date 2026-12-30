package com.zenkit.reader.domain.pagination

import com.zenkit.reader.domain.content.BlockAlign
import com.zenkit.reader.domain.content.BlockStyle
import com.zenkit.reader.domain.content.ContentBlock
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PaginatorTest {
    private fun fixedWidthBreaker(
        charWidthPx: Float = 10f,
        specs: MutableList<LineSpec>? = null,
    ): LineBreaker = LineBreaker { text, spec, maxWidthPx ->
        specs?.add(spec)
        val lines = ArrayList<MeasuredLine>()
        var start = 0
        var lineIndex = 0
        var available = (maxWidthPx - spec.firstLineIndentPx).coerceAtLeast(charWidthPx)
        while (start < text.length) {
            val perLine = maxOf(1, floor(available / charWidthPx).toInt()).coerceAtMost(text.length - start)
            lines.add(MeasuredLine(start = start, end = start + perLine, lineIndex = lineIndex++))
            start += perLine
            available = maxWidthPx
        }
        lines
    }

    private fun spec(
        width: Float = 40f,
        height: Float = 40f,
        paragraphSpacing: Float = 0f,
        indent: Boolean = false,
    ) = LayoutSpec(
        pageWidthPx = width,
        pageHeightPx = height,
        bodyFontSizePx = 10f,
        lineHeightMultiplier = 1.5f,
        paragraphSpacingPx = paragraphSpacing,
        firstLineIndent = indent,
    )

    private fun text(index: Int, start: Int, value: String, style: BlockStyle = BlockStyle()) =
        ContentBlock.Text(index = index, startOffset = start, text = value, style = style)

    @Test
    fun paginatesWholeParagraphsIntoPages() {
        val blocks = listOf(text(0, 0, "aaaaaa"), text(1, 6, "bbbbbb"))
        val pages = Paginator(fixedWidthBreaker()).paginate(blocks, spec())

        assertEquals(2, pages.size)
        val first = pages[0].elements.single() as PageElement.TextSegment
        assertEquals(PageElement.TextSegment(0, 0, 6, startLine = 0, lineCount = 2, heightPx = 30f), first)
        assertEquals(0, pages[0].startOffset)
        assertEquals(6, pages[0].endOffset)

        val second = pages[1].elements.single() as PageElement.TextSegment
        assertEquals(PageElement.TextSegment(1, 0, 6, startLine = 0, lineCount = 2, heightPx = 30f), second)
        assertEquals(6, pages[1].startOffset)
        assertEquals(12, pages[1].endOffset)
    }

    @Test
    fun longParagraphCarriesStartLineAcrossPages() {
        val pages = Paginator(fixedWidthBreaker()).paginate(listOf(text(0, 0, "a".repeat(12))), spec())

        assertEquals(2, pages.size)
        val first = pages[0].elements.single() as PageElement.TextSegment
        assertEquals(0, first.start)
        assertEquals(8, first.end)
        assertEquals(0, first.startLine)
        assertEquals(2, first.lineCount)
        assertEquals(30f, first.heightPx)

        val second = pages[1].elements.single() as PageElement.TextSegment
        assertEquals(8, second.start)
        assertEquals(12, second.end)
        assertEquals(2, second.startLine)
        assertEquals(1, second.lineCount)
        assertEquals(15f, second.heightPx)

        assertEquals(0, pages[0].startOffset)
        assertEquals(8, pages[0].endOffset)
        assertEquals(8, pages[1].startOffset)
        assertEquals(12, pages[1].endOffset)
    }

    @Test
    fun paragraphSpacingStaysWithFollowingParagraph() {
        val blocks = listOf(text(0, 0, "aaaa"), text(1, 4, "bbbb"))
        val pages = Paginator(fixedWidthBreaker()).paginate(blocks, spec(height = 100f, paragraphSpacing = 10f))

        assertEquals(1, pages.size)
        val segments = pages[0].elements.filterIsInstance<PageElement.TextSegment>()
        assertEquals(2, segments.size)
        assertEquals(0f, segments[0].spacingBeforePx)
        assertEquals(15f, segments[0].heightPx)
        assertEquals(10f, segments[1].spacingBeforePx)
        assertEquals(15f, segments[1].heightPx)
    }

    @Test
    fun spacingIsDroppedWhenParagraphMovesToNextPage() {
        val blocks = listOf(text(0, 0, "aaaaaa"), text(1, 6, "bbbb"))
        val pages = Paginator(fixedWidthBreaker()).paginate(blocks, spec(height = 40f, paragraphSpacing = 10f))

        assertEquals(2, pages.size)
        val next = pages[1].elements.single() as PageElement.TextSegment
        assertEquals(0f, next.spacingBeforePx)
        assertEquals(15f, next.heightPx)
    }

    @Test
    fun firstLineIndentShrinksOnlyTheFirstLine() {
        val specs = ArrayList<LineSpec>()
        val pages = Paginator(fixedWidthBreaker(specs = specs)).paginate(
            listOf(text(0, 0, "abcdef")),
            spec(height = 100f, indent = true),
        )

        assertEquals(20f, specs.single().firstLineIndentPx)
        val segment = pages.single().elements.single() as PageElement.TextSegment
        assertEquals(0, segment.start)
        assertEquals(6, segment.end)
        assertEquals(2, segment.lineCount)
        assertEquals(30f, segment.heightPx)
    }

    @Test
    fun headingStyleControlsSpecAndSpacing() {
        val specs = ArrayList<LineSpec>()
        val heading = text(0, 0, "标题", BlockStyle(relativeSize = 2f, bold = true, align = BlockAlign.CENTER))
        val body = text(1, 2, "正文")
        val pages = Paginator(fixedWidthBreaker(specs = specs)).paginate(
            listOf(heading, body),
            spec(height = 200f, paragraphSpacing = 10f, indent = true),
        )

        assertEquals(2, specs.size)
        val headingSpec = specs[0]
        assertEquals(20f, headingSpec.fontSizePx)
        assertEquals(30f, headingSpec.lineHeightPx)
        assertTrue(headingSpec.bold)
        assertEquals(BlockAlign.CENTER, headingSpec.align)
        assertEquals(0f, headingSpec.firstLineIndentPx)
        assertEquals(20f, specs[1].firstLineIndentPx)

        val segments = pages.single().elements.filterIsInstance<PageElement.TextSegment>()
        assertEquals(30f, segments[0].heightPx)
        assertEquals(10f, segments[1].spacingBeforePx)
        assertEquals(15f, segments[1].heightPx)
    }

    @Test
    fun imagesScaleToWidthAndMaxHeightAndWrapPages() {
        val blocks = listOf(
            text(0, 0, "aaaa"),
            ContentBlock.Image(index = 1, startOffset = 4, resource = "OEBPS/Images/pic.png", width = 100, height = 200),
            ContentBlock.Image(index = 2, startOffset = 5, resource = "OEBPS/Images/next.png", width = 50, height = 50),
        )
        val pages = Paginator(fixedWidthBreaker()).paginate(blocks, spec(width = 100f, height = 100f))

        assertEquals(2, pages.size)
        val textSegment = pages[0].elements[0] as PageElement.TextSegment
        assertEquals(15f, textSegment.heightPx)
        val tall = pages[0].elements[1] as PageElement.Image
        assertEquals(1, tall.blockIndex)
        assertEquals("OEBPS/Images/pic.png", tall.resource)
        assertEquals(82f, tall.heightPx)
        assertEquals(0f, tall.spacingBeforePx)
        val square = pages[1].elements.single() as PageElement.Image
        assertEquals(2, square.blockIndex)
        assertEquals(82f, square.heightPx)

        assertEquals(0, pages[0].startOffset)
        assertEquals(5, pages[0].endOffset)
        assertEquals(5, pages[1].startOffset)
        assertEquals(6, pages[1].endOffset)
        assertEquals(0, Paginator.pageForOffset(pages, 4))
        assertEquals(1, Paginator.pageForOffset(pages, 5))
    }

    @Test
    fun imageUsesFallbackRatioWhenDimensionsUnknown() {
        val image = ContentBlock.Image(index = 0, startOffset = 0, resource = "a.png")
        val pages = Paginator(fixedWidthBreaker()).paginate(listOf(image), spec(width = 100f, height = 200f))

        val element = pages.single().elements.single() as PageElement.Image
        assertEquals(140f, element.heightPx)
        assertEquals(0, pages.single().startOffset)
        assertEquals(1, pages.single().endOffset)
    }

    @Test
    fun pageForOffsetHandlesBoundariesAndMissingPages() {
        val blocks = listOf(text(0, 0, "aaaaaa"), text(1, 6, "bbbbbb"))
        val pages = Paginator(fixedWidthBreaker()).paginate(blocks, spec())

        assertEquals(0, Paginator.pageForOffset(pages, -5))
        assertEquals(0, Paginator.pageForOffset(pages, 0))
        assertEquals(0, Paginator.pageForOffset(pages, 5))
        assertEquals(1, Paginator.pageForOffset(pages, 6))
        assertEquals(1, Paginator.pageForOffset(pages, 999))
        assertEquals(0, Paginator.pageForOffset(emptyList(), 3))
    }

    @Test
    fun emptyInputOrZeroViewportYieldsNoPages() {
        val paginator = Paginator(fixedWidthBreaker())
        assertTrue(paginator.paginate(emptyList(), spec()).isEmpty())
        assertTrue(paginator.paginate(listOf(text(0, 0, "abc")), spec(width = 0f)).isEmpty())
        assertTrue(paginator.paginate(listOf(text(0, 0, "abc")), spec(height = 0f)).isEmpty())
        assertTrue(paginator.paginate(listOf(text(0, 0, "")), spec()).isEmpty())
    }

    @Test
    fun pageOffsetsAreContiguousAcrossManyPages() {
        val blocks = listOf(
            text(0, 0, "a".repeat(30)),
            ContentBlock.Image(index = 1, startOffset = 30, resource = "pic.png", width = 100, height = 100),
            text(2, 31, "b".repeat(25)),
        )
        val pages = Paginator(fixedWidthBreaker()).paginate(blocks, spec(height = 50f, paragraphSpacing = 4f))

        assertTrue(pages.size > 2)
        assertEquals(pages.indices.toList(), pages.map { it.index })
        assertEquals(0, pages.first().startOffset)
        pages.zipWithNext().forEach { (current, next) ->
            assertEquals(current.endOffset, next.startOffset)
            assertTrue(current.endOffset > current.startOffset)
        }
        assertEquals(56, pages.last().endOffset)
        pages.forEach { page ->
            assertNotNull(page.elements.firstOrNull())
        }
    }
}
