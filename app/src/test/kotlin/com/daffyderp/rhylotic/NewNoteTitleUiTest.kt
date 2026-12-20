package com.daffyderp.rhylotic

import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * A new note opens ready to type its title, and Enter at the title goes on into the text. (It
 * opened with nothing focused, a tap before any word; and Enter put a space at the end of the
 * title and stayed there, so every chapter began with two taps.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class NewNoteTitleUiTest {
    @get:Rule val compose = createComposeRule()

    private var title by mutableStateOf("")

    private fun open(body: String = "", focusTitle: Boolean = true) {
        compose.setContent {
            RhyloticTheme {
                EditorContent(
                    SampleData.editorFormatted.copy(formatted = false, title = title, body = body), emptyList(), emptyList(),
                    EditorActions(onTitle = { title = it }), focusTitle = focusTitle,
                )
            }
        }
        compose.runOnUiThread { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)) }
        compose.waitForIdle()
    }

    private fun titleFocused() = compose.onAllNodes(hasContentDescription("Title")).fetchSemanticsNodes().single().config.getOrElse(SemanticsProperties.Focused) { false }

    @Test fun aNewNoteOpensWithItsTitleReadyToType() {
        open()
        assertTrue("the title has the focus", titleFocused())
    }

    @Test fun anOpenedNoteDoesNotTakeTheFocus() {
        title = "Slack Water"
        open("Words already here.", focusTitle = false)
        assertTrue("nothing is focused for you", !titleFocused())
    }

    @Test fun enterAtTheTitleGoesOnIntoTheText() {
        open()
        compose.onNodeWithContentDescription("Title").performTextInput("Slack Water")
        compose.onNodeWithContentDescription("Title").performTextInput("\n")
        compose.waitForIdle()
        assertEquals("the title is as typed, with no space added", "Slack Water", title)
        assertTrue("the text has the focus", compose.liveEditor().hasFocus())
        compose.typeInNote("The last ferry left Garrow at ten.")
        assertEquals("The last ferry left Garrow at ten.", compose.noteText())
        assertEquals("Slack Water", title)
    }

    @Test fun theKeyboardsNextKeyDoesTheSame() {
        open("---\ngoal: 3000\n---\nThe last ferry.")
        compose.onNodeWithContentDescription("Title").performTextInput("Slack Water")
        compose.onNodeWithContentDescription("Title").performImeAction()
        compose.waitForIdle()
        val v = compose.liveEditor()
        assertTrue(v.hasFocus())
        assertEquals("the cursor starts the words, after the front matter", "---\ngoal: 3000\n---\n".length, v.selectionStart)
    }
}
