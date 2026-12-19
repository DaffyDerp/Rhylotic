package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.ui.graphics.Color
import kotlin.math.pow

/**
 * WCAG 2 contrast arithmetic (DESIGN.md §3, "Contrast"). Pure maths on sRGB colours, so palettes can
 * be checked in plain JVM tests and drawing code can work out the faintest alpha that still reads.
 */
object Contrast {
    /** Text that carries information. */
    const val TEXT = 4.5f
    /** Large text (18sp, or 14sp bold), placeholders of empty fields, and marks that are not text. */
    const val LARGE = 3f

    /** WCAG relative luminance of an opaque sRGB colour, 0 (black) to 1 (white). */
    fun luminance(c: Color): Double {
        fun lin(v: Float): Double = if (v <= 0.04045f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        return 0.2126 * lin(c.red) + 0.7152 * lin(c.green) + 0.0722 * lin(c.blue)
    }

    /** The contrast ratio of two opaque colours, 1 to 21. */
    fun ratio(a: Color, b: Color): Double {
        val la = luminance(a); val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** [fg] at [alpha] laid over the opaque [bg]. */
    fun over(fg: Color, bg: Color, alpha: Float): Color = Color(
        red = bg.red + (fg.red - bg.red) * alpha,
        green = bg.green + (fg.green - bg.green) * alpha,
        blue = bg.blue + (fg.blue - bg.blue) * alpha,
    )

    /** The smallest alpha (to 1/100) at which [fg] over [bg] still reaches [target]; 1 if it never does. */
    fun minAlpha(fg: Color, bg: Color, target: Float): Float {
        for (k in 0..100) {
            val a = k / 100f
            if (ratio(over(fg, bg, a), bg) >= target) return a
        }
        return 1f
    }
}
