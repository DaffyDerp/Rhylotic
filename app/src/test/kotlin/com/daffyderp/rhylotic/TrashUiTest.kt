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
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import com.daffyderp.rhylotic.feature.notes.trashedWhen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale

// One graphics mode for the whole class: Robolectric loads its native libraries once per JVM, so a
// class mixing modes fails in whichever mode comes second.
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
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

    private fun at(y: Int, m: Int, d: Int, h: Int = 12) = LocalDateTime.of(y, m, d, h, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test fun trashedDatesDropTheYearOnlyWithinThisYear() {
        val now = at(2026, 12, 19)
        fun label(t: Long, locale: Locale = Locale.US) = trashedWhen(t, now, ZoneOffset.UTC, locale)
        // The last week reads as a span, as the notes list does.
        assertEquals("3h", label(now - 3 * 3_600_000L))
        assertEquals("2d", label(at(2026, 12, 17)))
        // Older, this year: month and day, no year.
        assertEquals("Dec 10", label(at(2026, 12, 10)))
        assertEquals("Jan 2", label(at(2026, 1, 2)))
        // Another year keeps it, even when it was only last month.
        assertEquals("Nov 30, 2025", label(at(2025, 11, 30)))
        assertEquals("Dec 24, 2025", label(at(2025, 12, 24)))
        // Day and month in the reader's order.
        assertEquals("10 Dec", label(at(2026, 12, 10), Locale.UK))
        assertTrue(label(at(2025, 12, 10), Locale.UK).contains("2025"))
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.single()
    }

    /** Each card's date line on a small phone: one line beside the buttons, or one line above them. */
    private fun assertDateLinesWhole() {
        val width = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        val metas = compose.onAllNodes(hasText("Trashed ", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(3, metas.size)
        for (i in metas.indices) {
            val node = compose.onAllNodes(hasText("Trashed ", substring = true), useUnmergedTree = true)[i]
            val l = node.layout()
            val text = l.layoutInput.text.text
            assertEquals("“$text” on one line", 1, l.lineCount)
            assertTrue("“$text” inside the screen", node.fetchSemanticsNode().boundsInRoot.right <= width + 0.5f)
        }
        // Restore and Delete keep whole words too.
        for (label in listOf("Restore", "Delete")) {
            for (n in compose.onAllNodes(hasText(label), useUnmergedTree = true).fetchSemanticsNodes()) {
                val r = mutableListOf<TextLayoutResult>(); n.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(r)
                assertEquals(label, 1, r.single().lineCount)
            }
        }
    }

    /** The critic's case: "TRASHED DEC 10, / 2026" broke over two lines beside the buttons on a small phone. */
    @Config(qualifiers = "w360dp-h640dp-hdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // real text metrics
    @Test fun dateLinesStayOnOneLineOnASmallPhone() {
        compose.setContent { RhyloticTheme { TrashContent(SampleData.trashed, SampleData.folders) } }
        assertDateLinesWhole()
    }

    /** At double text size the buttons go under the line instead of squeezing it. */
    @Config(qualifiers = "w360dp-h1400dp-hdpi", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun dateLinesStayWholeAtDoubleTextSize() {
        compose.setContent { RhyloticTheme { TrashContent(SampleData.trashed, SampleData.folders) } }
        assertDateLinesWhole()
        val meta = compose.onAllNodes(hasText("Trashed ", substring = true), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        val restore = compose.onAllNodes(hasText("Restore"), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        assertTrue("Restore ($restore) under the date ($meta)", restore.top >= meta.bottom - 0.5f)
    }
}
