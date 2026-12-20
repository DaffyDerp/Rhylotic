package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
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
 * Renaming a character with Replace all: the cursor stays in the word it was in (it kept its
 * offset, so with a longer name it landed letters to the left, inside another word), and the slip
 * says how many were replaced instead of turning to a red "No matches" as if something had failed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class ReplaceAllCaretUiTest {
    @get:Rule val compose = createComposeRule()

    private val body = "Hollis went below. Hollis said nothing. Marit stayed on deck. Later Hollis came up."

    @Test fun theCursorStaysInItsWordAndTheSlipSaysHowMany() {
        val state = SampleData.editorFormatted.copy(formatted = false, body = body)
        val at = body.indexOf("stayed")
        compose.setContent { RhyloticTheme { EditorContent(state, emptyList(), emptyList(), EditorActions(), initialFind = "", initialCursor = at) } }
        compose.onNodeWithContentDescription("Replace and options").performClick()
        compose.runOnUiThread { compose.liveEditor().setSelection(at) }
        compose.onNodeWithContentDescription("Find in note").performTextReplacement("Hollis")
        compose.waitForText("of 3", substring = true)
        compose.onNodeWithContentDescription("Replace with").performTextReplacement("Trevanion")
        compose.onNodeWithText("Replace all").performClick()
        val renamed = body.replace("Hollis", "Trevanion")
        compose.waitForNoteText(renamed)
        compose.waitForIdle()
        assertEquals("the cursor is still before “stayed”", renamed.indexOf("stayed"), compose.liveEditor().selectionStart)
        compose.waitForText("Replaced 3")
        val color = compose.onNodeWithTag("find-count", useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString()
        assertEquals("Replaced 3", color)
    }
}
