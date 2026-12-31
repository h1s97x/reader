package com.zenkit.reader.domain.online

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BookSourceParserTest {
    private fun parse(json: String = DemoBookSource.JSON): SourceParseOutcome = BookSourceParser.parse(json)

    private fun parseOk(json: String = DemoBookSource.JSON): SourceDefinition =
        when (val outcome = parse(json)) {
            is SourceParseOutcome.Success -> outcome.definition
            is SourceParseOutcome.Failure -> throw AssertionError("解析失败：${outcome.message}")
        }

    private fun failure(json: String): String =
        assertIs<SourceParseOutcome.Failure>(parse(json)).message

    @Test
    fun demoSourceIsValidAndContainsAllRules() {
        val definition = parseOk()
        assertEquals(DemoBookSource.SOURCE_KEY, definition.sourceKey)
        assertEquals("https://www.gutenberg.org", definition.baseUrl)
        assertEquals("UTF-8", definition.charset)
        assertEquals("li.booklink", definition.search.list)
        assertEquals("a@href", definition.search.link)
        assertEquals("span.title", definition.search.title)
        assertNotNull(definition.detail)
        assertEquals("h1.title", definition.detail?.title)
        assertTrue(definition.chapters.list.isNotBlank())
        assertEquals("body", definition.content.selector)
        assertEquals("p", definition.content.paragraph)
        assertEquals(listOf("#pg-header", "#pg-footer", ".pg-boilerplate", "table"), definition.content.remove)
        assertEquals(1, definition.content.replacements.size)
        assertEquals(1, definition.content.maxPages)
    }

    @Test
    fun minimalSourceUsesDefaults() {
        val json = """
            {
              "format": "zenkit-reader-source",
              "version": 1,
              "id": "mini_1",
              "name": "最小书源",
              "baseUrl": "https://example.com",
              "search": {"url": "/s?q={{key}}", "list": ".item", "title": ".name"},
              "chapters": {"list": ".chapter"},
              "content": {"selector": "#content"}
            }
        """.trimIndent()
        val definition = parseOk(json)
        assertEquals("a@href", definition.search.link)
        assertEquals("", definition.search.author)
        assertNull(definition.search.pagination)
        assertNull(definition.detail)
        assertNull(definition.charset)
        assertTrue(definition.headers.isEmpty())
        assertEquals("{{bookUrl}}", definition.chapters.url)
        assertEquals("a@href", definition.chapters.link)
        assertEquals("", definition.chapters.title)
        assertEquals(false, definition.chapters.reverse)
        assertEquals("{{chapterUrl}}", definition.content.url)
        assertEquals("", definition.content.paragraph)
        assertTrue(definition.content.remove.isEmpty())
        assertEquals("", definition.content.nextPage)
        assertEquals(1, definition.content.maxPages)
    }

    @Test
    fun encodeAndParseRoundTripKeepsRules() {
        val original = parseOk()
        val encoded = BookSourceParser.encode(original)
        val restored = parseOk(encoded)
        assertEquals(original, restored)
        assertTrue(encoded.contains("\"format\": \"zenkit-reader-source\""))
        assertTrue(encoded.contains("\"version\": 1"))
    }

    @Test
    fun emptyAndMalformedJsonAreRejected() {
        assertEquals("书源内容为空", failure("   "))
        assertTrue(failure("{not json}").contains("书源 JSON 解析失败"))
        assertTrue(failure("""{"format":"zenkit-reader-source",}""").contains("书源 JSON 解析失败"))
        assertTrue(failure("[]").contains("顶层必须是对象"))
        assertTrue(failure("""{"format":"zenkit-reader-source","version":1} trailing""").contains("JSON 解析失败"))
    }

    @Test
    fun formatAndVersionMismatchAreRejected() {
        assertEquals(
            "不支持的格式：format 必须为 \"zenkit-reader-source\"",
            failure(DemoBookSource.JSON.replace("\"zenkit-reader-source\"", "\"legado\"")),
        )
        assertEquals(
            "不支持的版本：仅支持 version = 1，当前为 2",
            failure(DemoBookSource.JSON.replace("\"version\": 1", "\"version\": 2")),
        )
        assertTrue(failure(DemoBookSource.JSON.replace("\"version\": 1,", "")).contains("缺少必填字段 version"))
    }

    @Test
    fun requiredIdentityFieldsAreValidated() {
        assertTrue(failure(DemoBookSource.JSON.replace("\"id\": \"gutenberg-demo\",", "")).contains("缺少必填字段 id"))
        assertTrue(failure(DemoBookSource.JSON.replace("\"gutenberg-demo\"", "\"bad id\"")).contains("字段 id 只能包含"))
        assertTrue(failure(DemoBookSource.JSON.replace("\"id\": \"gutenberg-demo\"", "\"id\": \"-bad\"")).contains("字段 id"))
        assertTrue(failure(DemoBookSource.JSON.replace("\"name\": \"古腾堡计划（示例书源）\"", "\"name\": \"  \"")).contains("name 不能为空"))
        assertTrue(failure(DemoBookSource.JSON.replace("\"古腾堡计划（示例书源）\"", "\"${"长".repeat(61)}\"")).contains("不能超过 60"))
        assertEquals(
            "字段 baseUrl 必须是 http/https 绝对地址",
            failure(DemoBookSource.JSON.replace("https://www.gutenberg.org", "ftp://www.gutenberg.org")),
        )
        assertTrue(failure(DemoBookSource.JSON.replace("https://www.gutenberg.org", "/relative")).contains("baseUrl"))
        assertTrue(failure(DemoBookSource.JSON.replace("\"charset\": \"UTF-8\"", "\"charset\": \"NO-SUCH\"")).contains("charset 不受支持"))
        assertTrue(failure(DemoBookSource.JSON.replace("\"name\": \"古腾堡计划（示例书源）\"", "\"name\": 123")).contains("应为字符串"))
    }

    @Test
    fun headersAreValidated() {
        assertTrue(failure(DemoBookSource.JSON.replace("\"en-US,en;q=0.9\"", "\"bad\\nvalue\"")).contains("headers.Accept-Language"))
        assertTrue(failure(DemoBookSource.JSON.replace("\"Accept-Language\"", "\"Bad Header\"")).contains("名称无效"))
        assertTrue(failure(DemoBookSource.JSON.replace("\"en-US,en;q=0.9\"", "123")).contains("应为字符串"))
    }

    @Test
    fun searchRuleValidationGivesSpecificErrors() {
        val base = DemoBookSource.JSON
        assertTrue(failure(base.replace("/ebooks/search/?query={{key}}", "/ebooks/search/?query={{query}}")).contains("未知变量 {{query}}"))
        assertTrue(
            failure(base.replace("/ebooks/search/?query={{key}}", "javascript:alert(1)")).contains("http/https"),
        )
        assertTrue(failure(base.replace("\"list\": \"li.booklink\"", "\"list\": \"li.booklink@href\"")).contains("@属性"))
        assertTrue(failure(base.replace("\"list\": \"li.booklink\"", "\"list\": \"li[\"")).contains("CSS 选择器无效"))
        assertTrue(failure(base.replace("\"title\": \"span.title\"", "\"title\": \"regex:(\"")).contains("正则表达式无效"))
        assertTrue(failure(base.replace("\"title\": \"span.title\"", "\"title\": \"\"")).contains("search.title 不能为空"))
        assertTrue(failure(base.replace("\"link\": \"a@href\"", "\"link\": \"\"")).contains("search.link 不能为空"))
        assertTrue(failure(base.replace("\"cover\": \"\"", "\"cover\": \"img[\"")).contains("search.cover"))
    }

    @Test
    fun paginationValidation() {
        val withPagination = DemoBookSource.JSON.replace(
            "\"cover\": \"\"",
            "\"cover\": \"\", \"pagination\": {\"start\": 1, \"step\": 1, \"maxPages\": 3}",
        )
        assertTrue(failure(withPagination).contains("URL 模板必须包含 {{page}}"))
        val okPagination = withPagination.replace("/ebooks/search/?query={{key}}", "/ebooks/search/?query={{key}}&page={{page}}")
        val definition = parseOk(okPagination)
        assertEquals(SourcePagination(start = 1, step = 1, maxPages = 3), definition.search.pagination)
        val badMax = DemoBookSource.JSON.replace(
            "\"cover\": \"\"",
            "\"cover\": \"\", \"pagination\": {\"maxPages\": 21}",
        )
        assertTrue(failure(badMax).contains("maxPages 应在 1 到 20 之间"))
        val zeroStep = DemoBookSource.JSON.replace(
            "\"cover\": \"\"",
            "\"cover\": \"\", \"pagination\": {\"step\": 0, \"maxPages\": 1}",
        )
        assertTrue(failure(zeroStep).contains("step 应在 1 到 1000 之间"))
    }

    @Test
    fun chaptersRuleValidation() {
        val base = DemoBookSource.JSON
        assertTrue(failure(base.replace("table#downloads a[href$=\\\".html\\\"]", "invalid[")).contains("chapters.list"))
        val badUrlVar = base.replace(
            Regex("\"chapters\":(\\s*)\\{\\s*\"url\": \"\\{\\{bookUrl\\}\\}\""),
            "\"chapters\":$1{\"url\": \"{{url}}\"",
        )
        assertTrue(badUrlVar.contains("{{url}}"))
        assertTrue(failure(badUrlVar).contains("未知变量 {{url}}"))
        assertTrue(failure(base.replace("\"chapters\": {", "\"chapters\": {\n\"reverse\": \"yes\",")).contains("布尔值"))
    }

    @Test
    fun contentRuleValidation() {
        val base = DemoBookSource.JSON
        assertTrue(failure(base.replace("\"selector\": \"body\"", "\"selector\": \"\"")).contains("content.selector 不能为空"))
        assertTrue(failure(base.replace("\"selector\": \"body\"", "\"selector\": \"body@href\"")).contains("@属性"))
        assertTrue(failure(base.replace("\"selector\": \"body\"", "\"selector\": \"regex:(\"")).contains("正则表达式无效"))
        assertTrue(failure(base.replace("\"paragraph\": \"p\"", "\"paragraph\": \"p@href\"")).contains("@属性"))
        assertTrue(failure(base.replace("\"#pg-footer\"", "\"#pg-footer[\"")).contains("content.remove[1]"))
        assertTrue(
            failure(base.replace("\\\\[Illustration[^\\\\]]*\\\\]", "([")).contains("content.replacements[0].pattern"),
        )
        assertTrue(failure(base.replace("\"paragraph\": \"p\",", "\"paragraph\": \"p\",\n\"maxPages\": 2,")).contains("nextPage"))
        assertTrue(
            failure(base.replace("\"paragraph\": \"p\",", "\"paragraph\": \"p\",\n\"nextPage\": \"a[href\",")).contains("content.nextPage"),
        )
        val multi = base.replace(
            "\"paragraph\": \"p\",",
            "\"paragraph\": \"p\",\n\"nextPage\": \"a.next@href\",\n\"maxPages\": 2,",
        )
        val definition = parseOk(multi)
        assertEquals(2, definition.content.maxPages)
        assertEquals("a.next@href", definition.content.nextPage)
    }

    @Test
    fun detailCanUseRegexSelectors() {
        val json = DemoBookSource.JSON.replace("\"title\": \"h1.title\"", "\"title\": \"regex:<h1>(.*?)</h1>\"")
        val definition = parseOk(json)
        assertEquals("regex:<h1>(.*?)</h1>", definition.detail?.title)
    }
}
