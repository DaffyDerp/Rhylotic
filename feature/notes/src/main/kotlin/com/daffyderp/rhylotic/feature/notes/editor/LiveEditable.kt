package com.daffyderp.rhylotic.feature.notes.editor

import android.text.Editable
import android.text.SpanWatcher
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.TextPaint
import android.text.style.MetricAffectingSpan
import android.text.style.UpdateLayout

/**
 * The writing view's text: a [SpannableStringBuilder] that spares the text layout work it would
 * redo for nothing.
 *
 * The platform's layout re-lays out a paragraph for every span that affects text size which is
 * added, removed or moved. Typing one character moves every such span after the cursor, so each
 * keystroke re-laid out every styled paragraph below it (in a styled manuscript, over a second a
 * key on a slow phone), and putting text in at the top of the window moved them all. Those
 * paragraphs haven't changed: the text change itself re-lays out the paragraphs it touched, with
 * their spans already in place. So while text is replaced, the layout isn't told about spans
 * moving, coming or going with the text; and while a line is restyled ([quietly]), it is told once,
 * for the whole stretch restyled, instead of once per span.
 *
 * Everything else that watches the text (the view itself, selection, spell check) hears every
 * change as before.
 */
internal class LiveEditable(source: CharSequence) : SpannableStringBuilder(source) {
    private var replacing = 0
    private var batching = 0
    private var dirtyStart = Int.MAX_VALUE
    private var dirtyEnd = -1
    private val wrapped = HashMap<SpanWatcher, SpanWatcher>(2)

    override fun replace(st: Int, en: Int, source: CharSequence, start: Int, end: Int): SpannableStringBuilder {
        replacing++
        try { return super.replace(st, en, source, start, end) } finally { replacing-- }
    }

    /**
     * Runs [change] (span changes only, no text changes) and then lets the layout re-lay out the
     * stretch it touched once.
     */
    inline fun <T> quietly(change: () -> T): T {
        begin()
        try { return change() } finally { end() }
    }

    @PublishedApi internal fun begin() { batching++ }

    @PublishedApi internal fun end() {
        if (--batching > 0 || dirtyEnd < 0) return
        val a = dirtyStart.coerceIn(0, length); val b = dirtyEnd.coerceIn(a, length)
        dirtyStart = Int.MAX_VALUE; dirtyEnd = -1
        for (w in super.getSpans(0, length, SpanWatcher::class.java)) if (isLayoutWatcher(w)) w.onSpanChanged(this, Reflow, a, b, a, b)
    }

    override fun <T : Any?> getSpans(queryStart: Int, queryEnd: Int, kind: Class<T>?): Array<T> {
        val spans = super.getSpans(queryStart, queryEnd, kind)
        if ((replacing == 0 && batching == 0) || kind != SpanWatcher::class.java || spans.isEmpty()) return spans
        for (i in spans.indices) {
            val w = spans[i] as? SpanWatcher ?: continue
            if (isLayoutWatcher(w)) {
                @Suppress("UNCHECKED_CAST")
                spans[i] = wrapped.getOrPut(w) { Quiet(w) } as T
            }
        }
        return spans
    }

    private fun isLayoutWatcher(w: Any): Boolean = layoutWatcher(w)

    /** Which watchers are the layout's (the platform's DynamicLayout); tests stand in their own. */
    @androidx.annotation.VisibleForTesting
    internal var layoutWatcher: (Any) -> Boolean = { it.javaClass.name.startsWith("android.text.DynamicLayout") }

    private fun dirty(start: Int, end: Int) {
        if (start < dirtyStart) dirtyStart = start
        if (end > dirtyEnd) dirtyEnd = end
    }

    /** Passes everything on to the layout but the span changes it doesn't need (see the class). */
    private inner class Quiet(private val inner: SpanWatcher) : SpanWatcher {
        private fun quiet(what: Any): Boolean = what is UpdateLayout && (replacing > 0 || batching > 0)
        override fun onSpanAdded(text: Spannable, what: Any, start: Int, end: Int) {
            if (!quiet(what)) inner.onSpanAdded(text, what, start, end)
            else if (replacing == 0) dirty(start, end)
        }
        override fun onSpanRemoved(text: Spannable, what: Any, start: Int, end: Int) {
            if (!quiet(what)) inner.onSpanRemoved(text, what, start, end)
            else if (replacing == 0) dirty(start, end)
        }
        override fun onSpanChanged(text: Spannable, what: Any, ostart: Int, oend: Int, nstart: Int, nend: Int) {
            if (!quiet(what)) inner.onSpanChanged(text, what, ostart, oend, nstart, nend)
            else if (replacing == 0) { dirty(ostart, oend); dirty(nstart, nend) }
        }
    }

    /** Stands for "the spans here changed" when the layout is told once for a restyled stretch. */
    private object Reflow : MetricAffectingSpan() {
        override fun updateMeasureState(textPaint: TextPaint) {}
        override fun updateDrawState(tp: TextPaint) {}
    }

    object Factory : Editable.Factory() {
        override fun newEditable(source: CharSequence): Editable = LiveEditable(source)
    }
}
