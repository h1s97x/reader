package com.zenkit.reader.domain.epub

import com.zenkit.reader.domain.content.ContentBlock
import com.zenkit.reader.domain.content.ContentOutline
import org.w3c.dom.Document

/**
 * EPUB 2 / EPUB 3 解析器：读取 container.xml → OPF 元数据 / manifest / spine，
 * 解析每章 XHTML 为内容块并提取目录（EPUB3 nav 优先，EPUB2 NCX 兜底）。
 */
object EpubParser {
    const val MESSAGE_BAD_FILE = "EPUB 文件已损坏或不是有效的 EPUB"
    const val MESSAGE_EMPTY = "EPUB 中没有可阅读的章节"
    const val MESSAGE_DRM = "暂不支持带 DRM 加密的 EPUB 文件"

    private val FONT_OBFUSCATION_ALGORITHMS = setOf(
        "http://www.idpf.org/2008/embedding",
        "http://ns.adobe.com/pdf/enc#RC",
    )

    private data class ManifestItem(
        val id: String,
        val href: String,
        val mediaType: String,
        val properties: String,
        val path: String?,
    )

    fun parse(archive: EpubArchive): EpubBook {
        checkDrm(archive)
        val opfPath = findOpfPath(archive) ?: throw EpubFormatException(MESSAGE_BAD_FILE)
        val opfText = archive.readText(opfPath) ?: throw EpubFormatException(MESSAGE_BAD_FILE)
        val opf = runCatching { EpubXml.parse(opfText) }.getOrNull()
            ?: throw EpubFormatException(MESSAGE_BAD_FILE)
        if (opf.documentElement == null) throw EpubFormatException(MESSAGE_BAD_FILE)

        val versionLabel = versionLabel(opf)
        val metadata = readMetadata(opf)
        val manifest = readManifest(archive, opf, opfPath)
        val spine = readSpine(opf)
        val spineItems = spine.items
            .mapNotNull { idref -> manifest[idref] }
            .filter { isHtmlItem(it) }
            .let { all ->
                val linear = all.filter { item -> spine.linearByIdref[item.id] != false }
                linear.ifEmpty { all }
            }
        val chapterSources = spineItems.mapNotNull { it.path }.toSet()
        val tocEntries = readNavToc(archive, manifest, chapterSources)
            .ifEmpty { readNcxToc(archive, manifest, spine.tocId, chapterSources) }
        val firstTocTitle = LinkedHashMap<String, String>()
        tocEntries.forEach { entry -> if (entry.target !in firstTocTitle) firstTocTitle[entry.target] = entry.title }

        val chapters = ArrayList<EpubChapter>()
        for (item in spineItems) {
            val source = item.path ?: continue
            val xhtml = archive.readText(source) ?: continue
            val blocks = EpubContentParser.parseXhtml(xhtml, source, archive)
            if (blocks.isEmpty()) continue
            val title = firstTocTitle[source]?.takeIf { it.isNotBlank() }
                ?: headingTitle(blocks)
                ?: "第 ${chapters.size + 1} 章"
            chapters.add(
                EpubChapter(
                    index = chapters.size,
                    title = title,
                    source = source,
                    blocks = blocks,
                    charCount = ContentOutline.endOffset(blocks),
                ),
            )
        }
        if (chapters.isEmpty()) throw EpubFormatException(MESSAGE_EMPTY)
        val chapterSourceSet = chapters.map { it.source }.toSet()
        val toc = LinkedHashMap<String, EpubTocEntry>()
        tocEntries.forEach { entry ->
            if (entry.target in chapterSourceSet && entry.target !in toc) toc[entry.target] = entry
        }
        // 目录只列了部分章节时，按正文顺序补齐其余章节，保证目录能覆盖全书。
        chapters.forEach { chapter ->
            if (chapter.source !in toc) toc[chapter.source] = EpubTocEntry(chapter.title, chapter.source)
        }
        return EpubBook(
            versionLabel = versionLabel,
            metadata = metadata,
            chapters = chapters,
            toc = toc.values.toList(),
        )
    }

    private fun checkDrm(archive: EpubArchive) {
        val encryption = archive.readText("META-INF/encryption.xml") ?: return
        val document = runCatching { EpubXml.parse(encryption) }.getOrNull() ?: return
        val algorithms = document.allElements()
            .filter { it.tagName() == "encryptionmethod" }
            .mapNotNull { it.attrValue("Algorithm")?.trim() }
        if (algorithms.any { it.isNotEmpty() && it !in FONT_OBFUSCATION_ALGORITHMS }) {
            throw EpubFormatException(MESSAGE_DRM)
        }
    }

    private fun findOpfPath(archive: EpubArchive): String? {
        val container = archive.readText("META-INF/container.xml")
        if (container != null) {
            val document = runCatching { EpubXml.parse(container) }.getOrNull()
            val fullPath = document?.allElements()
                ?.firstOrNull { it.tagName() == "rootfile" }
                ?.attrValue("full-path")
                ?.trim()
            if (!fullPath.isNullOrEmpty()) {
                val normalized = EpubPaths.normalize(fullPath)
                if (normalized in archive.entryNames()) return normalized
                archive.resolve("", fullPath)?.let { return it }
            }
        }
        return archive.entryNames().firstOrNull { it.endsWith(".opf", ignoreCase = true) }
    }

    private fun versionLabel(opf: Document): String {
        val version = opf.documentElement?.attrValue("version")?.trim().orEmpty()
        val major = version.substringBefore('.').toIntOrNull() ?: return "EPUB"
        return "EPUB $major"
    }

    private fun readMetadata(opf: Document): EpubMetadata {
        val elements = opf.allElements()
        fun text(tag: String): String? = elements.firstOrNull { it.tagName() == tag }
            ?.textContent
            ?.collapseWhitespace()
            ?.takeIf { it.isNotEmpty() }
        return EpubMetadata(title = text("title"), author = text("creator"), language = text("language"))
    }

    private fun readManifest(archive: EpubArchive, opf: Document, opfPath: String): Map<String, ManifestItem> {
        val result = LinkedHashMap<String, ManifestItem>()
        opf.allElements().filter { it.tagName() == "item" }.forEach { element ->
            val id = element.attrValue("id")?.trim().orEmpty()
            val href = element.attrValue("href")?.trim().orEmpty()
            if (id.isEmpty() || href.isEmpty()) return@forEach
            val resolved = archive.resolve(opfPath, href)
            result[id] = ManifestItem(
                id = id,
                href = href,
                mediaType = element.attrValue("media-type").orEmpty().trim().lowercase(),
                properties = element.attrValue("properties").orEmpty().lowercase(),
                path = resolved,
            )
        }
        return result
    }

    private data class Spine(val items: List<String>, val tocId: String?, val linearByIdref: Map<String, Boolean>)

    private fun readSpine(opf: Document): Spine {
        val spineElement = opf.allElements().firstOrNull { it.tagName() == "spine" }
        val itemrefs = opf.allElements().filter { it.tagName() == "itemref" }
        val ids = itemrefs.mapNotNull { it.attrValue("idref")?.trim()?.takeIf { id -> id.isNotEmpty() } }
        val linear = itemrefs.associate { element ->
            val idref = element.attrValue("idref").orEmpty()
            idref to !element.attrValue("linear").equals("no", ignoreCase = true)
        }
        return Spine(ids, spineElement?.attrValue("toc")?.trim(), linear)
    }

    private fun isHtmlItem(item: ManifestItem): Boolean {
        val href = item.path ?: item.href
        return item.mediaType.contains("html") ||
            href.endsWith(".xhtml", ignoreCase = true) ||
            href.endsWith(".html", ignoreCase = true) ||
            href.endsWith(".htm", ignoreCase = true)
    }

    private fun readNavToc(
        archive: EpubArchive,
        manifest: Map<String, ManifestItem>,
        chapterSources: Set<String>,
    ): List<EpubTocEntry> {
        val navItem = manifest.values.firstOrNull { item ->
            item.properties.split(Regex("\\s+")).any { it == "nav" }
        } ?: return emptyList()
        val navPath = navItem.path ?: return emptyList()
        val text = archive.readText(navPath) ?: return emptyList()
        val document = runCatching { EpubXml.parse(text) }.getOrNull() ?: return emptyList()
        val navs = document.allElements().filter { it.tagName() == "nav" }
        val tocNav = navs.firstOrNull { it.attrValue("type").orEmpty().contains("toc", ignoreCase = true) } ?: navs.firstOrNull()
        val scope = tocNav ?: document.documentElement ?: return emptyList()
        val entries = ArrayList<EpubTocEntry>()
        scope.descendants("a").forEach { anchor ->
            val href = anchor.attrValue("href") ?: return@forEach
            val title = anchor.textContent.orEmpty().collapseWhitespace()
            if (title.isEmpty()) return@forEach
            val resolved = archive.resolve(navPath, href) ?: return@forEach
            if (resolved in chapterSources) entries.add(EpubTocEntry(title, resolved))
        }
        return entries
    }

    private fun readNcxToc(
        archive: EpubArchive,
        manifest: Map<String, ManifestItem>,
        spineTocId: String?,
        chapterSources: Set<String>,
    ): List<EpubTocEntry> {
        val ncxItem = manifest[spineTocId]
            ?: manifest.values.firstOrNull { it.mediaType == "application/x-dtbncx+xml" }
            ?: manifest.values.firstOrNull { (it.path ?: it.href).endsWith(".ncx", ignoreCase = true) }
        val ncxPath = ncxItem?.path ?: return emptyList()
        val text = archive.readText(ncxPath) ?: return emptyList()
        val document = runCatching { EpubXml.parse(text) }.getOrNull() ?: return emptyList()
        val entries = ArrayList<EpubTocEntry>()
        document.allElements().filter { it.tagName() == "navpoint" }.forEach { navPoint ->
            val label = navPoint.descendants("text").firstOrNull()?.textContent.orEmpty().collapseWhitespace()
            val src = navPoint.descendants("content").firstOrNull()?.attrValue("src") ?: return@forEach
            if (label.isEmpty()) return@forEach
            val resolved = archive.resolve(ncxPath, src) ?: return@forEach
            if (resolved in chapterSources) entries.add(EpubTocEntry(label, resolved))
        }
        return entries
    }

    private fun headingTitle(blocks: List<ContentBlock>): String? {
        val heading = blocks.filterIsInstance<ContentBlock.Text>()
            .firstOrNull { it.style.relativeSize >= 1.3f }
            ?.text
            ?.collapseWhitespace()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        return heading.take(60)
    }
}
