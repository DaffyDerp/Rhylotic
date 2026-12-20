package com.daffyderp.rhylotic

import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.semantics.SemanticsActions
import com.daffyderp.rhylotic.core.data.WebGraph
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.web.ForceLayout
import com.daffyderp.rhylotic.feature.web.WebContent
import com.daffyderp.rhylotic.feature.web.WebLoad
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-hdpi")
class WebUiTest {
    @get:Rule val compose = createComposeRule()

    /** The list sheet is how TalkBack users reach notes, so it must select and open them. */
    @Test fun findANoteSelectsItAndOpens() {
        var opened: String? = null
        compose.setContent { RhyloticTheme { WebContent(SampleData.webLoaded(), focusId = null, onOpenNote = { opened = it }) } }
        compose.onNodeWithContentDescription("Find a note in the Web (as a list)").performClick()
        compose.onNodeWithText("Find a note").performTextInput("ferry")
        // The same action TalkBack performs on a double tap.
        compose.onNodeWithText("Ferry timetable").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText("Linked with 2\u00A0notes").assertIsDisplayed()
        compose.onNodeWithText("Open note").performClick()
        assertEquals("w3", opened)
    }

    @Test fun aroundAndWholeWebSwitch() {
        compose.setContent { RhyloticTheme { WebContent(SampleData.webLoaded(), focusId = "w1") } }
        // Around a note, the bar names the note and the chip says "Around this note".
        compose.onAllNodesWithText("Character notes")[0].assertIsDisplayed()
        compose.onNodeWithText("Around this note").assertIsDisplayed()
        compose.onNodeWithText("Whole Web").performClick()
        compose.onNodeWithText("Web").assertIsDisplayed()
    }

    @Test fun unlinkedNoteExplainsWhyItIsMissing() {
        compose.setContent { RhyloticTheme { WebContent(SampleData.webLoaded(), focusId = "not-linked") } }
        compose.onNodeWithText("This note has no links yet, so it isn't in the Web.").assertIsDisplayed()
    }

    @Test fun emptyWebTeachesLinking() {
        compose.setContent { RhyloticTheme { WebContent(WebLoad.Loaded(WebGraph(emptyList(), emptyList()), ForceLayout(0, emptyList())), focusId = null) } }
        compose.onNodeWithText("No links yet").assertIsDisplayed()
    }

    @Test fun failureSaysNotesAreSafe() {
        compose.setContent { RhyloticTheme { WebContent(WebLoad.Failed("Couldn't build the Web. Your notes are fine; try again later."), focusId = null) } }
        compose.onNodeWithText("The Web didn't load").assertIsDisplayed()
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)

    /** A row of the list sheet ("Centre on …" is its click label), or the row for [title]. */
    private fun row(title: String? = null) = androidx.compose.ui.test.SemanticsMatcher("list row") { n ->
        n.config.getOrNull(SemanticsActions.OnClick)?.label?.let { l -> l.startsWith("Centre on ") && (title == null || l == "Centre on $title") } == true
    }

    /** Whether [title] is in the chart, asked of the list sheet (the chart itself is a canvas). */
    private fun inChart(query: String, title: String): Boolean {
        compose.onNodeWithContentDescription("Find a note in the Web (as a list)").performClick()
        compose.onNodeWithText("Find a note").performTextInput(query)
        compose.waitForIdle()
        val found = compose.onAllNodes(row(title)).fetchSemanticsNodes().isNotEmpty()
        // Picking any row closes the sheet.
        compose.onNodeWithText("Find a note").performTextClearance()
        compose.onAllNodes(row())[0].performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        return found
    }

    @Test fun aTagFilterNarrowsTheChartAndItsChipTakesItAway() {
        compose.setContent { RhyloticTheme { WebContent(SampleData.webLoaded(), focusId = null) } }
        compose.onNodeWithContentDescription("Filter the Web").performClick()
        tap("#research")
        compose.onNodeWithText("Showing 5\u00A0notes").assertIsDisplayed()
        tap("Done")
        compose.onNodeWithContentDescription("Remove filter #research").assertIsDisplayed()
        assertEquals(true, inChart("ferry", "Ferry timetable"))
        assertEquals(false, inChart("reading", "Reading list"))
        compose.onNodeWithContentDescription("Remove filter #research").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithContentDescription("Remove filter #research").assertDoesNotExist()
        assertEquals(true, inChart("reading", "Reading list"))
    }

    @Test fun foldersAndTagsTogetherCanLeaveNothingAndClearBringsItBack() {
        compose.setContent { RhyloticTheme { WebContent(SampleData.webLoaded(), focusId = null) } }
        compose.onNodeWithContentDescription("Filter the Web").performClick()
        tap("Letters")
        tap("#research")
        tap("Done")
        compose.onNodeWithText("Nothing matches").assertIsDisplayed()
        // The filter's chips stay, so it can be changed from here.
        compose.onNodeWithContentDescription("Remove filter in Letters").assertIsDisplayed()
        compose.onNodeWithText("Clear filter").performClick()
        compose.onNodeWithText("Nothing matches").assertDoesNotExist()
        compose.onNodeWithContentDescription("Filter the Web").assertIsDisplayed()
    }

    @Test fun theFilterSurvivesRotation() {
        val restore = StateRestorationTester(compose)
        restore.setContent { RhyloticTheme { WebContent(SampleData.webLoaded(), focusId = null) } }
        compose.onNodeWithContentDescription("Filter the Web").performClick()
        tap("Novel drafts")
        tap("Done")
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithContentDescription("Remove filter in Novel drafts").assertIsDisplayed()
        assertEquals(false, inChart("reading", "Reading list"))
    }

    @Test fun hopsSetHowFarAroundTheNoteReaches() {
        compose.setContent { RhyloticTheme { WebContent(SampleData.webLoaded(), focusId = "w1") } }
        // From Character notes: Ferry timetable is two links away (through The crossing), Storm of 1962
        // three (through Harbour research), Island myths four.
        assertEquals(true, inChart("ferry", "Ferry timetable")) // 2 hops, the default
        assertEquals(false, inChart("storm", "Storm of 1962"))
        tap("1\u00A0hop")
        assertEquals(false, inChart("ferry", "Ferry timetable"))
        tap("3\u00A0hops")
        assertEquals(true, inChart("storm", "Storm of 1962"))
        assertEquals(false, inChart("myths", "Island myths"))
    }
}
