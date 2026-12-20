package com.daffyderp.rhylotic

import android.os.Looper
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.daffyderp.rhylotic.core.model.RhyLog
import com.daffyderp.rhylotic.crash.CrashCatcher
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * Privacy: a crash while writing in a note leaves a report, and Send feedback makes a file, with
 * none of the note in them: not its title, not its text, not what was just typed, even when the
 * exception itself quotes the note's words.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class CrashPrivacyTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app get() = compose.activity.application as RhyloticApplication
    private var before: Thread.UncaughtExceptionHandler? = null

    @After fun clean() { before?.let { Thread.setDefaultUncaughtExceptionHandler(it) }; app.crashReports.dismiss() }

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

    // Words that appear nowhere in the app's code or in any trace: if one shows up, it came from the note.
    private val title = "Quillowmere Almanac"
    private val body = "The zephyrwick lantern hung over the bramblecourt gate."
    private val typed = " Snowmarrow ferns."
    private val distinctive = listOf("Quillowmere", "Almanac", "zephyrwick", "bramblecourt", "Snowmarrow")

    @Test fun aCrashWhileEditingLeavesNoNoteTextInTheReportOrTheFeedback() {
        app.crashReports.dismiss()
        runBlocking { app.data.settings.setOnboarded(true); app.data.notes.createNote(title = title, body = body) }
        // Open the note, switch to Write and type, as a person would.
        settle("the note in the list") { has(hasText(title)) }
        compose.onAllNodes(hasText(title) and hasClickAction())[0].performClick()
        settle("the note") { has(hasTestTag("view-switch")) }
        if (!has(hasContentDescription("Note text"))) compose.onAllNodes(hasText("Write") and hasClickAction())[0].performClick()
        settle("writing") { has(hasContentDescription("Note text")) }
        compose.runOnUiThread { compose.liveEditor().apply { requestFocus(); setSelection(textString().length) } }
        compose.typeInNote(typed)
        assertTrue("typed into the note", compose.noteText().contains("Snowmarrow"))

        // The crash: an uncaught exception on a real thread while the note is open, caught by the handler
        // the app installed when it started. Its messages quote the note, as real exceptions can: a number
        // parse of the note's words (Java quotes its input), a regex built from them, and a message our own
        // code wrote around them.
        val installed = Thread.getDefaultUncaughtExceptionHandler() as CrashCatcher
        before = installed
        // The handler before ours would end the process; this stands in for it.
        Thread.setDefaultUncaughtExceptionHandler(CrashCatcher(installed.reports, previous = { _, _ -> }))
        val parse = runCatching { "zephyrwick".toInt() }.exceptionOrNull()!!
        val regex = runCatching { Regex("(Quillowmere Almanac") }.exceptionOrNull()!!
        val error = IllegalStateException("could not save “$title”: $body$typed", parse).apply { addSuppressed(regex) }
        val worker = Thread({ throw error }, "autosave")
        worker.start(); worker.join()

        val report = app.crashReports.report
        assertTrue("the crash left a report", report.isFile)
        val crashText = report.readText()
        assertTrue(crashText, crashText.contains("java.lang.IllegalStateException") && crashText.contains("NumberFormatException"))
        assertTrue("the log shows the note was open (by route, not by name)", crashText.contains("I Nav: note/{id}"))
        noNoteText("the crash report", crashText)

        val feedback = app.crashReports.writeFeedback().readText()
        assertTrue(feedback.contains("Rhylotic crash report"))
        noNoteText("the feedback file", feedback)
        noNoteText("the recent log", RhyLog.recent().joinToString("\n"))
        // Nor the note's id (not text, but no need for it either).
        val id = runBlocking { app.data.notes.titlesByRecent() }.first { it.second == title }.first
        assertTrue("no note id in the report", !crashText.contains(id) && !feedback.contains(id))
    }

    private fun noNoteText(where: String, text: String) {
        for (w in distinctive) assertTrue("$where has “$w” from the note:\n$text", !text.contains(w, ignoreCase = true))
    }
}
