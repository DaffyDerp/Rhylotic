package com.daffyderp.rhylotic.feature.notes.editor

import android.graphics.Typeface
import android.text.Spannable
import android.text.Spanned
import com.daffyderp.rhylotic.core.model.LiveMarkdown
import com.daffyderp.rhylotic.core.model.LiveMarkdown.Kind

/** Colours, faces and sizes for live preview, taken from the app theme by the Compose wrapper. */
data class LiveTheme(
    val ink: Int, val inkSoft: Int, val inkFaint: Int, val accent: Int, val onAccent: Int,
    val accentWash: Int, val highlight: Int, val codeWell: Int, val match: Int, val matchCurrent: Int,
    val calloutNote: Int, val calloutWarning: Int, val calloutTip: Int,
    /** Body text size in px. */
    val textSize: Float,
    /** Line height as a multiple of the text size. */
    val lineHeight: Float,
    /** Heading sizes relative to body, for levels 1–6: Read's (26 and 23 sp, small capitals at 14.5 sp, then italic 16 sp, against 17.5 sp). */
    val headingScale: FloatArray = floatArrayOf(26f / 17.5f, 23f / 17.5f, 14.5f / 17.5f, 16f / 17.5f, 16f / 17.5f, 16f / 17.5f),
    /** A cut of the reading face. [role] is Body, Heading or Mono. */
    val face: (weight: Int, italic: Boolean, role: Role) -> Typeface,
    /** OpenType features for running text (old-style figures, ligatures). */
    val fontFeatures: String = "",
    /** Margin comments: the wash over their words and the mark beside their line. */
    val comment: Int = 0,
    val commentMark: Int = 0,
    /** Pictures are drawn at this brightness (0.85 under Lamplight, so they don't glare). */
    val imageBrightness: Float = 1f,
    /** The named highlight colours (`<mark class="green">`) by name; `==marks==` use [highlight]. */
    val highlights: Map<String, Int> = emptyMap(),
) {
    /** Display is the large cut for ornaments (a quote's hanging mark), as Read draws them. */
    enum class Role { Body, Heading, Mono, Display }
}

/** Puts live-preview spans on one line of an editable. */
internal object LiveStyler {
    private const val FLAGS = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE

    /** Removes the spans this styler added to the line at [start] whose last character is before [end] (its newline). */
    fun clear(s: Spannable, start: Int, end: Int) {
        for (sp in s.getSpans(start, end, LiveMark::class.java)) {
            if (s.getSpanStart(sp) in start..end) s.removeSpan(sp)
        }
    }

    /**
     * The layout's line-spacing multiplier for [t] (the platform multiplies the font's own height,
     * not the size, so the editor works out the multiplier that gives the reading leading): spans
     * that set a line's height divide by it.
     */
    fun spacing(t: LiveTheme): Float {
        if (t === spacingFor) return spacingValue
        val p = android.text.TextPaint().apply { typeface = t.face(400, false, LiveTheme.Role.Body); textSize = t.textSize }
        val fm = p.fontMetricsInt
        val v = (t.lineHeight * t.textSize) / (fm.descent - fm.ascent).coerceAtLeast(1)
        spacingFor = t; spacingValue = v
        return v
    }
    private var spacingFor: LiveTheme? = null
    private var spacingValue = 1f

    /** One inline element (bold, a link, code…): its whole extent [start, end) with its marks, and the marks themselves. */
    class Element(val start: Int, val end: Int, val syntax: List<IntRange>) {
        /** True if mark [r] comes before the element's words (`**`, `[[`, `[^`), false if after (`**`, `](url)`, `]`). */
        fun opens(r: IntRange): Boolean = r.first + r.last + 1 < start + end
    }

    private val inlineKinds = setOf(Kind.Bold, Kind.Italic, Kind.Strike, Kind.Highlight, Kind.Underline, Kind.Code, Kind.WikiLink, Kind.Link, Kind.FootnoteRef)

    /**
     * The inline elements of [line] and the syntax that belongs to each: a span's marks are the
     * syntax ranges ending where it starts or starting where it ends (`**` either side of bold,
     * `[[` and `]]` round a link, `](url)` after a link's words). A footnote reference's `[^` and `]`
     * are inside its span. Syntax that belongs to no element is the line's block marker (`# `, `> `).
     */
    fun elements(line: LiveMarkdown.Line): List<Element> {
        val out = ArrayList<Element>(4)
        for (sp in line.spans) {
            if (sp.kind !in inlineKinds) continue
            val el = if (sp.kind == Kind.FootnoteRef) {
                if (sp.end - sp.start < 3) continue
                Element(sp.start, sp.end, listOf(sp.start until sp.start + 2, sp.end - 1 until sp.end))
            } else {
                val marks = line.syntax.filter { it.last + 1 == sp.start || it.first == sp.end }
                if (marks.isEmpty()) continue
                Element(minOf(sp.start, marks.minOf { it.first }), maxOf(sp.end, marks.maxOf { it.last + 1 }), marks)
            }
            // `***both***` is a bold and an italic span over the same words: one element.
            if (out.none { it.start == el.start && it.end == el.end }) out += el
        }
        return out
    }

    /** True if the selection [sel] (line-relative positions, first <= last) is inside or touching [el]. */
    fun touches(el: Element, sel: IntRange): Boolean = sel.first <= el.end && sel.last >= el.start

    /**
     * Styles the line at [o] (document offset) of length [len] using [line]. On the cursor line
     * ([editing]) the block marker (`# `, `> `, a list's `- `) stays visible but faint, and the
     * inline syntax of the elements the selection [sel] (line-relative) touches is revealed: still
     * taking no room ([GhostSpan], drawn raised by the editor), so revealing never re-wraps the
     * paragraph; every other element keeps its marks folded. With no [sel]
     * the whole cursor line's syntax shows. Off the cursor line all syntax is hidden. [prevBlock]/[nextBlock]
     * say what the neighbouring lines are, so blocks (fences, callouts, quotes) round their ends.
     * [echo] marks the note's opening heading when it repeats the title: off the cursor line it is
     * folded away entirely (see [styleEcho]); on it, it is an ordinary heading to edit.
     */
    fun style(s: Spannable, o: Int, len: Int, line: LiveMarkdown.Line, editing: Boolean, t: LiveTheme, prevBlock: Kind?, nextBlock: Kind?, image: ((com.daffyderp.rhylotic.core.model.ImageMarkup.Image) -> Any?)? = null, echo: Boolean = false, sel: IntRange? = null, front: FrontLine? = null) {
        val end = o + len
        if (front != null) { styleFront(s, o, len, front, t); return }
        if (echo && !editing && len > 0 && line.spans.any { it.kind == Kind.Heading }) { styleEcho(s, o, len, t); return }
        // An image on its own line, away from the cursor, is shown as the picture.
        if (!editing && image != null && len > 0 && line.spans.any { it.kind == Kind.Image }) {
            com.daffyderp.rhylotic.core.model.ImageMarkup.parseLine(s.subSequence(o, end).toString())?.let { img ->
                image(img)?.let { span -> s.setSpan(span, o, end, FLAGS); return }
            }
        }
        val paraEnd = if (end < s.length) end + 1 else end
        fun put(span: Any, a: Int, b: Int) { if (b > a || span is android.text.style.ParagraphStyle) s.setSpan(span, (o + a).coerceAtMost(s.length), (o + b).coerceAtMost(s.length), FLAGS) }
        fun para(span: Any) { if (paraEnd >= o) s.setSpan(span, o, paraEnd, FLAGS) }
        val spacing = spacing(t)

        // Bold and italic are combined into one face per stretch, so ***both*** gets the bold italic cut.
        val bold = BooleanArray(len); val italic = BooleanArray(len)
        var headingLevel = 0
        var mono = false
        var hideFence = false
        for (sp in line.spans) {
            val a = sp.start.coerceIn(0, len); val b = sp.end.coerceIn(0, len)
            when (sp.kind) {
                // Headings as Read sets them: two Literata title sizes, then small capitals, then
                // italic; each in a row at least 48 dp tall (the words centred), 14 dp (6 dp) above.
                Kind.Heading -> {
                    headingLevel = sp.level
                    val scale = t.headingScale[(sp.level - 1).coerceIn(0, 5)]
                    when {
                        sp.level == 3 -> put(SmallCapsSpan(t.face(500, false, LiveTheme.Role.Body), scale, 0.08f, "kern, smcp, c2sc, lnum, tnum"), 0, len)
                        else -> put(SizeSpan(scale), 0, len)
                    }
                    if (sp.level >= 4) for (i in 0 until len) italic[i] = true
                    para(SpaceAboveSpan((t.textSize * (if (sp.level <= 2) HEADING_PAD_EM else HEADING_PAD_SMALL_EM) / spacing).toInt()))
                    para(ListRowSpan(maxOf(0f, t.textSize * HEADING_ROW_EM - scale * t.textSize * t.lineHeight), spacing, belowPx = t.textSize * HEADING_BELOW_EM))
                }
                Kind.Bold -> for (i in a until b) bold[i] = true
                Kind.Italic -> for (i in a until b) italic[i] = true
                Kind.Strike -> put(StrikeSpan(), a, b)
                Kind.Highlight -> put(WashSpan(t.highlights[sp.extra] ?: t.highlight), a, b)
                Kind.Underline -> put(UnderSpan(), a, b)
                Kind.Code -> { put(FaceSpan(t.face(400, false, LiveTheme.Role.Mono)), a, b); put(WashSpan(t.codeWell), a, b) }
                Kind.WikiLink, Kind.Link -> { put(InkSpan(t.accent), a, b); put(LinkLineSpan(), a, b) }
                Kind.Image -> put(InkSpan(t.accent), a, b)
                Kind.Tag -> put(InkSpan(t.accent), a, b)
                Kind.FootnoteRef -> { put(InkSpan(t.accent), a, b); put(RaiseSpan(), a, b) }
                Kind.FootnoteDef -> put(InkSpan(t.inkSoft), a, b)
                // Read's quote: indented, italic inkSoft, its opening mark hung in the indent beside its first line.
                Kind.Quote -> {
                    para(QuoteMarkSpan((t.accent and 0x00FFFFFF) or (0x8C shl 24), t.face(300, false, LiveTheme.Role.Display), t.textSize, mark = prevBlock != Kind.Quote))
                    for (i in a until b) italic[i] = true; put(InkSpan(t.inkSoft), a, b)
                }
                Kind.Callout -> {
                    val c = when (sp.extra) { "warning", "caution", "danger", "important" -> t.calloutWarning; "tip", "success", "hint" -> t.calloutTip; else -> t.calloutNote }
                    para(BlockSpan(c, t.textSize * 0.5f, prevBlock != Kind.Callout, nextBlock != Kind.Callout))
                    para(QuoteBarSpan(t.accent, t.textSize * 0.14f, t.textSize * 0.9f))
                    for (i in a until b) bold[i] = true
                }
                Kind.Bullet -> {
                    val marker = sp.extra
                    if (!editing && (marker == "-" || marker == "*" || marker == "+")) put(GlyphSpan(LIST_BULLET, t.accent, null), a, b)
                    else put(InkSpan(t.inkSoft), a, b)
                    para(ListRowSpan(t.textSize * t.lineHeight * LIST_ROW_EXTRA, spacing))
                }
                Kind.Task -> {
                    val done = sp.extra == "x"
                    put(CheckboxSpan(done, t.ink, t.inkSoft, t.accent, t.accentWash), a, b)
                    if (done) { put(InkSpan(t.inkSoft), b, len); put(StrikeSpan(), b, len) }
                    para(ListRowSpan(t.textSize * t.lineHeight * LIST_ROW_EXTRA, spacing))
                    // A wrapped task's later lines start under its words, as Read's do.
                    para(android.text.style.LeadingMarginSpan.Standard(0, hangFor(s, o, a, t) + (t.textSize * TASK_TEXT_EM).toInt()).let { HangSpan(it) })
                }
                Kind.Rule -> { para(RuleSpan(t.inkFaint)); if (!editing) put(HiddenSpan(), 0, len) else put(InkSpan(t.inkFaint), 0, len) } // faint-ok: Markdown syntax ghost
                // A fence is the well's top or bottom edge: off the cursor its ``` folds away and the
                // line is the well's padding (Read's 14 dp, the same above and below); on it, the
                // fence shows faint for editing.
                Kind.Fence -> {
                    mono = true
                    // An opening fence rounds the well's top; a closing one its bottom.
                    val opening = line.fenceAfter
                    para(codeWell(t, top = opening || (prevBlock != Kind.FenceBody && prevBlock != Kind.Fence), last = !opening || nextBlock == null))
                    para(android.text.style.LeadingMarginSpan.Standard((t.textSize * CODE_INSET_EM).toInt()).let { HangSpan(it) })
                    if (editing) { put(InkSpan(t.inkFaint), 0, len); put(SizeSpan(CODE_SCALE), 0, len); para(ExactLineSpan(t.textSize * CODE_LINE_EM, spacing)) } // faint-ok: Markdown syntax ghost
                    else { hideFence = true; put(HiddenSpan(), 0, len); para(ExactLineSpan(t.textSize * CODE_PAD_EM, spacing)) }
                }
                Kind.FenceBody -> {
                    mono = true
                    para(codeWell(t, top = prevBlock != Kind.Fence && prevBlock != Kind.FenceBody, last = nextBlock != Kind.Fence && nextBlock != Kind.FenceBody))
                    para(android.text.style.LeadingMarginSpan.Standard((t.textSize * CODE_INSET_EM).toInt()).let { HangSpan(it) })
                    put(SizeSpan(CODE_SCALE), 0, len)
                    // Each line of code at Read's 22 sp pitch (Plex Mono's own height would set it looser).
                    para(ExactLineSpan(t.textSize * CODE_LINE_EM, spacing))
                }
                // Every row, the cursor's too, is drawn as Read's grid (LiveTables) in the reading face.
                Kind.TableRow -> Unit
            }
        }
        // A blank line (not inside a fence) is a paragraph break, set short.
        if (len == 0 && line.spans.isEmpty() && end < s.length) s.setSpan(ShortLineSpan(0.55f), o, o + 1, FLAGS)
        // Tables: the pipes and the divider row recede so the cells lead.
        if (line.spans.any { it.kind == Kind.TableRow }) {
            val divider = (0 until len).all { s[o + it] in "|-: \t" }
            for (i in 0 until len) if (divider || s[o + i] == '|') put(InkSpan(t.inkFaint), i, i + 1) // faint-ok: table pipes are syntax
        }
        if (hideFence) return
        // Faces: one span per run of the same (bold, italic) state.
        val role = when { mono -> LiveTheme.Role.Mono; headingLevel in 1..2 -> LiveTheme.Role.Heading; else -> LiveTheme.Role.Body }
        val baseWeight = if (headingLevel == 3) 500 else 400
        if (role != LiveTheme.Role.Body) put(FaceSpan(t.face(baseWeight, false, role)), 0, len)
        var i = 0
        while (i < len) {
            val b = bold[i]; val it = italic[i]
            var j = i + 1
            while (j < len && bold[j] == b && italic[j] == it) j++
            if (b || it) put(FaceSpan(t.face(if (b) maxOf(baseWeight, 650) else baseWeight, it, role)), i, j)
            i = j
        }
        if (line.spans.any { it.kind == Kind.Rule }) return
        // Syntax. Each inline element's marks show (faint) only while the selection touches it;
        // the block marker shows on the whole cursor line. Elsewhere all of it folds to nothing.
        val owned = HashSet<IntRange>()
        for (el in elements(line)) {
            val shown = editing && (sel == null || touches(el, sel))
            for (r in el.syntax) { owned += r; mark(s, o, len, r, if (shown) GhostSpan(t.inkSoft, el.opens(r)) else HiddenSpan()) }
        }
        val heading = line.spans.firstOrNull { it.kind == Kind.Heading }
        for (r in line.syntax) if (r !in owned) {
            // A heading's `#`s hang in the margin on the cursor line, so its words don't move.
            if (editing && heading != null && r.first == 0 && r.last < heading.start) s.setSpan(HangingMarkSpan(t.inkFaint), o, o + minOf(r.last + 1, len), FLAGS) // faint-ok: Markdown syntax ghost
            else mark(s, o, len, r, if (editing) MarkerSpan(t.inkFaint) else HiddenSpan()) // faint-ok: Markdown syntax ghost
        }
    }

    private fun mark(s: Spannable, o: Int, len: Int, r: IntRange, span: Any) {
        val a = r.first.coerceIn(0, len); val b = (r.last + 1).coerceIn(0, len)
        if (b <= a) return
        s.setSpan(span, o + a, o + b, FLAGS)
    }

    /**
     * Moves the cursor's reveal within line [o] (length [len]) to the elements [sel] (line-relative)
     * touches: the marks of elements it left fold, those of elements it entered show. Only those
     * marks change; nothing else on the line is restyled. Returns true if anything changed.
     */
    fun reveal(s: Spannable, o: Int, len: Int, line: LiveMarkdown.Line, sel: IntRange, t: LiveTheme): Boolean {
        var changed = false
        for (el in elements(line)) {
            val want = touches(el, sel)
            for (r in el.syntax) {
                val a = o + r.first.coerceIn(0, len); val b = o + (r.last + 1).coerceIn(0, len)
                if (b <= a || b > s.length) continue
                val hidden = s.getSpans(a, b, HiddenSpan::class.java).firstOrNull { s.getSpanStart(it) == a && s.getSpanEnd(it) == b }
                val ghost = s.getSpans(a, b, GhostSpan::class.java).firstOrNull { s.getSpanStart(it) == a && s.getSpanEnd(it) == b }
                if (hidden == null && ghost == null) continue // not styled (outside the window) or not this element's
                if (want && hidden != null) { s.removeSpan(hidden); s.setSpan(GhostSpan(t.inkSoft, el.opens(r)), a, b, FLAGS); changed = true }
                else if (!want && ghost != null) { s.removeSpan(ghost); s.setSpan(HiddenSpan(), a, b, FLAGS); changed = true }
            }
        }
        return changed
    }

    /** The width of the whitespace before a list marker at [a] on the line at [o], for a hanging indent. */
    private fun hangFor(s: CharSequence, o: Int, a: Int, t: LiveTheme): Int {
        if (a <= 0) return 0
        val p = android.text.TextPaint().apply { typeface = t.face(400, false, LiveTheme.Role.Body); textSize = t.textSize }
        return p.measureText(s, o, o + a).toInt()
    }

    /** The code well behind a fence or code line, as Read draws it: `sunken`, 12 dp corners, a 2 dp accent rule down its left edge. */
    private fun codeWell(t: LiveTheme, top: Boolean, last: Boolean) =
        BlockSpan(t.codeWell, t.textSize * CODE_RADIUS_EM, top, last, rule = (t.accent and 0x00FFFFFF) or (0x80 shl 24), ruleWidth = t.textSize * CODE_RULE_EM)

    /**
     * The opening heading that says the same as the title, off the cursor line: folded away
     * entirely (its characters hidden, the line no height at all), since the title above already
     * says it and Read leaves it out. Nothing is removed from the text; putting the cursor on the
     * line (arrowing up into it) shows it as the heading it is.
     */
    private fun styleEcho(s: Spannable, o: Int, len: Int, t: LiveTheme) {
        val end = o + len
        val paraEnd = if (end < s.length) end + 1 else end
        s.setSpan(TitleEchoSpan(), o, end, FLAGS)
        s.setSpan(HiddenSpan(), o, end, FLAGS)
        s.setSpan(ExactLineSpan(0f, spacing(t)), o, paraEnd, FLAGS)
    }

    /**
     * A line of the note's leading front matter (its settings: status, icon, goal, reminder…), which
     * is not prose. Folded, the opening `---` is drawn as one quiet line, "Properties · 7", and every
     * other line of the block is hidden with no height (as the title's echo is); open (the cursor in
     * the block), the raw lines show small, in the mono cut and `inkSoft`, their `---` fences faint.
     * Only spans: the text and its offsets are the note's, untouched.
     */
    private fun styleFront(s: Spannable, o: Int, len: Int, front: FrontLine, t: LiveTheme) {
        val end = o + len
        val paraEnd = if (end < s.length) end + 1 else end
        fun put(span: Any) { if (len > 0) s.setSpan(span, o, end, FLAGS) }
        when (front) {
            is FrontLine.Summary -> put(FrontMatterSpan(front.label, t.inkSoft, t.face(500, false, LiveTheme.Role.Body), FRONT_LABEL_SCALE))
            FrontLine.Hidden -> {
                put(HiddenSpan())
                if (paraEnd > o) s.setSpan(ExactLineSpan(0f, spacing(t)), o, paraEnd, FLAGS)
            }
            FrontLine.Fence -> { put(InkSpan(t.inkFaint)); put(SizeSpan(FRONT_OPEN_SCALE)) } // faint-ok: Markdown syntax ghost
            FrontLine.Open -> { put(InkSpan(t.inkSoft)); put(SizeSpan(FRONT_OPEN_SCALE)); put(FaceSpan(t.face(400, false, LiveTheme.Role.Mono))) }
        }
    }

    /** The folded front matter's line, and the open block's raw lines, against the body size. */
    const val FRONT_LABEL_SCALE = 0.8f
    const val FRONT_OPEN_SCALE = 0.82f

    /** Code wells, in body sizes: Read's 14 dp padding above and below, 18 dp inset, 12 dp corners, 2 dp rule, Plex Mono at 14.5 of 17.5 sp. */
    const val CODE_PAD_EM = 14f / 17.5f
    const val CODE_INSET_EM = 18f / 17.5f
    const val CODE_RADIUS_EM = 12f / 17.5f
    const val CODE_RULE_EM = 2f / 17.5f
    const val CODE_SCALE = 14.5f / 17.5f
    const val CODE_LINE_EM = 22f / 17.5f
    /**
     * Read's heading row is at least 48 dp, 14 dp above a title-size heading and 6 dp above the
     * smaller ones, after 12 dp between blocks. Write's blank line before it is taller than Read's
     * gap and its lines carry their leading below the words, so Write sets less above (measured
     * against Read: the headings' baselines meet within a pixel) and 3 dp more below.
     */
    const val HEADING_ROW_EM = 48f / 17.5f
    const val HEADING_PAD_EM = 4.7f / 17.5f
    const val HEADING_PAD_SMALL_EM = 0f
    const val HEADING_BELOW_EM = 3.3f / 17.5f
}

/** How a line of the note's leading front matter is drawn in Write (see LiveStyler.styleFront). */
internal sealed interface FrontLine {
    /** The folded block's opening `---`, drawn as [label] ("Properties · 7"). */
    data class Summary(val label: String) : FrontLine
    /** Any other line of the folded block: no words, no height. */
    data object Hidden : FrontLine
    /** The open block's `---` lines. */
    data object Fence : FrontLine
    /** The open block's properties. */
    data object Open : FrontLine
}

/** A leading margin live preview put there (so a restyle removes it with the rest). */
internal class HangSpan(private val m: android.text.style.LeadingMarginSpan.Standard) : android.text.style.LeadingMarginSpan by m, android.text.style.UpdateLayout, LiveMark

/** A bullet list item's mark, in Write and in Read alike (a round dot in the accent). */
const val LIST_BULLET = "\u2022"
