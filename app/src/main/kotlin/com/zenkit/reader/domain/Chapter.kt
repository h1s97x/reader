package com.zenkit.reader.domain

/**
 * 章节索引：TXT 记录应用私有 UTF-8 文本文件中的字节区间（偏移指向行首，可按需只读当前章节）；
 * EPUB 记录压缩包内的条目路径 [source]；在线书源书籍记录章节页面 URL，均不参与字节区间读取。
 * [charCount] 为章节正文字符数（在线章节缓存后更新），用于进度百分比加权。
 */
data class Chapter(
    val index: Int,
    val title: String,
    val startOffset: Long,
    val endOffset: Long,
    val charCount: Int,
    val source: String = "",
) {
    val byteLength: Long get() = (endOffset - startOffset).coerceAtLeast(0L)
}
