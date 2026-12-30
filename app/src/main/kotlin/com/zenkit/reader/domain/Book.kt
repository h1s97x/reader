package com.zenkit.reader.domain

/** 书籍格式。M0 仅支持 TXT，EPUB 留待 M1（通过 Readium 接入）。 */
enum class BookFormat(val label: String) {
    TXT("TXT"),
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
)

/** 阅读进度：定位器 + 全书百分比，用于书架展示与进入阅读页时的恢复。 */
data class ReadingProgress(
    val bookId: Long,
    val locator: Locator,
    val percent: Float,
    val updatedAt: Long,
)

/** 书签：保存某个位置的定位器与摘录。 */
data class Bookmark(
    val id: Long,
    val bookId: Long,
    val locator: Locator,
    val createdAt: Long,
)

/** 书架条目：书籍 + 最近一次阅读进度（未读过为 null）。 */
data class ShelfBook(
    val book: Book,
    val progress: ReadingProgress?,
) {
    val percent: Float get() = progress?.percent ?: 0f

    val lastReadAt: Long? get() = progress?.updatedAt ?: book.lastReadAt

    val chapterIndex: Int get() = progress?.locator?.chapterIndex ?: 0
}
