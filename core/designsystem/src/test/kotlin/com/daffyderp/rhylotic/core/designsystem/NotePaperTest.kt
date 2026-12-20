package com.daffyderp.rhylotic.core.designsystem

import com.daffyderp.rhylotic.core.model.NotePaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A note's paper (Appearance → Paper) sits under its words in every theme without costing them their
 * contrast: over the darkest mark of Laid or Cotton, ink and inkSoft still reach 4.5:1 on the page and
 * the canvas. And the paper is really there: each texture has marks, None has none, and the tile
 * repeats without a seam.
 */
class NotePaperTest {
    @Test fun textKeepsItsContrastOverTheStrongestMarkInEveryTheme() {
        val failures = mutableListOf<String>()
        for (p in AllPaletteVariants + AllPalettes) for (bg in listOf(p.page, p.canvas)) {
            val darkest = NotePaperTexture.darkestPage(p, bg)
            for ((name, fg) in listOf("ink" to p.ink, "inkSoft" to p.inkSoft)) {
                val r = Contrast.ratio(fg, darkest)
                if (r < Contrast.TEXT) failures += "${p.name}: $name over paper is ${"%.2f".format(r)}:1"
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun thePaperIsVisibleYetFaint() {
        for (p in AllPalettes) {
            val a = NotePaperTexture.strength(p)
            assertTrue("${p.name}: paper strength $a", a in 0.02f..NotePaperTexture.BASE_STRENGTH)
        }
        for (paper in listOf(NotePaper.LAID, NotePaper.COTTON)) {
            val c = NotePaperTexture.coverage(paper, 2.625f)
            val marked = c.count { it > 0.2f }.toFloat() / c.size
            assertTrue("$paper has marks ($marked)", marked > 0.02f)
            assertTrue("$paper leaves most of the page clear ($marked)", marked < 0.6f)
            assertTrue("$paper stays within its strength", c.all { it in 0f..1f })
        }
        assertTrue(NotePaperTexture.coverage(NotePaper.NONE, 2.625f).all { it == 0f })
    }

    @Test fun laidRibsRunAcrossAndItsTileRepeatsWithoutASeam() {
        val dp = 2f
        val (w, h) = NotePaperTexture.tileSize(NotePaper.LAID, dp)
        val c = NotePaperTexture.coverage(NotePaper.LAID, dp)
        // A rib is a whole row of marks away from the chain line; the rows between are clear.
        val mid = w / 2
        val column = (0 until h).map { c[it * w + mid] }
        assertTrue("ribs: $column", column.count { it > 0.3f } in 10..14 * 3)
        assertTrue("clear rows between ribs", column.count { it == 0f } > h / 3)
        // Seamless: the rib on the tile's top edge fades the same way into the row below it and into
        // the tile's last row (the row above it once tiled), and the chain line does the same at the sides.
        val second = (0 until w).map { c[1 * w + it] }
        val last = (0 until w).map { c[(h - 1) * w + it] }
        assertEquals(second.average(), last.average(), 0.02)
        assertEquals(c[mid * 0 + 1], c[w - 1], 0.02f)
    }
}
