package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.DailyStrip
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// One graphics mode for the whole class: Robolectric loads its native libraries once per JVM, so a
// class mixing modes fails in whichever mode comes second.
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class DailyStripUiTest {
    @get:Rule val compose = createComposeRule()
    private val today = LocalDate.of(2026, 12, 19)

    private fun day(label: String) = compose.onNode(SemanticsMatcher("day $label") { n ->
        n.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }.any { it.startsWith(label) }
    })

    @Test fun aWeekWithNotesMarkedAndTodaySaid() {
        val opened = mutableListOf<LocalDate>()
        compose.setContent {
            RhyloticTheme {
                DailyStrip(today = today, selected = LocalDate.of(2026, 12, 17), withNotes = setOf(LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 17)),
                    onDay = { opened += it }, locale = Locale.UK)
            }
        }
        compose.onNodeWithText("December 2026").assertExists()
        day("Saturday 19 December 2026, today, no note yet").assertExists()
        day("Tuesday 15 December 2026, has a note").assertExists()
        day("Thursday 17 December 2026").assertIsSelected()
        day("Monday 14 December 2026").performClick()
        assertEquals(listOf(LocalDate.of(2026, 12, 14)), opened)
    }

    @Test fun stepsBackAWeekAndHome() {
        val opened = mutableListOf<LocalDate>()
        compose.setContent { RhyloticTheme { DailyStrip(today = today, selected = null, withNotes = emptySet(), onDay = { opened += it }, locale = Locale.UK) } }
        assertTrue("no way home needed in this week", compose.onAllNodes(SemanticsMatcher("This week") { n -> n.config.getOrElse(SemanticsProperties.Text) { emptyList() }.any { it.text == "This week" } }).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithContentDescription("Previous week").performClick()
        day("Monday 7 December 2026").performClick()
        compose.onNodeWithText("This week").performClick()
        day("Sunday 20 December 2026").performClick()
        assertEquals(listOf(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 20)), opened)
    }

    /** At double text size the day numbers stay inside their circles (the circle grows). */
    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun numbersFitTheirCirclesAtLargeText() {
        org.robolectric.RuntimeEnvironment.setFontScale(2f)
        try {
            compose.setContent { RhyloticTheme { DailyStrip(today = today, selected = today, withNotes = emptySet(), onDay = {}, locale = Locale.UK) } }
            val text = compose.onNode(androidx.compose.ui.test.hasText("19"), useUnmergedTree = true).fetchSemanticsNode()
            val circle = compose.onNode(androidx.compose.ui.test.hasTestTag("day-circle-2026-12-19"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val t = text.boundsInRoot
            assertTrue("19 ($t) lies inside its circle ($circle)", t.left >= circle.left - 0.5f && t.right <= circle.right + 0.5f && t.top >= circle.top - 0.5f && t.bottom <= circle.bottom + 0.5f)
            assertEquals("the circle stays round", circle.width, circle.height, 1f)
        } finally { org.robolectric.RuntimeEnvironment.setFontScale(1f) }
    }

    /** A daily note's card and header name the day in words; the ISO title stays the note's identity. */
    @Test fun dailyNotesReadAsDates() {
        compose.setContent {
            RhyloticTheme {
                com.daffyderp.rhylotic.feature.notes.NotesListContent(SampleData.dailyFolderList, SampleData.paged(SampleData.dailySummaries),
                    com.daffyderp.rhylotic.feature.notes.NotesListActions(), dailyNotes = SampleData.dailyDays, today = SampleData.dailyToday)
            }
        }
        compose.onNode(androidx.compose.ui.test.hasText(com.daffyderp.rhylotic.core.model.DailyNotes.heading(LocalDate.of(2026, 12, 19))), useUnmergedTree = true).assertExists()
        compose.onNode(androidx.compose.ui.test.hasTestTag("daily-strip")).assertExists()
    }
}
