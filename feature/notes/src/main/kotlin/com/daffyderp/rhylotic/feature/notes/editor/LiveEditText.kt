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

    /** One of the writing tools in the selection menu was chosen, for the words at [start, end) of the note. */
    var onSelectionAction: ((action: SelectionAction, start: Int, end: Int) -> Unit)? = null
    /** Esc was pressed (a hardware keyboard): true if it put something away (the Insert menu). */
    var onEscape: (() -> Boolean)? = null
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
        onChange?.invoke(textString(), if (a < 0) a else a + winStart, if (b < 0) b else b + winStart)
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

    /** The parent scrolled: move the styled window along (and, in a long note, the window onto it). */
    fun onViewportScrolled() {
        if (!followingViewport) { followingViewport = true; try { followViewport() } finally { followingViewport = false } }
        scheduleFollowDoc()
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

    /**
     * The note's leading front matter (its settings: status, icon, goal, reminder…), as lines from
     * its opening `---` to its closing one, or empty. It is not prose, so off the cursor it folds to
     * one quiet line, "Properties · 7" ([propertyCount]); a tap on that line, or the cursor moving
     * into the block, opens it raw. Only spans change: offsets stay the note's.
     */
    private var fmLines = IntRange.EMPTY
    private var propertyCount = 0
    /** Whether every property in the block is one of [frontKeysShown]: then it folds to nothing. */
    private var frontAllShown = false

    /**
     * The front-matter keys the screen shows elsewhere (the editor's header chips: the goal, the
     * reminder, the status…). When every property of the block is one of them, the folded block
     * takes no line at all (nothing in it is out of sight); otherwise it is the quiet line.
     */
    var frontKeysShown: Set<String> = emptySet()
        set(value) {
            if (field == value) return
            field = value
            if (theme == null) return
            val old = fmLines; val oldAll = frontAllShown
            findFrontMatter()
            if (old != fmLines || oldAll != frontAllShown) {
                if (!old.isEmpty()) restyle(old.first..minOf(old.last, parsed.lineCount - 1))
                if (!fmLines.isEmpty()) restyle(fmLines)
            }
        }

    /**
     * A long note is written a window at a time (see [NoteWindow]): the view holds the paragraphs
     * around the cursor and what is on screen, and the text before and after them waits here as
     * plain text. Short notes keep both empty, so the view holds them whole, as it always did.
     *
     * Everything this view says to the outside (the text it reports, selections, edits, undo
     * steps, find's and comments' ranges, offsets to reveal) is in offsets of the whole note;
     * inside, the text, its lines, spans and layout are the window's.
     */
    private var head: String
        get() = headText ?: ""
        set(value) { headText = value }
    private var tail: String
        get() = tailText ?: ""
        set(value) { tailText = value }
    // Nullable underneath: the platform's constructor calls into this view before its fields are set.
    private var headText: String? = null
    private var tailText: String? = null
    /** Where the window starts in the whole note. */
    private val winStart: Int get() = head.length
    /** Whether part of the note is held outside the view. */
    private val windowed: Boolean get() = head.isNotEmpty() || tail.isNotEmpty()
    /** The whole note's length. */
    val docLength: Int get() = head.length + length() + tail.length
    /** The selection in the whole note's offsets (negative, as the view's, when there is none). */
    val docSelectionStart: Int get() = selectionStart.let { if (it < 0) it else it + winStart }
    val docSelectionEnd: Int get() = selectionEnd.let { if (it < 0) it else it + winStart }
    /** Window moves are under way: the view's text changes, the note's doesn't. */
    private var shifting = false
    /** "Select all" chose the whole note (the window shows only part of it). */
    private var allSelected = false
    /** A long note was opened: once laid out, the cursor's line is brought into view. */
    private var revealCaretOnLayout = false
    private var followDocPosted = false

    /** For tests: the part of the note the view holds now, in the note's offsets. */
    internal val windowForTest: IntRange get() = winStart until winStart + length()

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
        // The text the view edits spares the layout redundant work (see LiveEditable).
        setEditableFactory(LiveEditable.Factory)
        // The writing tools join Cut, Copy and Paste when words are selected: Format, Look up, Link to a
        // note, Make it a task, Comment, Copy as Markdown, Search for it.
        customSelectionActionModeCallback = object : android.view.ActionMode.Callback {
            override fun onCreateActionMode(mode: android.view.ActionMode, menu: android.view.Menu): Boolean {
                if (onSelectionAction != null) {
                    menu.add(android.view.Menu.NONE, SelectionAction.FORMAT.id, 201, SelectionAction.FORMAT.label)
                    // The dictionary and thesaurus for the word chosen (same order: it follows Format).
                    menu.add(android.view.Menu.NONE, SelectionAction.LOOK_UP.id, 201, SelectionAction.LOOK_UP.label)
                    menu.add(android.view.Menu.NONE, SelectionAction.LINK.id, 202, SelectionAction.LINK.label)
                    menu.add(android.view.Menu.NONE, SelectionAction.TASK.id, 203, SelectionAction.TASK.label)
                }
                if (onCommentRequest != null) menu.add(android.view.Menu.NONE, COMMENT_ITEM, 204, "Comment")
                if (onSelectionAction != null) {
                    menu.add(android.view.Menu.NONE, SelectionAction.COPY_MARKDOWN.id, 205, SelectionAction.COPY_MARKDOWN.label)
                    menu.add(android.view.Menu.NONE, SelectionAction.SEARCH.id, 206, SelectionAction.SEARCH.label)
                }
                return true
            }
            override fun onPrepareActionMode(mode: android.view.ActionMode, menu: android.view.Menu) = false
            override fun onActionItemClicked(mode: android.view.ActionMode, item: android.view.MenuItem): Boolean {
                if (item.itemId == COMMENT_ITEM) { onCommentRequest?.invoke(); mode.finish(); return true }
                val action = SelectionAction.entries.firstOrNull { it.id == item.itemId } ?: return false
                // The selection in the note, taken before the menu closes (closing it collapses the selection),
                // and put back after, so the action (and a format chosen next) acts on the words chosen.
                val a = docSelectionStart; val b = docSelectionEnd
                mode.finish()
                if (a >= 0 && b >= 0) setDocSelection(minOf(a, b), maxOf(a, b))
                onSelectionAction?.invoke(action, minOf(a, b), maxOf(a, b))
                return true
            }
            override fun onDestroyActionMode(mode: android.view.ActionMode) {}
        }
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
                snapshot = null; windowSnapshot = null
                if (shifting) return
                removedBefore = s.subSequence(start, start + count).toString()
                selBefore = selectionStart.coerceAtLeast(0) + winStart
                // Everything was selected and is being replaced: in a long note that is the whole note, not just the window.
                replacingAll = allSelected && windowed && start == 0 && count == s.length
            }
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
                snapshot = null; windowSnapshot = null
                textVersion++
                if (shifting) return
                if (replacingAll) {
                    replacingAll = false; allSelected = false
                    val ins = s.subSequence(start, start + count).toString()
                    val whole = head + removedBefore + tail
                    head = ""; tail = ""
                    lastEdit = Triple(start, removedBefore, ins)
                    edits += TextEdit(0, whole.length, ins.length)
                    matchEdits += TextEdit(0, whole.length, ins.length)
                    if (!applyingHistory) history.record(0, whole, ins, selBefore, ins.length, System.currentTimeMillis())
                    return
                }
                val ws = winStart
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
                    edits += TextEdit(at + ws, rem.length, ins.length)
                    matchEdits += TextEdit(at + ws, rem.length, ins.length)
                }
                if (applyingHistory) return
                if (internal > 0) {
                    // The editor's own fix-up after a keystroke: part of that keystroke's undo step.
                    val g = group
                    if (g != null) g.add(at, rem, ins) else history.record(at + ws, rem, ins, selBefore, at + ws + ins.length, System.currentTimeMillis())
                    return
                }
                val smart = lastSmart
                lastSmart = null
                val folded = foldEnd()
                when {
                    // A key at the start of the words (Backspace) would reach into the folded front
                    // matter and join its closing `---` to the first line: put back what it took.
                    !replacing && folded >= 0 && at < folded && start < folded ->
                        pending = { edit(at, at + ins.length, rem, at + rem.length) }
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
                else history.record(at + ws, rem, ins, selBefore, at + ws + ins.length, System.currentTimeMillis())
            }
            override fun afterTextChanged(s: Editable) {
                if (shifting) return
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
                    // Worked out in the window's offsets (its selection before was the note's already).
                    if (net != null) history.record(net.start + winStart, net.removed, net.inserted, net.selBefore, net.selAfter + winStart, net.at)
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

    /** The note as a String, copied once per change (a long note is not copied again for every reader). */
    private var snapshot: String? = null
    /** The window's text as a String, likewise. */
    private var windowSnapshot: String? = null
    private var replacingAll = false

    /**
     * The whole note now as a String. The copy is made once after each change and shared: a
     * keystroke in a 100,000-word note copies the text once, not once per listener, cursor move or
     * recomposition.
     */
    fun textString(): String {
        snapshot?.let { if (it.length == docLength) return it }
        if (!windowed) return windowString().also { snapshot = it }
        return (head + windowString() + tail).also { snapshot = it }
    }

    /** The text the view holds (the window) as a String. */
    private fun windowString(): String {
        windowSnapshot?.let { if (it.length == length()) return it }
        return text.toString().also { windowSnapshot = it }
    }

    /** The note's text before and after the window changed (not through the view). */
    private fun outsideChanged() { snapshot = null; textVersion++ }

    /** Replaces [start, end) with [text] and moves the cursor, as one recorded edit. */
    private fun edit(start: Int, end: Int, text: String, cursor: Int) {
        val e = editableText ?: return
        e.replace(start.coerceIn(0, e.length), end.coerceIn(0, e.length), text)
        setSelection(cursor.coerceIn(0, e.length))
    }

    /**
     * Sets the whole text (opening a note). Restores nothing; the history stays as given. A long
     * note goes in a window around the selection, and is scrolled to it once laid out.
     */
    fun setMarkdown(text: String, selStart: Int = text.length, selEnd: Int = selStart) = traced("live.setMarkdown", 0) {
        val a = selStart.coerceIn(0, text.length); val b = selEnd.coerceIn(0, text.length)
        val (ws, we) = if (text.length > NoteWindow.WINDOWED_ABOVE) NoteWindow.around(text, a, b) else 0 to text.length
        head = text.substring(0, ws); tail = text.substring(we)
        snapshot = null
        loadWindow(if (ws == 0 && we == text.length) text else text.substring(ws, we), a - ws, b - ws)
        // Opened partway through: show where the cursor is (the window's first lines aren't the note's).
        revealCaretOnLayout = head.isNotEmpty()
    }

    /** Puts [w] (the window's text) in the view, styled, with the selection [a]..[b] in it. */
    private fun loadWindow(w: String, a: Int, b: Int) {
        // Styled before it is attached: setting spans on text the layout already holds would reflow
        // it once per span, which for a long note is tens of thousands of reflows.
        val styled = traced("live.styledCopy", 0) { styledCopy(w, a, b) }
        applyingHistory = true
        internal++
        try { traced("live.setText", 0) { setText(styled, BufferType.EDITABLE) } } finally { internal--; applyingHistory = false }
        // A new text altogether: nothing to carry marks through.
        edits.clear(); matchEdits.clear()
        allSelected = false
        setSelection(a.coerceIn(0, w.length), b.coerceIn(0, w.length))
        overlays.clear()
        placeMarks()
        updateFocus()
        historyChanged()
    }

    /**
     * Moves the window onto [a]..[b] of the note [doc] (the note now: it may just have changed),
     * keeping what was on screen where it was if it is still in the window, else bringing the
     * cursor into view. Changes nothing in the note.
     */
    private fun reloadWindow(doc: String, a: Int, b: Int, anchorShift: (Int) -> Int = { it }) {
        val l = layout
        // What is on screen: the first visible character, in the note, and how far down it is.
        val anchor = if (l != null && height > 0) {
            val line = l.getLineForVertical((viewportTop - totalPaddingTop).coerceAtLeast(0))
            anchorShift(l.getLineStart(line) + winStart) to (l.getLineTop(line) - viewportTop)
        } else null
        val x = a.coerceIn(0, doc.length); val y = b.coerceIn(0, doc.length)
        val (ws, we) = NoteWindow.around(doc, x, y)
        head = doc.substring(0, ws); tail = doc.substring(we)
        snapshot = null
        loadWindow(doc.substring(ws, we), x - ws, y - ws)
        val l2 = layout ?: return
        settleHost()
        if (anchor != null && anchor.first in ws..we) {
            scrollViewportTo(l2.getLineTop(l2.getLineForOffset(anchor.first - ws)) - anchor.second)
        } else keepCursorCentred(animate = false)
        scheduleFollowDoc()
    }

    /**
     * Sets the selection, in the note's offsets. In a long note, a selection outside the window
     * moves the window onto it first.
     */
    fun setDocSelection(start: Int, end: Int = start) {
        allSelected = false
        val n = docLength
        val a = start.coerceIn(0, n); val b = end.coerceIn(0, n)
        val ws = winStart; val we = ws + length()
        if (minOf(a, b) >= ws && maxOf(a, b) <= we) { setSelection(a - ws, b - ws); scheduleFollowDoc(); return }
        reloadWindow(textString(), a, b)
        report()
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
        findFrontMatter()
        echoLine = titleEchoLine()
        for (k in window) {
            LiveStyler.style(out, parsed.lineStart(k), parsed.lineText(k).length, parsed.line(k), k in cursorLines || k in cursorBlock, t, blockKind(k - 1), blockKind(k + 1), imageSpan, echo = k == echoLine, sel = relSel(k, a, b), front = frontLine(k))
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
        if (cur == target) { setDocSelection(selStart.coerceIn(0, cur.length), selEnd.coerceIn(0, cur.length)); return }
        // A command is a step of its own: it never joins the word being typed before it (a `#` or a
        // date put in after "word" would otherwise go with it), nor the typing after it.
        if (!applyingHistory) history.seal()
        try { replaceText(cur, target, selStart, selEnd) } finally { if (!applyingHistory) history.seal() }
    }

    private fun replaceText(cur: String, target: String, selStart: Int, selEnd: Int) {
        var p = 0
        while (p < cur.length && p < target.length && cur[p] == target[p]) p++
        var q = 0
        while (q < cur.length - p && q < target.length - p && cur[cur.length - 1 - q] == target[target.length - 1 - q]) q++
        val a = p; val b = cur.length - q
        val ins = target.substring(p, target.length - q)
        val ws = winStart; val we = ws + length()
        val selA = selStart.coerceIn(0, target.length); val selB = selEnd.coerceIn(0, target.length)
        when {
            // In the window (always, for a short note): through the view, so it keeps its spans and scroll.
            // Reported once, with the cursor where it is asked to go: the replacement alone leaves it
            // wherever the replaced stretch pushed it (a Replace all left it a letter or more off).
            a >= ws && b <= we -> {
                replacing = true
                try { editableText.replace(a - ws, b - ws, ins) } finally { replacing = false }
                setDocSelection(selA, selB)
                report()
            }
            // Wholly before the window (its last newline kept) or after it (its first kept): the
            // window's text and layout don't change, only where it sits in the note.
            b < ws && !NoteWindow.fenceOpenAt(target, a + ins.length + (ws - b)) -> {
                changeOutside(cur, a, b, ins) { head = target.substring(0, a + ins.length + (ws - b)) }
                setDocSelection(selA, selB)
                report()
            }
            a > we -> {
                changeOutside(cur, a, b, ins) { tail = target.substring(we) }
                setDocSelection(selA, selB)
                report()
            }
            // Across the window's edge (an outline move, Replace all): a new window on the new text.
            else -> {
                changeOutside(cur, a, b, ins) {}
                reloadWindow(target, selA, selB) { o -> if (o <= a) o else if (o >= b) o + ins.length - (b - a) else a }
                report()
            }
        }
    }

    /**
     * A change to the note that isn't made through the view: recorded as one undo step (unless it
     * is an undo or redo itself), and find's highlights moved by it. [apply] updates what is held outside.
     */
    private inline fun changeOutside(cur: String, a: Int, b: Int, ins: String, apply: () -> Unit) {
        val selBefore = docSelectionStart.coerceAtLeast(0)
        apply()
        outsideChanged()
        if (!applyingHistory) history.record(a, cur.substring(a, b), ins, selBefore, a + ins.length, System.currentTimeMillis())
        matchEdits += TextEdit(a, b - a, ins.length)
        shiftMatches()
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
        val changed = if (edit != null && parsed.lineCount > 0) parsed.applyEdit(edit.first, edit.second.length, edit.third, text) else parsed.update(windowString())
        refreshFrontMatter()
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
        shiftMatches()
        updateFocus()
        if (parsed.lineCount > 2 * WINDOW_MARGIN) post { followViewport() } else followViewport()
        scheduleFollowDoc()
    }

    /** Find's highlights move with the edits made since the last result (those an edit touched go) until the next result arrives. */
    private fun shiftMatches() {
        if (matches.isNotEmpty() && matchEdits.isNotEmpty()) {
            var moved = matches
            for (e in matchEdits) moved = com.daffyderp.rhylotic.core.model.TextFind.shifted(moved, e.at, e.removed, e.inserted)
            setMatches(moved, currentMatch.takeIf { it < moved.size } ?: -1)
        }
        matchEdits.clear()
    }

    /** Restyles everything (a new theme): rebuilt off-layout and swapped in, keeping selection, scroll and history. */
    private fun restyleAll() {
        val e = editableText ?: return
        if (e.isEmpty() && parsed.lineCount <= 1) { parsed.update(""); return }
        val a = selectionStart.coerceAtLeast(0); val b = selectionEnd.coerceAtLeast(0); val y = viewportTop
        val styled = styledCopy(windowString(), a, b)
        applyingHistory = true
        internal++
        try { setText(styled, BufferType.EDITABLE) } finally { internal--; applyingHistory = false }
        setSelection(a.coerceAtMost(styled.length), b.coerceAtMost(styled.length))
        scrollViewportTo(y)
        overlays.clear()
        placeMarks()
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
            quietly {
                val old = window
                window = next
                if (!old.isEmpty()) for (k in old) if (k !in next && k < parsed.lineCount) {
                    val o = parsed.lineStart(k); LiveStyler.clear(s, o, o + parsed.lineText(k).length)
                }
                val entering = next.filter { it !in old }
                if (entering.isNotEmpty()) restyleNow(entering.first()..entering.last())
            }
        }
    }

    /**
     * Runs [change] (which may change the height of lines above the viewport) keeping the first
     * visible character where it is. [shift] is how far that character moves in the text (text
     * put in or taken out above it, as the window moves).
     */
    private inline fun keepingViewport(shift: Int = 0, change: () -> Unit) {
        val l = layout
        if (l == null) { change(); return }
        val top = viewportTop
        val firstVisibleLayoutLine = l.getLineForVertical((top - totalPaddingTop).coerceAtLeast(0))
        val anchor = l.getLineStart(firstVisibleLayoutLine)
        val anchorDy = l.getLineTop(firstVisibleLayoutLine) - top
        change()
        val l2 = layout ?: return
        val newTop = l2.getLineTop(l2.getLineForOffset((anchor + shift).coerceIn(0, length())))
        if (newTop - anchorDy != top) scrollViewportTo(newTop - anchorDy)
    }

    // ----- the window onto a long note -----

    /** Checks the window after the next message (scrolling and typing call this often; it runs once). */
    private fun scheduleFollowDoc() {
        if (!windowed || followDocPosted) return
        followDocPosted = true
        post { followDocPosted = false; followDoc() }
    }

    /**
     * Grows the window towards what is on screen and the cursor when either nears its edge, and
     * trims it back (away from both) once it is larger than [NoteWindow.MAX]. Never during a
     * keystroke. One piece of work a frame: a chunk of about [NoteWindow.CHUNK] characters, or a
     * trim; what is left waits for the next frame (four chunks and a trim in one made a 200 ms
     * pause). Only when the screen would otherwise show the window's end is more done at once.
     */
    internal fun followDoc() {
        if (!windowed || internal > 0 || pending != null || group != null || shifting) return
        layout ?: return
        val before = winStart to length()
        var more = false
        traced("live.followWindow") {
            val screen = viewportHeight.coerceAtLeast(1)
            val edge = (screen * 3) / 2
            // Bring in what is above while the top of the window is less than a screen and a half above the viewport.
            fun needsAbove(room: Int): Boolean {
                if (head.isEmpty()) return false
                val selA = minOf(selectionStart, selectionEnd).coerceAtLeast(0)
                return viewportTop - totalPaddingTop <= room || selA <= EDGE_CHARS
            }
            fun needsBelow(room: Int): Boolean {
                if (tail.isEmpty()) return false
                val l2 = layout ?: return false
                val selB = maxOf(selectionStart, selectionEnd).coerceAtLeast(0)
                return l2.height - (viewportTop - totalPaddingTop + screen) <= room || length() - selB <= EDGE_CHARS
            }
            var grew = false
            if (needsAbove(edge)) {
                prepend(); grew = true
                var steps = 1
                while (steps < 4 && head.isNotEmpty() && viewportTop - totalPaddingTop <= 0) { prepend(); steps++ }
            } else if (needsBelow(edge)) {
                append(); grew = true
                var steps = 1
                while (steps < 4 && tail.isNotEmpty() && (layout?.height ?: Int.MAX_VALUE) - (viewportTop - totalPaddingTop + screen) <= 0) { append(); steps++ }
            }
            if (!grew && length() > NoteWindow.MAX) traced("live.trim") { trim() }
            more = needsAbove(edge) || needsBelow(edge) || (grew && length() > NoteWindow.MAX)
        }
        val moved = before != (winStart to length())
        if (moved) linesMoved()
        // Only after something was done, so a check that can't help never asks for itself again.
        if (more && moved && !followDocPosted) {
            followDocPosted = true
            postOnAnimation { followDocPosted = false; followDoc() }
        }
    }

    /** The window's text from [protectFrom] to [protectTo] (what is on screen and the selection) stays; the rest beyond MAX goes. */
    private fun trim() {
        val l = layout ?: return
        val top = (viewportTop - totalPaddingTop).coerceAtLeast(0)
        val visA = l.getLineStart(l.getLineForVertical(top))
        val visB = l.getLineEnd(l.getLineForVertical(top + viewportHeight))
        val selA = minOf(selectionStart, selectionEnd).coerceAtLeast(0); val selB = maxOf(selectionStart, selectionEnd).coerceAtLeast(0)
        var keepFrom = (minOf(visA, selA) - NoteWindow.KEEP).coerceAtLeast(0)
        var keepTo = (maxOf(visB, selB) + NoteWindow.KEEP).coerceAtMost(length())
        if (keepTo - keepFrom > NoteWindow.MAX) {
            // Scrolled far from the cursor: keep what is on screen, and the cursor comes to the top of it.
            keepFrom = (visA - NoteWindow.KEEP).coerceAtLeast(0); keepTo = (visB + NoteWindow.KEEP).coerceAtMost(length())
            if (selA < keepFrom || selB > keepTo) setSelection(visA)
        }
        val excess = length() - NoteWindow.MAX
        if (excess <= 0) return
        // The far side first: whichever has more to spare.
        val topSpare = keepFrom; val bottomSpare = length() - keepTo
        if (topSpare >= bottomSpare) {
            trimTop(minOf(keepFrom, excess))
            if (length() > NoteWindow.MAX) trimBottom(length() - minOf(length() - keepTo, length() - NoteWindow.MAX))
        } else {
            trimBottom(length() - minOf(length() - keepTo, excess))
            if (length() > NoteWindow.MAX) trimTop(minOf(keepFrom, length() - NoteWindow.MAX))
        }
    }

    /** Runs a window move: the view's text changes but the note doesn't, so nothing is recorded or reported. */
    private inline fun shiftWindow(change: () -> Unit) {
        val selA = selectionStart; val selB = selectionEnd
        val before = length()
        val version = textVersion
        internal++; shifting = true
        try { change() } finally { shifting = false; internal-- }
        // The selection moved with its text; what was reported (in the note's offsets) still holds.
        if (reportedVersion == version) {
            reportedVersion = textVersion
            if (selA >= 0) { reportedStart += selectionStart - selA; reportedEnd += selectionEnd - selB }
        }
        if (length() != before) { placeMarks(); updateFocus() }
    }

    /** Takes about a chunk from the end of the text before the window into the window's start. */
    private fun prepend() = traced("live.prepend") {
        val cut = NoteWindow.startAtOrBefore(head, head.length - NoteWindow.CHUNK)
        val chunk = head.substring(cut)
        if (chunk.isEmpty()) return@traced
        val e = editableText ?: return@traced
        val firstLine = if (parsed.lineCount > 0) parsed.lineText(0).length else 0
        shiftWindow {
            // The old first line is restyled below, as it now has a line before it.
            quietly { LiveStyler.clear(e, 0, firstLine) }
            keepingViewport(shift = chunk.length) {
                traced("live.prepend.insert") { e.insert(0, chunk) }
                head = head.substring(0, cut)
                traced("live.prepend.settle") { settleHost() }
            }
        }
        val added = chunk.count { it == '\n' }
        traced("live.prepend.parse") { parsed.applyEdit(0, 0, chunk, text) }
        window = if (window.isEmpty()) IntRange.EMPTY else (window.first + added)..(window.last + added)
        if (!cursorLines.isEmpty()) cursorLines = (cursorLines.first + added)..(cursorLines.last + added)
        if (!cursorBlock.isEmpty()) cursorBlock = (cursorBlock.first + added)..(cursorBlock.last + added)
        val oldFront = fmLines
        findFrontMatter()
        echoLine = titleEchoLine()
        traced("live.prepend.restyle") { keepingViewport { restyle(added..added); if (echoLine >= 0) restyle(echoLine..echoLine); if (fmLines != oldFront) restyle(fmLines) } }
    }

    /** Takes about a chunk from the start of the text after the window onto the window's end. */
    private fun append() = traced("live.append") {
        val cut = NoteWindow.endAtOrAfter(tail, NoteWindow.CHUNK)
        val chunk = tail.substring(0, cut)
        if (chunk.isEmpty()) return@traced
        val e = editableText ?: return@traced
        val at = e.length
        val oldLast = parsed.lineCount - 1
        shiftWindow {
            e.insert(at, chunk)
            tail = tail.substring(cut)
            settleHost()
        }
        parsed.applyEdit(at, 0, chunk, text)
        // The old last line now has a line after it.
        if (oldLast >= 0) restyle(oldLast..oldLast)
    }

    /** Hands the window's first [upTo] characters (to a paragraph start) back to the text before it. */
    private fun trimTop(upTo: Int) {
        if (upTo <= 0) return
        val w = windowString()
        val cut = NoteWindow.startAtOrBefore(w, upTo)
        if (cut <= 0) return
        val e = editableText ?: return
        val removedLines = parsed.lineAt(cut)
        shiftWindow {
            keepingViewport(shift = -cut) {
                e.delete(0, cut)
                head += w.substring(0, cut)
                settleHost()
            }
        }
        parsed.applyEdit(0, cut, "", text)
        fun moved(r: IntRange): IntRange = if (r.isEmpty() || r.last < removedLines) IntRange.EMPTY else (r.first - removedLines).coerceAtLeast(0)..(r.last - removedLines)
        window = moved(window); cursorLines = moved(cursorLines); cursorBlock = moved(cursorBlock)
        findFrontMatter()
        echoLine = titleEchoLine()
    }

    /** Hands the window's text from [from] (a line's end) on back to the text after it. */
    private fun trimBottom(from: Int) {
        if (from >= length()) return
        val w = windowString()
        val cut = NoteWindow.endAtOrAfter(w, from)
        if (cut >= w.length) return
        val e = editableText ?: return
        shiftWindow {
            e.delete(cut, w.length)
            tail = w.substring(cut) + tail
            settleHost()
        }
        parsed.applyEdit(cut, w.length - cut, "", text)
        val last = parsed.lineCount - 1
        fun clip(r: IntRange): IntRange = if (r.isEmpty() || r.first > last) IntRange.EMPTY else r.first..minOf(r.last, last)
        window = clip(window); cursorLines = clip(cursorLines); cursorBlock = clip(cursorBlock)
    }

    /**
     * Lays the scroll host out now, after the text's height changed a lot (a window move), so a
     * scroll to keep the viewport isn't cut short by the height it had before.
     */
    private fun settleHost() {
        val h = scrollHost ?: return
        if (h.width <= 0 || h.height <= 0) return
        h.measure(android.view.View.MeasureSpec.makeMeasureSpec(h.width, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h.height, android.view.View.MeasureSpec.EXACTLY))
        h.layout(h.left, h.top, h.right, h.bottom)
    }

    override fun onScrollChanged(horiz: Int, vert: Int, oldHoriz: Int, oldVert: Int) {
        super.onScrollChanged(horiz, vert, oldHoriz, oldVert)
        if (scrollHost == null) onViewportScrolled()
    }
    private var followingViewport = false

    private fun restyle(lines: IntRange) {
        theme ?: return
        if (lines.isEmpty()) return
        quietly { restyleNow(lines) }
    }

    /**
     * Runs [change] (span changes only) telling the layout once, for the stretch it touched,
     * rather than once per span (see [LiveEditable]); the view is re-measured if that changed its height.
     */
    private inline fun <T> quietly(change: () -> T): T {
        val e = editableText as? LiveEditable ?: return change()
        val h = layout?.height
        val r = e.quietly(change)
        if (layout?.height != h) requestLayout()
        invalidate()
        return r
    }

    private fun restyleNow(lines: IntRange) {
        val t = theme ?: return
        val s = editableText as? Spannable ?: return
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
            LiveStyler.style(s, o, len, parsed.line(k), k in cursorLines || k in cursorBlock, t, blockKind(k - 1), blockKind(k + 1), imageSpan, echo = k == echoLine, sel = relSel(k), front = frontLine(k))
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
        // Only the note's own first lines can echo the title, and the window doesn't start there.
        if (head.isNotEmpty()) return -1
        val n = parsed.lineCount
        if (n == 0) return -1
        var k = 0
        if (!fmLines.isEmpty()) k = fmLines.last + 1
        else if (parsed.lineText(0).trim() == "---") {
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

    /** Finds the leading front matter in the window (only if the window starts the note) and counts its properties. */
    private fun findFrontMatter() {
        fmLines = IntRange.EMPTY; propertyCount = 0; frontAllShown = false
        val n = parsed.lineCount
        if (head.isNotEmpty() || n < 2 || parsed.lineText(0).trimEnd() != "---") return
        var chars = 4
        var count = 0
        var allShown = frontKeysShown.isNotEmpty()
        for (k in 1 until minOf(n, FRONT_MATTER_LINES)) {
            val line = parsed.lineText(k)
            if (line.trimEnd() == "---") { fmLines = 0..k; propertyCount = count; frontAllShown = allShown && count > 0; return }
            // Only settings fold: a note opening with a rule, some prose and another rule is prose.
            when {
                line.isBlank() -> Unit
                // A list's items or a comment: kept, but nothing the header shows.
                line[0].isWhitespace() || line.startsWith("#") || line.startsWith("- ") -> allShown = false
                PROPERTY_LINE.containsMatchIn(line) -> { count++; if (line.substringBefore(':').trim().lowercase() !in frontKeysShown) allShown = false }
                else -> return
            }
            chars += line.length + 1
            if (chars > com.daffyderp.rhylotic.core.model.Markdown.FRONT_MATTER_REACH) return
        }
    }

    /** Whether the front matter is folded: the cursor (with the text focused) is outside it. */
    private fun frontFolded(): Boolean = cursorLines.isEmpty() || cursorLines.last < fmLines.first || cursorLines.first > fmLines.last

    /** How line [k] is drawn if it is in the front matter, else null. */
    private fun frontLine(k: Int): FrontLine? {
        if (fmLines.isEmpty() || k !in fmLines) return null
        return when {
            frontFolded() -> if (k == fmLines.first && !frontAllShown) FrontLine.Summary(propertiesLabel(propertyCount)) else FrontLine.Hidden
            k == fmLines.first || k == fmLines.last -> FrontLine.Fence
            else -> FrontLine.Open
        }
    }

    /** After an edit: the block found again, and restyled where it grew, shrank or its count changed. */
    private fun refreshFrontMatter() {
        val old = fmLines; val oldCount = propertyCount; val oldAll = frontAllShown
        findFrontMatter()
        if (old == fmLines && oldCount == propertyCount && oldAll == frontAllShown) return
        if (!old.isEmpty()) restyle(old.first..minOf(old.last, parsed.lineCount - 1))
        if (!fmLines.isEmpty()) restyle(fmLines)
    }

    /**
     * Where the words start after a folded front matter (the first line after its closing `---`),
     * in the window's offsets, or -1 when there is none or it is open: typing never lands in it.
     */
    private fun foldEnd(): Int {
        if (fmLines.isEmpty() || !frontFolded() || fmLines.last + 1 >= parsed.lineCount) return -1
        return parsed.lineStart(fmLines.last + 1)
    }

    /** For tests: the front matter's lines, and whether it is folded now. */
    internal val frontMatterForTest: IntRange get() = fmLines
    internal val frontFoldedForTest: Boolean get() = !fmLines.isEmpty() && frontFolded()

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

    /**
     * One run of revealed marks (see [GhostSpan]: marks touching end to end on one visual line, such
     * as `**` or `**==` between two elements) as the editor draws it. The marks take no room, so all
     * the run's offsets sit at one x, [x]; the run is split there into the text drawn left of it,
     * [left] (ending at [leftX]), and right of it, [right] (from [rightX]), on [baseline].
     *
     * Where it splits follows the caret: with the caret (or a selection's end) in the run, the marks
     * before it are drawn left of it and the rest right of it, so whether the caret is before a
     * mark, between its characters or after it can be seen, though the layout gives all of them one
     * x. Otherwise each mark sits over its own element's edge: an opening mark over the start of
     * the words, a closing mark over their end.
     */
    internal class GhostRun(val start: Int, val end: Int, val x: Float, val left: String, val leftX: Float, val right: String, val rightX: Float, val baseline: Float, val textSize: Float) {
        internal var line = 0; internal var editing = false; internal var from = 0f; internal var to = 0f
        internal var color = 0; internal var face: android.graphics.Typeface? = null
    }

    private val ghostPaint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val ghostMeasure = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val ghostInk = android.graphics.Rect()
    private val boldFaces = HashMap<android.graphics.Typeface?, android.graphics.Typeface>()
    /** Marks are drawn in the bold cut of their words' face: small as they are, a regular `*` or `` ` `` is a speck. */
    private fun boldOf(face: android.graphics.Typeface?) = boldFaces.getOrPut(face) { android.graphics.Typeface.create(face ?: android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD) }

    /** The cursor lines' revealed marks, laid out for drawing (in the view's content coordinates, as [onDraw] draws). */
    private fun ghostRuns(l: android.text.Layout, draw: android.graphics.Canvas? = null): List<GhostRun> {
        val s = editableText ?: return emptyList()
        val out = ArrayList<GhostRun>()
        val d = resources.displayMetrics.density
        // Marks may reach into the page margins, never past the view's edges.
        val minX = scrollX + 2f * d; val maxX = if (width <= 0) Float.MAX_VALUE else scrollX + width - 2f * d
        for (k in cursorLines) {
            if (k !in 0 until parsed.lineCount) continue
            val o = parsed.lineStart(k); val e = (o + parsed.lineText(k).length).coerceAtMost(s.length)
            if (o > e) continue
            val spans = s.getSpans(o, e, GhostSpan::class.java).filter { s.getSpanEnd(it) > s.getSpanStart(it) }.sortedBy { s.getSpanStart(it) }
            var i = 0
            while (i < spans.size) {
                val a = s.getSpanStart(spans[i])
                val line = l.getLineForOffset(a)
                var j = i + 1
                while (j < spans.size && s.getSpanStart(spans[j]) == s.getSpanEnd(spans[j - 1]) && l.getLineForOffset(s.getSpanStart(spans[j])) == line) j++
                val run = spans.subList(i, j)
                val b = s.getSpanEnd(run.last())
                i = j
                // Where the run splits: at the caret (or a selection's end) if it is in the run, else
                // after its closing marks, so each mark sits over its own element's edge.
                val selS = selectionStart; val selE = selectionEnd
                val editing = selE in a..b || selS in a..b
                val q = when {
                    selE in a..b -> selE
                    selS in a..b -> selS
                    else -> run.filter { !it.opening }.maxOfOrNull { s.getSpanEnd(it) } ?: a
                }
                // Away from the caret a long mark (a link's `](url)`, an alias's `[[Page|`) is drawn
                // short, `](…)`; with the caret in it, whole, so the place being edited can be seen.
                fun shown(from: Int, to: Int): String = buildString {
                    for (sp in run) {
                        val x0 = maxOf(from, s.getSpanStart(sp)); val x1 = minOf(to, s.getSpanEnd(sp))
                        if (x1 <= x0) continue
                        val t = s.subSequence(x0, x1).toString()
                        append(if (!editing && t.length > GHOST_LONG) t.take(2) + "\u2026" + t.last() else t)
                    }
                }
                var left = shown(a, q); var right = shown(q, b)
                val first = run.first()
                val size = if (first.size > 0f) first.size else textSize
                ghostMeasure.textSize = size; ghostMeasure.typeface = first.face
                ghostMeasure.getTextBounds("H", 0, 1, ghostInk)
                val y = l.getLineBaseline(line) + totalPaddingTop + first.shift
                val cap = -ghostInk.top
                ghostPaint.textSize = size * GHOST_EM; ghostPaint.typeface = boldOf(first.face); ghostPaint.color = first.color
                val whole = left + right
                ghostPaint.getTextBounds(whole, 0, whole.length, ghostInk)
                // The marks' ink centred in the leading between this line's capitals and the line above.
                var baseline = y - cap - size * GHOST_RAISE_EM - (ghostInk.top + ghostInk.bottom) / 2f
                if (baseline + ghostInk.top < 0f) baseline = -ghostInk.top.toFloat()
                val x = l.getPrimaryHorizontal(a) + totalPaddingLeft
                val gap = maxOf(1.5f * d, size * 0.05f)
                // Where a mark would still run off the page it is cut short there, never moved over the caret.
                left = fitGhost(left, x - gap - minX, keepEnd = true)
                right = fitGhost(right, maxX - x - gap, keepEnd = false)
                val leftX = x - gap
                val rightX = x + gap
                out += GhostRun(a, b, x, left, leftX, right, rightX, baseline, ghostPaint.textSize).also {
                    it.line = line; it.editing = editing; it.color = first.color; it.face = ghostPaint.typeface
                    it.from = if (left.isEmpty()) rightX else leftX - ghostPaint.measureText(left)
                    it.to = if (right.isEmpty()) leftX else rightX + ghostPaint.measureText(right)
                }
            }
        }
        // The run the caret is in is drawn whole; any other on its line that it would run into (a
        // link's `[` while its `(url)` is being edited) waits until the caret leaves.
        val kept = out.filter { r -> r.editing || out.none { e -> e !== r && e.editing && e.line == r.line && e.from < r.to && r.from < e.to } }
        if (draw != null) for (r in kept) {
            ghostPaint.textSize = r.textSize; ghostPaint.typeface = r.face; ghostPaint.color = r.color
            if (r.left.isNotEmpty()) draw.drawText(r.left, r.leftX - ghostPaint.measureText(r.left), r.baseline, ghostPaint)
            if (r.right.isNotEmpty()) draw.drawText(r.right, r.rightX, r.baseline, ghostPaint)
        }
        return kept
    }

    /** [t] in [ghostPaint], cut to [room] px with an ellipsis at its far end (keeping its end if [keepEnd]). */
    private fun fitGhost(t: String, room: Float, keepEnd: Boolean): String {
        if (t.isEmpty() || ghostPaint.measureText(t) <= room) return t
        val avail = room - ghostPaint.measureText("\u2026")
        if (avail <= 0f) return ""
        val n = ghostPaint.breakText(t, !keepEnd, avail, null)
        return if (keepEnd) "\u2026" + t.takeLast(n) else t.take(n) + "\u2026"
    }

    /** The cursor's revealed marks, small and raised over the words' edges (see [GhostSpan], [GhostRun]). */
    private fun drawGhostMarks(canvas: android.graphics.Canvas, l: android.text.Layout) { ghostRuns(l, canvas) }

    /** For tests: the revealed marks as drawn now. */
    internal val ghostMarksForTest: List<GhostRun> get() = layout?.let { ghostRuns(it) } ?: emptyList()

    override fun getDefaultMovementMethod(): android.text.method.MovementMethod = MarkStepping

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
        val wasFolded = !fmLines.isEmpty() && frontFolded()
        holdingCursorLine {
            cursorLines = now
            cursorBlock = block
            // The cursor came into the front matter (or left it): the whole block opens (or folds).
            if (!fmLines.isEmpty() && wasFolded != frontFolded()) restyle(fmLines)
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
        quietly { for (k in cursorLines) {
            if (k !in window || k !in 0 until parsed.lineCount) continue
            val o = parsed.lineStart(k); val len = parsed.lineText(k).length
            if (o + len > s.length) continue
            relSel(k)?.let { LiveStyler.reveal(s, o, len, parsed.line(k), it, t) }
        } }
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
        if (allSelected && (minOf(selStart, selEnd) != 0 || maxOf(selStart, selEnd) != length())) allSelected = false
        scheduleFollowDoc()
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
        traced("live.onFocusChanged") {
            super.onFocusChanged(focused, direction, previouslyFocusedRect)
            if (theme != null) refreshCursorLines(force = false)
        }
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

    /** Paints find matches (ranges in the note); [current] gets the stronger colour. */
    fun setMatches(ranges: List<IntRange>, current: Int) {
        theme ?: return
        editableText ?: return
        if (ranges == matches && current == currentMatch && (ranges.isEmpty() || matchSpans.isNotEmpty())) return
        matches = ranges; currentMatch = current
        paintMatches()
        ranges.getOrNull(current)?.let { r -> post { (r.first - winStart).takeIf { it in 0..length() }?.let { bringPointIntoView(it) } } }
    }

    /** Find's matches that fall in the window, painted. */
    private fun paintMatches() {
        val t = theme ?: return
        val s = editableText ?: return
        matchSpans.forEach { s.removeSpan(it) }; matchSpans.clear()
        val ws = winStart; val n = s.length
        matches.forEachIndexed { i, r ->
            val a = r.first - ws; val b = r.last + 1 - ws
            if (a >= 0 && b <= n && a < b) MatchSpan(if (i == currentMatch) t.matchCurrent else t.match).also { m -> matchSpans += m; s.setSpan(m, a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        }
    }

    /** Margin comments: each (id, range in the note) gets a wash over its words and a mark in the margin by its first line. */
    fun setComments(list: List<Pair<Long, IntRange>>) {
        theme ?: return
        editableText ?: return
        if (list == comments && (list.isEmpty() || commentSpans.isNotEmpty())) return
        comments = list
        paintComments()
        invalidate()
    }

    private fun paintComments() {
        val t = theme ?: return
        val s = editableText ?: return
        commentSpans.forEach { s.removeSpan(it) }; commentSpans.clear()
        val ws = winStart; val n = s.length
        for ((_, r) in comments) {
            val a = r.first - ws; val b = r.last + 1 - ws
            if (a >= 0 && b <= n && a < b) CommentSpan(t.comment).also { c -> commentSpans += c; s.setSpan(c, a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        }
    }

    /** Find's and comments' marks painted afresh (the window's text was replaced or moved). */
    private fun placeMarks() {
        if (matches.isNotEmpty() || matchSpans.isNotEmpty()) paintMatches()
        if (comments.isNotEmpty() || commentSpans.isNotEmpty()) paintComments()
    }

    private var roomSpan: RoomBelowSpan? = null

    /**
     * Keeps [px] of room under the paragraph holding [at] (null: none), for a row of controls the
     * parent draws there ([roomTop]); the room moves with the text as it is edited.
     */
    fun setRoomBelow(atInNote: Int?, px: Int) {
        val s = editableText ?: return
        val at = atInNote?.let { it - winStart }?.takeIf { it >= 0 }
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
        traced("live.onDraw") { super.onDraw(canvas) }
        val l = layout ?: return
        val t = theme ?: return
        drawHangingMarks(canvas, l)
        drawGhostMarks(canvas, l)
        if (comments.isEmpty()) return
        // A short gilt rule in the margin beside each commented line, like a pencil mark.
        markPaint.color = t.commentMark
        val d = resources.displayMetrics.density
        val x = totalPaddingLeft - 10f * d
        val ws = winStart
        for ((_, r) in comments) {
            val first = r.first - ws
            if (first < 0 || first > text.length) continue
            val line = l.getLineForOffset(first)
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
            val first = r.first - winStart
            if (first < 0 || first > text.length) continue
            val line = l.getLineForOffset(first)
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
        traced("live.onSizeChanged") { super.onSizeChanged(w, h, oldw, oldh) }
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
        traced("live.onMeasure") { super.onMeasure(widthMeasureSpec, heightMeasureSpec) }
    }

    override fun onInitializeAccessibilityNodeInfo(info: android.view.accessibility.AccessibilityNodeInfo) {
        traced("live.a11yNodeInfo") { super.onInitializeAccessibilityNodeInfo(info) }
    }

    override fun onPopulateAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent) {
        traced("live.a11yEvent") { super.onPopulateAccessibilityEvent(event) }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        traced("live.onLayout") { super.onLayout(changed, left, top, right, bottom) }
        if (revealCaretAfterLayout) {
            revealCaretAfterLayout = false
            // The cursor's line was past the old bottom, where the host couldn't scroll to it.
            if (hasFocus()) post { if (selectionStart >= 0) bringPointIntoView(selectionStart) }
        }
        if (revealCaretOnLayout && layout != null && width > 0) {
            revealCaretOnLayout = false
            post { keepCursorCentred(animate = false); if (scrollHost != null) onViewportScrolled() else scheduleFollowDoc() }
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
     * Glides the line holding [offset] (in the note) to just under the top of the view (outline jumps). Only
     * scrolls: the caller sets the selection through the editor's value, so a selection change
     * here can never race an edit that is still on its way in.
     */
    fun revealNearTop(offset: Int) {
        post {
            val at = (offset - winStart).coerceIn(0, text.length)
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

    /**
     * Backspace and forward delete take a revealed mark's characters one at a time, as the arrow
     * keys step through them ([MarkStepping]): the platform deletes a zero-width span whole, which
     * would take a link's whole `](url)` with one key.
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_ESCAPE && onEscape?.invoke() == true) return true
        if ((keyCode == KeyEvent.KEYCODE_DEL || keyCode == KeyEvent.KEYCODE_FORWARD_DEL) && event.hasNoModifiers()) {
            val s = editableText
            val at = selectionStart
            if (s != null && at >= 0 && at == selectionEnd) {
                val c = if (keyCode == KeyEvent.KEYCODE_DEL) at - 1 else at // the character deleted
                if (c in 0 until s.length && s.getSpans(c, c + 1, GhostSpan::class.java).any { s.getSpanStart(it) <= c && s.getSpanEnd(it) > c }) {
                    s.delete(c, c + 1)
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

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


    /**
     * "Select all", Copy and Cut in a long note: the window holds only part of it, so select all
     * selects the window and remembers that the whole note was meant; copying copies the whole
     * note, and cutting (or typing over it) replaces the whole note.
     */
    override fun onTextContextMenuItem(id: Int): Boolean {
        if (!windowed) return super.onTextContextMenuItem(id)
        when (id) {
            android.R.id.selectAll -> { setSelection(0, length()); allSelected = true; return true }
            android.R.id.copy, android.R.id.cut -> if (allSelected && minOf(selectionStart, selectionEnd) == 0 && maxOf(selectionStart, selectionEnd) == length()) {
                val clip = context.getSystemService(android.content.ClipboardManager::class.java)
                clip?.setPrimaryClip(android.content.ClipData.newPlainText(null, textString()))
                if (id == android.R.id.cut) editableText.replace(0, length(), "")
                return true
            }
        }
        return super.onTextContextMenuItem(id)
    }

    override fun onAttachedToWindow() { traced("live.onAttached") { super.onAttachedToWindow() }; attached += this }
    override fun onDetachedFromWindow() { attached -= this; super.onDetachedFromWindow() }

    /**
     * The platform's arrow keys, but through revealed marks one character at a time: they take no
     * room, and the platform jumps over a zero-width span in one step, which would leave no way to
     * put the caret between `**` and a word, or inside a link's `(url)`, from the keyboard.
     */
    private object MarkStepping : android.text.method.ArrowKeyMovementMethod() {
        override fun left(widget: android.widget.TextView, buffer: Spannable): Boolean = step(buffer, -1) || super.left(widget, buffer)
        override fun right(widget: android.widget.TextView, buffer: Spannable): Boolean = step(buffer, 1) || super.right(widget, buffer)
        private fun step(buffer: Spannable, dir: Int): Boolean {
            val selecting = android.text.method.MetaKeyKeyListener.getMetaState(buffer, KeyEvent.META_SHIFT_ON) == 1 ||
                android.text.method.MetaKeyKeyListener.getMetaState(buffer, META_SELECTING) != 0
            val st = android.text.Selection.getSelectionStart(buffer); val en = android.text.Selection.getSelectionEnd(buffer)
            if (en < 0 || (!selecting && st != en)) return false
            val c = if (dir > 0) en else en - 1 // the character crossed
            if (c < 0 || c >= buffer.length) return false
            if (buffer.getSpans(c, c + 1, GhostSpan::class.java).none { buffer.getSpanStart(it) <= c && buffer.getSpanEnd(it) > c }) return false
            if (selecting) android.text.Selection.extendSelection(buffer, en + dir) else android.text.Selection.setSelection(buffer, en + dir)
            return true
        }
    }

    companion object {
        private const val COMMENT_ITEM = 0x52_43
        /** The platform's (hidden) meta state for a selection being extended with the arrow keys. */
        private const val META_SELECTING = 0x800
        /** Revealed marks are drawn at this fraction of their words' size, their ink centred this far (in that size) above the capitals. */
        const val GHOST_EM = 0.72f
        const val GHOST_RAISE_EM = 0.32f
        /** Marks longer than this are drawn short (`](…)`) while the caret is elsewhere in their element. */
        const val GHOST_LONG = 4
        /** Front matter is looked for only this many lines down (and [com.daffyderp.rhylotic.core.model.Markdown.FRONT_MATTER_REACH] characters). */
        private const val FRONT_MATTER_LINES = 200
        /** A property line (`status: Draft`), as Props reads one. */
        private val PROPERTY_LINE = Regex("""^[^\s:#][^:]*:""")
        /** The folded front matter's line: "Properties · 7". */
        internal fun propertiesLabel(n: Int): String = if (n == 0) "Properties" else "Properties \u00B7 $n"
        /** Lines styled beyond the viewport on each side; a long note carries spans only here. */
        private const val WINDOW_MARGIN = 160
        /** The window grows when the cursor comes within this many characters of its edge. */
        private const val EDGE_CHARS = 2_000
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

/** The writing tools in the text selection menu (beside Cut, Copy, Paste and Comment). */
enum class SelectionAction(val id: Int, val label: String) {
    FORMAT(0x53_01, "Format"),
    LINK(0x53_02, "Link to a note"),
    TASK(0x53_03, "Make it a task"),
    COPY_MARKDOWN(0x53_04, "Copy as Markdown"),
    SEARCH(0x53_05, "Search for it"),
    LOOK_UP(0x53_06, "Look up"),
}
