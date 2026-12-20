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

    @Test fun theOpeningHeadingThatRepeatsTheTitleFoldsOffTheCursorLine() {
        val body = "# The crossing\nMara takes the night ferry."
        v.title = "The crossing"
        v.isFocusedForStyling = true
        v.setMarkdown(body, selStart = body.length)
        // Off the cursor line: folded (small, soft, the echo marker), and the text untouched.
        assertEquals(body, v.text.toString())
        assertEquals(0, v.titleEchoLineForTest)
        assertEquals(1, spansIn<TitleEchoSpan>(0, 14).size)
        assertTrue(spansIn<SizeSpan>(0, 14).any { it.sizeChange == LiveStyler.ECHO_SCALE })
        assertTrue(spansIn<InkSpan>(0, 14).any { it.foregroundColor == theme.inkSoft })
        // No tag drawn after it ("same as title" was chrome on the writing surface): nothing on
        // the line draws anything but its own characters.
        assertTrue("nothing drawn in place of its text", spansIn<android.text.style.ReplacementSpan>(0, 14).isEmpty())
        // The `# ` is a faint mark, not hidden: nothing of the heading is taken away.
        assertTrue(spansIn<HiddenSpan>(0, 14).isEmpty())

        // On the cursor line it is an ordinary heading again, its `# ` faint for editing.
        v.setSelection(5)
        assertTrue(spansIn<TitleEchoSpan>(0, 14).isEmpty())
        assertTrue(spansIn<android.text.style.ReplacementSpan>(0, 14).isEmpty())
        assertTrue(spansIn<SizeSpan>(0, 14).any { it.sizeChange == theme.headingScale[0] })
        assertEquals(body, v.text.toString())

        // And off it again.
        v.setSelection(body.length)
        assertEquals(1, spansIn<TitleEchoSpan>(0, 14).size)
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

        // Columns line up: each cell starts at the same x on every row (Words is figures: right-aligned, so its ends line up).
        val l = v.layout
        fun x(at: Int) = l.getPrimaryHorizontal(at)
        val sceneX = listOf("Scene" to 0, "The quay" to 2, "The crossing" to 3).map { (w, k) -> x(table.indexOf(w, rowStart(k))) }
        assertTrue("first column aligned: $sceneX", sceneX.max() - sceneX.min() <= 1.5f)
        val statusX = listOf("Status" to 0, "Revised" to 2, "Draft" to 3).map { (w, k) -> x(table.indexOf(w, rowStart(k))) }
        assertTrue("Status column aligned: $statusX", statusX.max() - statusX.min() <= 1.5f)
        val wordsEnd = listOf("2,400" to 2, "3,100" to 3).map { (w, k) -> x(table.indexOf(w, rowStart(k)) + w.length) }
        assertTrue("figures end together: $wordsEnd", wordsEnd.max() - wordsEnd.min() <= 1.5f)

        // The cursor on row 2: that row shows its Markdown (no gaps), the others stay a grid.
        v.setSelection(rowStart(2) + 3)
        assertTrue(spansIn<CellGapSpan>(rowStart(2), rowEnd(2)).isEmpty())
        assertTrue(spansIn<HiddenSpan>(rowStart(2), rowEnd(2)).isEmpty())
        for (k in listOf(0, 3)) assertEquals(4, spansIn<CellGapSpan>(rowStart(k), rowEnd(k)).size)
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
        // Four columns that fit with gaps of 0.6x the text size but not 1.4x.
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
