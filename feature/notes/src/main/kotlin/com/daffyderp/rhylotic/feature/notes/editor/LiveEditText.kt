package com.daffyderp.rhylotic.feature.notes.editor

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.Spannable
import android.text.Spanned
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import com.daffyderp.rhylotic.core.model.LiveMarkdown
import com.daffyderp.rhylotic.core.model.LiveMarkdown.Kind

/**
 * The writing surface: a native text view with live-preview Markdown.
 *
 * Markdown renders as you type (headings, emphasis, links, lists, tasks, quotes, code) and its
 * punctuation shows only on the line being edited. It is a platform EditText underneath, so the
 * system's selection handles, cursor movement, spell check and suggestions, hardware keyboards
 * and accessibility all behave natively, and the text layout is incremental: typing restyles only
 * the lines that changed, which keeps 100,000-word notes responsive.
 */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
class LiveEditText(context: Context) : EditText(context) {

    /** Called after every change with the text and selection. */
    var onChange: ((text: String, selStart: Int, selEnd: Int) -> Unit)? = null
    /** Called when a link off the cursor line is tapped: the wiki-link target or URL. */
    var onLinkTap: ((target: String, wiki: Boolean) -> Unit)? = null
    /** Keyboard shortcuts this view doesn't handle itself (Ctrl+P, Ctrl+N…); return true if consumed. */
    var onShortcut: ((keyCode: Int, shift: Boolean) -> Boolean)? = null
    /** Undo history; replace it to restore a saved one for this note. */
    var history = UndoHistory()

    var theme: LiveTheme? = null
        set(value) { field = value; if (value != null) { applyTheme(value); restyleAll() } }

    /** Focus mode: everything but the paragraph being written fades back. */
    var focusMode = false
        set(value) { if (field != value) { field = value; updateFocus() } }

    /** Typewriter scrolling: the line being written stays a little above the middle. */
    var typewriter = false
        set(value) { field = value; if (value) keepCursorCentred(animate = true) }

    /** Smart quotes, dashes and the ellipsis as you type. */
    var smartTypography = true

    private val parsed = LiveMarkdown.Incremental()
    private var cursorLines = IntRange.EMPTY
    private var internal = 0
    private var applyingHistory = false
    private var removedBefore = ""
    private var selBefore = 0
    private var pending: (() -> Unit)? = null
    /** The last smart replacement, so a backspace right after it can take it back. */
    private var lastSmart: Pair<Int, String>? = null
    private var matches: List<IntRange> = emptyList()
    private var currentMatch = -1
    private var scroller: ValueAnimator? = null

    init {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        isSingleLine = false
        gravity = Gravity.TOP or Gravity.START
        background = null
        isVerticalScrollBarEnabled = false
        includeFontPadding = false
        setHorizontallyScrolling(false)
        if (android.os.Build.VERSION.SDK_INT >= 26) importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
                removedBefore = s.subSequence(start, start + count).toString()
                selBefore = selectionStart.coerceAtLeast(0)
            }
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
                val inserted = s.subSequence(start, start + count).toString()
                // Keyboards re-send the whole word while composing; record only what really changed.
                var p = 0
                while (p < removedBefore.length && p < inserted.length && removedBefore[p] == inserted[p]) p++
                var q = 0
                while (q < removedBefore.length - p && q < inserted.length - p && removedBefore[removedBefore.length - 1 - q] == inserted[inserted.length - 1 - q]) q++
                val rem = removedBefore.substring(p, removedBefore.length - q)
                val ins = inserted.substring(p, inserted.length - q)
                val at = start + p
                if (!applyingHistory) history.record(at, rem, ins, selBefore, at + ins.length, System.currentTimeMillis())
                if (internal > 0 || applyingHistory) return
                val smart = lastSmart
                lastSmart = null
                when {
                    // Backspace straight after a smart replacement restores what was typed.
                    ins.isEmpty() && rem.length == 1 && smart != null && smart.first == at && smart.second == rem ->
                        Typing.undoSmart(rem)?.let { orig -> pending = { edit(at, at, orig, at + orig.length) } }
                    ins == "\n" && rem.isEmpty() -> {
                        val without = StringBuilder(s).deleteCharAt(at)
                        Typing.enter(without, at)?.let { c ->
                            pending = {
                                edit(at, at + 1, "", at)
                                edit(c.start, c.end, c.text, c.cursor)
                            }
                        }
                    }
                    smartTypography && ins.length == 1 && rem.isEmpty() -> {
                        val cursor = at + 1
                        Typing.smarten(s, cursor, ins[0], inCode(at))?.let { c ->
                            pending = { edit(c.start, c.end, c.text, c.cursor); lastSmart = c.start to c.text }
                        }
                    }
                }
            }
            override fun afterTextChanged(s: Editable) {
                pending?.let { p -> pending = null; internal++; try { p() } finally { internal-- } }
                if (internal > 0) return
                reparse()
                onChange?.invoke(s.toString(), selectionStart, selectionEnd)
            }
        })
    }

    private fun applyTheme(t: LiveTheme) {
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, t.textSize)
        typeface = t.face(400, false, LiveTheme.Role.Body)
        setTextColor(t.ink)
        setHintTextColor(t.inkFaint)
        highlightColor = t.accentWash
        setLineSpacing(0f, t.lineHeight)
        if (t.fontFeatures.isNotEmpty()) fontFeatureSettings = t.fontFeatures
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            textCursorDrawable = android.graphics.drawable.GradientDrawable().apply {
                setColor(t.accent); setSize((2 * resources.displayMetrics.density).toInt(), (t.textSize * 1.2f).toInt())
            }
        }
    }

    /** Replaces [start, end) with [text] and moves the cursor, as one recorded edit. */
    private fun edit(start: Int, end: Int, text: String, cursor: Int) {
        val e = editableText ?: return
        e.replace(start.coerceIn(0, e.length), end.coerceIn(0, e.length), text)
        setSelection(cursor.coerceIn(0, e.length))
    }

    /** Sets the whole text (opening a note). Restores nothing; the history stays as given. */
    fun setMarkdown(text: String, selStart: Int = text.length, selEnd: Int = selStart) {
        applyingHistory = true
        try { setText(text) } finally { applyingHistory = false }
        setSelection(selStart.coerceIn(0, text.length), selEnd.coerceIn(0, text.length))
        restyleAll()
    }

    /**
     * Makes the text [target] with the smallest replacement (a toolbar command, a template), so it
     * is one undo step and the rest of the text keeps its spans and scroll position.
     */
    fun replaceWith(target: String, selStart: Int, selEnd: Int = selStart) {
        val cur = text.toString()
        if (cur == target) { setSelection(selStart.coerceIn(0, cur.length), selEnd.coerceIn(0, cur.length)); return }
        var p = 0
        while (p < cur.length && p < target.length && cur[p] == target[p]) p++
        var q = 0
        while (q < cur.length - p && q < target.length - p && cur[cur.length - 1 - q] == target[target.length - 1 - q]) q++
        editableText.replace(p, cur.length - q, target.substring(p, target.length - q))
        setSelection(selStart.coerceIn(0, target.length), selEnd.coerceIn(0, target.length))
    }

    fun undo(): Boolean = applyHistory(history.undo(text.toString(), System.currentTimeMillis()))
    fun redo(): Boolean = applyHistory(history.redo(text.toString(), System.currentTimeMillis()))

    private fun applyHistory(r: Pair<String, Int>?): Boolean {
        r ?: return false
        applyingHistory = true
        try { replaceWith(r.first, r.second) } finally { applyingHistory = false }
        reparse()
        onChange?.invoke(text.toString(), selectionStart, selectionEnd)
        return true
    }

    // ----- styling -----

    private fun reparse() {
        val changed = parsed.update(text.toString())
        if (!changed.isEmpty()) restyle((changed.first - 1).coerceAtLeast(0)..(changed.last + 1).coerceAtMost(parsed.lineCount - 1))
        refreshCursorLines(force = false)
        if (matches.isNotEmpty()) setMatches(emptyList(), -1)
        updateFocus()
    }

    private fun restyleAll() {
        parsed.update(text.toString())
        cursorLines = cursorLineRange()
        if (parsed.lineCount > 0) restyle(0 until parsed.lineCount)
        updateFocus()
    }

    private fun blockKind(k: Int): Kind? = if (k !in 0 until parsed.lineCount) null
        else parsed.line(k).spans.firstOrNull { it.kind == Kind.Fence || it.kind == Kind.FenceBody || it.kind == Kind.Callout }?.kind

    private fun restyle(lines: IntRange) {
        val t = theme ?: return
        val s = editableText as? Spannable ?: return
        for (k in lines) {
            if (k !in 0 until parsed.lineCount) continue
            val o = parsed.lineStart(k)
            val len = parsed.lineText(k).length
            if (o + len > s.length) continue
            LiveStyler.clear(s, o, o + len)
            LiveStyler.style(s, o, len, parsed.line(k), k in cursorLines, t, blockKind(k - 1), blockKind(k + 1))
        }
    }

    private fun cursorLineRange(): IntRange {
        if (parsed.lineCount == 0 || !hasFocus() && !isFocusedForStyling) return IntRange.EMPTY
        val a = selectionStart.coerceAtLeast(0); val b = selectionEnd.coerceAtLeast(0)
        return parsed.lineAt(minOf(a, b))..parsed.lineAt(maxOf(a, b))
    }

    /** Lets tests and previews show the cursor line's syntax without window focus. */
    var isFocusedForStyling = false

    private fun refreshCursorLines(force: Boolean) {
        val now = cursorLineRange()
        if (!force && now == cursorLines) return
        val old = cursorLines
        cursorLines = now
        if (!old.isEmpty()) restyle(old)
        if (!now.isEmpty()) restyle(now)
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        if (internal > 0 || pending != null) return
        if (theme == null) return
        refreshCursorLines(force = false)
        updateFocus()
        if (typewriter) keepCursorCentred(animate = true)
        onChange?.invoke(text.toString(), selStart, selEnd)
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect)
        if (theme != null) refreshCursorLines(force = false)
    }

    private fun inCode(at: Int): Boolean {
        if (parsed.lineCount == 0) return false
        val k = parsed.lineAt(at)
        val line = parsed.line(k)
        if (line.spans.any { it.kind == Kind.FenceBody || it.kind == Kind.Fence }) return true
        val rel = at - parsed.lineStart(k)
        // An unclosed backtick before the cursor on this line means we are typing code.
        val head = text.subSequence(parsed.lineStart(k), at.coerceAtMost(text.length))
        return line.spans.any { it.kind == Kind.Code && rel in it.start..it.end } || head.count { it == '`' } % 2 == 1
    }

    // ----- find and focus -----

    /** Paints find matches; [current] gets the stronger colour. */
    fun setMatches(ranges: List<IntRange>, current: Int) {
        val t = theme ?: return
        val s = editableText ?: return
        s.getSpans(0, s.length, MatchSpan::class.java).forEach { s.removeSpan(it) }
        matches = ranges; currentMatch = current
        ranges.forEachIndexed { i, r ->
            if (r.last < s.length) s.setSpan(MatchSpan(if (i == current) t.matchCurrent else t.match), r.first, r.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        ranges.getOrNull(current)?.let { r -> post { bringPointIntoView(r.first) } }
    }

    private fun updateFocus() {
        val s = editableText ?: return
        s.getSpans(0, s.length, FadeSpan::class.java).forEach { s.removeSpan(it) }
        val t = theme ?: return
        if (!focusMode || s.isEmpty()) return
        val at = selectionStart.coerceIn(0, s.length)
        var a = at; var b = at
        // The paragraph: up to the blank lines around the cursor.
        while (a > 0 && !(s[a - 1] == '\n' && (a < 2 || s[a - 2] == '\n'))) a--
        while (b < s.length && !(s[b] == '\n' && (b + 1 >= s.length || s[b + 1] == '\n'))) b++
        val faded = (t.inkFaint and 0x00FFFFFF) or (0x8C shl 24)
        if (a > 0) s.setSpan(FadeSpan(faded), 0, a, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (b < s.length) s.setSpan(FadeSpan(faded), b, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    // ----- scrolling -----

    override fun bringPointIntoView(offset: Int): Boolean {
        if (typewriter) { keepCursorCentred(animate = true); return true }
        return super.bringPointIntoView(offset)
    }

    private fun keepCursorCentred(animate: Boolean) {
        val l = layout ?: return
        val line = l.getLineForOffset(selectionStart.coerceAtLeast(0))
        val target = (l.getLineTop(line) + totalPaddingTop - (height * 0.42f).toInt()).coerceIn(0, maxOf(0, l.height + totalPaddingTop + totalPaddingBottom - height))
        scroller?.cancel()
        if (!animate) { scrollTo(0, target); return }
        scroller = ValueAnimator.ofInt(scrollY, target).apply {
            duration = 220; interpolator = DecelerateInterpolator()
            addUpdateListener { scrollTo(0, it.animatedValue as Int) }
            start()
        }
    }

    // ----- touch: task boxes and links -----

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP && event.eventTime - event.downTime < 300) {
            val off = getOffsetForPosition(event.x, event.y)
            val s = editableText
            if (s != null && off in 0..s.length) {
                s.getSpans(off, off, CheckboxSpan::class.java).firstOrNull()?.let { box ->
                    val a = s.getSpanStart(box); val b = s.getSpanEnd(box)
                    if (tapWithin(a, b, event.x)) {
                        val open = s.indexOf('[', a)
                        if (open in a until b) { edit(open + 1, open + 2, if (box.done) " " else "x", selectionStart.coerceAtLeast(0)); performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK) }
                        return true
                    }
                }
                val k = if (parsed.lineCount > 0) parsed.lineAt(off) else -1
                if (k >= 0 && k !in cursorLines) {
                    val rel = off - parsed.lineStart(k)
                    parsed.line(k).spans.firstOrNull { (it.kind == Kind.WikiLink || it.kind == Kind.Link) && rel in it.start until it.end }?.let { sp ->
                        onLinkTap?.invoke(sp.extra, sp.kind == Kind.WikiLink)
                        if (onLinkTap != null) return true
                    }
                }
            }
        }
        return super.onTouchEvent(event)
    }

    private fun tapWithin(a: Int, b: Int, x: Float): Boolean {
        val l = layout ?: return false
        val left = l.getPrimaryHorizontal(a) + totalPaddingLeft
        val right = (if (b < text.length) l.getPrimaryHorizontal(b) else l.getLineRight(l.getLineForOffset(a))) + totalPaddingLeft
        return x in (minOf(left, right) - 12f)..(maxOf(left, right) + 12f)
    }

    // ----- keyboard -----

    override fun onKeyShortcut(keyCode: Int, event: KeyEvent): Boolean {
        val shift = event.isShiftPressed
        when (keyCode) {
            KeyEvent.KEYCODE_Z -> return if (shift) redo() else undo()
            KeyEvent.KEYCODE_Y -> return redo()
            KeyEvent.KEYCODE_B -> { wrapSelection("**"); return true }
            KeyEvent.KEYCODE_I -> { wrapSelection("*"); return true }
            KeyEvent.KEYCODE_K -> { insertLink(); return true }
        }
        return onShortcut?.invoke(keyCode, shift) == true || super.onKeyShortcut(keyCode, event)
    }

    /** Wraps the selection in [mark] (or unwraps it if already wrapped); with no selection, inserts a pair. */
    fun wrapSelection(mark: String) {
        val s = text.toString()
        val a = minOf(selectionStart, selectionEnd).coerceAtLeast(0); val b = maxOf(selectionStart, selectionEnd).coerceAtLeast(0)
        val n = mark.length
        if (a >= n && b + n <= s.length && s.substring(a - n, a) == mark && s.substring(b, b + n) == mark) {
            history.seal()
            editableText.replace(b, b + n, ""); editableText.replace(a - n, a, "")
            setSelection(a - n, b - n); return
        }
        history.seal()
        editableText.insert(b, mark); editableText.insert(a, mark)
        if (a == b) setSelection(a + n) else setSelection(a + n, b + n)
    }

    /** Ctrl+K: wraps the selection as `[[…]]`, or inserts `[[]]` with the cursor inside. */
    fun insertLink() = wrapSelectionAs("[[", "]]")

    private fun wrapSelectionAs(open: String, close: String) {
        val a = minOf(selectionStart, selectionEnd).coerceAtLeast(0); val b = maxOf(selectionStart, selectionEnd).coerceAtLeast(0)
        history.seal()
        editableText.insert(b, close); editableText.insert(a, open)
        if (a == b) setSelection(a + open.length) else setSelection(b + open.length + close.length)
    }
}
