package com.zenkit.reader.domain

/** 书籍格式：TXT、EPUB（EPUB 2 / 3 由内置解析器处理）与在线书源书籍。 */
enum class BookFormat(val label: String) {
    TXT("TXT"),
    EPUB("EPUB"),
    ONLINE("在线"),
}

/** 书架排序方式。 */
enum class ShelfSort(val label: String) {
    RECENT_READ("最近阅读"),
    RECENT_IMPORTED("最近导入"),
    TITLE("书名"),
    AUTHOR("作者"),
}

data class Book(
    val id: Long,
    val title: String,
    val author: String?,
    val format: BookFormat,
    val fileName: String,
    val filePath: String,
    val encoding: String,
    val charCount: Long,
    val chapterCount: Int,
    val importedAt: Long,
    val lastReadAt: Long?,
    /** 在线书籍所属书源本地 id；本地 TXT / EPUB 为 null。 */
    val sourceId: Long? = null,
    /** 在线书籍详情页地址；本地书籍为空字符串。 */
    val bookUrl: String = "",
)

/** 阅读进度：定位器 + 全书百分比，用于书架展示与进入阅读页时的恢复。 */
data class ReadingProgress(
    val bookId: Long,
    val locator: Locator,
    val percent: Float,
    val updatedAt: Long,
)

/** 书签：保存某个位置的定位器、摘录与可选备注。 */
data class Bookmark(
    val id: Long,
    val bookId: Long,
    val locator: Locator,
    val createdAt: Long,
    val note: String = "",
)

/** 书签备注的规范化规则：去掉首尾空白并限制长度。 */
object BookmarkNotes {
    const val MAX_LENGTH = 200

    fun normalize(raw: String): String = raw.trim().take(MAX_LENGTH)
}

/** 书架条目：书籍 + 最近一次阅读进度（未读过为 null）。 */
data class ShelfBook(
    val book: Book,
    val progress: ReadingProgress?,
) {
    val percent: Float get() = progress?.percent ?: 0f

    val lastReadAt: Long? get() = progress?.updatedAt ?: book.lastReadAt

    val chapterIndex: Int get() = progress?.locator?.chapterIndex ?: 0
}
