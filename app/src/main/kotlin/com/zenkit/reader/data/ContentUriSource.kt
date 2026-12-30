package com.zenkit.reader.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import java.io.InputStream

/** SAF 文档 Uri 读取辅助：查询显示文件名、打开输入流。不申请任何存储权限，仅临时读取用户选中的文件。 */
object ContentUriSource {
    const val FALLBACK_NAME = "未命名.txt"

    fun displayName(resolver: ContentResolver, uri: Uri): String {
        val queried = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        if (!queried.isNullOrBlank()) return queried
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: FALLBACK_NAME
    }

    fun openInput(resolver: ContentResolver, uri: Uri): InputStream? =
        runCatching { resolver.openInputStream(uri) }.getOrNull()
}
