package com.zenkit.reader.domain.text

import com.zenkit.reader.domain.Chapter
import java.io.File
import java.io.RandomAccessFile

/**
 * 按章节字节区间懒加载正文：只读取当前章节对应的 UTF-8 字节区间，不整本读入。
 * 区间偏移来自 [TxtBookIndexer]，始终落在行首（合法 UTF-8 边界）。
 */
class TxtChapterReader(private val file: File) {
    fun read(chapter: Chapter, maxBytes: Int = MAX_CHAPTER_BYTES): String {
        val length = chapter.byteLength
        if (length <= 0L) return ""
        val toRead = minOf(length, maxBytes.toLong()).toInt()
        if (toRead <= 0) return ""
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(chapter.startOffset)
            val bytes = ByteArray(toRead)
            raf.readFully(bytes)
            return String(bytes, Charsets.UTF_8)
        }
    }

    companion object {
        /** 单章最多读取的字节数上限（防御异常超大单章拖垮内存；正常小说单章远小于此值）。 */
        const val MAX_CHAPTER_BYTES = 8 * 1024 * 1024
    }
}
