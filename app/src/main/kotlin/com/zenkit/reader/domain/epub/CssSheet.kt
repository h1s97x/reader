package com.zenkit.reader.domain.epub

import org.w3c.dom.Element

/** CSS 解析结果，只保留排版相关声明，按选择器匹配度与出现顺序叠加。 */
internal class CssSheet {
    private val rules = ArrayList<CssRule>()
    private var nextOrder = 0

    fun add(cssText: String) {
        val cleaned = cssText.replace(COMMENT, "")
        parseBlock(cleaned, 0, cleaned.length)
    }

    /** 合并匹配样式与内联样式（内联优先级最高）。 */
    fun declarationsFor(element: Element, inlineStyle: String?): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        val matched = rules.mapNotNull { rule ->
            val specificity = rule.matchSpecificity(element) ?: return@mapNotNull null
            specificity to rule
        }.sortedWith(compareBy({ it.first }, { it.second.order }))
        matched.forEach { result.putAll(it.second.declarations) }
        val inline = parseDeclarations(inlineStyle.orEmpty())
        result.putAll(inline)
        return result
    }

    private fun parseBlock(css: String, start: Int, end: Int) {
        var i = start
        while (i < end) {
            val open = css.indexOf('{', i)
            if (open < 0 || open >= end) return
            val selector = css.substring(i, open).trim()
            var depth = 1
            var j = open + 1
            while (j < end && depth > 0) {
                when (css[j]) {
                    '{' -> depth++
                    '}' -> depth--
                }
                j++
            }
            val innerEnd = if (depth == 0) j - 1 else end
            val inner = css.substring(open + 1, innerEnd)
            if (selector.startsWith("@")) {
                val lower = selector.lowercase()
                if (lower.startsWith("@media") || lower.startsWith("@supports")) parseBlock(inner, 0, inner.length)
            } else {
                val declarations = parseDeclarations(inner)
                if (declarations.isNotEmpty()) {
                    selector.split(',').forEach { part ->
                        val trimmed = part.trim()
                        if (trimmed.isNotEmpty()) rules.add(CssRule(trimmed, declarations, nextOrder++))
                    }
                }
            }
            i = j
        }
    }

    companion object {
        private val COMMENT = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL)

        fun parseDeclarations(text: String): Map<String, String> {
            if (text.isBlank()) return emptyMap()
            val result = LinkedHashMap<String, String>()
            text.split(';').forEach { piece ->
                val colon = piece.indexOf(':')
                if (colon <= 0) return@forEach
                val key = piece.substring(0, colon).trim().lowercase()
                if (key.isEmpty()) return@forEach
                var value = piece.substring(colon + 1).trim()
                value = value.replace(IMPORTANT, "").trim()
                if (value.isNotEmpty()) result[key] = value
            }
            return result
        }

        private val IMPORTANT = Regex("!\\s*important\\s*$", RegexOption.IGNORE_CASE)
    }
}

private data class CssRule(
    val selector: String,
    val declarations: Map<String, String>,
    val order: Int,
) {
    /** 仅用选择器最后一个复合片段匹配（如 .chapter p.note 只看 p.note），匹配则返回权重。 */
    fun matchSpecificity(element: Element): Int? {
        val last = selector.split(WHITESPACE_OR_COMBINATOR).lastOrNull { it.isNotBlank() } ?: return null
        val compound = last.substringBefore(':').substringBefore('[')
        if (compound.isBlank()) return null
        var specificity = 0
        var tagPart = ""
        val tokens = compound.split(Regex("(?=\\.)|(?=#)"))
        for (token in tokens) {
            if (token.isEmpty()) continue
            when (token.first()) {
                '.' -> {
                    val wanted = token.substring(1)
                    if (!hasClass(element, wanted)) return null
                    specificity += 10
                }
                '#' -> {
                    if (element.attrValue("id") != token.substring(1)) return null
                    specificity += 100
                }
                else -> tagPart = token
            }
        }
        if (tagPart.isNotEmpty() && tagPart != "*") {
            if (element.tagName() != tagPart.lowercase()) return null
            specificity += 1
        }
        return specificity
    }

    private fun hasClass(element: Element, wanted: String): Boolean {
        if (wanted.isEmpty()) return true
        val classes = element.attrValue("class") ?: return false
        return classes.split(Regex("\\s+")).any { it == wanted }
    }

    companion object {
        private val WHITESPACE_OR_COMBINATOR = Regex("\\s+|>|\\+|~")
    }
}
