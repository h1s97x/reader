package com.zenkit.reader.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.zenkit.reader.domain.BookReaderOverrides
import com.zenkit.reader.domain.BookReaderOverridesCodec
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.readerSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "reader_settings")

private const val BOOK_OVERRIDES_PREFIX = "book_overrides_"

private fun bookOverridesKey(bookId: Long) = stringPreferencesKey("$BOOK_OVERRIDES_PREFIX$bookId")

/** 阅读与书架设置（DataStore Preferences）：主题、排版、背景、书架排序、听书语速与音色，修改后立即生效并持久化。 */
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

    /** 是否已执行过首次启动的示例书源初始化（避免用户删除示例书源后重启又被恢复）。 */
    suspend fun isDemoSourceSeeded(): Boolean = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { it[KEY_DEMO_SOURCE_SEEDED] ?: false }
        .first()

    suspend fun markDemoSourceSeeded() {
        dataStore.edit { it[KEY_DEMO_SOURCE_SEEDED] = true }
    }

    /** 一次性保存全部设置（排版面板修改时调用）。 */
    suspend fun save(settings: ReaderSettings) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = settings.themeMode.name
            prefs[KEY_FONT_SIZE] = settings.fontSize.name
            prefs[KEY_LINE_SPACING] = settings.lineSpacing.name
            prefs[KEY_PARAGRAPH_SPACING] = settings.paragraphSpacing.name
            prefs[KEY_FONT_FAMILY] = settings.fontFamily.name
            prefs[KEY_BACKGROUND] = settings.background.name
            prefs[KEY_FIRST_LINE_INDENT] = settings.firstLineIndent
            prefs[KEY_MARGIN] = settings.margin.name
            prefs[KEY_SHELF_SORT] = settings.shelfSort.name
            val fontId = settings.customFontId
            if (fontId != null) {
                prefs[KEY_CUSTOM_FONT_ID] = fontId
            } else {
                prefs.remove(KEY_CUSTOM_FONT_ID)
            }
            prefs[KEY_TTS_SPEED] = settings.ttsSpeed.name
            val ttsVoice = settings.ttsVoice?.takeIf { it.isNotBlank() }
            if (ttsVoice != null) {
                prefs[KEY_TTS_VOICE] = ttsVoice
            } else {
                prefs.remove(KEY_TTS_VOICE)
            }
            prefs[KEY_BRIGHTNESS] = ReaderDimming.normalize(settings.brightness)
            prefs[KEY_PAGE_TURN_ANIMATION] = settings.pageTurnAnimation.name
            prefs[KEY_VOLUME_KEY_PAGING] = settings.volumeKeyPaging
        }
    }

    /** 观察某本书的独立阅读设置；null 表示该书跟随全局设置。 */
    fun observeBookOverrides(bookId: Long): Flow<BookReaderOverrides?> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs -> BookReaderOverridesCodec.decode(prefs[bookOverridesKey(bookId)]) }

    suspend fun readBookOverrides(bookId: Long): BookReaderOverrides? = observeBookOverrides(bookId).first()

    suspend fun saveBookOverrides(bookId: Long, overrides: BookReaderOverrides) {
        dataStore.edit { it[bookOverridesKey(bookId)] = BookReaderOverridesCodec.encode(overrides) }
    }

    suspend fun clearBookOverrides(bookId: Long) {
        dataStore.edit { it.remove(bookOverridesKey(bookId)) }
    }

    /** 导出全部按书设置（备份用）：key 为本地书籍 id。 */
    suspend fun exportBookOverrides(): Map<Long, BookReaderOverrides> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            prefs.asMap().entries.mapNotNull { (key, value) ->
                val name = key.name
                if (!name.startsWith(BOOK_OVERRIDES_PREFIX)) return@mapNotNull null
                val bookId = name.removePrefix(BOOK_OVERRIDES_PREFIX).toLongOrNull()
                    ?: return@mapNotNull null
                val overrides = BookReaderOverridesCodec.decode(value as? String)
                    ?: return@mapNotNull null
                bookId to overrides
            }.toMap()
        }
        .first()

    /** 用给定映射整体替换本机的按书设置（恢复备份时使用）。 */
    suspend fun replaceBookOverrides(overrides: Map<Long, BookReaderOverrides>) {
        dataStore.edit { prefs ->
            val stale = prefs.asMap().keys.filter { it.name.startsWith(BOOK_OVERRIDES_PREFIX) }
            stale.forEach { prefs.remove(it) }
            overrides.forEach { (bookId, value) ->
                prefs[bookOverridesKey(bookId)] = BookReaderOverridesCodec.encode(value)
            }
        }
    }

    private fun read(prefs: Preferences): ReaderSettings = ReaderSettings(
        themeMode = enumOrDefault(prefs[KEY_THEME_MODE], ThemeMode.SYSTEM),
        fontSize = enumOrDefault(prefs[KEY_FONT_SIZE], ReaderFontSize.STANDARD),
        lineSpacing = enumOrDefault(prefs[KEY_LINE_SPACING], ReaderLineSpacing.STANDARD),
        paragraphSpacing = enumOrDefault(prefs[KEY_PARAGRAPH_SPACING], ReaderParagraphSpacing.MEDIUM),
        fontFamily = enumOrDefault(prefs[KEY_FONT_FAMILY], ReaderFontFamily.DEFAULT),
        background = enumOrDefault(prefs[KEY_BACKGROUND], ReaderBackground.PAPER),
        firstLineIndent = prefs[KEY_FIRST_LINE_INDENT] ?: true,
        margin = enumOrDefault(prefs[KEY_MARGIN], ReaderMargin.STANDARD),
        shelfSort = enumOrDefault(prefs[KEY_SHELF_SORT], ShelfSort.RECENT_READ),
        customFontId = prefs[KEY_CUSTOM_FONT_ID]?.takeIf { it > 0L },
        ttsSpeed = enumOrDefault(prefs[KEY_TTS_SPEED], TtsSpeed.NORMAL),
        ttsVoice = prefs[KEY_TTS_VOICE]?.takeIf { it.isNotBlank() },
        brightness = ReaderDimming.normalize(prefs[KEY_BRIGHTNESS] ?: 1f),
        pageTurnAnimation = enumOrDefault(prefs[KEY_PAGE_TURN_ANIMATION], PageTurnAnimation.SLIDE),
        volumeKeyPaging = prefs[KEY_VOLUME_KEY_PAGING] ?: false,
    )

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T =
        raw?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_FONT_SIZE = stringPreferencesKey("font_size")
        val KEY_LINE_SPACING = stringPreferencesKey("line_spacing")
        val KEY_PARAGRAPH_SPACING = stringPreferencesKey("paragraph_spacing")
        val KEY_FONT_FAMILY = stringPreferencesKey("font_family")
        val KEY_BACKGROUND = stringPreferencesKey("background")
        val KEY_FIRST_LINE_INDENT = booleanPreferencesKey("first_line_indent")
        val KEY_MARGIN = stringPreferencesKey("margin")
        val KEY_SHELF_SORT = stringPreferencesKey("shelf_sort")
        val KEY_CUSTOM_FONT_ID = longPreferencesKey("custom_font_id")
        val KEY_DEMO_SOURCE_SEEDED = booleanPreferencesKey("demo_source_seeded")
        val KEY_TTS_SPEED = stringPreferencesKey("tts_speed")
        val KEY_TTS_VOICE = stringPreferencesKey("tts_voice")
        val KEY_BRIGHTNESS = floatPreferencesKey("brightness")
        val KEY_PAGE_TURN_ANIMATION = stringPreferencesKey("page_turn_animation")
        val KEY_VOLUME_KEY_PAGING = booleanPreferencesKey("volume_key_paging")
    }
}
