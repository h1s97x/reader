package com.zenkit.reader.domain.epub

import com.zenkit.reader.domain.content.BlockAlign
import com.zenkit.reader.domain.content.BlockStyle
import com.zenkit.reader.domain.content.ContentBlock
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * 把 XHTML 章节内容转换为阅读页内容块：
 * 保留标题、段落、基础 CSS（字重 / 斜体 / 对齐 / 缩进 / 字号 / 下划线 / display:none）与图片；
 * XML 解析失败时退化为宽松的正则文本提取，尽量让坏章节仍可阅读。
 */
internal object EpubContentParser {
    private val SKIP_TAGS = setOf(
        "script", "style", "head", "title", "meta", "link", "rt", "rp", "svg", "noscript", "audio", "video", "object",
    )

    private val BLOCK_TAGS = setOf(
        "p", "div", "section", "article", "header", "footer", "main", "aside", "blockquote", "figure", "figcaption",
        "ul", "ol", "li", "dl", "dt", "dd", "table", "thead", "tbody", "tfoot", "tr", "td", "th", "caption", "pre",
        "h1", "h2", "h3", "h4", "h5", "h6", "center", "address",
    )

    private val HEADING_SIZES = mapOf(
        "h1" to 2.0f,
        "h2" to 1.75f,
        "h3" to 1.5f,
        "h4" to 1.3f,
        "h5" to 1.15f,
        "h6" to 1.05f,
    )

    private val FONT_SIZE_KEYWORDS = mapOf(
        "xx-small" to 0.6f,
        "x-small" to 0.75f,
        "small" to 0.89f,
        "medium" to 1.0f,
        "large" to 1.2f,
        "x-large" to 1.5f,
        "xx-large" to 2.0f,
    )

    private val WHITESPACE = Regex("\\s+")
    private val MULTI_SPACE = Regex(" {2,}")

    private data class StyleState(
        val relativeSize: Float = 1f,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val align: BlockAlign = BlockAlign.START,
        val indentEm: Float? = null,
        val displayNone: Boolean = false,
        val preserveWhitespace: Boolean = false,
    )

    fun parseXhtml(xhtml: String, baseFile: String, archive: EpubArchive): List<ContentBlock> {
        val text = xhtml.removePrefix("\uFEFF")
        val document = runCatching { EpubXml.parse(text) }.getOrNull()
            ?: return parseLenient(text)
        val css = CssSheet()
        document.allElements().forEach { element ->
            when (element.tagName()) {
                "style" -> {
                    val styleText = element.textContent.orEmpty()
                    if (styleText.isNotBlank()) css.add(styleText)
                }
                "link" -> {
                    val rel = element.attrValue("rel").orEmpty().lowercase()
                    val href = element.attrValue("href")
                    if (rel.contains("stylesheet") && !href.isNullOrBlank()) {
                        val resolved = archive.resolve(baseFile, href)
                        if (resolved != null) archive.readText(resolved)?.let { css.add(it) }
                    }
                }
            }
        }
        val builder = Builder(baseFile, archive, css)
        val root = document.allElements().firstOrNull { it.tagName() == "body" } ?: document.documentElement
        if (root != null) {
            builder.processChildren(root, StyleState())
            builder.flush()
        }
        return builder.blocks
    }

    fun parseLenient(xhtml: String): List<ContentBlock> {
        val text = xhtml.removePrefix("\uFEFF")
        var cleaned = text.replace(COMMENT, "")
        cleaned = cleaned.replace(BLOCK_REMOVE, "")
        cleaned = cleaned.replace(BR_OR_BLOCK_END, "\n")
        cleaned = cleaned.replace(TAG, "")
        cleaned = decodeEntities(cleaned)
        val blocks = ArrayList<ContentBlock>()
        var offset = 0
        cleaned.split('\n').forEach { line ->
            val normalized = line.replace(WHITESPACE, " ").trim()
            if (normalized.isNotEmpty()) {
                blocks.add(ContentBlock.Text(index = blocks.size, startOffset = offset, text = normalized))
                offset += normalized.length
            }
        }
        return blocks
    }

    private val COMMENT = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val BLOCK_REMOVE = Regex(
        "(?is)<(script|style|head|title|svg|noscript)\\b[^>]*>.*?</\\1\\s*>",
    )
    private val BR_OR_BLOCK_END = Regex(
        "(?i)<br\\b[^>]*>|</(p|div|h[1-6]|li|tr|section|article|blockquote|pre|figure|figcaption|td|th)\\s*>",
    )
    private val TAG = Regex("(?s)<[^>]+>")
    private val ENTITY_NUM = Regex("&#(x?)([0-9a-fA-F]+);")

    private fun decodeEntities(input: String): String {
        var text = input
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&mdash;", "—")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")
            .replace("&hellip;", "…")
        text = ENTITY_NUM.replace(text) { match ->
            val radix = if (match.groupValues[1].isEmpty()) 10 else 16
            val code = match.groupValues[2].toIntOrNull(radix)
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else match.value
        }
        return text.replace("&amp;", "&")
    }

    private class Builder(
        private val baseFile: String,
        private val archive: EpubArchive,
        private val css: CssSheet,
    ) {
        val blocks = ArrayList<ContentBlock>()
        private var offset = 0
        private val pending = StringBuilder()
        private var pendingStyle: BlockStyle? = null
        private var pendingPreserve = false

        fun processChildren(node: Node, state: StyleState) {
            val children = node.childNodes
            for (i in 0 until children.length) {
                val child = children.item(i)
                when (child.nodeType) {
                    Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> appendText(child.nodeValue.orEmpty(), state)
                    Node.ELEMENT_NODE -> processElement(child as Element, state)
                }
            }
        }

        private fun processElement(element: Element, parent: StyleState) {
            val tag = element.tagName()
            if (tag in SKIP_TAGS) return
            val declarations = css.declarationsFor(element, element.attrValue("style"))
            var state = applyDeclarations(parent, declarations)
            if (state.displayNone) return
            val headingSize = HEADING_SIZES[tag]
            if (headingSize != null) {
                if (!declarations.containsKey("font-size")) {
                    state = state.copy(relativeSize = (parent.relativeSize * headingSize).coerceIn(0.1f, 5f))
                }
                if (!declarations.containsKey("font-weight")) state = state.copy(bold = true)
            }
            state = when (tag) {
                "strong", "b" -> if (declarations.containsKey("font-weight")) state else state.copy(bold = true)
                "em", "i" -> if (declarations.containsKey("font-style")) state else state.copy(italic = true)
                "u", "ins" -> if (declarations.containsKey("text-decoration") || declarations.containsKey("text-decoration-line")) {
                    state
                } else {
                    state.copy(underline = true)
                }
                else -> state
            }
            when {
                tag == "img" -> {
                    flush()
                    addImage(element)
                }
                tag == "br" -> flush()
                tag == "hr" -> Unit
                tag == "pre" -> {
                    flush()
                    processChildren(element, state.copy(preserveWhitespace = true))
                    flush()
                }
                tag in BLOCK_TAGS -> {
                    flush()
                    processChildren(element, state)
                    flush()
                }
                else -> processChildren(element, state)
            }
        }

        private fun addImage(element: Element) {
            val alt = element.attrValue("alt").orEmpty().trim()
            val src = element.attrValue("src")
            if (src.isNullOrBlank()) return
            val resolved = archive.resolve(baseFile, src) ?: return
            blocks.add(
                ContentBlock.Image(
                    index = blocks.size,
                    startOffset = offset,
                    resource = resolved,
                    alt = alt,
                    width = parseDimension(element.attrValue("width")),
                    height = parseDimension(element.attrValue("height")),
                ),
            )
            offset += 1
        }

        private fun appendText(raw: String, state: StyleState) {
            val style = toBlockStyle(state)
            val text = if (state.preserveWhitespace) {
                raw.replace("\r\n", "\n").replace('\r', '\n').replace('\u00A0', ' ')
            } else {
                raw.replace('\u00A0', ' ').replace(WHITESPACE, " ")
            }
            if (text.isEmpty()) return
            if (pending.isNotEmpty() && (pendingStyle != style || pendingPreserve != state.preserveWhitespace)) flush()
            pendingStyle = style
            pendingPreserve = state.preserveWhitespace
            pending.append(text)
        }

        fun flush() {
            if (pending.isEmpty()) return
            val raw = pending.toString()
            val style = pendingStyle ?: BlockStyle()
            val preserve = pendingPreserve
            pending.setLength(0)
            pendingStyle = null
            pendingPreserve = false
            if (preserve) {
                raw.split('\n').forEach { line ->
                    val text = line.trimEnd().trim()
                    if (text.isNotEmpty()) addText(text, style)
                }
            } else {
                val text = raw.replace(MULTI_SPACE, " ").trim()
                if (text.isNotEmpty()) addText(text, style)
            }
        }

        private fun addText(text: String, style: BlockStyle) {
            blocks.add(ContentBlock.Text(index = blocks.size, startOffset = offset, text = text, style = style))
            offset += text.length
        }

        private fun toBlockStyle(state: StyleState): BlockStyle = BlockStyle(
            relativeSize = state.relativeSize.coerceIn(0.1f, 5f),
            bold = state.bold,
            italic = state.italic,
            underline = state.underline,
            align = state.align,
            indentEm = state.indentEm,
        )
    }

    private fun applyDeclarations(parent: StyleState, declarations: Map<String, String>): StyleState {
        var state = parent
        declarations["display"]?.lowercase()?.let { display ->
            if (display == "none") state = state.copy(displayNone = true)
        }
        declarations["font-weight"]?.lowercase()?.let { weight ->
            state = state.copy(
                bold = when {
                    weight == "bold" || weight == "bolder" -> true
                    weight == "normal" || weight == "lighter" -> false
                    else -> weight.toIntOrNull()?.let { it >= 600 } ?: state.bold
                },
            )
        }
        declarations["font-style"]?.lowercase()?.let { style ->
            state = state.copy(
                italic = when {
                    style.startsWith("italic") || style.startsWith("oblique") -> true
                    style == "normal" -> false
                    else -> state.italic
                },
            )
        }
        declarations["text-decoration"]?.lowercase()?.let { decoration ->
            state = state.copy(
                underline = when {
                    decoration.contains("underline") -> true
                    decoration.contains("none") -> false
                    else -> state.underline
                },
            )
        }
        declarations["text-decoration-line"]?.lowercase()?.let { decoration ->
            if (decoration.contains("underline")) state = state.copy(underline = true)
        }
        declarations["text-align"]?.lowercase()?.let { align ->
            val mapped = when (align) {
                "center" -> BlockAlign.CENTER
                "right", "end" -> BlockAlign.END
                "justify" -> BlockAlign.JUSTIFY
                "left", "start" -> BlockAlign.START
                else -> null
            }
            if (mapped != null) state = state.copy(align = mapped)
        }
        declarations["font-size"]?.let { size ->
            parseFontSize(size, state.relativeSize)?.let { state = state.copy(relativeSize = it.coerceIn(0.1f, 5f)) }
        }
        declarations["text-indent"]?.let { indent ->
            parseIndentEm(indent, state.relativeSize)?.let { state = state.copy(indentEm = it) }
        }
        return state
    }

    private fun parseFontSize(raw: String, parentRelative: Float): Float? {
        val value = raw.trim().lowercase()
        if (value.isEmpty()) return null
        FONT_SIZE_KEYWORDS[value]?.let { return it }
        return when {
            value.endsWith("rem") -> value.removeSuffix("rem").toFloatOrNull()
            value.endsWith("em") -> value.removeSuffix("em").toFloatOrNull()?.let { parentRelative * it }
            value.endsWith("%") -> value.removeSuffix("%").toFloatOrNull()?.let { parentRelative * it / 100f }
            value.endsWith("px") -> value.removeSuffix("px").toFloatOrNull()?.let { it / 16f }
            value.endsWith("pt") -> value.removeSuffix("pt").toFloatOrNull()?.let { it / 12f }
            else -> value.toFloatOrNull()?.let { it / 16f }
        }?.takeIf { it.isFinite() && it > 0f }
    }

    private fun parseIndentEm(raw: String, relativeSize: Float): Float? {
        val value = raw.trim().lowercase()
        if (value.isEmpty()) return null
        val em = when {
            value.endsWith("em") -> value.removeSuffix("em").toFloatOrNull()
            value.endsWith("rem") -> value.removeSuffix("rem").toFloatOrNull()?.div(relativeSize.coerceAtLeast(0.1f))
            value.endsWith("px") -> value.removeSuffix("px").toFloatOrNull()?.div(16f * relativeSize.coerceAtLeast(0.1f))
            value.endsWith("pt") -> value.removeSuffix("pt").toFloatOrNull()?.div(12f * relativeSize.coerceAtLeast(0.1f))
            value.endsWith("%") -> value.removeSuffix("%").toFloatOrNull()?.div(100f)?.times(4f)
            else -> value.toFloatOrNull()
        } ?: return null
        if (!em.isFinite()) return null
        return em.coerceIn(0f, 8f)
    }

    private fun parseDimension(raw: String?): Int {
        if (raw.isNullOrBlank()) return 0
        val match = Regex("\\d+").find(raw) ?: return 0
        return match.value.toIntOrNull()?.coerceIn(0, 20_000) ?: 0
    }
}
