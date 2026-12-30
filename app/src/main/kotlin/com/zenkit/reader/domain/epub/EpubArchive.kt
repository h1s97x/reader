package com.zenkit.reader.domain.epub

import java.net.URLDecoder
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/** EPUB 压缩包只读视图，便于纯 JVM 测试替换为内存实现。 */
interface EpubArchive {
    fun entryNames(): Set<String>

    fun readBytes(name: String): ByteArray?

    fun readText(name: String): String?

    /** 读取不超过 maxBytes 的资源字节，超出时返回 null，避免超大图片拖垮内存。 */
    fun readBytesLimited(name: String, maxBytes: Int): ByteArray? {
        val bytes = readBytes(name) ?: return null
        return bytes.takeIf { it.size <= maxBytes }
    }

    /** 按当前文件所在目录解析 href（去掉 #fragment / ?query，处理相对路径与 % 编码），返回实际存在的条目名。 */
    fun resolve(baseFile: String, href: String): String? {
        val names = entryNames()
        val decoded = EpubPaths.resolve(baseFile, href)
        if (decoded in names) return decoded
        val raw = EpubPaths.resolveRaw(baseFile, href)
        if (raw in names) return raw
        return names.firstOrNull { it.equals(decoded, ignoreCase = true) || it.equals(raw, ignoreCase = true) }
    }
}

object EpubPaths {
    /** 规范化压缩包内路径：去掉前导斜杠、处理 . 与 ..，统一用 /。 */
    fun normalize(path: String): String {
        val parts = path.replace('\\', '/').split('/')
        val out = ArrayList<String>()
        for (part in parts) {
            when (part) {
                "", "." -> Unit
                ".." -> if (out.isNotEmpty()) out.removeAt(out.lastIndex)
                else -> out.add(part)
            }
        }
        return out.joinToString("/")
    }

    fun resolve(baseFile: String, href: String): String = resolveInternal(baseFile, href, decode = true)

    fun resolveRaw(baseFile: String, href: String): String = resolveInternal(baseFile, href, decode = false)

    private fun resolveInternal(baseFile: String, href: String, decode: Boolean): String {
        val clean = href.substringBefore('#').substringBefore('?').trim()
        val segment = if (decode) percentDecode(clean) else clean
        val dir = baseFile.substringBeforeLast('/', "")
        return normalize(if (dir.isEmpty()) segment else "$dir/$segment")
    }

    fun percentDecode(value: String): String = try {
        URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
    } catch (_: Exception) {
        value
    }
}

class ZipEpubArchive(private val zip: ZipFile) : EpubArchive {
    private val entries: Map<String, ZipEntry> by lazy {
        zip.entries().asSequence()
            .filterNot { it.isDirectory }
            .associateBy { EpubPaths.normalize(it.name) }
    }

    override fun entryNames(): Set<String> = entries.keys

    override fun readBytes(name: String): ByteArray? {
        val entry = entries[EpubPaths.normalize(name)] ?: return null
        return zip.getInputStream(entry).use { it.readBytes() }
    }

    override fun readBytesLimited(name: String, maxBytes: Int): ByteArray? {
        val entry = entries[EpubPaths.normalize(name)] ?: return null
        zip.getInputStream(entry).use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) return null
                output.write(buffer, 0, read)
            }
            return output.toByteArray()
        }
    }

    override fun readText(name: String): String? =
        readBytes(name)?.toString(Charsets.UTF_8)?.removePrefix("\uFEFF")
}
