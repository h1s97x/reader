package com.zenkit.reader.domain.online

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.regex.PatternSyntaxException

/**
 * 选择器求值：支持 CSS（可带 @attr 属性后缀，如 a@href、img@data-src）与 regex:<正则>（作用于原始 HTML，
 * 优先取捕获组 1，否则取整个匹配）。列表选择器仅支持 CSS；正文在 CSS 选中容器上做清洗与分段。
 */
internal object SourceSelectors {
    private val ATTR_NAME = Regex("[A-Za-z_][A-Za-z0-9_:-]*")
    private val WHITESPACE = Regex("[\\s\\u3000]+")

    private sealed interface Parsed {
        data class Css(val css: String, val attr: String?) : Parsed

        data class RegexSel(val regex: Regex) : Parsed
    }

    fun validate(raw: String, allowRegex: Boolean, path: String): String? =
        validateInternal(raw, allowRegex, allowAttr = true, path = path)

    fun validatePlain(raw: String, allowRegex: Boolean, path: String): String? =
        validateInternal(raw, allowRegex, allowAttr = false, path = path)

    private fun validateInternal(raw: String, allowRegex: Boolean, allowAttr: Boolean, path: String): String? = try {
        val parsed = parse(raw, allowRegex, path)
        if (!allowAttr && parsed is Parsed.Css && parsed.attr != null) {
            "$path 不支持 @属性 后缀，请使用纯 CSS 选择器"
        } else {
            null
        }
    } catch (e: SourceException) {
        e.message ?: "$path 选择器无效"
    }

    private fun parse(raw: String, allowRegex: Boolean, path: String): Parsed {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) throw SourceException("$path 不能为空")
        if (trimmed.startsWith("regex:")) {
            if (!allowRegex) throw SourceException("$path 仅支持 CSS 选择器")
            val pattern = trimmed.substring("regex:".length).trim()
            if (pattern.isEmpty()) throw SourceException("$path 的正则表达式为空")
            val regex = try {
                Regex(pattern)
            } catch (e: PatternSyntaxException) {
                throw SourceException("$path 的正则表达式无效：${e.description}")
            }
            return Parsed.RegexSel(regex)
        }
        val at = trimmed.lastIndexOf('@')
        val css: String
        var attr: String? = null
        if (at > 0) {
            val candidate = trimmed.substring(at + 1).trim()
            if (candidate.isNotEmpty() && ATTR_NAME.matches(candidate)) {
                css = trimmed.substring(0, at).trim()
                attr = candidate
            } else {
                css = trimmed
            }
        } else {
            css = trimmed
        }
        if (css.isEmpty()) throw SourceException("$path 缺少 CSS 选择器")
        try {
            Jsoup.parse("<div></div>").select(css)
        } catch (e: Exception) {
            throw SourceException("$path 的 CSS 选择器无效：$css（${e.message ?: "语法错误"}）")
        }
        return Parsed.Css(css, attr)
    }

    private fun selectFirst(root: Element, css: String): Element? {
        val found = root.selectFirst(css)
        if (found != null) return found
        return if (root.`is`(css)) root else null
    }

    private fun cleanText(value: String): String = value.replace(WHITESPACE, " ").trim()

    private fun fragmentToText(raw: String): String {
        val decoded = if (raw.indexOf('<') >= 0 || raw.indexOf('&') >= 0) {
            Jsoup.parseBodyFragment(raw).text()
        } else {
            raw
        }
        return cleanText(decoded)
    }

    /** 从元素（或原始 HTML）按选择器提取文本；未匹配返回 null。 */
    fun firstText(html: String, root: Element, selector: String, path: String): String? {
        if (selector.isBlank()) return null
        return when (val parsed = parse(selector, allowRegex = true, path = path)) {
            is Parsed.Css -> {
                val el = selectFirst(root, parsed.css) ?: return null
                val value = if (parsed.attr != null) el.attr(parsed.attr) else el.text()
                cleanText(value).ifBlank { null }
            }
            is Parsed.RegexSel -> {
                val match = parsed.regex.find(html) ?: return null
                val group = if (match.groupValues.size > 1 && match.groupValues[1].isNotEmpty()) {
                    match.groupValues[1]
                } else {
                    match.value
                }
                fragmentToText(group).ifBlank { null }
            }
        }
    }

    /**
     * 提取链接 / 封面地址。selector 未显式带 @attr 时依次尝试 defaultAttrs。
     * required = true 时未匹配或地址非法直接抛 SourceException；可选地址返回 null。
     */
    fun firstUrl(
        html: String,
        root: Element,
        baseUrl: String,
        selector: String,
        defaultAttrs: List<String>,
        required: Boolean,
        path: String,
    ): String? {
        if (selector.isBlank()) {
            if (required) throw SourceException("$path 规则为空")
            return null
        }
        val raw: String? = when (val parsed = parse(selector, allowRegex = true, path = path)) {
            is Parsed.Css -> {
                val el = selectFirst(root, parsed.css) ?: return null
                if (parsed.attr != null) {
                    el.attr(parsed.attr)
                } else {
                    defaultAttrs.firstNotNullOfOrNull { key -> el.attr(key).takeIf { it.isNotBlank() } }
                }
            }
            is Parsed.RegexSel -> {
                val match = parsed.regex.find(html) ?: return null
                val group = if (match.groupValues.size > 1 && match.groupValues[1].isNotEmpty()) {
                    match.groupValues[1]
                } else {
                    match.value
                }
                fragmentToText(group)
            }
        }
        if (raw.isNullOrBlank()) {
            if (required) throw SourceException("$path 未匹配到有效地址")
            return null
        }
        return if (required) {
            SourceTemplates.resolveHttpUrl(baseUrl, raw, path)
        } else {
            runCatching { SourceTemplates.resolveHttpUrl(baseUrl, raw, path) }.getOrNull()
        }
    }

    fun selectList(doc: Document, listSelector: String, path: String): List<Element> {
        val parsed = parse(listSelector, allowRegex = false, path = path) as Parsed.Css
        if (parsed.attr != null) throw SourceException("$path 不能带 @属性 后缀")
        return doc.select(parsed.css)
    }

    /** 按正文规则从已解析的文档中提取清洗后的段落列表。 */
    fun extractContent(doc: Document, html: String, rule: SourceContentRule, path: String = "content"): List<String> {
        val container: Element = when (val parsed = parse(rule.selector, allowRegex = true, path = "$path.selector")) {
            is Parsed.Css -> {
                if (parsed.attr != null) throw SourceException("$path.selector 不能带 @属性 后缀")
                doc.selectFirst(parsed.css) ?: return emptyList()
            }
            is Parsed.RegexSel -> {
                val match = parsed.regex.find(html) ?: return emptyList()
                val group = if (match.groupValues.size > 1 && match.groupValues[1].isNotEmpty()) {
                    match.groupValues[1]
                } else {
                    match.value
                }
                if (group.isBlank()) return emptyList()
                Jsoup.parse(group, doc.baseUri()).body()
            }
        }
        container.select("script, style, noscript").remove()
        for (raw in rule.remove) {
            val parsed = parse(raw, allowRegex = false, path = "$path.remove") as Parsed.Css
            container.select(parsed.css).remove()
        }
        val rawParagraphs: List<String> = if (rule.paragraph.isNotBlank()) {
            val parsed = parse(rule.paragraph, allowRegex = false, path = "$path.paragraph") as Parsed.Css
            container.select(parsed.css).map { it.text() }
        } else {
            val paragraphs = container.select("p")
            if (paragraphs.isNotEmpty()) {
                paragraphs.map { it.text() }
            } else {
                container.wholeText().split('\n')
            }
        }
        val replacements = rule.replacements.map { SourceReplacement(it.pattern, it.replacement) }
        val compiled = runCatching { replacements.map { Regex(it.pattern) to it.replacement } }.getOrElse {
            throw SourceException("$path.replacements 的正则表达式无效")
        }
        val result = ArrayList<String>()
        for (raw in rawParagraphs) {
            var text = raw
            for ((regex, replacement) in compiled) {
                text = regex.replace(text, replacement)
            }
            val cleaned = cleanText(text)
            if (cleaned.isNotEmpty()) result.add(cleaned)
        }
        return result
    }

    fun extractNextPage(html: String, doc: Document, baseUrl: String, selector: String): String? =
        firstUrl(
            html = html,
            root = doc,
            baseUrl = baseUrl,
            selector = selector,
            defaultAttrs = listOf("href"),
            required = false,
            path = "下一页",
        )
}
