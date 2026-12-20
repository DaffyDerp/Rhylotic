package com.daffyderp.rhylotic.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Colours of the shared controls (DESIGN.md §3): placeholders read at 4.5:1 because a placeholder is
 * often a field's only label, and a switch that is on is gilt, never the accent, which belongs to the
 * screen's one primary action.
 */
class SettingsColoursTest {
    private val palettes = listOf(PaperPalette, InkPalette, LamplightPalette)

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

    @Test fun aSwitchThatIsOnIsGiltNotTheAccent() {
        for (p in palettes) {
            assertEquals(p.name, p.gilt, switchOnColor(p))
            assertNotEquals(p.name, p.accent, switchOnColor(p))
            // A control's state must show at 3:1 (WCAG 1.4.11): the filled track against the empty one and the card.
            for ((what, bg) in listOf("off track" to p.sunken, "card" to p.raised)) {
                val r = Contrast.ratio(switchOnColor(p), bg)
                assertTrue("${p.name} switch on vs $what: $r", r >= Contrast.LARGE)
            }
            // The thumb stands out from the lit track (Ink's steel and Lamplight's brass are pale, so their thumb turns dark).
            val on = Contrast.ratio(switchThumbColor(p, true), switchOnColor(p))
            assertTrue("${p.name} thumb on the lit track: $on", on >= Contrast.LARGE)
        }
    }
}
