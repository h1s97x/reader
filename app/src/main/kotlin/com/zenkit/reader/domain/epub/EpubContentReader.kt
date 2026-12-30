package com.zenkit.reader.domain.epub

import com.zenkit.reader.domain.content.ChapterContent
import com.zenkit.reader.domain.content.ContentOutline

/** 按章节条目路径读取 EPUB 章节内容（导入时用于生成书签/进度字符数，阅读时按需加载）。 */
class EpubContentReader(private val archive: EpubArchive) {
    fun readChapter(source: String): ChapterContent {
        val xhtml = archive.readText(source)
            ?: throw EpubFormatException("EPUB 章节文件缺失：$source")
        val blocks = EpubContentParser.parseXhtml(xhtml, source, archive)
        return ChapterContent(blocks = blocks, charCount = ContentOutline.endOffset(blocks))
    }

    fun readResource(path: String): ByteArray? = archive.readBytes(path)
}
