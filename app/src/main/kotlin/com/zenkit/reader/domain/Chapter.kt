package com.zenkit.reader.domain

/**
 * 章节索引：在应用私有 UTF-8 文本文件中的字节区间，以及章节字符数。
 * 所有偏移都指向行首（合法的 UTF-8 字符边界），可按需只读取当前章节。
 */
data class Chapter(
    val index: Int,
    val title: String,
    val startOffset: Long,
    val endOffset: Long,
    val charCount: Int,
) {
    val byteLength: Long get() = (endOffset - startOffset).coerceAtLeast(0L)
}
