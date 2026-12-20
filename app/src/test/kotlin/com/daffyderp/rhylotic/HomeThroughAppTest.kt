package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.daffyderp.rhylotic.core.model.DailyNotes
import kotlinx.coroutines.runBlocking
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

/**
 * The home at the library's top, through the real app: today's note (started from it), tasks due
 * today, pinned and recent notes from every folder (a locked one shows none of its words), the
 * writing tiles opening Statistics, and sections that fold and move, remembered.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class HomeThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app by lazy { ThroughTheApp(compose) }

    private fun inHome(m: SemanticsMatcher) = m and hasAnyAncestor(hasTestTag("home"))
    private fun click(m: SemanticsMatcher) {
        app.settle("something to click: $m") { app.hasMerged(m and hasClickAction()) }
        compose.onAllNodes(m and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(300)
    }

    @Test fun theHomeShowsTodayTasksPinnedAndRecentAndEachSectionGoesSomewhere() {
        val today = LocalDate.now()
        val (taskNote, secret) = runBlocking {
            app.data.settings.setOnboarded(true)
            val garden = app.data.notes.createFolder("Garden", null)
            val pinned = app.data.notes.createNote(folderId = garden, title = "Seed list", body = "Foxglove, sweet pea.")
            app.data.notes.setPinned(pinned, true)
            val t = app.data.notes.createNote(folderId = garden, title = "Boat jobs", body = "- [ ] Call the boatyard [due:: $today]")
            app.data.locks.setUp("tide".toCharArray())
            val s = app.data.notes.createNote(title = "Diary", body = "the secret words")
            app.data.locks.lock(s, hideTitle = false)
            t to s
        }
        app.settle("the home") { app.has(hasTestTag("home")) }
        // Setting up the lock shows its recovery key once: put it away first.
        app.settle("the recovery key") { app.hasMerged(hasText("I've kept it somewhere safe") and hasClickAction()) }
        compose.onAllNodes(hasText("I've kept it somewhere safe") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(500)
        // Recently edited starts folded (the notes stay on the first screen): open it.
        app.settle("the recent section") { app.has(hasTestTag("home-recent")) }
        click(hasTestTag("home-recent"))
        // Pinned and recent come from every folder; a locked note shows none of its words.
        app.settle("pinned and recent") { app.hasMerged(inHome(hasText("Seed list", substring = true))) && app.has(inHome(hasTestTag("card-$taskNote"))) }
        assertTrue(app.hasMerged(inHome(hasText("Diary", substring = true))))
        assertFalse("no locked words anywhere", app.shows("secret words"))
        // Tasks due today: tapping one opens its note.
        app.settle("the task") { app.shows("Call the boatyard") }
        click(inHome(hasText("Call the boatyard", substring = true)))
        app.settle("its note") { app.has(hasContentDescription("More options")) && app.shows("Boat jobs") }
        app.back()
        // Today's note: not started yet; the home starts it.
        app.settle("today's note") { app.shows("Not started", sub = true) }
        click(hasTestTag("home-daily"))
        app.settle("today's note open") { app.has(hasContentDescription("More options")) && runBlocking { app.data.notes.idForTitle(DailyNotes.title(today)) } != null }
        app.back()
        app.settle("the home again") { app.shows("Nothing written yet.") }
        // The writing line goes to Statistics.
        click(hasTestTag("home-words"))
        app.settle("statistics") { app.has(hasTestTag("statistics")) }
        app.back()
        // Recent was opened above: the choice is kept (only Places, folded by default, stays folded).
        val prefs = compose.activity.getSharedPreferences("home", android.content.Context.MODE_PRIVATE)
        assertEquals(setOf("places"), prefs.getStringSet("collapsed", emptySet()))
        // Fold Recent again: its cards go, and it stays folded.
        app.settle("the recent section") { app.has(hasTestTag("home-recent")) }
        click(hasTestTag("home-recent"))
        app.settle("recent folded") { !app.has(inHome(hasTestTag("card-$taskNote"))) }
        assertEquals(setOf("places", "recent"), prefs.getStringSet("collapsed", emptySet()))
        // Move Places up (hold its head): the order is kept.
        runCatching { compose.onAllNodes(hasTestTag("notes"))[0].performScrollToNode(hasTestTag("home-places")) }
        app.idle(200)
        compose.onAllNodes(hasTestTag("home-places"))[0].performTouchInput { longClick() }
        app.idle(300)
        app.settle("the section menu") { app.has(hasText("Move up")) }
        compose.onAllNodes(hasText("Move up") and hasClickAction()).let { it[it.fetchSemanticsNodes().size - 1] }.performSemanticsAction(SemanticsActions.OnClick)
        app.idle(300)
        assertEquals("today,pinned,places,recent", prefs.getString("order", null))
        assertTrue(taskNote.isNotEmpty() && secret.isNotEmpty())
        // Notes → More → Hide the home, and Show the home again.
        app.tapDesc("More")
        app.settle("the list's menu") { app.has(hasText("Hide the home")) }
        compose.onAllNodes(hasText("Hide the home") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(300)
        app.settle("the home hidden") { !app.has(hasTestTag("home")) }
        app.tapDesc("More")
        app.settle("the list's menu again") { app.has(hasText("Show the home")) }
        compose.onAllNodes(hasText("Show the home") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(300)
        app.settle("the home back") { app.has(hasTestTag("home")) }
    }
}
