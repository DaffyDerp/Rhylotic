package com.daffyderp.rhylotic.core.designsystem

import com.daffyderp.rhylotic.core.model.NoteIcons
import com.daffyderp.rhylotic.core.model.NoteStatus
import com.daffyderp.rhylotic.core.model.NoteTint
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The curated note and folder colours, checked in every theme: each shade is a mark that reaches
 * 3:1 on page, raised and canvas; ink text on its wash (a status pill) still reaches 4.5:1; and the
 * nine stay told apart from each other within a theme.
 */
class NoteTintContrastTest {
    @Test fun everyShadeIsAVisibleMarkInEveryTheme() {
        val failures = mutableListOf<String>()
        for (p in AllPalettes) for (t in NoteTint.entries) {
            val c = t.shade(p)
            for ((name, bg) in listOf("page" to p.page, "raised" to p.raised, "canvas" to p.canvas)) {
                val r = Contrast.ratio(c, bg)
                if (r < Contrast.LARGE) failures += "${p.name}: ${t.key} on $name is ${"%.2f".format(r)}:1"
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun inkReadsOnEveryWash() {
        val failures = mutableListOf<String>()
        for (p in AllPalettes) for (t in NoteTint.entries) {
            val r = Contrast.ratio(p.ink, t.wash(p))
            if (r < Contrast.TEXT) failures += "${p.name}: ink on ${t.key} wash is ${"%.2f".format(r)}:1"
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun theColoursStayApartInEachTheme() {
        // No two shades so close they read as one (a crude RGB distance; the hues were chosen apart).
        for (p in AllPalettes) {
            val shades = NoteTint.entries.map { it to it.shade(p) }
            for (i in shades.indices) for (j in i + 1 until shades.size) {
                val (a, ca) = shades[i]; val (b, cb) = shades[j]
                val d = Math.sqrt(((ca.red - cb.red) * (ca.red - cb.red) + (ca.green - cb.green) * (ca.green - cb.green) + (ca.blue - cb.blue) * (ca.blue - cb.blue)).toDouble())
                assertTrue("${p.name}: ${a.key} and ${b.key} are too close ($d)", d > 0.06)
            }
        }
    }

    @Test fun everyOfferedIconHasAGlyphAndEveryStatusAColour() {
        for (k in NoteIcons.KEYS) assertNotNull("no glyph for $k", noteIcon(k))
        for (s in NoteStatus.BUILT_IN + listOf("Waiting", "On hold")) assertNotNull(NoteStatus.tint(s))
    }
}
