package com.zenkit.reader.domain.online

import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/**
 * 书源规则执行引擎：通过可替换的 [HttpFetcher] 抓取页面，按书源规则解析搜索、详情、目录与正文，
 * 处理 URL 模板、分页合并、去重与正文清洗。所有网络与规则错误以 [SourceException] 抛出。
 */
class SourceEngine(private val fetcher: HttpFetcher) {
    suspend fun fetchHtml(source: BookSource, url: String): String {
        val headers = linkedMapOf(
            "User-Agent" to DEFAULT_USER_AGENT,
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language" to "zh-CN,zh;q=0.9,en;q=0.6",
        )
        headers.putAll(source.definition.headers)
        val response = fetcher.fetch(HttpRequest(url = url, headers = headers))
        if (response.statusCode !in 200..299) {
            throw SourceException("请求失败（HTTP ${response.statusCode}）")
        }
        return SourceEncoding.decode(response.body, response.contentType, source.definition.charset)
    }

    suspend fun search(source: BookSource, keyword: String, limit: Int = DEFAULT_SEARCH_LIMIT): List<OnlineSearchItem> {
        val definition = source.definition
        val rule = definition.search
        val pagination = rule.pagination ?: SourcePagination()
        val results = ArrayList<OnlineSearchItem>()
        val seen = HashSet<String>()
        var page = pagination.start
        for (round in 0 until pagination.maxPages) {
            val pageUrl = SourceTemplates.resolveHttpUrl(
                definition.baseUrl,
                SourceTemplates.expand(
                    rule.url,
                    mapOf("key" to keyword, "page" to page.toString(), "baseUrl" to definition.baseUrl),
                ),
                "搜索地址",
            )
            val html = fetchHtml(source, pageUrl)
            val doc = Jsoup.parse(html, pageUrl)
            val items = SourceSelectors.selectList(doc, rule.list, "search.list")
            var addedOnPage = 0
            for (item in items) {
                if (results.size >= limit) break
                val title = SourceSelectors.firstText(html, item, rule.title, "search.title")
                    ?: item.text().trim().ifBlank { null }
                    ?: continue
                val link = runCatching {
                    SourceSelectors.firstUrl(
                        html = html,
                        root = item,
                        baseUrl = pageUrl,
                        selector = rule.link,
                        defaultAttrs = listOf("href"),
                        required = true,
                        path = "search.link",
                    )
                }.getOrNull() ?: continue
                if (!seen.add(link)) continue
                val author = SourceSelectors.firstText(html, item, rule.author, "search.author")
                val cover = SourceSelectors.firstUrl(
                    html = html,
                    root = item,
                    baseUrl = pageUrl,
                    selector = rule.cover,
                    defaultAttrs = listOf("src", "data-src", "data-original"),
                    required = false,
                    path = "search.cover",
                )
                results.add(
                    OnlineSearchItem(
                        sourceId = source.id,
                        sourceName = definition.name,
                        title = title,
                        author = author,
                        bookUrl = link,
                        coverUrl = cover,
                    ),
                )
                addedOnPage++
            }
            if (items.isEmpty() || addedOnPage == 0 || results.size >= limit) break
            page += pagination.step
        }
        return results
    }

    suspend fun fetchDetail(source: BookSource, bookUrl: String): OnlineBookDetail? {
        val definition = source.definition
        val rule = definition.detail ?: return null
        val url = SourceTemplates.resolveHttpUrl(
            definition.baseUrl,
            SourceTemplates.expand(rule.url, mapOf("bookUrl" to bookUrl, "baseUrl" to definition.baseUrl)),
            "详情地址",
        )
        val html = fetchHtml(source, url)
        val doc = Jsoup.parse(html, url)
        return OnlineBookDetail(
            title = SourceSelectors.firstText(html, doc, rule.title, "detail.title"),
            author = SourceSelectors.firstText(html, doc, rule.author, "detail.author"),
            intro = SourceSelectors.firstText(html, doc, rule.intro, "detail.intro").orEmpty(),
            coverUrl = SourceSelectors.firstUrl(
                html = html,
                root = doc,
                baseUrl = url,
                selector = rule.cover,
                defaultAttrs = listOf("src", "data-src", "data-original"),
                required = false,
                path = "detail.cover",
            ),
        )
    }

    suspend fun fetchChapters(source: BookSource, bookUrl: String): List<OnlineChapterItem> {
        val definition = source.definition
        val rule = definition.chapters
        val pagination = rule.pagination ?: SourcePagination()
        val chapters = ArrayList<OnlineChapterItem>()
        val seen = HashSet<String>()
        var page = pagination.start
        for (round in 0 until pagination.maxPages) {
            val pageUrl = SourceTemplates.resolveHttpUrl(
                definition.baseUrl,
                SourceTemplates.expand(
                    rule.url,
                    mapOf("bookUrl" to bookUrl, "page" to page.toString(), "baseUrl" to definition.baseUrl),
                ),
                "目录地址",
            )
            val html = fetchHtml(source, pageUrl)
            val doc = Jsoup.parse(html, pageUrl)
            val items = SourceSelectors.selectList(doc, rule.list, "chapters.list")
            var addedOnPage = 0
            for (item in items) {
                val link = runCatching {
                    SourceSelectors.firstUrl(
                        html = html,
                        root = item,
                        baseUrl = pageUrl,
                        selector = rule.link,
                        defaultAttrs = listOf("href"),
                        required = true,
                        path = "chapters.link",
                    )
                }.getOrNull() ?: continue
                if (!seen.add(link)) continue
                val title = SourceSelectors.firstText(html, item, rule.title, "chapters.title")
                    ?: item.text().trim().ifBlank { null }
                    ?: "第 ${chapters.size + 1} 节"
                chapters.add(OnlineChapterItem(title = title, url = link))
                addedOnPage++
            }
            if (items.isEmpty() || addedOnPage == 0) break
            page += pagination.step
        }
        if (chapters.isEmpty()) throw SourceException("未解析到章节目录，请检查书源目录规则")
        return if (rule.reverse) chapters.reversed() else chapters
    }

    suspend fun fetchContent(source: BookSource, chapterUrl: String): String {
        val definition = source.definition
        val rule = definition.content
        val firstUrl = SourceTemplates.resolveHttpUrl(
            definition.baseUrl,
            SourceTemplates.expand(
                rule.url,
                mapOf("chapterUrl" to chapterUrl, "baseUrl" to definition.baseUrl),
            ),
            "正文地址",
        )
        val paragraphs = ArrayList<String>()
        val visited = HashSet<String>()
        var currentUrl: String? = firstUrl
        var pages = 0
        while (currentUrl != null && pages < rule.maxPages && visited.add(currentUrl)) {
            val html = fetchHtml(source, currentUrl)
            val doc: Document = Jsoup.parse(html, currentUrl)
            paragraphs.addAll(SourceSelectors.extractContent(doc, html, rule))
            pages++
            currentUrl = if (rule.nextPage.isNotBlank() && pages < rule.maxPages) {
                SourceSelectors.extractNextPage(html, doc, currentUrl, rule.nextPage)
                    ?.takeIf { it !in visited }
            } else {
                null
            }
        }
        if (paragraphs.isEmpty()) throw SourceException("未解析到章节正文，请检查书源正文规则或换源重试")
        return paragraphs.joinToString("\n")
    }

    companion object {
        const val DEFAULT_SEARCH_LIMIT = 50
        private const val DEFAULT_USER_AGENT = "Mozilla/5.0 (Linux; Android 14) ZenKitReader/0.0.4"
    }
}
