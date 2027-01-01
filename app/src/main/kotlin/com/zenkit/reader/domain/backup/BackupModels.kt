package com.zenkit.reader.domain.backup

import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.BookReaderOverrides
import com.zenkit.reader.domain.ReaderSettings

/** 备份文件中的全部阅读数据：书架（含进度/书签/分组/按书设置）、全局设置与书源。 */
data class BackupData(
    val settings: ReaderSettings,
    val groups: List<BackupGroup>,
    val books: List<BackupBook>,
    val sources: List<BackupSource>,
)

data class BackupGroup(
    val name: String,
    val createdAt: Long,
)

data class BackupBook(
    val title: String,
    val author: String?,
    val format: BookFormat,
    val fileName: String,
    val bookUrl: String,
    val encoding: String,
    val charCount: Long,
    val chapterCount: Int,
    val importedAt: Long,
    val lastReadAt: Long?,
    val progress: BackupProgress?,
    val bookmarks: List<BackupBookmark>,
    val groupNames: List<String>,
    val overrides: BookReaderOverrides?,
) {
    /** 跨设备匹配同一本书的标识：本地书按格式 + 文件名 + 书名，在线书额外带 bookUrl。 */
    fun identityKey(): String = bookIdentityKey(format, fileName, title, bookUrl)
}

data class BackupProgress(
    val chapterIndex: Int,
    val charOffset: Int,
    val excerpt: String,
    val percent: Float,
    val updatedAt: Long,
)

data class BackupBookmark(
    val chapterIndex: Int,
    val charOffset: Int,
    val excerpt: String,
    val createdAt: Long,
    val note: String,
)

/** 书源记录：definitionJson 为原始书源 JSON，恢复时会重新校验后导入。 */
data class BackupSource(
    val sourceKey: String,
    val name: String,
    val definitionJson: String,
    val enabled: Boolean,
    val builtInDemo: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

fun bookIdentityKey(
    format: BookFormat,
    fileName: String,
    title: String,
    bookUrl: String,
): String = "${format.name}|$fileName|$title|$bookUrl"
