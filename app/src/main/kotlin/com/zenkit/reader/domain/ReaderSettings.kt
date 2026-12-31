package com.zenkit.reader.domain

import com.zenkit.reader.domain.tts.TtsSpeed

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

/** 行距档位：行高 = 字号 × 倍数。 */
enum class ReaderLineSpacing(val label: String, val multiplier: Float) {
    COMPACT("紧凑", 1.5f),
    STANDARD("标准", 1.8f),
    RELAXED("宽松", 2.1f),
}

/** 段间距档位（dp）。 */
enum class ReaderParagraphSpacing(val label: String, val dp: Float) {
    NONE("无", 0f),
    SMALL("小", 8f),
    MEDIUM("中", 14f),
    LARGE("大", 22f),
}

/** 正文字体族（使用系统内置通用字体，不打包字体文件）。 */
enum class ReaderFontFamily(val label: String) {
    DEFAULT("默认"),
    SERIF("衬线"),
    SANS("无衬线"),
    MONOSPACE("等宽"),
}

/** 阅读页纸质背景。 */
enum class ReaderBackground(val label: String) {
    PAPER("纸白"),
    WARM("暖黄"),
    GREEN("护眼绿"),
    GRAY("浅灰"),
}

/** 阅读页左右页边距。 */
enum class ReaderMargin(val label: String, val horizontalDp: Float) {
    NARROW("窄", 14f),
    STANDARD("标准", 22f),
    WIDE("宽", 30f),
}

/** 通过 DataStore Preferences 持久化的设置，默认值即首次安装时的排版。 */
data class ReaderSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val fontSize: ReaderFontSize = ReaderFontSize.STANDARD,
    val lineSpacing: ReaderLineSpacing = ReaderLineSpacing.STANDARD,
    val paragraphSpacing: ReaderParagraphSpacing = ReaderParagraphSpacing.MEDIUM,
    val fontFamily: ReaderFontFamily = ReaderFontFamily.DEFAULT,
    val background: ReaderBackground = ReaderBackground.PAPER,
    val firstLineIndent: Boolean = true,
    val margin: ReaderMargin = ReaderMargin.STANDARD,
    val shelfSort: ShelfSort = ShelfSort.RECENT_READ,
    /** 选中的自定义字体 id；null 表示使用内置字体族。 */
    val customFontId: Long? = null,
    /** 听书语速档位。 */
    val ttsSpeed: TtsSpeed = TtsSpeed.NORMAL,
    /** 听书音色（系统语音引擎的音色名）；null 表示跟随系统默认。 */
    val ttsVoice: String? = null,
)
