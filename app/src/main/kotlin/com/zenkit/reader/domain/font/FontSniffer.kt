package com.zenkit.reader.domain.font

/** 支持导入的字体格式：TrueType 与 OpenType（单字体文件）。 */
enum class FontFormat(val extension: String, val label: String) {
    TTF("ttf", "TTF"),
    OTF("otf", "OTF"),
}

sealed interface FontSniffResult {
    data class Supported(val format: FontFormat) : FontSniffResult

    /** TTC 字体集合：暂不支持，需要给出明确提示。 */
    data object Collection : FontSniffResult

    data object Invalid : FontSniffResult
}

/** 按文件头识别 sfnt 字体格式，导入时用于拒绝伪装成字体的普通文件与暂不支持的 TTC 集合。 */
object FontSniffer {
    private const val MIN_HEADER_BYTES = 12
    private const val SFNT_TRUETYPE = 0x00010000
    private const val SFNT_TRUE = 0x74727565 // 'true'
    private const val SFNT_TYP1 = 0x74797031 // 'typ1'
    private const val SFNT_OTTO = 0x4F54544F // 'OTTO'
    private const val SFNT_TTC = 0x74746366 // 'ttcf'

    fun sniff(header: ByteArray): FontSniffResult {
        if (header.size < MIN_HEADER_BYTES) return FontSniffResult.Invalid
        val tag = uint32(header, 0)
        val tableCount = ((header[4].toInt() and 0xFF) shl 8) or (header[5].toInt() and 0xFF)
        return when (tag) {
            SFNT_TTC -> FontSniffResult.Collection
            SFNT_OTTO -> if (tableCount > 0) FontSniffResult.Supported(FontFormat.OTF) else FontSniffResult.Invalid
            SFNT_TRUETYPE, SFNT_TRUE, SFNT_TYP1 ->
                if (tableCount > 0) FontSniffResult.Supported(FontFormat.TTF) else FontSniffResult.Invalid
            else -> FontSniffResult.Invalid
        }
    }

    private fun uint32(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
}
