package com.zenkit.reader.testing

import com.zenkit.reader.domain.epub.EpubArchive
import com.zenkit.reader.domain.epub.EpubPaths
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 纯 JVM 单测用的内存 EPUB 压缩包视图。 */
internal class MemoryEpubArchive(files: Map<String, ByteArray>) : EpubArchive {
    private val entries: Map<String, ByteArray> = files.entries.associate { (name, bytes) ->
        EpubPaths.normalize(name) to bytes
    }

    override fun entryNames(): Set<String> = entries.keys

    override fun readBytes(name: String): ByteArray? = entries[EpubPaths.normalize(name)]

    override fun readText(name: String): String? = readBytes(name)?.toString(Charsets.UTF_8)
}

/** 组装 EPUB 测试夹具：容器、OPF、章节、CSS、图片与压缩包字节。 */
internal object EpubFixtures {
    val PNG_BYTES: ByteArray = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4,
    )

    fun containerXml(opfPath: String): String =
        """<?xml version="1.0" encoding="UTF-8"?><container version="1.0" """ +
            """xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles>""" +
            """<rootfile full-path="$opfPath" media-type="application/oebps-package+xml"/>""" +
            """</rootfiles></container>"""

    fun memory(entries: Map<String, ByteArray>): EpubArchive = MemoryEpubArchive(entries)

    fun texts(entries: Map<String, String>): EpubArchive = MemoryEpubArchive(
        entries.mapValues { (_, value) -> value.toByteArray(Charsets.UTF_8) },
    )

    fun zipBytes(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    fun zipTexts(entries: Map<String, String>): ByteArray = zipBytes(
        entries.mapValues { (_, value) -> value.toByteArray(Charsets.UTF_8) },
    )

    private const val STYLE_CSS = """/* 基础样式 */
.note { font-style: italic; }
p.note { color: #333; }
.hidden { display: none; }
.big { font-size: 1.5em; text-indent: 2em; }
.inline-em { text-decoration: underline; }
@media screen {
  .media-hidden { display: none; }
}
@font-face { font-family: "Custom"; src: url("../Fonts/custom.ttf"); }
"""

    private const val CH1_XHTML = """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml">
<head>
  <title>第一章</title>
  <link rel="stylesheet" type="text/css" href="../Styles/style.css"/>
  <style>.local-hidden { display: none; }</style>
</head>
<body>
  <h1>第一章 启程</h1>
  <p>普通<strong>强调</strong>结束</p>
  <p class="note">斜体段落</p>
  <p style="text-align: center; text-indent: 0">居中</p>
  <p class="local-hidden">本地隐藏</p>
  <p class="media-hidden">媒体隐藏</p>
  <p class="big">大字</p>
  <p>A &amp; B</p>
  <img src="../Images/pic.png" alt="插图" width="120" height="80"/>
  <hr/>
  <p><span class="inline-em">下划线</span></p>
</body>
</html>
"""

    private const val CH2_XHTML = """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml">
<head><title>第二章</title></head>
<body>
  <h2>第二章 标题</h2>
  <p>归来。<br/>新的一行。</p>
</body>
</html>
"""

    private const val NAV_XHTML = """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
<head><title>目录</title></head>
<body>
  <nav epub:type="landmarks"><ol><li><a href="Text/ch2.xhtml">附录</a></li></ol></nav>
  <nav epub:type="toc">
    <ol>
      <li><a href="Text/ch1.xhtml">第一章 启程</a></li>
      <li><a href="Text/ch2.xhtml#sec">第二章 归来</a></li>
    </ol>
  </nav>
</body>
</html>
"""

    private const val OPF3 = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="bookid">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>测试 EPUB</dc:title>
    <dc:creator>作者甲</dc:creator>
    <dc:language>zh-CN</dc:language>
  </metadata>
  <manifest>
    <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
    <item id="css" href="Styles/style.css" media-type="text/css"/>
    <item id="ch1" href="Text/ch1.xhtml" media-type="application/xhtml+xml"/>
    <item id="ch2" href="Text/ch2.xhtml" media-type="application/xhtml+xml"/>
    <item id="pic" href="Images/pic.png" media-type="image/png"/>
  </manifest>
  <spine>
    <itemref idref="ch1"/>
    <itemref idref="ch2"/>
  </spine>
</package>
"""

    /** 标准 EPUB3 夹具：2 章 + nav 目录 + CSS + 图片。 */
    fun epub3Texts(): Map<String, String> = linkedMapOf(
        "mimetype" to "application/epub+zip",
        "META-INF/container.xml" to containerXml("OEBPS/content.opf"),
        "OEBPS/content.opf" to OPF3,
        "OEBPS/nav.xhtml" to NAV_XHTML,
        "OEBPS/Styles/style.css" to STYLE_CSS,
        "OEBPS/Text/ch1.xhtml" to CH1_XHTML,
        "OEBPS/Text/ch2.xhtml" to CH2_XHTML,
    )

    fun epub3Entries(): Map<String, ByteArray> {
        val entries = epub3Texts().mapValues { (_, value) -> value.toByteArray(Charsets.UTF_8) }.toMutableMap()
        entries["OEBPS/Images/pic.png"] = PNG_BYTES
        return LinkedHashMap(entries)
    }

    fun epub3Zip(): ByteArray = zipBytes(epub3Entries())

    private const val OPF2 = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="bookid">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>旧格式 EPUB</dc:title>
  </metadata>
  <manifest>
    <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
    <item id="ch1" href="Text/ch1.xhtml" media-type="application/xhtml+xml"/>
    <item id="ch2" href="Text/ch2.xhtml" media-type="application/xhtml+xml"/>
    <item id="ch3" href="Text/ch3.xhtml" media-type="application/xhtml+xml"/>
  </manifest>
  <spine toc="ncx">
    <itemref idref="ch1"/>
    <itemref idref="ch2"/>
    <itemref idref="ch3"/>
  </spine>
</package>
"""

    private const val NCX = """<?xml version="1.0" encoding="UTF-8"?>
<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
  <head><meta name="dtb:uid" content="test"/></head>
  <docTitle><text>旧格式 EPUB</text></docTitle>
  <navMap>
    <navPoint id="n1" playOrder="1">
      <navLabel><text>卷一 起点</text></navLabel>
      <content src="Text/ch1.xhtml"/>
    </navPoint>
  </navMap>
</ncx>
"""

    private const val CH1_EPUB2 = """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml"><body><p>第一章正文。</p></body></html>
"""

    private const val CH2_EPUB2 = """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml"><body><h2>第二章 标题</h2><p>第二章正文。</p></body></html>
"""

    private const val CH3_EPUB2 = """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml"><body><p>只有正文。</p></body></html>
"""

    /** EPUB2 夹具：NCX 目录只列第一章，后两章分别通过标题与「第 N 章」兜底命名。 */
    fun epub2Texts(): Map<String, String> = linkedMapOf(
        "mimetype" to "application/epub+zip",
        "META-INF/container.xml" to containerXml("OPS/book.opf"),
        "OPS/book.opf" to OPF2,
        "OPS/toc.ncx" to NCX,
        "OPS/Text/ch1.xhtml" to CH1_EPUB2,
        "OPS/Text/ch2.xhtml" to CH2_EPUB2,
        "OPS/Text/ch3.xhtml" to CH3_EPUB2,
    )

    fun epub2Zip(): ByteArray = zipTexts(epub2Texts())

    /** 最小单章 EPUB，可自定义章节 XHTML 与额外条目，用于构造坏文件 / 边界测试。 */
    fun singleChapterTexts(
        chapterXhtml: String,
        chapterPath: String = "OEBPS/Text/ch1.xhtml",
        extra: Map<String, String> = emptyMap(),
    ): Map<String, String> {
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="bookid">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>单章书</dc:title>
  </metadata>
  <manifest>
    <item id="ch1" href="Text/ch1.xhtml" media-type="application/xhtml+xml"/>
  </manifest>
  <spine><itemref idref="ch1"/></spine>
</package>
"""
        val map = linkedMapOf(
            "META-INF/container.xml" to containerXml("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf,
            chapterPath to chapterXhtml,
        )
        map.putAll(extra)
        return map
    }

    const val DRM_ENCRYPTION_XML = """<?xml version="1.0" encoding="UTF-8"?>
<encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container"
            xmlns:enc="http://www.w3.org/2001/04/xmlenc#">
  <enc:EncryptedData>
    <enc:EncryptionMethod Algorithm="http://www.w3.org/2001/04/xmlenc#aes128-cbc"/>
    <enc:CipherData><enc:CipherReference URI="OEBPS/Text/ch1.xhtml"/></enc:CipherData>
  </enc:EncryptedData>
</encryption>
"""

    const val FONT_OBFUSCATION_XML = """<?xml version="1.0" encoding="UTF-8"?>
<encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container"
            xmlns:enc="http://www.w3.org/2001/04/xmlenc#">
  <enc:EncryptedData>
    <enc:EncryptionMethod Algorithm="http://www.idpf.org/2008/embedding"/>
    <enc:CipherData><enc:CipherReference URI="OEBPS/Fonts/custom.ttf"/></enc:CipherData>
  </enc:EncryptedData>
</encryption>
"""
}
