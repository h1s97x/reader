package com.zenkit.reader.data

import android.content.Context
import com.zenkit.reader.domain.CustomFont
import com.zenkit.reader.domain.font.FontFormat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.OutputStream
import java.util.UUID

/**
 * 自定义字体文件仓库：全部存放在应用私有目录 filesDir/fonts 下，只保存随机文件名，
 * 不请求存储权限；删除字体记录时同步删除字体文件。
 */
open class FontFileStore(private val rootDir: File) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, "fonts"))

    private fun dir(): File = rootDir.apply { mkdirs() }

    fun allocateName(extension: String): String = "${UUID.randomUUID()}.$extension"

    fun file(name: String): File = File(dir(), File(name).name)

    fun openOutput(name: String): OutputStream = file(name).outputStream()

    fun delete(name: String) {
        if (name.isBlank()) return
        runCatching { file(name).delete() }
    }
}

/** 自定义字体记录的读写入口（实现可有 Room / 内存两种），文件路径由 [FontFileStore] 解析。 */
interface FontRepository {
    fun observeFonts(): Flow<List<CustomFont>>

    suspend fun getFont(fontId: Long): CustomFont?

    suspend fun addFont(name: String, fileName: String, format: FontFormat, importedAt: Long): CustomFont

    suspend fun deleteFont(fontId: Long)

    fun filePath(font: CustomFont): String
}

class RoomFontRepository(
    private val fontDao: FontDao,
    private val fontStore: FontFileStore,
) : FontRepository {
    override fun observeFonts(): Flow<List<CustomFont>> =
        fontDao.observeFonts().map { list -> list.map { it.toDomain() } }

    override suspend fun getFont(fontId: Long): CustomFont? = fontDao.getFont(fontId)?.toDomain()

    override suspend fun addFont(
        name: String,
        fileName: String,
        format: FontFormat,
        importedAt: Long,
    ): CustomFont {
        val entity = CustomFontEntity(
            name = name,
            fileName = fileName,
            format = format.name,
            importedAt = importedAt,
        )
        val id = fontDao.insert(entity)
        return entity.copy(id = id).toDomain()
    }

    override suspend fun deleteFont(fontId: Long) {
        val existing = fontDao.getFont(fontId) ?: return
        fontDao.delete(fontId)
        fontStore.delete(existing.fileName)
    }

    override fun filePath(font: CustomFont): String = fontStore.file(font.fileName).absolutePath
}
