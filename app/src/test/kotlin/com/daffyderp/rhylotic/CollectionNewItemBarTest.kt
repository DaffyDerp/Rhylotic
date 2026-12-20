package com.daffyderp.rhylotic

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.ViewType
import com.daffyderp.rhylotic.feature.notes.CollectionActions
import com.daffyderp.rhylotic.feature.notes.CollectionContent
import com.daffyderp.rhylotic.feature.notes.CollectionUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** The collection's New item lives in a bar under the content: it never covers a row or a button. */
@RunWith(RobolectricTestRunner::class)
// Real text measurement: the bounds below are only true with the native graphics.
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class CollectionNewItemBarTest {
    @get:Rule val compose = createComposeRule()
    private val today = LocalDate.of(2026, 12, 18)

    private fun show(ui: CollectionUi, actions: CollectionActions = CollectionActions()) {
        compose.setContent { RhyloticTheme { CollectionContent(ui, actions, today) } }
        compose.waitForIdle()
    }

    /** The system's text size, as the large-text screenshots are taken (RhyloticTheme sets the density from it). */
    private fun assertDoubleText() = assertEquals(2f, compose.density.fontScale, 0.01f)

    private val inBar = hasAnyAncestor(hasTestTag("collection-new-bar")) or hasTestTag("collection-new-bar")

    private fun layoutOf(node: SemanticsNode): TextLayoutResult {
        val out = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(out)
        return out.single()
    }

    @Test fun newItemIsALabelledButtonInTheBar() {
        var made = 0
        show(SampleData.collection(ViewType.TABLE), CollectionActions(onNewItem = { made++ }))
        val button = compose.onNodeWithTag("collection-new-item", useUnmergedTree = false)
        button.assertHasClickAction()
        assertEquals("New book", button.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString { it.text })
        button.performClick()
        assertEquals(1, made)
        // At least 48 dp tall, as every target.
        val h = button.fetchSemanticsNode().boundsInRoot.height / compose.density.density
        assertTrue("button is $h dp tall", h >= 48f)
        // Exactly one New book on the screen, and it is the bar's.
        assertEquals(1, compose.onAllNodes(hasText("New book")).fetchSemanticsNodes().size)
    }

    @Test fun emptyCollectionHasOneWayToAddItsFirstItem() {
        var made = false
        show(SampleData.collection(ViewType.GALLERY, empty = true), CollectionActions(onNewItem = { made = true }))
        val all = compose.onAllNodes(hasText("New book") and hasClickAction()).fetchSemanticsNodes()
        assertEquals(1, all.size)
        compose.onNode(hasText("New book") and hasClickAction() and inBar).performClick()
        assertTrue(made)
    }

    private fun assertNothingUnderTheBar(ui: CollectionUi, what: String) {
        show(ui); assertDoubleText()
        val bar = compose.onNodeWithTag("collection-new-bar").fetchSemanticsNode().boundsInRoot
        // Every target and every line of text outside the bar ends above it: lists clip what
        // scrolls past their edge, so a row half under the bar would show as reaching into it.
        val nodes = compose.onAllNodes(!inBar and !hasAnyDescendant(hasTestTag("collection-new-bar")), useUnmergedTree = true).fetchSemanticsNodes()
        var checked = 0
        for (n in nodes) {
            val r: Rect = n.boundsInRoot
            if (r.width <= 0f || r.height <= 0f) continue
            assertTrue("$what: ${n.config} (bounds $r) reaches under the bar at ${bar.top}", r.bottom <= bar.top + 0.5f)
            checked++
        }
        assertTrue("$what: checked $checked nodes", checked > 3)
        // The bar's label is whole: one line, not cut.
        val label = compose.onNode(hasText("New book") and inBar, useUnmergedTree = true).fetchSemanticsNode()
        val t = layoutOf(label)
        // Drawn whole: the node is as wide as its line of text, and inside the button.
        val lineWidth = t.getLineRight(0) - t.getLineLeft(0)
        assertTrue("$what: label ${label.size} narrower than its text $lineWidth", label.size.width + 1f >= lineWidth)
        val button = compose.onNodeWithTag("collection-new-item").fetchSemanticsNode().boundsInRoot
        val lb = label.boundsInRoot
        assertTrue("$what: label $lb outside button $button", lb.left >= button.left && lb.right <= button.right && lb.top >= button.top && lb.bottom <= button.bottom)
        for (i in 0 until t.lineCount) assertFalse("$what: label ellipsized", t.isLineEllipsized(i))
    }

    @Config(fontScale = 2f)
    @Test fun atDoubleTextNoListRowIsUnderTheBar() = assertNothingUnderTheBar(SampleData.collection(ViewType.LIST), "list")
    @Config(fontScale = 2f)
    @Test fun atDoubleTextNoTableRowIsUnderTheBar() = assertNothingUnderTheBar(SampleData.collection(ViewType.TABLE), "table")
    @Config(fontScale = 2f)
    @Test fun atDoubleTextNoFilteredRowIsUnderTheBar() = assertNothingUnderTheBar(SampleData.filteredCollection(), "filtered")
    @Config(fontScale = 2f)
    @Test fun atDoubleTextNoGalleryCardIsUnderTheBar() = assertNothingUnderTheBar(SampleData.collection(ViewType.GALLERY), "gallery")

    @Config(fontScale = 2f)
    @Test fun atDoubleTextClearFiltersSitsAboveTheBar() {
        assertNothingUnderTheBar(SampleData.filteredCollection(noMatch = true), "no match")
        val bar = compose.onNodeWithTag("collection-new-bar").fetchSemanticsNode().boundsInRoot
        val clear = compose.onNode(hasText("Clear filters") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertTrue("Clear filters $clear vs bar $bar", clear.bottom <= bar.top)
    }

    @Config(fontScale = 2f)
    @Test fun atDoubleTextTheEmptyStateSitsAboveTheBar() {
        assertNothingUnderTheBar(SampleData.collection(ViewType.GALLERY, empty = true), "empty")
        val bar = compose.onNodeWithTag("collection-new-bar").fetchSemanticsNode().boundsInRoot
        val note = compose.onNode(hasText("No books yet")).fetchSemanticsNode().boundsInRoot
        assertTrue(note.bottom <= bar.top)
    }

    /** Shown whole: not clipped by the list's edge or the bar (its clipped bounds are its full size). */
    private fun assertWhole(node: SemanticsNode, what: String) {
        val r = node.boundsInRoot
        assertEquals("$what is clipped: $r vs ${node.size}", node.size.height.toFloat(), r.height, 1f)
        assertEquals("$what is clipped: $r vs ${node.size}", node.size.width.toFloat(), r.width, 1f)
    }

    @Config(qualifiers = "w360dp-h640dp-hdpi", fontScale = 2f)
    @Test fun onASmallPhoneAtDoubleTextClearFiltersIsWholeAboveTheBar() {
        assertNothingUnderTheBar(SampleData.filteredCollection(noMatch = true), "small no match")
        assertWhole(compose.onNode(hasText("Clear filters") and hasClickAction()).fetchSemanticsNode(), "Clear filters")
    }

    @Config(qualifiers = "w360dp-h640dp-hdpi", fontScale = 2f)
    @Test fun onASmallPhoneAtDoubleTextTheEmptyStateIsWholeAboveTheBar() {
        assertNothingUnderTheBar(SampleData.collection(ViewType.GALLERY, empty = true), "small empty")
        assertWhole(compose.onNode(hasText("No books yet")).fetchSemanticsNode(), "title")
        assertWhole(compose.onNode(hasText("Each book", substring = true), useUnmergedTree = true).fetchSemanticsNode(), "sentence")
    }

    // ---- The table's edge ----

    /** The header's scrolling part: the row holding the column names past the title. */
    private val headerScroll = hasScrollAction() and hasAnyChild(hasText("Author"))

    @Test fun tableEdgeFadesWhileMoreColumnsFollow() {
        show(SampleData.collection(ViewType.TABLE))
        compose.onNodeWithTag("table-more-edge").assertExists()
        // Scrolled to the last column, nothing more follows: the fade goes.
        compose.onNode(headerScroll).performSemanticsAction(SemanticsActions.ScrollBy) { it(100_000f, 0f) }
        compose.waitForIdle()
        compose.onNodeWithTag("table-more-edge").assertDoesNotExist()
        // Back again, it returns.
        compose.onNode(headerScroll).performSemanticsAction(SemanticsActions.ScrollBy) { it(-100_000f, 0f) }
        compose.waitForIdle()
        compose.onNodeWithTag("table-more-edge").assertExists()
    }

    @Test fun tableEdgeDoesNotFadeWhenEveryColumnFits() {
        val ready = SampleData.collection(ViewType.TABLE) as CollectionUi.Ready
        val c = ready.state.collection
        val rating = c.fields.first { it.key == "rating" }
        val narrow = c.copy(views = c.views.map { if (it.id == c.view) it.copy(visible = listOf(rating.id)) else it })
        show(CollectionUi.Ready(ready.state.copy(collection = narrow)))
        assertTrue(compose.onAllNodes(hasText("Rating")).fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithTag("table-more-edge").assertDoesNotExist()
    }

    @Test fun tableEdgeFadeCoversOnlyTheTable() {
        show(SampleData.collection(ViewType.TABLE))
        val edge = compose.onNodeWithTag("table-more-edge").fetchSemanticsNode().boundsInRoot
        val bar = compose.onNodeWithTag("collection-new-bar").fetchSemanticsNode().boundsInRoot
        // It ends with the totals row, well above the bar, not on the empty paper under the table.
        assertTrue("edge $edge, bar $bar", edge.bottom < bar.top - 100f)
    }

    @Config(fontScale = 2f)
    @Test fun tableHeadersAreWholeAtDoubleText() {
        show(SampleData.collection(ViewType.TABLE)); assertDoubleText()
        for (name in listOf("Title", "Author", "Status")) {
            val t = layoutOf(compose.onNode(hasText(name), useUnmergedTree = true).fetchSemanticsNode())
            for (i in 0 until t.lineCount) assertFalse("$name ellipsized", t.isLineEllipsized(i))
        }
    }
}
