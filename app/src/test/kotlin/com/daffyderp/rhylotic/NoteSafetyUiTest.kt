package com.daffyderp.rhylotic

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.daffyderp.rhylotic.core.model.Note
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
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
        throw AssertionError("Condition not met within $timeoutMs ms")
    }

    /** On a fresh install the welcome screen comes first; choose "Start with a blank page". */
    private fun pastWelcome() {
        settle { compose.onAllNodesWithTextSafe("Start with a blank page") || compose.onAllNodesWithTextSafe("New note") }
        if (compose.onAllNodesWithTextSafe("Start with a blank page")) {
            compose.onNodeWithText("Start with a blank page", useUnmergedTree = true).performClick()
            settle { compose.onAllNodesWithTextSafe("New note") }
        }
    }

    @Test fun firstRunWelcomeThenNeverAgain() {
        runBlocking { data.settings.setOnboarded(false) }
        settle { compose.onAllNodesWithTextSafe("Welcome to Rhylotic") }
        compose.onNodeWithText("Start with a blank page", useUnmergedTree = true).performClick()
        settle { compose.onAllNodesWithTextSafe("A blank page") }
        assertEquals(true, runBlocking { data.settings.settings.first().onboarded })
    }

    @Test fun createTypeBackOutAndTheNoteStillExists() {
        pastWelcome()
        compose.onNodeWithText("New note", useUnmergedTree = true).performClick()
        settle { compose.onAllNodesWithDescriptionSafe("Note text") }
        compose.onNodeWithContentDescription("Note text").performTextInput("Remember the cat food")
        back()

        settle {
            runBlocking { data.notes.activeNotes.first() }.any { it.body == "Remember the cat food" }
        }
        settle {
            compose.onAllNodesWithTextSafe("Remember the cat food")
        }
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
        compose.onNodeWithText("New note", useUnmergedTree = true).performClick()
        settle { compose.onAllNodesWithDescriptionSafe("Note text") }
        compose.onNodeWithContentDescription("Note text").performTextInput("Buy [[Gro")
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
        compose.onNodeWithText("Groceries", useUnmergedTree = true).performClick()
        settle { compose.onAllNodesWithDescriptionSafe("Edit Markdown") }
        compose.onNodeWithContentDescription("Edit Markdown").performClick()
        compose.onNodeWithContentDescription("Title").performTextClearance()
        compose.onNodeWithContentDescription("Note text").performTextClearance()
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
