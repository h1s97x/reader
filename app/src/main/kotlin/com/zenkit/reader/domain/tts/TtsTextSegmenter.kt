package com.zenkit.reader.domain.tts

import com.zenkit.reader.domain.content.ContentBlock

/** 一个可朗读段落：文本与章节内字符范围（UTF-16 偏移），用于和分页阅读位置互相映射。 */
data class TtsSegment(
    val index: Int,
    val text: String,
    val startOffset: Int,
    val endOffset: Int,
)

/**
 * 把章节内容块切分为可朗读段落：跳过图片与空块，长段落按句末标点（兜底按逗号或硬上限）切分，
 * 保证单段不超过系统 TextToSpeech 的输入上限，并保留每段在章节内的字符偏移。
 */
object TtsTextSegmenter {
    const val MAX_SEGMENT_LENGTH = 3500

    private const val SENTENCE_ENDINGS = "。！？!?；;…\n"
    private const val CLAUSE_ENDINGS = "，,、：:"

    fun segment(blocks: List<ContentBlock>, maxLength: Int = MAX_SEGMENT_LENGTH): List<TtsSegment> {
        val limit = maxLength.coerceAtLeast(1)
        val segments = ArrayList<TtsSegment>()
        for (block in blocks) {
            if (block !is ContentBlock.Text) continue
            val text = block.text
            if (text.isBlank()) continue
            if (text.length <= limit) {
                segments.add(
                    TtsSegment(
                        index = segments.size,
                        text = text,
                        startOffset = block.startOffset,
                        endOffset = block.startOffset + text.length,
                    ),
                )
                continue
            }
            var start = 0
            while (start < text.length) {
                val end = splitEnd(text, start, limit)
                val piece = text.substring(start, end)
                if (piece.isNotBlank()) {
                    segments.add(
                        TtsSegment(
                            index = segments.size,
                            text = piece,
                            startOffset = block.startOffset + start,
                            endOffset = block.startOffset + end,
                        ),
                    )
                }
                start = end
            }
        }
        return segments
    }

    /** 找到最接近当前阅读位置的段落：包含该偏移的段落，否则取之后第一段；超过末尾时取最后一段。 */
    fun segmentIndexForOffset(segments: List<TtsSegment>, offset: Int): Int {
        if (segments.isEmpty()) return 0
        val index = segments.indexOfFirst { offset < it.endOffset }
        return if (index >= 0) index else segments.lastIndex
    }

    private fun splitEnd(text: String, start: Int, limit: Int): Int {
        val hardEnd = (start + limit).coerceAtMost(text.length)
        if (hardEnd >= text.length) return text.length
        val earliest = start + limit / 2
        for (i in hardEnd - 1 downTo earliest) {
            if (text[i] in SENTENCE_ENDINGS) return i + 1
        }
        for (i in hardEnd - 1 downTo earliest) {
            if (text[i] in CLAUSE_ENDINGS) return i + 1
        }
        // 避免把代理对拆成两半。
        if (hardEnd > start + 1 && text[hardEnd - 1].isHighSurrogate()) return hardEnd - 1
        return hardEnd
    }
}
