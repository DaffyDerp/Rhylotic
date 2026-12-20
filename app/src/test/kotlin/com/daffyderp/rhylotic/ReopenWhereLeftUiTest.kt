package com.daffyderp.rhylotic

import android.os.Looper
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * A chapter left while writing opens for writing again, the cursor where it was: it opened in Read
 * at the top every time, a tap to Write and then a hunt for the place. A note left in Read still
 * opens in Read.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class ReopenWhereLeftUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val data get() = (compose.activity.application as RhyloticApplication).data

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
    private fun back() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    private val body = (1..30).joinToString("\n\n") { "Paragraph $it of the chapter." }

    private fun openFromList() {
        settle("the card") { has(hasText("Slack Water")) }
        compose.onNodeWithTag("notes").performScrollToNode(hasText("Slack Water"))
        compose.onAllNodes(hasText("Slack Water") and hasClickAction())[0].performClick()
        settle("the note") { has(hasTestTag("view-switch")) }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500)); compose.waitForIdle()
    }

    private fun backToList() {
        back()
        settle("the list") { !has(hasTestTag("view-switch")) }
    }

    @Test fun leftWritingOpensWritingWhereItWasLeft() {
        runBlocking { data.settings.setOnboarded(true); data.notes.createNote(title = "Slack Water", body = body) }
        openFromList()
        assertTrue("first opened to read", has(hasTestTag("read-page")))
        compose.onAllNodes(hasText("Write") and hasClickAction())[0].performClick()
        settle("writing") { has(hasContentDescription("Note text")) }
        val at = body.indexOf("Paragraph 17 ")
        compose.runOnUiThread { compose.liveEditor().apply { requestFocus(); setSelection(at) } }
        compose.waitForIdle()
        backToList()

        openFromList()
        assertTrue("opens for writing", has(hasContentDescription("Note text")) && !has(hasTestTag("read-page")))
        assertEquals("the cursor where it was left", at, compose.liveEditor().selectionStart)

        // Left in Read: opens in Read.
        compose.onAllNodes(hasText("Read") and hasClickAction())[0].performClick()
        settle("reading") { has(hasTestTag("read-page")) }
        backToList()
        openFromList()
        assertTrue("left reading, opens reading", has(hasTestTag("read-page")))
    }
}
