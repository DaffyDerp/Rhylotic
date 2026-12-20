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

    /**
     * The edits made since the last [onChange] (in order, each in the text as it was then), taken
     * by whoever handles the change: so marks kept outside the view (find's highlights) can move
     * with the text without comparing whole notes. Changes the view is told to make from outside
     * ([replaceWith], [setMarkdown]) are not reported; their maker knows what changed.
     */
    fun takeEdits(): List<TextEdit> = if (edits.isEmpty()) emptyList() else edits.toList().also { edits.clear() }
    private val edits = ArrayList<TextEdit>()
    /** Called when a link off the cursor line is tapped: the wiki-link target or URL. */
    var onLinkTap: ((target: String, wiki: Boolean) -> Unit)? = null
    /** Keyboard shortcuts this view doesn't handle itself (Ctrl+P, Ctrl+N…); return true if consumed. */
    var onShortcut: ((keyCode: Int, shift: Boolean) -> Boolean)? = null
    /** A margin comment's mark was tapped. */
    var onCommentTap: ((Long) -> Unit)? = null
    /** Where an image line's picture is, by target (att:id); null (or no file) draws an outline in its place. */
    var imageFile: ((target: String) -> java.io.File?)? = null
    /**
     * Previews and screenshots, which are taken in one pass: pictures are decoded as their lines
     * are styled rather than off the main thread, and typewriter scrolling places the cursor's line
     * once laid out, without gliding there.
     */
    var preview = false
    /** Pictures being decoded, by (page width, target). */
    private val decoding = HashSet<String>()
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    /** Stand-ins of each picture's shape, drawn until it is decoded. */
    private val placeholders = HashMap<String, android.graphics.Bitmap>()
    private val imageSpan: ((com.daffyderp.rhylotic.core.model.ImageMarkup.Image) -> Any?) = { img ->
        val t = theme
        val files = imageFile
        if (t == null || files == null) null else {
            val page = pageWidth()
            val bmp = Pictures.cached(img.target, page) ?: files(img.target)?.let { f -> picture(img.target, f, page, t) }
            ImageBlockSpan(bmp, img.caption, (img.width ?: 100) / 100f, page, t.inkSoft, t.inkFaint, t.face(400, true, LiveTheme.Role.Body), t.textSize, spacing = lineSpacingMultiplier, brightness = t.imageBrightness)
        }
    }

    /**
     * The picture for an image line that isn't decoded for this page width yet. Only its size is
     * read here (from the file's header); a stand-in of the same shape, in the code well's wash,
     * holds its place, so the line is as tall now as it will be. The picture is decoded off the main
     * thread and swapped in when it arrives. Null if the file isn't a picture (an outline is drawn).
     */
    private fun picture(target: String, file: java.io.File, page: Int, t: LiveTheme): android.graphics.Bitmap? {
        if (preview) return Pictures.load(target, file, page)
        val src = Pictures.bounds(file) ?: return null
        val key = "$page|$target"
        if (decoding.add(key)) Pictures.background.execute {
            val bmp = runCatching { Pictures.load(target, file, page) }.getOrNull()
            // Back on the main thread (a Handler's, not the view's: a view not yet attached would hold it until it is).
            mainHandler.post { decoding.remove(key); if (bmp != null) pictureArrived(target) }
        }
        // Small (at most 256 × 512) but of the picture's proportions, to within a pixel or two on the page.
        val scale = minOf(PLACEHOLDER_PX.toFloat() / src.width, 2f * PLACEHOLDER_PX / src.height, 1f)
        val w = Math.round(src.width * scale).coerceAtLeast(1); val h = Math.round(src.height * scale).coerceAtLeast(1)
        return placeholders.getOrPut("${w}x$h|${t.codeWell}") {
            android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(t.codeWell) }
        }
    }

    /** A picture was decoded: restyle the lines showing it, keeping what is on screen where it is. */
    private fun pictureArrived(target: String) {
        if (theme == null || window.isEmpty()) return
        val lines = window.filter { k -> k < parsed.lineCount && k !in cursorLines && parsed.lineText(k).let { it.contains(target) && com.daffyderp.rhylotic.core.model.ImageMarkup.parseLine(it)?.target == target } }
        if (lines.isEmpty()) return
        keepingViewport { for (k in lines) restyle(k..k) }
        linesMoved()
    }

    /** "Comment" was chosen in the selection menu. */
    var onCommentRequest: (() -> Unit)? = null
    /** Undo history; replace it to restore a saved one for this note. */
    var history = UndoHistory()
        set(value) { field = value; group = null; historyChanged() }

    /**
     * Told whether there is anything to undo or redo whenever that changes (after typing, an undo
     * or redo, a new history), so Undo and Redo buttons can be enabled from this view's own history.
     */
    var onHistoryState: ((canUndo: Boolean, canRedo: Boolean) -> Unit)? = null
        set(value) { field = value; toldUndo = null; historyChanged() }
    private var toldUndo: Boolean? = null
    private var toldRedo: Boolean? = null
    private fun historyChanged() {
        val u = history.canUndo; val r = history.canRedo
        if (u == toldUndo && r == toldRedo) return
        toldUndo = u; toldRedo = r
        onHistoryState?.invoke(u, r)
    }

    /** One keystroke's replacements (the key and the editor's fix-up), recorded as one undo step. */
    private var group: UndoHistory.Group? = null
    /** Bumped at every change to the text, to tell a selection report about this text from a later one. */
    private var textVersion = 0L
    /** The text version and selection [onChange] last reported, so the same report isn't sent twice. */
    private var reportedVersion = -1L
    private var reportedStart = -1
    private var reportedEnd = -1
    private fun report() {
        val a = selectionStart; val b = selectionEnd
        reportedVersion = textVersion; reportedStart = a; reportedEnd = b
        onChange?.invoke(textString(), a, b)
        historyChanged()
    }

    var theme: LiveTheme? = null
        set(value) { field = value; if (value != null) { applyTheme(value); restyleAll() } }

    /** Focus mode: everything but the paragraph being written fades back. */
    var focusMode = false
        set(value) { if (field != value) { field = value; updateFocus() } }

    /** Typewriter scrolling: the line being written stays a little above the middle. */
    var typewriter = false
        set(value) { field = value; if (value) keepCursorCentred(animate = !preview) }

    /**
     * The scrolling parent when the text sits in one (with a header above it, so both move in the
     * same frame); null when this view scrolls its own text.
     */
    var scrollHost: android.view.View? = null

    /** This view's top inside [scrollHost]'s content. */
    private fun offsetInHost(): Int {
        val host = scrollHost ?: return 0
        var y = 0; var v: android.view.View = this
        while (v !== host) { y += v.top; v = v.parent as? android.view.View ?: return y }
        return y
    }
    /** The top of the visible part, in this view's coordinates. */
    private val viewportTop: Int get() = scrollHost?.let { it.scrollY - offsetInHost() } ?: scrollY
    private val viewportHeight: Int get() = scrollHost?.height ?: height
    private fun scrollViewportTo(y: Int) { val h = scrollHost; if (h != null) h.scrollTo(0, (y + offsetInHost()).coerceAtLeast(0)) else scrollTo(0, y.coerceAtLeast(0)) }

    /** The parent scrolled: move the styled window along. */
    fun onViewportScrolled() {
        if (!followingViewport) { followingViewport = true; try { followViewport() } finally { followingViewport = false } }
    }

    /** Smart quotes, dashes and the ellipsis as you type. */
    var smartTypography = true

    /**
     * The note's title. An opening heading that repeats it (`# The crossing` under "The crossing")
     * is folded to a quiet echo off the cursor line, as Read leaves it out; the text is unchanged.
     */
    var title: String? = null
        set(value) { if (field != value) { field = value; if (theme != null) refreshEcho() } }

    /** The line folded as the title's echo, or -1. */
    private var echoLine = -1

    private val parsed = LiveMarkdown.Incremental()
    /**
     * The lines that carry live-preview spans: a window around what is on screen. Every span on a
     * text costs time on each keystroke in proportion to how many there are, so a long note is
     * styled only near the viewport; the window follows scrolling and the cursor.
     */
    private var window = IntRange.EMPTY
    private var cursorLines = IntRange.EMPTY
    private var internal = 0
    private var applyingHistory = false
    private var removedBefore = ""
    private var selBefore = 0
    private var pending: (() -> Unit)? = null
    /** The last edit (offset, removed, inserted), so a restyle can be skipped when only text moved. */
    private var lastEdit: Triple<Int, String, String>? = null
    /** The last smart replacement, so a backspace right after it can take it back. */
    private var lastSmart: Pair<Int, String>? = null
    private var matches: List<IntRange> = emptyList()
    /** Edits since the last restyle, to move find's highlights by. */
    private val matchEdits = ArrayList<TextEdit>()
    /** Find and focus spans currently on the text, removed directly rather than searched for. */
    private val overlays = ArrayList<Any>()
    private val matchSpans = ArrayList<Any>()
    private var currentMatch = -1
    private var comments: List<Pair<Long, IntRange>> = emptyList()
    private val commentSpans = ArrayList<Any>()
    private val markPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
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
        // "Comment" joins Cut, Copy and Paste when words are selected.
        customSelectionActionModeCallback = object : android.view.ActionMode.Callback {
            override fun onCreateActionMode(mode: android.view.ActionMode, menu: android.view.Menu): Boolean {
                if (onCommentRequest != null) menu.add(android.view.Menu.NONE, COMMENT_ITEM, 200, "Comment")
                return true
            }
            override fun onPrepareActionMode(mode: android.view.ActionMode, menu: android.view.Menu) = false
            override fun onActionItemClicked(mode: android.view.ActionMode, item: android.view.MenuItem): Boolean {
                if (item.itemId != COMMENT_ITEM) return false
                onCommentRequest?.invoke(); mode.finish(); return true
            }
            override fun onDestroyActionMode(mode: android.view.ActionMode) {}
        }
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
                snapshot = null
                removedBefore = s.subSequence(start, start + count).toString()
                selBefore = selectionStart.coerceAtLeast(0)
            }
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
                snapshot = null
                textVersion++
                val inserted = s.subSequence(start, start + count).toString()
                // Keyboards re-send the whole word while composing; record only what really changed.
                var p = 0
                while (p < removedBefore.length && p < inserted.length && removedBefore[p] == inserted[p]) p++
                var q = 0
                while (q < removedBefore.length - p && q < inserted.length - p && removedBefore[removedBefore.length - 1 - q] == inserted[inserted.length - 1 - q]) q++
                val rem = removedBefore.substring(p, removedBefore.length - q)
                val ins = inserted.substring(p, inserted.length - q)
                val at = start + p
                lastEdit = Triple(at, rem, ins)
                if (rem.isNotEmpty() || ins.isNotEmpty()) {
                    edits += TextEdit(at, rem.length, ins.length)
                    matchEdits += TextEdit(at, rem.length, ins.length)
                }
                if (applyingHistory) return
                if (internal > 0) {
                    // The editor's own fix-up after a keystroke: part of that keystroke's undo step.
                    val g = group
                    if (g != null) g.add(at, rem, ins) else history.record(at, rem, ins, selBefore, at + ins.length, System.currentTimeMillis())
                    return
                }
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
                // A fix-up follows: gather it with this keystroke into one step; otherwise record the keystroke.
                if (pending != null) group = UndoHistory.Group(selBefore).also { it.add(at, rem, ins) }
                else history.record(at, rem, ins, selBefore, at + ins.length, System.currentTimeMillis())
            }
            override fun afterTextChanged(s: Editable) {
                android.os.Trace.beginSection("live.afterTextChanged")
                try { afterChange(s) } finally { android.os.Trace.endSection() }
                linesMoved()
            }
            fun afterChange(s: Editable) {
                pending?.let { p -> pending = null; internal++; try { p() } finally { internal-- } }
                if (internal > 0) return
                group?.let { g ->
                    group = null
                    val net = g.net(s, selectionStart.coerceAtLeast(0), System.currentTimeMillis())
                    if (net != null) history.record(net.start, net.removed, net.inserted, net.selBefore, net.selAfter, net.at)
                    // The parse follows the keystroke's net change too (it saw neither the key nor the fix-up).
                    lastEdit = net?.let { Triple(it.start, it.removed, it.inserted) }
                }
                reparse()
                if (!replacing) report()
                growWithText()
            }
        })
    }

    /** The height the text last asked its scroll host for (its lines and padding). */
    private var askedHeight = -1
    /** The text grew past the view's bottom while being typed: once laid out taller, bring the cursor into view. */
    private var revealCaretAfterLayout = false

    /**
     * In a scroll host the text must be as tall as its lines. The platform only re-measures an
     * edited text view whose height was measured to fit it; a note started empty is stretched to
     * fill the window (an exact height), and then never asked to grow, so the line being written ran
     * on below the screen and outline jumps had nothing to scroll. So ask whenever the lines' height
     * changes (only when a line is added or removed, not at every keystroke).
     */
    private fun growWithText() {
        if (scrollHost == null) return
        val l = layout ?: return
        val want = l.height + totalPaddingTop + totalPaddingBottom
        if (want == askedHeight) return
        askedHeight = want
        if (want == height) return
        if (want > height && hasFocus()) revealCaretAfterLayout = true
        requestLayout()
    }

    private fun applyTheme(t: LiveTheme) {
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, t.textSize)
        typeface = t.face(400, false, LiveTheme.Role.Body)
        setTextColor(t.ink)
        setHintTextColor(t.inkSoft) // the body's hint is its only label: inkSoft, 4.5:1
        highlightColor = t.accentWash
        // The platform multiplies the font's own line height (about 1.3 em for Literata), not the size:
        // work out the multiplier that gives exactly the reading style's leading.
        val fm = paint.fontMetricsInt
        val natural = (fm.descent - fm.ascent).coerceAtLeast(1)
        setLineSpacing(0f, (t.lineHeight * t.textSize) / natural)
        if (t.fontFeatures.isNotEmpty()) fontFeatureSettings = t.fontFeatures
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            textCursorDrawable = android.graphics.drawable.GradientDrawable().apply {
                setColor(t.accent); setSize((2 * resources.displayMetrics.density).toInt(), (t.textSize * 1.2f).toInt())
            }
        }
    }

    /** The text as a String, copied once per change (a long note is not copied again for every reader). */
    private var snapshot: String? = null

    /**
     * The text now as a String. The copy is made once after each change and shared: a keystroke in
     * a 100,000-word note copies the text once, not once per listener, cursor move or recomposition.
     */
    fun textString(): String {
        snapshot?.let { if (it.length == length()) return it }
        return text.toString().also { snapshot = it }
    }

    /** Replaces [start, end) with [text] and moves the cursor, as one recorded edit. */
    private fun edit(start: Int, end: Int, text: String, cursor: Int) {
        val e = editableText ?: return
        e.replace(start.coerceIn(0, e.length), end.coerceIn(0, e.length), text)
        setSelection(cursor.coerceIn(0, e.length))
    }

    /** Sets the whole text (opening a note). Restores nothing; the history stays as given. */
    fun setMarkdown(text: String, selStart: Int = text.length, selEnd: Int = selStart) {
        val a = selStart.coerceIn(0, text.length); val b = selEnd.coerceIn(0, text.length)
        // Styled before it is attached: setting spans on text the layout already holds would reflow
        // it once per span, which for a long note is tens of thousands of reflows.
        val styled = styledCopy(text, a, b)
        applyingHistory = true
        internal++
        try { setText(styled, BufferType.EDITABLE) } finally { internal--; applyingHistory = false }
        // A new text altogether: nothing to carry marks through.
        edits.clear(); matchEdits.clear()
        setSelection(a, b)
        overlays.clear()
        updateFocus()
        historyChanged()
    }

    /** [text] with all live-preview spans applied, for lines [a]..[b] being edited. */
    private fun styledCopy(text: String, a: Int, b: Int): android.text.SpannableStringBuilder {
        val out = android.text.SpannableStringBuilder(text)
        parsed.update(text)
        val t = theme ?: return out
        cursorLines = if (parsed.lineCount == 0 || (!hasFocus() && !isFocusedForStyling)) IntRange.EMPTY else parsed.lineAt(minOf(a, b))..parsed.lineAt(maxOf(a, b))
        cursorBlock = codeBlockAround(cursorLines)
        val centre = if (parsed.lineCount == 0) 0 else parsed.lineAt(a)
        window = windowAround(centre, centre)
        echoLine = titleEchoLine()
        for (k in window) {
            LiveStyler.style(out, parsed.lineStart(k), parsed.lineText(k).length, parsed.line(k), k in cursorLines || k in cursorBlock, t, blockKind(k - 1), blockKind(k + 1), imageSpan, echo = k == echoLine, sel = relSel(k, a, b))
        }
        if (!window.isEmpty()) gridTables(out, window, t)
        return out
    }

    /**
     * Makes the text [target] with the smallest replacement (a toolbar command, a template), so it
     * is one undo step and the rest of the text keeps its spans and scroll position.
     */
    fun replaceWith(target: String, selStart: Int, selEnd: Int = selStart) {
        edits.clear()
        val cur = textString()
        if (cur == target) { setSelection(selStart.coerceIn(0, cur.length), selEnd.coerceIn(0, cur.length)); return }
        var p = 0
        while (p < cur.length && p < target.length && cur[p] == target[p]) p++
        var q = 0
        while (q < cur.length - p && q < target.length - p && cur[cur.length - 1 - q] == target[target.length - 1 - q]) q++
        // Reported once, with the cursor where it is asked to go: the replacement alone leaves it
        // wherever the replaced stretch pushed it, and that place, reported, came back as the
        // screen's cursor after the right one (a Replace all left it a letter or more off).
        replacing = true
        try { editableText.replace(p, cur.length - q, target.substring(p, target.length - q)) } finally { replacing = false }
        setSelection(selStart.coerceIn(0, target.length), selEnd.coerceIn(0, target.length))
        if (reportedVersion != textVersion || reportedStart != selectionStart || reportedEnd != selectionEnd) report()
    }

    /** A replacement from outside is under way: its change is reported once the cursor is placed. */
    private var replacing = false

    fun undo(): Boolean = applyHistory(history.undo(textString(), System.currentTimeMillis()))
    fun redo(): Boolean = applyHistory(history.redo(textString(), System.currentTimeMillis()))

    private fun applyHistory(r: Pair<String, Int>?): Boolean {
        // Nothing to undo (or the history no longer fitted the text and was dropped): the text stays as it is.
        if (r == null) { historyChanged(); return false }
        val before = textVersion
        applyingHistory = true
        try { replaceWith(r.first, r.second) } finally { applyingHistory = false }
        // The change was parsed and reported as it was made (afterTextChanged); only the cursor is left.
        if (textVersion == before) { reparse(); report() } else historyChanged()
        return true
    }

    // ----- styling -----

    private fun reparse() {
        // What the edited line looked like before, to tell whether its spans need redoing at all.
        val edit = lastEdit
        lastEdit = null
        val before = if (edit != null && parsed.lineCount > 0 && '\n' !in edit.second && '\n' !in edit.third) {
            val k = parsed.lineAt(edit.first)
            Triple(k, parsed.line(k), edit.first - parsed.lineStart(k))
        } else null
        val changed = if (edit != null && parsed.lineCount > 0) parsed.applyEdit(edit.first, edit.second.length, edit.third, text) else parsed.update(textString())
        val oldEcho = echoLine
        echoLine = titleEchoLine()
        if (oldEcho != echoLine) { if (oldEcho >= 0) restyle(oldEcho..oldEcho); if (echoLine >= 0) restyle(echoLine..echoLine) }
        if (!changed.isEmpty()) {
            val onlyMoved = before != null && changed.first == changed.last && changed.first == before.first &&
                Shift.sameAfterEdit(before.second, parsed.line(before.first), before.third, edit!!.second.length, edit.third.length)
            if (!onlyMoved) restyle((changed.first - 1).coerceAtLeast(0)..(changed.last + 1).coerceAtMost(parsed.lineCount - 1))
        }
        // Lines added or removed move the window's lines; keep it anchored and covering the cursor.
        if (!window.isEmpty()) window = window.first.coerceAtMost(parsed.lineCount - 1).coerceAtLeast(0)..window.last.coerceAtMost(parsed.lineCount - 1)
        refreshCursorLines(force = false)
        // Find's highlights move with the edit (those it touched go) until the next result arrives.
        if (matches.isNotEmpty() && matchEdits.isNotEmpty()) {
            var moved = matches
            for (e in matchEdits) moved = com.daffyderp.rhylotic.core.model.TextFind.shifted(moved, e.at, e.removed, e.inserted)
            setMatches(moved, currentMatch.takeIf { it < moved.size } ?: -1)
        }
        matchEdits.clear()
        updateFocus()
        if (parsed.lineCount > 2 * WINDOW_MARGIN) post { followViewport() } else followViewport()
    }

    /** Restyles everything (a new theme): rebuilt off-layout and swapped in, keeping selection, scroll and history. */
    private fun restyleAll() {
        val e = editableText ?: return
        if (e.isEmpty() && parsed.lineCount <= 1) { parsed.update(""); return }
        val a = selectionStart.coerceAtLeast(0); val b = selectionEnd.coerceAtLeast(0); val y = viewportTop
        val styled = styledCopy(textString(), a, b)
        applyingHistory = true
        internal++
        try { setText(styled, BufferType.EDITABLE) } finally { internal--; applyingHistory = false }
        setSelection(a.coerceAtMost(styled.length), b.coerceAtMost(styled.length))
        scrollViewportTo(y)
        overlays.clear()
        updateFocus()
        linesMoved()
    }

    private fun blockKind(k: Int): Kind? = if (k !in 0 until parsed.lineCount) null
        else parsed.line(k).spans.firstOrNull { it.kind == Kind.Fence || it.kind == Kind.FenceBody || it.kind == Kind.Callout || it.kind == Kind.Quote }?.kind

    private fun windowAround(first: Int, last: Int): IntRange {
        if (parsed.lineCount == 0) return IntRange.EMPTY
        return (first - WINDOW_MARGIN).coerceAtLeast(0)..(last + WINDOW_MARGIN).coerceAtMost(parsed.lineCount - 1)
    }

    /** Moves the styled window when the viewport or cursor nears its edge, keeping what is on screen still. */
    private fun followViewport() {
        val l = layout ?: return
        if (parsed.lineCount <= 2 * WINDOW_MARGIN || theme == null) {
            if (window != 0 until parsed.lineCount && parsed.lineCount > 0) { val missing = (0 until parsed.lineCount).filter { it !in window }; window = 0 until parsed.lineCount; if (missing.isNotEmpty()) restyle(missing.first()..missing.last()) }
            return
        }
        val top = viewportTop
        val firstVisibleLayoutLine = l.getLineForVertical((top - totalPaddingTop).coerceAtLeast(0))
        val lastVisibleLayoutLine = l.getLineForVertical((top - totalPaddingTop + viewportHeight).coerceAtLeast(0))
        val first = parsed.lineAt(l.getLineStart(firstVisibleLayoutLine))
        val last = parsed.lineAt(l.getLineStart(lastVisibleLayoutLine))
        val cur = parsed.lineAt(selectionStart.coerceAtLeast(0))
        val lo = minOf(first, if (hasFocus()) cur else first); val hi = maxOf(last, if (hasFocus()) cur else last)
        if (!window.isEmpty() && lo - window.first >= WINDOW_MARGIN / 3 && window.last - hi >= WINDOW_MARGIN / 3) return
        val next = windowAround(lo, hi)
        if (next == window) return
        // Keep the first visible character where it is while lines above it change height.
        val s = editableText as? Spannable ?: return
        keepingViewport {
            val old = window
            window = next
            if (!old.isEmpty()) for (k in old) if (k !in next && k < parsed.lineCount) {
                val o = parsed.lineStart(k); LiveStyler.clear(s, o, o + parsed.lineText(k).length)
            }
            val entering = next.filter { it !in old }
            if (entering.isNotEmpty()) restyle(entering.first()..entering.last())
        }
    }

    /** Runs [change] (which may change the height of lines above the viewport) keeping the first visible character where it is. */
    private inline fun keepingViewport(change: () -> Unit) {
        val l = layout
        if (l == null) { change(); return }
        val top = viewportTop
        val firstVisibleLayoutLine = l.getLineForVertical((top - totalPaddingTop).coerceAtLeast(0))
        val anchor = l.getLineStart(firstVisibleLayoutLine)
        val anchorDy = l.getLineTop(firstVisibleLayoutLine) - top
        change()
        val l2 = layout ?: return
        val newTop = l2.getLineTop(l2.getLineForOffset(anchor))
        if (newTop - anchorDy != top) scrollViewportTo(newTop - anchorDy)
    }

    override fun onScrollChanged(horiz: Int, vert: Int, oldHoriz: Int, oldVert: Int) {
        super.onScrollChanged(horiz, vert, oldHoriz, oldVert)
        if (scrollHost == null) onViewportScrolled()
    }
    private var followingViewport = false

    private fun restyle(lines: IntRange) {
        val t = theme ?: return
        val s = editableText as? Spannable ?: return
        if (lines.isEmpty()) return
        // A table is laid out as a whole (its columns depend on every row), so a row restyles its table.
        var first = lines.first; var last = lines.last
        if (isTableRow(first)) while (isTableRow(first - 1)) first--
        if (isTableRow(last)) while (isTableRow(last + 1)) last++
        val all = first..last
        for (k in all) {
            if (k !in 0 until parsed.lineCount || k !in window) continue
            val o = parsed.lineStart(k)
            val len = parsed.lineText(k).length
            if (o + len > s.length) continue
            LiveStyler.clear(s, o, o + len)
            LiveStyler.style(s, o, len, parsed.line(k), k in cursorLines || k in cursorBlock, t, blockKind(k - 1), blockKind(k + 1), imageSpan, echo = k == echoLine, sel = relSel(k))
        }
        gridTables(s, all, t)
    }

    private fun isTableRow(k: Int): Boolean = k in 0 until parsed.lineCount && parsed.line(k).spans.any { it.kind == Kind.TableRow }

    /** Draws each whole table among [lines] (in the styled window) as a grid; see [LiveTables]. */
    private fun gridTables(s: Spannable, lines: IntRange, t: LiveTheme) {
        var k = maxOf(lines.first, window.first)
        val last = minOf(lines.last, window.last, parsed.lineCount - 1)
        while (k <= last) {
            if (!isTableRow(k)) { k++; continue }
            var e = k
            while (e + 1 <= window.last && isTableRow(e + 1)) e++
            val rows = (k..e).mapNotNull { j ->
                val o = parsed.lineStart(j); val len = parsed.lineText(j).length
                if (o + len > s.length) null else LiveTables.Row(o, len, j in cursorLines, if (j in cursorLines) selectionStart else -1)
            }
            LiveTables.apply(s, rows, t, pageWidth())
            k = e + 1
        }
    }

    /** The width text is set in, in px (before layout: the screen's, less the padding). */
    private fun pageWidth(): Int = ((if (width > 0) width else resources.displayMetrics.widthPixels) - totalPaddingLeft - totalPaddingRight).coerceAtLeast(1)

    /**
     * The first line of the body (after front matter and blank lines) if it is a heading that
     * repeats [title], else -1. Front matter is looked through only so far, so a stray `---`
     * opening a long note costs nothing per keystroke.
     */
    private fun titleEchoLine(): Int {
        val t = title?.takeIf { it.isNotBlank() } ?: return -1
        val n = parsed.lineCount
        if (n == 0) return -1
        var k = 0
        if (parsed.lineText(0).trim() == "---") {
            val close = (1 until minOf(n, 60)).firstOrNull { parsed.lineText(it).trim() == "---" } ?: return -1
            k = close + 1
        }
        while (k < n && k < 80 && parsed.lineText(k).isBlank()) k++
        if (k >= n) return -1
        val h = parsed.line(k).spans.firstOrNull { it.kind == Kind.Heading } ?: return -1
        val text = parsed.lineText(k)
        return if (com.daffyderp.rhylotic.feature.notes.repeatsTitle(text.substring(h.start.coerceIn(0, text.length)), t)) k else -1
    }

    private fun refreshEcho() {
        val old = echoLine
        echoLine = titleEchoLine()
        if (old != echoLine) { if (old >= 0) restyle(old..old); if (echoLine >= 0) restyle(echoLine..echoLine) }
    }

    /** For tests: the line folded as the title's echo, or -1. */
    internal val titleEchoLineForTest: Int get() = echoLine

    private fun cursorLineRange(): IntRange {
        if (parsed.lineCount == 0 || !hasFocus() && !isFocusedForStyling) return IntRange.EMPTY
        val a = selectionStart.coerceAtLeast(0); val b = selectionEnd.coerceAtLeast(0)
        return parsed.lineAt(minOf(a, b))..parsed.lineAt(maxOf(a, b))
    }

    /**
     * The selection [a]..[b] within cursor line [k], line-relative (first <= last), or null if [k]
     * isn't a cursor line: only the inline elements it touches show their syntax.
     */
    private fun relSel(k: Int, a: Int = selectionStart, b: Int = selectionEnd): IntRange? {
        if (k !in cursorLines || k !in 0 until parsed.lineCount) return null
        val o = parsed.lineStart(k); val len = parsed.lineText(k).length
        val lo = minOf(a, b).coerceAtLeast(0); val hi = maxOf(a, b).coerceAtLeast(0)
        return (lo - o).coerceIn(0, len)..(hi - o).coerceIn(0, len)
    }

    private val hangPaint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    /** The cursor's heading `#`s, faint in the margin left of its words, shrunk to fit the margin (see [HangingMarkSpan]). */
    private fun drawHangingMarks(canvas: android.graphics.Canvas, l: android.text.Layout) {
        val s = editableText ?: return
        for (k in cursorLines) {
            if (k !in 0 until parsed.lineCount) continue
            val o = parsed.lineStart(k)
            for (m in s.getSpans(o, o + parsed.lineText(k).length, HangingMarkSpan::class.java)) {
                val a = s.getSpanStart(m); val b = s.getSpanEnd(m)
                if (a < 0 || b <= a || m.size <= 0f) continue
                val marks = s.subSequence(a, b).toString().trim()
                hangPaint.color = m.color; hangPaint.typeface = m.face; hangPaint.textSize = m.size * 0.62f
                val gap = m.size * 0.22f
                val room = totalPaddingLeft - gap - 2f * resources.displayMetrics.density
                val w = hangPaint.measureText(marks)
                if (room <= 0f) continue
                if (w > room) hangPaint.textSize *= room / w
                val y = l.getLineBaseline(l.getLineForOffset(a)) + totalPaddingTop
                canvas.drawText(marks, totalPaddingLeft - gap - hangPaint.measureText(marks), y.toFloat(), hangPaint)
            }
        }
    }

    /** For tests: the heading marks hung in the margin on the cursor line, as (text, right edge x). */
    internal val hangingMarksForTest: List<String> get() = editableText?.let { e -> e.getSpans(0, e.length, HangingMarkSpan::class.java).map { e.subSequence(e.getSpanStart(it), e.getSpanEnd(it)).toString() } } ?: emptyList()

    /** Lets tests and previews show the cursor line's syntax without window focus. */
    var isFocusedForStyling = false
        set(value) { if (field != value) { field = value; if (theme != null && editableText != null) refreshCursorLines(force = false) } }

    private fun refreshCursorLines(force: Boolean) {
        val now = cursorLineRange()
        val block = codeBlockAround(now)
        if (!force && now == cursorLines && block == cursorBlock) {
            // In a table row the edited cell's pipes move with the cursor: the table is regridden (it is small).
            holdingCursorLine { if (now.any { isTableRow(it) }) restyle(now) else revealAtSelection() }
            return
        }
        val old = cursorLines
        val oldBlock = cursorBlock
        holdingCursorLine {
            cursorLines = now
            cursorBlock = block
            if (!old.isEmpty()) restyle(old)
            if (!now.isEmpty()) restyle(now)
            // A code block's fences show while the cursor is anywhere in it.
            if (oldBlock != block) { if (!oldBlock.isEmpty()) restyle(oldBlock); if (!block.isEmpty()) restyle(block) }
        }
    }

    /** The code block (opening fence to closing fence) holding any of [lines], or empty. */
    private var cursorBlock = IntRange.EMPTY

    private fun codeBlockAround(lines: IntRange): IntRange {
        if (lines.isEmpty() || parsed.lineCount == 0) return IntRange.EMPTY
        fun kind(k: Int) = if (k !in 0 until parsed.lineCount) null else parsed.line(k).spans.firstOrNull { it.kind == Kind.Fence || it.kind == Kind.FenceBody }?.kind
        val k0 = lines.first.coerceIn(0, parsed.lineCount - 1)
        if (kind(k0) == null && lines.last == lines.first) return IntRange.EMPTY
        val k = (lines.first..minOf(lines.last, lines.first + 50)).firstOrNull { kind(it) != null } ?: return IntRange.EMPTY
        // Up to the opening fence (a fence that opens: one with code after it).
        var a = k
        while (a >= 0 && a > k - 5000 && !(kind(a) == Kind.Fence && parsed.line(a).fenceAfter)) a--
        if (a < 0 || kind(a) != Kind.Fence) return IntRange.EMPTY
        var b = a + 1
        while (b < parsed.lineCount && b < a + 5000 && kind(b) == Kind.FenceBody) b++
        return a..minOf(b, parsed.lineCount - 1)
    }

    /** Within the cursor's lines, shows the syntax of just the elements the selection touches (see [LiveStyler.reveal]). */
    private fun revealAtSelection() {
        val t = theme ?: return
        val s = editableText as? Spannable ?: return
        for (k in cursorLines) {
            if (k !in window || k !in 0 until parsed.lineCount) continue
            val o = parsed.lineStart(k); val len = parsed.lineText(k).length
            if (o + len > s.length) continue
            relSel(k)?.let { LiveStyler.reveal(s, o, len, parsed.line(k), it, t) }
        }
    }

    /**
     * Runs [change] (syntax folding or showing as the cursor moves) keeping the cursor's line where
     * it is on screen: lines above it that fold or unfold scroll the page by as much, so the words
     * under the finger stay under it.
     */
    private inline fun holdingCursorLine(change: () -> Unit) {
        val l = layout
        val at = selectionStart.coerceIn(0, length())
        val before = if (l != null && (hasFocus() || isFocusedForStyling)) l.getLineTop(l.getLineForOffset(at)) else null
        change()
        val l2 = layout ?: return
        if (before == null) return
        val after = l2.getLineTop(l2.getLineForOffset(at.coerceAtMost(length())))
        if (after != before) scrollViewportTo(viewportTop + after - before)
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        if (internal > 0 || pending != null || replacing) return
        if (theme == null) return
        // A keystroke moves the cursor along with the text: the change was just reported, with this
        // selection, and its cursor lines and focus paragraph redone. Don't do it all a second time.
        val same = textVersion == reportedVersion && selStart == reportedStart && selEnd == reportedEnd
        if (!same) {
            refreshCursorLines(force = false)
            updateFocus()
        }
        if (typewriter) keepCursorCentred(animate = true)
        if (!same) report()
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
        if (ranges == matches && current == currentMatch && (ranges.isEmpty() || matchSpans.isNotEmpty())) return
        matchSpans.forEach { s.removeSpan(it) }; matchSpans.clear()
        matches = ranges; currentMatch = current
        ranges.forEachIndexed { i, r ->
            if (r.last < s.length) MatchSpan(if (i == current) t.matchCurrent else t.match).also { m -> matchSpans += m; s.setSpan(m, r.first, r.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        }
        ranges.getOrNull(current)?.let { r -> post { bringPointIntoView(r.first) } }
    }

    /** Margin comments: each (id, range) gets a wash over its words and a mark in the margin by its first line. */
    fun setComments(list: List<Pair<Long, IntRange>>) {
        val t = theme ?: return
        val s = editableText ?: return
        if (list == comments && (list.isEmpty() || commentSpans.isNotEmpty())) return
        commentSpans.forEach { s.removeSpan(it) }; commentSpans.clear()
        comments = list
        for ((_, r) in list) if (r.last < s.length) CommentSpan(t.comment).also { c -> commentSpans += c; s.setSpan(c, r.first, r.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        invalidate()
    }

    private var roomSpan: RoomBelowSpan? = null

    /**
     * Keeps [px] of room under the paragraph holding [at] (null: none), for a row of controls the
     * parent draws there ([roomTop]); the room moves with the text as it is edited.
     */
    fun setRoomBelow(at: Int?, px: Int) {
        val s = editableText ?: return
        val old = roomSpan
        if (at == null || px <= 0 || at > s.length) {
            if (old != null) { s.removeSpan(old); roomSpan = null }
            return
        }
        val a = if (at == 0) 0 else s.lastIndexOf('\n', at - 1) + 1
        val b = s.indexOf('\n', at).let { if (it < 0) s.length else it }
        if (old != null && old.px == px && s.getSpanStart(old) == a && s.getSpanEnd(old) == b) return
        if (old != null) s.removeSpan(old)
        if (b <= a) { roomSpan = null; return }
        roomSpan = RoomBelowSpan(px, lineSpacingMultiplier).also { s.setSpan(it, a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }

    /** The top of the room kept by [setRoomBelow], in this view's coordinates; null when there is none. */
    fun roomTop(): Int? {
        val span = roomSpan ?: return null
        val l = layout ?: return null
        val s = editableText ?: return null
        val end = s.getSpanEnd(span).takeIf { it > 0 } ?: return null
        val line = l.getLineForOffset(end - 1)
        return l.getLineBottom(line) - span.px + totalPaddingTop
    }

    /** For tests: where find's highlights are painted now. */
    val shownMatches: List<IntRange> get() = editableText?.let { e -> matchSpans.map { e.getSpanStart(it) until e.getSpanEnd(it) } } ?: emptyList()

    /** For tests: the comments shown. */
    val shownComments: List<Pair<Long, IntRange>> get() = comments

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val l = layout ?: return
        val t = theme ?: return
        drawHangingMarks(canvas, l)
        if (comments.isEmpty()) return
        // A short gilt rule in the margin beside each commented line, like a pencil mark.
        markPaint.color = t.commentMark
        val d = resources.displayMetrics.density
        val x = totalPaddingLeft - 10f * d
        for ((_, r) in comments) {
            if (r.first > text.length) continue
            val line = l.getLineForOffset(r.first)
            val top = l.getLineTop(line) + totalPaddingTop
            val bottom = l.getLineBottom(line) + totalPaddingTop
            val h = (bottom - top).toFloat()
            canvas.drawRoundRect(x - 1.5f * d, top + h * 0.2f, x + 1.5f * d, bottom - h * 0.2f, 1.5f * d, 1.5f * d, markPaint)
        }
    }

    /** The comment whose margin mark is at [y] (view coordinates), if any. */
    internal fun commentAtMargin(y: Float): Long? {
        val l = layout ?: return null
        for ((id, r) in comments) {
            if (r.first > text.length) continue
            val line = l.getLineForOffset(r.first)
            if (y >= l.getLineTop(line) + totalPaddingTop && y <= l.getLineBottom(line) + totalPaddingTop) return id
        }
        return null
    }

    private fun updateFocus() {
        val s = editableText ?: return
        val t = theme ?: return
        if (!focusMode || s.isEmpty()) {
            if (overlays.isNotEmpty()) { overlays.forEach { s.removeSpan(it) }; overlays.clear() }
            return
        }
        overlays.forEach { s.removeSpan(it) }; overlays.clear()
        val at = selectionStart.coerceIn(0, s.length)
        var a = at; var b = at
        // The paragraph: up to the blank lines around the cursor.
        while (a > 0 && !(s[a - 1] == '\n' && (a < 2 || s[a - 2] == '\n'))) a--
        while (b < s.length && !(s[b] == '\n' && (b + 1 >= s.length || s[b + 1] == '\n'))) b++
        val faded = (t.inkFaint and 0x00FFFFFF) or (0x8C shl 24) // faint-ok: focus-mode fade
        if (a > 0) FadeSpan(faded).also { overlays += it; s.setSpan(it, 0, a, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        if (b < s.length) FadeSpan(faded).also { overlays += it; s.setSpan(it, b, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }

    // ----- scrolling -----

    /**
     * Pictures and tables are fitted to the page: drawn before the first layout they took the
     * screen's width, so on a tablet's reading column pictures ran past the edge and tables were
     * set to a guessed width. A new width redraws them to fit.
     */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (preview && typewriter) post { keepCursorCentred(animate = false) }
        if (w == oldw) return
        val e = editableText ?: return
        if (e.getSpans(0, e.length, ImageBlockSpan::class.java).isNotEmpty()) { post { restyle(window); linesMoved(); keepReadingPlace() }; return }
        if (theme != null && !window.isEmpty()) {
            val tables = window.filter { isTableRow(it) }
            if (tables.isNotEmpty()) post { restyle(tables.first()..tables.last()) }
        }
    }

    /**
     * Where the reading stood as the text's width began to change (a pane opening beside it, a
     * window resized, the margins that follow): an offset, how far its line was below the top of
     * the view, and the width the text had. The line being written if it was on screen, else the
     * first line showing. Taken before the old lines are thrown away (a new width or new side
     * padding drops them), put back once the new ones are laid out.
     */
    private var readingPlace: Triple<Int, Int, Int>? = null

    private fun holdReadingPlace() {
        val l = layout ?: return
        if (readingPlace != null || width <= 0) return
        val top = viewportTop
        val caret = selectionStart
        val caretY = if (hasFocus() && caret >= 0) l.getLineTop(l.getLineForOffset(caret)) + totalPaddingTop - top else -1
        readingPlace = if (caretY in 0 until viewportHeight) Triple(caret, caretY, pageWidth()) else {
            val line = l.getLineForVertical((top - totalPaddingTop).coerceAtLeast(0))
            Triple(l.getLineStart(line), l.getLineTop(line) + totalPaddingTop - top, pageWidth())
        }
    }

    override fun setPadding(left: Int, top: Int, right: Int, bottom: Int) {
        if (left != paddingLeft || right != paddingRight) holdReadingPlace()
        super.setPadding(left, top, right, bottom)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val spec = android.view.View.MeasureSpec.getSize(widthMeasureSpec)
        if (android.view.View.MeasureSpec.getMode(widthMeasureSpec) == android.view.View.MeasureSpec.EXACTLY && spec != width) holdReadingPlace()
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (revealCaretAfterLayout) {
            revealCaretAfterLayout = false
            // The cursor's line was past the old bottom, where the host couldn't scroll to it.
            if (hasFocus()) post { if (selectionStart >= 0) bringPointIntoView(selectionStart) }
        }
        val place = readingPlace ?: return
        // Measured for a width it didn't take: nothing moved. Else once laid out (after any pictures are refitted).
        if (pageWidth() == place.third) readingPlace = null else post { keepReadingPlace() }
    }

    /** After the text took its new width: scrolls so the place being read sits where it did (text that rewraps above it would push it away). */
    private fun keepReadingPlace() {
        val (at, dy, _) = readingPlace ?: return
        readingPlace = null
        val l = layout ?: return
        scrollViewportTo(l.getLineTop(l.getLineForOffset(at.coerceIn(0, text.length))) + totalPaddingTop - dy)
        if (scrollHost != null) onViewportScrolled()
    }

    /**
     * Called (posted, once laid out) when lines may have moved: an edit, a restyle, a new width. For
     * a row the parent lays over the text at a line ([roomTop]); a frame's pre-draw also covers it.
     */
    var onLinesMoved: (() -> Unit)? = null
    private fun linesMoved() { onLinesMoved?.let { post(it) } }

    /**
     * In a scroll host the text is as tall as its lines and never scrolls itself: the host does.
     * (A line growing under the cursor, as when room opens under it, could otherwise leave the
     * text scrolled inside itself, sliding its first lines under the header.)
     */
    override fun scrollTo(x: Int, y: Int) {
        if (scrollHost != null) super.scrollTo(0, 0) else super.scrollTo(x, y)
    }

    override fun bringPointIntoView(offset: Int): Boolean {
        if (typewriter) { keepCursorCentred(animate = true); return true }
        return super.bringPointIntoView(offset)
    }

    /**
     * Glides the line holding [offset] to just under the top of the view (outline jumps). Only
     * scrolls: the caller sets the selection through the editor's value, so a selection change
     * here can never race an edit that is still on its way in.
     */
    fun revealNearTop(offset: Int) {
        post {
            val at = offset.coerceIn(0, text.length)
            val l = layout ?: return@post
            val line = l.getLineForOffset(at)
            val target = (l.getLineTop(line) + totalPaddingTop - (viewportHeight * 0.12f).toInt()).coerceAtLeast(if (scrollHost != null) -offsetInHost() else 0)
            lastRevealTarget = target
            scroller?.cancel()
            scroller = ValueAnimator.ofInt(viewportTop, target).apply {
                duration = 260; interpolator = DecelerateInterpolator()
                addUpdateListener { scrollViewportTo(it.animatedValue as Int) }
                start()
            }
        }
    }

    /**
     * Where the writer is on the page: the cursor if its line is showing, else the first line
     * showing; as (offset, how far its line's top is below the top of the visible page, in px).
     */
    fun placeOnScreen(): Pair<Int, Int>? {
        val l = layout ?: return null
        val top = viewportTop
        val caret = selectionStart
        if (caret >= 0) {
            val y = l.getLineTop(l.getLineForOffset(caret)) + totalPaddingTop - top
            if (y in 0 until viewportHeight) return caret to y
        }
        val line = l.getLineForVertical((top - totalPaddingTop).coerceAtLeast(0))
        return l.getLineStart(line) to (l.getLineTop(line) + totalPaddingTop - top)
    }

    /** Scrolls (at once) so the line holding [offset] sits [y] px below the top of the visible page. */
    fun showLineAt(offset: Int, y: Int) {
        post {
            val l = layout ?: return@post
            val line = l.getLineForOffset(offset.coerceIn(0, text.length))
            scroller?.cancel()
            scrollViewportTo((l.getLineTop(line) + totalPaddingTop - y).coerceAtLeast(if (scrollHost != null) -offsetInHost() else 0))
            if (scrollHost != null) onViewportScrolled()
        }
    }

    /** For tests: where the last outline jump aimed (Robolectric runs no animations). */
    internal var lastRevealTarget: Int? = null

    private fun keepCursorCentred(animate: Boolean) {
        val l = layout ?: return
        val line = l.getLineForOffset(selectionStart.coerceAtLeast(0))
        val target = (l.getLineTop(line) + totalPaddingTop - (viewportHeight * TYPEWRITER_LINE).toInt()).coerceAtLeast(if (scrollHost != null) -offsetInHost() else 0)
        scroller?.cancel()
        if (!animate) { scrollViewportTo(target); return }
        scroller = ValueAnimator.ofInt(viewportTop, target).apply {
            duration = 220; interpolator = DecelerateInterpolator()
            addUpdateListener { scrollViewportTo(it.animatedValue as Int) }
            start()
        }
    }

    // ----- touch: task boxes and links -----

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP && event.eventTime - event.downTime < 300 && event.x < totalPaddingLeft) {
            commentAtMargin(event.y)?.let { id -> onCommentTap?.invoke(id); if (onCommentTap != null) return true }
        }
        if (event.actionMasked == MotionEvent.ACTION_UP && event.eventTime - event.downTime < 300) {
            val off = getOffsetForPosition(event.x, event.y)
            val s = editableText
            if (s != null && off in 0..s.length) {
                s.getSpans(off, off, CheckboxSpan::class.java).firstOrNull()?.let { box ->
                    if (tapWithin(s.getSpanStart(box), s.getSpanEnd(box), event.x) && toggleTaskAt(s.getSpanStart(box))) return true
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

    /** Ticks or unticks the task whose checkbox starts at [offset]; true if there was one. */
    fun toggleTaskAt(offset: Int): Boolean {
        val s = editableText ?: return false
        val box = s.getSpans(offset, offset, CheckboxSpan::class.java).firstOrNull() ?: return false
        val a = s.getSpanStart(box); val b = s.getSpanEnd(box)
        val open = s.indexOf('[', a)
        if (open !in a until b) return false
        edit(open + 1, open + 2, if (box.done) " " else "x", selectionStart.coerceAtLeast(0))
        performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
        return true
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

    /** Wraps the selection in [mark] (or unwraps it if already wrapped); with no selection, inserts a pair. One undo step either way. */
    fun wrapSelection(mark: String) {
        val s = text.toString()
        val a = minOf(selectionStart, selectionEnd).coerceAtLeast(0); val b = maxOf(selectionStart, selectionEnd).coerceAtLeast(0)
        val n = mark.length
        history.seal()
        if (a >= n && b + n <= s.length && s.substring(a - n, a) == mark && s.substring(b, b + n) == mark) {
            editableText.replace(a - n, b + n, s.substring(a, b))
            setSelection(a - n, b - n)
        } else {
            editableText.replace(a, b, mark + s.substring(a, b) + mark)
            if (a == b) setSelection(a + n) else setSelection(a + n, b + n)
        }
        history.seal()
    }

    /** Ctrl+K: wraps the selection as `[[…]]`, or inserts `[[]]` with the cursor inside. */
    fun insertLink() {
        val s = text.toString()
        val a = minOf(selectionStart, selectionEnd).coerceAtLeast(0); val b = maxOf(selectionStart, selectionEnd).coerceAtLeast(0)
        history.seal()
        editableText.replace(a, b, "[[" + s.substring(a, b) + "]]")
        if (a == b) setSelection(a + 2) else setSelection(b + 4)
        history.seal()
    }


    override fun onAttachedToWindow() { super.onAttachedToWindow(); attached += this }
    override fun onDetachedFromWindow() { attached -= this; super.onDetachedFromWindow() }

    companion object {
        private const val COMMENT_ITEM = 0x52_43
        /** Lines styled beyond the viewport on each side; a long note carries spans only here. */
        private const val WINDOW_MARGIN = 160
        /** The widest a picture's stand-in is drawn at before it is decoded (it is stretched to the page). */
        private const val PLACEHOLDER_PX = 256
        /** Where typewriter scrolling keeps the line being written: this far down the visible height. */
        const val TYPEWRITER_LINE = 0.42f

        /** Editors on screen, most recent last: lets UI tests reach the native view to type into it. */
        @androidx.annotation.VisibleForTesting
        val attached: MutableSet<LiveEditText> = java.util.Collections.synchronizedSet(LinkedHashSet())
    }
}

/** One change to the text: [removed] characters at [at] replaced by [inserted] ones. */
data class TextEdit(val at: Int, val removed: Int, val inserted: Int)
