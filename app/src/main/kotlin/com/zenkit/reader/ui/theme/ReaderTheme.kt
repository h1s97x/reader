package com.zenkit.reader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.common.designsystem.ZenKitColors
import com.zenkit.common.designsystem.ZenKitTheme
import com.zenkit.reader.domain.ReaderBackground

data class ReaderPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val onAccentSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val outline: Color,
    val hairline: Color,
    val scrim: Color,
    val snackbar: Color,
    val onSnackbar: Color,
    val paper: Color,
    /** 在线内容的识别色：与本地书籍的暖色强调区分。 */
    val online: Color,
    val onlineSoft: Color,
    val onOnlineSoft: Color,
)

fun lightReaderPalette(): ReaderPalette = ReaderPalette(
    isDark = false,
    background = ZenKitColors.LightBackground,
    surface = ZenKitColors.LightSurface,
    surfaceAlt = Color(0xFFEDEDEF),
    text = ZenKitColors.LightText,
    muted = Color(0xFF86868B),
    accent = ZenKitColors.Accent,
    onAccent = ZenKitColors.OnAccent,
    accentSoft = Color(0xFFFFF0E1),
    onAccentSoft = Color(0xFFB45200),
    danger = Color(0xFFE0453C),
    dangerSoft = Color(0xFFFDECEA),
    outline = Color(0xFFE2E1E5),
    hairline = Color(0x12000000),
    scrim = Color(0x59000000),
    snackbar = Color(0xFF2C2C30),
    onSnackbar = Color(0xFFFFFFFF),
    paper = Color(0xFFF6F4EF),
    online = Color(0xFF2B7A6C),
    onlineSoft = Color(0xFFE2F1ED),
    onOnlineSoft = Color(0xFF1F5E53),
)

fun darkReaderPalette(): ReaderPalette = ReaderPalette(
    isDark = true,
    background = ZenKitColors.DarkBackground,
    surface = ZenKitColors.DarkSurface,
    surfaceAlt = Color(0xFF333338),
    text = ZenKitColors.DarkText,
    muted = Color(0xFF9A9AA0),
    accent = ZenKitColors.DarkAccent,
    onAccent = ZenKitColors.OnAccent,
    accentSoft = Color(0xFF3A2717),
    onAccentSoft = Color(0xFFFFB877),
    danger = Color(0xFFFF6B61),
    dangerSoft = Color(0xFF3A1F1D),
    outline = Color(0xFF3A3A40),
    hairline = Color(0x1FFFFFFF),
    scrim = Color(0x99000000),
    snackbar = Color(0xFFEDEDF0),
    onSnackbar = Color(0xFF1A1A1C),
    paper = Color(0xFF17171A),
    online = Color(0xFF6EC4B2),
    onlineSoft = Color(0xFF1C332E),
    onOnlineSoft = Color(0xFF9EDCCE),
)

val LocalReaderPalette = staticCompositionLocalOf { lightReaderPalette() }

/** 阅读页纸质配色：背景 / 正文 / 次要文字，随深色模式与背景主题变化。 */
data class ReaderPaperColors(
    val background: Color,
    val text: Color,
    val muted: Color,
)

fun readerPaperColors(background: ReaderBackground, isDark: Boolean): ReaderPaperColors =
    when (background) {
        ReaderBackground.PAPER -> if (isDark) {
            ReaderPaperColors(Color(0xFF17171A), Color(0xFFEDEDF0), Color(0xFF9A9AA0))
        } else {
            ReaderPaperColors(Color(0xFFF6F4EF), Color(0xFF1A1A1C), Color(0xFF86868B))
        }
        ReaderBackground.WARM -> if (isDark) {
            ReaderPaperColors(Color(0xFF2A241B), Color(0xFFE9DFCD), Color(0xFFAA9C85))
        } else {
            ReaderPaperColors(Color(0xFFF4EAD6), Color(0xFF3B3226), Color(0xFF8B7C66))
        }
        ReaderBackground.GREEN -> if (isDark) {
            ReaderPaperColors(Color(0xFF1C2A20), Color(0xFFD8E6D8), Color(0xFF93A795))
        } else {
            ReaderPaperColors(Color(0xFFDDEBDD), Color(0xFF243326), Color(0xFF687D69))
        }
        ReaderBackground.GRAY -> if (isDark) {
            ReaderPaperColors(Color(0xFF202024), Color(0xFFE3E3E8), Color(0xFF98989F))
        } else {
            ReaderPaperColors(Color(0xFFE9E9EC), Color(0xFF26262A), Color(0xFF75757C))
        }
    }

object ReaderShapes {
    val Pill = RoundedCornerShape(50)
    val Sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val Panel = RoundedCornerShape(24.dp)
    val Card = RoundedCornerShape(18.dp)
    val Control = RoundedCornerShape(14.dp)
    val Field = RoundedCornerShape(16.dp)
    val Cover = RoundedCornerShape(12.dp)
    val Chip = RoundedCornerShape(10.dp)
}

/** 间距刻度：4 的倍数，页面水平留白统一使用 [screen]。 */
object ReaderSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 28.dp
    val screen = 20.dp
}

/** 动效时长（毫秒）：展开 / 收起控制层与面板使用 base，轻量反馈使用 fast。 */
object ReaderMotion {
    const val FAST = 120
    const val BASE = 220
    const val SLOW = 320
}

private val ReaderTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 21.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
    ),
)

@Composable
fun ReaderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    ZenKitTheme(darkTheme = darkTheme) {
        val palette = if (darkTheme) darkReaderPalette() else lightReaderPalette()
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme,
            typography = ReaderTypography,
        ) {
            CompositionLocalProvider(
                LocalReaderPalette provides palette,
                content = content,
            )
        }
    }
}
