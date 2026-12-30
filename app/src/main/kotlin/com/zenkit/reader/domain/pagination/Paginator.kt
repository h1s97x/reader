package com.zenkit.reader.domain.pagination

import com.zenkit.reader.domain.content.BlockAlign
import com.zenkit.reader.domain.content.BlockStyle
import com.zenkit.reader.domain.content.ContentBlock
import com.zenkit.reader.domain.content.ContentOutline
import com.zenkit.reader.domain.content.ContentTypography

/** 行拆分器需要的一次行排版参数（像素单位，由界面层按当前字体 / 字号 / 行距生成）。 */
data class LineSpec(
    val fontSizePx: Float,
    val lineHeightPx: Float,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val firstLineIndentPx: Float = 0f,
    val align: BlockAlign = BlockAlign.START,
)

/** 一行文本在原始文本中的 [start, end) 字符区间，lineIndex 为该行在整块排版中的行号。 */
data class MeasuredLine(val start: Int, val end: Int, val lineIndex: Int = 0)

fun interface LineBreaker {
    fun breakLines(text: String, spec: LineSpec, maxWidthPx: Float): List<MeasuredLine>
}

/** 分页视口与排版参数（全部为像素）。 */
data class LayoutSpec(
    val pageWidthPx: Float,
    val pageHeightPx: Float,
    val bodyFontSizePx: Float,
    val lineHeightMultiplier: Float,
    val paragraphSpacingPx: Float,
    val firstLineIndent: Boolean,
    val maxImageHeightFraction: Float = 0.82f,
)

fun LayoutSpec.lineSpec(style: BlockStyle, applyIndent: Boolean = true): LineSpec = LineSpec(
    fontSizePx = ContentTypography.fontSizePx(style, bodyFontSizePx),
    lineHeightPx = ContentTypography.lineHeightPx(style, bodyFontSizePx, lineHeightMultiplier),
    bold = style.bold,
    italic = style.italic,
    underline = style.underline,
    firstLineIndentPx = if (applyIndent) {
        ContentTypography.firstLineIndentPx(style, bodyFontSizePx, firstLineIndent)
    } else {
        0f
    },
    align = style.align,
)

/** 一页里的元素：一段连续文本（同一内容块内的若干行）或一张图片。 */
sealed interface PageElement {
    val blockIndex: Int
    val heightPx: Float

    data class TextSegment(
        override val blockIndex: Int,
        val start: Int,
        val end: Int,
        val startLine: Int,
        val lineCount: Int,
        override val heightPx: Float,
        val spacingBeforePx: Float = 0f,
    ) : PageElement

    data class Image(
        override val blockIndex: Int,
        val resource: String,
        override val heightPx: Float,
        val spacingBeforePx: Float = 0f,
    ) : PageElement
}

/** 章内一页：元素列表与页内字符范围 [startOffset, endOffset)。 */
data class Page(
    val index: Int,
    val elements: List<PageElement>,
    val startOffset: Int,
    val endOffset: Int,
)

/**
 * 中文分页引擎：按块测量行、按页高切分，行不跨页（图片也整张放置）。
 * 纯 Kotlin 实现，行拆分通过 [LineBreaker] 注入，JVM 单测使用固定字宽的假拆分器。
 */
class Paginator(
    private val lineBreaker: LineBreaker,
    private val imageAspectRatio: (ContentBlock.Image) -> Float = ::defaultAspectRatio,
) {
    fun paginate(blocks: List<ContentBlock>, layout: LayoutSpec): List<Page> {
        if (blocks.isEmpty() || layout.pageWidthPx <= 0f || layout.pageHeightPx <= 0f) return emptyList()
        val pages = ArrayList<Page>()
        val elements = ArrayList<PageElement>()
        var usedHeight = 0f
        var pageOpen = false
        var pageStartOffset = 0

        var segBlockIndex = -1
        var segLineHeight = 0f
        var segStart = 0
        var segEnd = 0
        var segStartLine = 0
        var segLines = 0
        var segSpacingBefore = 0f

        fun hasContent(): Boolean = pageOpen && (elements.isNotEmpty() || segLines > 0)

        fun closeSegment() {
            if (segLines > 0) {
                elements.add(
                    PageElement.TextSegment(
                        blockIndex = segBlockIndex,
                        start = segStart,
                        end = segEnd,
                        startLine = segStartLine,
                        lineCount = segLines,
                        heightPx = segLines * segLineHeight,
                        spacingBeforePx = segSpacingBefore,
                    ),
                )
                segLines = 0
                segSpacingBefore = 0f
            }
        }

        fun endPage() {
            if (!pageOpen) return
            closeSegment()
            if (elements.isNotEmpty()) {
                pages.add(
                    Page(
                        index = pages.size,
                        elements = elements.toList(),
                        startOffset = pageStartOffset,
                        endOffset = pageStartOffset,
                    ),
                )
            }
            elements.clear()
            usedHeight = 0f
            pageOpen = false
        }

        fun openPage(offset: Int) {
            pageStartOffset = offset
            pageOpen = true
        }

        blocks.forEach { block ->
            when (block) {
                is ContentBlock.Text -> {
                    val spec = layout.lineSpec(block.style)
                    val lines = lineBreaker.breakLines(block.text, spec, layout.pageWidthPx)
                        .mapNotNull { line ->
                            val start = line.start.coerceIn(0, block.text.length)
                            val end = line.end.coerceIn(start, block.text.length)
                            if (end > start) Triple(start, end, line.lineIndex) else null
                        }
                    if (lines.isEmpty()) return@forEach
                    val lineHeight = spec.lineHeightPx
                    val spacing = ContentTypography.paragraphSpacingPx(block.style, layout.paragraphSpacingPx)
                    var blockSpacingPending = 0f
                    if (hasContent()) {
                        if (usedHeight + spacing + lineHeight <= layout.pageHeightPx + EPSILON) {
                            usedHeight += spacing
                            blockSpacingPending = spacing
                        } else {
                            endPage()
                        }
                    }
                    lines.forEach { (lineStart, lineEnd, lineIndex) ->
                        if (hasContent() && usedHeight + lineHeight > layout.pageHeightPx + EPSILON) {
                            endPage()
                        }
                        if (!pageOpen) openPage(block.startOffset + lineStart)
                        if (segLines == 0) {
                            segBlockIndex = block.index
                            segLineHeight = lineHeight
                            segStart = lineStart
                            segStartLine = lineIndex
                            segSpacingBefore = blockSpacingPending
                            blockSpacingPending = 0f
                        }
                        segEnd = lineEnd
                        segLines++
                        usedHeight += lineHeight
                    }
                    closeSegment()
                }

                is ContentBlock.Image -> {
                    val ratio = imageAspectRatio(block).takeIf { it.isFinite() && it > 0f } ?: DEFAULT_IMAGE_RATIO
                    val maxHeight = layout.pageHeightPx * layout.maxImageHeightFraction.coerceIn(0.2f, 1f)
                    val height = minOf(layout.pageWidthPx * ratio, maxHeight).coerceAtLeast(1f)
                    val spacing = layout.paragraphSpacingPx
                    var spacingBefore = 0f
                    closeSegment()
                    if (hasContent()) {
                        if (usedHeight + spacing + height <= layout.pageHeightPx + EPSILON) {
                            usedHeight += spacing
                            spacingBefore = spacing
                        } else {
                            endPage()
                        }
                    }
                    if (!pageOpen) openPage(block.startOffset)
                    elements.add(PageElement.Image(block.index, block.resource, height, spacingBefore))
                    usedHeight += height
                }
            }
        }
        endPage()
        if (pages.isEmpty()) return emptyList()
        val contentEnd = maxOf(ContentOutline.endOffset(blocks), pages.last().startOffset + 1)
        return pages.mapIndexed { i, page ->
            val nextStart = pages.getOrNull(i + 1)?.startOffset ?: contentEnd
            page.copy(endOffset = maxOf(nextStart, page.startOffset + 1))
        }
    }

    companion object {
        private const val EPSILON = 0.5f
        private const val DEFAULT_IMAGE_RATIO = 1.4f

        private fun defaultAspectRatio(image: ContentBlock.Image): Float =
            if (image.width > 0 && image.height > 0) image.height.toFloat() / image.width.toFloat() else DEFAULT_IMAGE_RATIO

        /** 找到包含指定字符偏移的页：最后一个 startOffset <= offset 的页。 */
        fun pageForOffset(pages: List<Page>, offset: Int): Int {
            if (pages.isEmpty()) return 0
            var low = 0
            var high = pages.lastIndex
            var answer = 0
            while (low <= high) {
                val mid = (low + high) ushr 1
                if (pages[mid].startOffset <= offset) {
                    answer = mid
                    low = mid + 1
                } else {
                    high = mid - 1
                }
            }
            return answer.coerceIn(0, pages.lastIndex)
        }
    }
}
