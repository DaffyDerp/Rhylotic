package com.daffyderp.rhylotic

import androidx.compose.ui.test.junit4.createComposeRule
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.CommentAnchor
import com.daffyderp.rhylotic.core.model.NoteComment
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Comments whose words moved far, or were rewritten, are looked for through the whole note only
 * once typing pauses (off the main thread), never at each keystroke; once found they stay marked.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class CommentSearchUiTest {
    @get:Rule val compose = createComposeRule()

    private val body = "The quiet field lay under snow.\n\n" + (1..4000).joinToString("\n\n") { "Paragraph $it, with a few words in it." }
    private fun comment(id: Long, quote: String, start: Int) = NoteComment(id, "n", quote, start, "A note", createdAt = 1_766_000_000_000)

    @Test fun typingNeverSearchesTheWholeNote() {
        // One whose words are far from where it was last seen; one whose words are gone.
        val comments = listOf(comment(1, "quiet field", body.length / 2), comment(2, "words rewritten since", 500))
        compose.setContent { RhyloticTheme { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = body), emptyList(), emptyList(), EditorActions(), comments = comments, initialCursor = body.length) } }
        val v = compose.liveEditor()
        // Once things settle, the far one is found and marked.
        compose.waitUntil(5_000) { v.shownComments.map { it.first } == listOf(1L) }
        assertEquals(4..14, v.shownComments.single().second)
        // Typing, a frame per keystroke, with no pause long enough to search.
        compose.mainClock.autoAdvance = false
        val before = CommentAnchor.wholeTextSearches.get()
        for (c in " and on") {
            compose.runOnUiThread { v.editableText.insert(v.selectionStart, c.toString()) }
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        assertEquals(body + " and on", compose.liveEditor().textString())
        assertEquals("no whole-note search while typing", before, CommentAnchor.wholeTextSearches.get())
        assertEquals(listOf(1L), v.shownComments.map { it.first })
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        // Typing before the words moves them; they are followed near their last place.
        // (A note this long is in the view a window at a time: going to its start brings the window there.)
        compose.runOnUiThread { v.setDocSelection(0); v.editableText.insert(v.selectionStart, "So. ") }
        compose.waitForIdle()
        compose.waitUntil(5_000) { v.shownComments.singleOrNull()?.second == 8..18 }
    }
}
