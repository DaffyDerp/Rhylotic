package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.ui.graphics.Color

/**
 * The wash behind highlighted words in a named colour (`<mark class="green">`), the same in Write
 * and Read. Light washes on Paper, deep ones on Ink and Lamplight, each keeping the theme's ink at
 * 7:1 or better (checked by HighlightContrastTest). Yellow is the default highlight (`==marks==`);
 * an unknown name falls back to it.
 */
fun RhyPalette.highlightWash(name: String): Color {
    val lamp = this.name == "Lamplight"
    return when (name) {
    "green" -> if (!dark) Color(0xFFD9EACB) else if (lamp) Color(0xFF2D3A1B) else Color(0xFF173A2C)
    "blue" -> if (!dark) Color(0xFFD5E4F4) else if (lamp) Color(0xFF22303F) else Color(0xFF1B3456)
    "pink" -> if (!dark) Color(0xFFF5D7E0) else if (lamp) Color(0xFF4A2430) else Color(0xFF4A2238)
    "purple" -> if (!dark) Color(0xFFE4D9F2) else if (lamp) Color(0xFF3A2A44) else Color(0xFF33284F)
    else -> if (!dark) Color(0xFFF6E8A6) else if (lamp) Color(0xFF4A3B12) else Color(0xFF45401A)
    }
}
