package com.daffyderp.rhylotic

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import com.daffyderp.rhylotic.core.model.Note
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.onRoot
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf
import android.os.Looper
import java.time.Duration

/** End-to-end checks through the real app, database and navigation (Robolectric). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NoteSafetyUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val data get() = (compose.activity.application as RhyloticApplication).data

    private fun back() = compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

    private fun note(id: String): Note? = runBlocking { data.notes.getNote(id) }

    /**
     * Waits for [condition] while moving Robolectric's paused main-looper clock
     * forward, so app timers (search debounce, the 600 ms autosave) actually fire.
     */
    private fun settle(timeoutMs: Long = 10_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            compose.waitForIdle()
            if (condition()) return
            Thread.sleep(20)
        }
        // Say what was on screen instead, so a failure explains itself.
        val tree = runCatching { compose.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().joinToString("\n") { it.config.toString() } + "\n" + compose.onRoot(useUnmergedTree = true).printToString(maxDepth = 12) }.getOrDefault("(no tree)")
        throw AssertionError("Condition not met within $timeoutMs ms. On screen:\n$tree")
    }

    /** The other ways to start a note live in the New note button's fan; TalkBack's custom action is the steady path to them. */
    private fun newNoteWay(label: String) {
        val node = compose.onNodeWithContentDescription("New note").fetchSemanticsNode()
        val action = node.config[androidx.compose.ui.semantics.SemanticsActions.CustomActions].first { it.label == label }
        compose.runOnIdle { action.action() }
    }

    /** On a fresh install the welcome screen comes first; choose "Start with a blank page". */
    private fun pastWelcome() {
        foldHome(compose.activity) // the list's own rows, not the home's copies of recent notes
        settle { compose.onAllNodesWithTextSafe("Start with a blank page") || compose.onAllNodesWithDescriptionSafe("New note") }
        if (compose.onAllNodesWithTextSafe("Start with a blank page")) {
            compose.onNodeWithText("Start with a blank page").performScrollTo().performClick()
            settle { compose.onAllNodesWithDescriptionSafe("New note") }
        }
    }

    @Test fun firstRunWelcomeThenNeverAgain() {
        runBlocking { data.settings.setOnboarded(false) }
        settle { compose.onAllNodesWithTextSafe("Welcome to Rhylotic") }
        compose.onNodeWithText("Start with a blank page").performScrollTo().performClick()
        settle { compose.onAllNodesWithTextSafe("A blank page") }
        assertEquals(true, runBlocking { data.settings.settings.first().onboarded })
    }

    @Test fun createTypeBackOutAndTheNoteStillExists() {
        pastWelcome()
        compose.onNodeWithContentDescription("New note").performClick()
        settle { compose.onAllNodesWithDescriptionSafe("Note text") }
        compose.typeInNote("Remember the cat food")
        back()

        settle {
            runBlocking { data.notes.activeNotes.first() }.any { it.body == "Remember the cat food" }
        }
        // Under the home on Robolectric's small screen: scrolled to, as a person would.
        settle {
            runCatching { compose.onNodeWithTag("notes").performScrollToNode(androidx.compose.ui.test.hasText("Remember the cat food", substring = true)) }
            compose.onAllNodesWithTextSafe("Remember the cat food")
        }
    }

    /** The whole template path: pick a starter, answer its question, land in the filled note. */
    @Test fun newNoteFromATemplateAsksThenFillsTheNote() {
        pastWelcome()
        newNoteWay("From template")
        settle { compose.onAllNodesWithTextSafe("Start from a template") }
        // Sheets and dialogs are separate windows; Robolectric doesn't route touches there, so use semantics actions.
        compose.onNode(hasSetTextAction()).performTextReplacement("decision")
        settle { compose.onAllNodesWithTextSafe("Decision") }
        compose.onNode(androidx.compose.ui.test.hasText("Decision") and androidx.compose.ui.test.hasClickAction())
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle { compose.onAllNodesWithTextSafe("What needs deciding?") }
        compose.onNode(hasSetTextAction()).performTextReplacement("Which shed")
        compose.onNodeWithText("Create note").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle { runBlocking { data.notes.activeNotes.first() }.any { it.title == "Decision: Which shed" } }
        val note = runBlocking { data.notes.activeNotes.first() }.first { it.title == "Decision: Which shed" }
        assertEquals(true, note.body.startsWith("| Decision | Which shed |"))
        settle { compose.onAllNodesWithDescriptionSafe("Note text") || compose.onAllNodesWithTextSafe("Decision: Which shed") }
    }

    /** A share from another app arrives in Capture already filled; Save makes the note and opens it. */
    @Test fun sharedTextBecomesANote() {
        pastWelcome()
        com.daffyderp.rhylotic.feature.notes.ShareInbox.pending =
            com.daffyderp.rhylotic.feature.notes.SharedContent("https://example.org/notebooks\nWorth reading before buying.", subject = "Choosing a notebook")
        newNoteWay("Quick capture")
        settle { compose.onAllNodesWithTextSafe("Worth reading before buying.") }
        compose.onNodeWithText("Save").performClick()
        settle { runBlocking { data.notes.activeNotes.first() }.any { it.title == "Choosing a notebook" } }
        val n = runBlocking { data.notes.activeNotes.first() }.first { it.title == "Choosing a notebook" }
        assertEquals("https://example.org/notebooks\nWorth reading before buying.", n.body)
        settle { compose.onAllNodesWithTextSafe("Choosing a notebook") }
    }

    @Test fun realEmptyStatesAppearInsteadOfASpinner() {
        pastWelcome()
        settle { compose.onAllNodesWithTextSafe("A blank page") }
        runBlocking { data.notes.createNote(title = "Moss", body = "on the north wall") }
        settle { compose.onAllNodesWithTextSafe("Moss") }
        compose.onNodeWithContentDescription("Search notes").performClick()
        compose.onNode(hasSetTextAction(), useUnmergedTree = true).performTextInput("zzqx")
        settle { compose.onAllNodesWithTextSafe("Nothing found") }
    }

    @Test fun typingDoubleBracketSuggestsNotesAndCompletesTheLink() {
        pastWelcome()
        runBlocking { data.notes.createNote(title = "Groceries", body = "eggs") }
        compose.onNodeWithContentDescription("New note").performClick()
        settle { compose.onAllNodesWithDescriptionSafe("Note text") }
        compose.typeInNote("Buy [[Gro")
        settle { compose.onAllNodes(androidx.compose.ui.test.hasText("Groceries") and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        // The chip merges its label, so it is found in the merged tree.
        compose.onNode(androidx.compose.ui.test.hasText("Groceries") and androidx.compose.ui.test.hasClickAction()).performClick()
        back()
        settle { runBlocking { data.notes.activeNotes.first() }.any { it.body == "Buy [[Groceries]]" } }
    }

    @Test fun emptyingAnExistingNotePutsItInTheTrash() {
        pastWelcome()
        val id = runBlocking { data.notes.createNote(title = "Groceries", body = "eggs and milk") }
        settle { compose.onAllNodesWithTextSafe("Groceries") }
        // On Robolectric's small default screen the backup reminder (words, then its action under
        // them) can push the first card under the dock: bring it into view before tapping it.
        compose.onNodeWithTag("notes").performScrollToNode(androidx.compose.ui.test.hasText("Groceries"))
        compose.onNodeWithText("Groceries", useUnmergedTree = true).performClick()
        settle { compose.onAllNodesWithTextSafe("Write") }
        compose.onNodeWithText("Write").performClick()
        compose.onNodeWithContentDescription("Title").performTextClearance()
        compose.clearNote()
        back()

        settle { note(id)?.trashedAt != null }
        val trashed = note(id)!!
        assertEquals("the last real text is kept for restoring", "eggs and milk", trashed.body)
        assertEquals("Groceries", trashed.title)
    }
}

private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTextSafe(text: String): Boolean =
    onAllNodes(androidx.compose.ui.test.hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithDescriptionSafe(desc: String): Boolean =
    onAllNodes(androidx.compose.ui.test.hasContentDescription(desc), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
