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
    val hairline: Color,
    val scrim: Color,
    val snackbar: Color,
    val onSnackbar: Color,
    val paper: Color,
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
    hairline = Color(0x12000000),
    scrim = Color(0x59000000),
    snackbar = Color(0xFF2C2C30),
    onSnackbar = Color(0xFFFFFFFF),
    paper = Color(0xFFF6F4EF),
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
    hairline = Color(0x1FFFFFFF),
    scrim = Color(0x99000000),
    snackbar = Color(0xFFEDEDF0),
    onSnackbar = Color(0xFF1A1A1C),
    paper = Color(0xFF17171A),
)

val LocalReaderPalette = staticCompositionLocalOf { lightReaderPalette() }

object ReaderShapes {
    val Pill = RoundedCornerShape(50)
    val Panel = RoundedCornerShape(22.dp)
    val Control = RoundedCornerShape(16.dp)
    val Cover = RoundedCornerShape(10.dp)
    val Chip = RoundedCornerShape(12.dp)
}

private val ReaderTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 32.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 23.sp,
        lineHeight = 29.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 22.sp,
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
