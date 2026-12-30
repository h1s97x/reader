package com.zenkit.reader.domain.epub

import com.zenkit.reader.domain.content.BlockAlign
import com.zenkit.reader.domain.content.ContentBlock
import com.zenkit.reader.domain.content.ContentOutline
import com.zenkit.reader.testing.EpubFixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EpubParserTest {
    @Test
    fun parsesEpub3MetadataSpineAndNavToc() {
        val book = EpubParser.parse(EpubFixtures.memory(EpubFixtures.epub3Entries()))

        assertEquals("EPUB 3", book.versionLabel)
        assertEquals("测试 EPUB", book.metadata.title)
        assertEquals("作者甲", book.metadata.author)
        assertEquals("zh-CN", book.metadata.language)
        assertEquals(2, book.chapters.size)
        assertEquals(listOf("第一章 启程", "第二章 归来"), book.chapters.map { it.title })
        assertEquals(
            listOf("OEBPS/Text/ch1.xhtml", "OEBPS/Text/ch2.xhtml"),
            book.chapters.map { it.source },
        )
        assertEquals(listOf("第一章 启程", "第二章 归来"), book.toc.map { it.title })
        assertEquals(book.chapters.map { it.source }, book.toc.map { it.target })
        book.chapters.forEach { chapter ->
            assertEquals(ContentOutline.endOffset(chapter.blocks), chapter.charCount)
            assertTrue(chapter.charCount > 0)
        }
    }

    @Test
    fun parsesHeadingInlineStylesCssAndImages() {
        val book = EpubParser.parse(EpubFixtures.memory(EpubFixtures.epub3Entries()))
        val blocks = book.chapters[0].blocks
        val texts = blocks.filterIsInstance<ContentBlock.Text>()

        assertEquals("第一章 启程", texts[0].text)
        assertEquals(2.0f, texts[0].style.relativeSize)
        assertTrue(texts[0].style.bold)

        assertEquals(listOf("普通", "强调", "结束"), texts.subList(1, 4).map { it.text })
        assertFalse(texts[1].style.bold)
        assertTrue(texts[2].style.bold)
        assertFalse(texts[3].style.bold)

        val italic = texts.first { it.text == "斜体段落" }
        assertTrue(italic.style.italic)

        val centered = texts.first { it.text == "居中" }
        assertEquals(BlockAlign.CENTER, centered.style.align)
        assertEquals(0f, centered.style.indentEm)

        val big = texts.first { it.text == "大字" }
        assertEquals(1.5f, big.style.relativeSize)
        assertEquals(2f, big.style.indentEm)

        assertEquals("A & B", texts.first { it.text == "A & B" }.text)
        val underline = texts.first { it.text == "下划线" }
        assertTrue(underline.style.underline)

        assertFalse(texts.any { it.text.contains("隐藏") })

        val image = blocks.filterIsInstance<ContentBlock.Image>().single()
        assertEquals("OEBPS/Images/pic.png", image.resource)
        assertEquals("插图", image.alt)
        assertEquals(120, image.width)
        assertEquals(80, image.height)
    }

    @Test
    fun blockOffsetsAreMonotonicAndIndexed() {
        val book = EpubParser.parse(EpubFixtures.memory(EpubFixtures.epub3Entries()))
        val blocks = book.chapters[0].blocks
        assertEquals(blocks.indices.toList(), blocks.map { it.index })
        blocks.zipWithNext().forEach { (first, second) ->
            val length = when (first) {
                is ContentBlock.Text -> first.text.length
                is ContentBlock.Image -> 1
            }
            assertEquals(first.startOffset + length, second.startOffset)
        }
    }

    @Test
    fun secondChapterSplitsOnLineBreak() {
        val book = EpubParser.parse(EpubFixtures.memory(EpubFixtures.epub3Entries()))
        val texts = book.chapters[1].blocks.filterIsInstance<ContentBlock.Text>()
        assertEquals(listOf("第二章 标题", "归来。", "新的一行。"), texts.map { it.text })
    }

    @Test
    fun parsesEpub2WithNcxTocAndFallbackTitles() {
        val book = EpubParser.parse(EpubFixtures.texts(EpubFixtures.epub2Texts()))

        assertEquals("EPUB 2", book.versionLabel)
        assertEquals("旧格式 EPUB", book.metadata.title)
        assertEquals(null, book.metadata.author)
        assertEquals(
            listOf("卷一 起点", "第二章 标题", "第 3 章"),
            book.chapters.map { it.title },
        )
        assertEquals(listOf("卷一 起点", "第二章 标题", "第 3 章"), book.toc.map { it.title })
        assertEquals(
            listOf("OPS/Text/ch1.xhtml", "OPS/Text/ch2.xhtml", "OPS/Text/ch3.xhtml"),
            book.toc.map { it.target },
        )
    }

    @Test
    fun noTocFallsBackToChapterList() {
        val chapter = """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml"><body><h1>唯一章节</h1><p>正文。</p></body></html>
"""
        val files = EpubFixtures.singleChapterTexts(chapter)
        val book = EpubParser.parse(EpubFixtures.texts(files))
        assertEquals(listOf("唯一章节"), book.chapters.map { it.title })
        assertEquals(listOf("OEBPS/Text/ch1.xhtml"), book.toc.map { it.target })
    }

    @Test
    fun malformedXhtmlFallsBackToLenientText() {
        val broken = """<html><body><p>第一段<br>第二段</p><p>第三段 &amp; &#20013;文</p><script>var a = 1;</script></body></html>"""
        val files = EpubFixtures.singleChapterTexts(broken)
        val book = EpubParser.parse(EpubFixtures.texts(files))
        val texts = book.chapters.single().blocks.filterIsInstance<ContentBlock.Text>()
        assertEquals(listOf("第一段", "第二段", "第三段 & 中文"), texts.map { it.text })
        assertEquals("第 1 章", book.chapters.single().title)
    }

    @Test
    fun missingContainerFallsBackToOpfEntry() {
        val files = EpubFixtures.epub3Texts().toMutableMap()
        files.remove("META-INF/container.xml")
        val book = EpubParser.parse(EpubFixtures.texts(files))
        assertEquals(2, book.chapters.size)
    }

    @Test
    fun brokenOrMissingOpfIsRejected() {
        val bad = assertFailsWith<EpubFormatException> {
            EpubParser.parse(EpubFixtures.memory(emptyMap<String, ByteArray>()))
        }
        assertEquals(EpubParser.MESSAGE_BAD_FILE, bad.message)

        val brokenOpf = mapOf(
            "META-INF/container.xml" to EpubFixtures.containerXml("OEBPS/content.opf"),
            "OEBPS/content.opf" to "<package><unclosed>",
        )
        val broken = assertFailsWith<EpubFormatException> {
            EpubParser.parse(EpubFixtures.texts(brokenOpf))
        }
        assertEquals(EpubParser.MESSAGE_BAD_FILE, broken.message)

        val missingOpf = mapOf(
            "META-INF/container.xml" to EpubFixtures.containerXml("OEBPS/content.opf"),
        )
        val missing = assertFailsWith<EpubFormatException> {
            EpubParser.parse(EpubFixtures.texts(missingOpf))
        }
        assertEquals(EpubParser.MESSAGE_BAD_FILE, missing.message)
    }

    @Test
    fun noReadableChaptersIsRejectedAsEmpty() {
        val emptyBody = """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml"><body><div> </div></body></html>
"""
        val files = EpubFixtures.singleChapterTexts(emptyBody)
        val error = assertFailsWith<EpubFormatException> {
            EpubParser.parse(EpubFixtures.texts(files))
        }
        assertEquals(EpubParser.MESSAGE_EMPTY, error.message)
    }

    @Test
    fun drmEncryptionIsRejectedWithClearMessage() {
        val files = EpubFixtures.epub3Texts() + ("META-INF/encryption.xml" to EpubFixtures.DRM_ENCRYPTION_XML)
        val error = assertFailsWith<EpubFormatException> {
            EpubParser.parse(EpubFixtures.texts(files))
        }
        assertEquals(EpubParser.MESSAGE_DRM, error.message)
    }

    @Test
    fun fontObfuscationIsAllowed() {
        val files = EpubFixtures.epub3Texts() + ("META-INF/encryption.xml" to EpubFixtures.FONT_OBFUSCATION_XML)
        val book = EpubParser.parse(EpubFixtures.texts(files))
        assertEquals(2, book.chapters.size)
    }

    @Test
    fun nonLinearSpineItemsAreSkippedInFavourOfLinearOnes() {
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>非线性</dc:title></metadata>
  <manifest>
    <item id="ch1" href="Text/ch1.xhtml" media-type="application/xhtml+xml"/>
    <item id="ch2" href="Text/ch2.xhtml" media-type="application/xhtml+xml"/>
  </manifest>
  <spine>
    <itemref idref="ch1" linear="no"/>
    <itemref idref="ch2"/>
  </spine>
</package>
"""
        val files = mapOf(
            "META-INF/container.xml" to EpubFixtures.containerXml("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf,
            "OEBPS/Text/ch1.xhtml" to "<html><body><p>附注</p></body></html>",
            "OEBPS/Text/ch2.xhtml" to "<html><body><p>正文</p></body></html>",
        )
        val book = EpubParser.parse(EpubFixtures.texts(files))
        assertEquals(listOf("OEBPS/Text/ch2.xhtml"), book.chapters.map { it.source })
    }

    @Test
    fun pathsResolveRelativeTraversalAndPercentEncoding() {
        assertEquals("a/b/c.txt", EpubPaths.normalize("/a/./b/../b/c.txt"))
        assertEquals("OEBPS/Images/图.png", EpubPaths.resolve("OEBPS/Text/ch1.xhtml", "../Images/%E5%9B%BE.png"))
        assertEquals("OEBPS/Text/ch1.xhtml", EpubPaths.resolve("OEBPS/Text/ch1.xhtml", "ch1.xhtml#frag"))
        assertEquals("OEBPS/Text/ch1.xhtml", EpubPaths.resolve("OEBPS/Text/ch1.xhtml", "ch1.xhtml?x=1"))
        assertEquals("plus+name.png", EpubPaths.resolve("", "plus+name.png"))

        val archive = EpubFixtures.memory(
            mapOf(
                "OEBPS/Images/图 片.png" to byteArrayOf(1),
                "OEBPS/Text/CH1.xhtml" to byteArrayOf(2),
            ),
        )
        assertEquals(
            "OEBPS/Images/图 片.png",
            archive.resolve("OEBPS/Text/ch1.xhtml", "../Images/%E5%9B%BE%20%E7%89%87.png"),
        )
        assertEquals(
            "OEBPS/Images/图 片.png",
            archive.resolve("OEBPS/Text/ch1.xhtml", "../Images/图 片.png"),
        )
        assertEquals(
            "OEBPS/Text/CH1.xhtml",
            archive.resolve("OEBPS/nav.xhtml", "Text/ch1.xhtml"),
        )
    }
}
