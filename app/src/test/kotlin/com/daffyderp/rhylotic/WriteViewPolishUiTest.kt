package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import com.daffyderp.rhylotic.feature.notes.OutlinePanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The write view's polish: the daily note's title in Read, the editor's own menu rows, the outline's grip, search tips' edge. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class WriteViewPolishUiTest {
    @get:Rule val compose = createComposeRule()

    private fun exists(tag: String) = compose.onAllNodes(androidx.compose.ui.test.hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun aDailyNoteReadsAsItsDateInWordsInRead() {
        var formatted by androidx.compose.runtime.mutableStateOf(true)
        compose.setContent { RhyloticTheme { EditorContent(SampleData.editorDaily.copy(formatted = formatted), emptyList(), emptyList(), EditorActions()) } }
        // Read: the words are the title, the ISO date (still the note's identity) a small line under it.
        compose.onNodeWithTag("daily-title").assertTextEquals("Saturday 19 December 2026")
        compose.onNodeWithTag("daily-iso").assertTextEquals("2026-12-19")
        // Write: the ISO title is the editable field again, the words under it.
        formatted = false
        compose.waitForIdle()
        assertTrue(!exists("daily-title"))
        compose.onNodeWithContentDescription("Title").assertTextEquals("2026-12-19")
        compose.onNodeWithText("Saturday 19 December 2026").assertExists()
    }

    @Test fun theEditorMenuIsTheAppsOwnRows() {
        var trashed = 0
        compose.setContent { RhyloticTheme { EditorContent(SampleData.editorRaw, emptyList(), emptyList(), EditorActions(onTrash = { trashed++ })) } }
        compose.onNodeWithContentDescription("More options").performClick()
        val row = compose.onNodeWithText("Move to trash").fetchSemanticsNode()
        assertEquals(Role.Button, row.config[SemanticsProperties.Role])
        with(compose.density) { assertTrue("a 48 dp row", row.size.height >= 48.dp.roundToPx()) }
        compose.onNodeWithText("Focus mode").assertExists()
        // The last row: the menu scrolls to it, as a finger would.
        compose.onNodeWithText("Move to trash").performScrollTo().performClick()
        // The sheet goes down first, then the row acts.
        compose.waitUntil(5_000) { trashed == 1 }
    }

    @Test fun theOutlineGripIsADragHandleNamedForItsSection() {
        compose.setContent { RhyloticTheme { OutlinePanel(SampleWriting.manuscript, 0, {}, { _, _ -> }, {}, {}) } }
        compose.onNodeWithContentDescription("Drag to move The ferry").assertExists()
        assertTrue(exists("outline-grip"))
    }

    @Test fun hideSearchTipsStartsOnTheTipsEdge() {
        compose.setContent {
            RhyloticTheme {
                NotesListContent(SampleData.searchSaved.copy(savedSearches = emptyList()), SampleData.paged(SampleData.summaries), NotesListActions(), initialSearchOpen = true, initialTipsOpen = true)
            }
        }
        val toggle = compose.onNodeWithText("Hide search tips", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
        val tip = compose.onNodeWithText("#novel", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
        val button = compose.onNodeWithTag("search-tips-toggle").fetchSemanticsNode().boundsInRoot
        val recent = compose.onNodeWithText("RECENT", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
        assertTrue("toggle words at $toggle (button $button), tips at $tip, recent $recent", kotlin.math.abs(toggle - tip) <= with(compose.density) { 1.dp.toPx() })
    }
}
