package com.zenkit.reader.data

import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.zenkit.reader.domain.ReaderFontSize
import com.zenkit.reader.domain.ReaderSettings
import com.zenkit.reader.domain.ShelfSort
import com.zenkit.reader.domain.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsStoreTest {
    @Test
    fun defaultsWhenNothingSaved() = runTest {
        val store = SettingsStore(FakePreferencesDataStore())
        assertEquals(ReaderSettings(), store.settings.first())
        assertEquals(ThemeMode.SYSTEM, store.settings.first().themeMode)
        assertEquals(ReaderFontSize.STANDARD, store.settings.first().fontSize)
        assertEquals(ShelfSort.RECENT_READ, store.settings.first().shelfSort)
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
    fun invalidStoredValuesFallBackToDefaults() = runTest {
        val prefs = preferencesOf(
            stringPreferencesKey("theme_mode") to "NEON",
            stringPreferencesKey("font_size") to "GIANT",
            stringPreferencesKey("shelf_sort") to "RANDOM",
        )
        val store = SettingsStore(FakePreferencesDataStore(prefs))
        assertEquals(ReaderSettings(), store.settings.first())
    }

    @Test
    fun readFailureFallsBackToDefaults() = runTest {
        val store = SettingsStore(FailingPreferencesDataStore())
        assertEquals(ReaderSettings(), store.settings.first())
    }
}
