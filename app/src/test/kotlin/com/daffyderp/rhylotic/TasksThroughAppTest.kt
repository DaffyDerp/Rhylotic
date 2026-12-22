package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** FEATURES.md, Tasks: the quick add, ticking, the task sheet, Plan my day and the calendar, through the real app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class TasksThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = AppDriver(compose)
    private val today = LocalDate.now()

    private fun tasks() = app.db { app.data.tasks.tasks.first() }
    private fun toTasks() {
        app.tap(hasText("Tasks") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Role))
        app.settle("Tasks") { app.shows("Add a task") || app.shows("Nothing to do") }
    }

    /** Add a task for today and one for tomorrow, tick one, and Plan my day moves the overdue to today. */
    @Test fun addTickAndPlanMyDay() {
        app.start { data.notes.createNote(title = "Garden", body = "- [ ] Prune the roses [due:: ${today.minusDays(3)}]") }
        toTasks()
        app.settle("the overdue notice") { app.shows("1 task is overdue") }

        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("Post the letters")
        app.tapDesc("Add task")
        app.settle("added for today") { tasks().any { it.text == "Post the letters" && it.due?.date == today } }

        app.tapText("Tomorrow")
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("Book the ferry")
        app.tapDesc("Add task")
        app.settle("added for tomorrow") { tasks().any { it.text == "Book the ferry" && it.due?.date == today.plusDays(1) } }
        app.settle("both listed") { app.shows("Post the letters") && app.shows("Book the ferry") }

        app.tapDesc("Post the letters")
        app.settle("ticked") { tasks().single { it.text == "Post the letters" }.done }

        app.tapText("Move to today")
        app.settle("moved") { tasks().single { it.text == "Prune the roses" }.due?.date == today && !app.shows("1 task is overdue") }
    }

    /** The task sheet: When chips, a reminder, a repeat, the priority, Done; then Open its note. */
    @Test fun theTaskSheet() {
        app.start { data.notes.createNote(title = "Garden", body = "- [ ] Prune the roses [due:: $today]") }
        toTasks()
        app.settle("the task") { app.shows("Prune the roses") }
        app.tap(hasText("Prune the roses"))
        app.settle("the sheet") { app.shows("WHEN") && app.shows("REPEAT") && app.shows("PRIORITY") }

        // Words typed first survive the chips: a hand-written task gets its id at the first change.
        compose.onAllNodes(hasSetTextAction() and hasText("Prune the roses"))[0].performTextReplacement("Prune the old roses")
        app.idle()
        app.choose("Next week")
        app.settle("rescheduled") { tasks().single().due?.date == today.plusDays(7) }
        app.settle("the sheet stays open") { app.shows("REPEAT") }
        app.choose("At due time")
        app.settle("a reminder") { tasks().single().remind.isNotBlank() }
        app.choose("Week")
        app.choose("High")
        app.settle("priority") { tasks().single().priority == "high" }
        app.choose("Done")
        app.settle("repeat and the new words saved, the sheet closed") { tasks().single().let { it.repeat != null && it.text == "Prune the old roses" } && !app.shows("REPEAT") }

        // The sheet closes before the list has redrawn with the new words.
        app.settle("the new words in the list") { app.shows("Prune the old roses") }
        app.tap(hasText("Prune the old roses"))
        app.settle("the sheet again") { app.shows("REPEAT") }
        app.choose("No date")
        app.settle("no date") { tasks().single().due == null }
        app.choose("Open “Garden”")
        app.settle("the note opens") { app.described("More options") && app.shows("Garden") }
    }

    /** The calendar: List/Calendar chips, months back and forth, Today, a day's tasks. */
    @Test fun theCalendar() {
        app.start { data.notes.createNote(title = "Garden", body = "- [ ] Prune the roses [due:: ${today.plusDays(1)}]") }
        toTasks()
        app.tapText("Calendar")
        val month = YearMonth.from(today)
        fun title(m: YearMonth) = m.month.getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + m.year
        app.settle("this month") { app.shows(title(month)) }
        app.tapDesc("Next month")
        app.settle("next month") { app.shows(title(month.plusMonths(1))) }
        app.tapDesc("Previous month"); app.tapDesc("Previous month")
        app.settle("last month") { app.shows(title(month.minusMonths(1))) }
        app.tapText("Today")
        app.settle("back to today") { app.shows(title(month)) }
        val tomorrow = today.plusDays(1)
        if (YearMonth.from(tomorrow) != month) app.tapDesc("Next month")
        app.tap(SemanticsMatcherOnLabel.startsWith("Show tasks on Tomorrow"))
        app.settle("tomorrow's task under the grid") { app.shows("Prune the roses") }
        app.tapText("List")
        app.settle("the list") { app.shows("Add a task") }
    }
}
