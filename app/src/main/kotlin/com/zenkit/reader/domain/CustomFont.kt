package com.zenkit.reader.domain

import com.zenkit.reader.domain.font.FontFormat

/** 用户通过系统文件选择器导入并保存在应用私有目录的自定义字体。 */
data class CustomFont(
    val id: Long,
    val name: String,
    val fileName: String,
    val format: FontFormat,
    val importedAt: Long,
)

/** 自定义字体展示名的推导规则：去掉文件扩展名，空白时使用兜底名称。 */
object FontNames {
    const val FALLBACK = "自定义字体"
    const val MAX_LENGTH = 40

    fun fromDisplayName(displayName: String): String {
        val base = displayName.substringBeforeLast('.', displayName).trim()
        return base.take(MAX_LENGTH).ifBlank { FALLBACK }
    }
}
