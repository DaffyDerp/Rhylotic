package com.daffyderp.rhylotic.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Colours of the shared controls (DESIGN.md §3): placeholders read at 4.5:1 because a placeholder is
 * often a field's only label, and a switch that is on is ink, never the accent (nor near it), which belongs to the
 * screen's one primary action.
 */
class SettingsColoursTest {
    /** Every theme with every accent: a switch must never be confused with any accent the person can choose. */
    private val palettes = AllPaletteVariants

    @Test fun placeholdersAreInkSoftAndReachTextContrastOnTheWell() {
        for (p in palettes) {
            assertEquals(p.name, p.inkSoft, placeholderColor(p))
            // The field's well at rest (sunken) and focused (raised on Paper, a lifted sunken in the dark themes).
            val focused = if (p.dark) lift(p.sunken, 0.04f) else p.raised
            for ((well, bg) in listOf("sunken" to p.sunken, "focused" to focused)) {
                val r = Contrast.ratio(placeholderColor(p), bg)
                assertTrue("${p.name} placeholder on $well: $r", r >= Contrast.TEXT)
            }
        }
    }

    /** Simple RGB distance, 0..441. */
    private fun distance(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Float {
        val dr = (a.red - b.red) * 255; val dg = (a.green - b.green) * 255; val db = (a.blue - b.blue) * 255
        return kotlin.math.sqrt(dr * dr + dg * dg + db * db)
    }

    /**
     * A switch that is on is ink: clearly not the accent in any theme (Lamplight's gilt, ~(224,184,98),
     * sat 39 apart from its amber accent, so Settings read as all amber), and at 3:1 against its surface.
     */
    @Test fun aSwitchThatIsOnIsClearlyNotTheAccent() {
        // The old gilt track fails the threshold in Lamplight: the test would have caught it.
        assertTrue(distance(LamplightPalette.gilt, LamplightPalette.accent) < SWITCH_ACCENT_DISTANCE)
        for (p in palettes) {
            val d = distance(switchOnColor(p), p.accent)
            assertTrue("${p.name} (${p.accent}): switch on is $d from the accent", d >= SWITCH_ACCENT_DISTANCE)
            // A control's state must show at 3:1 (WCAG 1.4.11): the filled track against the empty one, the card and the page.
            for ((what, bg) in listOf("off track" to p.sunken, "card" to p.raised, "page" to p.page)) {
                val r = Contrast.ratio(switchOnColor(p), bg)
                assertTrue("${p.name} switch on vs $what: $r", r >= Contrast.LARGE)
            }
            // The thumb stands out from the lit track (the dark themes' pale ink track gets a dark thumb).
            val on = Contrast.ratio(switchThumbColor(p, true), switchOnColor(p))
            assertTrue("${p.name} thumb on the lit track: $on", on >= Contrast.LARGE)
        }
    }

    private companion object {
        /** Far enough apart in RGB to read as different colours at a glance, not two shades of one. */
        const val SWITCH_ACCENT_DISTANCE = 80f
    }
}
