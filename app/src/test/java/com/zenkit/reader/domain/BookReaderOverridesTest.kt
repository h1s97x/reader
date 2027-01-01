package com.zenkit.reader.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BookReaderOverridesTest {
    @Test
    fun applyToOverlaysDisplayFieldsButKeepsGlobalOnlyFields() {
        val base = ReaderSettings(
            themeMode = ThemeMode.DARK,
            shelfSort = ShelfSort.TITLE,
            ttsSpeed = com.zenkit.reader.domain.tts.TtsSpeed.FAST,
            ttsVoice = "zh-cn-x-voice",
            fontSize = ReaderFontSize.LARGE,
            background = ReaderBackground.WARM,
            brightness = 0.9f,
            pageTurnAnimation = PageTurnAnimation.SLIDE,
            volumeKeyPaging = false,
        )
        val overrides = BookReaderOverrides(
            fontSize = ReaderFontSize.SMALL,
            lineSpacing = ReaderLineSpacing.COMPACT,
            paragraphSpacing = ReaderParagraphSpacing.SMALL,
            fontFamily = ReaderFontFamily.SERIF,
            background = ReaderBackground.GRAY,
            firstLineIndent = false,
            margin = ReaderMargin.NARROW,
            customFontId = 7L,
            brightness = 0.5f,
            pageTurnAnimation = PageTurnAnimation.FADE,
            volumeKeyPaging = true,
        )
        val applied = overrides.applyTo(base)
        assertEquals(ReaderFontSize.SMALL, applied.fontSize)
        assertEquals(ReaderLineSpacing.COMPACT, applied.lineSpacing)
        assertEquals(ReaderParagraphSpacing.SMALL, applied.paragraphSpacing)
        assertEquals(ReaderFontFamily.SERIF, applied.fontFamily)
        assertEquals(ReaderBackground.GRAY, applied.background)
        assertFalse(applied.firstLineIndent)
        assertEquals(ReaderMargin.NARROW, applied.margin)
        assertEquals(7L, applied.customFontId)
        assertEquals(0.5f, applied.brightness)
        assertEquals(PageTurnAnimation.FADE, applied.pageTurnAnimation)
        assertTrue(applied.volumeKeyPaging)
        // 全局项不被覆盖。
        assertEquals(ThemeMode.DARK, applied.themeMode)
        assertEquals(ShelfSort.TITLE, applied.shelfSort)
        assertEquals(com.zenkit.reader.domain.tts.TtsSpeed.FAST, applied.ttsSpeed)
        assertEquals("zh-cn-x-voice", applied.ttsVoice)
    }

    @Test
    fun applyToNormalizesOutOfRangeBrightness() {
        val overrides = BookReaderOverrides.fromSettings(ReaderSettings(brightness = 1f))
            .copy(brightness = 0.01f)
        assertEquals(ReaderDimming.MIN_BRIGHTNESS, overrides.applyTo(ReaderSettings()).brightness)
        val tooBright = overrides.copy(brightness = 3f)
        assertEquals(ReaderDimming.MAX_BRIGHTNESS, tooBright.applyTo(ReaderSettings()).brightness)
    }

    @Test
    fun codecRoundTripsAllFields() {
        val original = BookReaderOverrides(
            fontSize = ReaderFontSize.EXTRA_LARGE,
            lineSpacing = ReaderLineSpacing.RELAXED,
            paragraphSpacing = ReaderParagraphSpacing.LARGE,
            fontFamily = ReaderFontFamily.SANS,
            background = ReaderBackground.GREEN,
            firstLineIndent = true,
            margin = ReaderMargin.WIDE,
            customFontId = 99L,
            brightness = 0.62f,
            pageTurnAnimation = PageTurnAnimation.NONE,
            volumeKeyPaging = true,
        )
        val decoded = BookReaderOverridesCodec.decode(BookReaderOverridesCodec.encode(original))
        assertEquals(original, decoded)
    }

    @Test
    fun codecHandlesMissingCustomFontAndNullInput() {
        val original = BookReaderOverrides.fromSettings(ReaderSettings())
        assertNull(original.customFontId)
        val encoded = BookReaderOverridesCodec.encode(original)
        assertFalse(encoded.contains("customFontId"))
        val decoded = BookReaderOverridesCodec.decode(encoded)
        assertEquals(original, decoded)
        assertNull(BookReaderOverridesCodec.decode(null))
        assertNull(BookReaderOverridesCodec.decode(""))
        assertNull(BookReaderOverridesCodec.decode("   "))
    }

    @Test
    fun codecFallsBackOnMalformedAndUnknownValues() {
        assertNull(BookReaderOverridesCodec.decode("{not json"))
        assertNull(BookReaderOverridesCodec.decode("[1,2,3]"))

        val defaults = BookReaderOverrides.fromSettings(ReaderSettings())
        val decoded = assertNotNull(
            BookReaderOverridesCodec.decode(
                """
                {
                  "fontSize": "GIANT",
                  "background": "BLACK",
                  "firstLineIndent": "yes",
                  "customFontId": -3,
                  "brightness": 5.0,
                  "pageTurnAnimation": "CURL",
                  "volumeKeyPaging": 1
                }
                """.trimIndent(),
            ),
        )
        assertEquals(defaults.fontSize, decoded.fontSize)
        assertEquals(defaults.background, decoded.background)
        assertEquals(defaults.firstLineIndent, decoded.firstLineIndent)
        assertNull(decoded.customFontId)
        assertEquals(ReaderDimming.MAX_BRIGHTNESS, decoded.brightness)
        assertEquals(defaults.pageTurnAnimation, decoded.pageTurnAnimation)
        assertEquals(defaults.volumeKeyPaging, decoded.volumeKeyPaging)
    }

    @Test
    fun dimmingScrimIsZeroAtFullBrightnessAndGrowsWhenDarker() {
        assertEquals(0f, ReaderDimming.scrimAlpha(1f))
        assertTrue(ReaderDimming.scrimAlpha(0.7f) > 0f)
        assertTrue(ReaderDimming.scrimAlpha(0.5f) > ReaderDimming.scrimAlpha(0.7f))
        assertTrue(ReaderDimming.scrimAlpha(0.1f) <= 0.6f + 0.0001f)
        assertEquals(30, ReaderDimming.percent(0.01f))
        assertEquals(100, ReaderDimming.percent(Float.NaN))
        assertEquals(100, ReaderDimming.percent(2f))
    }
}
