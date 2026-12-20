package com.daffyderp.rhylotic.feature.notes.editor

import android.graphics.Typeface
import android.text.DynamicLayout
import android.text.Layout
import android.text.SpanWatcher
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveEditableTest {
    /** Counts what the layout would be told about spans that change text size. */
    private class Counting : SpanWatcher {
        var told = 0
        val ranges = ArrayList<IntRange>()
        override fun onSpanAdded(text: Spannable, what: Any, start: Int, end: Int) { if (what is android.text.style.UpdateLayout) told++ }
        override fun onSpanRemoved(text: Spannable, what: Any, start: Int, end: Int) { if (what is android.text.style.UpdateLayout) told++ }
        override fun onSpanChanged(text: Spannable, what: Any, ostart: Int, oend: Int, nstart: Int, nend: Int) { if (what is android.text.style.UpdateLayout) { told++; ranges += nstart until nend } }
    }

    private fun styled(e: SpannableStringBuilder, paragraphs: Int) {
        for (p in 0 until paragraphs) e.append("A paragraph with **bold** words, number $p.\n")
        var i = e.indexOf("bold")
        while (i >= 0) { e.setSpan(StyleSpan(Typeface.BOLD), i, i + 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); i = e.indexOf("bold", i + 4) }
    }

    @Test fun typingDoesNotTellTheLayoutAboutEverySpanBelow() {
        val plain = SpannableStringBuilder(); styled(plain, 200)
        val live = LiveEditable(plain)
        val a = Counting(); val b = Counting()
        live.layoutWatcher = { it === b }
        plain.setSpan(a, 0, plain.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE or (100 shl Spanned.SPAN_PRIORITY_SHIFT))
        live.setSpan(b, 0, live.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE or (100 shl Spanned.SPAN_PRIORITY_SHIFT))
        plain.insert(0, "x"); live.insert(0, "x")
        // A plain builder tells the layout about all 200 spans that moved; the live text about none.
        assertEquals(200, a.told)
        assertEquals(0, b.told)
        assertEquals(plain.toString(), live.toString())
    }

    @Test fun restylingTellsTheLayoutOnceForTheStretch() {
        val live = LiveEditable(""); styled(live, 20)
        val w = Counting()
        live.layoutWatcher = { it === w }
        live.setSpan(w, 0, live.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
        val gone = live.getSpans(100, 140, StyleSpan::class.java)
        val goneEnd = gone.maxOf { live.getSpanEnd(it) }
        live.quietly {
            live.setSpan(RelativeSizeSpan(1.5f), 0, 10, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            live.setSpan(RelativeSizeSpan(1.5f), 50, 60, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            gone.forEach { live.removeSpan(it) }
        }
        // Without the live text: one notice per span (two added, the removed ones).
        assertEquals(1, w.told)
        assertEquals(listOf(0 until goneEnd), w.ranges)
    }

    @Test fun theLayoutStaysRightAfterQuietEditsAndRestyles() {
        val live = LiveEditable(""); styled(live, 60)
        val paint = TextPaint().apply { textSize = 40f }
        val layout = DynamicLayout.Builder.obtain(live, paint, 500).build()
        for (k in 0 until 20) live.insert(k * 37 % live.length, "some more words ")
        live.delete(10, 300)
        live.quietly {
            var i = live.indexOf("number")
            while (i >= 0) { live.setSpan(RelativeSizeSpan(2f), i, i + 6, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); i = live.indexOf("number", i + 6) }
        }
        val fresh = StaticLayout.Builder.obtain(live, 0, live.length, paint, 500).build()
        assertEquals(fresh.lineCount, layout.lineCount)
        for (l in 0 until fresh.lineCount) {
            assertEquals("line $l start", fresh.getLineStart(l), layout.getLineStart(l))
            assertEquals("line $l top", fresh.getLineTop(l), layout.getLineTop(l))
        }
        assertEquals(fresh.height, layout.height)
        @Suppress("UNUSED_VARIABLE") val unused: Layout = layout
    }
}
