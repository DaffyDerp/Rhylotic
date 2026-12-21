package com.daffyderp.rhylotic

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
 * Typing faster than the note's state comes back. Every keystroke goes to the view model and returns
 * as the note's body a moment later; the editor took a late return for a change from outside, put the
 * older text back and left the cursor in the middle, so "Harbour notes" became "Hrbour notesa"
 * (seen on the emulator, journey 40, 2026-12-21).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class TypingAheadOfSaveTest {
    @get:Rule val compose = createComposeRule()

    private var body by mutableStateOf("")
    private val sent = mutableListOf<String>()

    private fun open(text: String = "") {
        body = text
        compose.setContent {
            RhyloticTheme {
                EditorContent(SampleData.editorFormatted.copy(formatted = false, body = body), emptyList(), emptyList(), EditorActions(onBody = { sent += it }))
            }
        }
        compose.waitForIdle()
        compose.runOnUiThread { compose.liveEditor().requestFocus() }
    }

    private fun type(s: String) = compose.runOnUiThread {
        val v = compose.liveEditor(); val at = v.selectionStart
        v.editableText.insert(at, s)
    }

    private fun comesBack(text: String) { compose.runOnUiThread { body = text }; compose.waitForIdle() }

    @Test fun aLateReturnOfWhatWasTypedLeavesTheTextAndCursorAlone() {
        open()
        type("H"); type("a")
        comesBack("H")
        assertEquals("nothing typed is taken back", "Ha", compose.noteText())
        assertEquals("the cursor stays after it", 2, compose.liveEditor().selectionStart)
        type("r")
        comesBack("Ha"); comesBack("Har")
        type("bour")
        comesBack("Harbour")
        assertEquals("Harbour", compose.noteText())
        assertEquals(7, compose.liveEditor().selectionStart)
    }

    @Test fun aChangeFromOutsideStillArrives() {
        open("Low tide")
        type("!")
        comesBack("Low tide!")
        comesBack("A restored version")
        assertEquals("A restored version", compose.noteText())
        // Going back to words that were typed (and saved) earlier is a change from outside too.
        comesBack("Low tide!")
        assertEquals("Low tide!", compose.noteText())
    }

    @Test fun typingBackToTheLastReturnIsStillSaved() {
        open("Tide")
        type("s")
        // Before "Tides" is back, the s is deleted: the note's body still reads "Tide" here, but the
        // view model holds "Tides" and must be told.
        compose.runOnUiThread { val v = compose.liveEditor(); v.editableText.delete(v.length() - 1, v.length()) }
        compose.waitForIdle()
        assertEquals(listOf("Tides", "Tide"), sent)
    }
}
