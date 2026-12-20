package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.ThemeChoice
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
 * Editor polish at 2.0× text on a 360 dp phone, with real text metrics: the shortcuts card, the
 * outline, the quick switcher, the comment quote, the find slip's Replace all, and the cover
 * picture under Lamplight.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-normal-notlong-notround-port-hdpi", fontScale = 2f)
class EditorPolishLargeTextTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun show(theme: ThemeChoice? = null, scale: Float = 2f, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                val body: @Composable () -> Unit = { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() } }
                if (theme != null) RhyloticTheme(theme = theme) { body() } else RhyloticTheme { body() }
            }
        }
        compose.waitForIdle()
        assertEquals(scale, compose.density.fontScale)
    }

    private fun SemanticsNode.layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.single()
    }
    private fun SemanticsNodeInteraction.layout() = fetchSemanticsNode().layout()
    private fun tagged(tag: String) = compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes()
    /** Unclipped top and bottom in the root (a node below the screen still has its real place). */
    private val SemanticsNode.top get() = positionInRoot.y
    private val SemanticsNode.bottom get() = positionInRoot.y + size.height
    private fun px(dp: Float) = dp * compose.density.density

    // ------------------------------------------------------------------ shortcuts card

    /** Rows touched, and a wrapped name left its keys floating between its two lines. */
    @Test fun shortcutRowsBreatheAndKeysSitOnTheNamesFirstLine() {
        show { com.daffyderp.rhylotic.feature.notes.ShortcutsSheet() }
        val names = tagged("shortcut-name"); val keys = tagged("shortcut-keys"); val rows = tagged("shortcut-row")
        assertEquals(15, rows.size)
        assertTrue("at 2.0 some names wrap (else this proves nothing)", names.any { it.layout().lineCount >= 2 })
        for (i in names.indices) {
            val n = names[i].layout(); val k = keys[i].layout()
            val nameBase = names[i].top + n.firstBaseline
            val keyBase = keys[i].top + k.firstBaseline
            assertEquals("row $i: the keys sit on the name's first baseline", nameBase, keyBase, 1f)
            assertTrue("row $i: the keys are within the name's first line", keys[i].top >= names[i].top + n.getLineTop(0) - 1f && keyBase <= names[i].top + n.getLineBottom(0) + 1f)
            assertEquals("row $i: keys one line", 1, k.lineCount)
        }
        for (i in rows.indices) {
            assertTrue("row $i is at least 48 dp (${rows[i].size.height}px)", rows[i].size.height >= px(48f) - 1f)
            if (i > 0) assertTrue("rows ${i - 1} and $i don't touch (${rows[i].top - rows[i - 1].bottom}px)", rows[i].top - rows[i - 1].bottom >= px(8f) - 1f)
        }
    }

    // ------------------------------------------------------------------ outline

    /** "Part One" was thinner and greyer than its scenes, and "33 w" was cryptic. */
    @Test fun outlineLevelsReadStrongestFirstAndCountsAreWords() {
        val text = "# Part One\nOne two three.\n## The ferry\nFour five.\n### At the rail\nSix."
        show { com.daffyderp.rhylotic.feature.notes.OutlinePanel(text, 0, {}, { _, _ -> }, {}, {}) }
        val styles = (0..2).map { compose.onNodeWithTag("outline-title-$it", useUnmergedTree = true).layout().layoutInput.style }
        val w = styles.map { it.fontWeight ?: FontWeight.Normal }
        assertTrue("part above scene above subsection in weight ($w)", w[0] > w[1] && w[1] > w[2])
        assertTrue("and in size (${styles.map { it.fontSize }})", styles[0].fontSize.value > styles[1].fontSize.value && styles[1].fontSize.value > styles[2].fontSize.value)
        assertEquals("the part is in ink, not grey", com.daffyderp.rhylotic.core.designsystem.PaperPalette.ink, styles[0].color)
        val counts = (0..2).map { compose.onNodeWithTag("outline-words-$it", useUnmergedTree = true) }
        // A section counts everything under it, its headings' words included.
        assertEquals(listOf("13\u00A0words", "8\u00A0words", "4\u00A0words"), counts.map { it.layout().layoutInput.text.text })
        assertTrue("in small caps", counts[0].layout().layoutInput.style.fontFeatureSettings!!.contains("smcp"))
        // At 2.0 the count goes under the heading, whole, so it never squeezes it.
        for (i in 0..2) {
            val c = counts[i].fetchSemanticsNode(); val t = tagged("outline-title-$i").single()
            assertEquals("count $i one line", 1, c.layout().lineCount)
            assertTrue("count $i under its heading", c.top >= t.bottom - 1f)
        }
        assertEquals("1\u00A0word", com.daffyderp.rhylotic.feature.notes.outlineWords(1))
    }

    // ------------------------------------------------------------------ quick switcher

    /** The placeholder wrapped with the caret over its "G"; icons floated between a command's two lines. */
    @Test fun switcherPlaceholderIsOneLine() {
        show { com.daffyderp.rhylotic.feature.notes.QuickSwitcher(SampleWriting.switcherNotes, SampleWriting.commands, {}, {}, {}) }
        assertEquals("the placeholder is one line", 1, compose.onNodeWithTag("switcher-placeholder", useUnmergedTree = true).layout().lineCount)
    }

    @Test fun switcherIconsSitByTheFirstLine() {
        show { com.daffyderp.rhylotic.feature.notes.QuickSwitcher(SampleWriting.switcherNotes, SampleWriting.commands, {}, {}, {}, initialQuery = ">") }
        var twoLine = 0
        for (i in SampleWriting.commands.indices) {
            val name = tagged("switcher-name-$i").singleOrNull() ?: continue
            val icon = tagged("switcher-icon-$i").single()
            val l = name.layout()
            if (l.lineCount >= 2) twoLine++
            val firstMid = name.top + (l.getLineTop(0) + l.getLineBottom(0)) / 2
            val iconMid = (icon.top + icon.bottom) / 2
            assertEquals("row $i: the icon is centred on the name's first line", firstMid, iconMid, 1.5f)
        }
        assertTrue("some command names wrap at 2.0 ($twoLine)", twoLine > 0)
    }

    // ------------------------------------------------------------------ comments

    private fun assertRulesSpanTheirQuotes() {
        val rules = tagged("quote-rule"); val words = tagged("quote-words")
        assertTrue(rules.isNotEmpty() && rules.size == words.size)
        for (i in rules.indices) {
            val r = rules[i]; val w = words[i]
            assertEquals("rule $i starts with its words", w.top, r.top, 1f)
            assertEquals("rule $i ends with its words", w.bottom, r.bottom, 1f)
            val l = w.layout()
            assertEquals("quote $i: no leading above its first line", 0f, l.getLineTop(0), 1f)
            assertEquals("quote $i: none below its last", l.size.height.toFloat(), l.getLineBottom(l.lineCount - 1), 1f)
        }
    }

    /** The amber rule started above the quote and was half its height. */
    @Test fun theQuoteRuleSpansExactlyTheQuotesLines() {
        // One quote long enough to run over two lines, from the sample chapter's own words.
        val long = SampleWriting.chapterNow.substringBefore('.').take(60).trim()
        val comments = listOf(SampleWriting.comments[0], SampleWriting.comments[1].copy(quote = long, start = SampleWriting.chapterNow.indexOf(long)))
        show { com.daffyderp.rhylotic.feature.notes.CommentsPanel(comments, SampleWriting.chapterNow, { _, _ -> }, {}, { _, _ -> }, {}) }
        assertRulesSpanTheirQuotes()
        assertTrue("a quote runs over more than one line here", tagged("quote-words").any { it.layout().lineCount >= 2 })
    }

    @Test fun theSlipsQuoteRuleSpansItsLinesAndItsLabelIsSmallCaps() {
        val quote = "the light went flat"
        show { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = SampleWriting.chapterNow), emptyList(), emptyList(), EditorActions(), initialCursor = 0, initialCommentDraft = quote to SampleWriting.chapterNow.indexOf(quote)) }
        assertRulesSpanTheirQuotes()
        // The slip says what it is in small caps, as a field's label does.
        val label = compose.onNodeWithTag("comment-slip-label", useUnmergedTree = true).layout().layoutInput
        assertEquals("Comment", label.text.text)
        assertTrue(label.style.fontFeatureSettings!!.contains("smcp"))
    }

    // ------------------------------------------------------------------ find slip

    @Test fun replaceAllIsWholeAtLargeText() {
        show { EditorContent(SampleData.editorFormatted.copy(formatted = false), emptyList(), emptyList(), EditorActions(), initialFind = "ferry", initialReplaceOpen = true) }
        val screen = compose.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().maxBy { it.boundsInWindow.height }.boundsInWindow
        val node = compose.onNode(hasText("Replace all"), useUnmergedTree = true).fetchSemanticsNode()
        val l = node.layout()
        assertEquals(1, l.lineCount); assertTrue(!l.isLineEllipsized(0))
        assertTrue("its box holds it", l.getLineRight(0) - l.getLineLeft(0) <= l.size.width + 1f)
        val b = node.boundsInWindow
        assertTrue("on the screen ($b in $screen)", b.left >= screen.left - 0.5f && b.right <= screen.right + 0.5f)
        val field = compose.onNodeWithTag("find-replace-field", useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
        assertTrue("under the replacement, which keeps its width (${field.width}px)", b.top >= field.bottom - 0.5f && field.width >= px(120f) - 1f)
    }

    /** At ordinary size on a 360 dp phone the two buttons would squeeze the replacement under 120 dp: they go under it. */
    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-normal-notlong-notround-port-hdpi", fontScale = 1f)
    fun replaceAllLeavesTheFieldItsWidthOnASmallPhone() {
        org.robolectric.RuntimeEnvironment.setFontScale(1f)
        show(scale = 1f) { EditorContent(SampleData.editorFormatted.copy(formatted = false), emptyList(), emptyList(), EditorActions(), initialFind = "ferry", initialReplaceOpen = true) }
        val field = compose.onNodeWithTag("find-replace-field", useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
        assertTrue("the replacement keeps 120 dp (${field.width}px)", field.width >= px(120f) - 1f)
        for (label in listOf("Replace", "Replace all")) {
            val n = compose.onNode(hasText(label), useUnmergedTree = true).fetchSemanticsNode()
            val l = n.layout()
            assertEquals("$label one line", 1, l.lineCount)
            assertTrue("$label whole", l.getLineRight(0) - l.getLineLeft(0) <= l.size.width + 1f && n.boundsInWindow.right <= px(360f) + 0.5f)
        }
    }

    /** On a phone wide enough they stay beside the replacement. */
    @Test @Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi", fontScale = 1f)
    fun replaceButtonsStayBesideTheFieldOnAWiderPhone() {
        org.robolectric.RuntimeEnvironment.setFontScale(1f)
        show(scale = 1f) { EditorContent(SampleData.editorFormatted.copy(formatted = false), emptyList(), emptyList(), EditorActions(), initialFind = "ferry", initialReplaceOpen = true) }
        val field = compose.onNodeWithTag("find-replace-field", useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
        val all = compose.onNode(hasText("Replace all"), useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
        assertTrue("beside it ($all, field $field)", all.left >= field.right - 0.5f && all.top < field.bottom)
        assertTrue("the field keeps 120 dp", field.width >= px(120f) - 1f)
    }

    // ------------------------------------------------------------------ cover under Lamplight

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

    private fun cover(theme: ThemeChoice, formatted: Boolean): Pair<Int, Int> {
        val body = "---\ncover: att:white\n---\nBefore.\n\nAfter."
        show(theme) { CompositionLocalProvider(com.daffyderp.rhylotic.feature.notes.LocalAttachments provides WhitePicture) { EditorContent(SampleData.editorFormatted.copy(formatted = formatted, body = body), emptyList(), emptyList(), EditorActions(), initialCursor = 0) } }
        compose.waitUntil(3_000) { tagged("cover-picture").isNotEmpty() }
        val view = compose.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
        val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnIdle { view.draw(android.graphics.Canvas(bitmap)) }
        return whites(bitmap)
    }

    @Test fun lamplightDimsTheCoverInRead() {
        val (white, dim) = cover(ThemeChoice.NIGHT, formatted = true)
        assertTrue("no pure white left ($white)", white == 0)
        assertTrue("the cover is drawn at about 0.85 ($dim pixels)", dim > 2000)
    }

    @Test fun lamplightDimsTheCoverInWrite() {
        val (white, dim) = cover(ThemeChoice.NIGHT, formatted = false)
        assertTrue("no pure white left ($white)", white < 100)
        assertTrue("the cover is drawn at about 0.85 ($dim pixels)", dim > 2000)
    }

    @Test fun paperDrawsTheCoverAsItIs() {
        val (white, _) = cover(ThemeChoice.LIGHT, formatted = true)
        assertTrue("the white cover is white on Paper ($white)", white > 2000)
    }
}
