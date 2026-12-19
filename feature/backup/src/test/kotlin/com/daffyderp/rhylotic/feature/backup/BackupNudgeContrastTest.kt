package com.daffyderp.rhylotic.feature.backup

import androidx.compose.ui.graphics.Color
import com.daffyderp.rhylotic.core.designsystem.InkPalette
import com.daffyderp.rhylotic.core.designsystem.LamplightPalette
import com.daffyderp.rhylotic.core.designsystem.PaperPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Back up now" must read on the nudge in every theme: WCAG AA for text, 4.5:1. */
class BackupNudgeContrastTest {
    @Test fun theActionReadsAtFourAndAHalfToOneInEveryTheme() {
        for (p in listOf(PaperPalette, InkPalette, LamplightPalette)) {
            val ratio = contrastRatio(nudgeActionColor(p), nudgeSurface(p))
            assertTrue("${p.name}: Back up now is ${"%.2f".format(ratio)}:1 on the nudge", ratio >= 4.5)
            // The message itself, in ink, reads easily too.
            assertTrue("${p.name}: message ink", contrastRatio(p.ink, nudgeSurface(p)) >= 7.0)
        }
    }

    @Test fun paperNeededADeeperGiltThanItsOwn() {
        // The old action was the plain gilt: under 4.5:1 on Paper's cream (the critic's complaint).
        assertTrue(contrastRatio(PaperPalette.gilt, nudgeSurface(PaperPalette)) < 4.5)
        // The dark themes' gilt already reads, so it stays the gilt.
        assertEquals(InkPalette.gilt, nudgeActionColor(InkPalette))
        assertEquals(LamplightPalette.gilt, nudgeActionColor(LamplightPalette))
    }

    @Test fun contrastRatioMatchesWcag() {
        assertEquals(21.0, contrastRatio(Color.Black, Color.White), 0.01)
        assertEquals(1.0, contrastRatio(Color.White, Color.White), 0.001)
        // #777777 on white is the classic 4.48:1.
        assertEquals(4.48, contrastRatio(Color(0xFF777777), Color.White), 0.02)
    }
}
