package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.VersionHistoryPanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The compare view's layout with real text metrics: its button stays on screen at 2.0x on a
 * 360x640dp phone, a tall phone's list is not cut short of the room it has, and the summary wraps
 * only between its parts.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class VersionHistoryLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun showCompare(open: Long? = 2) {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                RhyloticTheme {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        VersionHistoryPanel(SampleWriting.versions, SampleWriting.chapterNow, {}, {}, initiallyOpen = open)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    /** Where a node is laid out, whether or not the screen cuts it off (boundsInRoot is clipped). */
    private fun laidOut(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().let {
        Rect(it.positionInRoot, androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat()))
    }
    private fun Rect.holds(inner: Rect, slack: Float = 0.5f) =
        inner.left >= left - slack && inner.top >= top - slack && inner.right <= right + slack && inner.bottom <= bottom + slack

    @Config(qualifiers = "w360dp-h640dp-normal-notlong-notround-port-hdpi", fontScale = 2f)
    @Test fun theRestoreButtonIsOnScreenAtTheLargestText() {
        showCompare()
        assertEquals(2f, compose.density.fontScale)
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val button = laidOut("version-restore-whole")
        assertTrue("Restore the whole version ($button) is wholly on the screen ($screen)", screen.holds(button))
        assertTrue("the list sits above the button", bounds("version-changes").bottom <= button.top + 0.5f)
        // Not squeezed into what's left either: a full-height button with its whole label in it.
        assertTrue("the button is at least 48dp tall (${button.height / compose.density.density}dp)", button.height >= 48f * compose.density.density - 0.5f)
        val label = compose.onNode(androidx.compose.ui.test.hasText("Restore the whole version"), useUnmergedTree = true)
        val results = mutableListOf<TextLayoutResult>()
        label.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        val l = results.single()
        val labelBox = label.fetchSemanticsNode().let { Rect(it.positionInRoot, androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat())) }
        assertEquals("the label is drawn as tall as its lines", l.size.height.toFloat(), labelBox.height, 1f)
        assertTrue("the label ($labelBox) is inside the button ($button)", button.holds(labelBox))
        assertTrue("the label is on the screen", screen.holds(labelBox))
    }

    @Config(qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
    @Test fun aTallPhonesListUsesTheRoom() {
        showCompare()
        val list = bounds("version-changes")
        val density = compose.density.density
        // The old fixed cap was 440dp, which cut the fourth card off under the button here.
        assertTrue("the list (${list.height / density}dp) is not held to 440dp", list.height / density > 440f)
        val cards = compose.onAllNodesWithTag("change", useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(4, cards.size)
        for (c in cards) assertTrue("each card (${c.boundsInRoot}) is wholly inside the list ($list)", list.holds(c.boundsInRoot))
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue(screen.holds(laidOut("version-restore-whole")))
    }

    @Config(qualifiers = "w360dp-h640dp-normal-notlong-notround-port-hdpi", fontScale = 2f)
    @Test fun theSummaryBreaksOnlyBetweenItsParts() {
        showCompare()
        val node = compose.onNodeWithTag("version-summary", useUnmergedTree = true)
        val results = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        val layout = results.single()
        val text = layout.layoutInput.text.text
        val lines = (0 until layout.lineCount).map { text.substring(layout.getLineStart(it), layout.getLineEnd(it)).trim(' ', '\u00A0', '\n') }
        assertTrue("it wraps at this size: $lines", lines.size > 1)
        for (l in lines) {
            assertFalse("'$l' starts with a dot", l.startsWith("·"))
            assertFalse("'$l' ends with a dot", l.endsWith("·"))
        }
        // Every part is whole on one line.
        val parts = listOf("paragraphs\u00A0changed", "1\u00A0added", "1\u00A0cut")
        for (p in parts) assertTrue("'$p' is whole on one line of $lines", lines.any { p in it })
        assertTrue("'2 paragraphs changed' is on one line of $lines", lines.any { "2\u00A0paragraphs\u00A0changed" in it })
    }

    private fun lines(tag: String): Pair<String, List<String>> {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        val layout = results.single()
        val text = layout.layoutInput.text.text
        return text to (0 until layout.lineCount).map { text.substring(layout.getLineStart(it), layout.getLineEnd(it)).trim(' ', '\u00A0', '\n') }
    }

    /** The list's rows at 2.0x: "2 paragraphs changed" was broken mid-word ("chang" / "ed") beside the chevron. */
    @Config(qualifiers = "w360dp-h640dp-normal-notlong-notround-port-hdpi", fontScale = 2f)
    @Test fun theListsSummariesBreakOnlyBetweenParts() {
        showCompare(open = null)
        for (id in listOf(1L, 2L, 3L)) {
            val (text, lines) = lines("version-summary-$id")
            val words = { t: String -> t.split(' ', '\u00A0', '\n').filter { it.isNotEmpty() && it != "·" } }
            assertEquals("no word of '$text' is broken across lines $lines", words(text), lines.flatMap(words))
            for (l in lines) {
                assertFalse("'$l' starts with a dot", l.startsWith("·"))
                assertFalse("'$l' ends with a dot", l.endsWith("·"))
            }
        }
        assertTrue("'2 paragraphs changed' is whole on a line", lines("version-summary-2").second.any { "2\u00A0paragraphs\u00A0changed" in it })
    }
}
