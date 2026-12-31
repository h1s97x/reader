package com.zenkit.reader.domain.online

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SourceEngineTest {
    private val defaultSearch = SourceSearchRule(
        url = "/search?q={{key}}&page={{page}}",
        list = "li.item",
        title = ".title",
        author = ".author",
        link = "a@href",
        cover = "img@src",
    )
    private val defaultChapters = SourceChaptersRule(
        url = "{{bookUrl}}",
        list = ".chapter",
        title = ".name",
        link = "a@href",
    )
    private val defaultContent = SourceContentRule(
        url = "{{chapterUrl}}",
        selector = "#content",
        paragraph = "p",
        remove = listOf("p.ad"),
        replacements = listOf(SourceReplacement("\\[广告\\]", "")),
    )

    private fun source(
        search: SourceSearchRule = defaultSearch,
        detail: SourceDetailRule? = null,
        chapters: SourceChaptersRule = defaultChapters,
        content: SourceContentRule = defaultContent,
        charset: String? = null,
        headers: Map<String, String> = emptyMap(),
    ): BookSource = BookSource(
        id = 7L,
        definition = SourceDefinition(
            sourceKey = "test",
            name = "测试书源",
            baseUrl = "https://example.com",
            charset = charset,
            headers = headers,
            search = search,
            detail = detail,
            chapters = chapters,
            content = content,
        ),
        enabled = true,
        builtInDemo = false,
        createdAt = 1L,
        updatedAt = 1L,
    )

    @Test
    fun searchParsesItemsResolvesUrlsAndSendsHeaders() = runTest {
        val page = """
            <ul>
              <li class="item"><a href="/book/1"><span class="title">书一</span><span class="author">作者一</span></a><img src="/c/1.jpg"></li>
              <li class="item"><a href="javascript:void(0)"><span class="title">无链接</span></a></li>
              <li class="item"><a href="https://other.com/b/2"><span class="title">书二</span></a></li>
            </ul>
        """.trimIndent()
        val fetcher = FakeHttpFetcher { request -> htmlResponse(request.url, page) }
        val engine = SourceEngine(fetcher)
        val results = engine.search(source(headers = mapOf("User-Agent" to "MyReader/1.0", "X-Token" to "abc")), "测试 书")
        assertEquals(2, results.size)
        val first = results[0]
        assertEquals(7L, first.sourceId)
        assertEquals("测试书源", first.sourceName)
        assertEquals("书一", first.title)
        assertEquals("作者一", first.author)
        assertEquals("https://example.com/book/1", first.bookUrl)
        assertEquals("https://example.com/c/1.jpg", first.coverUrl)
        assertEquals("书二", results[1].title)
        assertNull(results[1].author)
        assertEquals("https://other.com/b/2", results[1].bookUrl)
        assertNull(results[1].coverUrl)
        val request = fetcher.requests.single()
        assertEquals("https://example.com/search?q=%E6%B5%8B%E8%AF%95%20%E4%B9%A6&page=1", request.url)
        assertEquals("MyReader/1.0", request.headers["User-Agent"])
        assertEquals("abc", request.headers["X-Token"])
        assertTrue(request.headers["Accept-Language"]!!.contains("zh-CN"))
    }

    @Test
    fun searchLimitStopsEarly() = runTest {
        val page = """
            <li class="item"><a href="/b/1"><span class="title">一</span></a></li>
            <li class="item"><a href="/b/2"><span class="title">二</span></a></li>
            <li class="item"><a href="/b/3"><span class="title">三</span></a></li>
        """.trimIndent()
        val engine = SourceEngine(FakeHttpFetcher { htmlResponse(it.url, page) })
        val results = engine.search(source(), "x", limit = 2)
        assertEquals(listOf("一", "二"), results.map { it.title })
    }

    @Test
    fun searchPaginationMergesPagesAndStopsWhenPageAddsNothing() = runTest {
        val pages = mapOf(
            1 to "<li class=\"item\"><a href=\"/b/1\"><span class=\"title\">A</span></a></li><li class=\"item\"><a href=\"/b/2\"><span class=\"title\">B</span></a></li>",
            2 to "<li class=\"item\"><a href=\"/b/2\"><span class=\"title\">B</span></a></li><li class=\"item\"><a href=\"/b/3\"><span class=\"title\">C</span></a></li>",
            3 to "<li class=\"item\"><a href=\"/b/2\"><span class=\"title\">B</span></a></li><li class=\"item\"><a href=\"/b/3\"><span class=\"title\">C</span></a></li>",
            4 to "<li class=\"item\"><a href=\"/b/4\"><span class=\"title\">D</span></a></li>",
        )
        val fetcher = FakeHttpFetcher { request ->
            val pageNo = request.url.substringAfter("page=").toInt()
            htmlResponse(request.url, pages.getValue(pageNo))
        }
        val rule = defaultSearch.copy(pagination = SourcePagination(start = 1, step = 1, maxPages = 5))
        val results = SourceEngine(fetcher).search(source(search = rule), "x")
        assertEquals(listOf("A", "B", "C"), results.map { it.title })
        assertEquals(listOf(1, 2, 3), fetcher.requests.map { it.url.substringAfter("page=").toInt() })
    }

    @Test
    fun searchPaginationUsesStartAndStepAndStopsOnEmptyPage() = runTest {
        val fetcher = FakeHttpFetcher { request ->
            val pageNo = request.url.substringAfter("page=").toInt()
            val body = when (pageNo) {
                2 -> "<li class=\"item\"><a href=\"/b/1\"><span class=\"title\">A</span></a></li>"
                4 -> "<li class=\"item\"><a href=\"/b/2\"><span class=\"title\">B</span></a></li>"
                else -> ""
            }
            htmlResponse(request.url, body)
        }
        val rule = defaultSearch.copy(pagination = SourcePagination(start = 2, step = 2, maxPages = 4))
        val results = SourceEngine(fetcher).search(source(search = rule), "x")
        assertEquals(listOf("A", "B"), results.map { it.title })
        assertEquals(listOf(2, 4, 6), fetcher.requests.map { it.url.substringAfter("page=").toInt() })
    }

    @Test
    fun searchReturnsEmptyWhenNoItemsMatch() = runTest {
        val engine = SourceEngine(FakeHttpFetcher { htmlResponse(it.url, "<div>nothing</div>") })
        assertTrue(engine.search(source(), "x").isEmpty())
    }

    @Test
    fun httpErrorStatusThrowsExplicitMessage() = runTest {
        val engine = SourceEngine(FakeHttpFetcher { htmlResponse(it.url, "err", status = 503) })
        val error = assertFailsWith<SourceException> { engine.search(source(), "x") }
        assertEquals("请求失败（HTTP 503）", error.message)
    }

    @Test
    fun networkExceptionFromFetcherPropagates() = runTest {
        val engine = SourceEngine(FakeHttpFetcher { throw SourceException("请求超时，请检查网络或稍后重试") })
        val error = assertFailsWith<SourceException> { engine.fetchChapters(source(), "https://example.com/b/1") }
        assertEquals("请求超时，请检查网络或稍后重试", error.message)
    }

    @Test
    fun sourceCharsetOverridesResponseEncoding() = runTest {
        val page = "<li class=\"item\"><a href=\"/b/1\"><span class=\"title\">中文标题</span></a></li>"
        val fetcher = FakeHttpFetcher { request ->
            HttpResponse(request.url, 200, "text/html; charset=UTF-8", encodeGbk(page))
        }
        val results = SourceEngine(fetcher).search(source(charset = "GBK"), "x")
        assertEquals("中文标题", results.single().title)
    }

    @Test
    fun contentTypeCharsetDecodesResponse() = runTest {
        val page = "<li class=\"item\"><a href=\"/b/1\"><span class=\"title\">编码正常</span></a></li>"
        val fetcher = FakeHttpFetcher { request ->
            HttpResponse(request.url, 200, "text/html; charset=GBK", encodeGbk(page))
        }
        val results = SourceEngine(fetcher).search(source(), "x")
        assertEquals("编码正常", results.single().title)
    }

    @Test
    fun detailReturnsNullWithoutRuleAndParsesRuleOtherwise() = runTest {
        val fetcher = FakeHttpFetcher { request ->
            htmlResponse(
                request.url,
                "<h1 class=\"t\">详情书名</h1><span class=\"a\">详情作者</span><div class=\"intro\">简介 &amp; 内容</div><img class=\"cover\" src=\"/img/c.jpg\">",
            )
        }
        val engine = SourceEngine(fetcher)
        assertNull(engine.fetchDetail(source(), "https://example.com/b/1"))
        assertTrue(fetcher.requests.isEmpty())
        val detailRule = SourceDetailRule(title = "h1.t", author = ".a", intro = ".intro", cover = "img.cover@src")
        val detail = engine.fetchDetail(source(detail = detailRule), "https://example.com/b/1")
        assertEquals("详情书名", detail?.title)
        assertEquals("详情作者", detail?.author)
        assertEquals("简介 & 内容", detail?.intro)
        assertEquals("https://example.com/img/c.jpg", detail?.coverUrl)
        assertEquals("https://example.com/b/1", fetcher.requests.single().url)
    }

    @Test
    fun chaptersPaginationDeduplicatesAndReverses() = runTest {
        val pages = mapOf(
            1 to "<div class=\"chapter\"><a href=\"/c/1\"><span class=\"name\">第一章</span></a></div><div class=\"chapter\"><a href=\"/c/2\"><span class=\"name\">第二章</span></a></div>",
            2 to "<div class=\"chapter\"><a href=\"/c/2\"><span class=\"name\">第二章</span></a></div><div class=\"chapter\"><a href=\"/c/3\"></a></div>",
        )
        val fetcher = FakeHttpFetcher { request ->
            val pageNo = request.url.substringAfter("page=").toInt()
            htmlResponse(request.url, pages[pageNo].orEmpty())
        }
        val rule = defaultChapters.copy(
            url = "/book/1?page={{page}}",
            pagination = SourcePagination(start = 1, step = 1, maxPages = 5),
            reverse = true,
        )
        val chapters = SourceEngine(fetcher).fetchChapters(source(chapters = rule), "https://example.com/book/1")
        assertEquals(listOf("第 3 节", "第二章", "第一章"), chapters.map { it.title })
        assertEquals(
            listOf("https://example.com/c/3", "https://example.com/c/2", "https://example.com/c/1"),
            chapters.map { it.url },
        )
        assertEquals(listOf(1, 2, 3), fetcher.requests.map { it.url.substringAfter("page=").toInt() })
    }

    @Test
    fun chaptersEmptyThrowsExplicitError() = runTest {
        val engine = SourceEngine(FakeHttpFetcher { htmlResponse(it.url, "<div></div>") })
        val error = assertFailsWith<SourceException> { engine.fetchChapters(source(), "https://example.com/b/1") }
        assertTrue(error.message!!.contains("未解析到章节目录"))
    }

    @Test
    fun contentPaginationMergesPagesCleansTextAndStopsOnCycle() = runTest {
        val pages = mapOf(
            1 to "<div id=\"content\"><script>x()</script><p class=\"ad\">广告</p><p>第一段[广告]内容</p><a class=\"next\" href=\"/c/1?p=2\">下一页</a></div>",
            2 to "<div id=\"content\"><p>第二段</p><a class=\"next\" href=\"/c/1\">回到首页</a></div>",
        )
        val fetcher = FakeHttpFetcher { request ->
            val html = if (request.url.endsWith("p=2")) pages.getValue(2) else pages.getValue(1)
            htmlResponse(request.url, html)
        }
        val rule = defaultContent.copy(nextPage = "a.next@href", maxPages = 5)
        val text = SourceEngine(fetcher).fetchContent(source(content = rule), "https://example.com/c/1")
        assertEquals("第一段内容\n第二段", text)
        assertEquals(2, fetcher.requests.size)
    }

    @Test
    fun contentRespectsMaxPages() = runTest {
        val fetcher = FakeHttpFetcher { request ->
            val html = "<div id=\"content\"><p>${request.url}</p><a class=\"next\" href=\"/c/${request.url.substringAfterLast('/').toInt() + 1}\">下一页</a></div>"
            htmlResponse(request.url, html)
        }
        val rule = defaultContent.copy(nextPage = "a.next@href", maxPages = 2)
        val text = SourceEngine(fetcher).fetchContent(source(content = rule), "https://example.com/c/1")
        assertEquals("https://example.com/c/1\nhttps://example.com/c/2", text)
        assertEquals(2, fetcher.requests.size)
    }

    @Test
    fun contentWithoutParagraphsThrowsExplicitError() = runTest {
        val engine = SourceEngine(FakeHttpFetcher { htmlResponse(it.url, "<div id=\"content\"><p class=\"ad\">广告</p></div>") })
        val error = assertFailsWith<SourceException> { engine.fetchContent(source(), "https://example.com/c/1") }
        assertTrue(error.message!!.contains("未解析到章节正文"))
    }
}
