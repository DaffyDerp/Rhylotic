package com.daffyderp.rhylotic

import androidx.compose.ui.test.junit4.createComposeRule
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * While find is open, typing used to clear every highlight until the next search landed 120 ms
 * later (a flicker at each keystroke). Now the last result's highlights move with the edit, those
 * it touched dropped, until the new result arrives.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class FindHighlightsCarryTest {
    @get:Rule val compose = createComposeRule()

    private val body = "cat one cat two cat"

    private fun open() {
        val state = SampleData.editorFormatted.copy(formatted = false, body = body)
        compose.setContent { RhyloticTheme { EditorContent(state, emptyList(), emptyList(), EditorActions(), initialFind = "cat", initialCursor = 0) } }
        compose.waitUntil(5_000) { compose.liveEditor().shownMatches == listOf(0..2, 8..10, 16..18) }
    }

    /** Types [text] at [at] as a keyboard does, then lets two frames pass: far less than find's pause. */
    private fun typeAt(at: Int, text: String) {
        val v = compose.liveEditor()
        compose.runOnUiThread { v.requestFocus(); v.setSelection(at); v.editableText.insert(at, text) }
        compose.mainClock.advanceTimeByFrame(); compose.mainClock.advanceTimeByFrame()
    }

    @Test fun highlightsMoveWithTypingUntilTheNextResult() {
        open()
        compose.mainClock.autoAdvance = false
        // Between the first and second match: the first stays, the others move on by one.
        typeAt(4, "x")
        assertEquals("cat xone cat two cat", compose.liveEditor().text.toString())
        assertEquals(listOf(0..2, 9..11, 17..19), compose.liveEditor().shownMatches)
        // Typing inside a match drops just that one (it may no longer match).
        typeAt(10, "z")
        assertEquals("cat xone czat two cat", compose.liveEditor().text.toString())
        assertEquals(listOf(0..2, 18..20), compose.liveEditor().shownMatches)
        // Once typing pauses, the new search says where they are.
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000) { compose.liveEditor().shownMatches == listOf(0..2, 18..20) && compose.onAllNodes(androidx.compose.ui.test.hasText("1 of 2")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun deletingBeforeMatchesMovesThemBack() {
        open()
        compose.mainClock.autoAdvance = false
        val v = compose.liveEditor()
        compose.runOnUiThread { v.requestFocus(); v.editableText.delete(4, 6) } // "on"
        compose.mainClock.advanceTimeByFrame(); compose.mainClock.advanceTimeByFrame()
        assertEquals("cat e cat two cat", v.text.toString())
        assertEquals(listOf(0..2, 6..8, 14..16), v.shownMatches)
        compose.mainClock.autoAdvance = true
    }
}
