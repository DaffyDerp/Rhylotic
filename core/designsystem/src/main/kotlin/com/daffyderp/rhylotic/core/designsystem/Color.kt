package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Rhylotic's colour tokens (DESIGN.md §3). Each theme is its own atmosphere:
 * Paper (warm ivory, ink-black, oxblood), Ink (cool, crisp blue-black with ice-white text and a
 * fountain-pen blue) and Lamplight (warm brown-black lit by an amber lamp, deep vignette). The two
 * dark themes must be told apart at a glance: Ink is cold and clean, Lamplight warm and glowing.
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
    /** Primary text. At least 4.5:1 on page, raised and sunken (PaletteContrastTest). */
    val ink: Color,
    /** Secondary text: meta, dates, captions, previews. At least 4.5:1 on page, raised and sunken. */
    val inkSoft: Color,
    /**
     * Marks that are not text: rules, hairlines, grips, chevrons, Markdown's syntax ghosts, ornaments,
     * and placeholders of empty fields. At least 3:1 on page, raised and sunken. Never informational
     * text (DESIGN.md §3, Contrast).
     */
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
    /** A soft pool of warm light near the top of the window, 0 for none (Lamplight). */
    val glow: Float = 0f,
    val glowColor: Color = Color.Transparent,
    /** How bright pictures in notes are drawn, 0–1: under Lamplight's lamp a white page in a photo glares (DESIGN.md §6, Images). */
    val imageBrightness: Float = 1f,
)

val PaperPalette = RhyPalette(
    name = "Paper", dark = false,
    canvas = Color(0xFFF3ECDF), page = Color(0xFFFAF5EA), raised = Color(0xFFFFFCF5), sunken = Color(0xFFEAE1D1),
    ink = Color(0xFF1D1A15), inkSoft = Color(0xFF5E554A), inkFaint = Color(0xFF887E71),
    accent = Color(0xFF7B2C30), onAccent = Color(0xFFFCF3EC), accentWash = Color(0xFFF0DCD6), accentDeep = Color(0xFF4E1519),
    forest = Color(0xFF2F5040), forestWash = Color(0xFFDDE7DD),
    gilt = Color(0xFFA27A32), giltWash = Color(0xFFF2E6C9),
    danger = Color(0xFF9C3225), dangerWash = Color(0xFFF6DCD5),
    shadow = Color(0xFF3A2A1A), edgeLight = Color(0x00FFFFFF),
    grain = 0.025f, vignette = 0f,
)

val InkPalette = RhyPalette(
    name = "Ink", dark = true,
    // Cold and crisp: blue-black paper, ice-white type, fountain-pen blue. No vignette, little grain.
    canvas = Color(0xFF0A0E16), page = Color(0xFF101622), raised = Color(0xFF161E2D), sunken = Color(0xFF060910),
    ink = Color(0xFFE6ECF4), inkSoft = Color(0xFF9AA7BA), inkFaint = Color(0xFF5E6A7E),
    accent = Color(0xFF86AEF0), onAccent = Color(0xFF07122A), accentWash = Color(0xFF1C2B47), accentDeep = Color(0xFFD3E2FF),
    forest = Color(0xFF7FC4B8), forestWash = Color(0xFF15302D),
    gilt = Color(0xFFB8C6DA), giltWash = Color(0xFF232E3E),
    danger = Color(0xFFF2A2A0), dangerWash = Color(0xFF45202A),
    shadow = Color(0xFF000000), edgeLight = Color(0x14DCE8FF),
    grain = 0.018f, vignette = 0f,
)

val LamplightPalette = RhyPalette(
    name = "Lamplight", dark = true,
    // Warm and glowing: brown-black paper under an amber lamp, cream type, a deep vignette.
    canvas = Color(0xFF140E08), page = Color(0xFF1B140C), raised = Color(0xFF241A10), sunken = Color(0xFF0C0804),
    ink = Color(0xFFF1E4C9), inkSoft = Color(0xFFBCA682), inkFaint = Color(0xFF7A6749),
    accent = Color(0xFFF0A445), onAccent = Color(0xFF221303), accentWash = Color(0xFF3E2A12), accentDeep = Color(0xFFFADDB0),
    forest = Color(0xFFB4BE7E), forestWash = Color(0xFF2A2C16),
    gilt = Color(0xFFE0B862), giltWash = Color(0xFF3B2D15),
    danger = Color(0xFFF09A82), dangerWash = Color(0xFF4A2015),
    shadow = Color(0xFF000000), edgeLight = Color(0x14FFD9A0),
    grain = 0.04f, vignette = 0.46f,
    glow = 0.16f, glowColor = Color(0xFFFFB45A),
    imageBrightness = 0.85f,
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

/** Text on a danger fill (a dialog's "Delete for good" pill): white on Paper's deep red, the dark ground on the dark themes' light reds. */
val RhyPalette.onDanger: Color get() = if (dark) canvas else Color.White

/** Every theme's palette, for checks that must hold in all of them. */
val AllPalettes: List<RhyPalette> get() = listOf(PaperPalette, InkPalette, LamplightPalette)

/** A colour filter drawing a picture at [RhyPalette.imageBrightness]; null where pictures are drawn as they are. */
fun RhyPalette.imageFilter(): androidx.compose.ui.graphics.ColorFilter? =
    if (imageBrightness >= 1f) null
    else androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToScale(imageBrightness, imageBrightness, imageBrightness, 1f) })
