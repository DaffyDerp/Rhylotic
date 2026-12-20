package com.daffyderp.rhylotic

import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * Looking at Read in the middle of a chapter and coming back: Read opens at the paragraph being
 * written (it opened at the title, six screens away), Write comes back to the very line, and after
 * reading further on in Read, Write opens there.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class ReadKeepsPlaceUiTest {
    @get:Rule val compose = createComposeRule()

    private val body = (1..60).joinToString("\n\n") { "Paragraph $it of the chapter, long enough to wrap onto a second line on a phone's page." }
    private var formatted by mutableStateOf(false)

    private fun settle(ms: Long = 400) {
        compose.runOnUiThread { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)) }
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    /** The top of the line holding [offset] in Write, as a fraction of the visible page. */
    private fun lineAt(offset: Int): Float {
        val v = compose.liveEditor()
        var at = 0f
        compose.runOnUiThread {
            val host = v.scrollHost!!
            val loc = IntArray(2); v.getLocationInWindow(loc)
            val hostLoc = IntArray(2); host.getLocationInWindow(hostLoc)
            at = (loc[1] - hostLoc[1] + v.totalPaddingTop + v.layout.getLineTop(v.layout.getLineForOffset(offset))).toFloat() / host.height
        }
        return at
    }

    /** Whether Read shows [words] within the visible page. */
    private fun readShows(words: String): Boolean {
        val page = compose.onNodeWithTag("read-page").fetchSemanticsNode().boundsInWindow
        return compose.onAllNodes(hasText(words, substring = true), useUnmergedTree = true).fetchSemanticsNodes()
            .any { it.boundsInWindow.top >= page.top && it.boundsInWindow.bottom <= page.bottom }
    }

    @Test fun readOpensWhereTheWriterIsAndWriteComesBack() {
        compose.setContent {
            RhyloticTheme {
                EditorContent(SampleData.editorFormatted.copy(formatted = formatted, body = body, title = "The crossing"), emptyList(), emptyList(), EditorActions(onFormatted = { formatted = it }))
            }
        }
        settle()
        val at = body.indexOf("Paragraph 40 ")
        compose.runOnUiThread { compose.liveEditor().apply { requestFocus(); setSelection(at); revealNearTop(at) } }
        settle(800)
        val before = lineAt(at)
        assertTrue("set up: paragraph 40 is on screen in Write ($before)", before in 0f..1f)

        compose.onNodeWithText("Read").performClick()
        settle(800)
        assertTrue("Read opens at paragraph 40", readShows("Paragraph 40 "))

        compose.onNodeWithText("Write").performClick()
        settle(800)
        val after = lineAt(at)
        assertTrue("Write comes back to the same line (${"%.2f".format(before)} → ${"%.2f".format(after)})", kotlin.math.abs(after - before) < 0.02f)

        // Read on further, then write there.
        compose.onNodeWithText("Read").performClick()
        settle(800)
        compose.onNodeWithTag("read-page").performScrollToNode(hasText("Paragraph 52 ", substring = true))
        settle()
        compose.onNodeWithText("Write").performClick()
        settle(800)
        val there = lineAt(body.indexOf("Paragraph 52 "))
        assertTrue("Write opens where Read was (paragraph 52 at ${"%.2f".format(there)})", there in 0f..0.9f)
    }
}
