package com.zenkit.reader.data.network

import com.zenkit.reader.domain.online.HttpFetcher
import com.zenkit.reader.domain.online.HttpRequest
import com.zenkit.reader.domain.online.HttpResponse
import com.zenkit.reader.domain.online.SourceException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * 基于 HttpURLConnection 的真实网络抓取实现（不引入 OkHttp）：
 * 仅允许 http/https，不携带 Cookie，限制响应大小，并把网络异常转换为面向用户的中文提示。
 */
class UrlConnectionHttpFetcher(
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 20_000,
    private val maxBytes: Int = MAX_RESPONSE_BYTES,
) : HttpFetcher {
    override suspend fun fetch(request: HttpRequest): HttpResponse = withContext(Dispatchers.IO) {
        val url = try {
            URL(request.url)
        } catch (_: Exception) {
            throw SourceException("地址格式无效：${request.url}")
        }
        if (url.protocol != "http" && url.protocol != "https") {
            throw SourceException("仅支持 http/https 地址")
        }
        var connection: HttpURLConnection? = null
        try {
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
                useCaches = false
                for ((key, value) in request.headers) setRequestProperty(key, value)
            }
            val status = connection.responseCode
            val contentType = connection.contentType
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) {
                        val limitMb = maxBytes / (1024 * 1024)
                        throw SourceException("响应内容过大（超过 $limitMb MB）")
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: ByteArray(0)
            HttpResponse(
                url = connection.url.toString(),
                statusCode = status,
                contentType = contentType,
                body = body,
            )
        } catch (e: SourceException) {
            throw e
        } catch (_: SocketTimeoutException) {
            throw SourceException("请求超时，请检查网络或稍后重试")
        } catch (_: UnknownHostException) {
            throw SourceException("无法连接服务器，请检查网络或书源地址")
        } catch (_: SSLException) {
            throw SourceException("HTTPS 连接失败，请检查网络或证书")
        } catch (_: IOException) {
            throw SourceException("网络请求失败，请检查网络后重试")
        } finally {
            connection?.disconnect()
        }
    }

    companion object {
        const val MAX_RESPONSE_BYTES = 5 * 1024 * 1024
    }
}
