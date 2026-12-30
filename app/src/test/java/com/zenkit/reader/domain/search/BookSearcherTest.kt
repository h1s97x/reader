package com.zenkit.reader.domain.search

import com.zenkit.reader.domain.Chapter
import com.zenkit.reader.domain.content.BlockStyle
import com.zenkit.reader.domain.content.ContentBlock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BookSearcherTest {
    private fun text(index: Int, startOffset: Int, text: String): ContentBlock.Text =
        ContentBlock.Text(index = index, startOffset = startOffset, text = text, style = BlockStyle())

    private val chapters = listOf(
        Chapter(index = 0, title = "第一章 启程", startOffset = 0L, endOffset = 30L, charCount = 30),
        Chapter(index = 1, title = "第二章 归来", startOffset = 30L, endOffset = 60L, charCount = 30),
    )

    private val blocks = mapOf(
        0 to listOf(
            text(0, 0, "少年抬头望天，星光闪闪。"),
            text(1, 14, "他说：星光之下，皆是归途。星光再亮也不及她。"),
        ),
        1 to listOf(
            text(0, 0, "归来仍是少年。星光未变，星光如故。"),
        ),
    )

    @Test
    fun findsAllMatchesWithCharOffsetsInChapterOrder() {
        val outcome = BookSearcher.search("星光", chapters) { blocks.getValue(it.index) }
        assertEquals(5, outcome.results.size)
        assertFalse(outcome.truncated)
        assertEquals(listOf(0, 0, 0, 1, 1), outcome.results.map { it.chapterIndex })
        assertEquals(listOf("第一章 启程", "第一章 启程", "第一章 启程", "第二章 归来", "第二章 归来"), outcome.results.map { it.chapterTitle })
        // 第一条在第一个文本块 offset 7；其余在第二个文本块 startOffset 14 基础上递增
        assertEquals(7, outcome.results[0].charOffset)
        assertEquals(17, outcome.results[1].charOffset)
        assertEquals(27, outcome.results[2].charOffset)
        assertEquals(7, outcome.results[3].charOffset)
        assertEquals(12, outcome.results[4].charOffset)
    }

    @Test
    fun snippetHighlightsMatchLengthAndContext() {
        val outcome = BookSearcher.search("归途", chapters) { blocks.getValue(it.index) }
        val hit = outcome.results.single()
        assertEquals(hit.snippet.substring(hit.highlightStart, hit.highlightEnd), "归途")
        assertTrue(hit.snippet.contains("皆是归途"))
    }

    @Test
    fun ignoresCaseAndTrimsQuery() {
        val chapter = listOf(Chapter(index = 0, title = "英文", startOffset = 0L, endOffset = 20L, charCount = 20))
        val content = listOf(text(0, 0, "Hello World, hello Kotlin"))
        val outcome = BookSearcher.search("  HELLO ", chapter) { content }
        assertEquals(listOf(0, 13), outcome.results.map { it.charOffset })
        assertEquals(listOf("Hello", "hello"), outcome.results.map { it.snippet.substring(it.highlightStart, it.highlightEnd) })
    }

    @Test
    fun skipsImageBlocksAndDoesNotMatchBlankQuery() {
        val blocksWithImage = listOf(
            ContentBlock.Image(index = 0, startOffset = 0, resource = "a.png"),
            text(1, 5, "图文混排的星光"),
        )
        val hits = BookSearcher.findInBlocks("星光", blocksWithImage)
        assertEquals(listOf(5 + 5), hits.map { it.charOffset })
        assertTrue(BookSearcher.search("   ", chapters) { blocks.getValue(it.index) }.results.isEmpty())
        assertTrue(BookSearcher.search("不存在", chapters) { blocks.getValue(it.index) }.results.isEmpty())
    }

    @Test
    fun truncatesWhenMatchesExceedLimit() {
        val outcome = BookSearcher.search("星光", chapters, maxResults = 2) { blocks.getValue(it.index) }
        assertEquals(2, outcome.results.size)
        assertTrue(outcome.truncated)
        assertEquals(listOf(7, 17), outcome.results.map { it.charOffset })
    }

    @Test
    fun limitExactAtChapterBoundaryIsNotTruncated() {
        val two = listOf(
            Chapter(index = 0, title = "一", startOffset = 0L, endOffset = 10L, charCount = 10),
            Chapter(index = 1, title = "二", startOffset = 10L, endOffset = 20L, charCount = 10),
        )
        val data = mapOf(0 to listOf(text(0, 0, "星光")), 1 to listOf(text(0, 0, "无")))
        val outcome = BookSearcher.search("星光", two, maxResults = 1) { data.getValue(it.index) }
        assertEquals(1, outcome.results.size)
        assertFalse(outcome.truncated)
    }
}
