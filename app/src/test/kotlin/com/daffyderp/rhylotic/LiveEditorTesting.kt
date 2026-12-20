package com.daffyderp.rhylotic

import androidx.compose.ui.test.junit4.ComposeTestRule
import com.daffyderp.rhylotic.feature.notes.editor.LiveEditText

/**
 * The note body is a native text view (live preview), which Compose's text actions can't reach.
 * These type into it the way a keyboard does: one character at a time at the cursor.
 */
fun ComposeTestRule.liveEditor(): LiveEditText {
    waitForIdle()
    return LiveEditText.attached.lastOrNull() ?: throw AssertionError("No live editor on screen")
}

fun ComposeTestRule.typeInNote(text: String) {
    val v = liveEditor()
    runOnUiThread {
        v.requestFocus()
        for (c in text) v.editableText.insert(v.selectionStart.coerceAtLeast(0), c.toString())
    }
    waitForIdle()
}

fun ComposeTestRule.clearNote() {
    val v = liveEditor()
    runOnUiThread { v.editableText.clear() }
    waitForIdle()
}

/** The whole note (a long one is in the view a window at a time). */
fun ComposeTestRule.noteText(): String = liveEditor().textString()

/** Find works off the main thread a moment after typing pauses: waits until [text] is on screen. */
fun ComposeTestRule.waitForText(text: String, substring: Boolean = false, timeoutMs: Long = 5_000) {
    waitUntil(timeoutMs) { onAllNodes(androidx.compose.ui.test.hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty() }
}

/** Waits until the note's text is [expected] (Replace all works off the main thread). */
fun ComposeTestRule.waitForNoteText(expected: String, timeoutMs: Long = 5_000) {
    waitUntil(timeoutMs) { liveEditor().textString() == expected }
}
