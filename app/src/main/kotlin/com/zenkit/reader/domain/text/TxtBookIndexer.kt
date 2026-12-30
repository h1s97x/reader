package com.zenkit.reader.domain.text

import java.io.BufferedInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.nio.charset.CodingErrorAction

data class IndexedChapter(
    val title: String,
    val startByte: Long,
    val endByte: Long,
    val charCount: Int,
)

data class IndexResult(
    val encoding: TextEncoding,
    val chapters: List<IndexedChapter>,
    val charCount: Long,
    val byteCount: Long,
    val hasText: Boolean,
)

/**
 * TXT 流式转码 + 分章索引：一次顺序读取完成「编码探测 → 流转成 UTF-8 写入应用私有文件 → 识别章节标题并记录
 * UTF-8 字节区间」，全程不把整本文件读入内存。
 *
 * - 章节偏移均落在行首（合法 UTF-8 边界），阅读页按章节读取字节区间即可懒加载。
 * - 第一个标题之前若有正文（非空白）会作为「正文」章节保留；只有空白则丢弃。
 * - 全文没有任何章节标题时，按行边界切成约 [fallbackChunkChars] 字的虚拟章节（正文 1、正文 2…），
 *   避免超大无章节 TXT 被当成一个巨型章节一次性排版。
 */
class TxtBookIndexer(
    private val fallbackChunkChars: Int = DEFAULT_FALLBACK_CHUNK_CHARS,
    private val maxLineChars: Int = DEFAULT_MAX_LINE_CHARS,
) {
    fun index(input: InputStream, output: OutputStream): IndexResult {
        val buffered = BufferedInputStream(input, CharsetDetector.SAMPLE_SIZE + 1)
        buffered.mark(CharsetDetector.SAMPLE_SIZE + 1)
        val sample = readSample(buffered)
        val encoding = CharsetDetector.detect(sample)
        buffered.reset()
        skipFully(buffered, encoding.bomLength)
        return TranscodeRun(buffered, output, encoding).run()
    }

    private fun readSample(input: InputStream): ByteArray {
        val buffer = ByteArray(CharsetDetector.SAMPLE_SIZE)
        var read = 0
        while (read < buffer.size) {
            val n = input.read(buffer, read, buffer.size - read)
            if (n < 0) break
            read += n
        }
        return if (read == buffer.size) buffer else buffer.copyOf(read)
    }

    private fun skipFully(input: InputStream, count: Int) {
        var remaining = count.toLong()
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else if (input.read() < 0) {
                return
            } else {
                remaining--
            }
        }
    }

    private class RawChapter(
        val title: String,
        val startByte: Long,
        val startChar: Long,
        var endByte: Long = -1L,
        var endChar: Long = -1L,
    )

    private inner class TranscodeRun(
        private val input: InputStream,
        private val output: OutputStream,
        private val encoding: TextEncoding,
    ) {
        private val line = StringBuilder()
        private val chapters = ArrayList<RawChapter>()
        private val virtualChunks = ArrayList<RawChapter>()
        private var lineSegmented = false
        private var lineStartByte = 0L
        private var lineStartChar = 0L
        private var byteCount = 0L
        private var charCount = 0L
        private var seenHeading = false
        private var preambleHasContent = false
        private var hasText = false
        private var chunkStartByte = 0L
        private var chunkStartChar = 0L
        private var chunkChars = 0
        private var chunkIndex = 0

        fun run(): IndexResult {
            val decoder = encoding.charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE)
            InputStreamReader(input, decoder).use { reader ->
                val buffer = CharArray(CHAR_CHUNK)
                var afterCr = false
                while (true) {
                    val n = reader.read(buffer)
                    if (n < 0) break
                    for (i in 0 until n) {
                        val c = buffer[i]
                        if (afterCr) {
                            afterCr = false
                            if (c == '\n') continue
                        }
                        when (c) {
                            '\r' -> {
                                afterCr = true
                                completeLine()
                            }
                            '\n' -> completeLine()
                            else -> appendChar(c)
                        }
                    }
                }
            }
            if (line.isNotEmpty()) completeLine()
            return finish()
        }

        private fun appendChar(c: Char) {
            line.append(c)
            if (line.length >= maxLineChars) {
                var flushLength = line.length
                if (Character.isHighSurrogate(line[flushLength - 1])) flushLength--
                if (flushLength > 0) flushSegment(flushLength)
            }
        }

        private fun flushSegment(length: Int) {
            val segment = line.substring(0, length)
            line.delete(0, length)
            lineSegmented = true
            writeText(segment, newline = false)
            if (segment.any { !it.isWhitespace() }) {
                hasText = true
                if (!seenHeading) preambleHasContent = true
            }
            advanceVirtualChunk(segment.length)
            lineStartByte = byteCount
            lineStartChar = charCount
        }

        private fun completeLine() {
            val text = line.toString()
            line.setLength(0)
            val startByte = lineStartByte
            val startChar = lineStartChar
            val segmented = lineSegmented
            lineSegmented = false
            writeText(text, newline = true)
            val hasNonWhitespace = text.any { !it.isWhitespace() }
            if (hasNonWhitespace) hasText = true

            val heading = if (segmented) null else ChapterRules.match(text)
            if (heading != null) {
                if (!seenHeading) {
                    seenHeading = true
                    virtualChunks.clear()
                    if (preambleHasContent) {
                        chapters.add(
                            RawChapter(
                                title = PREAMBLE_TITLE,
                                startByte = 0L,
                                startChar = 0L,
                                endByte = startByte,
                                endChar = startChar,
                            ),
                        )
                    }
                } else {
                    closeLastChapter(startByte, startChar)
                }
                chapters.add(RawChapter(title = heading, startByte = startByte, startChar = startChar))
            } else if (!seenHeading) {
                if (hasNonWhitespace) preambleHasContent = true
                advanceVirtualChunk(text.length + 1)
            }
            lineStartByte = byteCount
            lineStartChar = charCount
        }

        private fun writeText(text: String, newline: Boolean) {
            val bytes = text.toByteArray(Charsets.UTF_8)
            output.write(bytes)
            if (newline) output.write('\n'.code)
            byteCount += bytes.size + if (newline) 1 else 0
            charCount += text.length + if (newline) 1 else 0
        }

        private fun closeLastChapter(endByte: Long, endChar: Long) {
            val last = chapters.lastOrNull() ?: return
            if (last.endByte < 0L) {
                last.endByte = endByte
                last.endChar = endChar
            }
        }

        private fun advanceVirtualChunk(writtenChars: Int) {
            if (seenHeading) return
            chunkChars += writtenChars
            if (chunkChars >= fallbackChunkChars) {
                chunkIndex++
                virtualChunks.add(
                    RawChapter(
                        title = "$FALLBACK_TITLE_PREFIX $chunkIndex",
                        startByte = chunkStartByte,
                        startChar = chunkStartChar,
                        endByte = byteCount,
                        endChar = charCount,
                    ),
                )
                chunkStartByte = byteCount
                chunkStartChar = charCount
                chunkChars = 0
            }
        }

        private fun finish(): IndexResult {
            val rawChapters: List<RawChapter>
            if (seenHeading) {
                closeLastChapter(byteCount, charCount)
                rawChapters = chapters
            } else {
                if (byteCount > chunkStartByte) {
                    chunkIndex++
                    virtualChunks.add(
                        RawChapter(
                            title = "$FALLBACK_TITLE_PREFIX $chunkIndex",
                            startByte = chunkStartByte,
                            startChar = chunkStartChar,
                            endByte = byteCount,
                            endChar = charCount,
                        ),
                    )
                }
                rawChapters = virtualChunks
            }
            val onlyFallback = !seenHeading && rawChapters.size == 1
            val indexed = rawChapters.map { raw ->
                IndexedChapter(
                    title = if (onlyFallback) FALLBACK_SINGLE_TITLE else raw.title,
                    startByte = raw.startByte,
                    endByte = raw.endByte.coerceAtLeast(raw.startByte),
                    charCount = (raw.endChar - raw.startChar).coerceAtLeast(0L)
                        .coerceAtMost(Int.MAX_VALUE.toLong())
                        .toInt(),
                )
            }
            return IndexResult(
                encoding = encoding,
                chapters = indexed,
                charCount = charCount,
                byteCount = byteCount,
                hasText = hasText,
            )
        }
    }

    companion object {
        const val DEFAULT_FALLBACK_CHUNK_CHARS = 8_000
        const val DEFAULT_MAX_LINE_CHARS = 8_192
        const val PREAMBLE_TITLE = "正文"
        const val FALLBACK_TITLE_PREFIX = "正文"
        const val FALLBACK_SINGLE_TITLE = "正文"
        private const val CHAR_CHUNK = 8_192
    }
}
