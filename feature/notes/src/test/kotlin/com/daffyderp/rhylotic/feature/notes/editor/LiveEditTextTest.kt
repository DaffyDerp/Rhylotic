package com.daffyderp.rhylotic.feature.notes.editor

import android.graphics.Typeface
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiveEditTextTest {
    private lateinit var v: LiveEditText
    private val theme = LiveTheme(
        ink = 0xFF111111.toInt(), inkSoft = 0xFF555555.toInt(), inkFaint = 0xFF999999.toInt(), accent = 0xFF7B2C30.toInt(), onAccent = -1,
        accentWash = 0x337B2C30, highlight = 0x55FFDD00, codeWell = 0x22000000, match = 0x55FFDD00, matchCurrent = 0x99FFDD00.toInt(),
        calloutNote = 0x22000000, calloutWarning = 0x22FF0000, calloutTip = 0x2200FF00,
        textSize = 40f, lineHeight = 1.6f,
        face = { w, it, _ -> Typeface.create(Typeface.SERIF, if (w >= 600) (if (it) Typeface.BOLD_ITALIC else Typeface.BOLD) else if (it) Typeface.ITALIC else Typeface.NORMAL) },
    )

    @Before fun setUp() {
        v = LiveEditText(ApplicationProvider.getApplicationContext())
        v.theme = theme
        v.isFocusedForStyling = true
    }

    private fun layoutView() {
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1080, 2000)
    }

    /** Types like a keyboard: one character at a time at the cursor. */
    private fun type(s: String) { for (c in s) { val at = v.selectionStart; v.editableText.insert(at, c.toString()) } }

    private fun hiddenRanges(): List<IntRange> = v.editableText.let { e -> e.getSpans(0, e.length, HiddenSpan::class.java).map { e.getSpanStart(it) until e.getSpanEnd(it) }.sortedBy { it.first } }

    @Test fun syntaxHidesOffTheCursorLineOnly() {
        v.setMarkdown("Moved **the foxgloves** to the shade\n## Next", selStart = 0)
        // Cursor on line 0: its ** stay visible; line 1's "## " is hidden.
        assertEquals(listOf(37..39), hiddenRanges())
        v.setSelection(v.text.length)
        // Cursor on line 1: now line 0's ** hide and "## " shows.
        assertEquals(listOf(6..7, 21..22), hiddenRanges())
    }

    @Test fun headingsAndEmphasisAreStyled() {
        v.setMarkdown("# Title\nplain *it* **bold**", selStart = 0)
        val e = v.editableText
        assertTrue(e.getSpans(0, 7, SizeSpan::class.java).isNotEmpty())
        assertTrue(e.getSpans(15, 17, FaceSpan::class.java).isNotEmpty())
        assertTrue(e.getSpans(22, 26, FaceSpan::class.java).isNotEmpty())
    }

    @Test fun enterContinuesAndEndsLists() {
        v.setMarkdown("- one")
        type("\n")
        assertEquals("- one\n- ", v.text.toString())
        type("two\n\n")
        assertEquals("- one\n- two\n", v.text.toString())
        v.setMarkdown("1. a")
        type("\nb")
        assertEquals("1. a\n2. b", v.text.toString())
    }

    @Test fun smartTypographyAndBackspaceToTakeItBack() {
        v.setMarkdown("")
        type("\"Wait--what...\" it's")
        assertEquals("\u201CWait\u2014what\u2026\u201D it\u2019s", v.text.toString())
        v.setMarkdown("a ")
        type("\"")
        assertEquals("a \u201C", v.text.toString())
        v.editableText.delete(2, 3) // backspace
        assertEquals("a \"", v.text.toString())
    }

    @Test fun nothingIsSmartenedInCode() {
        v.setMarkdown("```\n")
        type("x = \"a\" -- b")
        assertEquals("```\nx = \"a\" -- b", v.text.toString())
        v.setMarkdown("run `")
        type("\"q\"")
        assertEquals("run `\"q\"", v.text.toString())
    }

    @Test fun undoAndRedo() {
        v.setMarkdown("")
        v.smartTypography = false
        type("Hello world")
        assertTrue(v.undo())
        assertEquals("Hello ", v.text.toString())
        assertTrue(v.undo())
        assertEquals("", v.text.toString())
        assertFalse(v.undo())
        assertTrue(v.redo())
        assertEquals("Hello ", v.text.toString())
    }

    @Test fun outsideChangesAreOneUndoStep() {
        v.setMarkdown("Some text here")
        v.replaceWith("Some **text** here", 7)
        assertEquals("Some **text** here", v.text.toString())
        v.undo()
        assertEquals("Some text here", v.text.toString())
    }

    @Test fun wrapSelectionTogglesBold() {
        v.setMarkdown("make this bold")
        v.setSelection(10, 14)
        v.wrapSelection("**")
        assertEquals("make this **bold**", v.text.toString())
        v.wrapSelection("**")
        assertEquals("make this bold", v.text.toString())
    }

    @Test fun tappingACheckboxTogglesTheTask() {
        v.setMarkdown("intro\n- [ ] Turn the compost", selStart = 0)
        layoutView()
        val l = v.layout
        val line = l.getLineForOffset(8)
        val x = l.getPrimaryHorizontal(6) + v.totalPaddingLeft + 10f
        val y = (l.getLineTop(line) + l.getLineBottom(line)) / 2f + v.totalPaddingTop
        val t = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0))
        v.dispatchTouchEvent(MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, y, 0))
        assertEquals("intro\n- [x] Turn the compost", v.text.toString())
    }

    @Test fun focusModeFadesOtherParagraphs() {
        v.setMarkdown("First paragraph.\n\nSecond one.\n\nThird.", selStart = 20)
        v.focusMode = true
        val e = v.editableText
        val fades = e.getSpans(0, e.length, FadeSpan::class.java).map { e.getSpanStart(it) until e.getSpanEnd(it) }.sortedBy { it.first }
        assertEquals(2, fades.size)
        assertEquals(0, fades[0].first)
        assertTrue(fades[1].last == e.length - 1)
        assertTrue("the current paragraph is not faded", fades.none { 20 in it })
    }

    @Test fun aHundredThousandWordNoteStaysResponsive() {
        val para = "The **foxgloves** went to the shade by the wall; see [[Seed list]] and *last frost* #garden."
        val text = (0 until 7_000).joinToString("\n") { "$para Line $it." } // ~ 110,000 words
        val t0 = System.nanoTime()
        v.setMarkdown(text, selStart = text.length / 2)
        val open = (System.nanoTime() - t0) / 1e6
        // Typing in the middle: each keystroke restyles only its own line.
        val times = (0 until 20).map {
            val s = System.nanoTime(); v.editableText.insert(v.selectionStart, "x"); (System.nanoTime() - s) / 1e6
        }.sorted()
        val median = times[times.size / 2]
        println("100k words: open $open ms, keystroke median $median ms, worst ${times.last()} ms")
        assertTrue("opening took $open ms", open < 20_000)
        assertTrue("a keystroke took $median ms (median)", median < 120)
    }
}
