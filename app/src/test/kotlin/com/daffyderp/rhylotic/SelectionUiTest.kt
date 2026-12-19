package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class SelectionUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun selectSeveralThenPinAndTrashThemTogether() {
        var pinned: Pair<List<String>, Boolean>? = null
        var trashed: List<String>? = null
        var opened: String? = null
        compose.setContent {
            RhyloticTheme {
                NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(
                    onOpenNote = { opened = it }, onPinMany = { ids, p -> pinned = ids to p }, onTrashMany = { trashed = it },
                ))
            }
        }
        val a = SampleData.summaries[0]; val b = SampleData.summaries[1]
        // TalkBack's "Select" action (the long-press menu has the same item) starts selection.
        val row = compose.onNode(hasText(a.displayTitle) and hasClickAction(), useUnmergedTree = false)
        val select = row.fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == "Select" }
        compose.runOnIdle { select.action() }
        compose.onNodeWithText("1 selected").assertExists()
        // Now a tap chooses instead of opening.
        compose.onNodeWithText(b.displayTitle).performClick()
        compose.onNodeWithText("2 selected").assertExists()
        assertEquals(null, opened)
        // The tag dialog itself (a standard text-field dialog) can't settle under Robolectric; tagging is tested in the repository.
        // The actions are labelled in the selection dock, in the bottom dock's place.
        compose.onNode(hasText("Pin") and hasClickAction() and hasAnyAncestor(hasTestTag("selection-dock"))).performClick()
        assertEquals(listOf(a.id, b.id) to true, pinned)
        assertTrue(compose.onAllNodes(hasText("selected", substring = true)).fetchSemanticsNodes().isEmpty()) // done: selection ends
        // Select again and trash both.
        compose.runOnIdle { compose.onNode(hasText(a.displayTitle) and hasClickAction()).fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == "Select" }.action() }
        compose.onNodeWithText(b.displayTitle).performClick()
        compose.onNode(hasText("Trash") and hasClickAction() and hasAnyAncestor(hasTestTag("selection-dock"))).performClick()
        assertEquals(listOf(a.id, b.id), trashed)
    }
}
