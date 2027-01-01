package com.zenkit.reader.data

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.zenkit.reader.domain.BookReaderOverrides
import com.zenkit.reader.domain.PageTurnAnimation
import com.zenkit.reader.domain.ReaderBackground
import com.zenkit.reader.domain.ReaderDimming
import com.zenkit.reader.domain.ReaderFontFamily
import com.zenkit.reader.domain.ReaderFontSize
import com.zenkit.reader.domain.ReaderLineSpacing
import com.zenkit.reader.domain.ReaderMargin
import com.zenkit.reader.domain.ReaderParagraphSpacing
import com.zenkit.reader.domain.ReaderSettings
import com.zenkit.reader.domain.ShelfSort
import com.zenkit.reader.domain.ThemeMode
import com.zenkit.reader.domain.tts.TtsSpeed
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class SettingsStoreTest {
    @Test
    fun defaultsWhenNothingSaved() = runTest {
        val store = SettingsStore(FakePreferencesDataStore())
        val settings = store.settings.first()
        assertEquals(ReaderSettings(), settings)
        assertEquals(ThemeMode.SYSTEM, settings.themeMode)
        assertEquals(ReaderFontSize.STANDARD, settings.fontSize)
        assertEquals(ReaderLineSpacing.STANDARD, settings.lineSpacing)
        assertEquals(ReaderParagraphSpacing.MEDIUM, settings.paragraphSpacing)
        assertEquals(ReaderFontFamily.DEFAULT, settings.fontFamily)
        assertEquals(ReaderBackground.PAPER, settings.background)
        assertEquals(true, settings.firstLineIndent)
        assertEquals(ReaderMargin.STANDARD, settings.margin)
        assertEquals(ShelfSort.RECENT_READ, settings.shelfSort)
        assertEquals(null, settings.customFontId)
        assertEquals(TtsSpeed.NORMAL, settings.ttsSpeed)
        assertEquals(null, settings.ttsVoice)
    }

    @Test
    fun settersPersistAndEmit() = runTest {
        val store = SettingsStore(FakePreferencesDataStore())
        store.setThemeMode(ThemeMode.DARK)
        store.setFontSize(ReaderFontSize.EXTRA_LARGE)
        store.setShelfSort(ShelfSort.TITLE)
        val settings = store.settings.first()
        assertEquals(ThemeMode.DARK, settings.themeMode)
        assertEquals(ReaderFontSize.EXTRA_LARGE, settings.fontSize)
        assertEquals(ShelfSort.TITLE, settings.shelfSort)
    }

    @Test
    fun savePersistsAllTypographyFields() = runTest {
        val store = SettingsStore(FakePreferencesDataStore())
        val custom = ReaderSettings(
            themeMode = ThemeMode.LIGHT,
            fontSize = ReaderFontSize.LARGE,
            lineSpacing = ReaderLineSpacing.RELAXED,
            paragraphSpacing = ReaderParagraphSpacing.LARGE,
            fontFamily = ReaderFontFamily.SERIF,
            background = ReaderBackground.GREEN,
            firstLineIndent = false,
            margin = ReaderMargin.WIDE,
            shelfSort = ShelfSort.AUTHOR,
            customFontId = 42L,
            ttsSpeed = TtsSpeed.FAST,
            ttsVoice = "zh-cn-x-voice",
        )
        store.save(custom)
        val settings = store.settings.first()
        assertEquals(custom, settings)
        assertFalse(settings.firstLineIndent)
        assertEquals(42L, settings.customFontId)
        assertEquals(TtsSpeed.FAST, settings.ttsSpeed)
        assertEquals("zh-cn-x-voice", settings.ttsVoice)

        store.save(custom.copy(customFontId = null, ttsVoice = null))
        val cleared = store.settings.first()
        assertEquals(null, cleared.customFontId)
        assertEquals(null, cleared.ttsVoice)
        assertEquals(TtsSpeed.FAST, cleared.ttsSpeed)

        store.save(custom.copy(ttsVoice = "   "))
        assertEquals(null, store.settings.first().ttsVoice)
    }

    @Test
    fun invalidTtsSpeedFallsBackToNormalAndBlankVoiceIsNull() = runTest {
        val prefs = preferencesOf(
            stringPreferencesKey("tts_speed") to "WARP",
            stringPreferencesKey("tts_voice") to "  ",
        )
        val store = SettingsStore(FakePreferencesDataStore(prefs))
        val settings = store.settings.first()
        assertEquals(TtsSpeed.NORMAL, settings.ttsSpeed)
        assertEquals(null, settings.ttsVoice)
    }

    @Test
    fun nonPositiveCustomFontIdIsIgnored() = runTest {
        val prefs = preferencesOf(longPreferencesKey("custom_font_id") to 0L)
        val store = SettingsStore(FakePreferencesDataStore(prefs))
        assertEquals(null, store.settings.first().customFontId)
    }

    @Test
    fun invalidStoredValuesFallBackToDefaults() = runTest {
        val prefs = preferencesOf(
            stringPreferencesKey("theme_mode") to "NEON",
            stringPreferencesKey("font_size") to "GIANT",
            stringPreferencesKey("line_spacing") to "HUGE",
            stringPreferencesKey("paragraph_spacing") to "MASSIVE",
            stringPreferencesKey("font_family") to "COMIC",
            stringPreferencesKey("background") to "BLACK",
            stringPreferencesKey("margin") to "ZERO",
            stringPreferencesKey("shelf_sort") to "RANDOM",
        )
        val store = SettingsStore(FakePreferencesDataStore(prefs))
        assertEquals(ReaderSettings(), store.settings.first())
    }

    @Test
    fun storedIndentFlagIsRead() = runTest {
        val prefs = preferencesOf(
            booleanPreferencesKey("first_line_indent") to false,
            stringPreferencesKey("background") to "WARM",
        )
        val store = SettingsStore(FakePreferencesDataStore(prefs))
        val settings = store.settings.first()
        assertEquals(false, settings.firstLineIndent)
        assertEquals(ReaderBackground.WARM, settings.background)
    }

    @Test
    fun readFailureFallsBackToDefaults() = runTest {
        val store = SettingsStore(FailingPreferencesDataStore())
        assertEquals(ReaderSettings(), store.settings.first())
    }

    @Test
    fun savePersistsBrightnessPageTurnAnimationAndVolumeKeyPaging() = runTest {
        val store = SettingsStore(FakePreferencesDataStore())
        val custom = ReaderSettings(
            brightness = 0.6f,
            pageTurnAnimation = PageTurnAnimation.FADE,
            volumeKeyPaging = true,
        )
        store.save(custom)
        val settings = store.settings.first()
        assertEquals(0.6f, settings.brightness, 0.0001f)
        assertEquals(PageTurnAnimation.FADE, settings.pageTurnAnimation)
        assertEquals(true, settings.volumeKeyPaging)

        store.save(custom.copy(brightness = 0.01f))
        assertEquals(ReaderDimming.MIN_BRIGHTNESS, store.settings.first().brightness, 0.0001f)
        store.save(custom.copy(brightness = 9f, pageTurnAnimation = PageTurnAnimation.NONE, volumeKeyPaging = false))
        val updated = store.settings.first()
        assertEquals(ReaderDimming.MAX_BRIGHTNESS, updated.brightness, 0.0001f)
        assertEquals(PageTurnAnimation.NONE, updated.pageTurnAnimation)
        assertEquals(false, updated.volumeKeyPaging)
    }

    @Test
    fun invalidStoredBrightnessAndAnimationFallBack() = runTest {
        val prefs = preferencesOf(
            floatPreferencesKey("brightness") to 0.001f,
            stringPreferencesKey("page_turn_animation") to "CURL",
            booleanPreferencesKey("volume_key_paging") to true,
        )
        val store = SettingsStore(FakePreferencesDataStore(prefs))
        val settings = store.settings.first()
        assertEquals(ReaderDimming.MIN_BRIGHTNESS, settings.brightness, 0.0001f)
        assertEquals(PageTurnAnimation.SLIDE, settings.pageTurnAnimation)
        assertEquals(true, settings.volumeKeyPaging)
    }

    @Test
    fun bookOverridesSaveObserveClearAndExport() = runTest {
        val store = SettingsStore(FakePreferencesDataStore())
        assertNull(store.readBookOverrides(1L))
        val first = BookReaderOverrides.fromSettings(ReaderSettings()).copy(brightness = 0.5f)
        val second = BookReaderOverrides.fromSettings(ReaderSettings()).copy(brightness = 0.8f)
        store.saveBookOverrides(1L, first)
        store.saveBookOverrides(2L, second)
        assertEquals(first, store.observeBookOverrides(1L).first())
        assertEquals(mapOf(1L to first, 2L to second), store.exportBookOverrides())

        store.clearBookOverrides(1L)
        assertNull(store.readBookOverrides(1L))
        assertEquals(mapOf(2L to second), store.exportBookOverrides())
    }

    @Test
    fun replaceBookOverridesRemovesStaleAndMalformedEntriesAreIgnored() = runTest {
        val prefs = preferencesOf(
            stringPreferencesKey("book_overrides_1") to "{broken",
            stringPreferencesKey("book_overrides_x") to "whatever",
            stringPreferencesKey("book_overrides_2") to "",
        )
        val store = SettingsStore(FakePreferencesDataStore(prefs))
        assertEquals(emptyMap(), store.exportBookOverrides())

        val replacement = BookReaderOverrides.fromSettings(ReaderSettings()).copy(brightness = 0.7f)
        store.saveBookOverrides(5L, BookReaderOverrides.fromSettings(ReaderSettings()))
        store.replaceBookOverrides(mapOf(3L to replacement))
        assertEquals(mapOf(3L to replacement), store.exportBookOverrides())
        assertNull(store.readBookOverrides(5L))
    }
}
