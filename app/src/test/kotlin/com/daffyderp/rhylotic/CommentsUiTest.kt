package com.daffyderp.rhylotic

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.NoteComment
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Margin comments: shown beside their words, opened from the margin, added from a selection, never changing the text. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class CommentsUiTest {
    @get:Rule val compose = createComposeRule()

    private val body = "Moved the foxgloves to the shade by the wall."
    private fun comment(id: Long, quote: String, start: Int, text: String) = NoteComment(id, "n", quote, start, text, createdAt = 1_766_000_000_000)

    private fun open(comments: List<NoteComment>, actions: EditorActions = EditorActions()) {
        val state = SampleData.editorFormatted.copy(formatted = false, body = body)
        compose.setContent { RhyloticTheme { EditorContent(state, emptyList(), emptyList(), actions, comments = comments) } }
        compose.waitForIdle()
    }

    @Test fun commentsSitOnTheirWordsAndOpenFromTheMargin() {
        open(listOf(comment(1, "foxgloves", 10, "Which variety?"), comment(2, "an old phrase", 3, "Gone now")))
        val v = compose.liveEditor()
        // Only the comment whose words are still there is drawn in the text.
        assertEquals(listOf(1L to (10..18)), v.shownComments)
        assertEquals(body, compose.noteText())
        compose.runOnUiThread { v.onCommentTap!!.invoke(1L) }
        compose.waitForIdle()
        compose.onNodeWithText("Which variety?").assertExists()
        // The detached one is kept and says why it isn't in the text.
        compose.onNodeWithText("These words have changed; the comment is kept.").assertExists()
    }

    @Test fun addingACommentFromTheSelectionLeavesTheTextAlone() {
        var added: Triple<String, Int, String>? = null
        open(emptyList(), EditorActions(onAddComment = { q, at, b -> added = Triple(q, at, b) }))
        val v = compose.liveEditor()
        compose.runOnUiThread { v.setSelection(9, 20) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("More options").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Comment on selection").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText("“foxgloves”").assertExists()
        compose.onNodeWithContentDescription("Your note in the margin").performTextInput("Which variety?")
        compose.waitForIdle()
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        assertEquals(Triple("foxgloves", 10, "Which variety?"), added)
        assertEquals(body, compose.noteText())
    }

    @Test fun ctrlMCommentsOnTheWordAtTheCursor() {
        open(emptyList())
        val v = compose.liveEditor()
        compose.runOnUiThread { v.setSelection(30) } // inside "shade"
        compose.waitForIdle()
        compose.runOnUiThread { v.onShortcut!!.invoke(android.view.KeyEvent.KEYCODE_M, false) }
        compose.waitForIdle()
        compose.onNodeWithText("“shade”").assertExists()
    }


    @Test fun editingFromTheSheetUsesTheSlipAndCancelLeavesItAlone() {
        var edited: Pair<Long, String>? = null
        open(listOf(comment(1, "foxgloves", 10, "Which variety?")), EditorActions(onEditComment = { id, b -> edited = id to b }))
        compose.runOnUiThread { compose.liveEditor().onCommentTap!!.invoke(1L) }
        compose.waitForIdle()
        // Robolectric's touches don't reach a bottom sheet's window; its click action does.
        compose.onNodeWithText("Edit").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText("Edit comment").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        assertEquals(null, edited)
        assertEquals(0, compose.onAllNodes(androidx.compose.ui.test.hasTestTag("comment-slip")).fetchSemanticsNodes().size)
    }
}
