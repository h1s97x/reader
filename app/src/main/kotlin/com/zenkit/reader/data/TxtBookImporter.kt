package com.zenkit.reader.data

import com.zenkit.reader.domain.Book
import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.BookMetaParser
import com.zenkit.reader.domain.Chapter
import com.zenkit.reader.domain.text.TxtBookIndexer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream

sealed interface ImportOutcome {
    data class Success(
        val bookId: Long,
        val title: String,
        val chapterCount: Int,
        val encoding: String,
    ) : ImportOutcome

    data class Failure(val reason: String) : ImportOutcome
}

/**
 * TXT 导入：经系统文件选择器（SAF）拿到输入流后流式转码为 UTF-8 私有文件并分章索引，
 * 再写入书架与章节表。任何失败都会清理半成品文件，不留脏数据。
 */
class TxtBookImporter(
    private val repository: BookRepository,
    private val fileStore: BookFileStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val indexer: TxtBookIndexer = TxtBookIndexer(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxBytes: Long = MAX_FILE_BYTES,
) {
    suspend fun import(
        displayName: String,
        totalBytes: Long? = null,
        onProgress: (Float) -> Unit = {},
        openInput: () -> InputStream?,
    ): ImportOutcome = withContext(ioDispatcher) {
        val reporter = ImportProgressReporter(totalBytes, onProgress)
        val name = fileStore.allocateName()
        val target = fileStore.file(name)
        try {
            val input = openInput() ?: return@withContext fail(name, "无法读取所选文件")
            reporter.report(0.02f)
            val result = input.use { source ->
                LimitedInputStream(source, maxBytes, reporter::onBytesRead).use { limited ->
                    target.outputStream().buffered().use { output ->
                        indexer.index(limited, output)
                    }
                }
            }
            reporter.report(importReadPhaseEnd(totalBytes))
            if (!result.hasText || result.chapters.isEmpty()) {
                return@withContext fail(name, "文件中没有可阅读的文本")
            }
            val (title, author) = BookMetaParser.parseFileName(displayName)
            val book = Book(
                id = 0L,
                title = title,
                author = author,
                format = BookFormat.TXT,
                fileName = displayName,
                filePath = name,
                encoding = result.encoding.displayName,
                charCount = result.charCount,
                chapterCount = result.chapters.size,
                importedAt = clock(),
                lastReadAt = null,
            )
            val chapters = result.chapters.mapIndexed { index, indexed ->
                Chapter(
                    index = index,
                    title = indexed.title,
                    startOffset = indexed.startByte,
                    endOffset = indexed.endByte,
                    charCount = indexed.charCount,
                )
            }
            reporter.report(ImportProgressReporter.PARSING_PROGRESS)
            val bookId = repository.saveImportedBook(book, chapters)
            reporter.report(1f)
            ImportOutcome.Success(
                bookId = bookId,
                title = title,
                chapterCount = chapters.size,
                encoding = result.encoding.displayName,
            )
        } catch (_: FileTooLargeException) {
            fail(name, "文件过大（超过 ${formatLimit(maxBytes)}），暂不支持导入")
        } catch (e: Exception) {
            fail(name, "导入失败：${e.message ?: "读取错误"}")
        }
    }

    private fun formatLimit(bytes: Long): String =
        if (bytes >= 1024L * 1024L && bytes % (1024L * 1024L) == 0L) {
            "${bytes / (1024L * 1024L)} MB"
        } else {
            "$bytes 字节"
        }

    private fun fail(name: String, reason: String): ImportOutcome.Failure {
        fileStore.delete(name)
        return ImportOutcome.Failure(reason)
    }

    private class FileTooLargeException : IOException("file too large")

    /** 读超过上限字节数时直接抛 [FileTooLargeException]，避免超大文件把磁盘写满。 */
    private class LimitedInputStream(
        private val delegate: InputStream,
        private val limit: Long,
        private val onBytesRead: (Long) -> Unit = {},
    ) : InputStream() {
        private var total = 0L

        override fun read(): Int {
            val value = delegate.read()
            if (value >= 0) count(1)
            return value
        }

        override fun read(b: ByteArray): Int = read(b, 0, b.size)

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            val n = delegate.read(b, off, len)
            if (n > 0) count(n.toLong())
            return n
        }

        override fun close() = delegate.close()

        private fun count(n: Long) {
            total += n
            if (total > limit) throw FileTooLargeException()
            onBytesRead(total)
        }
    }

    companion object {
        const val MAX_FILE_BYTES = 64L * 1024 * 1024
    }
}
