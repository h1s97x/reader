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

/** 翻页动画：点按翻页与音量键翻页生效，手势滑动始终跟手拖动。 */
enum class PageTurnAnimation(val label: String) {
    NONE("无动画"),
    SLIDE("平移"),
    FADE("淡入淡出"),
}

/** 应用内亮度遮罩与亮度值的换算：阅读页亮度范围 30%–100%，低于 100% 时叠加黑色遮罩。 */
object ReaderDimming {
    const val MIN_BRIGHTNESS = 0.3f
    const val MAX_BRIGHTNESS = 1f
    private const val MAX_SCRIM_ALPHA = 0.6f

    /** 合法亮度范围裁剪，非法值（NaN 或越界）回落到 100%。 */
    fun normalize(brightness: Float): Float {
        if (brightness.isNaN()) return MAX_BRIGHTNESS
        return brightness.coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
    }

    /** 由亮度换算黑色遮罩透明度：100% 不遮罩，30% 叠 0.6 黑色。 */
    fun scrimAlpha(brightness: Float): Float {
        val clamped = normalize(brightness)
        return ((MAX_BRIGHTNESS - clamped) / (MAX_BRIGHTNESS - MIN_BRIGHTNESS)) * MAX_SCRIM_ALPHA
    }

    /** 亮度显示百分比。 */
    fun percent(brightness: Float): Int = (normalize(brightness) * 100).toInt()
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
    /** 阅读页亮度（0.3–1.0），通过黑色遮罩实现，不改系统屏幕亮度。 */
    val brightness: Float = 1f,
    /** 翻页动画。 */
    val pageTurnAnimation: PageTurnAnimation = PageTurnAnimation.SLIDE,
    /** 是否允许在阅读页用音量键翻页。 */
    val volumeKeyPaging: Boolean = false,
)
