package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The design review's large-text faults, at font scale 2.0 on a 360x640dp phone, with real text
 * metrics: every text fits its container (no line cut off), and nothing sits on top of text.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-normal-notlong-notround-port-hdpi", fontScale = 2f)
class LargeTextFitTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                RhyloticTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() } }
            }
        }
        compose.waitForIdle()
        assertEquals(2f, compose.density.fontScale)
    }

    private fun SemanticsNodeInteraction.layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.single()
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun Rect.holds(inner: Rect, slack: Float = 0.5f) =
        inner.left >= left - slack && inner.top >= top - slack && inner.right <= right + slack && inner.bottom <= bottom + slack

    private fun Rect.meets(other: Rect) = left < other.right && other.left < right && top < other.bottom && other.top < bottom

    /** Every line of a text is inside its box: as tall as it needs, and no line wider than the box. */
    private fun assertWhole(what: String, node: SemanticsNodeInteraction) {
        val l = node.layout()
        val box = node.fetchSemanticsNode().boundsInRoot // clipped by its ancestors
        assertEquals("$what: drawn as tall as its ${l.lineCount} lines (${l.size.height}px), not cut to ${box.height}px", l.size.height.toFloat(), box.height, 1f)
        assertTrue("$what: its lines are inside it (${l.getLineBottom(l.lineCount - 1)} > ${l.size.height})", l.getLineBottom(l.lineCount - 1) <= l.size.height + 1f)
        for (i in 0 until l.lineCount) assertTrue("$what: line $i is wider than its box", l.getLineRight(i) - l.getLineLeft(i) <= l.size.width + 1f)
    }

    // ------------------------------------------------------------------ 1. Capture, recording

    /** The timer under "Stop recording" was cut off, then wrapped; now: "Stop" and the timer in its own slot, one line, inside the button. */
    @Test fun stopRecordingHoldsItsTimer() {
        show { com.daffyderp.rhylotic.feature.notes.CaptureContent("", false, emptyList(), 17_000, null, com.daffyderp.rhylotic.feature.notes.CaptureActions()) }
        val label = compose.onNodeWithTag("capture-stop-label", useUnmergedTree = true)
        val timer = compose.onNodeWithTag("capture-stop-timer", useUnmergedTree = true)
        assertEquals("at 2.0 the label is just Stop", "Stop", label.layout().layoutInput.text.text)
        assertEquals("0:17", timer.layout().layoutInput.text.text)
        assertWhole("the stop label", label)
        assertWhole("the timer", timer)
        assertEquals("the label is one line", 1, label.layout().lineCount)
        val button = bounds("capture-stop")
        val l = bounds("capture-stop-label"); val t = bounds("capture-stop-timer")
        assertTrue("the label ($l) is inside the button ($button)", button.holds(l))
        assertTrue("the timer ($t) is inside the button ($button)", button.holds(t))
        assertTrue("label and timer side by side", l.right <= t.left + 0.5f && kotlin.math.abs(l.center.y - t.center.y) < 4f)
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("the button ($button) is on the screen ($screen)", screen.holds(button))
    }

    /** Not recording: "Scan text" and "Scan code" were cut to "Scan"; now each is whole (the row wraps instead). */
    @Test fun scanLabelsAreWhole() {
        show { com.daffyderp.rhylotic.feature.notes.CaptureContent("", false, emptyList(), null, null, com.daffyderp.rhylotic.feature.notes.CaptureActions()) }
        for (label in listOf("Scan\u00A0text", "Scan\u00A0code")) {
            val node = compose.onNode(androidx.compose.ui.test.hasText(label), useUnmergedTree = true)
            val l = node.layout()
            assertEquals("$label is on one line", 1, l.lineCount)
            assertTrue("$label isn't cut (drawn ${l.size.width}px, needs ${l.getLineRight(0) - l.getLineLeft(0)}px)", l.getLineRight(0) - l.getLineLeft(0) <= l.size.width + 1f)
            assertTrue("$label isn't cut by its button", node.fetchSemanticsNode().boundsInRoot.width >= l.getLineRight(0) - l.getLineLeft(0) - 1f)
        }
    }

    // ------------------------------------------------------------------ 3. Settings, Libraries 2 import

    /** "Import from Libraries 2…" wrapped with "2…" alone and spilled out of its button. */
    @Test fun theImportButtonHoldsItsLabel() {
        show {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(horizontal = com.daffyderp.rhylotic.core.designsystem.Rhy.spacing.gutter)) {
                com.daffyderp.rhylotic.feature.backup.ImportSectionContent(onImport = {})
            }
        }
        val label = compose.onNode(hasText("Import notes…"), useUnmergedTree = true)
        val l = label.layout()
        assertEquals("one line", 1, l.lineCount)
        assertWhole("the import label", label)
        val button = bounds("import-libraries2")
        assertTrue("the label is inside the button ($button)", button.holds(label.fetchSemanticsNode().boundsInRoot))
    }

    // ------------------------------------------------------------------ 4. Web, Around this note

    /** The "Around this note" chip sat on "The lighthouse": no name's plate is drawn under the chips now. */
    @Test fun webNamesKeepClearOfTheChips() {
        var plates: List<Rect> = emptyList()
        var names: List<String> = emptyList()
        com.daffyderp.rhylotic.feature.web.webLabelProbe = { p, n -> plates = p; names = n }
        try {
            show { com.daffyderp.rhylotic.feature.web.WebContent(SampleData.webLoaded(), focusId = "w1") }
            // A real draw (a software draw of the compose view): the names are placed while drawing.
            val view = compose.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
            val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            compose.runOnIdle { view.draw(android.graphics.Canvas(bitmap)) }
        } finally {
            com.daffyderp.rhylotic.feature.web.webLabelProbe = null
        }
        assertTrue("some names are drawn ($names)", plates.isNotEmpty())
        val canvas = compose.onNode(hasTestTag("web")).fetchSemanticsNode().boundsInRoot
        val chips = listOf("Around this note", "Whole Web").map { compose.onNode(hasText(it) and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNode().boundsInRoot }
        plates.zip(names).forEach { (p, n) ->
            val inRoot = p.translate(canvas.left, canvas.top)
            for (c in chips) assertTrue("“$n” ($inRoot) is clear of the chip at $c", !inRoot.meets(c))
        }
        // The review's case: The lighthouse keeps its name, just not under the chip.
        assertTrue("The lighthouse is named ($names)", "The lighthouse" in names)
        // At large text the note's card is one compact row, leaving the chart most of the canvas.
        val card = bounds("web-card-compact")
        assertTrue("the chart keeps most of the canvas (card ${card.height}px of ${canvas.height}px)", card.height < canvas.height * 0.3f)
        // One row: Open sits beside the name, not under it.
        val open = compose.onNode(hasText("Open") and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertTrue("Open ($open) is on the card's one row ($card)", card.holds(open) && open.top < card.center.y && open.bottom > card.center.y)
    }

    // ------------------------------------------------------------------ 5. Editor, template

    /** The template placeholders panel hid the note's text: the text ends above it, and it stays one row tall. */
    @Test fun theTemplateBarCoversNoText() {
        show { EditorContent(SampleData.editorTemplate, emptyList(), emptyList(), EditorActions(), initialCursor = 0) }
        // Window coordinates throughout: the header (title, meta) is its own root inside the
        // native scroll view, and the body is the native live editor.
        val bar = compose.onNodeWithTag("template-bar", useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
        val screen = compose.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().maxBy { it.boundsInWindow.height }.boundsInWindow
        // The page that scrolls (header and body together) ends at the bar's top, so no text can sit under it.
        val editor = compose.liveEditor()
        val host = (editor.scrollHost ?: editor)
        val loc = IntArray(2).also { host.getLocationInWindow(it) }
        val hostBottom = loc[1] + host.height
        assertTrue("the page ends at ${hostBottom}px, under the bar's top at ${bar.top}px", hostBottom <= bar.top + 0.5f)
        // And the header's own text (title, meta line) is above the bar as drawn.
        val page = compose.onAllNodes(androidx.compose.ui.test.hasSetTextAction() or hasTestTag("editor-meta"), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("found the header's text", page.isNotEmpty())
        for (n in page) {
            val b = n.boundsInWindow
            if (b.height <= 0f) continue
            assertTrue("text at $b runs under the bar at $bar", b.bottom <= bar.top + 0.5f || b.top >= bar.bottom - 0.5f)
        }
        // Its explanation folds into the chips' row: one 48dp row and its padding, not three lines over it.
        val dp = with(compose.density) { bar.height.toDp().value }
        assertTrue("the bar is ${dp}dp tall", dp <= 72f)
        assertTrue("the bar keeps the explanation for TalkBack", compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Template placeholders, filled in for each new note"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        // The note keeps a real share of the screen: at least a third above the bars.
        assertTrue("the page has ${(bar.top / screen.height * 100).toInt()}% of the screen", bar.top >= screen.height * 0.55f)
    }
}
