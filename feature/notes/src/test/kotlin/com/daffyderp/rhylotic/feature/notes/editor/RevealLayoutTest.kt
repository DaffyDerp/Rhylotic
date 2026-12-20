package com.daffyderp.rhylotic.feature.notes.editor

import android.app.Activity
import android.graphics.Typeface
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Revealing an element's Markdown never changes the layout: the marks of the bold, link or code
 * span the cursor enters take no room (they are drawn raised over the words' edges), so every line
 * keeps its breaks, its words their x and the paragraph its height. The caret still goes on either
 * side of a mark, by tap and by arrow key, and deleting a revealed mark undoes the element.
 * Text is measured, so this runs with native graphics.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1000dp-h800dp-mdpi")
class RevealLayoutTest {
    private lateinit var v: LiveEditText
    private lateinit var host: FrameLayout
    private val theme = LiveTheme(
        ink = 0xFF111111.toInt(), inkSoft = 0xFF555555.toInt(), inkFaint = 0xFF999999.toInt(), accent = 0xFF7B2C30.toInt(), onAccent = -1,
        accentWash = 0x337B2C30, highlight = 0x55FFDD00, codeWell = 0x22000000, match = 0x55FFDD00, matchCurrent = 0x99FFDD00.toInt(),
        calloutNote = 0x22000000, calloutWarning = 0x22FF0000, calloutTip = 0x2200FF00,
        textSize = 32f, lineHeight = 1.6f,
        face = { w, it, _ -> Typeface.create(Typeface.SERIF, if (w >= 600) (if (it) Typeface.BOLD_ITALIC else Typeface.BOLD) else if (it) Typeface.ITALIC else Typeface.NORMAL) },
    )

    @Before fun setUp() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        host = FrameLayout(activity)
        activity.setContentView(host)
        v = LiveEditText(activity)
        v.theme = theme
        host.addView(v, FrameLayout.LayoutParams(1000, 800))
    }

    private fun layOut(w: Int = 1000, h: Int = 800) {
        v.layoutParams = FrameLayout.LayoutParams(w, h)
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Where each of the paragraph's lines starts, how tall it is, and the x of every character in it. */
    private data class Shape(val breaks: List<Int>, val height: Int, val xs: List<Float>)

    private fun shape(paraEnd: Int): Shape {
        val l = v.layout
        val last = l.getLineForOffset(paraEnd)
        return Shape((0..last).map { l.getLineStart(it) }, l.getLineBottom(last) - l.getLineTop(0), (0..paraEnd).map { l.getPrimaryHorizontal(it) })
    }

    /**
     * A long paragraph with [element] in its first line, and the view narrowed until the word after
     * it ends that line with only [slack] px to spare: anything the reveal added to the line's width
     * would push that word down.
     */
    private fun tightParagraph(element: String, slack: Int = 4): String {
        val para = "Mara takes the $element across to the island before the light goes, and the crossing is rough all the way over. " +
            "The gulls follow the wake for a mile and then turn back, and she watches the harbour lights go out one by one."
        val doc = "$para\n\nThe next paragraph."
        v.isFocusedForStyling = true
        v.setMarkdown(doc, selStart = doc.length)
        layOut()
        val across = para.indexOf(" across") + " across".length
        assertEquals("the element and the word after it start the paragraph", 0, v.layout.getLineForOffset(across))
        val w = (v.layout.getPrimaryHorizontal(across) + v.totalPaddingLeft + v.totalPaddingRight).toInt() + slack
        layOut(w)
        assertEquals("'across' ends the first line", v.layout.getLineForOffset(across - 1), 0)
        assertTrue("and the next word wraps", v.layout.getLineForOffset(across + 2) == 1)
        return doc
    }

    private fun assertRevealKeepsLayout(element: String, cursorIn: String) {
        val doc = tightParagraph(element)
        val paraEnd = doc.indexOf("\n\n")
        val before = shape(paraEnd)
        assertTrue("the paragraph wraps: ${before.breaks}", before.breaks.size >= 3)
        v.setSelection(doc.indexOf(cursorIn) + 1)
        val e = v.editableText
        assertTrue("$element: its marks are revealed", e.getSpans(0, paraEnd, GhostSpan::class.java).isNotEmpty())
        assertTrue("$element: and drawn", v.ghostMarksForTest.isNotEmpty())
        val after = shape(paraEnd)
        assertEquals("$element: every line breaks at the same word", before.breaks, after.breaks)
        assertEquals("$element: the paragraph is as tall", before.height, after.height)
        for (i in before.xs.indices) assertEquals("$element: character $i ('${doc.getOrNull(i)}') stays put", before.xs[i], after.xs[i], 0.01f)
        assertEquals(doc, v.text.toString())
    }

    @Test fun enteringABoldRunKeepsEveryLineBreakAndTheParagraphsHeight() = assertRevealKeepsLayout("**night ferry**", "ferry")

    @Test fun enteringALinkKeepsEveryLineBreakAndTheParagraphsHeight() = assertRevealKeepsLayout("[night ferry](https://example.com/ferries/night)", "ferry")

    @Test fun enteringACodeSpanKeepsEveryLineBreakAndTheParagraphsHeight() = assertRevealKeepsLayout("`night_ferry`", "ferry")

    @Test fun enteringEmphasisHighlightStrikeAndAFootnoteKeepsTheLayout() {
        for ((el, at) in listOf("*night ferry*" to "ferry", "==night ferry==" to "ferry", "~~night ferry~~" to "ferry", "ferry[^1]" to "[^1")) {
            setUp()
            assertRevealKeepsLayout(el, at)
        }
    }

    // ----- the marks drawn, and the caret among them -----

    private val text = "Mara takes the **night ferry** across.\n\nAfter."
    private val a = text.indexOf("**night")
    private val b = a + 2
    private val c = text.indexOf("** across")
    private val d = c + 2

    private fun show() {
        v.isFocusedForStyling = true
        v.setMarkdown(text, selStart = text.length)
        layOut()
    }

    private fun run(at: Int) = v.ghostMarksForTest.single { at in it.start..it.end }

    @Test fun theMarksAreDrawnRaisedOverTheWordsEdgesAndFollowTheCaret() {
        show()
        v.setSelection(text.indexOf("ferry"))
        val l = v.layout
        val open = run(a); val close = run(c)
        // Away from the marks, each sits over its own edge of the bold words: `**` from their start, `**` up to their end.
        assertEquals("" to "**", open.left to open.right)
        assertEquals("**" to "", close.left to close.right)
        assertEquals(l.getPrimaryHorizontal(b) + v.totalPaddingLeft, open.x, 0.01f)
        val baseline = l.getLineBaseline(0) + v.totalPaddingTop
        assertTrue("raised above the line's capitals: ${open.baseline} vs $baseline", open.baseline < baseline - theme.textSize * 0.6f)
        assertTrue("small", open.textSize < theme.textSize)
        // With the caret at a mark, the characters before the caret are drawn left of it and the rest right of it.
        v.setSelection(a); assertEquals("" to "**", run(a).left to run(a).right)
        v.setSelection(a + 1); assertEquals("*" to "*", run(a).left to run(a).right)
        v.setSelection(b); assertEquals("**" to "", run(a).left to run(a).right)
        v.setSelection(c); assertEquals("" to "**", run(c).left to run(c).right)
        v.setSelection(d); assertEquals("**" to "", run(c).left to run(c).right)
        // Off the element nothing is drawn.
        v.setSelection(text.indexOf("across") + 3)
        assertTrue(v.ghostMarksForTest.isEmpty())
    }

    @Test fun aLinksUrlIsDrawnShortUntilTheCaretIsInItAndNeverOffThePage() {
        val link = "She read [the tide tables](https://example.com/tides/march/and/more/of/the/same/long/address) twice.\n\nAfter."
        v.isFocusedForStyling = true
        v.setMarkdown(link, selStart = link.length)
        layOut(600)
        val open = link.indexOf("[the"); val close = link.indexOf("](https")
        v.setSelection(link.indexOf("tide"))
        assertEquals("away from the url: `[` and `](…)`", listOf("" to "[", "](\u2026)" to ""), v.ghostMarksForTest.map { it.left to it.right })
        // The caret in the url: it is drawn whole either side of the caret, cut only at the page's edge; the `[` it runs over waits.
        val at = link.indexOf("/march")
        v.setSelection(at)
        val runs = v.ghostMarksForTest
        assertEquals("only the url's run is drawn", listOf(close), runs.map { it.start })
        val r = runs.single()
        assertTrue("the text before the caret, left of it: ${r.left}", r.left.endsWith("example.com/tides") && link.substring(close, at).endsWith(r.left.removePrefix("\u2026")))
        assertTrue("the rest right of it, cut at the edge: ${r.right}", r.right.startsWith("/march") && r.right.endsWith("\u2026"))
        val p = android.text.TextPaint().apply { textSize = r.textSize; typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD) }
        assertTrue("never past the view's right edge", r.rightX + p.measureText(r.right) <= v.width + 1f)
        assertTrue(open >= 0)
    }

    private fun key(code: Int) {
        val now = SystemClock.uptimeMillis()
        v.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
        v.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0))
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun arrowKeysStepThroughTheMarksOneCharacterAtATime() {
        show()
        v.requestFocus()
        v.setSelection(a - 1)
        val right = ArrayList<Int>()
        repeat(4) { key(KeyEvent.KEYCODE_DPAD_RIGHT); right += v.selectionStart }
        assertEquals("into the bold: before `**`, between its stars, before the word, into it", listOf(a, a + 1, b, b + 1), right)
        val left = ArrayList<Int>()
        repeat(4) { key(KeyEvent.KEYCODE_DPAD_LEFT); left += v.selectionStart }
        assertEquals(listOf(b, a + 1, a, a - 1), left)
        v.setSelection(c - 1)
        val out = ArrayList<Int>()
        repeat(4) { key(KeyEvent.KEYCODE_DPAD_RIGHT); out += v.selectionStart }
        assertEquals("out of it: after the word, between the stars, after `**`, past the space", listOf(c, c + 1, d, d + 1), out)
        assertEquals(text, v.text.toString())
    }

    @Test fun shiftArrowSelectsAMarkCharacterByCharacter() {
        show()
        v.requestFocus()
        v.setSelection(b)
        val now = SystemClock.uptimeMillis()
        val shift = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
        v.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT, 0, shift))
        repeat(2) {
            v.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, 0, shift))
            v.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_LEFT, 0, shift))
        }
        v.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT, 0, 0))
        assertEquals("the opening `**` selected", a to b, minOf(v.selectionStart, v.selectionEnd) to maxOf(v.selectionStart, v.selectionEnd))
    }

    private fun tap(x: Float, y: Float) {
        val down = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0))
        v.dispatchTouchEvent(MotionEvent.obtain(down, down + 50, MotionEvent.ACTION_UP, x, y, 0))
        shadowOf(Looper.getMainLooper()).idle()
        // Wait out the double-tap window, so the next tap is a tap of its own.
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(600))
    }

    @Test fun aTapEitherSideOfTheMarksPutsTheCaretOnThatSide() {
        show()
        v.requestFocus()
        v.setSelection(text.length)
        val l = v.layout
        val y = (l.getLineTop(0) + l.getLineBottom(0)) / 2f + v.totalPaddingTop
        val x0 = l.getPrimaryHorizontal(b) + v.totalPaddingLeft
        val x1 = l.getPrimaryHorizontal(c) + v.totalPaddingLeft
        // Just right of the bold's start: with the word, after the `**`; just left of it: before them.
        tap(x0 + 3f, y); assertEquals("a tap on the word's first letter goes after `**`", b, v.selectionStart)
        tap(x0 - 3f, y); assertEquals("a tap just before it goes before `**`", a, v.selectionStart)
        tap(x1 - 3f, y); assertEquals("a tap on the last letter goes before the closing `**`", c, v.selectionStart)
        tap(x1 + 3f, y); assertEquals("a tap just after goes after it", d, v.selectionStart)
        for (dx in listOf(0.5f, 1f, 2f)) {
            tap(x0 + dx, y); assertEquals("+$dx", b, v.selectionStart)
            tap(x0 - dx, y); assertEquals("-$dx", a, v.selectionStart)
            tap(x1 - dx, y); assertEquals("-$dx", c, v.selectionStart)
            tap(x1 + dx, y); assertEquals("+$dx", d, v.selectionStart)
        }
        // Taps never move the words.
        assertEquals(x0, l.getPrimaryHorizontal(b) + v.totalPaddingLeft, 0.01f)
        assertEquals(text, v.text.toString())
    }

    @Test fun aTapBetweenTwoElementsGoesWithTheWordTapped() {
        val two = "Mara took the **night**==ferry== across.\n\nAfter."
        v.isFocusedForStyling = true
        v.setMarkdown(two, selStart = two.length)
        layOut()
        v.requestFocus()
        val l = v.layout
        val y = (l.getLineTop(0) + l.getLineBottom(0)) / 2f + v.totalPaddingTop
        val mid = two.indexOf("**==")
        val x = l.getPrimaryHorizontal(mid) + v.totalPaddingLeft
        for (dx in listOf(1f, 4f)) {
            tap(x - dx, y); assertEquals("on 'night': inside the bold", mid, v.selectionStart)
            tap(x + dx, y); assertEquals("on 'ferry': inside the highlight", mid + 4, v.selectionStart)
        }
        assertEquals(two, v.text.toString())
    }

    @Test fun deletingARevealedMarkUndoesTheBold() {
        show()
        v.requestFocus()
        v.setSelection(b)
        key(KeyEvent.KEYCODE_DEL)
        key(KeyEvent.KEYCODE_DEL)
        val now = v.text.toString()
        assertEquals(text.removeRange(a, b), now)
        val n = now.indexOf("night")
        assertTrue("the words are no longer bold", v.editableText.getSpans(n, n + 5, FaceSpan::class.java).isEmpty())
        assertTrue("and nothing is folded or drawn for the stray `**`", v.editableText.getSpans(0, now.length, GhostSpan::class.java).isEmpty() && v.ghostMarksForTest.isEmpty())
    }

    @Test fun backspaceTakesALinksUrlOneCharacterAtATime() {
        val link = "See [the quay](https://example.com/quay) at dawn.\n\nAfter."
        v.isFocusedForStyling = true
        v.setMarkdown(link, selStart = link.length)
        layOut()
        v.requestFocus()
        val close = link.indexOf(")") + 1
        v.setSelection(close)
        assertTrue("the link's marks are revealed", v.ghostMarksForTest.isNotEmpty())
        key(KeyEvent.KEYCODE_DEL)
        assertEquals("only the `)` goes", link.removeRange(close - 1, close), v.text.toString())
        v.setSelection(link.indexOf("(https") + 1)
        key(KeyEvent.KEYCODE_FORWARD_DEL)
        assertEquals(link.removeRange(close - 1, close).removeRange(link.indexOf("(https") + 1, link.indexOf("(https") + 2), v.text.toString())
    }
}
