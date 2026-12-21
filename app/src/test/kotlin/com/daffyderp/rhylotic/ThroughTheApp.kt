package com.daffyderp.rhylotic

import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.rules.ActivityScenarioRule
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/**
 * Driving the real app (MainActivity, its real database) the way a person does: past the welcome,
 * New note, a title, typing into Write, the format bar and the menus. Shared by the editor-tools tests.
 */
class ThroughTheApp(val compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>) {
    val data get() = (compose.activity.application as RhyloticApplication).data

    /** Lets [ms] pass on the main looper (saves, posts) and on Compose's clock. */
    fun idle(ms: Long = 50) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    fun settle(what: String, timeoutMs: Long = 10_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            idle()
            if (condition()) return
        }
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].joinToString() } +
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription), useUnmergedTree = true).fetchSemanticsNodes().map { "cd: " + it.config[SemanticsProperties.ContentDescription].joinToString() }
        throw AssertionError("Timed out waiting for $what. On screen: ${texts.joinToString(" | ")}")
    }

    fun has(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    fun hasMerged(m: SemanticsMatcher) = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    fun shows(t: String, sub: Boolean = true) = has(hasText(t, substring = sub))

    fun tap(m: SemanticsMatcher) { compose.onAllNodes(m)[0].performClick(); idle() }
    fun tapText(t: String) = tap(hasText(t) and hasClickAction())
    fun tapDesc(d: String) = tap(hasContentDescription(d) and hasClickAction())

    /** A tool of the format bar, scrolled into view first (the row scrolls sideways). */
    fun tool(desc: String) {
        val node = compose.onAllNodes(hasContentDescription(desc) and hasClickAction())[0]
        node.performScrollTo()
        node.performClick()
        idle()
    }

    fun back() { compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; idle() }

    /** The note's More options, then [item] in its sheet (a sheet is its own window: its click action is the reliable path). */
    fun menu(item: String) {
        tapDesc("More options")
        val row = hasText(item) and hasClickAction() and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("note-actions"))
        settle("the More options row $item") { hasMerged(row) }
        compose.onAllNodes(row)[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        idle()
        // The sheet goes down first, then the row acts.
        settle("the sheet gone") { !has(androidx.compose.ui.test.hasTestTag("note-actions")) }
    }

    fun pastWelcome() {
        foldHome(compose.activity)
        runBlocking { data.settings.setOnboarded(true) }
        settle("the Notes screen") { has(hasContentDescription("New note")) }
    }

    /** New note from the dock, its title typed, Enter into the text. */
    fun newNote(title: String) {
        tap(hasContentDescription("New note"))
        settle("the editor") { has(hasContentDescription("Note text")) }
        compose.onNodeWithContentDescription("Title").performTextInput(title)
        compose.onNodeWithContentDescription("Title").performTextInput("\n")
        idle()
    }

    /** Types at the cursor one character at a time, as a keyboard does. */
    fun type(text: String) {
        val v = compose.liveEditor()
        compose.runOnUiThread {
            if (!v.hasFocus()) v.requestFocus()
            for (c in text) v.editableText.insert(v.selectionStart.coerceAtLeast(0), c.toString())
        }
        idle()
    }

    /** Selects [words] in the note (the first time they occur), as dragging the handles would. */
    fun select(words: String) {
        val v = compose.liveEditor()
        compose.runOnUiThread {
            val at = v.text.indexOf(words)
            check(at >= 0) { "\"$words\" isn't in the note: ${v.text}" }
            v.setSelection(at, at + words.length)
        }
        idle()
    }

    fun cursorAt(offset: Int) { val v = compose.liveEditor(); compose.runOnUiThread { v.setSelection(offset) }; idle() }

    fun text(): String = compose.noteText()

    fun undo() { tapDesc("Undo"); idle() }

    /** A sheet is its own window: dismiss it rather than pressing Back at the editor. */
    fun closeSheet() {
        val dismiss = SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)
        if (hasMerged(dismiss)) compose.onAllNodes(dismiss)[0].performSemanticsAction(SemanticsActions.Dismiss)
        idle(500)
    }

    fun read() { tap(hasText("Read") and hasClickAction()); settle("Read") { !has(hasContentDescription("Note text")) } }
    fun write() { tap(hasText("Write") and hasClickAction()); settle("Write") { has(hasContentDescription("Note text")) } }
}
