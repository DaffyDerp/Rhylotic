package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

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
    /** The name of this palette's own accent, first in [accents]. */
    val accentName: String = "Default",
    /** The other curated accents for this theme (Settings → Appearance → Accent), each contrast-checked. */
    val extraAccents: List<RhyAccent> = emptyList(),
    /** Material's surfaceContainer and surfaceContainerHigh on a light theme (the dark themes use page and raised). */
    val container: Color = lerp(page, sunken, 0.3f),
    val containerHigh: Color = lerp(page, sunken, 0.6f),
    /** A hairline softer than inkFaint on a light theme (Material's outlineVariant). */
    val outlineSoft: Color = lerp(page, inkFaint, 0.3f),
    /** Text on the forest, gilt and danger washes (Material's on…Container roles). */
    val onForestWash: Color = if (dark) forest else lerp(forest, Color.Black, 0.4f),
    val onGiltWash: Color = if (dark) lerp(gilt, Color.White, 0.5f) else lerp(gilt, Color.Black, 0.55f),
    val onDangerWash: Color = if (dark) danger else lerp(danger, Color.Black, 0.5f),
    /** What dims the window behind a sheet or dialog. */
    val scrimTone: Color = if (dark) Color.Black else lerp(ink, Color.Black, 0.2f),
) {
    /** Every accent this theme offers, its own first. */
    val accents: List<RhyAccent> get() = listOf(RhyAccent(accentName, accent, onAccent, accentWash, accentDeep)) + extraAccents

    /** This palette with the accent called [name], or as it is when it offers none by that name. */
    fun withAccent(name: String?): RhyPalette {
        if (name == null || name == accentName) return this
        val a = extraAccents.firstOrNull { it.name == name } ?: return this
        // The chosen accent becomes this palette's own (first, by its name); the theme's others follow.
        return copy(accent = a.accent, onAccent = a.onAccent, accentWash = a.accentWash, accentDeep = a.accentDeep, accentName = a.name, extraAccents = accents.filter { it.name != a.name })
    }
}

/**
 * One curated accent: the accent itself, text on it, its wash (selection, the chosen chip) and the
 * text on that wash. Each is checked against its theme by PaletteContrastTest.
 */
@Immutable
data class RhyAccent(val name: String, val accent: Color, val onAccent: Color, val accentWash: Color, val accentDeep: Color)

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
    accentName = "Oxblood",
    extraAccents = listOf(
        RhyAccent("Lapis", Color(0xFF2D4C86), Color(0xFFF5F7FC), Color(0xFFDCE3F0), Color(0xFF172A52)),
        RhyAccent("Verdigris", Color(0xFF1F5E5B), Color(0xFFF0F8F6), Color(0xFFD5E6E2), Color(0xFF0E3533)),
        RhyAccent("Plum", Color(0xFF633062), Color(0xFFFBF2FA), Color(0xFFECDAEA), Color(0xFF3C1A3B)),
    ),
    container = Color(0xFFF6F0E4), containerHigh = Color(0xFFEFE7D9), outlineSoft = Color(0xFFE0D6C4),
    onForestWash = Color(0xFF1C3328), onGiltWash = Color(0xFF4A3510), onDangerWash = Color(0xFF4A120A), scrimTone = Color(0xFF2A1E12),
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
    accentName = "Fountain blue",
    extraAccents = listOf(
        RhyAccent("Lilac", Color(0xFFB095F0), Color(0xFF1A0F33), Color(0xFF2C2347), Color(0xFFE6DBFF)),
        RhyAccent("Honey", Color(0xFFE8C170), Color(0xFF241703), Color(0xFF3A2F17), Color(0xFFFBE7BD)),
    ),
    onGiltWash = Color(0xFFF1DDA8),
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
    accentName = "Amber",
    extraAccents = listOf(
        RhyAccent("Rosewood", Color(0xFFE08CA4), Color(0xFF2A0E16), Color(0xFF43222C), Color(0xFFFADCE4)),
        RhyAccent("Lamp teal", Color(0xFF7CC4B4), Color(0xFF06201B), Color(0xFF1E3631), Color(0xFFCFF0E8)),
    ),
    onGiltWash = Color(0xFFF1DDA8),
)

val SepiaPalette = RhyPalette(
    name = "Sepia", dark = false,
    // An old photograph: tea-stained tan paper, brown ink, burnt sienna. Deeper, yellower and browner than Paper.
    canvas = Color(0xFFE4D3B0), page = Color(0xFFEEE0C2), raised = Color(0xFFF5EAD2), sunken = Color(0xFFDBC9A4),
    ink = Color(0xFF3A2716), inkSoft = Color(0xFF5E4630), inkFaint = Color(0xFF7F6644),
    accent = Color(0xFF9A4518), onAccent = Color(0xFFFBF1E4), accentWash = Color(0xFFEECBB0), accentDeep = Color(0xFF5A230C),
    forest = Color(0xFF3E5631), forestWash = Color(0xFFD9DFC0),
    gilt = Color(0xFF8F6A2A), giltWash = Color(0xFFE8D6A8),
    danger = Color(0xFF922A1E), dangerWash = Color(0xFFEFCDBC),
    shadow = Color(0xFF3A2A1A), edgeLight = Color(0x00FFFFFF),
    grain = 0.035f, vignette = 0.12f,
    accentName = "Sienna",
    extraAccents = listOf(
        RhyAccent("Bottle green", Color(0xFF2C6150), Color(0xFFF1F6EF), Color(0xFFCFDCC8), Color(0xFF163428)),
        RhyAccent("Faded indigo", Color(0xFF3D4F7A), Color(0xFFF3F4F9), Color(0xFFD6D7DF), Color(0xFF1F2A47)),
    ),
)

val SlatePalette = RhyPalette(
    name = "Slate", dark = false,
    // Cool grey stationery under daylight: blue-grey paper, graphite type, a slate-teal accent. Paper's cool sibling.
    canvas = Color(0xFFE6E9EC), page = Color(0xFFEEF1F3), raised = Color(0xFFF8FAFB), sunken = Color(0xFFDCE1E5),
    ink = Color(0xFF1B2128), inkSoft = Color(0xFF4A5561), inkFaint = Color(0xFF737E8A),
    accent = Color(0xFF2B5A6E), onAccent = Color(0xFFF2F7F9), accentWash = Color(0xFFD3E1E7), accentDeep = Color(0xFF143644),
    forest = Color(0xFF2F5A45), forestWash = Color(0xFFD9E6DD),
    gilt = Color(0xFF86692C), giltWash = Color(0xFFECE3CB),
    danger = Color(0xFFA0302A), dangerWash = Color(0xFFF4D9D6),
    shadow = Color(0xFF1A2633), edgeLight = Color(0x00FFFFFF),
    grain = 0.015f, vignette = 0f,
    accentName = "Slate teal",
    extraAccents = listOf(
        RhyAccent("Cobalt", Color(0xFF2D4C9C), Color(0xFFF3F5FC), Color(0xFFD9E0F2), Color(0xFF16295C)),
        RhyAccent("Aubergine", Color(0xFF5B3A6E), Color(0xFFF7F2FA), Color(0xFFE3D9EA), Color(0xFF341F42)),
    ),
)

val ForestPalette = RhyPalette(
    name = "Forest", dark = true,
    // A wood at dusk: moss-dark ground, pale sage type, a lichen accent (copper, a turning leaf, as another); a soft vignette.
    canvas = Color(0xFF0D1410), page = Color(0xFF121B15), raised = Color(0xFF18241C), sunken = Color(0xFF08100B),
    ink = Color(0xFFE4EBDB), inkSoft = Color(0xFFA4B39C), inkFaint = Color(0xFF637361),
    accent = Color(0xFFC8D27A), onAccent = Color(0xFF191C05), accentWash = Color(0xFF2F3317), accentDeep = Color(0xFFEEF2C6),
    forest = Color(0xFF9CCB91), forestWash = Color(0xFF1C3320),
    gilt = Color(0xFFCDB979), giltWash = Color(0xFF2E2E1A),
    danger = Color(0xFFF0A090), dangerWash = Color(0xFF4A2219),
    shadow = Color(0xFF000000), edgeLight = Color(0x14D8F0D0),
    grain = 0.035f, vignette = 0.30f,
    imageBrightness = 0.9f,
    accentName = "Lichen",
    extraAccents = listOf(
        RhyAccent("Copper", Color(0xFFE0A070), Color(0xFF1E1206), Color(0xFF3A2A1A), Color(0xFFF5D7BC)),
        RhyAccent("Bluebell", Color(0xFFA7B8F0), Color(0xFF0E1533), Color(0xFF232C47), Color(0xFFDDE4FF)),
    ),
)

val MidnightPalette = RhyPalette(
    name = "Midnight", dark = true,
    // A clear night: indigo-violet sky (violet where Ink is blue), moonlit lilac type, a lavender accent, a faint cool light from above.
    canvas = Color(0xFF17112A), page = Color(0xFF1D1633), raised = Color(0xFF251D40), sunken = Color(0xFF0E0A1A),
    ink = Color(0xFFEEE6FA), inkSoft = Color(0xFFB0A6CC), inkFaint = Color(0xFF766A99),
    accent = Color(0xFFC6A0F7), onAccent = Color(0xFF1B0D33), accentWash = Color(0xFF35295C), accentDeep = Color(0xFFE9DCFF),
    forest = Color(0xFF8FD0B5), forestWash = Color(0xFF173430),
    gilt = Color(0xFFD9C78E), giltWash = Color(0xFF332C22),
    danger = Color(0xFFF49CB0), dangerWash = Color(0xFF4C2033),
    shadow = Color(0xFF000000), edgeLight = Color(0x14D8D0FF),
    grain = 0.02f, vignette = 0.25f,
    glow = 0.10f, glowColor = Color(0xFF8C7CF0),
    imageBrightness = 0.85f,
    accentName = "Lavender",
    extraAccents = listOf(
        RhyAccent("Moon gold", Color(0xFFE7C877), Color(0xFF221903), Color(0xFF3B3320), Color(0xFFF8EAC0)),
        RhyAccent("Aurora", Color(0xFF7DD9C8), Color(0xFF05221D), Color(0xFF1D3B38), Color(0xFFCFF5EE)),
    ),
)

val HighContrastPalette = RhyPalette(
    name = "High contrast", dark = false,
    // For bright light and tired eyes: white paper, black type, secondary text near black, no grain; every role well past 4.5:1.
    canvas = Color(0xFFF2F2F2), page = Color(0xFFFFFFFF), raised = Color(0xFFFFFFFF), sunken = Color(0xFFE6E6E6),
    ink = Color(0xFF000000), inkSoft = Color(0xFF2E2E2E), inkFaint = Color(0xFF6B6B6B),
    accent = Color(0xFF0037B3), onAccent = Color(0xFFFFFFFF), accentWash = Color(0xFFDCE6FF), accentDeep = Color(0xFF001E66),
    forest = Color(0xFF00602F), forestWash = Color(0xFFD9F2E2),
    gilt = Color(0xFF6B4E00), giltWash = Color(0xFFFFF0BF),
    danger = Color(0xFFB00020), dangerWash = Color(0xFFFFE0E5),
    shadow = Color(0xFF000000), edgeLight = Color(0x00FFFFFF),
    grain = 0f, vignette = 0f,
    accentName = "Cobalt",
    extraAccents = listOf(
        RhyAccent("Magenta", Color(0xFF9C0D72), Color(0xFFFFFFFF), Color(0xFFFADCEF), Color(0xFF5A0040)),
        RhyAccent("Rust", Color(0xFF8F3A00), Color(0xFFFFFFFF), Color(0xFFFBE1D2), Color(0xFF4F1F00)),
    ),
)

val LocalRhyPalette = staticCompositionLocalOf { PaperPalette }

/** Material's colour roles filled from the palette, so every Material part speaks the same language. */
internal fun RhyPalette.scheme(): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent, onPrimary = onAccent, primaryContainer = accentWash, onPrimaryContainer = accentDeep,
        inversePrimary = accent,
        secondary = forest, onSecondary = if (dark) canvas else page, secondaryContainer = forestWash, onSecondaryContainer = onForestWash,
        tertiary = gilt, onTertiary = if (dark) canvas else page, tertiaryContainer = giltWash, onTertiaryContainer = onGiltWash,
        background = canvas, onBackground = ink,
        surface = canvas, onSurface = ink, surfaceTint = Color.Transparent,
        surfaceVariant = sunken, onSurfaceVariant = inkSoft,
        surfaceBright = raised, surfaceDim = sunken,
        surfaceContainerLowest = if (dark) sunken else raised,
        surfaceContainerLow = page,
        surfaceContainer = if (dark) page else container,
        surfaceContainerHigh = if (dark) raised else containerHigh,
        surfaceContainerHighest = if (dark) lift(raised, 0.05f) else sunken,
        inverseSurface = ink, inverseOnSurface = canvas,
        outline = inkFaint, outlineVariant = if (dark) inkFaint.copy(alpha = 0.35f) else outlineSoft,
        error = danger, onError = if (dark) canvas else Color.White, errorContainer = dangerWash, onErrorContainer = onDangerWash,
        scrim = scrimTone,
    )
}

/** A colour nudged toward white, for one more step of elevation in dark themes. */
internal fun lift(c: Color, by: Float) = Color(
    red = c.red + (1f - c.red) * by, green = c.green + (1f - c.green) * by, blue = c.blue + (1f - c.blue) * by, alpha = c.alpha,
)

/** Text on a danger fill (a dialog's "Delete for good" pill): white on Paper's deep red, the dark ground on the dark themes' light reds. */
val RhyPalette.onDanger: Color get() = if (dark) canvas else Color.White

/** Every theme's palette, for checks that must hold in all of them. */
val AllPalettes: List<RhyPalette> get() = listOf(PaperPalette, InkPalette, LamplightPalette, SepiaPalette, SlatePalette, ForestPalette, MidnightPalette, HighContrastPalette)

/** Every theme with every one of its accents: what contrast checks run over. */
val AllPaletteVariants: List<RhyPalette> get() = AllPalettes.flatMap { p -> p.accents.map { p.withAccent(it.name) } }

/** A colour filter drawing a picture at [RhyPalette.imageBrightness]; null where pictures are drawn as they are. */
fun RhyPalette.imageFilter(): androidx.compose.ui.graphics.ColorFilter? =
    if (imageBrightness >= 1f) null
    else androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToScale(imageBrightness, imageBrightness, imageBrightness, 1f) })
