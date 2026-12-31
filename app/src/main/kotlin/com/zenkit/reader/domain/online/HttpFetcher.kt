package com.zenkit.reader.domain.online

data class HttpRequest(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
)

data class HttpResponse(
    val url: String,
    val statusCode: Int,
    val contentType: String?,
    val body: ByteArray,
)

/** 可替换的网络抓取接口：单元测试中注入假实现，真实实现见 data.network.UrlConnectionHttpFetcher。 */
interface HttpFetcher {
    suspend fun fetch(request: HttpRequest): HttpResponse
}
