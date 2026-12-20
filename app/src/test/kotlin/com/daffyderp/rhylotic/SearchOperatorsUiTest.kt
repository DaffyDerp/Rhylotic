package com.daffyderp.rhylotic

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class SearchOperatorsUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun savedSearchesAndTipsShowWhenSearchIsEmpty() {
        val queries = mutableListOf<String>(); val removed = mutableListOf<String>()
        compose.setContent {
            RhyloticTheme {
                NotesListContent(SampleData.searchSaved, SampleData.paged(SampleData.summaries),
                    NotesListActions(onQuery = { queries += it }, onRemoveSavedSearch = { removed += it }), initialSearchOpen = true)
            }
        }
        compose.onNodeWithText("SAVED").assertIsDisplayed()
        compose.onNodeWithText("#chapter-3 has:task").performClick()
        compose.onNodeWithContentDescription("Remove saved search has:comment").performClick()
        // The tips sit below the fold on a phone once opened; tap through semantics, as TalkBack does.
        compose.onNodeWithText("Search tips").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Pinned notes (also locked)").assertExists()
        compose.onNode(SemanticsMatcher("Search with is:pinned") { n -> n.config.getOrNull(SemanticsActions.OnClick)?.label == "Search with is:pinned" }).performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("#chapter-3 has:task", "is:pinned"), queries)
        assertEquals(listOf("has:comment"), removed)
    }

    @Test fun eachOperatorIsAChipThatTakesItselfOut() {
        val removedAt = mutableListOf<Int>(); var saveTaps = 0; val unsaved = mutableListOf<String>()
        compose.setContent {
            RhyloticTheme {
                NotesListContent(SampleData.searchOperators.copy(savedSearches = emptyList()), SampleData.paged(SampleData.searchResults.take(1)),
                    NotesListActions(onRemoveOperator = { removedAt += it }, onSaveSearch = { saveTaps++ }, onRemoveSavedSearch = { unsaved += it }), initialSearchOpen = true)
            }
        }
        for (label in listOf("#chapter-3", "open tasks", "edited since 2026-12-01")) compose.onNodeWithText(label).assertIsDisplayed()
        compose.onNodeWithText("open tasks").performClick()
        // TalkBack hears what the tap does.
        val labels = compose.onNode(SemanticsMatcher("has Remove label") { n -> n.config.getOrNull(SemanticsActions.OnClick)?.label == "Remove edited since 2026-12-01" }, useUnmergedTree = true)
        labels.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf(1, 2), removedAt)
        compose.onNodeWithText("Save search").performClick()
        assertEquals(1, saveTaps)
    }

    @Test fun aSavedSearchSaysSoAndCanBeUnsaved() {
        val unsaved = mutableListOf<String>()
        compose.setContent {
            RhyloticTheme {
                NotesListContent(SampleData.searchOperators, SampleData.paged(SampleData.searchResults.take(1)),
                    NotesListActions(onRemoveSavedSearch = { unsaved += it }), initialSearchOpen = true)
            }
        }
        compose.onNodeWithText("Saved").performClick()
        assertEquals(listOf("ferry #chapter-3 has:task after:2026-12-01"), unsaved)
    }
}
