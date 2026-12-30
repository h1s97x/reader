package com.zenkit.reader.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.zenkit.reader.domain.ReaderFontSize
import com.zenkit.reader.domain.ReaderSettings
import com.zenkit.reader.domain.ShelfSort
import com.zenkit.reader.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.readerSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "reader_settings")

/** 阅读设置（DataStore Preferences）：主题、正文字号、书架排序。选择后立即生效并持久化。 */
class SettingsStore(
    private val dataStore: DataStore<Preferences>,
) {
    val settings: Flow<ReaderSettings> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs -> read(prefs) }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setFontSize(size: ReaderFontSize) {
        dataStore.edit { it[KEY_FONT_SIZE] = size.name }
    }

    suspend fun setShelfSort(sort: ShelfSort) {
        dataStore.edit { it[KEY_SHELF_SORT] = sort.name }
    }

    private fun read(prefs: Preferences): ReaderSettings = ReaderSettings(
        themeMode = enumOrDefault(prefs[KEY_THEME_MODE], ThemeMode.SYSTEM),
        fontSize = enumOrDefault(prefs[KEY_FONT_SIZE], ReaderFontSize.STANDARD),
        shelfSort = enumOrDefault(prefs[KEY_SHELF_SORT], ShelfSort.RECENT_READ),
    )

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T =
        raw?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_FONT_SIZE = stringPreferencesKey("font_size")
        val KEY_SHELF_SORT = stringPreferencesKey("shelf_sort")
    }
}
