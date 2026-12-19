package com.daffyderp.rhylotic.feature.web

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.daffyderp.rhylotic.core.designsystem.Contrast
import com.daffyderp.rhylotic.core.designsystem.RhyPalette
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The Web's look, derived once per theme from the palette alone, so a new theme gets a fitting sky
 * without touching this file.
 *
 * - Light themes: an ink-on-paper celestial chart (folder hues engraved in ink, a printed graticule).
 * - Dark themes without a lamp (Ink): a cold, crisp night. Stars fan out from the accent's hue away
 *   from the theme's green (blue, teal, lavender…), with small icy hearts, tight halos and fine
 *   diffraction spikes on the brightest; a faint cool graticule and blue-white dust.
 * - Dark themes with a lamp (Lamplight): a warm sky. The same fan, from amber through gold, sage
 *   and rose, with broad soft halos like gold leaf under a lamp, gold threads and warm dust; the
 *   window's lamp pool and vignette show through the sky.
 */
internal data class WebStyle(
    val dark: Boolean,
    /** Crisp air (a dark theme with no lamp): tight halos and spikes; else soft, glowing halos. */
    val crisp: Boolean,
    /** Folder hues, largest folder first, then a neutral for notes outside folders. */
    val stars: List<Color>,
    /** The bright centre of each star. */
    val heart: Color,
    val heartAlpha: Float,
    val heartSize: Float,
    /** Halo passes: (width in radii, alpha) from the outermost in; empty for none. */
    val halos: List<Pair<Float, Float>>,
    /** An ink rim around each star (paper only), or null. */
    val rim: Color?,
    val thread: Color,
    val threadAlpha: Float,
    val graticule: Color,
    val graticuleAlpha: Float,
    /** Two nebula tints laid over the canvas (premultiplied by [nebulaAlpha]); unused on paper. */
    val nebulaA: Color,
    val nebulaB: Color,
    val nebulaAlpha: Float,
    /** Faint background stars. */
    val dust: Color,
    val dustAlpha: Float,
    /** The plate under each name: the sky's own ground, nearly opaque, so stars beneath don't show through. */
    val labelBack: Color,
    /** The selection and its lit threads. */
    val accent: Color,
    /** Name text. */
    val labelInk: Color = Color.Black,
    /**
     * The faintest a dimmed or fading name may be drawn: the alpha at which [labelInk] still reaches
     * 3:1 on the plate (DESIGN.md §3, Contrast). Names at rest are drawn at full strength.
     */
    val labelDimAlpha: Float = 1f,
)

/** The plate's alpha over the sky. */
internal const val LABEL_PLATE_ALPHA = 0.88f

/** A little more than 3:1, so a dimmed name still reads where the plate lets some sky through. */
private const val LABEL_DIM_TARGET = 3.4f

private fun WebStyle.withLabels(p: RhyPalette, plate: Color) = copy(
    labelBack = plate.copy(alpha = LABEL_PLATE_ALPHA),
    labelInk = p.ink,
    labelDimAlpha = Contrast.minAlpha(p.ink, plate, LABEL_DIM_TARGET),
)

internal fun webStyle(p: RhyPalette): WebStyle {
    if (!p.dark) return WebStyle(
        dark = false, crisp = false,
        stars = listOf(
            p.accent, p.forest, p.gilt, Color(0xFF3E5873),
            Color(0xFF6A3C5E), Color(0xFF2E6A6A), Color(0xFF9A5634), Color(0xFF6B6B2E), p.inkSoft,
        ),
        heart = p.raised, heartAlpha = 0.5f, heartSize = 0.7f,
        halos = listOf(3.8f to 0.16f), rim = p.ink,
        thread = p.inkSoft, threadAlpha = 0.34f,
        graticule = p.ink, graticuleAlpha = 0.09f,
        nebulaA = p.canvas, nebulaB = p.canvas, nebulaAlpha = 0f,
        dust = p.ink, dustAlpha = 0f,
        labelBack = p.page, accent = p.accent,
    ).withLabels(p, p.page)
    val crisp = p.glow <= 0f
    val a = hue(p.accent)
    val f = hue(p.forest)
    // Fan out from the accent, away from the green: Ink goes blue → lavender, Lamplight amber → rose.
    val away = if (signedDelta(f, a) >= 0f) 1f else -1f
    val sat = saturation(p.accent)
    val s = if (crisp) sat * 0.62f else sat * 0.80f
    fun tone(h: Float, sMul: Float, l: Float) = Color.hsl(wrap(h), (s * sMul).coerceIn(0f, 1f), l)
    val stars = if (crisp) listOf(
        lerp(p.ink, p.accent, 0.30f),                       // ice white
        tone(a, 1.05f, 0.78f),                              // pale blue
        tone(f, 0.80f, 0.70f),                              // sea teal
        tone(a + away * 46f, 0.85f, 0.80f),                 // lavender
        tone(a + signedDelta(a, f) / 2f, 0.95f, 0.72f),     // cyan
        tone(a + away * 76f, 0.60f, 0.78f),                 // violet
        p.gilt,                                             // steel
        tone(a + away * 18f, 0.95f, 0.66f),                 // periwinkle
        p.inkSoft,
    ) else listOf(
        lerp(p.ink, p.gilt, 0.55f),                         // cream gold
        tone(a, 1.0f, 0.64f),                               // lamp amber
        tone(f, 0.48f, 0.64f),                              // sage
        tone(a + away * 22f, 0.62f, 0.70f),                 // rose
        tone(hue(p.gilt) + 10f, 0.95f, 0.70f),              // straw
        tone(a + away * 44f, 0.36f, 0.68f),                 // mauve
        tone(a + away * 14f, 1.0f, 0.56f),                  // ember
        lerp(p.ink, Color.White, 0.25f),                    // candle white
        p.inkSoft,
    )
    return WebStyle(
        dark = true, crisp = crisp, stars = stars,
        heart = lerp(p.ink, Color.White, if (crisp) 0.6f else 0.4f),
        heartAlpha = if (crisp) 0.92f else 0.7f,
        heartSize = if (crisp) 0.74f else 0.62f,
        halos = if (crisp) listOf(5.0f to 0.045f, 2.8f to 0.16f)
        else listOf(12f to 0.022f, 9f to 0.03f, 6.5f to 0.045f, 4.6f to 0.07f, 3.1f to 0.13f),
        rim = null,
        thread = lerp(p.ink, p.accent, if (crisp) 0.35f else 0.45f),
        threadAlpha = if (crisp) 0.30f else 0.32f,
        graticule = lerp(p.inkFaint, p.accent, 0.5f),
        graticuleAlpha = if (crisp) 0.20f else 0.16f,
        nebulaA = lerp(p.canvas, p.accent, 0.5f),
        nebulaB = lerp(p.canvas, if (crisp) p.forest else p.gilt, 0.5f),
        nebulaAlpha = if (crisp) 0.13f else 0.14f,
        dust = lerp(p.ink, p.accent, if (crisp) 0.2f else 0.35f),
        dustAlpha = if (crisp) 0.7f else 0.5f,
        labelBack = p.canvas, accent = p.accent,
    ).withLabels(p, p.canvas)
}

// ------------------------------------------------------------------ colour maths (sRGB, HSL)

private fun Color.brighter(by: Float) = lerp(this, Color.White, by)

internal fun hue(c: Color): Float {
    val r = c.red; val g = c.green; val b = c.blue
    val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val d = mx - mn
    if (d < 1e-5f) return 0f
    val h = when (mx) {
        r -> ((g - b) / d).let { if (it < 0) it + 6f else it }
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    }
    return h * 60f
}

internal fun saturation(c: Color): Float {
    val mx = max(c.red, max(c.green, c.blue)); val mn = min(c.red, min(c.green, c.blue))
    val l = (mx + mn) / 2f
    val d = mx - mn
    return if (d < 1e-5f) 0f else d / (1f - abs(2f * l - 1f))
}

/** The shortest turn from hue [from] to hue [to], in −180..180. */
internal fun signedDelta(from: Float, to: Float): Float = ((to - from + 540f) % 360f) - 180f

private fun wrap(h: Float) = ((h % 360f) + 360f) % 360f
