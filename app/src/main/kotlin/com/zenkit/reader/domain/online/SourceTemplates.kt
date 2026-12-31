package com.zenkit.reader.domain.online

import java.net.URI
import java.net.URLEncoder

/**
 * URL 模板变量展开与 http/https 地址解析。
 * 文本类变量（key 等）按 UTF-8 百分号编码；地址类变量（baseUrl、bookUrl、chapterUrl）原样插入，避免二次编码。
 */
internal object SourceTemplates {
    private val VAR = Regex("\\{\\{\\s*([^{}]*?)\\s*\\}\\}")
    private val RAW_VARS = setOf("baseUrl", "bookUrl", "chapterUrl")

    fun validate(template: String, allowed: Set<String>, path: String): String? {
        if (template.isBlank()) return "$path 不能为空"
        val leftover = template.replace(VAR, "")
        if (leftover.contains("{{") || leftover.contains("}}")) {
            return "$path 模板变量格式错误，应写作 {{变量名}}"
        }
        for (match in VAR.findAll(template)) {
            val name = match.groupValues[1]
            if (name.isEmpty() || !name.all { it.isLetterOrDigit() || it == '_' }) {
                return "$path 模板变量名无效：{{$name}}"
            }
            if (name !in allowed) {
                return "$path 使用了未知变量 {{$name}}，可用变量：${allowed.sorted().joinToString("、")}"
            }
        }
        return null
    }

    fun expand(template: String, variables: Map<String, String>): String =
        VAR.replace(template) { match ->
            val name = match.groupValues[1]
            val value = variables[name]
                ?: throw SourceException("书源模板使用了未知变量 {{$name}}")
            if (name in RAW_VARS) {
                value
            } else {
                URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")
            }
        }

    /** 将模板展开后的相对 / 绝对地址解析为 http/https 绝对地址，拒绝 javascript:、data: 等协议。 */
    fun resolveHttpUrl(baseUrl: String, raw: String, path: String = "链接"): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) throw SourceException("$path 为空")
        val sanitized = trimmed.replace(" ", "%20")
        val resolved = try {
            URI(baseUrl).resolve(sanitized).toString()
        } catch (_: Exception) {
            throw SourceException("$path 不是有效的地址：$trimmed")
        }
        val uri = try {
            URI(resolved)
        } catch (_: Exception) {
            throw SourceException("$path 不是有效的地址：$trimmed")
        }
        val scheme = uri.scheme?.lowercase()
        if ((scheme != "http" && scheme != "https") || uri.host.isNullOrBlank()) {
            throw SourceException("$path 仅支持 http/https 地址：$trimmed")
        }
        return resolved
    }

    /** 校验模板展开后的示例地址是否为合法 http/https 地址。 */
    fun validateResolvableUrl(template: String, allowed: Set<String>, baseUrl: String, path: String): String? {
        validate(template, allowed, path)?.let { return it }
        val samples = allowed.associateWith { "sample" } + mapOf(
            "page" to "1",
            "baseUrl" to baseUrl,
            "bookUrl" to "$baseUrl/sample-book",
            "chapterUrl" to "$baseUrl/sample-chapter",
        )
        val expanded = runCatching { expand(template, samples) }.getOrNull() ?: return "$path 模板语法无效"
        return runCatching {
            resolveHttpUrl(baseUrl, expanded, path)
            null
        }.getOrElse { it.message ?: "$path 不是有效的 http/https 地址" }
    }
}
