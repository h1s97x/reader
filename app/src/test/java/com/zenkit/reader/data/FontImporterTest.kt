package com.zenkit.reader.data

import com.zenkit.reader.domain.FontNames
import com.zenkit.reader.domain.font.FontFormat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FontImporterTest {
    private val root: File = Files.createTempDirectory("reader-font-test").toFile()

    @AfterTest
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun header(tag: Int, tableCount: Int, size: Int = 16): ByteArray =
        ByteArray(size).also {
            it[0] = (tag ushr 24).toByte()
            it[1] = (tag ushr 16).toByte()
            it[2] = (tag ushr 8).toByte()
            it[3] = tag.toByte()
            it[4] = (tableCount ushr 8).toByte()
            it[5] = tableCount.toByte()
        }

    private inner class Fixture(maxBytes: Int = FontImporter.MAX_FONT_BYTES) {
        val store = FontFileStore(root)
        val repo = RoomFontRepository(FakeFontDao(), store)
        val importer = FontImporter(repo, store, now = { 1_234L }, maxBytes = maxBytes)
    }

    private fun fontFiles(): List<String> = root.listFiles()?.map { it.name }.orEmpty().sorted()

    @Test
    fun importsTtfAndPersistsRowAndFile() = runTest {
        val fixture = Fixture()
        val bytes = header(0x00010000, 6, 32) + ByteArray(100) { it.toByte() }
        val outcome = fixture.importer.import("  霞鹜文楷.ttf ") { ByteArrayInputStream(bytes) }
        assertIs<FontImportOutcome.Success>(outcome)
        val font = outcome.font
        assertEquals("霞鹜文楷", font.name)
        assertEquals(FontFormat.TTF, font.format)
        assertEquals(1_234L, font.importedAt)
        assertTrue(font.fileName.endsWith(".ttf"))
        assertTrue(font.id > 0L)

        val stored = File(fixture.repo.filePath(font))
        assertTrue(stored.exists())
        assertContentEquals(bytes, stored.readBytes())
        assertEquals(listOf(font.id), fixture.repo.observeFonts().first().map { it.id })
        assertEquals(font, fixture.repo.getFont(font.id))
    }

    @Test
    fun importsOtfWithFallbackNameWhenDisplayNameBlank() = runTest {
        val fixture = Fixture()
        val bytes = header(0x4F54544F, 4, 24)
        val outcome = fixture.importer.import("   ") { ByteArrayInputStream(bytes) }
        assertIs<FontImportOutcome.Success>(outcome)
        assertEquals(FontFormat.OTF, outcome.font.format)
        assertEquals(FontNames.FALLBACK, outcome.font.name)
        assertTrue(outcome.font.fileName.endsWith(".otf"))
    }

    @Test
    fun rejectsCollectionInvalidAndMissingInput() = runTest {
        val fixture = Fixture()
        val ttc = fixture.importer.import("合集.ttc") { ByteArrayInputStream(header(0x74746366, 2)) }
        assertIs<FontImportOutcome.Failure>(ttc)
        assertEquals("暂不支持 TTC 字体集合，请选择 TTF 或 OTF 字体", ttc.message)

        val invalid = fixture.importer.import("note.txt") { ByteArrayInputStream("not a font".toByteArray()) }
        assertIs<FontImportOutcome.Failure>(invalid)
        assertEquals("仅支持 TTF / OTF 字体文件", invalid.message)

        val missing = fixture.importer.import("missing.ttf") { null }
        assertIs<FontImportOutcome.Failure>(missing)
        assertEquals("无法读取所选字体文件", missing.message)

        val broken = fixture.importer.import("broken.ttf") { throw IllegalStateException("boom") }
        assertIs<FontImportOutcome.Failure>(broken)

        assertTrue(fixture.repo.observeFonts().first().isEmpty())
        assertTrue(fontFiles().isEmpty())
    }

    @Test
    fun rejectsOversizedFileAndCleansUp() = runTest {
        val fixture = Fixture(maxBytes = 1024 * 1024)
        val bytes = header(0x00010000, 4, 16) + ByteArray(1024 * 1024)
        val outcome = fixture.importer.import("huge.ttf") { ByteArrayInputStream(bytes) }
        assertIs<FontImportOutcome.Failure>(outcome)
        assertEquals("字体文件过大（上限 1 MB）", outcome.message)
        assertTrue(fixture.repo.observeFonts().first().isEmpty())
        assertTrue(fontFiles().isEmpty())
    }

    @Test
    fun deleteFontRemovesRowAndFile() = runTest {
        val fixture = Fixture()
        val outcome = fixture.importer.import("字体.ttf") { ByteArrayInputStream(header(0x00010000, 4)) }
        assertIs<FontImportOutcome.Success>(outcome)
        val path = File(fixture.repo.filePath(outcome.font))
        assertTrue(path.exists())

        fixture.repo.deleteFont(outcome.font.id)
        assertNull(fixture.repo.getFont(outcome.font.id))
        assertFalse(path.exists())
        assertTrue(fixture.repo.observeFonts().first().isEmpty())

        fixture.repo.deleteFont(999L)
    }
}
