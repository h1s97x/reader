package com.zenkit.reader.domain.online

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale

/** 响应解码：书源指定编码 > Content-Type 声明编码 > BOM > UTF-8。 */
internal object SourceEncoding {
    private val CONTENT_TYPE_CHARSET = Regex("(?i)charset\\s*=\\s*\"?([^\";\\s]+)\"?")

    fun isSupported(name: String): Boolean = runCatching { Charset.isSupported(name.trim()) }.getOrDefault(false)

    fun decode(bytes: ByteArray, contentType: String?, sourceCharset: String?): String {
        val charset = resolveCharset(bytes, contentType, sourceCharset)
        val start = bomLength(bytes, charset)
        val decoder = charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
        val text = decoder.decode(ByteBuffer.wrap(bytes, start, bytes.size - start)).toString()
        return text.removePrefix("\uFEFF")
    }

    private fun resolveCharset(bytes: ByteArray, contentType: String?, sourceCharset: String?): Charset {
        val declaredSource = sourceCharset?.trim()?.takeIf { it.isNotEmpty() && isSupported(it) }
        if (declaredSource != null) return Charset.forName(declaredSource)
        val declaredHeader = contentType?.let { CONTENT_TYPE_CHARSET.find(it)?.groupValues?.get(1)?.trim() }
        if (!declaredHeader.isNullOrEmpty() && isSupported(declaredHeader)) return Charset.forName(declaredHeader)
        val bom = detectBom(bytes)
        if (bom != null) return bom
        return Charsets.UTF_8
    }

    private fun detectBom(bytes: ByteArray): Charset? {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return Charsets.UTF_8
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return Charsets.UTF_16LE
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return Charsets.UTF_16BE
        }
        return null
    }

    private fun bomLength(bytes: ByteArray, charset: Charset): Int {
        val name = charset.name().uppercase(Locale.ROOT)
        if (name == "UTF-8" && startsWith(bytes, 0xEF, 0xBB, 0xBF)) return 3
        if (name.startsWith("UTF-16") && (startsWith(bytes, 0xFF, 0xFE) || startsWith(bytes, 0xFE, 0xFF))) return 2
        return 0
    }

    private fun startsWith(bytes: ByteArray, vararg prefix: Int): Boolean =
        bytes.size >= prefix.size && prefix.indices.all { bytes[it] == prefix[it].toByte() }
}
