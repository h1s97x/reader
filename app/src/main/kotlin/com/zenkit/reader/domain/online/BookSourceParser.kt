package com.zenkit.reader.domain.online

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.Strictness
import java.util.regex.PatternSyntaxException

sealed interface SourceParseOutcome {
    data class Success(val definition: SourceDefinition) : SourceParseOutcome

    data class Failure(val message: String) : SourceParseOutcome
}

/**
 * 自研 JSON 书源格式（format = zenkit-reader-source，version = 1）的严格解析、校验与回写。
 * 使用 Gson Strictness.STRICT 拒绝非标准 JSON，逐字段校验并返回明确的中文错误信息。
 */
object BookSourceParser {
    const val FORMAT = "zenkit-reader-source"
    const val VERSION = 1
    private val ID_REGEX = Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,63}")
    private val HEADER_NAME = Regex("[!#$%&'*+.^_`|~0-9A-Za-z-]+")
    private val SEARCH_VARS = setOf("key", "page", "baseUrl")
    private val DETAIL_VARS = setOf("bookUrl", "baseUrl")
    private val CHAPTERS_VARS = setOf("bookUrl", "page", "baseUrl")
    private val CONTENT_VARS = setOf("chapterUrl", "baseUrl")
    private val strictGson: Gson = GsonBuilder().setStrictness(Strictness.STRICT).disableHtmlEscaping().create()
    private val prettyGson: Gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()

    private class ParseError(message: String) : Exception(message)

    private fun fail(message: String): Nothing = throw ParseError(message)

    fun parse(text: String): SourceParseOutcome {
        if (text.isBlank()) return SourceParseOutcome.Failure("书源内容为空")
        val root: JsonElement = try {
            strictGson.fromJson(text, JsonElement::class.java) ?: return SourceParseOutcome.Failure("书源内容为空")
        } catch (e: Exception) {
            val detail = e.message?.lineSequence()?.firstOrNull()?.takeIf { it.isNotBlank() }
            return SourceParseOutcome.Failure("书源 JSON 解析失败${if (detail != null) "：$detail" else ""}")
        }
        if (!root.isJsonObject) return SourceParseOutcome.Failure("书源 JSON 顶层必须是对象")
        return try {
            SourceParseOutcome.Success(parseRoot(root.asJsonObject))
        } catch (e: ParseError) {
            SourceParseOutcome.Failure(e.message ?: "书源校验失败")
        }
    }

    fun encode(definition: SourceDefinition): String {
        val root = JsonObject()
        root.addProperty("format", FORMAT)
        root.addProperty("version", VERSION)
        root.addProperty("id", definition.sourceKey)
        root.addProperty("name", definition.name)
        if (definition.description.isNotEmpty()) root.addProperty("description", definition.description)
        root.addProperty("baseUrl", definition.baseUrl)
        definition.charset?.let { root.addProperty("charset", it) }
        if (definition.headers.isNotEmpty()) {
            val headers = JsonObject()
            for ((key, value) in definition.headers) headers.addProperty(key, value)
            root.add("headers", headers)
        }
        val search = JsonObject()
        search.addProperty("url", definition.search.url)
        search.addProperty("list", definition.search.list)
        search.addProperty("title", definition.search.title)
        if (definition.search.author.isNotEmpty()) search.addProperty("author", definition.search.author)
        search.addProperty("link", definition.search.link)
        if (definition.search.cover.isNotEmpty()) search.addProperty("cover", definition.search.cover)
        definition.search.pagination?.let { search.add("pagination", encodePagination(it)) }
        root.add("search", search)
        definition.detail?.let { detail ->
            val obj = JsonObject()
            obj.addProperty("url", detail.url)
            if (detail.title.isNotEmpty()) obj.addProperty("title", detail.title)
            if (detail.author.isNotEmpty()) obj.addProperty("author", detail.author)
            if (detail.intro.isNotEmpty()) obj.addProperty("intro", detail.intro)
            if (detail.cover.isNotEmpty()) obj.addProperty("cover", detail.cover)
            root.add("detail", obj)
        }
        val chapters = JsonObject()
        chapters.addProperty("url", definition.chapters.url)
        chapters.addProperty("list", definition.chapters.list)
        if (definition.chapters.title.isNotEmpty()) chapters.addProperty("title", definition.chapters.title)
        chapters.addProperty("link", definition.chapters.link)
        if (definition.chapters.reverse) chapters.addProperty("reverse", true)
        definition.chapters.pagination?.let { chapters.add("pagination", encodePagination(it)) }
        root.add("chapters", chapters)
        val content = JsonObject()
        content.addProperty("url", definition.content.url)
        content.addProperty("selector", definition.content.selector)
        if (definition.content.paragraph.isNotEmpty()) content.addProperty("paragraph", definition.content.paragraph)
        if (definition.content.remove.isNotEmpty()) {
            val remove = JsonArray()
            for (item in definition.content.remove) remove.add(item)
            content.add("remove", remove)
        }
        if (definition.content.replacements.isNotEmpty()) {
            val replacements = JsonArray()
            for (item in definition.content.replacements) {
                val repl = JsonObject()
                repl.addProperty("pattern", item.pattern)
                repl.addProperty("replacement", item.replacement)
                replacements.add(repl)
            }
            content.add("replacements", replacements)
        }
        if (definition.content.nextPage.isNotEmpty()) content.addProperty("nextPage", definition.content.nextPage)
        if (definition.content.maxPages > 1) content.addProperty("maxPages", definition.content.maxPages)
        root.add("content", content)
        return prettyGson.toJson(root)
    }

    private fun encodePagination(pagination: SourcePagination): JsonObject {
        val obj = JsonObject()
        obj.addProperty("start", pagination.start)
        obj.addProperty("step", pagination.step)
        obj.addProperty("maxPages", pagination.maxPages)
        return obj
    }

    private fun parseRoot(root: JsonObject): SourceDefinition {
        val format = root.requireString("format", "format")
        if (format != FORMAT) fail("不支持的格式：format 必须为 \"$FORMAT\"")
        val version = root.requireInt("version", "version")
        if (version != VERSION) fail("不支持的版本：仅支持 version = $VERSION，当前为 $version")
        val sourceKey = root.requireString("id", "id").trim()
        if (!ID_REGEX.matches(sourceKey)) {
            fail("字段 id 只能包含字母、数字、下划线和连字符，长度 1-64，且以字母或数字开头")
        }
        val name = root.requireString("name", "name").trim()
        if (name.isEmpty()) fail("字段 name 不能为空")
        if (name.length > 60) fail("字段 name 不能超过 60 个字符")
        val description = root.optionalString("description", "description").orEmpty().trim()
        if (description.length > 500) fail("字段 description 不能超过 500 个字符")
        val baseUrl = root.requireString("baseUrl", "baseUrl").trim()
        validateBaseUrl(baseUrl)
        val charset = root.optionalString("charset", "charset")?.trim()?.takeIf { it.isNotEmpty() }
        if (charset != null && !SourceEncoding.isSupported(charset)) {
            fail("字段 charset 不受支持：$charset")
        }
        val headers = parseHeaders(root.optionalObject("headers", "headers"))
        val searchObj = root.requireObject("search", "search")
        val searchUrl = searchObj.requireString("url", "search.url").trim()
        SourceTemplates.validateResolvableUrl(searchUrl, SEARCH_VARS, baseUrl, "search.url")?.let { fail(it) }
        val searchList = searchObj.requireString("list", "search.list").trim()
        validateRequiredPlain(searchList, allowRegex = false, path = "search.list")
        val searchTitle = searchObj.requireString("title", "search.title").trim()
        validateRequiredSelector(searchTitle, allowRegex = true, path = "search.title")
        val searchAuthor = searchObj.optionalString("author", "search.author").orEmpty().trim()
        validateOptionalSelector(searchAuthor, allowRegex = true, path = "search.author")
        val searchLink = searchObj.optionalString("link", "search.link")?.trim() ?: "a@href"
        validateRequiredSelector(searchLink, allowRegex = true, path = "search.link")
        val searchCover = searchObj.optionalString("cover", "search.cover").orEmpty().trim()
        validateOptionalSelector(searchCover, allowRegex = true, path = "search.cover")
        val searchPagination = parsePagination(
            searchObj.optionalObject("pagination", "search.pagination"),
            "search.pagination",
            searchUrl,
        )
        val search = SourceSearchRule(
            url = searchUrl,
            list = searchList,
            title = searchTitle,
            author = searchAuthor,
            link = searchLink,
            cover = searchCover,
            pagination = searchPagination,
        )
        val detail = root.optionalObject("detail", "detail")?.let { obj ->
            val url = obj.optionalString("url", "detail.url")?.trim() ?: "{{bookUrl}}"
            SourceTemplates.validateResolvableUrl(url, DETAIL_VARS, baseUrl, "detail.url")?.let { fail(it) }
            val title = obj.optionalString("title", "detail.title").orEmpty().trim()
            validateOptionalSelector(title, allowRegex = true, path = "detail.title")
            val author = obj.optionalString("author", "detail.author").orEmpty().trim()
            validateOptionalSelector(author, allowRegex = true, path = "detail.author")
            val intro = obj.optionalString("intro", "detail.intro").orEmpty().trim()
            validateOptionalSelector(intro, allowRegex = true, path = "detail.intro")
            val cover = obj.optionalString("cover", "detail.cover").orEmpty().trim()
            validateOptionalSelector(cover, allowRegex = true, path = "detail.cover")
            SourceDetailRule(url = url, title = title, author = author, intro = intro, cover = cover)
        }
        val chaptersObj = root.requireObject("chapters", "chapters")
        val chaptersUrl = chaptersObj.optionalString("url", "chapters.url")?.trim() ?: "{{bookUrl}}"
        SourceTemplates.validateResolvableUrl(chaptersUrl, CHAPTERS_VARS, baseUrl, "chapters.url")?.let { fail(it) }
        val chaptersList = chaptersObj.requireString("list", "chapters.list").trim()
        validateRequiredPlain(chaptersList, allowRegex = false, path = "chapters.list")
        val chaptersTitle = chaptersObj.optionalString("title", "chapters.title").orEmpty().trim()
        validateOptionalSelector(chaptersTitle, allowRegex = true, path = "chapters.title")
        val chaptersLink = chaptersObj.optionalString("link", "chapters.link")?.trim() ?: "a@href"
        validateRequiredSelector(chaptersLink, allowRegex = true, path = "chapters.link")
        val chaptersReverse = chaptersObj.optionalBoolean("reverse", "chapters.reverse") ?: false
        val chaptersPagination = parsePagination(
            chaptersObj.optionalObject("pagination", "chapters.pagination"),
            "chapters.pagination",
            chaptersUrl,
        )
        val chapters = SourceChaptersRule(
            url = chaptersUrl,
            list = chaptersList,
            title = chaptersTitle,
            link = chaptersLink,
            reverse = chaptersReverse,
            pagination = chaptersPagination,
        )
        val contentObj = root.requireObject("content", "content")
        val contentUrl = contentObj.optionalString("url", "content.url")?.trim() ?: "{{chapterUrl}}"
        SourceTemplates.validateResolvableUrl(contentUrl, CONTENT_VARS, baseUrl, "content.url")?.let { fail(it) }
        val contentSelector = contentObj.requireString("selector", "content.selector").trim()
        validateRequiredPlain(contentSelector, allowRegex = true, path = "content.selector")
        val paragraph = contentObj.optionalString("paragraph", "content.paragraph").orEmpty().trim()
        validateOptionalPlain(paragraph, allowRegex = false, path = "content.paragraph")
        val remove = parseStringList(contentObj, "remove", "content.remove", maxSize = 30, maxLength = 200)
        remove.forEachIndexed { index, selector ->
            validateRequiredPlain(selector, allowRegex = false, path = "content.remove[$index]")
        }
        val replacements = parseReplacements(contentObj)
        val nextPage = contentObj.optionalString("nextPage", "content.nextPage").orEmpty().trim()
        validateOptionalSelector(nextPage, allowRegex = true, path = "content.nextPage")
        val maxPages = contentObj.optionalInt("maxPages", "content.maxPages") ?: 1
        if (maxPages !in 1..SourceDefinition.MAX_PAGES) {
            fail("字段 content.maxPages 应在 1 到 ${SourceDefinition.MAX_PAGES} 之间")
        }
        if (maxPages > 1 && nextPage.isEmpty()) {
            fail("content.maxPages 大于 1 时必须填写 nextPage")
        }
        val content = SourceContentRule(
            url = contentUrl,
            selector = contentSelector,
            paragraph = paragraph,
            remove = remove,
            replacements = replacements,
            nextPage = nextPage,
            maxPages = maxPages,
        )
        return SourceDefinition(
            sourceKey = sourceKey,
            name = name,
            description = description,
            baseUrl = baseUrl,
            charset = charset,
            headers = headers,
            search = search,
            detail = detail,
            chapters = chapters,
            content = content,
        )
    }

    private fun validateBaseUrl(baseUrl: String) {
        if (baseUrl.isEmpty()) fail("字段 baseUrl 不能为空")
        if (baseUrl.any { it.isWhitespace() || it.isISOControl() }) fail("字段 baseUrl 不能包含空白或控制字符")
        val error = runCatching { SourceTemplates.resolveHttpUrl(baseUrl, baseUrl, "baseUrl") }.exceptionOrNull()
        if (error != null) fail("字段 baseUrl 必须是 http/https 绝对地址")
    }

    private fun parseHeaders(obj: JsonObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        if (obj.size() > 30) fail("headers 最多设置 30 项")
        val result = LinkedHashMap<String, String>()
        for ((key, value) in obj.entrySet()) {
            if (key.length > 128 || !HEADER_NAME.matches(key)) fail("headers 中的名称无效：$key")
            if (!value.isJsonPrimitive || !value.asJsonPrimitive.isString) fail("headers.$key 应为字符串")
            val text = value.asString
            if (text.length > 4096) fail("headers.$key 过长")
            if (text.any { it == '\r' || it == '\n' || it == '\u0000' }) fail("headers.$key 不能包含换行或控制字符")
            result[key] = text.trim()
        }
        return result
    }

    private fun parsePagination(obj: JsonObject?, path: String, urlTemplate: String): SourcePagination? {
        if (obj == null) return null
        val start = obj.optionalInt("start", "$path.start") ?: 1
        val step = obj.optionalInt("step", "$path.step") ?: 1
        val maxPages = obj.optionalInt("maxPages", "$path.maxPages") ?: 1
        if (start < 1 || start > 100000) fail("字段 $path.start 应在 1 到 100000 之间")
        if (step !in 1..1000) fail("字段 $path.step 应在 1 到 1000 之间")
        if (maxPages !in 1..SourceDefinition.MAX_PAGES) {
            fail("字段 $path.maxPages 应在 1 到 ${SourceDefinition.MAX_PAGES} 之间")
        }
        if (maxPages > 1 && !urlTemplate.contains("{{page}}")) {
            fail("$path 的 maxPages 大于 1 时 URL 模板必须包含 {{page}}")
        }
        return SourcePagination(start = start, step = step, maxPages = maxPages)
    }

    private fun parseStringList(
        obj: JsonObject,
        key: String,
        path: String,
        maxSize: Int,
        maxLength: Int,
    ): List<String> {
        val element = obj.get(key) ?: return emptyList()
        if (element.isJsonNull) return emptyList()
        if (!element.isJsonArray) fail("字段 $path 应为字符串数组")
        val array = element.asJsonArray
        if (array.size() > maxSize) fail("字段 $path 最多 $maxSize 项")
        val result = ArrayList<String>(array.size())
        for ((index, item) in array.withIndex()) {
            if (!item.isJsonPrimitive || !item.asJsonPrimitive.isString) fail("字段 $path[$index] 应为字符串")
            val text = item.asString.trim()
            if (text.isEmpty()) fail("字段 $path[$index] 不能为空")
            if (text.length > maxLength) fail("字段 $path[$index] 不能超过 $maxLength 个字符")
            result.add(text)
        }
        return result
    }

    private fun parseReplacements(obj: JsonObject): List<SourceReplacement> {
        val element = obj.get("replacements") ?: return emptyList()
        if (element.isJsonNull) return emptyList()
        if (!element.isJsonArray) fail("字段 content.replacements 应为对象数组")
        val array = element.asJsonArray
        if (array.size() > 50) fail("字段 content.replacements 最多 50 项")
        val result = ArrayList<SourceReplacement>(array.size())
        for ((index, item) in array.withIndex()) {
            val path = "content.replacements[$index]"
            if (!item.isJsonObject) fail("字段 $path 应为对象")
            val entry = item.asJsonObject
            val pattern = entry.requireString("pattern", "$path.pattern")
            if (pattern.isEmpty()) fail("字段 $path.pattern 不能为空")
            try {
                Regex(pattern)
            } catch (e: PatternSyntaxException) {
                fail("字段 $path.pattern 的正则表达式无效：${e.description}")
            }
            val replacement = entry.optionalString("replacement", "$path.replacement").orEmpty()
            result.add(SourceReplacement(pattern = pattern, replacement = replacement))
        }
        return result
    }

    private fun validateRequiredSelector(raw: String, allowRegex: Boolean, path: String) {
        if (raw.isBlank()) fail("字段 $path 不能为空")
        SourceSelectors.validate(raw, allowRegex, path)?.let { fail(it) }
    }

    private fun validateOptionalSelector(raw: String, allowRegex: Boolean, path: String) {
        if (raw.isBlank()) return
        SourceSelectors.validate(raw, allowRegex, path)?.let { fail(it) }
    }

    private fun validateRequiredPlain(raw: String, allowRegex: Boolean, path: String) {
        if (raw.isBlank()) fail("字段 $path 不能为空")
        SourceSelectors.validatePlain(raw, allowRegex, path)?.let { fail(it) }
    }

    private fun validateOptionalPlain(raw: String, allowRegex: Boolean, path: String) {
        if (raw.isBlank()) return
        SourceSelectors.validatePlain(raw, allowRegex, path)?.let { fail(it) }
    }

    private fun JsonObject.requireString(key: String, path: String): String {
        val element = get(key) ?: fail("缺少必填字段 $path")
        if (element.isJsonNull) fail("字段 $path 不能为空")
        if (!element.isJsonPrimitive || !element.asJsonPrimitive.isString) fail("字段 $path 应为字符串")
        return element.asString
    }

    private fun JsonObject.optionalString(key: String, path: String): String? {
        val element = get(key) ?: return null
        if (element.isJsonNull) return null
        if (!element.isJsonPrimitive || !element.asJsonPrimitive.isString) fail("字段 $path 应为字符串")
        return element.asString
    }

    private fun JsonObject.requireInt(key: String, path: String): Int {
        val element = get(key) ?: fail("缺少必填字段 $path")
        return element.toIntOrFail(path)
    }

    private fun JsonObject.optionalInt(key: String, path: String): Int? {
        val element = get(key) ?: return null
        if (element.isJsonNull) return null
        return element.toIntOrFail(path)
    }

    private fun JsonElement.toIntOrFail(path: String): Int {
        if (isJsonNull) fail("字段 $path 不能为空")
        if (!isJsonPrimitive || !asJsonPrimitive.isNumber) fail("字段 $path 应为整数")
        val value = try {
            asBigDecimal
        } catch (_: Exception) {
            fail("字段 $path 应为整数")
        }
        return try {
            value.intValueExact()
        } catch (_: ArithmeticException) {
            fail("字段 $path 应为整数")
        }
    }

    private fun JsonObject.optionalBoolean(key: String, path: String): Boolean? {
        val element = get(key) ?: return null
        if (element.isJsonNull) return null
        if (!element.isJsonPrimitive || !element.asJsonPrimitive.isBoolean) fail("字段 $path 应为布尔值 true/false")
        return element.asBoolean
    }

    private fun JsonObject.requireObject(key: String, path: String): JsonObject {
        val element = get(key) ?: fail("缺少必填字段 $path")
        if (element.isJsonNull) fail("字段 $path 不能为空")
        if (!element.isJsonObject) fail("字段 $path 应为对象")
        return element.asJsonObject
    }

    private fun JsonObject.optionalObject(key: String, path: String): JsonObject? {
        val element = get(key) ?: return null
        if (element.isJsonNull) return null
        if (!element.isJsonObject) fail("字段 $path 应为对象")
        return element.asJsonObject
    }
}
