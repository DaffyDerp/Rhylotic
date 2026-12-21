package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import com.daffyderp.rhylotic.core.model.NoteLooks
import com.github.takahirom.roborazzi.captureRoboImage
import com.daffyderp.rhylotic.core.model.NoteReminders
import com.daffyderp.rhylotic.core.model.WordGoal
import com.daffyderp.rhylotic.core.model.WritingSession
import com.daffyderp.rhylotic.feature.notes.editor.WritingSessions
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/**
 * The editor's top through the real app (MainActivity, its database): the note's mark, status pill
 * and star, its goal, a session and its reminder sit in one wrapping row of chips, each opening its
 * slip, and only one slip is ever open; and at 2.0× text on a 360 dp phone the words still start in
 * the top half of the screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class EditorHeaderThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app by lazy { ThroughTheApp(compose) }

    @After fun noSession() { WritingSessions.forgetInMemory() }

    private val tomorrow = LocalDateTime.now().plusDays(1).toLocalDate()
    private val front = "---\nstatus: Draft\nicon: book\ncolor: sage\ngoal: 3000\nremind: $tomorrow 09:00\n---\n"
    private val words = "The quay at dawn, and the ferry late again."

    private fun openInWrite(title: String) {
        app.settle("the card $title") { app.hasMerged(hasText(title, substring = true) and hasClickAction()) }
        app.tap(hasText(title, substring = true) and hasClickAction())
        app.settle("the note") { app.has(hasContentDescription("More options")) }
        if (!app.has(hasContentDescription("Note text"))) app.write()
    }

    private fun seed(title: String, body: String, favourite: Boolean = false): String {
        foldHome(compose.activity)
        return runBlocking {
            app.data.settings.setOnboarded(true)
            app.data.notes.createNote(title = title, body = body).also { if (favourite) app.data.notes.setFavorite(it, true) }
        }
    }

    private fun startSession() {
        app.settle("Start session") { app.hasMerged(hasText("Start session") and hasClickAction()) }
        compose.onAllNodes(hasText("Start session") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(200)
    }

    private fun chip(tag: String) = compose.onAllNodes(hasTestTag(tag) and hasClickAction())

    private fun description(tag: String): String =
        compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().first().config[SemanticsProperties.ContentDescription].joinToString()

    // ------------------------------------------------------------------ the chip row and one slip at a time

    @Test fun chipsShowTheNotesSettingsAndEachOpensItsSlipOneAtATime() {
        seed("Chapter one", front + words, favourite = true)
        openInWrite("Chapter one")
        // A session running in this note.
        app.menu("Writing session…")
        app.settle("the session slip") { app.has(hasTestTag("session-slip")) }
        startSession()
        app.settle("the session chip") { app.has(hasTestTag("session-line")) }

        // The mark, the status pill and the star, as the card shows them.
        assertEquals("Icon and colour: Book, Sage", description("editor-look"))
        assertEquals("Status: Draft", description("editor-status"))
        assertTrue(app.has(hasTestTag("editor-favourite")))
        // The goal (the count taken as the note opened), the session's time, the reminder's day.
        app.settle("the goal chip") { description("editor-goal") == "9 of 3,000 words" }
        assertTrue(app.has(hasText("9/3,000")))
        assertTrue(description("session-words").startsWith("Session, 25 min left"))
        assertTrue(app.has(hasText("25 min")))
        assertTrue(description("editor-reminder").startsWith("Reminder, Tomorrow"))
        // Together: one row of chips, not a stack of lines.
        val tops = listOf("editor-status", "editor-goal", "session-words", "editor-reminder").map { tag ->
            compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot.center.y
        }
        val rows = tops.map { Math.round(it) }.distinct().size
        assertTrue("the chips share rows ($tops)", rows <= 2)

        // Each opens its slip, and opening one puts the last away.
        fun open(tag: String) { chip(tag)[0].performSemanticsAction(SemanticsActions.OnClick); app.idle(200) }
        val slips = listOf("goal-slip", "reminder-slip", "status-slip", "session-now", "looks-preview")
        fun openSlips() = slips.filter { app.has(hasTestTag(it)) }
        open("editor-goal"); app.settle("the goal slip") { openSlips() == listOf("goal-slip") }
        open("editor-reminder"); app.settle("the reminder slip alone") { openSlips() == listOf("reminder-slip") }
        open("editor-status"); app.settle("the status slip alone") { openSlips() == listOf("status-slip") }
        open("session-words"); app.settle("the session's slip alone") { openSlips() == listOf("session-now") }
        open("editor-look"); app.settle("the look slip alone") { openSlips() == listOf("looks-preview") }
        // From More too: the word goal puts the look slip away.
        app.menu("Word goal…")
        app.settle("the goal slip from More, alone") { openSlips() == listOf("goal-slip") }
        // Find is a bar over the text, not a slip, but still one thing at a time: it puts the slip
        // away, and a chip's slip puts find away.
        app.menu("Find and replace")
        app.settle("find alone") { app.has(hasTestTag("find-slip")) && openSlips().isEmpty() }
        open("editor-reminder")
        app.settle("the reminder slip, find put away") { openSlips() == listOf("reminder-slip") && !app.has(hasTestTag("find-slip")) }

        // Pause in the chip pauses the session.
        compose.onAllNodes(hasTestTag("session-pause") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        app.settle("paused") { WritingSessions.current(compose.activity).value?.paused == true && app.has(hasTestTag("session-resume")) }
    }

    @Test fun theStatusPillOpensTheStatusSlipAndAChoiceShowsAtOnce() {
        val id = seed("Chapter one", front + words)
        openInWrite("Chapter one")
        chip("editor-status")[0].performSemanticsAction(SemanticsActions.OnClick)
        app.settle("the status slip") { app.has(hasTestTag("status-slip")) }
        compose.onAllNodes(hasText("Revising") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        app.settle("saved") { runBlocking { NoteLooks.read(app.data.notes.getNote(id)!!.body).status == "Revising" } }
        app.settle("the pill says it") { description("editor-status") == "Status: Revising" }
        // The rest of the front matter and the words are as they were.
        val body = runBlocking { app.data.notes.getNote(id)!!.body }
        assertEquals(3000, WordGoal.goal(body))
        assertTrue(NoteReminders.read(body) != null)
        assertTrue(body.endsWith(words))
    }

    @Test fun aSessionThatEndsWhileACommentIsWrittenWaitsForIt() {
        val id = seed("Chapter one", words)
        openInWrite("Chapter one")
        app.select("quay")
        app.menu("Comment on selection")
        app.settle("the comment slip") { app.has(hasTestTag("comment-slip")) }
        // A session whose one-minute timer has run out while the comment is being written.
        WritingSessions.start(compose.activity, WritingSession(id, "Chapter one", 1, null, startWords = 9, startedAt = System.currentTimeMillis() - 2 * 60_000L))
        app.settle("ended") { WritingSessions.current(compose.activity).value == null }
        app.idle(300)
        assertTrue("the comment's slip stays", app.has(hasTestTag("comment-slip")))
        assertFalse(app.has(hasTestTag("session-summary")))
        // Put away, the summary takes its place.
        app.tapText("Cancel")
        app.settle("the summary") { app.has(hasTestTag("session-summary")) && !app.has(hasTestTag("comment-slip")) }
    }

    // ------------------------------------------------------------------ 2.0x on a 360 dp phone

    @Config(qualifiers = "w360dp-h640dp-normal-notlong-notround-port-hdpi", fontScale = 2f)
    @Test fun atTwiceTheTextTheWordsStartInTheTopHalf() {
        // A word goal, a writing session and a reminder: the three that used to be three lines each.
        seed("Chapter one", "---\ngoal: 3000\nremind: $tomorrow 09:00\n---\n" + words)
        openInWrite("Chapter one")
        app.menu("Writing session…")
        app.settle("the session slip") { app.has(hasTestTag("session-slip")) }
        startSession()
        app.settle("the session chip") { app.has(hasTestTag("session-line")) }
        assertTrue(app.has(hasTestTag("editor-goal")) && app.has(hasTestTag("editor-reminder")))
        val v = compose.liveEditor()
        app.settle("laid out") { v.layout != null && v.height > 0 }
        // The page as it opens, from its top (not wherever the caret scrolled it).
        generateSequence(v.parent) { it.parent }.filterIsInstance<androidx.core.widget.NestedScrollView>().first().scrollTo(0, 0)
        app.idle(200)
        val at = IntArray(2).also { v.getLocationInWindow(it) }
        val l = v.layout
        val first = l.getLineTop(l.getLineForOffset(v.text.indexOf("The quay"))) + v.totalPaddingTop + at[1]
        val screen = compose.activity.window.decorView.height
        // Written only when recording (-Proborazzi.test.record=true or recordRoborazziDebug).
        compose.activity.window.decorView.captureRoboImage("build/outputs/roborazzi/LargeText/light/editor-header-through-app.png")
        assertTrue("the first line of the words (at $first px) is in the top half of $screen px", first < screen / 2)
    }
}
