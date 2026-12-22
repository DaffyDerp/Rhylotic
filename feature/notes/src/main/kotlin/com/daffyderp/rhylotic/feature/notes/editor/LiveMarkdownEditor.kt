package com.daffyderp.rhylotic.feature.notes.editor

import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyFeatures
import com.daffyderp.rhylotic.core.designsystem.RhyFonts
import com.daffyderp.rhylotic.core.designsystem.highlightWash

/**
 * The live-preview Markdown editor as a composable, speaking [TextFieldValue] so screens can use
 * it like a text field. Colours, faces and sizes come from the Rhylotic theme and the reading
 * font the person chose.
 *
 * [historyKey] names the note: its undo history is loaded from [loadHistory] when it changes and
 * handed to [saveHistory] (on a background thread) when the app is stopped and when the editor
 * leaves, so undo survives closing the app, even by swiping it away.
 */
@Composable
fun LiveMarkdownEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Called just before [onValueChange] when the text changed in the view (typing, undo): the
     * edits that made the new text from the old one, in order, and the new text. Lets marks kept
     * outside (find's highlights) move with the text without comparing whole notes.
     */
    onEdits: ((edits: List<TextEdit>, text: String) -> Unit)? = null,
    hint: String = "",
    focusMode: Boolean = false,
    typewriter: Boolean = false,
    matches: List<IntRange> = emptyList(),
    currentMatch: Int = -1,
    historyKey: String? = null,
    loadHistory: (key: String, text: String) -> UndoHistory = { _, _ -> UndoHistory() },
    saveHistory: (key: String, history: UndoHistory, text: String) -> Unit = { _, _, _ -> },
    onLinkTap: ((target: String, wiki: Boolean) -> Unit)? = null,
    onShortcut: ((keyCode: Int, shift: Boolean) -> Boolean)? = null,
    /** Margin comments to show: (id, the words they are about). */
    comments: List<Pair<Long, IntRange>> = emptyList(),
    onCommentTap: ((Long) -> Unit)? = null,
    /** "Comment" in the selection menu; null hides it (locked notes). */
    onCommentRequest: (() -> Unit)? = null,
    /**
     * The picture file for an image line, by target (att:id); null shows image lines as text.
     * Pictures are decoded off the main thread for the page's width (see [Pictures]).
     */
    imageFile: ((target: String) -> java.io.File?)? = null,
    /** Told whether the view's own history has anything to undo or redo, whenever that changes. */
    onHistoryState: ((canUndo: Boolean, canRedo: Boolean) -> Unit)? = null,
    /** Page margins around the text, and room after its last line. */
    padding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(),
    /**
     * Content above the text (cover, title, tags) that scrolls with it. It lives in the same native
     * scroll container as the text, so the two move together in the same frame.
     */
    header: (@Composable () -> Unit)? = null,
    /**
     * A row of controls attached under the line holding this offset (the picture size picker on an
     * image line), null for none. The text makes room for it, so it covers no words, and it scrolls
     * with the text in the same frame. Needs a [header] (the shared scroll container).
     */
    accessoryAt: Int? = null,
    accessory: (@Composable () -> Unit)? = null,
    /** The note's title: an opening heading that repeats it is folded off the cursor line. */
    title: String? = null,
    /** Front-matter keys the screen shows elsewhere (the header's chips): see [LiveEditText.frontKeysShown]. */
    frontKeysShown: Set<String> = emptySet(),
    onView: (LiveEditText) -> Unit = {},
    /** Esc on a hardware keyboard: true if it put something away. */
    onEscape: (() -> Boolean)? = null,
    /** The selection menu's writing tools; null leaves the menu as the platform's (and Comment). */
    onSelectionAction: ((action: SelectionAction, start: Int, end: Int) -> Unit)? = null,
) {
    val theme = rememberLiveTheme()
    val latestChange = rememberUpdatedState(onValueChange)
    val latestEdits = rememberUpdatedState(onEdits)
    val latestValue = rememberUpdatedState(value)
    val latestLink = rememberUpdatedState(onLinkTap)
    val latestShortcut = rememberUpdatedState(onShortcut)
    val latestCommentTap = rememberUpdatedState(onCommentTap)
    val latestCommentRequest = rememberUpdatedState(onCommentRequest)
    val latestSave = rememberUpdatedState(saveHistory)
    val latestHistoryState = rememberUpdatedState(onHistoryState)
    val latestEscape = rememberUpdatedState(onEscape)
    val latestSelectionAction = rememberUpdatedState(onSelectionAction)
    val inspecting = androidx.compose.ui.platform.LocalInspectionMode.current
    val holder = remember { arrayOfNulls<LiveEditText>(1) }
    // The last value handed to the screen that hasn't come back yet. Two changes can fall in one frame
    // (Android's selection menu collapses the selection as it closes, and the page puts it back): the
    // second must be compared with the first, not with the value from before both.
    val told = remember { arrayOfNulls<TextFieldValue>(1) }
    val latestHeader = rememberUpdatedState(header)
    val latestAccessory = rememberUpdatedState(accessory)
    val accessoryHolder = remember { arrayOfNulls<android.view.View>(1) }
    val parentComposition = androidx.compose.runtime.rememberCompositionContext()
    val dir = androidx.compose.ui.platform.LocalLayoutDirection.current
    val density = LocalDensity.current
    val padPx = with(density) {
        intArrayOf(padding.calculateLeftPadding(dir).roundToPx(), padding.calculateTopPadding().roundToPx(), padding.calculateRightPadding(dir).roundToPx(), padding.calculateBottomPadding().roundToPx())
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx -> traced("live.factory", 0) {
            val v = LiveEditText(ctx)
            // A view id for UI Automator and the device journeys; with saving off, so Android never
            // restores an old copy of the text over the note's own state after a rotation.
            v.id = com.daffyderp.rhylotic.feature.notes.R.id.editor
            v.isSaveEnabled = false
            run {
                holder[0] = v
                v.theme = theme
                v.hint = hint
                // Before the first styling pass, so image lines are drawn as pictures from the start
                // (and at the page's real width: the margins are set first).
                v.imageFile = imageFile
                v.preview = inspecting
                v.setPadding(padPx[0], padPx[1], padPx[2], padPx[3])
                v.title = title
                v.frontKeysShown = frontKeysShown
                v.setMarkdown(value.text, value.selection.start, value.selection.end)
                v.onChange = { text, a, b ->
                    val cur = told[0] ?: latestValue.value
                    // Taken at every change, so edits made from outside never linger into the next one.
                    val edits = v.takeEdits()
                    if (cur.text != text && edits.isNotEmpty()) latestEdits.value?.invoke(edits, text)
                    if (cur.text != text || cur.selection.start != a || cur.selection.end != b) {
                        val now = TextFieldValue(text, TextRange(a.coerceAtLeast(0), b.coerceAtLeast(0)))
                        told[0] = now
                        latestChange.value(now)
                    }
                }
                v.onLinkTap = { t, w -> latestLink.value?.invoke(t, w) }
                v.onShortcut = { k, s -> latestShortcut.value?.invoke(k, s) == true }
                v.onCommentTap = { id -> latestCommentTap.value?.invoke(id) }
                v.onHistoryState = { u, r -> latestHistoryState.value?.invoke(u, r) }
                v.onEscape = { latestEscape.value?.invoke() == true }
                if (onSelectionAction != null) v.onSelectionAction = { a, s, e -> latestSelectionAction.value?.invoke(a, s, e) }
                onView(v)
            }
            if (header == null) return@traced v
            // Header and text in one scroll container: the header is a ComposeView sharing this composition's locals.
            val scroll = androidx.core.widget.NestedScrollView(ctx).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; clipToPadding = false }
            val column = android.widget.LinearLayout(ctx).apply { orientation = android.widget.LinearLayout.VERTICAL }
            val headerView = androidx.compose.ui.platform.ComposeView(ctx).apply {
                setParentCompositionContext(parentComposition)
                setContent { DeviceTags { latestHeader.value?.invoke() } }
            }
            column.addView(headerView, android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
            // The text, with the attached row (if any) laid over the room it keeps under its line.
            val page = android.widget.FrameLayout(ctx)
            page.addView(v, android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
            val accessoryView = androidx.compose.ui.platform.ComposeView(ctx).apply {
                setParentCompositionContext(parentComposition)
                setContent { DeviceTags { latestAccessory.value?.invoke() } }
                visibility = android.view.View.GONE
            }
            page.addView(accessoryView, android.widget.FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.TOP))
            accessoryHolder[0] = accessoryView
            // Its height is the room the text keeps; where the line is decides where it sits.
            fun place() {
                if (accessoryView.visibility != android.view.View.VISIBLE) return
                val top = v.roomTop() ?: return
                if (accessoryView.translationY != top.toFloat()) accessoryView.translationY = top.toFloat()
            }
            accessoryView.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
                if (accessoryView.visibility == android.view.View.VISIBLE) {
                    val at = accessoryView.tag as? Int
                    v.setRoomBelow(at, bottom - top)
                    place()
                }
            }
            v.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
            v.viewTreeObserver.addOnPreDrawListener { place(); true }
            v.onLinesMoved = { place() }
            column.addView(page, android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            scroll.addView(column, android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
            v.scrollHost = scroll
            scroll.setOnScrollChangeListener(androidx.core.widget.NestedScrollView.OnScrollChangeListener { _, _, _, _, _ -> v.onViewportScrolled() })
            scroll
        } },
        update = { root -> traced("live.update") {
            val v = (root as? LiveEditText) ?: holder[0]!!
            holder[0] = v
            told[0] = null
            if (v.theme != theme) v.theme = theme
            if (v.paddingLeft != padPx[0] || v.paddingTop != padPx[1] || v.paddingRight != padPx[2] || v.paddingBottom != padPx[3]) v.setPadding(padPx[0], padPx[1], padPx[2], padPx[3])
            v.focusMode = focusMode
            v.typewriter = typewriter
            v.title = title
            v.frontKeysShown = frontKeysShown
            val cur = v.textString()
            // Changes made outside the view (toolbar commands, templates, find and replace) arrive
            // as a new value: apply them as a minimal replacement so they are one undo step.
            if (cur != value.text) v.replaceWith(value.text, value.selection.start, value.selection.end)
            else if (v.docSelectionStart != value.selection.start || v.docSelectionEnd != value.selection.end) {
                if (value.selection.end <= cur.length) v.setDocSelection(value.selection.start, value.selection.end)
            }
            v.setMatches(matches, currentMatch)
            v.onCommentRequest = latestCommentRequest.value?.let { { latestCommentRequest.value?.invoke() } }
            v.setComments(comments)
            accessoryHolder[0]?.let { av ->
                val at = if (accessory != null) accessoryAt?.takeIf { it in 0..v.docLength } else null
                av.tag = at
                if (at == null) {
                    av.visibility = android.view.View.GONE
                    v.setRoomBelow(null, 0)
                } else {
                    av.visibility = android.view.View.VISIBLE
                    if (av.height > 0) v.setRoomBelow(at, av.height)
                    v.roomTop()?.let { av.translationY = it.toFloat() }
                }
            }
        } },
    )
    LaunchedEffect(historyKey) {
        val k = historyKey ?: return@LaunchedEffect
        holder[0]?.let { v -> v.history = traced("live.loadHistory") { loadHistory(k, v.textString()) } }
    }
    val latestKey = rememberUpdatedState(historyKey)
    /**
     * Hands a copy of the history, with the text it belongs to, to [saveHistory] off the main
     * thread. Only when that text is the value the screen has (and so the body it saves): history
     * saved against any other text would be thrown away on load.
     */
    fun persistHistory(k: String) {
        val v = holder[0] ?: return
        val text = v.textString()
        if (text != latestValue.value.text) return
        val history = v.history.copy()
        val save = latestSave.value
        HistoryWrites.scope.launch { save(k, history, text) }
    }
    // Swiping the app away from recents kills it without disposing anything: ON_STOP is the last
    // sure moment, and the screen saves the body then too, so the two always match.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { latestKey.value?.let(::persistHistory) }
    DisposableEffect(historyKey) {
        onDispose { historyKey?.let(::persistHistory) }
    }
}

/**
 * Undo histories are written one at a time, in order, off the main thread, and outlive the screen
 * that asked. Public only so tests can hold the queue (to land a write after a lock, say).
 */
object HistoryWrites {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
}

/** Builds the editor's theme from the current Rhylotic palette, reading style and font choice. */
@Composable
fun rememberLiveTheme(): LiveTheme {
    val p = Rhy.palette
    val reading = Rhy.type.reading
    val density = LocalDensity.current
    val resolver = LocalFontFamilyResolver.current
    val family = reading.fontFamily ?: RhyFonts.Literata
    val textPx = with(density) { reading.fontSize.toPx() }
    val lineHeight = with(density) { reading.lineHeight.toPx() } / textPx
    return remember(p, family, textPx, lineHeight) {
        val cache = HashMap<Triple<Int, Boolean, LiveTheme.Role>, Typeface>()
        fun face(weight: Int, italic: Boolean, role: LiveTheme.Role): Typeface = cache.getOrPut(Triple(weight, italic, role)) {
            val fam: FontFamily = when (role) {
                LiveTheme.Role.Mono -> RhyFonts.PlexMono
                LiveTheme.Role.Heading -> if (family == RhyFonts.Literata) RhyFonts.LiterataTitle else family
                LiveTheme.Role.Body -> family
                // A quote's hanging mark, in the display cut Read draws it in.
                LiveTheme.Role.Display -> RhyFonts.LiterataDisplay
            }
            (resolver.resolve(fam, FontWeight(weight), if (italic) FontStyle.Italic else FontStyle.Normal).value as? Typeface)
                ?: Typeface.create(Typeface.SERIF, if (weight >= 600) (if (italic) Typeface.BOLD_ITALIC else Typeface.BOLD) else if (italic) Typeface.ITALIC else Typeface.NORMAL)
        }
        LiveTheme(
            ink = p.ink.toArgb(), inkSoft = p.inkSoft.toArgb(), inkFaint = p.inkFaint.toArgb(),
            accent = p.accent.toArgb(), onAccent = p.onAccent.toArgb(), accentWash = p.accentWash.toArgb(),
            highlight = p.highlightWash("yellow").toArgb(), codeWell = p.sunken.toArgb(),
            match = p.giltWash.toArgb(), matchCurrent = p.gilt.copy(alpha = 0.55f).toArgb(),
            comment = p.giltWash.copy(alpha = 0.7f).toArgb(), commentMark = p.gilt.toArgb(),
            calloutNote = p.accentWash.copy(alpha = 0.6f).toArgb(), calloutWarning = p.dangerWash.toArgb(), calloutTip = p.forestWash.toArgb(),
            textSize = textPx, lineHeight = lineHeight,
            face = ::face,
            fontFeatures = RhyFeatures.READING,
            imageBrightness = p.imageBrightness,
            highlights = com.daffyderp.rhylotic.core.model.Highlights.NAMES.associateWith { p.highlightWash(it).toArgb() },
        )
    }
}

/**
 * The header and the attached row are Compose trees of their own inside the native page, so they
 * don't inherit the app root's setting that shows test tags as resource ids to the device journeys.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun DeviceTags(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(Modifier.semantics { testTagsAsResourceId = true }, propagateMinConstraints = true) { content() }
}
