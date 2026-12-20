package com.daffyderp.rhylotic

import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import com.daffyderp.rhylotic.feature.notes.editor.WritingStats
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.LocalDate

/**
 * Journey 16 through the real app (Robolectric, the real database): Notes → More → Statistics shows
 * words this week, today's words, the current and longest streak, words per day (tap a day to read
 * it), and totals per folder (subfolders included) and per manuscript against its target.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class StatisticsThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val data get() = (compose.activity.application as RhyloticApplication).data

    private fun settle(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            compose.waitForIdle()
            if (condition()) return
            Thread.sleep(10)
        }
        throw AssertionError("Timed out")
    }

    private fun has(m: androidx.compose.ui.test.SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun moreStatisticsShowsTheWritingAndTheTotals() {
        val today = LocalDate.now()
        val stats = WritingStats().apply {
            record(0, 300, today); record(0, 200, today.minusDays(1)); record(0, 100, today.minusDays(2))
            for (d in 10L..17L) record(0, 60, today.minusDays(d)) // eight days in a row, earlier
        }
        WritingStats.save(compose.activity, stats)
        val book = runBlocking {
            data.settings.setOnboarded(true)
            val garden = data.notes.createFolder("Garden", null)
            val beds = data.notes.createFolder("Beds", garden)
            data.notes.createNote(folderId = garden, title = "Seeds", body = "one two three four")
            data.notes.createNote(folderId = beds, title = "North bed", body = "five six")
            data.notes.createNote(title = "Loose", body = "seven")
            val book = data.notes.createFolder("The Crossing", null)
            data.manuscripts.make(book)
            val one = data.manuscripts.newChapter(book, "One")
            data.notes.createNote(folderId = one, title = "The ferry", body = "The ferry left late that night")
            data.manuscripts.setAuthorAndTarget(book, "", 12)
            book
        }
        settle { has(hasContentDescription("More")) }
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Statistics").performSemanticsAction(SemanticsActions.OnClick)
        settle { has(hasTestTag("statistics")) && has(hasTestTag("stats-folder-none")) }

        compose.onNode(hasTestTag("stats-week") and hasText("%,d".format(stats.thisWeek(today)))).assertExists()
        compose.onNode(hasTestTag("stats-today") and hasText("300")).assertExists()
        compose.onNode(hasTestTag("stats-streak") and hasText("3")).assertExists()
        compose.onNode(hasTestTag("stats-longest") and hasText("8")).assertExists()
        compose.onNodeWithTag("stats-chosen-day").assertExists()
        compose.onNodeWithContentDescription("Today, 300 words").assertExists()
        compose.onNodeWithContentDescription("Words per day, the last 30 days. Most: 300", substring = true).assertExists()

        // Tap yesterday's bar (the 29th of 30): its count shows.
        compose.onNodeWithTag("stats-chart").performTouchInput { click(androidx.compose.ui.geometry.Offset(width * (28.5f / 30f), height / 2f)) }
        settle { has(hasContentDescription("200 words", substring = true)) }

        // Totals: all notes, folders with their subfolders, the manuscript against its target.
        compose.onNodeWithContentDescription("4 notes, 13 words").performScrollTo().assertExists()
        compose.onNode(hasTestTag("stats-folder-none") and hasText("No folder") and hasText("1 word")).assertExists()
        compose.onAllNodes(hasText("Garden") and hasText("2 notes") and hasText("6 words"))[0].performScrollTo().assertExists()
        compose.onNode(hasTestTag("stats-manuscript-$book") and hasText("The Crossing") and hasText("50% of 12") and hasText("6 words")).performScrollTo().assertExists()
    }
}
