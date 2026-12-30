package com.zenkit.reader.domain.epub

import com.zenkit.reader.domain.content.ContentBlock
import java.io.IOException

/** EPUB 结构或内容不可用（坏文件、缺少清单、DRM 等）时抛出，message 直接作为导入失败提示。 */
class EpubFormatException(message: String, cause: Throwable? = null) : IOException(message, cause)

data class EpubMetadata(
    val title: String? = null,
    val author: String? = null,
    val language: String? = null,
)

data class EpubChapter(
    val index: Int,
    val title: String,
    val source: String,
    val blocks: List<ContentBlock>,
    val charCount: Int,
)

data class EpubTocEntry(
    val title: String,
    val target: String,
)

data class EpubBook(
    val versionLabel: String,
    val metadata: EpubMetadata,
    val chapters: List<EpubChapter>,
    val toc: List<EpubTocEntry> = emptyList(),
)
