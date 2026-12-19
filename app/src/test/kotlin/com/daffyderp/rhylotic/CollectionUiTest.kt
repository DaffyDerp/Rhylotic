package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.CollectionField
import com.daffyderp.rhylotic.core.model.PropValue
import com.daffyderp.rhylotic.core.model.ViewType
import com.daffyderp.rhylotic.feature.notes.CollectionActions
import com.daffyderp.rhylotic.feature.notes.CollectionContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class CollectionUiTest {
    @get:Rule val compose = createComposeRule()
    private val today = LocalDate.of(2026, 12, 18)

    @Test fun boardCardMovesToAnotherColumn() {
        var moved: Triple<String, CollectionField, PropValue?>? = null
        compose.setContent { RhyloticTheme { CollectionContent(SampleData.collection(ViewType.BOARD), CollectionActions(onSetValue = { id, f, v -> moved = Triple(id, f, v) }), today) } }
        compose.onNodeWithContentDescription("Move The Overstory").performClick()
        compose.onNode(hasText("Reading") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        assertEquals("b2", moved!!.first)
        assertEquals("status", moved!!.second.key)
        assertEquals(PropValue.One("Reading"), moved!!.third)
        // TalkBack hears where it went.
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Moved The Overstory to Reading")).assertExists()
    }

    @Test fun tableRowsOpenTheirNote() {
        var opened: String? = null
        compose.setContent { RhyloticTheme { CollectionContent(SampleData.collection(ViewType.TABLE), CollectionActions(onOpenNote = { opened = it }), today) } }
        compose.onNodeWithText("Piranesi").performClick()
        assertEquals("b4", opened)
    }

    @Test fun sortingAskedFromTheMenuReachesTheView() {
        var sorted: String? = null
        compose.setContent { RhyloticTheme { CollectionContent(SampleData.collection(ViewType.LIST), CollectionActions(onSort = { _, s -> sorted = s?.field }), today) } }
        compose.onNodeWithContentDescription("Sort List").performClick()
        compose.onNode(hasText("Rating") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(SampleData.books.field("rating")!!.id, sorted)
    }

    @Test fun calendarShowsTheDaysItems() {
        compose.setContent { RhyloticTheme { CollectionContent(SampleData.collection(ViewType.CALENDAR), today = today) } }
        compose.onNodeWithText("A Wizard of Earthsea").assertExists()
        compose.onNodeWithText("4 books without a finished on").assertExists()
        compose.onNodeWithContentDescription("Dec 4, 2026, 1 book").performClick()
        compose.onNodeWithText("The Name of the Rose").assertExists()
    }

    @Test fun emptyCollectionOffersTheFirstItem() {
        var made = false
        compose.setContent { RhyloticTheme { CollectionContent(SampleData.collection(ViewType.GALLERY, empty = true), CollectionActions(onNewItem = { made = true })) } }
        compose.onNode(hasText("No books yet")).assertExists()
        compose.onNode(hasText("New book") and hasClickAction()).performClick()
        assertEquals(true, made)
    }
}
