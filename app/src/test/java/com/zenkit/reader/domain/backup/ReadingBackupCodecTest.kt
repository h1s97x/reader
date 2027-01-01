package com.zenkit.reader.domain.backup

import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.BookReaderOverrides
import com.zenkit.reader.domain.PageTurnAnimation
import com.zenkit.reader.domain.ReaderSettings
import com.zenkit.reader.domain.online.DemoBookSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ReadingBackupCodecTest {
    private val compact = GsonBuilder().disableHtmlEscaping().create()

    private fun sampleData(): BackupData = BackupData(
        settings = ReaderSettings(
            fontSize = com.zenkit.reader.domain.ReaderFontSize.LARGE,
            brightness = 0.7f,
            pageTurnAnimation = PageTurnAnimation.FADE,
            volumeKeyPaging = true,
            ttsVoice = "zh-cn-x-voice",
        ),
        groups = listOf(BackupGroup(name = "已读", createdAt = 100L)),
        books = listOf(
            BackupBook(
                title = "测试书",
                author = "作者甲",
                format = BookFormat.TXT,
                fileName = "测试书.txt",
                bookUrl = "",
                encoding = "UTF-8",
                charCount = 1234L,
                chapterCount = 3,
                importedAt = 200L,
                lastReadAt = 350L,
                progress = BackupProgress(chapterIndex = 1, charOffset = 42, excerpt = "摘录", percent = 33.5f, updatedAt = 340L),
                bookmarks = listOf(
                    BackupBookmark(chapterIndex = 0, charOffset = 10, excerpt = "书签", createdAt = 310L, note = "备注"),
                ),
                groupNames = listOf("已读"),
                overrides = BookReaderOverrides.fromSettings(ReaderSettings()).copy(brightness = 0.6f),
            ),
            BackupBook(
                title = "在线书",
                author = null,
                format = BookFormat.ONLINE,
                fileName = "",
                bookUrl = "https://example.com/book/1",
                encoding = "UTF-8",
                charCount = 0L,
                chapterCount = 0,
                importedAt = 0L,
                lastReadAt = null,
                progress = null,
                bookmarks = emptyList(),
                groupNames = emptyList(),
                overrides = null,
            ),
        ),
        sources = listOf(
            BackupSource(
                sourceKey = "demo",
                name = "示例书源",
                definitionJson = DemoBookSource.JSON,
                enabled = true,
                builtInDemo = true,
                createdAt = 1L,
                updatedAt = 2L,
            ),
        ),
    )

    @Test
    fun encodeThenDecodeRoundTripsPayload() {
        val data = sampleData()
        val text = ReadingBackupCodec.encode(data, createdAt = 1_700_000_000_000L)
        val outcome = assertIs<BackupDecodeOutcome.Success>(ReadingBackupCodec.decode(text))
        assertEquals(1_700_000_000_000L, outcome.createdAt)
        assertEquals(data, outcome.data)
    }

    @Test
    fun envelopeCarriesFormatVersionAndChecksum() {
        val text = ReadingBackupCodec.encode(sampleData(), createdAt = 1L)
        val root = JsonParser.parseString(text).asJsonObject
        assertEquals(ReadingBackupCodec.FORMAT, root.get("format").asString)
        assertEquals(ReadingBackupCodec.VERSION, root.get("version").asInt)
        val checksum = root.get("checksum").asString
        assertEquals(64, checksum.length)
        assertEquals(checksum, ReadingBackupCodec.checksum(compact.toJson(root.get("payload"))))
    }

    @Test
    fun tamperedPayloadFailsChecksumBeforeParsing() {
        val root = JsonParser.parseString(ReadingBackupCodec.encode(sampleData(), 1L)).asJsonObject
        val books = root.getAsJsonObject("payload").getAsJsonArray("books")
        books.get(0).asJsonObject.addProperty("title", "被改名的书")
        val tampered = root.toString()
        val failure = assertIs<BackupDecodeOutcome.Failure>(ReadingBackupCodec.decode(tampered))
        assertTrue(failure.message.contains("校验失败"))
    }

    @Test
    fun newerVersionIsRejectedWithReadableReason() {
        val root = JsonParser.parseString(ReadingBackupCodec.encode(sampleData(), 1L)).asJsonObject
        root.addProperty("version", ReadingBackupCodec.VERSION + 1)
        val failure = assertIs<BackupDecodeOutcome.Failure>(ReadingBackupCodec.decode(root.toString()))
        assertTrue(failure.message.contains("版本过新"))
        assertTrue(failure.message.contains("请先升级应用"))
    }

    @Test
    fun invalidVersionAndMissingFieldsAreRejected() {
        val root = JsonParser.parseString(ReadingBackupCodec.encode(sampleData(), 1L)).asJsonObject
        root.addProperty("version", 0)
        assertTrue(assertIs<BackupDecodeOutcome.Failure>(ReadingBackupCodec.decode(root.toString())).message.contains("版本号无效"))
        root.remove("version")
        assertTrue(assertIs<BackupDecodeOutcome.Failure>(ReadingBackupCodec.decode(root.toString())).message.contains("缺少有效的版本号"))

        val noChecksum = JsonParser.parseString(ReadingBackupCodec.encode(sampleData(), 1L)).asJsonObject
        noChecksum.remove("checksum")
        assertTrue(assertIs<BackupDecodeOutcome.Failure>(ReadingBackupCodec.decode(noChecksum.toString())).message.contains("缺少校验值"))

        val noPayload = JsonParser.parseString(ReadingBackupCodec.encode(sampleData(), 1L)).asJsonObject
        noPayload.remove("payload")
        assertTrue(assertIs<BackupDecodeOutcome.Failure>(ReadingBackupCodec.decode(noPayload.toString())).message.contains("缺少数据内容"))
    }

    @Test
    fun nonBackupInputsAreRejectedWithReadableReasons() {
        assertTrue(assertIs<BackupDecodeOutcome.Failure>(ReadingBackupCodec.decode("   ")).message.contains("为空"))
        assertTrue(assertIs<BackupDecodeOutcome.Failure>(ReadingBackupCodec.decode("{oops")).message.contains("不是有效的 JSON"))
        assertTrue(assertIs<BackupDecodeOutcome.Failure>(ReadingBackupCodec.decode("[1,2]")).message.contains("顶层应为 JSON 对象"))
        val wrongFormat = JsonParser.parseString(ReadingBackupCodec.encode(sampleData(), 1L)).asJsonObject
        wrongFormat.addProperty("format", "other-app")
        assertTrue(assertIs<BackupDecodeOutcome.Failure>(ReadingBackupCodec.decode(wrongFormat.toString())).message.contains("format 标记不匹配"))
    }

    @Test
    fun payloadValidationReportsMissingSettingsAndBadBookFields() {
        // 构造校验和正确但 payload 内容不合法的备份，验证进入字段校验阶段的提示。
        val payload = JsonParser.parseString(
            """{"settings":null,"groups":[],"books":[],"sources":[]}""",
        ).asJsonObject
        val envelope = JsonParser.parseString(
            """{"format":"${ReadingBackupCodec.FORMAT}","version":1,"createdAt":1,"checksum":"x","payload":$payload}""",
        ).asJsonObject
        envelope.addProperty("checksum", ReadingBackupCodec.checksum(compact.toJson(payload)))
        assertTrue(
            assertIs<BackupDecodeOutcome.Failure>(ReadingBackupCodec.decode(envelope.toString()))
                .message.contains("缺少阅读设置数据"),
        )

        fun failureFor(booksJson: String): String {
            val p = JsonParser.parseString(
                """{"settings":{},"groups":[],"books":$booksJson,"sources":[]}""",
            ).asJsonObject
            val e = JsonParser.parseString(
                """{"format":"${ReadingBackupCodec.FORMAT}","version":1,"createdAt":1,"checksum":"x","payload":$p}""",
            ).asJsonObject
            e.addProperty("checksum", ReadingBackupCodec.checksum(compact.toJson(p)))
            return assertIs<BackupDecodeOutcome.Failure>(ReadingBackupCodec.decode(e.toString())).message
        }
        assertTrue(failureFor("""[{"format":"TXT"}]""").contains("缺少书名"))
        assertTrue(failureFor("""[{"title":"书","format":"PDF"}]""").contains("格式无效"))
        assertTrue(failureFor("""[{"title":"书","format":"TXT","progress":{"chapterIndex":-1}}]""").contains("章节索引不能为负数"))
        assertTrue(failureFor("""[{"title":"书","format":"TXT","bookmarks":[{"chapterIndex":0,"charOffset":-5}]}]""").contains("书签无效"))
        assertTrue(failureFor("""[{"title":"书","format":"TXT","progress":"bad"}]""").contains("阅读进度格式错误"))
    }

    @Test
    fun tolerantSettingsAndOverridesFallBackToDefaults() {
        val p = JsonParser.parseString(
            """
            {
              "settings": {"themeMode": "NEON", "brightness": 0.01, "pageTurnAnimation": "CURL"},
              "groups": [],
              "books": [{"title": "书", "format": "TXT", "overrides": {"fontSize": "GIANT"}}],
              "sources": []
            }
            """.trimIndent(),
        ).asJsonObject
        val e = JsonParser.parseString(
            """{"format":"${ReadingBackupCodec.FORMAT}","version":1,"createdAt":5,"checksum":"x","payload":$p}""",
        ).asJsonObject
        e.addProperty("checksum", ReadingBackupCodec.checksum(compact.toJson(p)))
        val success = assertIs<BackupDecodeOutcome.Success>(ReadingBackupCodec.decode(e.toString()))
        assertEquals(com.zenkit.reader.domain.ThemeMode.SYSTEM, success.data.settings.themeMode)
        assertEquals(com.zenkit.reader.domain.ReaderDimming.MIN_BRIGHTNESS, success.data.settings.brightness)
        assertEquals(PageTurnAnimation.SLIDE, success.data.settings.pageTurnAnimation)
        val overrides = assertNotNull(success.data.books.single().overrides)
        assertEquals(com.zenkit.reader.domain.ReaderFontSize.STANDARD, overrides.fontSize)
    }
}
