package com.zenkit.reader.domain

/** 书架自定义分组（标签）：一本书可同时归入多个分组。 */
data class BookGroup(
    val id: Long,
    val name: String,
    val createdAt: Long,
)

/** 分组名称规范化与校验：去掉首尾空白、合并连续空白，限制长度。 */
object GroupNames {
    const val MAX_LENGTH = 20
    private val WHITESPACE_RUN = Regex("\\s+")

    fun normalize(raw: String): String = raw.trim().replace(WHITESPACE_RUN, " ")

    /** 返回错误提示；合法时返回 null。 */
    fun validate(raw: String): String? {
        val name = normalize(raw)
        return when {
            name.isEmpty() -> "分组名称不能为空"
            name.length > MAX_LENGTH -> "分组名称不能超过 $MAX_LENGTH 个字"
            else -> null
        }
    }
}
