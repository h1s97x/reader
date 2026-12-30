package com.zenkit.reader.data

import com.zenkit.reader.domain.CustomFont
import com.zenkit.reader.domain.FontNames
import com.zenkit.reader.domain.font.FontSniffResult
import com.zenkit.reader.domain.font.FontSniffer
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream

sealed interface FontImportOutcome {
    data class Success(val font: CustomFont) : FontImportOutcome

    data class Failure(val message: String) : FontImportOutcome
}

/**
 * 导入系统文件选择器选中的字体文件：按文件头识别 TTF / OTF（拒绝 TTC 集合与伪装文件），
 * 限制 20 MB 并拷贝到应用私有字体目录，再写入字体记录。失败时清理半成品文件。
 */
class FontImporter(
    private val fontRepository: FontRepository,
    private val fontStore: FontFileStore,
    private val now: () -> Long = System::currentTimeMillis,
    private val maxBytes: Int = MAX_FONT_BYTES,
) {
    suspend fun import(displayName: String, openInput: () -> InputStream?): FontImportOutcome {
        val opened = runCatching { openInput() }.getOrNull()
            ?: return FontImportOutcome.Failure("无法读取所选字体文件")
        val input = if (opened is BufferedInputStream) opened else BufferedInputStream(opened)
        return input.use { stream ->
            val header = ByteArray(SNIFF_BYTES)
            val headerSize = try {
                readUpTo(stream, header)
            } catch (_: IOException) {
                return@use FontImportOutcome.Failure("字体文件读取失败，请重试")
            }
            val format = when (val result = FontSniffer.sniff(header.copyOf(headerSize))) {
                is FontSniffResult.Supported -> result.format
                FontSniffResult.Collection ->
                    return@use FontImportOutcome.Failure("暂不支持 TTC 字体集合，请选择 TTF 或 OTF 字体")
                FontSniffResult.Invalid ->
                    return@use FontImportOutcome.Failure("仅支持 TTF / OTF 字体文件")
            }
            val fileName = fontStore.allocateName(format.extension)
            val total = try {
                writeFile(stream, header, headerSize, fileName)
            } catch (_: IOException) {
                fontStore.delete(fileName)
                return@use FontImportOutcome.Failure("字体文件读写失败，请重试")
            } catch (_: LimitExceededException) {
                fontStore.delete(fileName)
                val limitMb = maxBytes / (1024 * 1024)
                return@use FontImportOutcome.Failure("字体文件过大（上限 $limitMb MB）")
            }
            if (total < SNIFF_BYTES) {
                fontStore.delete(fileName)
                return@use FontImportOutcome.Failure("仅支持 TTF / OTF 字体文件")
            }
            val font = runCatching {
                fontRepository.addFont(
                    name = FontNames.fromDisplayName(displayName),
                    fileName = fileName,
                    format = format,
                    importedAt = now(),
                )
            }.getOrElse {
                fontStore.delete(fileName)
                return@use FontImportOutcome.Failure("保存字体信息失败，请重试")
            }
            FontImportOutcome.Success(font)
        }
    }

    /** 写入已读取的文件头与剩余内容，返回总字节数；超过上限抛 [LimitExceededException]。 */
    private fun writeFile(stream: InputStream, header: ByteArray, headerSize: Int, fileName: String): Int {
        var total = 0
        fontStore.openOutput(fileName).use { out ->
            out.write(header, 0, headerSize)
            total = headerSize
            val buffer = ByteArray(COPY_BUFFER_BYTES)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) throw LimitExceededException()
                out.write(buffer, 0, read)
            }
        }
        return total
    }

    private fun readUpTo(stream: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val read = stream.read(buffer, total, buffer.size - total)
            if (read < 0) break
            total += read
        }
        return total
    }

    private class LimitExceededException : RuntimeException()

    companion object {
        const val MAX_FONT_BYTES = 20 * 1024 * 1024
        private const val SNIFF_BYTES = 12
        private const val COPY_BUFFER_BYTES = 64 * 1024
    }
}
