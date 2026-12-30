package com.zenkit.reader.data

import java.io.InputStream

/** 按扩展名分发导入：.epub 走 EPUB 解析，其余按 TXT 处理。 */
class BookImporter(
    private val txtImporter: TxtBookImporter,
    private val epubImporter: EpubBookImporter,
) {
    suspend fun import(displayName: String, openInput: () -> InputStream?): ImportOutcome =
        if (displayName.substringAfterLast('.', "").equals("epub", ignoreCase = true)) {
            epubImporter.import(displayName, openInput)
        } else {
            txtImporter.import(displayName, openInput)
        }
}
