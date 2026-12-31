package com.zenkit.reader.domain.online

internal class FakeHttpFetcher(private val handler: (HttpRequest) -> HttpResponse) : HttpFetcher {
    val requests = ArrayList<HttpRequest>()

    override suspend fun fetch(request: HttpRequest): HttpResponse {
        requests.add(request)
        return handler(request)
    }
}

internal fun encodeGbk(text: String): ByteArray = text.toByteArray(charset("GBK"))

internal fun htmlResponse(
    url: String,
    html: String,
    contentType: String? = "text/html; charset=UTF-8",
    status: Int = 200,
    charsetName: String = "UTF-8",
): HttpResponse = HttpResponse(
    url = url,
    statusCode = status,
    contentType = contentType,
    body = html.toByteArray(charset(charsetName)),
)
