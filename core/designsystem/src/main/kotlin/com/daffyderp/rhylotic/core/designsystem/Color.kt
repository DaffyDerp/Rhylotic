package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/*
 * Each palette is designed on its own rather than derived by inverting another.
 * Light ("Paper") is warm off-white with moss-green ink accents; "Ink" is a
 * cool charcoal with sage accents; "Night garden" is deep green-black with
 * pale lichen accents. Contrast for body text is at least 7:1 in every palette.
 */

internal val PaperScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF2F4A3A),
    onPrimary = Color(0xFFF7F3EA),
    primaryContainer = Color(0xFFDCE6D9),
    onPrimaryContainer = Color(0xFF15261C),
    secondary = Color(0xFF8A4B3A),
    onSecondary = Color(0xFFFFF8F3),
    secondaryContainer = Color(0xFFF2DDD3),
    onSecondaryContainer = Color(0xFF3A1A10),
    tertiary = Color(0xFF8C6A22),
    onTertiary = Color(0xFFFFFBF2),
    tertiaryContainer = Color(0xFFF1E3C0),
    onTertiaryContainer = Color(0xFF2E2205),
    background = Color(0xFFF8F5EE),
    onBackground = Color(0xFF23221F),
    surface = Color(0xFFF8F5EE),
    onSurface = Color(0xFF23221F),
    surfaceVariant = Color(0xFFEAE5DA),
    onSurfaceVariant = Color(0xFF55514A),
    surfaceContainerLowest = Color(0xFFFFFFFC),
    surfaceContainerLow = Color(0xFFF3EFE6),
    surfaceContainer = Color(0xFFEEE9DF),
    surfaceContainerHigh = Color(0xFFE8E3D8),
    surfaceContainerHighest = Color(0xFFE2DCD0),
    outline = Color(0xFF8A847A),
    outlineVariant = Color(0xFFD4CDC0),
    error = Color(0xFFA2382B),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF7DAD4),
    onErrorContainer = Color(0xFF410C05),
)

internal val InkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFF9DB8A2),
    onPrimary = Color(0xFF13261A),
    primaryContainer = Color(0xFF2C3E31),
    onPrimaryContainer = Color(0xFFD5E6D6),
    secondary = Color(0xFFE0A897),
    onSecondary = Color(0xFF3D1A10),
    secondaryContainer = Color(0xFF55302A),
    onSecondaryContainer = Color(0xFFF7DCD2),
    tertiary = Color(0xFFD8BE7E),
    onTertiary = Color(0xFF2E2205),
    tertiaryContainer = Color(0xFF4A3B15),
    onTertiaryContainer = Color(0xFFF3E2B8),
    background = Color(0xFF16181C),
    onBackground = Color(0xFFE8E4DA),
    surface = Color(0xFF16181C),
    onSurface = Color(0xFFE8E4DA),
    surfaceVariant = Color(0xFF2A2D33),
    onSurfaceVariant = Color(0xFFB9B4A9),
    surfaceContainerLowest = Color(0xFF111316),
    surfaceContainerLow = Color(0xFF1B1E22),
    surfaceContainer = Color(0xFF1F2227),
    surfaceContainerHigh = Color(0xFF262A30),
    surfaceContainerHighest = Color(0xFF2E3238),
    outline = Color(0xFF7D7A73),
    outlineVariant = Color(0xFF3B3E44),
    error = Color(0xFFF2A094),
    onError = Color(0xFF4A120A),
    errorContainer = Color(0xFF6B2419),
    onErrorContainer = Color(0xFFFFDAD3),
)

internal val NightGardenScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFB9C99A),
    onPrimary = Color(0xFF1F2A0E),
    primaryContainer = Color(0xFF34412A),
    onPrimaryContainer = Color(0xFFDDE8C6),
    secondary = Color(0xFFD3B3D9),
    onSecondary = Color(0xFF34203A),
    secondaryContainer = Color(0xFF4B3651),
    onSecondaryContainer = Color(0xFFF2DCF6),
    tertiary = Color(0xFF9ECBC4),
    onTertiary = Color(0xFF0E2F2B),
    tertiaryContainer = Color(0xFF244440),
    onTertiaryContainer = Color(0xFFCDEAE5),
    background = Color(0xFF0F1513),
    onBackground = Color(0xFFE3E8DF),
    surface = Color(0xFF0F1513),
    onSurface = Color(0xFFE3E8DF),
    surfaceVariant = Color(0xFF26302B),
    onSurfaceVariant = Color(0xFFB3BDB4),
    surfaceContainerLowest = Color(0xFF0A0F0D),
    surfaceContainerLow = Color(0xFF141B18),
    surfaceContainer = Color(0xFF18201C),
    surfaceContainerHigh = Color(0xFF1F2823),
    surfaceContainerHighest = Color(0xFF27312C),
    outline = Color(0xFF76817A),
    outlineVariant = Color(0xFF34403A),
    error = Color(0xFFF2A094),
    onError = Color(0xFF4A120A),
    errorContainer = Color(0xFF6B2419),
    onErrorContainer = Color(0xFFFFDAD3),
)
