package dev.andre.nutritionist.android.ui.screens.airecipe

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens

/** Цвета окна генерации: тёмные взяты из макета, светлые — из темы приложения. */
internal object AiPalette {
    val sheet: Color @Composable get() = pick(Color(0xFF12151E), MaterialTheme.colorScheme.surface)
    val card: Color @Composable get() = pick(Color(0xFF161923), MaterialTheme.colorScheme.surfaceContainerLow)
    val control: Color @Composable get() = pick(Color(0xFF10131A), MaterialTheme.colorScheme.surfaceContainer)
    val chip: Color @Composable get() = pick(Color(0xFF1C2130), MaterialTheme.colorScheme.surfaceContainerHigh)
    val roundButton: Color @Composable get() = pick(Color(0xFF1B1F2B), MaterialTheme.colorScheme.surfaceContainerHigh)
    val track: Color @Composable get() = pick(Color(0xFF282D39), MaterialTheme.colorScheme.surfaceContainerHighest)
    val handle: Color @Composable get() = pick(Color(0xFF334155), MaterialTheme.colorScheme.outlineVariant)

    val accent: Color @Composable get() = pick(Color(0xFF00F5A0), FitThemeTokens.colors.emeraldAccent)
    val accentEnd: Color @Composable get() = pick(Color(0xFF00D680), FitThemeTokens.colors.emeraldAccent)
    val onAccent: Color @Composable get() = pick(Color(0xFF020617), Color.White)
    val cyan: Color @Composable get() = pick(Color(0xFF22D3EE), Color(0xFF0E7490))
    val amber: Color @Composable get() = pick(Color(0xFFFBBF24), Color(0xFFB45309))

    val title: Color @Composable get() = pick(Color.White, MaterialTheme.colorScheme.onSurface)
    val text: Color @Composable get() = pick(Color(0xFFE2E8F0), MaterialTheme.colorScheme.onSurface)
    val softText: Color @Composable get() = pick(Color(0xFFCBD5E1), MaterialTheme.colorScheme.onSurfaceVariant)
    val muted: Color @Composable get() = pick(Color(0xFF94A3B8), MaterialTheme.colorScheme.onSurfaceVariant)
    val mutedDim: Color @Composable get() = pick(Color(0xFF64748B), MaterialTheme.colorScheme.onSurfaceVariant)
    val error: Color @Composable get() = pick(Color(0xFFFCA5A5), MaterialTheme.colorScheme.error)

    val hairline: Color @Composable get() = pick(Color(0x0FFFFFFF), MaterialTheme.colorScheme.outlineVariant)
    val outline: Color @Composable get() = pick(Color(0x0DFFFFFF), MaterialTheme.colorScheme.outlineVariant)
    val strongOutline: Color @Composable get() = pick(Color(0x1AFFFFFF), MaterialTheme.colorScheme.outlineVariant)

    val noticeText: Color @Composable get() = pick(Color(0xFFFDE68A), Color(0xFF713F12))
    val noticeSurface: Color @Composable get() = pick(Color(0xFF2A2314), Color(0xFFFEF9C3))
    val noticeOutline: Color @Composable get() = pick(Color(0xFF854D0E), Color(0xFFEAB308))

    @Composable
    private fun pick(dark: Color, light: Color): Color = if (FitThemeTokens.colors.isDark) dark else light
}
