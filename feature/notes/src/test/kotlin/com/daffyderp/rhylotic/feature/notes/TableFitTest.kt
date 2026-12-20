package com.daffyderp.rhylotic.feature.notes

import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.feature.notes.editor.LiveTables
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** How table columns share the page, in Read, Write and the table editor. */
class TableFitTest {
    private fun fit(natural: List<Float>, word: List<Float>, available: Float) =
        TableFit.fit(natural, word, available, gap = 18f, minCol = 84f, maxCol = 220f, squeezeMin = 48f)

    @Test fun aTableThatFitsKeepsItsNaturalWidths() {
        val r = fit(listOf(60f, 120f, 300f), listOf(50f, 60f, 90f), available = 600f)
        assertFalse(r.scrolls)
        // Short columns take the minimum, long cells wrap at the widest a column is drawn.
        assertEquals(listOf(84f, 120f, 220f), r.widths)
    }

    @Test fun aTableTooWideShrinksTowardItsWordsAndFillsThePage() {
        // The decision table at large text: a short label column and a long header.
        val r = fit(listOf(150f, 420f), listOf(140f, 130f), available = 312f)
        assertFalse("it fits by wrapping, so it doesn't scroll", r.scrolls)
        assertEquals("the columns and gap fill the page", 312f, r.total + 18f, 0.01f)
        assertTrue("no column narrower than its longest word: ${r.widths}", r.widths[0] >= 140f && r.widths[1] >= 130f)
    }

    @Test fun onlyATableWhoseWordsCannotFitScrolls() {
        val r = fit(List(5) { 160f }, List(5) { 150f }, available = 312f)
        assertTrue(r.scrolls)
        assertEquals("each column at its longest word", List(5) { 150f }, r.widths)
    }

    @Test fun aColumnOfShortWordsCanGoNarrowerThanTheRoomyMinimum() {
        val r = fit(listOf(30f, 30f, 30f, 30f), listOf(30f, 30f, 30f, 30f), available = 250f)
        assertFalse(r.scrolls)
        assertTrue(r.total + 3 * 18f <= 250.01f)
    }

    // ---------------------------------------------------------------- Write

    @Test fun writeTableGapsCloseUpBeforeGivingUp() {
        val size = 40f
        assertEquals("roomy", size * LiveTables.GAP_WIDE, LiveTables.gapFor(100f, 4, size, 1000f))
        // 4 columns, 3 gaps: 1.4x doesn't fit (168 px), 1.0x does.
        assertEquals(40f, LiveTables.gapFor(880f, 4, size, 1000f)!!, 0.01f)
        assertEquals("closing toward 0.6x", 24.5f, LiveTables.gapFor(1000f - 3 * 24.5f, 4, size, 1000f)!!, 0.01f)
        assertNull("too wide even then", LiveTables.gapFor(990f, 4, size, 1000f))
    }

    // ---------------------------------------------------------------- the table editor

    @Test fun cellsAreMeasuredOncePerText() {
        val w = CellWidths { text, header -> text.length * (if (header) 12 else 10) }
        val rows = listOf(listOf("Name", "Words"), listOf("The harbour", "3,200"), listOf("Letters", "980"))
        assertEquals(110, w.widest(rows, 0))
        assertEquals(60, w.widest(rows, 1))
        val first = w.measured
        assertEquals(6, first)
        // A keystroke in one cell: only its new text is measured.
        val typed = rows.toMutableList().also { it[1] = listOf("The harbourx", "3,200") }
        w.widest(typed, 0); w.widest(typed, 1)
        assertEquals(first + 1, w.measured)
    }

    @Test fun theFocusedColumnNeverNarrowsUntilFocusLeaves() {
        val h = ColumnHold()
        assertEquals(listOf(200.dp, 90.dp), h.apply(listOf(200.dp, 90.dp), focusedCol = 0, columnCount = 2))
        // Typing shortened its widest cell: it holds.
        assertEquals(listOf(200.dp, 90.dp), h.apply(listOf(120.dp, 90.dp), focusedCol = 0, columnCount = 2))
        // It may still widen.
        assertEquals(listOf(240.dp, 90.dp), h.apply(listOf(240.dp, 90.dp), focusedCol = 0, columnCount = 2))
        // Other columns follow their cells.
        assertEquals(listOf(240.dp, 70.dp), h.apply(listOf(120.dp, 70.dp), focusedCol = 0, columnCount = 2))
        // Focus moves on: it settles.
        assertEquals(listOf(120.dp, 70.dp), h.apply(listOf(120.dp, 70.dp), focusedCol = 1, columnCount = 2))
        // Columns rearranged: nothing held from before.
        h.apply(listOf(120.dp, 300.dp), focusedCol = 1, columnCount = 2)
        h.reset()
        assertEquals(listOf(120.dp, 80.dp), h.apply(listOf(120.dp, 80.dp), focusedCol = 1, columnCount = 2))
    }
}
