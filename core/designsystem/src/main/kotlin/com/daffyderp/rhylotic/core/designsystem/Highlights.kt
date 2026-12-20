package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.ui.graphics.Color

/**
 * The wash behind highlighted words in a named colour (`<mark class="green">`), the same in Write
 * and Read. Light washes on Paper, deep ones on Ink and Lamplight, each keeping the theme's ink at
 * 7:1 or better (checked by HighlightContrastTest). Yellow is the default highlight (`==marks==`);
 * an unknown name falls back to it.
 */
fun RhyPalette.highlightWash(name: String): Color {
    // The first three themes keep their hand-set washes; every other theme mixes each colour into its
    // own page until it is told from the page, never past ink's 7:1 (a sepia page is already yellow).
    if (this.name !in HAND_SET) return mixedWash(name)
    val lamp = this.name == "Lamplight"
    return when (name) {
    "green" -> if (!dark) Color(0xFFD9EACB) else if (lamp) Color(0xFF2D3A1B) else Color(0xFF173A2C)
    "blue" -> if (!dark) Color(0xFFD5E4F4) else if (lamp) Color(0xFF22303F) else Color(0xFF1B3456)
    "pink" -> if (!dark) Color(0xFFF5D7E0) else if (lamp) Color(0xFF4A2430) else Color(0xFF4A2238)
    "purple" -> if (!dark) Color(0xFFE4D9F2) else if (lamp) Color(0xFF3A2A44) else Color(0xFF33284F)
    else -> if (!dark) Color(0xFFF6E8A6) else if (lamp) Color(0xFF4A3B12) else Color(0xFF45401A)
    }
}

private val HAND_SET = setOf("Paper", "Ink", "Lamplight")

private val mixed = java.util.concurrent.ConcurrentHashMap<Pair<String, String>, Color>()

/** [name]'s hue mixed into this page: the least mix told from the page (1.12:1) that keeps ink at 7:1. */
private fun RhyPalette.mixedWash(name: String): Color = mixed.getOrPut(this.name to name + dark) {
    val hue = when (name) {
        "green" -> if (dark) Color(0xFF2F7A55) else Color(0xFF8FC27A)
        "blue" -> if (dark) Color(0xFF3B6AA8) else Color(0xFF86AEDD)
        "pink" -> if (dark) Color(0xFF9A4670) else Color(0xFFE79AB4)
        "purple" -> if (dark) Color(0xFF6A55A0) else Color(0xFFB39AD9)
        else -> if (dark) Color(0xFF8A7A20) else Color(0xFFF2D64B)
    }
    var best = androidx.compose.ui.graphics.lerp(page, hue, 0.2f)
    var t = 0.2f
    while (t <= 0.9f) {
        val c = androidx.compose.ui.graphics.lerp(page, hue, t)
        if (Contrast.ratio(ink, c) < 7.0) break
        best = c
        if (Contrast.ratio(c, page) >= 1.12) break
        t += 0.02f
    }
    best
}
