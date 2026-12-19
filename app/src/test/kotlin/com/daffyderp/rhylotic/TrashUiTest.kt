package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.TrashActions
import com.daffyderp.rhylotic.feature.notes.TrashContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class TrashUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun restoreOneOrAllAndEmptyAfterAsking() {
        val done = mutableListOf<String>()
        compose.setContent { RhyloticTheme { TrashContent(SampleData.trashed, SampleData.folders, actions = TrashActions(onRestore = { done += "restore ${it.id}" }, onRestoreAll = { done += "all" }, onEmpty = { done += "empty" })) } }
        compose.onNodeWithText("3 notes, newest first", substring = true).assertExists()
        compose.onAllNodesWithText("Restore").onFirst().performClick()
        compose.onNodeWithContentDescription("Trash options").performClick()
        compose.onNode(hasText("Restore all") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Empty trash").performClick()
        compose.onNodeWithText("3 notes will be deleted for good", substring = true).assertExists()
        compose.onNode(hasText("Delete for good") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("restore x1", "all", "empty"), done)
    }
}
