package com.zenkit.reader.domain.online

import org.jsoup.Jsoup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SourceSelectorsTest {
    private val html = """
        <html><body>
          <ul class="list">
            <li class="book"><a href="/b/1" title="链接标题"><span class="title">第一本 &amp; 书</span><span class="author">作者甲</span></a><img data-src="/c/1.jpg"></li>
            <li class="book"><a href="javascript:void(0)"><span class="title">坏链接</span></a></li>
          </ul>
          <div id="content">
            <script>var x = 1;</script>
            <style>.a{}</style>
            <p class="ad">广告：请收藏本站</p>
            <p>第一段&nbsp;正文[图]。</p>
            <p>第二段<b>加粗</b>文字。</p>
            <p>   </p>
          </div>
        </body></html>
    """.trimIndent()

    private fun doc() = Jsoup.parse(html, "https://example.com/books/1")

    @Test
    fun cssTextUsesSelectorAndSelfFallback() {
        val document = doc()
        val item = document.selectFirst("li.book")!!
        assertEquals("第一本 & 书", SourceSelectors.firstText(html, item, "span.title", "test"))
        assertEquals("链接标题", SourceSelectors.firstText(html, item, "a@title", "test"))
        assertEquals("作者甲", SourceSelectors.firstText(html, item, "span.author", "test"))
        assertNull(SourceSelectors.firstText(html, item, "span.missing", "test"))
        val anchor = document.selectFirst("li.book a")!!
        assertEquals("第一本 & 书作者甲", SourceSelectors.firstText(html, anchor, "a", "test"))
    }

    @Test
    fun cssAttrAndDefaultAttrResolveRelativeUrls() {
        val document = doc()
        val item = document.selectFirst("li.book")!!
        assertEquals(
            "https://example.com/b/1",
            SourceSelectors.firstUrl(html, item, "https://example.com/books/1", "a@href", listOf("href"), true, "link"),
        )
        assertEquals(
            "https://example.com/c/1.jpg",
            SourceSelectors.firstUrl(html, item, "https://example.com/books/1", "img", listOf("src", "data-src"), false, "cover"),
        )
        assertEquals(
            "https://example.com/c/1.jpg",
            SourceSelectors.firstUrl(html, item, "https://example.com/books/1", "img@data-src", listOf("src"), false, "cover"),
        )
    }

    @Test
    fun unsafeOrMissingLinksAreRejected() {
        val document = doc()
        val bad = document.select("li.book")[1]
        val error = assertFailsWith<SourceException> {
            SourceSelectors.firstUrl(html, bad, "https://example.com/", "a@href", listOf("href"), true, "link")
        }
        assertTrue(error.message!!.contains("仅支持 http/https"))
        assertNull(SourceSelectors.firstUrl(html, bad, "https://example.com/", "a@href", listOf("href"), false, "cover"))
        assertFailsWith<SourceException> {
            SourceSelectors.firstUrl(html, bad, "https://example.com/", "a@missing@href", listOf("href"), true, "link")
        }
    }

    @Test
    fun regexSelectorsExtractGroupOrWholeMatchAndDecodeEntities() {
        val document = doc()
        assertEquals(
            "第一本 & 书",
            SourceSelectors.firstText(html, document, "regex:<span class=\"title\">([^<]*)</span>", "title"),
        )
        assertEquals(
            "作者甲",
            SourceSelectors.firstText(html, document, "regex:作者.", "title"),
        )
        assertNull(SourceSelectors.firstText(html, document, "regex:NOT_FOUND", "title"))
        val url = SourceSelectors.firstUrl(
            html,
            document,
            "https://example.com/books/1",
            "regex:href=\"(/b/[^\"]+)\"",
            listOf("href"),
            true,
            "link",
        )
        assertEquals("https://example.com/b/1", url)
    }

    @Test
    fun selectorValidationReportsErrors() {
        assertTrue(SourceSelectors.validate("div[", true, "x")!!.contains("CSS 选择器无效"))
        assertTrue(SourceSelectors.validate("regex:(", true, "x")!!.contains("正则表达式无效"))
        assertTrue(SourceSelectors.validate("regex:", true, "x")!!.contains("正则表达式为空"))
        assertTrue(SourceSelectors.validate("regex:abc", false, "x")!!.contains("仅支持 CSS 选择器"))
        assertTrue(SourceSelectors.validatePlain("a@href", true, "x")!!.contains("@属性"))
        assertNull(SourceSelectors.validate("a@href", true, "x"))
        assertTrue(SourceSelectors.validate("   ", true, "x")!!.contains("不能为空"))
    }

    @Test
    fun contentExtractionRemovesScriptsAdsAndAppliesReplacements() {
        val document = doc()
        val rule = SourceContentRule(
            selector = "#content",
            paragraph = "p",
            remove = listOf("p.ad"),
            replacements = listOf(SourceReplacement("\\[图\\]", ""), SourceReplacement("广告.*", "")),
        )
        val paragraphs = SourceSelectors.extractContent(document, html, rule)
        assertEquals(listOf("第一段 正文。", "第二段加粗文字。"), paragraphs)
    }

    @Test
    fun contentFallsBackToParagraphsOrWholeTextLines() {
        val document = doc()
        assertEquals(
            listOf("第一段 正文[图]。", "第二段加粗文字。"),
            SourceSelectors.extractContent(document, html, SourceContentRule(selector = "#content", remove = listOf("p.ad"))),
        )
        val plainHtml = "<div id=\"c\">第一行<br>第二行<div>第三块</div></div>"
        val plainDoc = Jsoup.parse(plainHtml)
        val paragraphs = SourceSelectors.extractContent(plainDoc, plainHtml, SourceContentRule(selector = "#c"))
        assertTrue(paragraphs.isNotEmpty())
        assertTrue(paragraphs.any { it.contains("第一行") })
        assertTrue(paragraphs.any { it.contains("第三块") })
    }

    @Test
    fun contentRegexSelectorExtractsFragment() {
        val document = doc()
        val rule = SourceContentRule(selector = "regex:(?s)<div id=\"content\">(.*?)</div>", paragraph = "p", remove = listOf("p.ad"))
        val paragraphs = SourceSelectors.extractContent(document, html, rule)
        assertEquals(listOf("第一段 正文[图]。", "第二段加粗文字。"), paragraphs)
    }

    @Test
    fun contentWithMissingContainerReturnsEmpty() {
        val document = doc()
        assertTrue(SourceSelectors.extractContent(document, html, SourceContentRule(selector = "#missing")).isEmpty())
    }

    @Test
    fun nextPageResolvesCssAndRegex() {
        val page = "<a class=\"next\" href=\"/p/2\">下一页</a>"
        val document = Jsoup.parse(page, "https://example.com/list?page=1")
        assertEquals(
            "https://example.com/p/2",
            SourceSelectors.extractNextPage(page, document, "https://example.com/list?page=1", "a.next@href"),
        )
        assertEquals(
            "https://example.com/p/2",
            SourceSelectors.extractNextPage(page, document, "https://example.com/list?page=1", "regex:href=\"([^\"]+)\""),
        )
        assertNull(SourceSelectors.extractNextPage(page, document, "https://example.com/list?page=1", "a.missing@href"))
    }

    @Test
    fun urlResolutionHandlesRelativeAndRejectsUnsupportedSchemes() {
        assertEquals(
            "https://example.com/a/b?q=1",
            SourceTemplates.resolveHttpUrl("https://example.com/a/", "b?q=1"),
        )
        assertEquals(
            "https://cdn.example.com/x.jpg",
            SourceTemplates.resolveHttpUrl("https://example.com/", "//cdn.example.com/x.jpg"),
        )
        assertFailsWith<SourceException> { SourceTemplates.resolveHttpUrl("https://example.com/", "javascript:alert(1)") }
        assertFailsWith<SourceException> { SourceTemplates.resolveHttpUrl("https://example.com/", "data:image/png;base64,xx") }
        assertFailsWith<SourceException> { SourceTemplates.resolveHttpUrl("https://example.com/", "   ") }
    }

    @Test
    fun templateVariablesAreValidatedAndEncoded() {
        val vars = mapOf("key" to "斗破 苍穹&1", "page" to "2")
        assertEquals("https://e.com/s?q=%E6%96%97%E7%A0%B4%20%E8%8B%8D%E7%A9%B9%261&p=2", SourceTemplates.expand("https://e.com/s?q={{key}}&p={{ page }}", vars))
        assertNull(SourceTemplates.validate("/s?q={{key}}", setOf("key", "page"), "search.url"))
        assertTrue(SourceTemplates.validate("/s?q={{url}}", setOf("key", "page"), "search.url")!!.contains("未知变量 {{url}}"))
        assertTrue(SourceTemplates.validate("/s?q={{ key", setOf("key"), "search.url")!!.contains("模板变量格式错误"))
        assertFailsWith<SourceException> { SourceTemplates.expand("{{missing}}", vars) }
    }
}
