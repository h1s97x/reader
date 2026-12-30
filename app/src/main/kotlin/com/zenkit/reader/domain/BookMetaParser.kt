package com.zenkit.reader.domain

import kotlin.math.roundToInt

/** 导入文件名解析：从文件名推断书名与作者（尽力而为，解析不到作者时为 null）。 */
object BookMetaParser {
    private val bracketPattern = Regex("^《(.+?)》\\s*(.*)$")
    private val extensionPattern = Regex("\\.(txt|epub)$", RegexOption.IGNORE_CASE)
    private val separators = listOf(" - ", " — ", " – ", "_")

    fun parseFileName(fileName: String): Pair<String, String?> {
        val leaf = fileName.substringAfterLast('/').substringAfterLast('\\').trim()
        val base = leaf.replace(extensionPattern, "").trim().ifEmpty { "未命名" }
        bracketPattern.matchEntire(base)?.let { match ->
            val title = match.groupValues[1].trim().ifEmpty { base }
            return title to cleanAuthor(match.groupValues[2])
        }
        for (separator in separators) {
            val at = base.indexOf(separator)
            if (at <= 0 || at + separator.length >= base.length) continue
            val title = base.substring(0, at).trim()
            val author = cleanAuthor(base.substring(at + separator.length))
            if (title.isNotEmpty() && author != null) return title to author
        }
        return base to null
    }

    private fun cleanAuthor(raw: String): String? {
        val cleaned = raw.trim()
            .removePrefix("作者：")
            .removePrefix("作者:")
            .trim()
            .removeSuffix("著")
            .trim()
        return cleaned.ifEmpty { null }
    }
}

/** 进度百分比计算：按各章字符数加权，定位到章内字符偏移。 */
object ProgressCalculator {
    fun percent(chapters: List<Chapter>, chapterIndex: Int, charOffset: Int): Float {
        if (chapters.isEmpty()) return 0f
        val total = chapters.sumOf { it.charCount.toLong() }
        if (total <= 0L) return 0f
        val before = chapters.take(chapterIndex.coerceIn(0, chapters.size)).sumOf { it.charCount.toLong() }
        val currentChars = chapters.getOrNull(chapterIndex)?.charCount ?: 0
        val within = charOffset.coerceIn(0, currentChars).toLong()
        return ((before + within).toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    fun percentLabel(percent: Float): String {
        val clamped = percent.coerceIn(0f, 1f)
        return "${(clamped * 100f).roundToInt()}%"
    }
}
