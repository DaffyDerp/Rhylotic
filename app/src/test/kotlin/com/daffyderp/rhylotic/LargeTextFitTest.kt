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
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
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

    private fun show(theme: com.daffyderp.rhylotic.core.model.ThemeChoice? = null, scale: Float = 2f, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                val body: @Composable () -> Unit = { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() } }
                if (theme != null) RhyloticTheme(theme = theme) { body() } else RhyloticTheme { body() }
            }
        }
        compose.waitForIdle()
        assertEquals(scale, compose.density.fontScale)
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

    // ------------------------------------------------------------------ 6. Editor, find and replace

    private fun windowBounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
    private fun screen() = compose.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().maxBy { it.boundsInWindow.height }.boundsInWindow
    private fun px(dp: Float) = dp * compose.density.density

    /** The query had collapsed to nothing, Close was pushed off, "Repla/ce/with" broke mid-word. */
    @Test fun theFindSlipHoldsItsQueryAtLargeText() {
        show { EditorContent(SampleData.editorFormatted.copy(formatted = false), emptyList(), emptyList(), EditorActions(), initialFind = "ferry", initialReplaceOpen = true) }
        val field = bounds("find-field")
        assertTrue("the query field keeps a real width (${field.width}px)", field.width >= px(120f))
        val typed = compose.onNodeWithTag("find-field", useUnmergedTree = true).layout()
        assertTrue("the query is drawn whole in its field", typed.getLineRight(0) - typed.getLineLeft(0) <= field.width + 1f)
        val close = bounds("find-close")
        val screen = screen()
        assertTrue("Close ($close) is on the screen beside the field", screen.holds(close) && close.left >= field.right - 0.5f && close.width >= px(40f) - 1f)
        // The count goes under the field, so it can never cover the query.
        val count = bounds("find-count")
        assertTrue("the count ($count) is under the field ($field)", count.top >= field.bottom - 0.5f)
        assertWhole("the count", compose.onNodeWithTag("find-count", useUnmergedTree = true))
        for (label in listOf("Replace", "Replace all", "Match case", "Whole words", "Regex", "Replace with")) {
            val node = compose.onNode(hasText(label), useUnmergedTree = true)
            val l = node.layout()
            assertEquals("$label is one line", 1, l.lineCount)
            assertTrue("$label isn't cut short", !l.isLineEllipsized(0))
            assertWhole(label, node)
            assertTrue("$label is on the screen", screen.holds(node.fetchSemanticsNode().boundsInRoot))
        }
    }

    /** At normal size on a phone "foxglov" was clipped by "NO MATCHES": the count has its own line now. */
    @Test @Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
    fun theCountNeverCoversTheQueryOnAPhone() {
        org.robolectric.RuntimeEnvironment.setFontScale(1f)
        show(scale = 1f) { EditorContent(SampleData.editorFormatted.copy(formatted = false), emptyList(), emptyList(), EditorActions(), initialFind = "foxgloves") }
        val field = bounds("find-field")
        val typed = compose.onNodeWithTag("find-field", useUnmergedTree = true).layout()
        assertTrue("foxgloves is whole in the field", typed.getLineRight(0) - typed.getLineLeft(0) <= field.width + 1f)
        val count = bounds("find-count")
        assertTrue("No matches ($count) is clear of the query ($field)", !count.meets(field))
        assertEquals("No matches", compose.onNodeWithTag("find-count", useUnmergedTree = true).layout().layoutInput.text.text)
    }

    // ------------------------------------------------------------------ 7. Editor, comments

    /** "Dele/te" broke mid-word and one comment filled the sheet: the actions fold into More now. */
    @Test fun commentActionsStayWholeAndTwoCommentsFit() {
        show { com.daffyderp.rhylotic.feature.notes.CommentsPanel(SampleWriting.comments, SampleWriting.chapterNow, { _, _ -> }, {}, { _, _ -> }, {}) }
        // At 2.0 the words fold away: none is left in the tree (TalkBack reads the More button).
        for (label in listOf("Edit", "Resolve", "Delete")) assertTrue("$label folded into More", compose.onAllNodes(hasText(label)).fetchSemanticsNodes().isEmpty())
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        // The list is lazy: a card not composed is not on the screen either.
        val cards = listOf(1L, 2L, 3L).mapNotNull { id -> compose.onAllNodes(hasTestTag("comment-$id"), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot }
        assertTrue("at least two comments start on the screen (${cards.map { it.top }} of ${screen.bottom})", cards.count { it.top < screen.bottom && it.height > 0f } >= 2)
        // Every date stays one line beside its actions.
        for (row in compose.onAllNodes(hasTestTag("comment-actions"), useUnmergedTree = true).fetchSemanticsNodes()) {
            assertTrue("an actions row is one 48dp row (${row.boundsInRoot.height}px)", row.boundsInRoot.height <= px(52f))
        }
        // The folded actions are all there, whole, in the menu.
        compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Comment actions"))[0].performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        for (label in listOf("Edit", "Resolve", "Delete")) {
            val n = compose.onAllNodes(hasText(label), useUnmergedTree = true).fetchSemanticsNodes().single { it.layoutInfo.isPlaced }
            val results = mutableListOf<TextLayoutResult>()
            n.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
            assertEquals("$label is one line in the menu", 1, results.single().lineCount)
        }
    }

    /** The slip's cursor stood above its placeholder; and the words being commented on are marked in the text. */
    @Test fun theCommentSlipLinesUpAndMarksItsWords() {
        val quote = "the light went flat"
        show { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = SampleWriting.chapterNow), emptyList(), emptyList(), EditorActions(), initialCursor = 0, initialCommentDraft = quote to SampleWriting.chapterNow.indexOf(quote)) }
        val hint = compose.onNode(hasText("Your note in the margin"), useUnmergedTree = true)
        val hintBase = hint.fetchSemanticsNode().boundsInWindow.top + hint.layout().firstBaseline
        val inner = compose.onNode(hasTestTag("rhy-field-inner") and androidx.compose.ui.test.hasAnyAncestor(hasTestTag("comment-slip")), useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
        val field = compose.onNode(androidx.compose.ui.test.hasSetTextAction() and androidx.compose.ui.test.hasAnyAncestor(hasTestTag("comment-slip")), useUnmergedTree = true).layout()
        val cursorBase = inner.top + field.firstBaseline
        assertEquals("the placeholder sits on the cursor's baseline", cursorBase, hintBase, 1.5f)
        val at = SampleWriting.chapterNow.indexOf(quote)
        assertTrue("the words are marked in the text (${compose.liveEditor().shownComments})", compose.liveEditor().shownComments.any { it.second == at until at + quote.length })
    }

    // ------------------------------------------------------------------ 8. Editor, table

    private val sampleTable get() = com.daffyderp.rhylotic.core.model.MarkdownTable.at(SampleWriting.table, 1)!!.table

    /** "The harb", "CHAPTEF" and a cut POV: columns are as wide as their words now, and the edge says there's more. */
    @Test fun tableCellsAreWholeAndTheEdgeFades() {
        show { com.daffyderp.rhylotic.feature.notes.TableEditor(sampleTable, isNew = false, onDone = {}, onCancel = {}) }
        val t = sampleTable
        for (r in t.rows.indices) for (c in 0 until t.columns) {
            val node = compose.onNodeWithTag("cell-$r-$c", useUnmergedTree = true)
            val l = node.layout()
            val w = node.fetchSemanticsNode().size.width
            assertTrue("cell $r,$c: “${t.rows[r][c]}” (${l.getLineRight(0) - l.getLineLeft(0)}px) fits its ${w}px", l.getLineRight(0) - l.getLineLeft(0) <= w + 1f)
        }
        compose.onNodeWithTag("table-more-edge", useUnmergedTree = true).assertExists()
        assertEquals("the column is named by its header", "CHAPTER", compose.onNodeWithTag("table-column-name", useUnmergedTree = true).layout().layoutInput.text.text)
        // Scrolled to the end, the last column stops a gutter short of the edge and the fade goes.
        compose.onNodeWithTag("table-grid").performSemanticsAction(SemanticsActions.ScrollBy) { it(100_000f, 0f) }
        compose.waitForIdle()
        val last = bounds("cell-0-${t.columns - 1}")
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("the last column ends ${screen.right - last.right}px from the edge", screen.right - last.right >= px(20f) - 1f)
        assertTrue("no fade once the end is in view", compose.onAllNodes(hasTestTag("table-more-edge"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        for (label in listOf("Add row below", "Add column right", "Delete column", "Align left", "Centre", "Align right")) {
            val node = compose.onNode(hasText(label), useUnmergedTree = true)
            compose.onNode(hasText(label)).performScrollTo()
            assertEquals("$label is one line", 1, node.layout().lineCount)
            assertWhole(label, node)
        }
    }

    /** A table that fits has no fade; nor do the header row's impossible moves show as dead chips. */
    @Test fun aNarrowTableHasNoFade() {
        val small = com.daffyderp.rhylotic.core.model.MarkdownTable.at("| A | B |\n|---|---|\n| 1 | 2 |", 0)!!.table
        show { com.daffyderp.rhylotic.feature.notes.TableEditor(small, isNew = false, onDone = {}, onCancel = {}) }
        assertTrue(compose.onAllNodes(hasTestTag("table-more-edge"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue("the header row offers no move", compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Move row up"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }

    /** Lamplight's header cells were black holes: they are a lifted well, lighter than the page. */
    @Test fun lamplightHeaderCellsAreNotVoids() {
        show(com.daffyderp.rhylotic.core.model.ThemeChoice.NIGHT) { com.daffyderp.rhylotic.feature.notes.TableEditor(sampleTable, isNew = false, onDone = {}, onCancel = {}) }
        val img = drawn()
        val cell = compose.onNodeWithTag("cell-0-1", useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
        // The cell's node is inside its padding; just above its text is still the well.
        val fill = img.getPixel(cell.center.x.toInt(), (cell.top - 2).toInt())
        val page = com.daffyderp.rhylotic.core.designsystem.LamplightPalette.page.toArgb()
        assertTrue("the header well (${Integer.toHexString(fill)}) is lighter than the page (${Integer.toHexString(page)})", android.graphics.Color.red(fill) > android.graphics.Color.red(page) + 8)
    }

    // ------------------------------------------------------------------ 9. Editor, format bar

    /** The format bar floated over the text: it is docked now, the text ends at its top, and it meets the bottom edge. */
    @Test fun theFormatBarIsDockedUnderTheText() {
        show { EditorContent(SampleData.editorFormatted.copy(formatted = false), emptyList(), emptyList(), EditorActions()) }
        val dock = windowBounds("editor-dock")
        val bar = windowBounds("editor-toolbar")
        val screen = screen()
        val editor = compose.liveEditor()
        val host = editor.scrollHost ?: editor
        val loc = IntArray(2).also { host.getLocationInWindow(it) }
        assertTrue("the text ends at ${loc[1] + host.height}px, above the bar at ${bar.top}px", loc[1] + host.height <= bar.top + 0.5f)
        assertEquals("the dock runs edge to edge", screen.width, dock.width, 1f)
        assertEquals("the dock meets the bottom of the window", screen.bottom, dock.bottom, 1f)
        assertTrue("the bar is inside the dock", dock.holds(bar))
    }

    // ------------------------------------------------------------------ 10. Editor, picture size

    /** The size slip was pinned at the top: it is under the picture's line now, one balanced row, covering no text. */
    @Test fun theSizePickerSitsOnThePicturesLine() {
        val body = SampleWriting.withImage
        show { CompositionLocalProvider(com.daffyderp.rhylotic.feature.notes.LocalAttachments provides SampleAttachments) { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = body), emptyList(), emptyList(), EditorActions(), initialCursor = body.indexOf("![") + 3) } }
        val v = compose.liveEditor()
        assertEquals("the text never scrolls inside itself", 0, v.scrollY)
        val slip = windowBounds("image-size")
        val loc = IntArray(2).also { v.getLocationInWindow(it) }
        val l = v.layout!!
        val imageLine = l.getLineForOffset(body.indexOf("!["))
        val next = l.getLineForOffset(body.indexOf("The lamps"))
        val imageTop = loc[1] + v.totalPaddingTop + l.getLineTop(imageLine)
        val nextTop = loc[1] + v.totalPaddingTop + l.getLineTop(next)
        assertTrue("the slip ($slip) is under the picture's line (from $imageTop)", slip.top > imageTop)
        assertTrue("the slip ends (${slip.bottom}) before the next text (${nextTop})", slip.bottom <= nextTop + 0.5f)
        val inText = (slip.top - loc[1] - v.totalPaddingTop).toInt()
        assertTrue("the slip belongs to the picture's line (slip at $inText, line ${l.getLineTop(imageLine)}..${l.getLineBottom(imageLine)}, room ${v.roomTop()}, lines ${(0 until l.lineCount).map { l.getLineStart(it) to l.getLineTop(it) }}, spacing ${v.lineSpacingMultiplier})", l.getLineForVertical(inText) == imageLine)
        // Four whole chips, no lone one on a line.
        val chips = listOf("Small", "Medium", "Large", "Full").map { compose.onNode(hasText(it), useUnmergedTree = true) }
        chips.forEach { assertEquals(1, it.layout().lineCount); assertWhole(it.layout().layoutInput.text.text, it) }
        val rows = chips.map { it.fetchSemanticsNode().boundsInWindow }.groupBy { (it.center.y / 4).toInt() }.values.map { it.size }
        assertTrue("chips per row $rows: none alone", rows.size == 1 || rows.all { it >= 2 })
    }

    /** On a tablet the picture was sized to the screen, not the text column, and ran off its edge. */
    @Test @Config(sdk = [34], qualifiers = "w1024dp-h768dp-large-notlong-notround-land-mdpi")
    fun onATabletThePictureFitsTheColumnAndKeepsItsPicker() {
        org.robolectric.RuntimeEnvironment.setFontScale(1f)
        val body = SampleWriting.withImage
        show(scale = 1f) { CompositionLocalProvider(com.daffyderp.rhylotic.feature.notes.LocalAttachments provides SampleAttachments) { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = body), emptyList(), emptyList(), EditorActions(), initialCursor = body.indexOf("![") + 3) } }
        val v = compose.liveEditor()
        val e = v.editableText
        val picture = e.getSpans(0, e.length, android.text.style.ReplacementSpan::class.java).single()
        val width = picture.getSize(v.paint, e, e.getSpanStart(picture), e.getSpanEnd(picture), null)
        assertTrue("the picture's line ($width px) fits the text column (${v.width - v.totalPaddingLeft - v.totalPaddingRight} px)", width <= v.width - v.totalPaddingLeft - v.totalPaddingRight)
        val slip = windowBounds("image-size")
        val loc = IntArray(2).also { v.getLocationInWindow(it) }
        val l = v.layout!!
        val imageLine = l.getLineForOffset(body.indexOf("!["))
        val inText = (slip.top - loc[1] - v.totalPaddingTop).toInt()
        assertTrue("the slip (at $inText) is in the room under the picture's line (${l.getLineTop(imageLine)}..${l.getLineBottom(imageLine)}, room ${v.roomTop()})", l.getLineForVertical(inText) == imageLine)
    }

    // ------------------------------------------------------------------ 11. Pictures under Lamplight

    private object WhitePicture : com.daffyderp.rhylotic.feature.notes.AttachmentResolver {
        private val file by lazy {
            val bmp = android.graphics.Bitmap.createBitmap(400, 240, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }
            java.io.File.createTempFile("white", ".png").apply { deleteOnExit(); outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        }
        override fun file(id: String) = if (id == "white") file else null
        override fun open(id: String) {}
    }

    /** Pixels of a pure white picture as drawn: (pure white, white dimmed to about 0.85). */
    private fun whites(b: android.graphics.Bitmap): Pair<Int, Int> {
        var white = 0; var dim = 0
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        for (c in px) {
            val r = android.graphics.Color.red(c); val g = android.graphics.Color.green(c); val bl = android.graphics.Color.blue(c)
            if (r == 255 && g == 255 && bl == 255) white++
            else if (r in 212..222 && g in 212..222 && bl in 212..222 && kotlin.math.abs(r - bl) <= 1) dim++
        }
        return white to dim
    }

    /** The window's content as drawn (a software draw of the compose view). */
    private fun drawn(): android.graphics.Bitmap {
        val view = compose.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
        val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnIdle { view.draw(android.graphics.Canvas(bitmap)) }
        return bitmap
    }

    private fun picture(theme: com.daffyderp.rhylotic.core.model.ThemeChoice, formatted: Boolean): Pair<Int, Int> {
        val body = "Before.\n\n![White](att:white)\n\nAfter."
        show(theme) { CompositionLocalProvider(com.daffyderp.rhylotic.feature.notes.LocalAttachments provides WhitePicture) { EditorContent(SampleData.editorFormatted.copy(formatted = formatted, body = body), emptyList(), emptyList(), EditorActions(), initialCursor = 0) } }
        return if (formatted) whites(drawn())
        else {
            val v = compose.liveEditor()
            val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
            compose.runOnIdle { v.draw(android.graphics.Canvas(bmp)) }
            whites(bmp)
        }
    }

    @Test fun lamplightDimsPicturesInWrite() {
        val (white, dim) = picture(com.daffyderp.rhylotic.core.model.ThemeChoice.NIGHT, formatted = false)
        assertTrue("no pure white left ($white)", white < 100)
        assertTrue("the picture is drawn at about 0.85 ($dim pixels)", dim > 2000)
    }

    @Test fun lamplightDimsPicturesInRead() {
        val (white, dim) = picture(com.daffyderp.rhylotic.core.model.ThemeChoice.NIGHT, formatted = true)
        assertTrue("no pure white left ($white)", white == 0)
        assertTrue("the picture is drawn at about 0.85 ($dim pixels)", dim > 2000)
    }

    @Test fun paperDrawsPicturesAsTheyAre() {
        val (white, _) = picture(com.daffyderp.rhylotic.core.model.ThemeChoice.LIGHT, formatted = false)
        assertTrue("the white picture is white on Paper ($white)", white > 2000)
    }
}
