package com.daffyderp.rhylotic

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import com.daffyderp.rhylotic.core.model.WritingSession
import com.daffyderp.rhylotic.feature.notes.editor.WritingSessions
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Writing sessions through the real app: start one from a note's More menu (a timer and a word
 * target), its quiet line under the title counts the words added as typing pauses, Pause and
 * Resume, End and its summary, the session in Statistics; one left running survives the app being
 * killed; one whose timer ran out while away ends with its summary when the note is opened again.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class WritingSessionThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app by lazy { ThroughTheApp(compose) }
    private val context get() = compose.activity.applicationContext

    /** The list's own cards, not the home's copies of them. */
    @Before fun noHome() { foldHome(compose.activity) }

    /** The summary's title as read (each figure is held to its unit with a no-break space). */
    private fun summaryTitle() = compose.onNodeWithTag("session-summary-title", useUnmergedTree = true).fetchSemanticsNode()
        .config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString().replace('\u00A0', ' ')

    private fun line() = runCatching { compose.onNodeWithTag("session-words", useUnmergedTree = true).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].joinToString() }.getOrDefault("")

    @Test fun startCountPauseEndAndSeeItInStatistics() {
        app.pastWelcome()
        app.newNote("Morning pages")
        app.type("One two three.")
        app.settle("typed") { app.text() == "One two three." }
        app.menu("Writing session…")
        app.settle("the slip") { app.has(hasTestTag("session-slip")) }
        // 25 minutes is chosen to begin with; add a 500-word target.
        app.tap(hasContentDescription("500 words") and hasClickAction())
        app.tapText("Start session")
        app.settle("the session line") { app.has(hasTestTag("session-line")) }
        assertTrue(!app.has(hasTestTag("session-slip")))
        app.settle("its words") { line() == "Session, 25 min left, 0 of 500 words" }
        val s = WritingSessions.current(context).value
        assertNotNull("kept on the phone", s)
        assertEquals(3, s!!.startWords)
        // Words added are counted once typing pauses.
        app.type(" Four five six seven.")
        app.settle("four words added") { app.idle(400); line() == "Session, 25 min left, 4 of 500 words" }
        app.tapText("Pause")
        app.settle("paused") { line().startsWith("Session paused") && app.shows("Resume") }
        assertTrue(WritingSessions.current(context).value!!.paused)
        app.tapText("Resume")
        app.settle("running again") { line().startsWith("Session,") && app.shows("Pause") }
        // The session chip opens its slip: its words, Pause and End session.
        app.tap(hasTestTag("session-words") and hasClickAction())
        app.settle("the session's slip") { app.has(hasTestTag("session-now")) }
        app.tapText("End session")
        app.settle("the summary") { app.has(hasTestTag("session-summary")) }
        assertTrue(summaryTitle(), summaryTitle().startsWith("4 words in"))
        assertTrue(app.shows("Ended early. It's kept in Statistics all the same."))
        assertTrue("the line is gone", !app.has(hasTestTag("session-line")))
        assertNull(WritingSessions.current(context).value)
        app.tapText("Done")
        app.settle("summary closed") { !app.has(hasTestTag("session-summary")) }
        // In Statistics: this week's sessions and the session itself.
        app.back()
        app.settle("the list") { app.has(hasContentDescription("New note")) }
        app.tap(hasContentDescription("More") and hasClickAction())
        app.settle("the menu") { app.hasMerged(hasText("Statistics") and hasClickAction()) }
        compose.onAllNodes(hasText("Statistics") and hasClickAction())[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        app.idle(300)
        app.settle("statistics") { app.has(hasTestTag("statistics")) }
        app.settle("the sessions") { runCatching { compose.onNodeWithTag("statistics").performScrollToNode(hasTestTag("stats-sessions")) }.isSuccess }
        app.settle("this week") { app.has(hasTestTag("stats-sessions-week") and hasContentDescription("1 this week", substring = true)) }
        app.settle("the row") { runCatching { compose.onNodeWithTag("statistics").performScrollToNode(hasText("Morning pages")) }.isSuccess }
        assertTrue(app.shows("Morning pages"))
    }

    @Test fun aSessionSurvivesTheAppBeingKilled() {
        app.pastWelcome()
        app.newNote("Tides")
        app.type("High water at noon.")
        app.settle("typed") { app.text() == "High water at noon." }
        app.menu("Writing session…")
        app.settle("the slip") { app.has(hasTestTag("session-slip")) }
        app.tap(hasContentDescription("No word target").not() and hasText("45 min") and hasClickAction())
        app.tapText("Start session")
        app.settle("the session line") { line().startsWith("Session, 45 min left") }
        val started = WritingSessions.current(context).value!!
        // The process dies: nothing held in memory survives; the activity comes back from saved state.
        WritingSessions.forgetInMemory()
        compose.activityRule.scenario.recreate()
        app.idle(500)
        val back = WritingSessions.current(compose.activity.applicationContext).value
        assertEquals("read back from the phone", started, back)
        app.settle("the session line again") { app.has(hasTestTag("session-line")) && line().startsWith("Session, 45 min left") }
    }

    @Test fun aTimerThatRanOutWhileAwayEndsWithItsSummary() {
        val data = app.data
        runBlocking { data.settings.setOnboarded(true) }
        val id = runBlocking { data.notes.createNote(title = "Harbour log", body = "Wind from the west, then rain all evening.") }
        // Started forty minutes ago with a 25-minute timer, then the app was left.
        WritingSessions.start(context, WritingSession(id, "Harbour log", 25, null, startWords = 2, startedAt = System.currentTimeMillis() - 40 * 60_000L))
        app.settle("the list") { app.hasMerged(hasText("Harbour log", substring = true) and hasClickAction()) }
        app.tap(hasText("Harbour log", substring = true) and hasClickAction())
        app.settle("the summary") { app.has(hasTestTag("session-summary")) }
        // 8 words now, 2 when it began; the time is the timer's, not the forty minutes away.
        assertEquals("6 words in 25 min", summaryTitle())
        assertTrue(app.shows("The whole session, written. It's kept in Statistics."))
        assertNull(WritingSessions.current(context).value)
        assertEquals(1, WritingSessions.history(context).size)
    }
}
