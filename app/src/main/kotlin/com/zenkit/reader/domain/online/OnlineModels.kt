package com.zenkit.reader.domain.online

/** 书源或网络访问失败时抛出的异常，消息面向用户。 */
class SourceException(message: String) : Exception(message)

data class OnlineSearchItem(
    val sourceId: Long,
    val sourceName: String,
    val title: String,
    val author: String?,
    val bookUrl: String,
    val coverUrl: String?,
)

data class OnlineBookDetail(
    val title: String? = null,
    val author: String? = null,
    val intro: String = "",
    val coverUrl: String? = null,
)

data class OnlineChapterItem(
    val title: String,
    val url: String,
)

data class OnlineSourceError(
    val sourceName: String,
    val message: String,
)

data class OnlineSearchOutcome(
    val items: List<OnlineSearchItem> = emptyList(),
    val errors: List<OnlineSourceError> = emptyList(),
)

data class CacheResult(
    val total: Int,
    val cached: Int,
    val failures: List<String> = emptyList(),
)
