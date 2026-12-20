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
 * Typewriter scrolling keeps the line being written 42% down the visible page, at the very end of
 * a long note too: the page keeps enough room after its last line (58% of what is visible) for the
 * last line to rise that far, instead of sitting low and jumping once text appears below it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class TypewriterEndUiTest {
    @get:Rule val compose = createComposeRule()

    private val body = (1..60).joinToString("\n\n") { "Paragraph $it of the draft, long enough to wrap onto a second line on a phone's page." }

    /** Where the cursor's line is, as a fraction of the visible page's height, and one line's height as a fraction. */
    private fun cursorLineAt(): Pair<Float, Float> {
        val v = compose.liveEditor()
        var at = 0f; var line = 0f
        compose.runOnUiThread {
            val host = v.scrollHost!!
            val l = v.layout
            val k = l.getLineForOffset(v.selectionStart)
            val loc = IntArray(2); v.getLocationInWindow(loc)
            val hostLoc = IntArray(2); host.getLocationInWindow(hostLoc)
            val y = loc[1] - hostLoc[1] + v.totalPaddingTop + l.getLineTop(k)
            at = y.toFloat() / host.height
            line = (l.getLineBottom(k) - l.getLineTop(k)).toFloat() / host.height
        }
        return at to line
    }

    private fun settle() {
        compose.runOnUiThread { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1)) }
        compose.waitForIdle()
    }

    @Test fun theLastLineSitsWhereEveryOtherLineDoes() {
        compose.setContent {
            RhyloticTheme { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = body), emptyList(), emptyList(), EditorActions(), initialCursor = body.length, initialTypewriter = true) }
        }
        compose.waitForIdle()
        val v = compose.liveEditor()
        compose.runOnUiThread { v.requestFocus(); v.setSelection(v.text.length) }
        settle()
        for (word in listOf(" And", " then", " more")) { compose.typeInNote(word); settle() }
        val (at, line) = cursorLineAt()
        assertTrue("the line being written is ${"%.2f".format(at)} of the way down; it should be 0.42", kotlin.math.abs(at - 0.42f) <= line)
        // In the middle of the note it sits in the same place.
        compose.runOnUiThread { v.setSelection(body.length / 2) }
        settle()
        val (mid, _) = cursorLineAt()
        assertTrue("mid-note it is ${"%.2f".format(mid)}", kotlin.math.abs(mid - 0.42f) <= line)
    }
}
