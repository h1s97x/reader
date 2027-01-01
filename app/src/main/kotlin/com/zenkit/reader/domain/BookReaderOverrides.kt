package com.zenkit.reader.domain

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * 单本书的独立阅读设置：覆盖全局设置里的排版、背景、亮度、翻页动画与音量键翻页。
 * 主题模式、书架排序、听书语速/音色等全局项不在覆盖范围内。
 */
data class BookReaderOverrides(
    val fontSize: ReaderFontSize,
    val lineSpacing: ReaderLineSpacing,
    val paragraphSpacing: ReaderParagraphSpacing,
    val fontFamily: ReaderFontFamily,
    val background: ReaderBackground,
    val firstLineIndent: Boolean,
    val margin: ReaderMargin,
    /** null 表示本书使用内置字体族，而非全局选中的自定义字体。 */
    val customFontId: Long?,
    val brightness: Float,
    val pageTurnAnimation: PageTurnAnimation,
    val volumeKeyPaging: Boolean,
) {
    /** 把本书覆盖项叠加到全局设置上，得到实际的阅读样式。 */
    fun applyTo(base: ReaderSettings): ReaderSettings = base.copy(
        fontSize = fontSize,
        lineSpacing = lineSpacing,
        paragraphSpacing = paragraphSpacing,
        fontFamily = fontFamily,
        background = background,
        firstLineIndent = firstLineIndent,
        margin = margin,
        customFontId = customFontId,
        brightness = ReaderDimming.normalize(brightness),
        pageTurnAnimation = pageTurnAnimation,
        volumeKeyPaging = volumeKeyPaging,
    )

    companion object {
        /** 从当前实际生效的设置中提取可覆盖的字段。 */
        fun fromSettings(settings: ReaderSettings): BookReaderOverrides = BookReaderOverrides(
            fontSize = settings.fontSize,
            lineSpacing = settings.lineSpacing,
            paragraphSpacing = settings.paragraphSpacing,
            fontFamily = settings.fontFamily,
            background = settings.background,
            firstLineIndent = settings.firstLineIndent,
            margin = settings.margin,
            customFontId = settings.customFontId,
            brightness = ReaderDimming.normalize(settings.brightness),
            pageTurnAnimation = settings.pageTurnAnimation,
            volumeKeyPaging = settings.volumeKeyPaging,
        )
    }
}

/** 按书独立设置的 JSON 编解码：缺字段或非法值回落默认值，绝不抛异常。 */
object BookReaderOverridesCodec {
    fun encode(overrides: BookReaderOverrides): String = toJson(overrides).toString()

    fun toJson(overrides: BookReaderOverrides): JsonObject = JsonObject().apply {
        addProperty(KEY_FONT_SIZE, overrides.fontSize.name)
        addProperty(KEY_LINE_SPACING, overrides.lineSpacing.name)
        addProperty(KEY_PARAGRAPH_SPACING, overrides.paragraphSpacing.name)
        addProperty(KEY_FONT_FAMILY, overrides.fontFamily.name)
        addProperty(KEY_BACKGROUND, overrides.background.name)
        addProperty(KEY_FIRST_LINE_INDENT, overrides.firstLineIndent)
        addProperty(KEY_MARGIN, overrides.margin.name)
        overrides.customFontId?.let { addProperty(KEY_CUSTOM_FONT_ID, it) }
        addProperty(KEY_BRIGHTNESS, overrides.brightness)
        addProperty(KEY_PAGE_TURN_ANIMATION, overrides.pageTurnAnimation.name)
        addProperty(KEY_VOLUME_KEY_PAGING, overrides.volumeKeyPaging)
    }

    fun decode(raw: String?): BookReaderOverrides? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val element = JsonParser.parseString(raw)
            if (!element.isJsonObject) null else fromJson(element.asJsonObject)
        }.getOrNull()
    }

    fun fromJson(obj: JsonObject): BookReaderOverrides {
        val defaults = BookReaderOverrides.fromSettings(ReaderSettings())
        val fontId = if (obj.has(KEY_CUSTOM_FONT_ID) && obj.get(KEY_CUSTOM_FONT_ID).isJsonPrimitive) {
            val primitive = obj.get(KEY_CUSTOM_FONT_ID).asJsonPrimitive
            if (primitive.isNumber && primitive.asLong > 0L) primitive.asLong else null
        } else {
            null
        }
        return BookReaderOverrides(
            fontSize = enumField(obj, KEY_FONT_SIZE, defaults.fontSize),
            lineSpacing = enumField(obj, KEY_LINE_SPACING, defaults.lineSpacing),
            paragraphSpacing = enumField(obj, KEY_PARAGRAPH_SPACING, defaults.paragraphSpacing),
            fontFamily = enumField(obj, KEY_FONT_FAMILY, defaults.fontFamily),
            background = enumField(obj, KEY_BACKGROUND, defaults.background),
            firstLineIndent = boolField(obj, KEY_FIRST_LINE_INDENT, defaults.firstLineIndent),
            margin = enumField(obj, KEY_MARGIN, defaults.margin),
            customFontId = fontId,
            brightness = floatField(obj, KEY_BRIGHTNESS, defaults.brightness)
                .let(ReaderDimming::normalize),
            pageTurnAnimation = enumField(
                obj,
                KEY_PAGE_TURN_ANIMATION,
                defaults.pageTurnAnimation,
            ),
            volumeKeyPaging = boolField(obj, KEY_VOLUME_KEY_PAGING, defaults.volumeKeyPaging),
        )
    }

    private inline fun <reified T : Enum<T>> enumField(
        obj: JsonObject,
        name: String,
        default: T,
    ): T {
        val element = obj.get(name) ?: return default
        if (!element.isJsonPrimitive || !element.asJsonPrimitive.isString) return default
        val raw = element.asString
        return enumValues<T>().firstOrNull { it.name == raw } ?: default
    }

    private fun boolField(obj: JsonObject, name: String, default: Boolean): Boolean {
        val element = obj.get(name) ?: return default
        if (!element.isJsonPrimitive || !element.asJsonPrimitive.isBoolean) return default
        return element.asBoolean
    }

    private fun floatField(obj: JsonObject, name: String, default: Float): Float {
        val element = obj.get(name) ?: return default
        if (!element.isJsonPrimitive || !element.asJsonPrimitive.isNumber) return default
        return element.asFloat
    }

    private const val KEY_FONT_SIZE = "fontSize"
    private const val KEY_LINE_SPACING = "lineSpacing"
    private const val KEY_PARAGRAPH_SPACING = "paragraphSpacing"
    private const val KEY_FONT_FAMILY = "fontFamily"
    private const val KEY_BACKGROUND = "background"
    private const val KEY_FIRST_LINE_INDENT = "firstLineIndent"
    private const val KEY_MARGIN = "margin"
    private const val KEY_CUSTOM_FONT_ID = "customFontId"
    private const val KEY_BRIGHTNESS = "brightness"
    private const val KEY_PAGE_TURN_ANIMATION = "pageTurnAnimation"
    private const val KEY_VOLUME_KEY_PAGING = "volumeKeyPaging"
}
