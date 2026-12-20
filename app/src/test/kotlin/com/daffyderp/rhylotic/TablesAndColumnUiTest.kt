package com.daffyderp.rhylotic

import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.MarkdownTable
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import com.daffyderp.rhylotic.feature.notes.TableEditor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Tables in Read, Write and the table editor fit the page (or say they scroll), chip rows fade where
 * they run on, the picture size control is one row on a small phone, and on a wide window the
 * writing column, its bars and the format bar's tools are centred. Real text metrics.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-normal-notlong-notround-port-hdpi")
class TablesAndColumnUiTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun show(scale: Float = 1f, content: @Composable () -> Unit) {
        RuntimeEnvironment.setFontScale(scale)
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                RhyloticTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() } }
            }
        }
        compose.waitForIdle()
        assertEquals(scale, compose.density.fontScale)
    }

    private fun px(dp: Float) = dp * compose.density.density
    private fun screen() = compose.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().maxBy { it.boundsInWindow.height }.boundsInWindow
    private fun tagged(tag: String) = compose.onNode(hasTestTag(tag), useUnmergedTree = true)
    private fun exists(tag: String) = compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun SemanticsNodeInteraction.layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.first()
    }

    /** No line of [l] ends inside a word, and every line fits the text's width. */
    private fun assertWordsWhole(what: String, l: TextLayoutResult) {
        val text = l.layoutInput.text.text
        for (i in 0 until l.lineCount) {
            assertTrue("$what: line $i (${l.getLineRight(i) - l.getLineLeft(i)}px) is wider than its cell (${l.size.width}px)", l.getLineRight(i) - l.getLineLeft(i) <= l.size.width + 1f)
            val end = l.getLineEnd(i)
            if (i < l.lineCount - 1 && end in 1 until text.length) {
                assertTrue("$what: \"$text\" breaks mid-word after \"${text.substring(0, end)}\"", text[end - 1].isWhitespace() || text[end].isWhitespace() || text[end - 1] == '-')
            }
        }
        assertTrue("$what: \"$text\" is cut off at the bottom", l.getLineBottom(l.lineCount - 1) <= l.size.height + 1f)
    }

    private fun cells(): List<Pair<String, SemanticsNodeInteraction>> {
        val tag = androidx.compose.ui.semantics.SemanticsProperties.TestTag
        val all = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("a table cell") { n -> n.config.getOrElseNullable(tag) { null }?.startsWith("table-cell-") == true }, useUnmergedTree = true)
        return all.fetchSemanticsNodes().mapIndexed { i, n -> "${n.config[tag]}#$i" to all[i] }
    }

    /** One line, whole: not ellipsized and no wider than the text's box. */
    private fun assertOneWholeLine(what: String, l: TextLayoutResult) {
        assertEquals("$what on one line", 1, l.lineCount)
        assertFalse("$what not cut short", l.isLineEllipsized(0))
        assertTrue("$what fits its box (${l.getLineRight(0) - l.getLineLeft(0)} > ${l.size.width})", l.getLineRight(0) - l.getLineLeft(0) <= l.size.width + 1f)
    }

    // ---------------------------------------------------------------- Read

    /** At 2.0x on 360 dp the decision table ran off the page ("FIRST OR THI", "December 18" cut): now it wraps to fit. */
    @Test fun aReadTableFitsThePageAtLargeText() {
        show(2f) { EditorContent(SampleData.editorFromTemplate, emptyList(), emptyList(), EditorActions()) }
        val pageRight = screen().right - px(20f)
        // Read is a lazy list: walk down the page, checking the cells of each table as it comes into view.
        val page = compose.onNodeWithTag("read-page")
        val seen = HashSet<String>()
        repeat(40) {
            val all = cells()
            assertFalse("these tables fit: no scrolling edge; " + all.map { (t, n) -> t + "=" + n.fetchSemanticsNode().let { "${it.positionInWindow.x}+${it.size.width}" } + " " + n.layout().layoutInput.text.text }, exists("table-more-edge"))
            for ((tag, node) in all) {
                val n = node.fetchSemanticsNode()
                val right = n.positionInWindow.x + n.size.width
                assertTrue("$tag ends at ${right}px, past the page's edge at ${pageRight}px", right <= pageRight + 1f)
                assertWordsWhole(tag, node.layout())
                seen += n.config[androidx.compose.ui.semantics.SemanticsProperties.TestTag] + "@" + node.layout().layoutInput.text.text
            }
            page.performTouchInput { swipeUp(startY = bottom * 0.8f, endY = bottom * 0.3f) }
            compose.waitForIdle()
        }
        assertTrue("the template's tables are drawn (${seen.size} cells seen)", seen.size >= 10)
    }

    /** A table whose words can't all fit scrolls, and says so with the fading edge; still no word is cut. */
    @Test fun aReadTableTooWideToFitScrollsWithAFadingEdge() {
        val wide = "| Extraordinary | Unbelievable | Contemporary | Overwhelming | Sophisticated |\n|---|---|---|---|---|\n| Considerable | Remarkable | Understanding | Particularly | Communication |"
        show(2f) { EditorContent(SampleData.editorFormatted.copy(formatted = true, body = "Before.\n\n$wide\n\nAfter."), emptyList(), emptyList(), EditorActions()) }
        assertTrue("the edge fades while more columns lie past it", exists("table-more-edge"))
        for ((tag, node) in cells()) assertWordsWhole(tag, node.layout())
    }

    // ---------------------------------------------------------------- Write

    private val gridBody = "Where the draft stands.\n\n" + SampleWriting.table + "\n\nThe storm needs a second pass."

    /** The sample four-column table was raw Markdown on any 360 dp phone: the gaps close up and it is a grid. */
    @Test fun aWriteTableOfShortWordsIsAGridOnASmallPhone() {
        show { EditorContent(SampleData.editorRaw.copy(title = "Chapters", body = gridBody), emptyList(), emptyList(), EditorActions(), initialCursor = 0) }
        val v = compose.liveEditor()
        val l = v.layout!!
        val text = v.text.toString()
        assertEquals("the text never changes", gridBody, text)
        fun x(word: String, from: String) = l.getPrimaryHorizontal(text.indexOf(word, text.indexOf(from)))
        val first = listOf(x("Chapter", "| Chapter"), x("The harbour", "| The harbour"), x("The ferry", "| The ferry"), x("Letters", "| Letters"))
        assertTrue("first column lines up: $first", first.max() - first.min() <= 1.5f)
        val pov = listOf(x("POV", "| Chapter"), x("Ada", "| The harbour"), x("Tom", "| Letters"))
        assertTrue("POV column lines up: $pov", pov.max() - pov.min() <= 1.5f)
        val divider = text.indexOf("|:--")
        assertEquals("the divider is drawn as a rule, its text hidden", l.getPrimaryHorizontal(divider), l.getPrimaryHorizontal(text.indexOf('\n', divider)), 1f)
        // Every row on one line: a grid, not wrapped text.
        for (row in listOf("| Chapter", "| The harbour", "| The storm")) {
            val a = text.indexOf(row); val b = text.indexOf('\n', a)
            assertEquals("$row is one line", l.getLineForOffset(a), l.getLineForOffset(b))
        }
    }

    /** A table too wide for any gap stays as written, but never shows the raw `|---|` divider. */
    @Test fun aWriteTableTooWideKeepsItsRowsButHidesTheDivider() {
        val wide = "| A heading that runs on for a while | Another heading that runs on | A third long heading |\n|:--|--:|:--|\n| Some words | More words here | And more |"
        val body = "Before.\n\n$wide\n\nAfter."
        show { EditorContent(SampleData.editorRaw.copy(body = body), emptyList(), emptyList(), EditorActions(), initialCursor = 0) }
        val v = compose.liveEditor()
        val l = v.layout!!
        assertEquals(body, v.text.toString())
        val divider = body.indexOf("|:--")
        assertEquals("the divider's text is hidden", l.getPrimaryHorizontal(divider), l.getPrimaryHorizontal(body.indexOf('\n', divider)), 1f)
        // The rows themselves are not a grid (they wrap as written).
        val head = body.indexOf("| A heading")
        assertTrue("the header row wraps as text", l.getLineForOffset(head) != l.getLineForOffset(body.indexOf('\n', head)))
    }

    // ---------------------------------------------------------------- the table editor

    private val longCell = "A long note about this scene that runs well past the widest a column is drawn, so it has to wrap"

    /** A cell longer than the widest column wrapped nowhere: it scrolled inside a one-line field, its words hidden. */
    @Test fun aLongCellWrapsAndItsFieldGrows() {
        val t = MarkdownTable.at("| Scene | Note |\n|---|---|\n| One | $longCell |", 1)!!.table
        show { TableEditor(t, isNew = false, onDone = {}, onCancel = {}) }
        val cell = compose.onNodeWithContentDescription("Row 1, column 2")
        val head = compose.onNodeWithContentDescription("Header, column 2")
        val b = cell.fetchSemanticsNode().boundsInWindow
        assertTrue("the column stays within 300 dp (${b.width}px)", b.width <= px(300f) + 1f)
        val l = cell.layout()
        assertTrue("the long cell wraps (${l.lineCount} lines)", l.lineCount >= 2)
        assertTrue("its field grows to show every line (${b.height}px vs ${l.size.height}px of text)", b.height >= l.size.height)
        assertTrue("taller than a one-line cell", b.height > head.fetchSemanticsNode().boundsInWindow.height + 1f)
        val left = compose.onNodeWithContentDescription("Row 1, column 1").fetchSemanticsNode().boundsInWindow
        assertEquals("the row's cells are one height", b.height, left.height, 1f)
    }

    /** The column under the cursor jumped narrower while typing: it now holds until you leave it. */
    @Test fun aColumnDoesNotNarrowWhileTypingInIt() {
        val t = MarkdownTable.at("| Name | Words |\n|---|---|\n| The harbour at night in winter | 3,200 |", 1)!!.table
        show { TableEditor(t, isNew = false, onDone = {}, onCancel = {}) }
        fun width() = compose.onNodeWithContentDescription("Header, column 1").fetchSemanticsNode().boundsInWindow.width
        val before = width()
        compose.onNodeWithContentDescription("Row 1, column 1").performClick()
        compose.onNodeWithContentDescription("Row 1, column 1").performTextReplacement("Harbour")
        compose.waitForIdle()
        assertEquals("while its cell has focus the column keeps its width", before, width(), 0.5f)
        compose.onNodeWithContentDescription("Row 1, column 2").performClick()
        compose.waitForIdle()
        assertTrue("once you leave it, it settles narrower (${width()} < $before)", width() < before - 1f)
    }

    // ---------------------------------------------------------------- the picture size control

    /** Small, Medium, Large, Full went two and two on a 360 dp phone at ordinary text: one row now. */
    @Test fun thePictureSizesShareOneRowOnASmallPhone() {
        val body = SampleWriting.withImage
        show { CompositionLocalProvider(com.daffyderp.rhylotic.feature.notes.LocalAttachments provides SampleAttachments) { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = body), emptyList(), emptyList(), EditorActions(), initialCursor = body.indexOf("![") + 3) } }
        val tops = listOf("Small", "Medium", "Large", "Full").map { tagged("image-size-$it").fetchSemanticsNode().boundsInWindow }
        assertTrue("one row: ${tops.map { it.top }}", tops.all { kotlin.math.abs(it.top - tops[0].top) <= 1f })
        for (name in listOf("Small", "Medium", "Large", "Full")) {
            val l = compose.onNode(hasText(name), useUnmergedTree = true).layout()
            assertOneWholeLine(name, l)
        }
        assertTrue("inside the window", tops.last().right <= screen().right)
    }

    // ---------------------------------------------------------------- chip rows

    /** "Chapter 3 s…" ran off the edge: the suggestions are whole chips and the row's end fades. */
    @Test fun linkSuggestionsAreWholeAndTheirRowFadesAtTheEdge() {
        val body = "Mara takes the night ferry. See [[Ch"
        show {
            EditorContent(SampleData.editorRaw.copy(body = body), emptyList(), emptyList(), EditorActions(suggestTitles = { listOf("Character notes", "Chapter outline", "Chapter 3 draft") }), initialCursor = body.length)
        }
        compose.waitUntil(3_000) { exists("link-suggestions") }
        assertTrue("the row runs on past the edge, which fades", exists("link-suggestions-more"))
        for (title in listOf("Character notes", "Chapter outline", "Chapter 3 draft")) {
            assertOneWholeLine(title, compose.onNode(hasText(title), useUnmergedTree = true).layout())
        }
    }

    /** "Titl…" was cut at the template bar's edge: the row fades there. */
    @Test fun theTemplatePlaceholdersFadeAtTheEdge() {
        show { EditorContent(SampleData.editorTemplate, emptyList(), emptyList(), EditorActions(), initialCursor = 0) }
        assertTrue(exists("template-chips"))
        assertTrue("the placeholders run on past the edge, which fades", exists("template-bar-more"))
    }

    // ---------------------------------------------------------------- the tablet column

    /** On a 1024 dp window the writing column sat at the left with 45% of the page empty: it is centred. */
    @Test @Config(sdk = [34], qualifiers = "w1024dp-h768dp-large-notlong-notround-land-mdpi")
    fun onAWideWindowTheWritingColumnAndItsToolsAreCentred() {
        show { EditorContent(SampleData.editorFormatted.copy(formatted = false), SampleData.backlinks, emptyList(), EditorActions()) }
        val sc = screen()
        val v = compose.liveEditor()
        val loc = IntArray(2).also { v.getLocationInWindow(it) }
        val textLeft = loc[0] + v.totalPaddingLeft
        val textRight = loc[0] + v.width - v.totalPaddingRight
        val leftMargin = textLeft - sc.left
        val rightMargin = sc.right - textRight
        assertTrue("the text column is the reading width at most (${textRight - textLeft}px)", textRight - textLeft <= px(620f))
        assertEquals("left ($leftMargin) and right ($rightMargin) margins match", leftMargin, rightMargin, px(3f))
        val tools = tagged("format-tools").fetchSemanticsNode().boundsInWindow
        assertEquals("the format bar's tools are centred on the column", (textLeft + textRight) / 2f, tools.center.x, px(3f))
        val dock = tagged("editor-dock").fetchSemanticsNode().boundsInWindow
        assertEquals("the strip itself runs the full width", sc.width, dock.width, 1f)
    }

    @Test @Config(sdk = [34], qualifiers = "w1024dp-h768dp-large-notlong-notround-land-mdpi")
    fun onAWideWindowTheFindAndCommentSlipsStandOverTheColumn() {
        val body = SampleWriting.chapterNow
        val quote = "the light went flat"
        show { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = body), emptyList(), emptyList(), EditorActions(), initialCursor = 0, initialCommentDraft = quote to body.indexOf(quote)) }
        val sc = screen()
        // The tag sits inside the slip's own padding (12 dp at the start, 4 at the end).
        val inner = tagged("comment-slip").fetchSemanticsNode().boundsInWindow
        val slip = androidx.compose.ui.geometry.Rect(inner.left - px(12f), inner.top, inner.right + px(4f), inner.bottom)
        assertEquals("the comment slip is centred", sc.center.x, slip.center.x, px(3f))
        assertTrue("and no wider than the reading column", slip.width <= px(620f))
    }

    @Test @Config(sdk = [34], qualifiers = "w1024dp-h768dp-large-notlong-notround-land-mdpi")
    fun onAWideWindowTheFindSlipIsCentredAndStillOneRow() {
        show { EditorContent(SampleData.editorFormatted.copy(formatted = false), emptyList(), emptyList(), EditorActions(), initialFind = "ferry") }
        val sc = screen()
        val field = tagged("find-field").fetchSemanticsNode().boundsInWindow
        val close = tagged("find-close").fetchSemanticsNode().boundsInWindow
        val count = tagged("find-count").fetchSemanticsNode().boundsInWindow
        assertEquals("the count shares the field's row", field.center.y, count.center.y, px(4f))
        val slip = tagged("find-slip").fetchSemanticsNode().boundsInWindow
        assertEquals("the find slip is centred", sc.center.x, slip.center.x, px(3f))
        assertTrue("and no wider than the reading column (${slip.width}px)", slip.width <= px(620f) + 1f)
        assertTrue("the close button is inside it", close.right <= slip.right + 1f)
    }
}
