package com.daffyderp.rhylotic

import android.os.Looper
import androidx.compose.ui.test.junit4.createComposeRule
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
 * A note started empty is laid out as tall as the page (the scroll view stretches it to fill the
 * window). Typing must still make it grow: it used to keep that first height, so once the words
 * passed the bottom of the screen the line being written ran on out of sight, and an outline jump
 * had nothing to scroll.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class NewNotePageGrowsTest {
    @get:Rule val compose = createComposeRule()

    private fun settle() {
        compose.runOnUiThread { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300)) }
        compose.waitForIdle()
    }

    @Test fun theLineBeingWrittenStaysOnScreenInANoteStartedEmpty() {
        compose.setContent {
            RhyloticTheme { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = ""), emptyList(), emptyList(), EditorActions()) }
        }
        settle()
        val v = compose.liveEditor()
        repeat(30) { i ->
            compose.typeInNote("Paragraph ${i + 1} of the draft, long enough to wrap onto a second line on a phone's page.\n\n")
            settle()
        }
        var editorHeight = 0; var textHeight = 0; var lineAt = 0f
        compose.runOnUiThread {
            val host = v.scrollHost!!
            editorHeight = v.height
            textHeight = v.layout.height + v.totalPaddingTop + v.totalPaddingBottom
            val k = v.layout.getLineForOffset(v.selectionStart)
            val loc = IntArray(2); v.getLocationInWindow(loc)
            val hostLoc = IntArray(2); host.getLocationInWindow(hostLoc)
            lineAt = (loc[1] - hostLoc[1] + v.totalPaddingTop + v.layout.getLineBottom(k)).toFloat() / host.height
        }
        assertTrue("the page is as tall as its text ($editorHeight px for $textHeight px of lines)", editorHeight >= textHeight)
        assertTrue("the line being written is on screen (its foot ${"%.2f".format(lineAt)} of the way down)", lineAt in 0f..1f)
    }
}
