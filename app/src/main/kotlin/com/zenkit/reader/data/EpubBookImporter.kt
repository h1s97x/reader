package com.zenkit.reader.data

import com.zenkit.reader.domain.Book
import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.BookMetaParser
import com.zenkit.reader.domain.Chapter
import com.zenkit.reader.domain.epub.EpubFormatException
import com.zenkit.reader.domain.epub.EpubParser
import com.zenkit.reader.domain.epub.ZipEpubArchive
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipException
import java.util.zip.ZipFile

/**
 * EPUB 导入：把原始 .epub 复制到应用私有目录后解析 OPF / spine / 目录与章节，
 * 校验失败、DRM 加密、文件过大或损坏都会给出明确提示并清理半成品文件。
 */
class EpubBookImporter(
    private val repository: BookRepository,
    private val fileStore: BookFileStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxBytes: Long = MAX_FILE_BYTES,
) {
    suspend fun import(
        displayName: String,
        totalBytes: Long? = null,
        onProgress: (Float) -> Unit = {},
        openInput: () -> InputStream?,
    ): ImportOutcome = withContext(ioDispatcher) {
        val reporter = ImportProgressReporter(totalBytes, onProgress, readWeight = 0.6f)
        val name = fileStore.allocateName("epub")
        val target = fileStore.file(name)
        try {
            val input = openInput() ?: return@withContext fail(name, "无法读取所选文件")
            reporter.report(0.02f)
            input.use { source ->
                LimitedInputStream(source, maxBytes, reporter::onBytesRead).use { limited ->
                    target.outputStream().buffered().use { output -> limited.copyTo(output) }
                }
            }
            reporter.report(importReadPhaseEnd(totalBytes, readWeight = 0.6f))
        } catch (_: FileTooLargeException) {
            return@withContext fail(name, "文件过大（超过 ${formatLimit(maxBytes)}），暂不支持导入")
        } catch (e: Exception) {
            return@withContext fail(name, "导入失败：${e.message ?: "读取错误"}")
        }
        val parsed = try {
            reporter.report(0.65f)
            parse(target)
        } catch (e: EpubFormatException) {
            return@withContext fail(name, e.message ?: EpubParser.MESSAGE_BAD_FILE)
        }
        try {
            val (fileNameTitle, fileNameAuthor) = BookMetaParser.parseFileName(displayName)
            val title = parsed.metadata.title ?: fileNameTitle
            val author = parsed.metadata.author ?: fileNameAuthor
            val book = Book(
                id = 0L,
                title = title,
                author = author,
                format = BookFormat.EPUB,
                fileName = displayName,
                filePath = name,
                encoding = parsed.versionLabel,
                charCount = parsed.chapters.sumOf { it.charCount.toLong() },
                chapterCount = parsed.chapters.size,
                importedAt = clock(),
                lastReadAt = null,
            )
            val chapters = parsed.chapters.map { chapter ->
                Chapter(
                    index = chapter.index,
                    title = chapter.title,
                    startOffset = 0L,
                    endOffset = 0L,
                    charCount = chapter.charCount,
                    source = chapter.source,
                )
            }
            reporter.report(ImportProgressReporter.PARSING_PROGRESS)
            val bookId = repository.saveImportedBook(book, chapters)
            reporter.report(1f)
            ImportOutcome.Success(
                bookId = bookId,
                title = title,
                chapterCount = chapters.size,
                encoding = parsed.versionLabel,
            )
        } catch (e: Exception) {
            fail(name, "导入失败：${e.message ?: "保存失败"}")
        }
    }

    private fun parse(file: File) = try {
        ZipFile(file).use { zip -> EpubParser.parse(ZipEpubArchive(zip)) }
    } catch (e: EpubFormatException) {
        throw e
    } catch (e: ZipException) {
        throw EpubFormatException(EpubParser.MESSAGE_BAD_FILE, e)
    } catch (e: IOException) {
        throw EpubFormatException(EpubParser.MESSAGE_BAD_FILE, e)
    } catch (e: RuntimeException) {
        throw EpubFormatException(EpubParser.MESSAGE_BAD_FILE, e)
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
