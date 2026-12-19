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

fun ComposeTestRule.noteText(): String = liveEditor().text.toString()
