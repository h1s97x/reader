package com.zenkit.reader.domain.text

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * 支持探测与转码的文本编码。
 * 顺序即探测优先级：带 BOM 的编码优先，其后 UTF-8（严格校验 + 文本合理性）、GBK、GB18030，最后回退容错 UTF-8。
 */
enum class TextEncoding(
    val displayName: String,
    val charsetName: String,
    val bom: ByteArray,
) {
    UTF8_BOM("UTF-8 BOM", "UTF-8", byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())),
    UTF16_LE("UTF-16LE", "UTF-16LE", byteArrayOf(0xFF.toByte(), 0xFE.toByte())),
    UTF16_BE("UTF-16BE", "UTF-16BE", byteArrayOf(0xFE.toByte(), 0xFF.toByte())),
    UTF8("UTF-8", "UTF-8", ByteArray(0)),
    GBK("GBK", "GBK", ByteArray(0)),
    GB18030("GB18030", "GB18030", ByteArray(0)),
    UTF8_LOSSY("UTF-8（容错）", "UTF-8", ByteArray(0)),
    ;

    val charset: Charset get() = Charset.forName(charsetName)

    val bomLength: Int get() = bom.size
}

/**
 * 编码探测：读取文件前 64KB 样本判断编码。
 * 纯 JVM 实现，不依赖 Android。
 */
object CharsetDetector {
    const val SAMPLE_SIZE = 64 * 1024

    private val GBK = Charset.forName("GBK")
    private val GB18030 = Charset.forName("GB18030")

    fun detect(sample: ByteArray, length: Int = sample.size): TextEncoding {
        val size = length.coerceIn(0, sample.size)
        if (size == 0) return TextEncoding.UTF8
        if (startsWith(sample, size, TextEncoding.UTF8_BOM.bom)) return TextEncoding.UTF8_BOM
        if (startsWith(sample, size, TextEncoding.UTF16_LE.bom)) return TextEncoding.UTF16_LE
        if (startsWith(sample, size, TextEncoding.UTF16_BE.bom)) return TextEncoding.UTF16_BE
        detectUtf16WithoutBom(sample, size)?.let { return it }
        if (decodesStrictly(sample, size, Charsets.UTF_8)) {
            val decoded = decodeLossy(sample, size, Charsets.UTF_8)
            if (isPlausibleText(decoded)) return TextEncoding.UTF8
        }
        if (decodesStrictly(sample, size, GBK)) return TextEncoding.GBK
        if (decodesStrictly(sample, size, GB18030)) return TextEncoding.GB18030
        return TextEncoding.UTF8_LOSSY
    }

    private fun startsWith(sample: ByteArray, size: Int, prefix: ByteArray): Boolean {
        if (prefix.isEmpty() || size < prefix.size) return false
        for (i in prefix.indices) {
            if (sample[i] != prefix[i]) return false
        }
        return true
    }

    /**
     * 无 BOM 的 UTF-16 启发式：样本中约一半以上的字节为 0x00 时，按零字节奇偶位置判断 LE / BE。
     * 纯中文 UTF-16 几乎没有 0x00 字节，不在此列（中文 TXT 绝大多数为 UTF-8 / GB 系列）。
     */
    private fun detectUtf16WithoutBom(bytes: ByteArray, size: Int): TextEncoding? {
        val probe = minOf(size, 4096)
        if (probe < 4) return null
        var evenZero = 0
        var oddZero = 0
        for (i in 0 until probe) {
            if (bytes[i].toInt() == 0) {
                if (i % 2 == 0) evenZero++ else oddZero++
            }
        }
        val zeros = evenZero + oddZero
        if (zeros * 10 < probe * 3) return null
        return if (oddZero >= evenZero) TextEncoding.UTF16_LE else TextEncoding.UTF16_BE
    }

    /**
     * 严格解码校验。endOfInput = false：样本末尾被截断的多字节序列视为未完成（下溢），不算错误，
     * 这样按 64KB 截断的 UTF-8 / GBK 样本不会被误判为非法。
     */
    private fun decodesStrictly(bytes: ByteArray, size: Int, charset: Charset): Boolean {
        val decoder = charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            val out = CharBuffer.allocate(size + 16)
            val result = decoder.decode(ByteBuffer.wrap(bytes, 0, size), out, false)
            !result.isError
        } catch (_: Exception) {
            false
        }
    }

    private fun decodeLossy(bytes: ByteArray, size: Int, charset: Charset): String {
        val decoder = charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
        val out = CharBuffer.allocate(size + 16)
        decoder.decode(ByteBuffer.wrap(bytes, 0, size), out, false)
        out.flip()
        return out.toString()
    }

    /**
     * 判断 UTF-8 严格解码结果是否像正常文本：允许 ASCII 可打印字符、CJK 汉字、中文标点与全角符号、
     * 常见通用标点 / 符号 / 拉丁补充字符与代理项。短 GBK 文本（如「中文」）的字节可能恰好是合法
     * UTF-8，但会解成希伯来 / 希腊等异常字符，因此借合理性判断排除。
     */
    private fun isPlausibleText(text: CharSequence): Boolean {
        if (text.isEmpty()) return true
        var plausible = 0
        var total = 0
        for (ch in text) {
            total++
            if (isPlausibleChar(ch)) plausible++
        }
        return plausible * 10 >= total * 9
    }

    private fun isPlausibleChar(ch: Char): Boolean = when (ch.code) {
        in 0x09..0x0A, 0x0D -> true
        in 0x20..0x7E -> true
        in 0xA0..0xFF -> true
        in 0x2010..0x206F -> true
        in 0x2E80..0x303F -> true
        in 0x3040..0x30FF -> true
        in 0x3400..0x4DBF -> true
        in 0x4E00..0x9FFF -> true
        in 0xF900..0xFAFF -> true
        in 0xFF00..0xFFEF -> true
        in 0xD800..0xDFFF -> true
        else -> false
    }
}
