package com.example.casiobortman.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ZoroDarkColorScheme = darkColorScheme(
    primary = ZoroEmerald,
    onPrimary = Color(0xFF061B10),
    primaryContainer = Color(0xFF13442C),
    onPrimaryContainer = Color(0xFFBDF5D5),

    secondary = KatanaGold,
    onSecondary = Color(0xFF241A03),
    secondaryContainer = Color(0xFF3C2E10),
    onSecondaryContainer = Color(0xFFFFE7A8),

    tertiary = EnmaRemViolet,
    onTertiary = Color(0xFF1E1038),
    tertiaryContainer = Color(0xFF2D1E52),
    onTertiaryContainer = Color(0xFFE4D6FF),

    background = Color.Transparent,
    onBackground = IvoryTextPrimary,

    surface = ZoroFrostedCard,
    onSurface = IvoryTextPrimary,
    surfaceVariant = ZoroFrostedSurfaceInner,
    onSurfaceVariant = IvoryTextSecondary,
    surfaceContainerLowest = ZoroFrostedCard,
    surfaceContainerLow = ZoroFrostedCard,
    surfaceContainer = ZoroFrostedCardElevated,
    surfaceContainerHigh = ZoroDialogSurface,
    surfaceContainerHighest = Color(0xEB151E2E),

    outline = KatanaGoldBorder,
    outlineVariant = Color(0x333A4A63),

    error = CrimsonSashRed,
    onError = Color(0xFF2A0505),
    errorContainer = Color(0x595C1616),
    onErrorContainer = Color(0xFFFFDAD6)
)

/**
 * Forces the dark Roronoa Zoro theme consistently across all Android versions so Material dynamic
 * wallpaper colors never clash with the Zoro wallpaper and Casio Life Log visualizations.
 */
@Composable
fun CasioBortmanTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ZoroDarkColorScheme,
        typography = Typography,
        content = content
    )
}
