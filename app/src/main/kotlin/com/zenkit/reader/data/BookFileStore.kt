package com.zenkit.reader.data

import android.content.Context
import java.io.File
import java.util.UUID

/**
 * 书籍正文文件仓库：按套件惯例全部存放在应用私有目录 filesDir/books 下，不请求任何存储权限。
 * 导入时转码为 UTF-8 落盘，书架上只记录安全的文件名（不带路径）。
 */
open class BookFileStore(private val rootDir: File) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, "books"))

    private fun dir(): File = rootDir.apply { mkdirs() }

    /** 分配一个新的正文文件名（仅文件名，不含目录）。 */
    fun allocateName(extension: String = "txt"): String = "${UUID.randomUUID()}.$extension"

    fun file(name: String): File = File(dir(), File(name).name)

    fun delete(name: String) {
        if (name.isBlank()) return
        runCatching { file(name).delete() }
    }
}
