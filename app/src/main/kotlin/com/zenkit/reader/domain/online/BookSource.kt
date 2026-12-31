package com.zenkit.reader.domain.online

/** 分页规则：起始页码、步长与最多抓取页数（含起始页）。 */
data class SourcePagination(
    val start: Int = 1,
    val step: Int = 1,
    val maxPages: Int = 1,
)

data class SourceSearchRule(
    val url: String,
    val list: String,
    val title: String,
    val author: String = "",
    val link: String = "a@href",
    val cover: String = "",
    val pagination: SourcePagination? = null,
)

data class SourceDetailRule(
    val url: String = "{{bookUrl}}",
    val title: String = "",
    val author: String = "",
    val intro: String = "",
    val cover: String = "",
)

data class SourceChaptersRule(
    val url: String = "{{bookUrl}}",
    val list: String,
    val title: String = "",
    val link: String = "a@href",
    val reverse: Boolean = false,
    val pagination: SourcePagination? = null,
)

data class SourceReplacement(
    val pattern: String,
    val replacement: String = "",
)

data class SourceContentRule(
    val url: String = "{{chapterUrl}}",
    val selector: String,
    val paragraph: String = "",
    val remove: List<String> = emptyList(),
    val replacements: List<SourceReplacement> = emptyList(),
    val nextPage: String = "",
    val maxPages: Int = 1,
)

/** 自研 JSON 书源规则定义（format = zenkit-reader-source，version = 1）。 */
data class SourceDefinition(
    val sourceKey: String,
    val name: String,
    val description: String = "",
    val baseUrl: String,
    val charset: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val search: SourceSearchRule,
    val detail: SourceDetailRule? = null,
    val chapters: SourceChaptersRule,
    val content: SourceContentRule,
) {
    companion object {
        const val MAX_PAGES = 20
    }
}

/** 已保存到本机的书源。 */
data class BookSource(
    val id: Long,
    val definition: SourceDefinition,
    val enabled: Boolean,
    val builtInDemo: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)
