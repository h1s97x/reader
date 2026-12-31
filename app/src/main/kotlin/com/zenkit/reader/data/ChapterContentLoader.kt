package com.zenkit.reader.data

import android.graphics.BitmapFactory
import com.zenkit.reader.domain.Book
import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.Chapter
import com.zenkit.reader.domain.content.ChapterContent
import com.zenkit.reader.domain.content.ContentBlock
import com.zenkit.reader.domain.epub.EpubContentReader
import com.zenkit.reader.domain.epub.ZipEpubArchive
import com.zenkit.reader.domain.text.TxtChapterReader
import java.util.zip.ZipFile

/** 阅读页一章节的加载结果：内容块 + EPUB 内嵌图片资源（键为压缩包条目路径）。 */
data class LoadedChapter(
    val content: ChapterContent,
    val resources: Map<String, ByteArray> = emptyMap(),
)

/** 按书籍格式加载章节：TXT 读取字节区间并转内容块；EPUB 解析压缩包内对应 XHTML 并读取图片资源。 */
class ChapterContentLoader(
    private val fileStore: BookFileStore,
    private val imageSizeProbe: (ByteArray) -> Pair<Int, Int> = ::probeImageSize,
    private val maxImageBytes: Int = MAX_IMAGE_BYTES,
    private val maxTotalResourceBytes: Int = MAX_TOTAL_RESOURCE_BYTES,
) {
    fun load(book: Book, chapter: Chapter): LoadedChapter =
        if (isEpub(book, chapter)) {
            loadEpub(book, chapter)
        } else {
            loadTxt(book, chapter)
        }

    /** 正文搜索用：只解析文字内容块，不读取 EPUB 内嵌图片资源，减少内存与耗时。 */
    fun loadForSearch(book: Book, chapter: Chapter): ChapterContent =
        if (isEpub(book, chapter)) {
            ZipFile(fileStore.file(book.filePath)).use { zip ->
                EpubContentReader(ZipEpubArchive(zip)).readChapter(chapter.source)
            }
        } else {
            ChapterContent.fromPlainText(TxtChapterReader(fileStore.file(book.filePath)).read(chapter))
        }

    private fun isEpub(book: Book, chapter: Chapter): Boolean =
        book.format == BookFormat.EPUB ||
            (book.format != BookFormat.ONLINE && chapter.source.isNotBlank())

    private fun loadTxt(book: Book, chapter: Chapter): LoadedChapter {
        val text = TxtChapterReader(fileStore.file(book.filePath)).read(chapter)
        return LoadedChapter(ChapterContent.fromPlainText(text))
    }

    private fun loadEpub(book: Book, chapter: Chapter): LoadedChapter {
        val file = fileStore.file(book.filePath)
        ZipFile(file).use { zip ->
            val archive = ZipEpubArchive(zip)
            val reader = EpubContentReader(archive)
            val content = reader.readChapter(chapter.source)
            val resources = LinkedHashMap<String, ByteArray>()
            var total = 0
            val blocks = content.blocks.map { block ->
                if (block !is ContentBlock.Image) return@map block
                val bytes = resources[block.resource]
                    ?: archive.readBytesLimited(block.resource, maxImageBytes)
                        ?.takeIf { total + it.size <= maxTotalResourceBytes }
                        ?.also {
                            resources[block.resource] = it
                            total += it.size
                        }
                if (bytes == null) return@map block
                val (width, height) = runCatching { imageSizeProbe(bytes) }.getOrDefault(0 to 0)
                if (block.width > 0 && block.height > 0) {
                    block
                } else if (width > 0 && height > 0) {
                    block.copy(width = width, height = height)
                } else {
                    block
                }
            }
            return LoadedChapter(ChapterContent(blocks = blocks, charCount = content.charCount), resources)
        }
    }

    companion object {
        const val MAX_IMAGE_BYTES = 8 * 1024 * 1024
        const val MAX_TOTAL_RESOURCE_BYTES = 24 * 1024 * 1024

        private fun probeImageSize(bytes: ByteArray): Pair<Int, Int> {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            return options.outWidth to options.outHeight
        }
    }
}
