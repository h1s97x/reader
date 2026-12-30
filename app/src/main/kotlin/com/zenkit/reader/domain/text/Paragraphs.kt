package com.zenkit.reader.domain.text

/** 阅读页的一个段落：startOffset 为在章节文本（UTF-16）中的起始偏移，text 为去首尾空白后的正文。 */
data class Paragraph(
    val index: Int,
    val startOffset: Int,
    val text: String,
)

object Paragraphs {
    const val EXCERPT_MAX_CHARS = 30

    /** 按换行拆分章节文本，跳过空白行，保留每段在章节内的原始字符偏移。 */
    fun split(text: String): List<Paragraph> {
        val result = ArrayList<Paragraph>()
        var start = 0
        val length = text.length
        while (start <= length) {
            var end = start
            while (end < length && text[end] != '\n' && text[end] != '\r') end++
            if (end > start) {
                val raw = text.substring(start, end)
                if (raw.isNotBlank()) {
                    result.add(Paragraph(index = result.size, startOffset = start, text = raw.trim()))
                }
            }
            if (end >= length) break
            start = if (text[end] == '\r' && end + 1 < length && text[end + 1] == '\n') end + 2 else end + 1
        }
        return result
    }

    /** 取段落中与 charOffset 最接近的段落下标（charOffset 位于该段之后的第一段）。 */
    fun paragraphIndexAt(paragraphs: List<Paragraph>, charOffset: Int): Int {
        if (paragraphs.isEmpty()) return 0
        var low = 0
        var high = paragraphs.size - 1
        var answer = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (paragraphs[mid].startOffset <= charOffset) {
                answer = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return answer
    }

    /** 生成摘录：折叠空白，按字符数截断（不截断代理对），超长加省略号。 */
    fun excerpt(text: String, maxChars: Int = EXCERPT_MAX_CHARS): String {
        val collapsed = text.trim().replace(WHITESPACE_RUN, " ")
        if (collapsed.length <= maxChars) return collapsed
        var cut = maxChars.coerceAtLeast(1)
        if (cut < collapsed.length && Character.isHighSurrogate(collapsed[cut - 1])) cut--
        val head = collapsed.substring(0, cut).trimEnd()
        return if (head.isEmpty()) "…" else "$head…"
    }

    private val WHITESPACE_RUN = Regex("[\\s\\u3000]+")
}
