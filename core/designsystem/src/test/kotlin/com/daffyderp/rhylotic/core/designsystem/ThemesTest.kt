package com.daffyderp.rhylotic.core.designsystem

import com.daffyderp.rhylotic.core.model.ThemeChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The themes (DESIGN.md §3): each its own palette with real character, and curated accents. */
class ThemesTest {
    @Test fun everyChoiceHasItsOwnPaletteNamedAsInSettings() {
        val chosen = ThemeChoice.entries.filter { it != ThemeChoice.SYSTEM }
        assertTrue("at least 8 themes", chosen.size >= 8)
        for (t in chosen) assertEquals(t.label, t.palette(false).name)
        assertEquals(chosen.size, chosen.map { it.palette(false) }.toSet().size)
        assertEquals(AllPalettes.map { it.name }.toSet(), chosen.map { it.label }.toSet())
    }

    @Test fun followSystemIsPaperByDayAndInkAtNight() {
        assertEquals(PaperPalette, ThemeChoice.SYSTEM.palette(false))
        assertEquals(InkPalette, ThemeChoice.SYSTEM.palette(true))
        assertTrue(ThemeChoice.SYSTEM.isDark(true)); assertTrue(!ThemeChoice.SYSTEM.isDark(false))
        assertTrue(ThemeChoice.MIDNIGHT.isDark(false)); assertTrue(!ThemeChoice.SEPIA.isDark(true))
    }

    @Test fun eachThemeOffersAtLeastThreeAccentsWithTheirOwnNames() {
        for (p in AllPalettes) {
            assertTrue("${p.name} has ${p.accents.size} accents", p.accents.size >= 3)
            assertEquals(p.accents.size, p.accents.map { it.name }.toSet().size)
            assertEquals("its own accent comes first", p.accent, p.accents.first().accent)
        }
    }

    @Test fun choosingAnAccentChangesOnlyTheAccentRoles() {
        val lapis = PaperPalette.withAccent("Lapis")
        assertEquals(PaperPalette.extraAccents.first { it.name == "Lapis" }.accent, lapis.accent)
        assertEquals(PaperPalette.ink, lapis.ink); assertEquals(PaperPalette.canvas, lapis.canvas); assertEquals(PaperPalette.danger, lapis.danger)
        // An unknown name, or another theme's accent, leaves the theme as it is.
        assertEquals(PaperPalette, PaperPalette.withAccent("Lilac"))
        assertEquals(PaperPalette, PaperPalette.withAccent(null))
        // The stored choice is per theme.
        val accents = mapOf("Paper" to "Plum", "Ink" to "Honey")
        assertEquals(PaperPalette.withAccent("Plum").accent, ThemeChoice.LIGHT.palette(false, accents).accent)
        assertEquals(InkPalette.withAccent("Honey").accent, ThemeChoice.SYSTEM.palette(true, accents).accent)
        assertEquals(LamplightPalette.accent, ThemeChoice.NIGHT.palette(false, accents).accent)
    }

    /** No two themes read as one: their canvases are far apart in colour, and the dark ones differ in hue. */
    @Test fun themesAreToldApartAtAGlance() {
        fun dist(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Float {
            val dr = (a.red - b.red) * 255; val dg = (a.green - b.green) * 255; val db = (a.blue - b.blue) * 255
            return kotlin.math.sqrt(dr * dr + dg * dg + db * db)
        }
        for (a in AllPalettes) for (b in AllPalettes) if (a !== b) {
            // Canvas, ink and accent together: a theme is its ground, its type and its one colour.
            val d = dist(a.canvas, b.canvas) + dist(a.ink, b.ink) + dist(a.accent, b.accent)
            assertTrue("${a.name} and ${b.name} are too alike ($d)", d > 90f)
        }
    }

    /** Pictures are dimmed under the dark themes that light the page warmly or by moonlight, never on light ones. */
    @Test fun darkThemesWithAtmosphereDimPictures() {
        for (p in listOf(LamplightPalette, ForestPalette, MidnightPalette)) assertTrue(p.name, p.imageBrightness < 1f)
        for (p in AllPalettes.filter { !it.dark }) assertEquals(p.name, 1f, p.imageBrightness)
        assertEquals(0f, HighContrastPalette.grain)
    }

    /** High contrast lives up to its name: text at AAA (7:1) on every surface, marks at 4.5:1. */
    @Test fun highContrastReachesAaa() {
        val p = HighContrastPalette
        for (bg in listOf(p.page, p.raised, p.sunken, p.canvas)) {
            assertTrue(Contrast.ratio(p.ink, bg) >= 7.0); assertTrue(Contrast.ratio(p.inkSoft, bg) >= 7.0)
            assertTrue(Contrast.ratio(p.accent, bg) >= 7.0)
        }
        assertTrue(Contrast.ratio(p.inkFaint, p.page) >= 4.5)
    }
}
