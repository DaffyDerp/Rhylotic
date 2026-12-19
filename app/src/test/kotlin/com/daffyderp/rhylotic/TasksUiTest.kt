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
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class TasksUiTest {
    @get:Rule val compose = createComposeRule()
    private val today = LocalDate.of(2026, 12, 18)

    @Test fun tickingAndAddingGoThroughActions() {
        var ticked: TaskItem? = null
        var added: Pair<String, TaskLine.When?>? = null
        compose.setContent { RhyloticTheme { TasksContent(TasksUi.Ready(SampleData.tasks), TasksActions(onToggle = { ticked = it }, onAdd = { t, d -> added = t to d }), today, now = LocalTime.of(9, 0)) } }
        compose.onNodeWithContentDescription("Water the ferns").performClick()
        assertEquals("fern01", ticked!!.id)
        compose.onNode(hasSetTextAction() and hasText("Add a task")).performTextInput("Hone the cleaver")
        compose.onAllNodes(hasText("Tomorrow"))[0].performClick() // the chip, above the task rows
        compose.onNodeWithContentDescription("Add task").performClick()
        assertEquals("Hone the cleaver" to TaskLine.When(today.plusDays(1), null), added)
    }

    @Test fun timedTaskLaterTodayIsNotOverdueButEarlierOneIs() {
        compose.setContent { RhyloticTheme { TasksContent(TasksUi.Ready(SampleData.tasks), today = today, now = LocalTime.of(9, 0)) } }
        // At 9:00 the 8:30 ferns are late (with Wednesday's knife); the 2:00 PM whetstone is still today.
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
        val fern = SampleData.tasks.first { it.id == "fern01" }
        compose.setContent { RhyloticTheme { TaskSheetContent(fern, today, TasksActions(onUpdate = { _, ch, _ -> saved = ch }), onDone = {}) } }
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
}
