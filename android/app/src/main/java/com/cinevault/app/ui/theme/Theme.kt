package com.cinevault.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.cinevault.app.data.AccentTheme

data class CineVaultPalette(
    val bg: Color,
    val bgElevated: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val border: Color,
    val text: Color,
    val textDim: Color,
    val textMute: Color,
    val primary: Color,
    val primaryAlt: Color,
    val accent: Color,
    val success: Color = Color(0xFF22C55E),
    val warning: Color = Color(0xFFF59E0B),
    val danger: Color = Color(0xFFEF4444),
    val isDark: Boolean = true
)

val LocalCinePalette = staticCompositionLocalOf { buildPalette(AccentTheme.GOLD, false) }

fun accentPair(accent: AccentTheme): Triple<Color, Color, Color> = when (accent) {
    AccentTheme.GOLD -> Triple(Color(0xFFFFB800), Color(0xFFFF8C42), Color(0xFFA855F7))
    AccentTheme.CYAN -> Triple(Color(0xFF06B6D4), Color(0xFF3B82F6), Color(0xFFA855F7))
    AccentTheme.PURPLE -> Triple(Color(0xFFA855F7), Color(0xFFEC4899), Color(0xFFFFB800))
    AccentTheme.GREEN -> Triple(Color(0xFF22C55E), Color(0xFF84CC16), Color(0xFF06B6D4))
    AccentTheme.RED -> Triple(Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFFFB800))
    AccentTheme.PINK -> Triple(Color(0xFFEC4899), Color(0xFFF472B6), Color(0xFFA855F7))
}

private fun buildPalette(accent: AccentTheme, lightMode: Boolean): CineVaultPalette {
    val (p1, p2, a1) = accentPair(accent)
    return if (lightMode) {
        CineVaultPalette(
            bg = Color(0xFFF6F5FA),
            bgElevated = Color(0xFFFFFFFF),
            surface = Color(0xFFFFFFFF),
            surfaceHigh = Color(0xFFEDEAF5),
            border = Color(0x1A0F0A22),
            text = Color(0xFF140F26),
            textDim = Color(0xFF5A5370),
            textMute = Color(0xFF8A83A1),
            primary = p1,
            primaryAlt = p2,
            accent = a1,
            isDark = false
        )
    } else {
        CineVaultPalette(
            bg = Color(0xFF08060F),
            bgElevated = Color(0xFF100A1E),
            surface = Color(0xFF15102A),
            surfaceHigh = Color(0xFF1E1639),
            border = Color(0x1FFFFFFF),
            text = Color(0xFFFFFFFF),
            textDim = Color(0xFFA7A0C2),
            textMute = Color(0xFF6F6789),
            primary = p1,
            primaryAlt = p2,
            accent = a1,
            isDark = true
        )
    }
}

private val CineTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        fontSize = 28.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        letterSpacing = 0.6.sp
    )
)

@Composable
fun CineVaultTheme(
    accent: AccentTheme = AccentTheme.GOLD,
    lightMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = buildPalette(accent, lightMode)
    val scheme = if (lightMode) {
        lightColorScheme(
            primary = palette.primary,
            secondary = palette.accent,
            background = palette.bg,
            surface = palette.surface,
            surfaceVariant = palette.surfaceHigh,
            onPrimary = Color(0xFF0A0614),
            onBackground = palette.text,
            onSurface = palette.text,
            onSurfaceVariant = palette.textDim,
            error = palette.danger
        )
    } else {
        darkColorScheme(
            primary = palette.primary,
            secondary = palette.accent,
            background = palette.bg,
            surface = palette.surface,
            surfaceVariant = palette.surfaceHigh,
            onPrimary = Color(0xFF0A0614),
            onBackground = palette.text,
            onSurface = palette.text,
            onSurfaceVariant = palette.textDim,
            error = palette.danger
        )
    }

    CompositionLocalProvider(LocalCinePalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = CineTypography,
            content = content
        )
    }
}
