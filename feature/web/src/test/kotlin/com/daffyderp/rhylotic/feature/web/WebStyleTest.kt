package com.daffyderp.rhylotic.feature.web

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.daffyderp.rhylotic.core.designsystem.InkPalette
import com.daffyderp.rhylotic.core.designsystem.LamplightPalette
import com.daffyderp.rhylotic.core.designsystem.PaperPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/** The Web's colours come from the theme: Ink a cold sky, Lamplight a warm one, Paper an ink chart. */
class WebStyleTest {
    private val ink = webStyle(InkPalette)
    private val lamp = webStyle(LamplightPalette)
    private val paper = webStyle(PaperPalette)

    private fun Color.warmth() = red - blue
    private fun dist(a: Color, b: Color) = sqrt((a.red - b.red).let { it * it } + (a.green - b.green).let { it * it } + (a.blue - b.blue).let { it * it })
    private fun contrast(a: Color, b: Color): Float {
        val la = a.luminance() + 0.05f; val lb = b.luminance() + 0.05f
        return maxOf(la, lb) / minOf(la, lb)
    }

    @Test fun inkIsColdAndCrisp() {
        assertTrue(ink.crisp)
        for (c in ink.stars + ink.heart + ink.thread + ink.graticule + ink.dust + ink.nebulaA) assertTrue("$c should be cool", c.warmth() < 0f)
        // Tight halos: nothing wider than a few radii.
        assertTrue(ink.halos.all { it.first <= 6f })
    }

    @Test fun lamplightIsWarmAndGlowing() {
        assertFalse(lamp.crisp)
        for (c in lamp.stars + lamp.heart + lamp.thread + lamp.graticule + lamp.dust + lamp.nebulaA) assertTrue("$c should be warm", c.warmth() > 0f)
        assertTrue("broad lamp-lit halos", lamp.halos.maxOf { it.first } >= 10f)
    }

    @Test fun theTwoDarkSkiesAreToldApartStarByStar() {
        for (i in ink.stars.indices) assertTrue("star $i", dist(ink.stars[i], lamp.stars[i]) > 0.15f)
        assertTrue(dist(ink.heart, lamp.heart) > 0.05f)
    }

    @Test fun foldersStayDistinguishableAndVisibleInEveryTheme() {
        for ((name, st, canvas) in listOf(Triple("Ink", ink, InkPalette.canvas), Triple("Lamplight", lamp, LamplightPalette.canvas), Triple("Paper", paper, PaperPalette.canvas))) {
            assertEquals(9, st.stars.size)
            for (i in st.stars.indices) for (j in i + 1 until st.stars.size) {
                assertTrue("$name: stars $i and $j are too alike (${dist(st.stars[i], st.stars[j])})", dist(st.stars[i], st.stars[j]) > 0.06f)
            }
            for ((i, c) in st.stars.withIndex()) assertTrue("$name star $i contrast ${contrast(c, canvas)}", contrast(c, canvas) >= 3f)
        }
    }

    @Test fun namesReadOnTheirPlates() {
        for ((name, st, plate) in listOf(Triple("Ink", ink, InkPalette.canvas), Triple("Lamplight", lamp, LamplightPalette.canvas), Triple("Paper", paper, PaperPalette.page))) {
            val full = com.daffyderp.rhylotic.core.designsystem.Contrast.ratio(st.labelInk, plate)
            assertTrue("$name: a name at rest is ${"%.2f".format(full)}:1", full >= 4.5)
            val dimmed = com.daffyderp.rhylotic.core.designsystem.Contrast.over(st.labelInk, plate, st.labelDimAlpha)
            val r = com.daffyderp.rhylotic.core.designsystem.Contrast.ratio(dimmed, plate)
            assertTrue("$name: a dimmed name is ${"%.2f".format(r)}:1 at alpha ${st.labelDimAlpha}", r >= 3.0)
            assertTrue("$name: the plate hides the stars beneath", st.labelBack.alpha >= 0.85f)
        }
    }

    @Test fun paperKeepsItsInkOnPaperChart() {
        assertEquals(PaperPalette.accent, paper.stars[0])
        assertEquals(PaperPalette.forest, paper.stars[1])
        assertEquals(PaperPalette.ink, paper.rim)
        assertEquals(0f, paper.nebulaAlpha)
    }

    @Test fun aNewDarkThemeGetsItsOwnSkyWithoutCode() {
        // A hypothetical green-accented dark theme: its stars fan out from its own accent.
        val moss = InkPalette.copy(name = "Moss", accent = Color(0xFF8FD18B), forest = Color(0xFFD6C27A), canvas = Color(0xFF0B120B))
        val st = webStyle(moss)
        assertEquals(9, st.stars.size)
        for (i in st.stars.indices) for (j in i + 1 until st.stars.size) assertTrue("$i/$j", dist(st.stars[i], st.stars[j]) > 0.04f)
        assertTrue(dist(st.stars[1], ink.stars[1]) > 0.15f)
    }
}
