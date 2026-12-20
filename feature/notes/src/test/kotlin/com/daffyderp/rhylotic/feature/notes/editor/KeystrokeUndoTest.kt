package com.daffyderp.rhylotic.feature.notes.editor

import android.graphics.Typeface
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * One keystroke is one undo step, whatever the editor did after it (a list continued or ended, a
 * smart quote or dash), and Redo puts it back the same way; Undo past the start changes nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeystrokeUndoTest {
    private lateinit var v: LiveEditText
    private val theme = LiveTheme(
        ink = 0xFF111111.toInt(), inkSoft = 0xFF555555.toInt(), inkFaint = 0xFF999999.toInt(), accent = 0xFF7B2C30.toInt(), onAccent = -1,
        accentWash = 0x337B2C30, highlight = 0x55FFDD00, codeWell = 0x22000000, match = 0x55FFDD00, matchCurrent = 0x99FFDD00.toInt(),
        calloutNote = 0x22000000, calloutWarning = 0x22FF0000, calloutTip = 0x2200FF00,
        textSize = 40f, lineHeight = 1.6f,
        face = { w, it, _ -> Typeface.create(Typeface.SERIF, if (w >= 600) (if (it) Typeface.BOLD_ITALIC else Typeface.BOLD) else if (it) Typeface.ITALIC else Typeface.NORMAL) },
    )

    @Before fun setUp() {
        v = LiveEditText(ApplicationProvider.getApplicationContext())
        v.theme = theme
        v.isFocusedForStyling = true
    }

    private fun type(s: String) { for (c in s) v.editableText.insert(v.selectionStart, c.toString()) }
    private fun text() = v.text.toString()

    @Test fun enterInAListIsOneStep() {
        v.setMarkdown("- one")
        type("\n")
        assertEquals("- one\n- ", text())
        assertTrue(v.undo())
        assertEquals("one Undo takes the whole keystroke back", "- one", text())
        assertEquals(5, v.selectionStart)
        assertFalse("and nothing else was recorded", v.undo())
        assertEquals("- one", text())
        assertTrue(v.redo())
        assertEquals("- one\n- ", text())
        assertEquals(8, v.selectionStart)
        assertFalse(v.redo())
    }

    @Test fun enterOnAnEmptyItemIsOneStep() {
        v.setMarkdown("- one\n- ")
        type("\n")
        assertEquals("the list ends", "- one\n", text())
        assertTrue(v.undo())
        assertEquals("- one\n- ", text())
        assertEquals(8, v.selectionStart)
        assertFalse(v.undo())
        assertTrue(v.redo())
        assertEquals("- one\n", text())
    }

    @Test fun aSmartDashIsOneStep() {
        v.setMarkdown("a")
        v.history.seal()
        type("-")
        type("-")
        assertEquals("a\u2014", text())
        assertTrue(v.undo())
        assertEquals("back to before the second hyphen was typed", "a-", text())
        assertTrue(v.redo())
        assertEquals("a\u2014", text())
    }

    @Test fun aSmartQuoteAndAnEllipsisAreOneStepEach() {
        v.setMarkdown("a ")
        type("\"")
        assertEquals("a \u201C", text())
        assertTrue(v.undo())
        assertEquals("a ", text())
        assertFalse("the straight quote was never a step of its own", v.undo())
        assertTrue(v.redo())
        assertEquals("a \u201C", text())

        v.setMarkdown("so")
        v.history.clear()
        type("...")
        assertEquals("so\u2026", text())
        assertTrue(v.undo())
        assertEquals("so..", text())
    }

    @Test fun undoPastTheStartChangesNothing() {
        v.setMarkdown("Kept")
        v.smartTypography = false
        type(" more")
        while (v.undo()) Unit
        assertEquals("Kept", text())
        repeat(3) { assertFalse(v.undo()) }
        assertEquals("Kept", text())
    }

    @Test fun historyStateIsReportedAsItChanges() {
        val told = ArrayList<Pair<Boolean, Boolean>>()
        v.onHistoryState = { u, r -> told += u to r }
        v.setMarkdown("x")
        v.smartTypography = false
        assertEquals(false to false, told.last())
        type("y")
        assertEquals(true to false, told.last())
        v.undo()
        assertEquals(false to true, told.last())
        v.redo()
        assertEquals(true to false, told.last())
        v.history = UndoHistory()
        assertEquals(false to false, told.last())
    }

    @Test fun aKeystrokeIsReportedOnce() {
        v.setMarkdown("")
        v.smartTypography = false
        var reports = 0
        v.onChange = { _, _, _ -> reports++ }
        type("words")
        assertEquals("one report per keystroke, not one for the text and another for the cursor", 5, reports)
        v.setSelection(2)
        assertEquals("a cursor move is still reported", 6, reports)
    }

    /** The parse follows a keystroke and its fix-up together, so later lines keep their places. */
    @Test fun smartQuotesKeepTheParseInStep() {
        v.setMarkdown("a\nSome **bold**", selStart = 1)
        type(" \"b\" \"c\"")
        assertEquals("a \u201Cb\u201D \u201Cc\u201D\nSome **bold**", text())
        val e = v.editableText
        val open = text().indexOf("**"); val close = text().lastIndexOf("**")
        val hidden = e.getSpans(0, e.length, HiddenSpan::class.java).map { e.getSpanStart(it) until e.getSpanEnd(it) }.sortedBy { it.first }
        assertEquals("the next line's marks are hidden where they are", listOf(open until open + 2, close until close + 2), hidden)
    }
}
