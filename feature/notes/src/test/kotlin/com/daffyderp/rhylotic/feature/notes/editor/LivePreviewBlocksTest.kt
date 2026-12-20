package com.daffyderp.rhylotic.feature.notes.editor

import android.graphics.Typeface
import android.os.Looper
import android.text.InputType
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * Live preview of whole blocks: the opening heading that repeats the title (folded off the cursor
 * line), tables drawn as a grid off the cursor row, typewriter scrolling, and the platform spell
 * check the editor leaves switched on. Text is measured, so this runs with native graphics.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1000dp-h800dp-mdpi")
class LivePreviewBlocksTest {
    private lateinit var v: LiveEditText
    private val theme = LiveTheme(
        ink = 0xFF111111.toInt(), inkSoft = 0xFF555555.toInt(), inkFaint = 0xFF999999.toInt(), accent = 0xFF7B2C30.toInt(), onAccent = -1,
        accentWash = 0x337B2C30, highlight = 0x55FFDD00, codeWell = 0x22000000, match = 0x55FFDD00, matchCurrent = 0x99FFDD00.toInt(),
        calloutNote = 0x22000000, calloutWarning = 0x22FF0000, calloutTip = 0x2200FF00,
        textSize = 32f, lineHeight = 1.6f,
        face = { w, it, _ -> Typeface.create(Typeface.SERIF, if (w >= 600) (if (it) Typeface.BOLD_ITALIC else Typeface.BOLD) else if (it) Typeface.ITALIC else Typeface.NORMAL) },
    )

    @Before fun setUp() {
        v = LiveEditText(ApplicationProvider.getApplicationContext())
        v.theme = theme
    }

    private fun layOut(w: Int = 1000, h: Int = 800) {
        v.layoutParams = android.view.ViewGroup.LayoutParams(w, h)
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private inline fun <reified T> spansIn(a: Int, b: Int): List<T> = v.editableText.let { e -> e.getSpans(a, b, T::class.java).filter { e.getSpanStart(it) >= a && e.getSpanStart(it) < maxOf(b, a + 1) } }

    // ----- the title's echo -----

    @Test fun theOpeningHeadingThatRepeatsTheTitleFoldsAwayOffTheCursorLine() {
        val body = "# The crossing\nMara takes the night ferry."
        v.title = "The crossing"
        v.isFocusedForStyling = true
        v.setMarkdown(body, selStart = body.length)
        layOut()
        // Off the cursor line: folded away entirely (no words, no height), and the text untouched.
        assertEquals(body, v.text.toString())
        assertEquals(0, v.titleEchoLineForTest)
        assertEquals(1, spansIn<TitleEchoSpan>(0, 14).size)
        assertTrue("its characters are hidden", spansIn<HiddenSpan>(0, 14).any { v.editableText.getSpanStart(it) == 0 && v.editableText.getSpanEnd(it) == 14 })
        val l = v.layout
        assertEquals("the line takes no height", l.getLineTop(0), l.getLineBottom(0))
        assertEquals("the first paragraph starts at the top", 0, l.getLineTop(l.getLineForOffset(15)))

        // On the cursor line it is an ordinary heading again, its `# ` faint in the margin for editing.
        v.setSelection(5)
        assertTrue(spansIn<TitleEchoSpan>(0, 14).isEmpty())
        assertTrue("nothing hidden", spansIn<HiddenSpan>(0, 14).isEmpty())
        assertEquals("its `# ` hangs in the margin", listOf("# "), v.hangingMarksForTest)
        assertTrue(spansIn<SizeSpan>(0, 14).any { it.sizeChange == theme.headingScale[0] })
        assertTrue("a heading's height", v.layout.getLineBottom(0) - v.layout.getLineTop(0) > theme.textSize)
        assertEquals(body, v.text.toString())

        // And off it again.
        v.setSelection(body.length)
        assertEquals(1, spansIn<TitleEchoSpan>(0, 14).size)
        assertEquals(v.layout.getLineTop(0), v.layout.getLineBottom(0))
    }

    @Test fun onlyTheSameWordsFold() {
        v.title = "The storm"
        v.setMarkdown("# The crossing\ntext", selStart = 0)
        assertEquals(-1, v.titleEchoLineForTest)
        assertTrue(spansIn<TitleEchoSpan>(0, 14).isEmpty())
        // Renaming the note to match folds it without retyping the body.
        v.title = "the crossing."
        assertEquals(0, v.titleEchoLineForTest)
        // After front matter and a blank line it is still the opening heading.
        val body = "---\ngoal: 100\n---\n\n## The crossing\ntext"
        v.setMarkdown(body, selStart = body.length)
        assertEquals(4, v.titleEchoLineForTest)
        val at = body.indexOf("## ")
        assertEquals(1, spansIn<TitleEchoSpan>(at, at + 15).size)
        // A heading further down is a heading, not an echo.
        v.setMarkdown("Intro.\n# The crossing", selStart = 0)
        assertEquals(-1, v.titleEchoLineForTest)
    }

    // ----- tables -----

    private val table = "| Scene | Words | Status |\n| --- | --- | --- |\n| The quay | 2,400 | Revised |\n| The crossing | 3,100 | Draft |\n\nAfter."

    private fun rowStart(k: Int): Int { var o = 0; repeat(k) { o = table.indexOf('\n', o) + 1 }; return o }
    private fun rowEnd(k: Int): Int = table.indexOf('\n', rowStart(k)).let { if (it < 0) table.length else it }

    @Test fun aTableIsAGridOffTheCursorRowAndRawOnIt() {
        v.isFocusedForStyling = true
        v.setMarkdown(table, selStart = table.length)
        layOut()
        assertEquals("the text never changes", table, v.text.toString())
        for (k in listOf(0, 2, 3)) assertEquals("row $k: a gap span per pipe", 4, spansIn<CellGapSpan>(rowStart(k), rowEnd(k)).size)
        // The divider is the rule under the header: hidden text, one hairline.
        assertEquals(1, spansIn<TableRuleSpan>(rowStart(1), rowEnd(1)).size)
        assertTrue(spansIn<HiddenSpan>(rowStart(1), rowEnd(1)).isNotEmpty())
        // No pipe is drawn off the cursor row: every one lies under a gap that draws nothing (no glyph, no rule).
        val e = v.editableText
        for (k in listOf(0, 2, 3)) for (i in rowStart(k) until rowEnd(k)) if (table[i] == '|') {
            val gaps = e.getSpans(i, i + 1, CellGapSpan::class.java).filter { e.getSpanStart(it) <= i && e.getSpanEnd(it) > i }
            assertEquals("pipe at $i is under one gap", 1, gaps.size)
            assertTrue("and the gap draws no rule", gaps[0].ruleAt < 0)
        }
        // The header is in small capitals, as Read sets it; a hairline closes the last row.
        assertEquals(3, spansIn<SmallCapsSpan>(rowStart(0), rowEnd(0)).size)
        assertEquals(1, spansIn<TableEndSpan>(rowStart(3), rowEnd(3)).size)

        // Columns line up: each cell starts at the same x on every row (Words is figures: right-aligned, so its ends line up).
        val l = v.layout
        fun x(at: Int) = l.getPrimaryHorizontal(at)
        val sceneX = listOf("Scene" to 0, "The quay" to 2, "The crossing" to 3).map { (w, k) -> x(table.indexOf(w, rowStart(k))) }
        assertTrue("first column aligned: $sceneX", sceneX.max() - sceneX.min() <= 1.5f)
        val statusX = listOf("Status" to 0, "Revised" to 2, "Draft" to 3).map { (w, k) -> x(table.indexOf(w, rowStart(k))) }
        assertTrue("Status column aligned: $statusX", statusX.max() - statusX.min() <= 1.5f)
        val wordsEnd = listOf("2,400" to 2, "3,100" to 3).map { (w, k) -> x(table.indexOf(w, rowStart(k)) + w.length) }
        assertTrue("figures end together: $wordsEnd", wordsEnd.max() - wordsEnd.min() <= 1.5f)

        // The cursor in row 2's first cell: the row stays in the grid (its cells where they were);
        // only that cell's pipe beside it is drawn, faint, in the gap. The other rows draw no pipes.
        val quayX = x(table.indexOf("The quay"))
        v.setSelection(rowStart(2) + 3)
        val gaps = spansIn<CellGapSpan>(rowStart(2), rowEnd(2)).sortedBy { v.editableText.getSpanStart(it) }
        assertEquals(4, gaps.size)
        assertEquals("only the pipe after the edited cell shows", listOf(false, true, false, false), gaps.map { it.pipeAt >= 0 })
        assertEquals("the row didn't move", quayX, v.layout.getPrimaryHorizontal(table.indexOf("The quay")), 1.5f)
        // In the last cell, the pipes either side of it show.
        v.setSelection(table.indexOf("Revised") + 2)
        assertEquals(listOf(false, false, true, true), spansIn<CellGapSpan>(rowStart(2), rowEnd(2)).sortedBy { v.editableText.getSpanStart(it) }.map { it.pipeAt >= 0 })
        for (k in listOf(0, 3)) assertTrue(spansIn<CellGapSpan>(rowStart(k), rowEnd(k)).let { g -> g.size == 4 && g.none { it.pipeAt >= 0 } })
        v.setSelection(rowStart(2) + 3)
        assertEquals(table, v.text.toString())
        // Typing in it changes only what was typed.
        v.editableText.insert(rowStart(2) + 6, "y")
        assertEquals(table.substring(0, rowStart(2) + 6) + "y" + table.substring(rowStart(2) + 6), v.text.toString())
    }

    @Test fun aTableTooWideForThePageKeepsItsRowsButHidesTheDivider() {
        val wide = "| " + List(12) { "A rather long heading $it" }.joinToString(" | ") + " |\n|" + " --- |".repeat(12) + "\n| " + List(12) { "x" }.joinToString(" | ") + " |"
        v.setMarkdown(wide, selStart = wide.length)
        layOut()
        assertTrue("the rows stay as written", spansIn<CellGapSpan>(0, wide.length).isEmpty())
        assertEquals(wide, v.text.toString())
        val d0 = wide.indexOf('\n') + 1; val d1 = wide.indexOf('\n', d0)
        assertTrue("the divider row is hidden, never raw", spansIn<HiddenSpan>(d0, d1).isNotEmpty())
        assertEquals("and drawn as the rule", 1, spansIn<TableRuleSpan>(d0, d1).size)
    }

    @Test fun aTableClosesUpItsGapsBeforeGivingUpOnTheGrid() {
        // Four columns that fit with gaps of 0.6x the text size but not the widest (Read's 18 dp, about 1.03x).
        v.setMarkdown("x", selStart = 0)
        layOut()
        val paint = android.text.TextPaint().apply { typeface = theme.face(400, false, LiveTheme.Role.Body); textSize = theme.textSize }
        val cells = listOf("Harbour", "3,200", "Ada", "done")
        val widths = cells.sumOf { paint.measureText(it).toDouble() }.toFloat()
        val page = 1000 - v.totalPaddingLeft - v.totalPaddingRight
        // Pad the cells' words so they take all but 1.0x gaps of the page.
        val spare = page - widths - 3 * theme.textSize * 1.0f
        val n = (spare / paint.measureText("m")).toInt().coerceAtLeast(0)
        val first = "Harbour" + "m".repeat(n)
        // The long cells are in the body (the header's are single letters), so the columns are these widths.
        val t = "| A | B | C | D |\n|---|--:|---|---|\n| $first | 3,200 | Ada | done |\n\nAfter."
        v.isFocusedForStyling = true
        v.setMarkdown(t, selStart = t.length)
        layOut()
        val body = t.indexOf("| $first")
        assertEquals("a grid: a gap span per pipe", 5, spansIn<CellGapSpan>(body, t.indexOf('\n', body)).size)
        assertEquals("on one line", v.layout.getLineForOffset(body), v.layout.getLineForOffset(t.indexOf('\n', body)))
    }

    // ----- syntax per element -----

    private val para = "Mara takes the **night ferry** across to the island before the light goes, and the crossing is rough all the way. " +
        "See [[Character notes]] for her and [[Harbour research|the harbour]] for the quay, which is where it all begins again."
    private val doc = "$para\n\nThe next paragraph."

    private fun ranges(cls: Class<*>): Set<IntRange> = v.editableText.let { e -> e.getSpans(0, e.length, cls).map { e.getSpanStart(it) until e.getSpanEnd(it) }.toSet() }
    private fun r(start: Int, len: Int) = start until start + len
    private val boldMarks get() = setOf(r(para.indexOf("**night"), 2), r(para.indexOf("** across"), 2))
    private val link1Marks get() = setOf(r(para.indexOf("[[Character"), 2), r(para.indexOf("]] for her"), 2))
    private val link2Marks get() = setOf(r(para.indexOf("[[Harbour"), "[[Harbour research|".length), r(para.indexOf("]] for the quay"), 2))

    @Test fun movingIntoAParagraphRevealsOnlyTheElementUnderTheCursor() {
        v.isFocusedForStyling = true
        v.setMarkdown(doc, selStart = doc.length)
        layOut()
        assertEquals(boldMarks + link1Marks + link2Marks, ranges(HiddenSpan::class.java))
        // Into the bold words: only its ** show; the links stay folded.
        v.setSelection(para.indexOf("night") + 2)
        assertEquals(boldMarks, ranges(GhostSpan::class.java))
        assertEquals(link1Marks + link2Marks, ranges(HiddenSpan::class.java))
        // Along to the aliased link: the bold folds again, the link opens.
        v.setSelection(para.indexOf("the harbour") + 4)
        assertEquals(link2Marks, ranges(GhostSpan::class.java))
        assertEquals(boldMarks + link1Marks, ranges(HiddenSpan::class.java))
        // Touching an element counts: the cursor just after `]]`.
        v.setSelection(para.indexOf("]] for her") + 2)
        assertEquals(link1Marks, ranges(GhostSpan::class.java))
        assertEquals(doc, v.text.toString())
    }

    @Test fun enteringAParagraphAtAPlainWordDoesNotRewrapIt() {
        v.isFocusedForStyling = true
        v.setMarkdown(doc, selStart = doc.length)
        layOut()
        fun breaks(): List<Int> { val l = v.layout; return (0 until l.getLineForOffset(para.length)).map { l.getLineStart(it + 1) } }
        val before = breaks()
        assertTrue("the paragraph wraps: $before", before.size >= 3)
        v.setSelection(para.indexOf("island") + 2)
        assertEquals("no syntax shown", emptySet<IntRange>(), ranges(GhostSpan::class.java))
        assertEquals("the same lines, broken at the same words", before, breaks())
        assertEquals(doc, v.text.toString())
    }

    @Test fun aSelectionSpanningTwoElementsRevealsBoth() {
        v.isFocusedForStyling = true
        v.setMarkdown(doc, selStart = doc.length)
        layOut()
        v.setSelection(para.indexOf("ferry"), para.indexOf("Character") + 3)
        assertEquals(boldMarks + link1Marks, ranges(GhostSpan::class.java))
        assertEquals(link2Marks, ranges(HiddenSpan::class.java))
        assertEquals(doc, v.text.toString())
    }

    @Test fun theBlockMarkerShowsOnTheWholeCursorLine() {
        val text = "> The **night** crossing\n\nAfter."
        v.isFocusedForStyling = true
        v.setMarkdown(text, selStart = text.length)
        v.setSelection(text.indexOf("crossing") + 2)
        // The `> ` shows anywhere on the line; the bold's ** only when the cursor is at it.
        assertEquals(setOf(0 until 2), ranges(MarkerSpan::class.java))
        assertEquals(emptySet<IntRange>(), ranges(GhostSpan::class.java))
        assertEquals(setOf(r(text.indexOf("**night"), 2), r(text.indexOf("** cross"), 2)), ranges(HiddenSpan::class.java))
    }

    @Test fun aHeadingsMarksHangInTheMarginSoItsWordsDontMove() {
        val text = "Intro.\n\n## The night crossing\n\nAfter."
        v.isFocusedForStyling = true
        v.setMarkdown(text, selStart = 0)
        layOut()
        val words = text.indexOf("The night")
        val x0 = v.layout.getPrimaryHorizontal(words)
        v.setSelection(words + 3)
        assertEquals("the words stay put", x0, v.layout.getPrimaryHorizontal(words), 0.5f)
        assertEquals(0f, x0, 0.5f)
        assertEquals(listOf("## "), v.hangingMarksForTest)
        v.setSelection(0)
        assertTrue(v.hangingMarksForTest.isEmpty())
        assertEquals(text, v.text.toString())
    }

    @Test fun aCodeBlocksFencesShowWhileTheCursorIsAnywhereInIt() {
        val text = "Before.\n\n```\nline one\nline two\n```\n\nAfter."
        v.isFocusedForStyling = true
        v.setMarkdown(text, selStart = 0)
        layOut()
        val open = text.indexOf("```"); val close = text.lastIndexOf("```")
        fun hidden(at: Int) = spansIn<HiddenSpan>(at, at + 3).isNotEmpty()
        assertTrue(hidden(open) && hidden(close))
        v.setSelection(text.indexOf("line two") + 2)
        assertTrue("both fences show with the cursor in the code", !hidden(open) && !hidden(close))
        v.setSelection(text.length)
        assertTrue(hidden(open) && hidden(close))
    }

    // ----- lists, quotes and code, as Read draws them -----

    @Test fun taskRowsStepAtOnePointThreeTimesTheLeading() {
        val text = "Intro.\n\n- [x] Cut the prologue\n- [ ] Rename Calloway\n- [ ] Check the tide tables\n\nAfter."
        v.setMarkdown(text, selStart = 0)
        layOut()
        val l = v.layout
        val tops = listOf("Cut", "Rename", "Check").map { l.getLineTop(l.getLineForOffset(text.indexOf(it))) }
        val want = theme.textSize * theme.lineHeight * 1.3f
        for (i in 1 until tops.size) assertEquals("row pitch", want, (tops[i] - tops[i - 1]).toFloat(), 2f)
        assertEquals(text, v.text.toString())
    }

    @Test fun aQuoteIsIndentedWithItsMarkHungOnItsFirstLine() {
        val text = "Before.\n\n> Every draft is a map\n> of an island.\n\nAfter."
        v.setMarkdown(text, selStart = 0)
        layOut()
        val e = v.editableText
        val q1 = text.indexOf("> Every"); val q2 = text.indexOf("> of")
        val m1 = e.getSpans(q1, q1, QuoteMarkSpan::class.java).single { e.getSpanStart(it) == q1 }
        val m2 = e.getSpans(q2, q2, QuoteMarkSpan::class.java).single { e.getSpanStart(it) == q2 }
        assertEquals("indented as Read indents it", (theme.textSize * QUOTE_INDENT_EM).toInt(), m1.getLeadingMargin(true))
        assertEquals(m1.getLeadingMargin(true), m2.getLeadingMargin(false))
        assertTrue("no bar beside it", e.getSpans(0, e.length, QuoteBarSpan::class.java).isEmpty())
        // The mark is drawn once, beside the first line: count the accent's ink in the indent.
        val bmp = android.graphics.Bitmap.createBitmap(1000, 800, android.graphics.Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        fun inkIn(line: Int): Int {
            val l = v.layout
            var n = 0
            for (y in l.getLineTop(line) + v.totalPaddingTop until l.getLineBottom(line) + v.totalPaddingTop)
                for (x in v.totalPaddingLeft until v.totalPaddingLeft + m1.getLeadingMargin(true)) if (android.graphics.Color.alpha(bmp.getPixel(x, y)) > 0) n++
            return n
        }
        val l = v.layout
        assertTrue("a mark beside the first line", inkIn(l.getLineForOffset(q1)) > 20)
        assertEquals("none beside the second", 0, inkIn(l.getLineForOffset(q2)))
    }

    @Test fun aCodeBlockHasEqualPaddingAndFoldsItsFencesOffIt() {
        for (after in listOf("\n\nAfter.", "")) {
            val text = "Before.\n\n```\ntarget: 1,000 words a day\n```$after"
            v.isFocusedForStyling = true
            v.setMarkdown(text, selStart = 0)
            layOut()
            val open = text.indexOf("```"); val close = text.lastIndexOf("```")
            val l = v.layout
            fun height(at: Int) = l.getLineForOffset(at).let { l.getLineBottom(it) - l.getLineTop(it) }
            val pad = theme.textSize * LiveStyler.CODE_PAD_EM
            assertEquals("top padding ($after)", pad, height(open).toFloat(), 1.5f)
            assertEquals("bottom padding ($after)", pad, height(close).toFloat(), 1.5f)
            assertTrue("fences folded", spansIn<HiddenSpan>(open, open + 3).isNotEmpty() && spansIn<HiddenSpan>(close, close + 3).isNotEmpty())
            // The cursor on the closing fence: both fences show (faint), the cursor being in the block.
            v.setSelection(close + 1)
            assertTrue(spansIn<HiddenSpan>(close, close + 3).isEmpty())
            assertTrue(spansIn<HiddenSpan>(open, open + 3).isEmpty())
            assertEquals(text, v.text.toString())
        }
    }

    // ----- typewriter scrolling -----

    @Test fun typewriterKeepsTheCursorLineNearItsHeightWhileTyping() {
        val long = (1..120).joinToString("\n\n") { "Paragraph $it of a long chapter, long enough to read as prose." }
        v.typewriter = true
        v.isFocusedForStyling = true
        v.setMarkdown(long, selStart = long.length / 2)
        layOut(1000, 800)
        fun lineTop(): Int = v.layout.getLineTop(v.layout.getLineForOffset(v.selectionStart)) + v.totalPaddingTop - v.scrollY
        for (word in listOf(" more", " words", "\n\nA new paragraph begins")) {
            for (c in word) v.editableText.insert(v.selectionStart, c.toString())
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
            val top = lineTop()
            // Kept at 42% of the height (a little above the middle), within a line.
            assertTrue("cursor line at $top px, wanted near ${(800 * 0.42f).toInt()}", kotlin.math.abs(top - 800 * 0.42f) <= theme.textSize * theme.lineHeight)
        }
    }

    // ----- spell check -----

    @Test fun spellCheckAndSuggestionsAreLeftOn() {
        // The checking itself is the system's (its spell checker draws the underlines and offers
        // corrections); the editor's part is to ask for it and never switch it off.
        val type = v.inputType
        assertEquals(InputType.TYPE_CLASS_TEXT, type and InputType.TYPE_MASK_CLASS)
        assertTrue("auto-correct asked for", type and InputType.TYPE_TEXT_FLAG_AUTO_CORRECT != 0)
        assertTrue("multi-line", type and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0)
        assertFalse("suggestions not refused", type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0)
        assertFalse("not a password or other no-check variation", type and InputType.TYPE_MASK_VARIATION != 0)
        assertTrue(v.isSuggestionsEnabled)
        // Live-preview restyling removes only its own spans, so the checker's survive a restyle.
        v.isFocusedForStyling = true
        v.setMarkdown("Teh ferry **left**", selStart = 0)
        val suggestion = android.text.style.SuggestionSpan(v.context, arrayOf("The"), android.text.style.SuggestionSpan.FLAG_MISSPELLED)
        v.editableText.setSpan(suggestion, 0, 3, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        v.setSelection(v.text.length)
        v.editableText.insert(v.text.length, " early")
        assertTrue(v.editableText.getSpans(0, 3, android.text.style.SuggestionSpan::class.java).contains(suggestion))
    }
}
