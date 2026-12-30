package com.zenkit.reader.domain.content

import com.zenkit.reader.domain.text.Paragraphs

enum class BlockAlign { START, CENTER, END, JUSTIFY }

/** 单个文本块的排版样式（EPUB 解析出的标题 / 居中 / 强调等，TXT 使用默认值）。 */
data class BlockStyle(
    val relativeSize: Float = 1f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val align: BlockAlign = BlockAlign.START,
    /** CSS text-indent 的 em 值；null 表示未指定，由全局「首行缩进」开关决定。 */
    val indentEm: Float? = null,
)

/** 阅读页内容块：文本或图片，按顺序组成一章。startOffset 为章节内单调递增的字符偏移。 */
sealed interface ContentBlock {
    val index: Int
    val startOffset: Int

    data class Text(
        override val index: Int,
        override val startOffset: Int,
        val text: String,
        val style: BlockStyle = BlockStyle(),
    ) : ContentBlock

    data class Image(
        override val index: Int,
        override val startOffset: Int,
        val resource: String,
        val alt: String = "",
        val width: Int = 0,
        val height: Int = 0,
    ) : ContentBlock
}

/** 一章解析后的内容：块列表与用于进度的总字符数。 */
data class ChapterContent(
    val blocks: List<ContentBlock>,
    val charCount: Int,
) {
    companion object {
        /** 把 TXT 章节文本转换为统一的文本块列表。 */
        fun fromPlainText(text: String): ChapterContent {
            val blocks = Paragraphs.split(text).map { paragraph ->
                ContentBlock.Text(
                    index = paragraph.index,
                    startOffset = paragraph.startOffset,
                    text = paragraph.text,
                )
            }
            return ChapterContent(blocks = blocks, charCount = text.length)
        }
    }
}

/** 正文与 EPUB 样式共用的排版尺寸计算。 */
object ContentTypography {
    const val MIN_RELATIVE_SIZE = 0.6f
    const val MAX_RELATIVE_SIZE = 2.5f

    fun relativeSize(style: BlockStyle): Float = style.relativeSize.coerceIn(MIN_RELATIVE_SIZE, MAX_RELATIVE_SIZE)

    fun fontSizePx(style: BlockStyle, bodyFontSizePx: Float): Float = bodyFontSizePx * relativeSize(style)

    fun lineHeightPx(style: BlockStyle, bodyFontSizePx: Float, lineHeightMultiplier: Float): Float =
        fontSizePx(style, bodyFontSizePx) * lineHeightMultiplier

    /** 首行缩进：CSS 指定 em 优先；否则正文段落受全局开关控制，缩进 2 个正文字。 */
    fun firstLineIndentPx(style: BlockStyle, bodyFontSizePx: Float, indentBody: Boolean): Float {
        val cssIndent = style.indentEm
        if (cssIndent != null) return cssIndent.coerceIn(0f, 8f) * fontSizePx(style, bodyFontSizePx)
        if (!indentBody) return 0f
        if (relativeSize(style) != 1f || style.align == BlockAlign.CENTER || style.align == BlockAlign.END) return 0f
        return 2f * fontSizePx(style, bodyFontSizePx)
    }

    /** 标题类文本块的段前段后距略大。 */
    fun paragraphSpacingPx(style: BlockStyle, paragraphSpacingPx: Float): Float =
        if (relativeSize(style) > 1.1f) paragraphSpacingPx * 1.2f else paragraphSpacingPx
}

/** 按字符偏移从内容块列表中定位摘录、范围与结束位置。 */
object ContentOutline {
    fun endOffset(blocks: List<ContentBlock>): Int = blocks.maxOfOrNull { block ->
        when (block) {
            is ContentBlock.Text -> block.startOffset + block.text.length
            is ContentBlock.Image -> block.startOffset + 1
        }
    } ?: 0

    fun clampOffset(blocks: List<ContentBlock>, offset: Int): Int {
        val end = endOffset(blocks)
        if (end <= 0) return 0
        return offset.coerceIn(0, end)
    }

    fun excerptAt(blocks: List<ContentBlock>, offset: Int): String {
        if (blocks.isEmpty()) return ""
        val block = blocks.lastOrNull { it.startOffset <= offset } ?: blocks.first()
        return when (block) {
            is ContentBlock.Text -> {
                val within = (offset - block.startOffset).coerceIn(0, block.text.length)
                val slice = block.text.substring(within).ifBlank { block.text }
                Paragraphs.excerpt(slice)
            }
            is ContentBlock.Image -> Paragraphs.excerpt(block.alt.ifBlank { "［插图］" })
        }
    }
}
