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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
    val accentAlt: Color = Color(0xFFEC4899),
    val cardRadius: Dp = 16.dp,
    val glowTopLeft: Color = Color(0xFFA855F7),
    val glowTopRight: Color = Color(0xFFFFB800),
    val glowBottom: Color = Color(0xFFEC4899),
    val success: Color = Color(0xFF22C55E),
    val warning: Color = Color(0xFFF59E0B),
    val danger: Color = Color(0xFFEF4444),
    val isDark: Boolean = true,
    val theme: AccentTheme = AccentTheme.GOLD
)

val LocalCinePalette = staticCompositionLocalOf { buildPalette(AccentTheme.GOLD, false) }

fun accentPair(accent: AccentTheme): Triple<Color, Color, Color> = when (accent) {
    AccentTheme.GOLD -> Triple(Color(0xFFFFB800), Color(0xFFFF8C42), Color(0xFFA855F7))
    AccentTheme.CYAN -> Triple(Color(0xFF06B6D4), Color(0xFF3B82F6), Color(0xFF8B5CF6))
    AccentTheme.PURPLE -> Triple(Color(0xFFA855F7), Color(0xFFEC4899), Color(0xFFF472B6))
    AccentTheme.GREEN -> Triple(Color(0xFF22C55E), Color(0xFF84CC16), Color(0xFF14B8A6))
    AccentTheme.RED -> Triple(Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFF43F5E))
    AccentTheme.PINK -> Triple(Color(0xFFEC4899), Color(0xFFF472B6), Color(0xFFA855F7))
    AccentTheme.TOKYO -> Triple(Color(0xFF00F0FF), Color(0xFFFF00E5), Color(0xFFFF00E5))
    AccentTheme.PAPER -> Triple(Color(0xFFC9452C), Color(0xFF8B1E1E), Color(0xFF2C5F5D))
    AccentTheme.VHS -> Triple(Color(0xFFFF006E), Color(0xFF8338EC), Color(0xFF3A86FF))
    AccentTheme.EMERALD -> Triple(Color(0xFFD4AF37), Color(0xFFB8860B), Color(0xFF0E7C5A))
}

private fun buildPalette(accent: AccentTheme, lightMode: Boolean): CineVaultPalette {
    val (p1, p2, a1) = accentPair(accent)

    // Special themes from styles/custom.css carry their own authentic surfaces & moods
    return when (accent) {
        AccentTheme.TOKYO -> CineVaultPalette(
            bg = Color(0xFF050510),
            bgElevated = Color(0xFF09091A),
            surface = Color(0xFF0A0A1F),
            surfaceHigh = Color(0xFF12122E),
            border = Color(0x2600F0FF),
            text = Color(0xFFE8F7FF),
            textDim = Color(0xFF7A94A8),
            textMute = Color(0xFF4F667A),
            primary = p1,
            primaryAlt = p2,
            accent = a1,
            accentAlt = Color(0xFF00F0FF),
            cardRadius = 6.dp,
            glowTopLeft = Color(0xFFFF00E5),
            glowTopRight = Color(0xFF00F0FF),
            glowBottom = Color(0xFFFF00E5),
            isDark = true,
            theme = accent
        )

        AccentTheme.PAPER -> CineVaultPalette(
            bg = Color(0xFFF5F1E8),
            bgElevated = Color(0xFFFAF7F0),
            surface = Color(0xFFFFFFFF),
            surfaceHigh = Color(0xFFEDE7DA),
            border = Color(0x1F000000),
            text = Color(0xFF1A1A1A),
            textDim = Color(0xFF555555),
            textMute = Color(0xFF888888),
            primary = p1,
            primaryAlt = p2,
            accent = a1,
            accentAlt = Color(0xFFC9452C),
            cardRadius = 3.dp,
            glowTopLeft = Color(0xFFC9452C),
            glowTopRight = Color(0xFF2C5F5D),
            glowBottom = Color(0xFFC9452C),
            isDark = false,
            theme = accent
        )

        AccentTheme.VHS -> CineVaultPalette(
            bg = Color(0xFF16062B),
            bgElevated = Color(0xFF1B0835),
            surface = Color(0xFF200B3F),
            surfaceHigh = Color(0xFF2A1250),
            border = Color(0x40FF006E),
            text = Color(0xFFFFF0FF),
            textDim = Color(0xFFC899FF),
            textMute = Color(0xFF8F65C4),
            primary = p1,
            primaryAlt = p2,
            accent = a1,
            accentAlt = Color(0xFFFFBE0B),
            cardRadius = 4.dp,
            glowTopLeft = Color(0xFF8338EC),
            glowTopRight = Color(0xFF3A86FF),
            glowBottom = Color(0xFFFF006E),
            isDark = true,
            theme = accent
        )

        AccentTheme.EMERALD -> CineVaultPalette(
            bg = Color(0xFF08130F),
            bgElevated = Color(0xFF0B1A14),
            surface = Color(0xFF0F2019),
            surfaceHigh = Color(0xFF142A20),
            border = Color(0x2ED4AF37),
            text = Color(0xFFF4F1E6),
            textDim = Color(0xFF8FA896),
            textMute = Color(0xFF607868),
            primary = p1,
            primaryAlt = p2,
            accent = a1,
            accentAlt = Color(0xFFD4AF37),
            cardRadius = 8.dp,
            glowTopLeft = Color(0xFFD4AF37),
            glowTopRight = Color(0xFF0E7C5A),
            glowBottom = Color(0xFF0E7C5A),
            isDark = true,
            theme = accent
        )

        else -> {
            if (lightMode) {
                CineVaultPalette(
                    bg = Color(0xFFF5F3FB),
                    bgElevated = Color(0xFFFFFFFF),
                    surface = Color(0xFFFFFFFF),
                    surfaceHigh = Color(0xFFEDEAF5),
                    border = Color(0x1A0F0A22),
                    text = Color(0xFF0F0824),
                    textDim = Color(0xFF5A5070),
                    textMute = Color(0xFF8F85AB),
                    primary = p1,
                    primaryAlt = p2,
                    accent = a1,
                    glowTopLeft = a1,
                    glowTopRight = p1,
                    glowBottom = Color(0xFFEC4899),
                    isDark = false,
                    theme = accent
                )
            } else {
                CineVaultPalette(
                    bg = Color(0xFF08060F),
                    bgElevated = Color(0xFF100A1E),
                    surface = Color(0xFF15102A),
                    surfaceHigh = Color(0xFF1D1538),
                    border = Color(0x1FFFFFFF),
                    text = Color(0xFFFFFFFF),
                    textDim = Color(0xFFA39BBF),
                    textMute = Color(0xFF6F6789),
                    primary = p1,
                    primaryAlt = p2,
                    accent = a1,
                    glowTopLeft = a1,
                    glowTopRight = p1,
                    glowBottom = Color(0xFFEC4899),
                    isDark = true,
                    theme = accent
                )
            }
        }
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
    val onPrimaryColor = if (accent == AccentTheme.PAPER || accent == AccentTheme.VHS) Color.White else Color(0xFF0A0614)
    val scheme = if (!palette.isDark) {
        lightColorScheme(
            primary = palette.primary,
            secondary = palette.accent,
            background = palette.bg,
            surface = palette.surface,
            surfaceVariant = palette.surfaceHigh,
            onPrimary = onPrimaryColor,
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
            onPrimary = onPrimaryColor,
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
