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
}
