package com.daffyderp.rhylotic

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.TextFind
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class FindInNoteUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun findCountsMatchesAndSteps() {
        val state = SampleData.editorFormatted.copy(formatted = false)
        val n = TextFind.matches(state.body, "the").size
        assertTrue("sample needs several matches", n >= 3)
        compose.setContent { RhyloticTheme { EditorContent(state, emptyList(), emptyList(), EditorActions(), initialFind = "") } }
        compose.onNodeWithContentDescription("Find in note").performTextReplacement("the")
        compose.onNodeWithText("of $n", substring = true).assertExists()
        compose.onNodeWithContentDescription("Next match").performClick()
        compose.onNodeWithContentDescription("Previous match").performClick()
        compose.onNodeWithContentDescription("Previous match").performClick()
        compose.onNodeWithText("$n of $n").assertExists() // wraps round from the first to the last
        compose.onNodeWithContentDescription("Find in note").performTextReplacement("zzzz")
        compose.onNodeWithText("No matches").assertExists()
        compose.onNodeWithContentDescription("Close find").performClick()
        assertTrue(compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Find in note")).fetchSemanticsNodes().isEmpty())
    }

    @Test fun aSearchResultOpensWithItsWordFound() {
        var opened: Pair<String, String>? = null
        compose.setContent { RhyloticTheme { com.daffyderp.rhylotic.feature.notes.NotesListContent(SampleData.searching, SampleData.paged(SampleData.searchResults), com.daffyderp.rhylotic.feature.notes.NotesListActions(onOpenSearchResult = { id, w -> opened = id to w }), initialSearchOpen = true) } }
        compose.onNodeWithText("Foxglove care").performClick()
        org.junit.Assert.assertEquals(SampleData.searchResults[2].id to "foxglove", opened)
    }

    @Test fun aNoteOpenedWithAWordShowsTheTextAndTheMatch() {
        var formatted: Boolean? = null
        compose.setContent { RhyloticTheme { EditorContent(SampleData.editorFormatted, emptyList(), emptyList(), EditorActions(onFormatted = { formatted = it }), initialFind = "foxglove") } }
        compose.waitForIdle()
        org.junit.Assert.assertEquals(false, formatted) // switched to the text, where matches can be marked
        compose.onNodeWithText("1 of", substring = true).assertExists()
    }
}
