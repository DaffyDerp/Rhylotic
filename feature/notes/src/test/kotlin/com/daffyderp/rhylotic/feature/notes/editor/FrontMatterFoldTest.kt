package com.daffyderp.rhylotic.feature.notes.editor

import android.graphics.Typeface
import android.os.Looper
import android.view.KeyEvent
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

/**
 * The note's leading front matter (status, icon, goal…) is its settings, not prose: off the cursor
 * Write folds it to one quiet line, "Properties · N", the rest of the block taking no height; the
 * cursor coming into it (a tap on that line) opens it raw; typing at the start of the words never
 * reaches into it; and the text, its offsets and a long note's window are the note's throughout.
 * Text is measured, so this runs with native graphics.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1000dp-h800dp-mdpi")
class FrontMatterFoldTest {
    private lateinit var v: LiveEditText
    private val theme = LiveTheme(
        ink = 0xFF111111.toInt(), inkSoft = 0xFF555555.toInt(), inkFaint = 0xFF999999.toInt(), accent = 0xFF7B2C30.toInt(), onAccent = -1,
        accentWash = 0x337B2C30, highlight = 0x55FFDD00, codeWell = 0x22000000, match = 0x55FFDD00, matchCurrent = 0x99FFDD00.toInt(),
        calloutNote = 0x22000000, calloutWarning = 0x22FF0000, calloutTip = 0x2200FF00,
        textSize = 32f, lineHeight = 1.6f,
        face = { w, it, _ -> Typeface.create(Typeface.SERIF, if (w >= 600) (if (it) Typeface.BOLD_ITALIC else Typeface.BOLD) else if (it) Typeface.ITALIC else Typeface.NORMAL) },
    )
    private val front = "---\nstatus: Draft\nicon: book\ncolor: sage\ngoal: 3000\n---\n"
    private val body = front + "Mara takes the night ferry.\n\nThe gulls follow the wake."

    @Before fun setUp() {
        v = LiveEditText(ApplicationProvider.getApplicationContext())
        v.theme = theme
        v.isFocusedForStyling = true
    }

    private fun layOut(w: Int = 1000, h: Int = 800) {
        v.layoutParams = android.view.ViewGroup.LayoutParams(w, h)
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun height(line: Int): Int = v.layout.let { it.getLineBottom(line) - it.getLineTop(line) }
    private fun lineOf(words: String): Int = v.layout.getLineForOffset(v.text.indexOf(words))
    private fun summary(): List<FrontMatterSpan> = v.editableText.let { e -> e.getSpans(0, e.length, FrontMatterSpan::class.java).toList() }
    /** Whether [words] are drawn: neither hidden (zero width) nor on a line of no height. */
    private fun shown(words: String): Boolean {
        val e = v.editableText
        val at = e.indexOf(words)
        val hidden = e.getSpans(at, at + words.length, HiddenSpan::class.java).any { e.getSpanStart(it) <= at && e.getSpanEnd(it) >= at + words.length }
        return !hidden && height(lineOf(words)) > 0
    }

    @Test fun whenTheHeaderShowsEveryPropertyTheFoldedBlockTakesNoLine() {
        // The editor's header shows the status, the mark and the goal as chips.
        v.frontKeysShown = setOf("status", "icon", "color", "goal", "remind", "remind-repeat")
        v.setMarkdown(body, selStart = body.indexOf("Mara"))
        layOut()
        assertEquals("the text is the note's", body, v.text.toString())
        assertTrue(summary().isEmpty())
        assertEquals("no line before the words", 0, v.layout.getLineTop(lineOf("Mara")))
        for (words in listOf("status:", "icon:", "color:", "goal:")) assertFalse("$words isn't shown", shown(words))
        // The caret coming in still opens it raw.
        v.setSelection(1)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(shown("status: Draft"))
        // A property the header doesn't show brings the quiet line back, so nothing is out of sight.
        v.setSelection(v.text.indexOf("Mara"))
        v.frontKeysShown = setOf("status", "icon", "color")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf("Properties \u00B7 4"), summary().map { it.label })
        assertTrue(v.layout.getLineTop(lineOf("Mara")) > 0)
    }

    @Test fun offTheCursorItIsOneQuietLineAndNoStatusTextShows() {
        v.setMarkdown(body, selStart = body.indexOf("Mara"))
        layOut()
        assertEquals("the text is the note's", body, v.text.toString())
        assertEquals(0..5, v.frontMatterForTest)
        assertTrue(v.frontFoldedForTest)
        assertEquals(listOf("Properties \u00B7 4"), summary().map { it.label })
        for (words in listOf("status:", "icon:", "color:", "goal:")) assertFalse("$words isn't shown", shown(words))
        // The block takes one line: the first words sit right under the summary.
        val l = v.layout
        val summaryBottom = l.getLineBottom(0)
        assertTrue("the summary has a line's height", summaryBottom > 0)
        assertEquals("the words follow the summary line", summaryBottom, l.getLineTop(lineOf("Mara")))
        assertTrue(shown("Mara takes"))
    }

    @Test fun theCursorComingInOpensItRawAndLeavingFoldsItAgain() {
        v.setMarkdown(body, selStart = body.indexOf("Mara"))
        layOut()
        // A tap on the summary line puts the caret in its `---`.
        v.setSelection(1)
        assertFalse(v.frontFoldedForTest)
        assertTrue(summary().isEmpty())
        for (words in listOf("status: Draft", "icon: book", "goal: 3000")) assertTrue("$words shows", shown(words))
        assertEquals(body, v.text.toString())
        // Arrowed down into the words: folded again.
        v.setSelection(body.indexOf("The gulls"))
        assertTrue(v.frontFoldedForTest)
        assertFalse(shown("status:"))
        // Arrowing up from the first line reaches the closing `---`, which opens it.
        v.setSelection(front.length - 2)
        assertFalse(v.frontFoldedForTest)
        assertTrue(shown("status: Draft"))
    }

    @Test fun backspaceAtTheStartOfTheWordsNeverReachesIntoIt() {
        v.setMarkdown(body, selStart = front.length)
        layOut()
        assertTrue(v.frontFoldedForTest)
        v.requestFocus()
        v.onKeyDown(KeyEvent.KEYCODE_DEL, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("the closing --- keeps its own line", body, v.textString())
        assertEquals(front.length, v.selectionStart)
        // Through the text itself, as a soft keyboard deletes.
        v.editableText.delete(front.length - 1, front.length)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(body, v.textString())
        // Typing at the start of the words goes into the words.
        v.editableText.insert(v.selectionStart, "S")
        assertEquals(front + "SMara takes the night ferry.\n\nThe gulls follow the wake.", v.textString())
    }

    @Test fun editsFromOutsideChangeItWhileFoldedAndTheCountFollows() {
        v.setMarkdown(body, selStart = body.indexOf("Mara"))
        layOut()
        // A slip (the word goal, a reminder) rewrites the front matter with the caret in the words.
        val next = front.replace("goal: 3000\n", "goal: 3000\nremind: 2026-12-21 09:00\n") + body.removePrefix(front)
        v.replaceWith(next, next.indexOf("Mara"))
        assertEquals(next, v.textString())
        assertTrue(v.frontFoldedForTest)
        assertEquals(listOf("Properties \u00B7 5"), summary().map { it.label })
        assertFalse(shown("remind:"))
    }

    @Test fun proseBetweenTwoRulesIsNotFolded() {
        val prose = "---\nThe crossing was rough, and nobody spoke.\n---\nAfter."
        v.setMarkdown(prose, selStart = prose.length)
        layOut()
        assertTrue(v.frontMatterForTest.isEmpty())
        assertTrue(shown("The crossing was rough"))
    }

    @Test fun aLongNoteWindowedFromItsStartFoldsItToo() {
        val para = "The gulls follow the wake for a mile and then turn back, and she watches the harbour lights go out one by one.\n\n"
        val long = body + "\n\n" + para.repeat(NoteWindow.WINDOWED_ABOVE / para.length + 40)
        v.setMarkdown(long, selStart = front.length)
        layOut()
        assertTrue("the note is held a window at a time", v.windowForTest.last < long.length - 1)
        assertEquals(0..5, v.frontMatterForTest)
        assertTrue(v.frontFoldedForTest)
        assertFalse(shown("status:"))
        // Offsets reported are the note's own.
        v.setDocSelection(front.length + 4)
        assertEquals(front.length + 4, v.docSelectionStart)
    }
}
