package com.zenkit.reader.domain

/** 应用主题模式。 */
enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色"),
}

/** 阅读页正文字号档位。 */
enum class ReaderFontSize(val label: String, val bodySp: Float) {
    SMALL("小", 15f),
    STANDARD("标准", 18f),
    LARGE("大", 21f),
    EXTRA_LARGE("特大", 25f),
}

/** 通过 DataStore Preferences 持久化的设置。 */
data class ReaderSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val fontSize: ReaderFontSize = ReaderFontSize.STANDARD,
    val shelfSort: ShelfSort = ShelfSort.RECENT_READ,
)
