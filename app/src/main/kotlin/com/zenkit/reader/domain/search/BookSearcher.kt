package com.zenkit.reader.domain.search

import com.zenkit.reader.domain.Chapter
import com.zenkit.reader.domain.content.ContentBlock

/** 章节内的一次命中：charOffset 为章节内容块坐标（可直接作为阅读定位器偏移），snippet 带上下文。 */
data class SearchHit(
    val charOffset: Int,
    val snippet: String,
    val highlightStart: Int,
    val highlightEnd: Int,
)

/** 全书搜索结果条目：所属章节、标题、定位偏移与高亮片段。 */
data class BookSearchResult(
    val chapterIndex: Int,
    val chapterTitle: String,
    val charOffset: Int,
    val snippet: String,
    val highlightStart: Int,
    val highlightEnd: Int,
)

data class BookSearchOutcome(
    val results: List<BookSearchResult>,
    val truncated: Boolean,
)

/**
 * 全书正文搜索：按章节顺序在章节内容块中查找关键词（不区分大小写），
 * 命中偏移与分页器 / 进度 / 书签使用同一套内容块字符偏移，点击结果即可定位到对应页。
 */
object BookSearcher {
    const val MAX_RESULTS = 200
    private const val BEFORE_CHARS = 18
    private const val AFTER_CHARS = 42

    fun search(
        query: String,
        chapters: List<Chapter>,
        maxResults: Int = MAX_RESULTS,
        loadBlocks: (Chapter) -> List<ContentBlock>,
    ): BookSearchOutcome {
        val keyword = query.trim()
        if (keyword.isEmpty() || maxResults <= 0) return BookSearchOutcome(emptyList(), truncated = false)
        val results = ArrayList<BookSearchResult>()
        var truncated = false
        for (chapter in chapters) {
            val remaining = maxResults - results.size
            val hits = findInBlocks(keyword, loadBlocks(chapter), remaining + 1)
            val overflow = hits.size > remaining
            hits.take(remaining).forEach { hit ->
                results.add(
                    BookSearchResult(
                        chapterIndex = chapter.index,
                        chapterTitle = chapter.title,
                        charOffset = hit.charOffset,
                        snippet = hit.snippet,
                        highlightStart = hit.highlightStart,
                        highlightEnd = hit.highlightEnd,
                    ),
                )
            }
            if (overflow) {
                truncated = true
                break
            }
        }
        return BookSearchOutcome(results, truncated)
    }

    /** 在单章内容块中查找关键词，最多返回 [limit] 条命中。 */
    fun findInBlocks(query: String, blocks: List<ContentBlock>, limit: Int = MAX_RESULTS): List<SearchHit> {
        val keyword = query.trim()
        if (keyword.isEmpty() || limit <= 0) return emptyList()
        val hits = ArrayList<SearchHit>()
        for (block in blocks) {
            if (block !is ContentBlock.Text) continue
            if (hits.size >= limit) break
            val text = block.text
            var from = 0
            while (hits.size < limit) {
                val index = text.indexOf(keyword, startIndex = from, ignoreCase = true)
                if (index < 0) break
                val matchEnd = index + keyword.length
                hits.add(buildHit(block.startOffset, text, index, matchEnd))
                from = matchEnd.coerceAtLeast(index + 1)
            }
        }
        return hits
    }

    private fun buildHit(blockStart: Int, text: String, matchStart: Int, matchEnd: Int): SearchHit {
        val windowStart = maxOf(0, matchStart - BEFORE_CHARS)
        val windowEnd = minOf(text.length, matchEnd + AFTER_CHARS)
        val prefix = if (windowStart > 0) "…" else ""
        val suffix = if (windowEnd < text.length) "…" else ""
        val snippet = prefix + text.substring(windowStart, windowEnd) + suffix
        return SearchHit(
            charOffset = blockStart + matchStart,
            snippet = snippet,
            highlightStart = prefix.length + (matchStart - windowStart),
            highlightEnd = prefix.length + (matchEnd - windowStart),
        )
    }
}
