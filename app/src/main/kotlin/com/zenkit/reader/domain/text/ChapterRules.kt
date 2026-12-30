package com.zenkit.reader.domain.text

/**
 * 章节标题识别规则（纯文本 TXT 分章）。
 * 只在完整行上匹配，并限制标题长度、排除含句末标点的正文句子，尽量降低误判。
 */
object ChapterRules {
    const val MAX_TITLE_LENGTH = 40

    private const val NUMBER_CHARS = "零一二三四五六七八九十百千万两〇0-9０-９"
    private const val UNIT_CHARS = "章节回卷部篇集话幕"

    private val sentencePunctuation = charArrayOf('。', '！', '？', '；', '!', '?', ';')
    private val trailingPunctuation = charArrayOf('，', ',', '、', '：', ':')

    private val patterns = listOf(
        // 第一章 / 第12章 / 第一百零三回 标题
        Regex("^第[$NUMBER_CHARS]+[$UNIT_CHARS].*$"),
        // 卷一 风起 / 第二部 xxx
        Regex("^(?:卷|部|篇)[$NUMBER_CHARS]+(?:[\\s\\u3000:：、.．·\\-—].*)?$"),
        // 序章 / 楔子 / 引子 / 前言 / 后记 / 尾声 / 终章 / 番外一
        Regex("^(?:序章|序言|序幕|楔子|引子|引言|前言|后记|尾声|终章|结尾|番外(?:[$NUMBER_CHARS]+)?)(?:[\\s\\u3000:：、.．·\\-—].*)?$"),
        // Chapter 1 / CHAPTER 12: Title
        Regex("^(?:Chapter|CHAPTER|chapter)\\s*[0-9]+(?:[\\s:：.．\\-—].*)?$"),
    )

    /** 命中章节标题规则时返回规范化后的标题，否则返回 null。 */
    fun match(line: String): String? {
        val trimmed = line.trim().trim('\u3000').trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_TITLE_LENGTH) return null
        if (trimmed.any { it in sentencePunctuation }) return null
        if (trimmed.endsWithAny(trailingPunctuation)) return null
        if (patterns.none { it.matches(trimmed) }) return null
        return trimmed.replace(WHITESPACE_RUN, " ")
    }

    private val WHITESPACE_RUN = Regex("[\\s\\u3000]+")

    private fun String.endsWithAny(chars: CharArray): Boolean = chars.any { endsWith(it) }
}
