package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Rhylotic's colour tokens (DESIGN.md §3). Each theme is its own atmosphere:
 * Paper (warm ivory, ink-black, oxblood), Ink (fountain-pen blue-black, parchment, sepia)
 * and Night garden (deep moss, lamplight amber, grain and vignette).
 */
@Immutable
data class RhyPalette(
    val name: String,
    val dark: Boolean,
    /** The window behind everything. */
    val canvas: Color,
    /** A sheet of paper laid on the canvas. */
    val page: Color,
    /** Cards and anything lifted toward the reader. */
    val raised: Color,
    /** Wells: text fields, unselected chips, tracks. */
    val sunken: Color,
    val ink: Color,
    val inkSoft: Color,
    val inkFaint: Color,
    val accent: Color,
    val onAccent: Color,
    /** Selection, current match, highlighted pills. */
    val accentWash: Color,
    /** Text on accentWash. */
    val accentDeep: Color,
    val forest: Color,
    val forestWash: Color,
    val gilt: Color,
    val giltWash: Color,
    val danger: Color,
    val dangerWash: Color,
    /** Shadow colour for the soft layered shadow (light themes). */
    val shadow: Color,
    /** Top-edge highlight for luminous edges (dark themes). */
    val edgeLight: Color,
    /** Grain strength, 0–1 (DESIGN.md §4). */
    val grain: Float,
    /** Corner darkening for the vignette, 0 for none. */
    val vignette: Float,
)

val PaperPalette = RhyPalette(
    name = "Paper", dark = false,
    canvas = Color(0xFFF3ECDF), page = Color(0xFFFAF5EA), raised = Color(0xFFFFFCF5), sunken = Color(0xFFEAE1D1),
    ink = Color(0xFF1D1A15), inkSoft = Color(0xFF5E554A), inkFaint = Color(0xFF9A8F80),
    accent = Color(0xFF7B2C30), onAccent = Color(0xFFFCF3EC), accentWash = Color(0xFFF0DCD6), accentDeep = Color(0xFF4E1519),
    forest = Color(0xFF2F5040), forestWash = Color(0xFFDDE7DD),
    gilt = Color(0xFFA27A32), giltWash = Color(0xFFF2E6C9),
    danger = Color(0xFF9C3225), dangerWash = Color(0xFFF6DCD5),
    shadow = Color(0xFF3A2A1A), edgeLight = Color(0x00FFFFFF),
    grain = 0.025f, vignette = 0f,
)

val InkPalette = RhyPalette(
    name = "Ink", dark = true,
    canvas = Color(0xFF0E131B), page = Color(0xFF141B26), raised = Color(0xFF1A2230), sunken = Color(0xFF0A0F16),
    ink = Color(0xFFE9E3D5), inkSoft = Color(0xFFA79F8F), inkFaint = Color(0xFF616878),
    accent = Color(0xFFD2A576), onAccent = Color(0xFF1E140A), accentWash = Color(0xFF3A2C1F), accentDeep = Color(0xFFF2D6B6),
    forest = Color(0xFF8FB59C), forestWash = Color(0xFF1E3027),
    gilt = Color(0xFFC9A45C), giltWash = Color(0xFF3A3020),
    danger = Color(0xFFF0A090), dangerWash = Color(0xFF4A2019),
    shadow = Color(0xFF000000), edgeLight = Color(0x12FFFFFF),
    grain = 0.03f, vignette = 0.12f,
)

val NightGardenPalette = RhyPalette(
    name = "Night garden", dark = true,
    canvas = Color(0xFF0B130F), page = Color(0xFF111B15), raised = Color(0xFF17231C), sunken = Color(0xFF070E0A),
    ink = Color(0xFFE8E4D2), inkSoft = Color(0xFFA7AE9B), inkFaint = Color(0xFF5F6C62),
    accent = Color(0xFFE3A94E), onAccent = Color(0xFF1F1404), accentWash = Color(0xFF3A2B12), accentDeep = Color(0xFFF7DCAA),
    forest = Color(0xFF9BBE84), forestWash = Color(0xFF1D2E1F),
    gilt = Color(0xFFD9B160), giltWash = Color(0xFF382D16),
    danger = Color(0xFFF0A090), dangerWash = Color(0xFF4A2019),
    shadow = Color(0xFF000000), edgeLight = Color(0x10FFF3D6),
    grain = 0.034f, vignette = 0.32f,
)

val LocalRhyPalette = staticCompositionLocalOf { PaperPalette }

/** Material's colour roles filled from the palette, so every Material part speaks the same language. */
internal fun RhyPalette.scheme(): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent, onPrimary = onAccent, primaryContainer = accentWash, onPrimaryContainer = accentDeep,
        inversePrimary = accent,
        secondary = forest, onSecondary = if (dark) canvas else page, secondaryContainer = forestWash, onSecondaryContainer = if (dark) forest else Color(0xFF1C3328),
        tertiary = gilt, onTertiary = if (dark) canvas else page, tertiaryContainer = giltWash, onTertiaryContainer = if (dark) Color(0xFFF1DDA8) else Color(0xFF4A3510),
        background = canvas, onBackground = ink,
        surface = canvas, onSurface = ink, surfaceTint = Color.Transparent,
        surfaceVariant = sunken, onSurfaceVariant = inkSoft,
        surfaceBright = raised, surfaceDim = sunken,
        surfaceContainerLowest = if (dark) sunken else raised,
        surfaceContainerLow = page,
        surfaceContainer = if (dark) page else Color(0xFFF6F0E4),
        surfaceContainerHigh = if (dark) raised else Color(0xFFEFE7D9),
        surfaceContainerHighest = if (dark) lift(raised, 0.05f) else sunken,
        inverseSurface = ink, inverseOnSurface = canvas,
        outline = inkFaint, outlineVariant = if (dark) inkFaint.copy(alpha = 0.35f) else Color(0xFFE0D6C4),
        error = danger, onError = if (dark) canvas else Color.White, errorContainer = dangerWash, onErrorContainer = if (dark) danger else Color(0xFF4A120A),
        scrim = if (dark) Color.Black else Color(0xFF2A1E12),
    )
}

/** A colour nudged toward white, for one more step of elevation in dark themes. */
internal fun lift(c: Color, by: Float) = Color(
    red = c.red + (1f - c.red) * by, green = c.green + (1f - c.green) * by, blue = c.blue + (1f - c.blue) * by, alpha = c.alpha,
)
