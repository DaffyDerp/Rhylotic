package com.daffyderp.rhylotic

import android.view.KeyEvent
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A hardware keyboard drives the editor: formatting, find, new note and the shortcuts card. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class EditorShortcutsUiTest {
    @get:Rule val compose = createComposeRule()

    private fun ctrl(code: Int, shift: Boolean = false) {
        val v = compose.liveEditor()
        val meta = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON or (if (shift) KeyEvent.META_SHIFT_ON else 0)
        compose.runOnUiThread { v.onKeyShortcut(code, KeyEvent(0, 0, KeyEvent.ACTION_DOWN, code, 0, meta)) }
        compose.waitForIdle()
    }

    /** A Ctrl chord as the framework delivers it to the focused view: through dispatchKeyShortcutEvent. */
    private fun chord(code: Int, shift: Boolean = false): Boolean {
        val v = compose.liveEditor()
        val meta = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON or (if (shift) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0)
        var handled = false
        compose.runOnUiThread { v.requestFocus(); handled = v.dispatchKeyShortcutEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, code, 0, meta)) }
        compose.waitForIdle()
        return handled
    }

    private fun exists(m: androidx.compose.ui.test.SemanticsMatcher) = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()

    @Test fun shortcuts() {
        var newNotes = 0
        val state = SampleData.editorFormatted.copy(formatted = false, body = "make this bold")
        compose.setContent { RhyloticTheme { EditorContent(state, emptyList(), emptyList(), EditorActions(onNewNote = { newNotes++ })) } }
        val v = compose.liveEditor()
        compose.runOnUiThread { v.setSelection(10, 14) }
        ctrl(KeyEvent.KEYCODE_B)
        assertEquals("make this **bold**", compose.noteText())
        ctrl(KeyEvent.KEYCODE_Z)
        assertEquals("make this bold", compose.noteText())
        ctrl(KeyEvent.KEYCODE_F)
        assertTrue("find opens", exists(hasContentDescription("Find in note")))
        ctrl(KeyEvent.KEYCODE_N)
        assertEquals(1, newNotes)
        ctrl(KeyEvent.KEYCODE_SLASH)
        assertTrue("the shortcuts card", exists(hasText("Keyboard shortcuts")))
    }

    @Test fun everyEditorChordDoesItsJob() {
        var switcher = 0; var searchAll = 0; var today = 0; var formatted: Boolean? = null
        val body = "tide tables"
        val state = SampleData.editorFormatted.copy(formatted = false, body = body)
        compose.setContent {
            RhyloticTheme {
                EditorContent(
                    state, emptyList(), emptyList(),
                    EditorActions(onQuickSwitch = { switcher++ }, onSearchAll = { searchAll++ }, onToday = { today++ }, onFormatted = { formatted = it }),
                )
            }
        }
        val v = compose.liveEditor()
        // Ctrl+I: italic around the selection, and off again.
        compose.runOnUiThread { v.setSelection(0, 4) }
        assertTrue(chord(KeyEvent.KEYCODE_I))
        assertEquals("*tide* tables", compose.noteText())
        assertTrue(chord(KeyEvent.KEYCODE_I))
        assertEquals(body, compose.noteText())
        // Ctrl+K: a link to a note around the selection; with none, an empty one with the cursor inside.
        compose.runOnUiThread { v.setSelection(5, 11) }
        assertTrue(chord(KeyEvent.KEYCODE_K))
        assertEquals("tide [[tables]]", compose.noteText())
        compose.runOnUiThread { v.setSelection(0) }
        assertTrue(chord(KeyEvent.KEYCODE_K))
        assertEquals("[[]]tide [[tables]]", compose.noteText())
        assertEquals(2, v.selectionStart)
        // Ctrl+P: the quick switcher.
        assertTrue(chord(KeyEvent.KEYCODE_P))
        assertEquals(1, switcher)
        // Ctrl+Shift+F: search every note (plain Ctrl+F is find in this note).
        assertTrue(chord(KeyEvent.KEYCODE_F, shift = true))
        assertEquals(1, searchAll)
        assertTrue("Ctrl+Shift+F doesn't open find in note", !exists(hasContentDescription("Find in note")))
        // Ctrl+O: the outline sheet.
        assertTrue(chord(KeyEvent.KEYCODE_O))
        assertTrue("the outline", exists(hasText("Outline")))
        // Ctrl+D: today's note.
        assertTrue(chord(KeyEvent.KEYCODE_D))
        assertEquals(1, today)
        // Ctrl+E: Read.
        assertTrue(chord(KeyEvent.KEYCODE_E))
        assertEquals(true, formatted)
        // A chord the editor doesn't know is left for the system.
        assertTrue(!chord(KeyEvent.KEYCODE_J))
    }
}
