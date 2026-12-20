package com.daffyderp.rhylotic.feature.notes

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.daffyderp.rhylotic.core.designsystem.palette
import com.daffyderp.rhylotic.core.model.ThemeChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The places dock's row arithmetic and the fan's scrim, without drawing anything. */
class DockRowsTest {
    // Notes, Tasks, Web, Settings: least widths in px, Settings the widest as in the real dock.
    private val need = listOf(66, 63, 44, 98)

    @Test fun mirroredRowPairsTheCellsAndPutsTheCentreInTheMiddle() {
        val w = mirroredRow(need, 144, 530)!!
        assertEquals(5, w.size)
        assertEquals(530, w.sum())
        assertEquals("Notes and Settings", w[0], w[4])
        assertEquals("Tasks and Web", w[1], w[3])
        assertTrue("each pair holds its wider label", w[0] >= 98 && w[1] >= 63 && w[2] >= 144)
    }

    @Test fun mirroredRowIsEqualWhenEverythingFitsAFifth() {
        assertEquals(listOf(120, 120, 120, 120, 120), mirroredRow(need, 100, 600))
        // An odd pixel goes to the centre, so the halves stay equal.
        val w = mirroredRow(need, 100, 603)!!
        assertEquals(w[0] + w[1], w[3] + w[4])
        assertEquals(603, w.sum())
    }

    @Test fun mirroredRowGivesUpWhenThePairsDoNotFit() = assertNull(mirroredRow(need, 144, 2 * 98 + 2 * 63 + 143))

    @Test fun balancedRowKeepsTheHalvesEqualWithoutMirroring() {
        // Too narrow to mirror (2*98 + 2*63 + 144 = 466), wide enough to balance (2*142 + 144 = 428).
        assertNull(mirroredRow(need, 144, 440))
        val w = balancedRow(need, 144, 440)!!
        assertEquals(440, w.sum())
        assertEquals("the halves are equal, so the centre is on the axis", w[0] + w[1], w[3] + w[4])
        for (i in need.indices) assertTrue("cell $i (${w.filterIndexed { k, _ -> k != 2 }[i]}) holds its label (${need[i]})", w.filterIndexed { k, _ -> k != 2 }[i] >= need[i])
        assertTrue(w[2] >= 144)
        assertNull(balancedRow(need, 144, 427))
    }

    @Test fun plainRowSharesEquallyOrByNeed() {
        assertEquals(listOf(100, 100, 100, 100), plainRow(need, 400))
        assertEquals(listOf(68, 65, 46, 100), plainRow(need, 279))
        assertNull(plainRow(need, 270))
    }

    private fun contrast(a: Color, b: Color): Float {
        val la = a.luminance(); val lb = b.luminance()
        return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
    }

    /**
     * On Ink and Lamplight the scrim is strong enough that the list's text under it (ink or soft
     * ink, on the page or on a card) is no longer legible: under 1.5:1 against the scrimmed paper.
     */
    @Test fun theDarkScrimsHideTheListText() {
        for (theme in listOf(ThemeChoice.DARK, ThemeChoice.NIGHT)) {
            val p = theme.palette(false)
            val scrim = fanScrim(p)
            assertTrue("${p.name}: scrim alpha ${scrim.alpha}", scrim.alpha >= 0.8f)
            for (text in listOf(p.ink, p.inkSoft)) for (paper in listOf(p.page, p.raised)) {
                val c = contrast(scrim.compositeOver(text), scrim.compositeOver(paper))
                assertTrue("${p.name}: text under the scrim reads at ${"%.2f".format(c)}:1", c < 1.5f)
            }
        }
        // Paper keeps its warm half-strength brown: the cards' continuous backing covers the gaps.
        assertEquals(FanScrimLightAlpha, fanScrim(ThemeChoice.LIGHT.palette(false)).alpha, 0.01f)
    }
}
