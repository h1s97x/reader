package com.zenkit.reader.domain

/**
 * 阅读定位器：章节序号（0 起）+ 章节内字符偏移（UTF-16，段落起始位置）+ 摘录。
 * 摘录用于书架「继续阅读」、书签列表与进度展示，不参与定位计算。
 */
data class Locator(
    val chapterIndex: Int,
    val charOffset: Int,
    val excerpt: String,
) {
    companion object {
        val START = Locator(chapterIndex = 0, charOffset = 0, excerpt = "")
    }
}
