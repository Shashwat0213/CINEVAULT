package com.cinevault.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class CvColors(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val text: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val primary: Color,
    val onPrimary: Color,
    val success: Color,
    val danger: Color,
    val info: Color
)

private val DarkCvColors = CvColors(
    isDark = true,
    bg = Color(0xFF0A0F18),
    surface = Color(0xFF121A26),
    surfaceElevated = Color(0xFF1B2536),
    border = Color(0x1EFFFFFF),
    text = Color(0xFFF4F8FC),
    textSecondary = Color(0xFF9FB0C7),
    textMuted = Color(0xFF64758B),
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF061522),
    success = Color(0xFF22C55E),
    danger = Color(0xFFEF4444),
    info = Color(0xFF7DD3FC)
)

private val LightCvColors = CvColors(
    isDark = false,
    bg = Color(0xFFF3F7FC),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFE7EFF8),
    border = Color(0x140F172A),
    text = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF7C8DA3),
    primary = Color(0xFF0284C7),
    onPrimary = Color(0xFFFFFFFF),
    success = Color(0xFF16A34A),
    danger = Color(0xFFDC2626),
    info = Color(0xFF0EA5E9)
)

val LocalCvColors = staticCompositionLocalOf { DarkCvColors }

private val CvTypography = Typography(
    headlineLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 19.sp),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp)
)

@Composable
fun CineVaultTheme(
    themeMode: String = "system",
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val cv = if (isDark) DarkCvColors else LightCvColors
    val m3Scheme = if (isDark) {
        darkColorScheme(
            primary = cv.primary,
            onPrimary = cv.onPrimary,
            background = cv.bg,
            onBackground = cv.text,
            surface = cv.surface,
            onSurface = cv.text,
            surfaceVariant = cv.surfaceElevated,
            onSurfaceVariant = cv.textSecondary,
            outline = cv.border,
            error = cv.danger
        )
    } else {
        lightColorScheme(
            primary = cv.primary,
            onPrimary = cv.onPrimary,
            background = cv.bg,
            onBackground = cv.text,
            surface = cv.surface,
            onSurface = cv.text,
            surfaceVariant = cv.surfaceElevated,
            onSurfaceVariant = cv.textSecondary,
            outline = cv.border,
            error = cv.danger
        )
    }

    CompositionLocalProvider(LocalCvColors provides cv) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = CvTypography,
            content = content
        )
    }
}
