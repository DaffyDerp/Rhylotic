package com.daffyderp.rhylotic

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performSemanticsAction
import com.daffyderp.rhylotic.core.data.CollectionState
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.CollectionField
import com.daffyderp.rhylotic.core.model.FieldType
import com.daffyderp.rhylotic.core.model.FilterSpec
import com.daffyderp.rhylotic.core.model.NoteCollection
import com.daffyderp.rhylotic.core.model.PropValue
import com.daffyderp.rhylotic.core.model.ViewType
import com.daffyderp.rhylotic.feature.notes.CollectionActions
import com.daffyderp.rhylotic.feature.notes.CollectionContent
import com.daffyderp.rhylotic.feature.notes.CollectionPage
import com.daffyderp.rhylotic.feature.notes.CollectionUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Editing a collection through its pages: each change goes out as an edit of the stored collection. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class CollectionEditUiTest {
    @get:Rule val compose = createComposeRule()
    private val today = LocalDate.of(2026, 12, 18)

    /** Content whose edits apply to its own state, as the repository would. */
    private fun live(start: CollectionUi.Ready, page: CollectionPage?, extra: (CollectionActions) -> CollectionActions = { it }): () -> NoteCollection {
        var ui by mutableStateOf(start)
        compose.setContent {
            RhyloticTheme {
                CollectionContent(ui, extra(CollectionActions(onEdit = { change -> ui = CollectionUi.Ready(ui.state.copy(collection = change(ui.state.collection))) })), today, initialPage = page)
            }
        }
        return { ui.state.collection }
    }

    @Test fun draggingAFieldsGripMovesItDown() {
        val c = live(SampleData.collection(ViewType.TABLE) as CollectionUi.Ready, CollectionPage.Fields)
        val first = c().fields[0].name; val second = c().fields[1].name
        compose.onNodeWithContentDescription("Reorder $first", useUnmergedTree = true).performTouchInput {
            down(center); moveBy(Offset(0f, 40.dp.toPx())); moveBy(Offset(0f, 40.dp.toPx())); up()
        }
        compose.waitForIdle()
        assertEquals(listOf(second, first), c().fields.take(2).map { it.name })
    }

    @Test fun aFieldMovesUpWithTheTalkBackAction() {
        val c = live(SampleData.collection(ViewType.TABLE) as CollectionUi.Ready, CollectionPage.Fields)
        val first = c().fields[0].name; val second = c().fields[1].name
        val actions = compose.onNodeWithContentDescription("Reorder $second").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.CustomActions]
        compose.runOnUiThread { actions.first { it.label == "Move up" }.action() }
        compose.waitForIdle()
        assertEquals(listOf(second, first), c().fields.take(2).map { it.name })
    }

    @Test fun addingAFieldPutsItOnTheTable() {
        val c = live(SampleData.collection(ViewType.TABLE) as CollectionUi.Ready, CollectionPage.Fields)
        compose.onNodeWithText("Add a field").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Price")
        compose.onNodeWithText("Money").performClick()
        compose.onNodeWithText("Add").performClick()
        val f = c().fields.last()
        assertEquals("Price", f.name); assertEquals(FieldType.MONEY, f.type); assertEquals("price", f.key)
        assertTrue(c().views.first { it.type == ViewType.TABLE }.visible == null) // tables show every field
        compose.onNodeWithText("Price").assertExists() // back on the Fields list
    }

    @Test fun removingAFieldSaysHowManyValuesGo() {
        var removed: String? = null
        live(SampleData.collection(ViewType.TABLE) as CollectionUi.Ready, CollectionPage.Field("f4")) { a ->
            CollectionActions(onEdit = a.onEdit, countValues = { _, done -> done(6) }, onRemoveField = { removed = it })
        }
        compose.onNodeWithText("Remove field").performClick()
        compose.onNodeWithText("Its value comes out of 6 books", substring = true).assertExists()
        compose.onNodeWithText("Remove").performClick()
        assertEquals("f4", removed)
    }

    @Test fun aFilterIsBuiltFromChipsAndNarrowsTheView() {
        val c = live(SampleData.collection(ViewType.TABLE) as CollectionUi.Ready, CollectionPage.Filters)
        compose.onNodeWithText("Showing all 7 books", substring = true).assertExists()
        compose.onNodeWithText("Add a filter").performClick()
        compose.onNodeWithText("Status").performClick()
        compose.onNodeWithText("is").performClick()
        compose.onNodeWithText("Reading").performClick()
        compose.onNodeWithText("Done").performClick()
        val view = c().views.first { it.id == c().view }
        assertEquals(listOf(FilterSpec("f3", "is", "Reading")), view.filters)
        compose.onNodeWithText("Showing 2 of 7 books", substring = true).assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        // The table now shows only what's being read, with the filter as a removable chip.
        compose.onNodeWithText("Status is Reading").assertExists()
        compose.onNodeWithText("Piranesi").assertExists()
        assertTrue(compose.onAllNodes(hasText("The Overstory")).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithContentDescription("Remove filter").performClick()
        assertTrue(c().views.first { it.id == c().view }.filters.isEmpty())
    }

    @Test fun tableFooterTotalsCanChangeKind() {
        val c = live(SampleData.collection(ViewType.TABLE) as CollectionUi.Ready, null)
        compose.onNode(hasContentDescription("Rating: Average", substring = true)).assertExists()
        compose.onNode(hasContentDescription("Rating: Average", substring = true)).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.onNode(hasText("Highest") and androidx.compose.ui.test.hasClickAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        val v = c().views.first { it.id == c().view }
        assertEquals("max", v.totals["f4"])
        compose.onNode(hasContentDescription("Rating: Highest 5★")).assertExists()
    }

    @Test fun dragACardOntoAnotherColumn() {
        var moved: Triple<String, CollectionField, PropValue?>? = null
        compose.setContent { RhyloticTheme { CollectionContent(SampleData.collection(ViewType.BOARD), CollectionActions(onSetValue = { id, f, v -> moved = Triple(id, f, v) }), today) } }
        // The Overstory is in "Want to read", the first column; carry it right into "Reading".
        compose.onNodeWithText("The Overstory").performTouchInput {
            down(center)
            moveBy(Offset.Zero, delayMillis = viewConfiguration.longPressTimeoutMillis + 100)
            repeat(9) { moveBy(Offset(20.dp.toPx(), 0f), delayMillis = 16) } // 180dp: into the next column, short of the scrolling edge
            up()
        }
        assertEquals("b2", moved!!.first)
        assertEquals(PropValue.One("Reading"), moved!!.third)
    }
}
