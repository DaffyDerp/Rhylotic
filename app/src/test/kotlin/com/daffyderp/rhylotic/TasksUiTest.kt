package com.daffyderp.rhylotic

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.TaskItem
import com.daffyderp.rhylotic.core.model.TaskLine
import com.daffyderp.rhylotic.feature.notes.TaskSheetContent
import com.daffyderp.rhylotic.feature.notes.TasksActions
import com.daffyderp.rhylotic.feature.notes.TasksContent
import com.daffyderp.rhylotic.feature.notes.TasksUi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime

// One graphics mode for the whole class: Robolectric loads its native libraries once per JVM, so a
// class mixing modes fails in whichever mode comes second.
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class TasksUiTest {
    @get:Rule val compose = createComposeRule()
    private val today = LocalDate.of(2026, 12, 18)

    @Test fun tickingAndAddingGoThroughActions() {
        var ticked: TaskItem? = null
        var added: Pair<String, TaskLine.When?>? = null
        compose.setContent { RhyloticTheme { TasksContent(TasksUi.Ready(SampleData.tasks), TasksActions(onToggle = { ticked = it }, onAdd = { t, d -> added = t to d }), today, now = LocalTime.of(9, 0)) } }
        compose.onNodeWithContentDescription("Back up the manuscript").performClick()
        assertEquals("backup", ticked!!.id)
        compose.onNode(hasSetTextAction() and hasText("Add a task")).performTextInput("Read the ferry logbook")
        compose.onAllNodes(hasText("Tomorrow"))[0].performClick() // the chip, above the task rows
        compose.onNodeWithContentDescription("Add task").performClick()
        assertEquals("Read the ferry logbook" to TaskLine.When(today.plusDays(1), null), added)
    }

    @Test fun timedTaskLaterTodayIsNotOverdueButEarlierOneIs() {
        compose.setContent { RhyloticTheme { TasksContent(TasksUi.Ready(SampleData.tasks), today = today, now = LocalTime.of(9, 0)) } }
        // At 9:00 the 8:30 backup is late (with Wednesday's museum call); the 2:00 PM almanac order is still today.
        compose.onNodeWithText("Overdue  ·  2").assertExists()
        compose.onNodeWithText("Today  ·  1").assertExists()
    }

    @Test fun planMyDayMovesOverdue() {
        var moved = false
        compose.setContent { RhyloticTheme { TasksContent(TasksUi.Ready(SampleData.tasks), TasksActions(onMoveOverdue = { moved = true }), today, now = LocalTime.of(15, 0)) } }
        compose.onNodeWithText("3 tasks are overdue").assertExists()
        compose.onNodeWithText("Move to today").performClick()
        assertEquals(true, moved)
    }

    @Test fun sheetRejectsRepeatsItCantReadAndSavesOnesItCan() {
        var saved: Map<String, String?>? = null
        val backup = SampleData.tasks.first { it.id == "backup" }
        compose.setContent { RhyloticTheme { TaskSheetContent(backup, today, TasksActions(onUpdate = { _, ch, _ -> saved = ch }), onDone = {}) } }
        compose.onNode(hasSetTextAction() and hasText("every 3 days")).performTextReplacement("whenever")
        compose.onNodeWithText("Not a repeat I understand yet.").assertExists()
        compose.onNode(hasText("Done") and hasClickAction()).assertIsNotEnabled()
        compose.onNode(hasSetTextAction() and hasText("whenever")).performTextReplacement("every 2 weeks on mon")
        compose.onNodeWithText("Repeats every 2 weeks on Monday. When this one's done, the next is due Mon, Dec 28.").assertExists()
        compose.onNode(hasText("Done") and hasClickAction()).performClick()
        assertEquals(mapOf("repeat" to "every 2 weeks on Monday"), saved)
    }

    @Test fun emptyStateExplainsTasks() {
        compose.setContent { RhyloticTheme { TasksContent(TasksUi.Ready(emptyList()), today = today) } }
        compose.onNodeWithText("Nothing to do").assertExists()
    }

    // ------------------------------------------------------------------ Large text

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.single()
    }

    /**
     * The critic's case: at 2.0 the "No date" chip was cut through its N at the screen's edge. The
     * chip rows wrap, so every chip's words are whole and inside the screen of a 360dp phone.
     */
    @Config(qualifiers = "w360dp-h640dp-hdpi", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // real text metrics
    @Test fun everyChipIsWholeOnScreenAtDoubleTextSize() {
        compose.setContent { RhyloticTheme { TasksContent(TasksUi.Ready(SampleData.tasks), TasksActions(onBack = null), today, now = LocalTime.of(9, 0)) } }
        assertEquals(2f, compose.density.fontScale)
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        for ((row, labels) in listOf("tasks-view-chips" to listOf("List", "Calendar"), "tasks-due-chips" to listOf("Today", "Tomorrow", "No date"))) {
            for (label in labels) {
                val node = compose.onNode(hasText(label) and hasAnyAncestor(hasTestTag(row)), useUnmergedTree = true)
                val l = node.layout()
                val b = node.fetchSemanticsNode().boundsInRoot
                assertEquals("$label on one line", 1, l.lineCount)
                val detail = "size=${l.size} paragraph=${l.multiParagraph.width} max=${l.layoutInput.constraints.maxWidth}"
                assertFalse("$label is not cut short with an ellipsis ($detail)", l.isLineEllipsized(0))
                assertTrue("$label: its line fits its box's height ($detail)", l.multiParagraph.height <= l.size.height + 1f)
                assertTrue("$label: its words ($b) inside the screen ${screen.width}", b.left >= screen.left - 0.5f && b.right <= screen.right + 0.5f)
                assertTrue("$label: the line (${l.getLineRight(0) - l.getLineLeft(0)}px) fits its box (${b.width}px)", l.getLineRight(0) - l.getLineLeft(0) <= b.width + 1f)
            }
        }
    }

    /** The checkbox's middle against the middle of its title's first line, in dp, for each listed task. */
    private fun checkboxOffsets(): List<Pair<String, Float>> {
        val px = compose.density.density
        return SampleData.tasks.filter { !it.done }.mapNotNull { t ->
            val box = compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(t.text) and toggleable()).fetchSemanticsNodes().firstOrNull() ?: return@mapNotNull null
            val title = compose.onAllNodes(hasText(t.text), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull { it.config.contains(SemanticsActions.GetTextLayoutResult) } ?: return@mapNotNull null
            val results = mutableListOf<TextLayoutResult>()
            title.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
            val l = results.single()
            val lineMid = title.boundsInRoot.top + (l.getLineTop(0) + l.getLineBottom(0)) / 2
            t.text to (box.boundsInRoot.center.y - lineMid) / px
        }
    }

    private fun assertCheckboxesOnLineOne(scale: String) {
        val offsets = checkboxOffsets()
        assertTrue("found tasks: $offsets", offsets.size >= 3)
        for ((task, dy) in offsets) assertTrue("$scale: “$task” checkbox is ${"%.1f".format(dy)}dp from its first line's middle", kotlin.math.abs(dy) <= 4f)
    }

    @Config(qualifiers = "w360dp-h640dp-hdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun checkboxesSitOnTheTitlesFirstLine() {
        compose.setContent { RhyloticTheme { TasksContent(TasksUi.Ready(SampleData.tasks), TasksActions(onBack = null), today, now = LocalTime.of(9, 0)) } }
        assertCheckboxesOnLineOne("1.0")
    }

    /** At double size titles wrap; the box stays by line 1 rather than drifting to the middle of the row. */
    @Config(qualifiers = "w360dp-h1400dp-hdpi", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun checkboxesSitOnTheTitlesFirstLineAtDoubleTextSize() {
        compose.setContent { RhyloticTheme { TasksContent(TasksUi.Ready(SampleData.tasks), TasksActions(onBack = null), today, now = LocalTime.of(9, 0)) } }
        assertCheckboxesOnLineOne("2.0")
        // And it is a real check: some title wraps here, so a row-centred box would have failed.
        val wraps = SampleData.tasks.filter { !it.done }.any { t ->
            compose.onAllNodes(hasText(t.text), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull { it.config.contains(SemanticsActions.GetTextLayoutResult) }?.let { n ->
                val r = mutableListOf<TextLayoutResult>(); n.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(r); r.single().lineCount > 1
            } ?: false
        }
        assertTrue("a title wraps at 2.0", wraps)
    }
}

private fun toggleable() = androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.ToggleableState)
