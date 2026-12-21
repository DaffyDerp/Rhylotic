package com.daffyderp.rhylotic

import kotlinx.coroutines.flow.first
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Notes, Tasks, Web and Settings are tabs: one dock on each, no back arrows, back goes to Notes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlacesNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun settle(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            compose.waitForIdle()
            if (condition()) return
        }
        throw AssertionError("Timed out waiting for $what")
    }

    private fun has(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun tab(label: String) = hasText(label) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Role)
    private fun go(label: String) { compose.onAllNodes(tab(label))[0].performClick() }
    private fun current(label: String) = has(tab(label) and isSelected()) || compose.onAllNodes(tab(label)).fetchSemanticsNodes().any { it.config.getOrElse(SemanticsProperties.Selected) { false } }

    @Test fun placesAreTabsWithTheDockOnEach() {
        runBlocking { (compose.activity.application as RhyloticApplication).data.settings.setOnboarded(true) }
        settle("the dock on Notes") { has(hasTestTag("places-dock")) && current("Notes") }
        for (place in listOf("Tasks", "Web", "Settings")) {
            go(place)
            settle("$place selected") { current(place) }
            assertTrue("$place has the dock", has(hasTestTag("places-dock")))
            assertTrue("$place has no back arrow", !has(hasContentDescription("Back")))
        }
        // Back from any place lands on Notes, not on the place before it.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle("back to Notes") { current("Notes") }
        go("Tasks"); settle("Tasks") { current("Tasks") }
        go("Notes"); settle("Notes again") { current("Notes") }
    }

    private fun tabLefts() = listOf("Notes", "Tasks", "Web", "Settings").map { compose.onAllNodes(tab(it))[0].fetchSemanticsNode().boundsInRoot.left }

    @Test fun placesStayPutAndNewNoteWorksEverywhere() {
        runBlocking { (compose.activity.application as RhyloticApplication).data.settings.setOnboarded(true) }
        settle("the dock on Notes") { has(hasTestTag("places-dock")) && current("Notes") }
        val onNotes = tabLefts()
        for (place in listOf("Tasks", "Web", "Settings")) {
            go(place); settle(place) { current(place) }
            org.junit.Assert.assertEquals("tabs don't shift on $place", onNotes, tabLefts())
            assertTrue("New note on $place", has(hasContentDescription("New note") or hasText("New note")))
        }
        go("Tasks"); settle("Tasks") { current("Tasks") }
        compose.onAllNodes(hasContentDescription("New note") or hasText("New note"))[0].performClick()
        settle("a new note opened") { has(hasContentDescription("Note text")) }
    }

    /** A saved search is a quick-switcher command: from any place it opens Notes searching for it. */
    @Test fun aSavedSearchRunsFromTheQuickSwitcher() {
        foldHome(compose.activity) // on this small default screen the home would hold the notes below the dock
        val data = (compose.activity.application as RhyloticApplication).data
        runBlocking {
            data.settings.setOnboarded(true)
            data.settings.addSavedSearch("#chapter-3 has:task")
            data.notes.createNote(title = "The crossing", body = "The ferry left late. #chapter-3\n- [ ] Check the tide tables")
            data.notes.createNote(title = "Research", body = "Ferry timetable")
        }
        settle("Notes") { has(hasTestTag("places-dock")) && has(hasText("Research")) }
        go("Tasks"); settle("Tasks") { current("Tasks") }
        go("Notes"); settle("Notes") { current("Notes") }
        compose.onNodeWithContentDescription("More").performClick()
        settle("the menu") { has(hasText("Go to a note…")) }
        compose.onAllNodes(hasText("Go to a note…"))[0].performSemanticsAction(SemanticsActions.OnClick)
        settle("the switcher") { has(hasTestTag("switcher-field")) }
        compose.onNodeWithTag("switcher-field").performTextReplacement(">saved")
        settle("the saved search offered") { has(hasText("Saved search: #chapter-3 has:task", substring = true)) }
        compose.onNodeWithTag("switcher-field").performImeAction()
        settle("search running with its operators as chips") { has(hasText("open tasks")) && has(hasText("#chapter-3")) }
        // Results follow the field after the search's short debounce.
        settle("only the tagged note with an open task found") { has(hasText("The crossing")) && !has(hasText("Research")) }
    }

    /** The New note button offers the same four ways everywhere (TalkBack's custom actions list them). */
    @Test fun newNoteOffersTheSameFourWaysOnEveryPlace() {
        runBlocking { (compose.activity.application as RhyloticApplication).data.settings.setOnboarded(true) }
        settle("the dock on Notes") { has(hasTestTag("places-dock")) && current("Notes") }
        fun ways() = compose.onAllNodes(hasContentDescription("New note"))[0].fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsActions.CustomActions].map { it.label }
        val onNotes = ways()
        org.junit.Assert.assertEquals(listOf("Voice note", "Photo", "From template", "Quick capture"), onNotes.filter { it != "More ways to start a note" })
        for (place in listOf("Tasks", "Web", "Settings")) {
            go(place); settle(place) { current(place) }
            org.junit.Assert.assertEquals("ways on $place", onNotes, ways())
        }
    }

    /** On a tablet the dock runs under both panes on Notes too, so the tabs sit where they do on every other place. */
    @Test @Config(sdk = [34], qualifiers = "w1280dp-h800dp")
    fun placesStayPutOnATablet() {
        runBlocking { (compose.activity.application as RhyloticApplication).data.settings.setOnboarded(true) }
        settle("the dock on Notes") { has(hasTestTag("places-dock")) && current("Notes") }
        assertTrue("one dock only", compose.onAllNodes(hasTestTag("places-dock"), useUnmergedTree = true).fetchSemanticsNodes().size == 1)
        val onNotes = tabLefts()
        for (place in listOf("Tasks", "Web", "Settings")) {
            go(place); settle(place) { current(place) }
            org.junit.Assert.assertEquals("tabs don't shift on $place", onNotes, tabLefts())
        }
    }

    private fun count(tag: String) = compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().size

    /**
     * Choosing notes on a wide screen: the window's dock gives way, so the selection's actions are
     * the one bottom bar (at the bottom of the list pane); leaving the selection brings the dock back.
     */
    @Test @Config(sdk = [34], qualifiers = "w1280dp-h800dp")
    fun onATabletChoosingNotesLeavesOneBottomBar() {
        val data = (compose.activity.application as RhyloticApplication).data
        foldHome(compose.activity) // the list's own cards, not the home's copies
        runBlocking {
            data.settings.setOnboarded(true)
            data.notes.createNote(title = "Chapter one", body = "The lighthouse keeper's first night")
            data.notes.createNote(title = "Research", body = "Tide tables")
        }
        settle("the dock and the notes") { has(hasTestTag("places-dock")) && has(hasText("Chapter one")) }
        assertEquals("one bottom bar before choosing", 1, count("places-dock") + count("selection-dock"))
        // Choose a note (the card's own Select action, as TalkBack offers it).
        val card = compose.onAllNodes(hasText("Chapter one") and SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions))[0]
        compose.runOnUiThread {
            card.fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == "Select" }.action()
        }
        settle("choosing") { count("selection-dock") == 1 && count("places-dock") == 0 }
        assertEquals("one bottom bar while choosing: the selection's actions", 1, count("places-dock") + count("selection-dock"))
        // The actions sit at the bottom of the list pane, along the window's bottom edge.
        val bar = compose.onAllNodes(hasTestTag("selection-dock"), useUnmergedTree = true)[0].fetchSemanticsNode().boundsInRoot
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertEquals("the actions reach the window's bottom", window.bottom, bar.bottom, 1.5f)
        assertTrue("the actions are within the list pane ($bar)", bar.left <= 0.5f && bar.right < window.width / 2)
        for (action in listOf("Pin", "Move", "Tag", "Trash")) assertTrue("$action offered", has(hasText(action) and hasAnyAncestor(hasTestTag("selection-dock"))))
        // With New note stepped aside, the empty pane beside the list doesn't offer it.
        assertTrue("the empty pane says what choosing does", has(hasText("Choosing notes")))
        assertTrue("and doesn't offer a new note", !has(hasText("Pick a note on the left, or start a new one.")))
        // Leaving the selection (back) brings the dock back.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle("the dock back") { count("places-dock") == 1 && count("selection-dock") == 0 }
        assertTrue("Notes is current again", current("Notes"))
        assertTrue("the empty pane offers a new note again", has(hasText("Pick a note on the left, or start a new one.")))
    }

    /** Today's note from the list's menu: made once in the Daily folder, opened with the day in words and its strip. */
    @Test fun todaysNoteFromTheMenu() {
        val data = (compose.activity.application as RhyloticApplication).data
        runBlocking { data.settings.setOnboarded(true) }
        settle("Notes") { has(hasTestTag("places-dock")) && current("Notes") }
        compose.onNodeWithContentDescription("More").performClick()
        settle("the menu") { has(hasText("Today’s note")) }
        compose.onAllNodes(hasText("Today’s note"))[0].performSemanticsAction(SemanticsActions.OnClick)
        val today = java.time.LocalDate.now()
        settle("today's note open") { has(hasText(com.daffyderp.rhylotic.core.model.DailyNotes.heading(today))) && has(hasTestTag("daily-strip")) }
        val notes = runBlocking { data.notes.activeNotes.first() }
        assertEquals("one note, titled by the date", listOf(com.daffyderp.rhylotic.core.model.DailyNotes.title(today)), notes.map { it.title })
    }
}
