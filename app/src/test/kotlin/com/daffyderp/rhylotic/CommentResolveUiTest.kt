package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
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

/** Resolving and reopening a comment from the comments sheet, through the sheet's own buttons. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class CommentResolveUiTest {
    @get:Rule val compose = createComposeRule()

    private val body = "The ferry left late. Mara counted the lamps along the wall."

    private fun open(comments: List<NoteComment>, actions: EditorActions) {
        val state = SampleData.editorFormatted.copy(formatted = false, body = body)
        compose.setContent { RhyloticTheme { EditorContent(state, emptyList(), emptyList(), actions, comments = comments) } }
        compose.waitForIdle()
        compose.runOnUiThread { compose.liveEditor().onCommentTap!!.invoke(comments.first().id) }
        compose.waitForIdle()
    }

    @Test fun resolveFromTheSheet() {
        val calls = mutableListOf<Pair<Long, Boolean>>()
        open(listOf(NoteComment(7, "n", "the lamps", 34, "Count them in chapter two?", createdAt = 1_766_000_000_000)), EditorActions(onResolveComment = { id, done -> calls += id to done }))
        // Robolectric's touches don't reach a bottom sheet's window; its click action does.
        compose.onNodeWithText("Resolve").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(listOf(7L to true), calls)
    }

    @Test fun reopenAResolvedOne() {
        val calls = mutableListOf<Pair<Long, Boolean>>()
        val resolved = NoteComment(8, "n", "the ferry", 4, "Earlier boat?", createdAt = 1_766_000_000_000, resolvedAt = 1_766_100_000_000)
        val open = NoteComment(9, "n", "the wall", 50, "Which wall?", createdAt = 1_766_000_000_000)
        open(listOf(open, resolved), EditorActions(onResolveComment = { id, done -> calls += id to done }))
        // Resolved comments fold away under "Resolved · 1"; show them, then reopen.
        compose.onNodeWithText("Show").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText("Reopen").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(listOf(8L to false), calls)
    }
}
