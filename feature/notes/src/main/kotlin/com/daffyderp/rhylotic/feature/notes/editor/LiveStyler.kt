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
    /** heading sizes relative to body, for levels 1–6 */
    val headingScale: FloatArray = floatArrayOf(1.6f, 1.36f, 1.18f, 1.08f, 1f, 1f),
    /** A cut of the reading face. [role] is Body, Heading or Mono. */
    val face: (weight: Int, italic: Boolean, role: Role) -> Typeface,
    /** OpenType features for running text (old-style figures, ligatures). */
    val fontFeatures: String = "",
    /** Margin comments: the wash over their words and the mark beside their line. */
    val comment: Int = 0,
    val commentMark: Int = 0,
    /** Pictures are drawn at this brightness (0.85 under Lamplight, so they don't glare). */
    val imageBrightness: Float = 1f,
) {
    enum class Role { Body, Heading, Mono }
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
     * Styles the line at [o] (document offset) of length [len] using [line]. On the cursor line
     * ([editing]) the syntax stays visible but faint; elsewhere it is hidden. [prevKind]/[nextKind]
     * say what the neighbouring lines are, so blocks (fences, callouts) round their ends.
     * [echo] marks the note's opening heading when it repeats the title: off the cursor line it is
     * folded to a quiet echo (see [styleEcho]); on it, it is an ordinary heading to edit.
     */
    fun style(s: Spannable, o: Int, len: Int, line: LiveMarkdown.Line, editing: Boolean, t: LiveTheme, prevBlock: Kind?, nextBlock: Kind?, image: ((com.daffyderp.rhylotic.core.model.ImageMarkup.Image) -> Any?)? = null, echo: Boolean = false) {
        val end = o + len
        if (echo && !editing && len > 0 && line.spans.any { it.kind == Kind.Heading }) { styleEcho(s, o, len, line, t); return }
        // An image on its own line, away from the cursor, is shown as the picture.
        if (!editing && image != null && len > 0 && line.spans.any { it.kind == Kind.Image }) {
            com.daffyderp.rhylotic.core.model.ImageMarkup.parseLine(s.subSequence(o, end).toString())?.let { img ->
                image(img)?.let { span -> s.setSpan(span, o, end, FLAGS); return }
            }
        }
        val paraEnd = if (end < s.length) end + 1 else end
        fun put(span: Any, a: Int, b: Int) { if (b > a || span is android.text.style.ParagraphStyle) s.setSpan(span, (o + a).coerceAtMost(s.length), (o + b).coerceAtMost(s.length), FLAGS) }
        fun para(span: Any) { if (paraEnd >= o) s.setSpan(span, o, paraEnd, FLAGS) }

        // Bold and italic are combined into one face per stretch, so ***both*** gets the bold italic cut.
        val bold = BooleanArray(len); val italic = BooleanArray(len)
        var headingLevel = 0
        var mono = false
        for (sp in line.spans) {
            val a = sp.start.coerceIn(0, len); val b = sp.end.coerceIn(0, len)
            when (sp.kind) {
                Kind.Heading -> {
                    headingLevel = sp.level
                    put(SizeSpan(t.headingScale[(sp.level - 1).coerceIn(0, 5)]), 0, len)
                    para(SpaceAboveSpan((t.textSize * (if (sp.level <= 2) 0.9f else 0.6f)).toInt()))
                }
                Kind.Bold -> for (i in a until b) bold[i] = true
                Kind.Italic -> for (i in a until b) italic[i] = true
                Kind.Strike -> put(StrikeSpan(), a, b)
                Kind.Highlight -> put(WashSpan(t.highlight), a, b)
                Kind.Code -> { put(FaceSpan(t.face(400, false, LiveTheme.Role.Mono)), a, b); put(WashSpan(t.codeWell), a, b) }
                Kind.WikiLink, Kind.Link -> { put(InkSpan(t.accent), a, b); put(LinkLineSpan(), a, b) }
                Kind.Image -> put(InkSpan(t.accent), a, b)
                Kind.Tag -> put(InkSpan(t.accent), a, b)
                Kind.FootnoteRef -> { put(InkSpan(t.accent), a, b); put(RaiseSpan(), a, b); if (!editing) { put(HiddenSpan(), a, (a + 2).coerceAtMost(b)); put(HiddenSpan(), (b - 1).coerceAtLeast(a), b) } }
                Kind.FootnoteDef -> put(InkSpan(t.inkSoft), a, b)
                Kind.Quote -> { para(QuoteBarSpan(t.accent, t.textSize * 0.14f, t.textSize * 0.9f)); for (i in a until b) italic[i] = true; put(InkSpan(t.inkSoft), a, b) }
                Kind.Callout -> {
                    val c = when (sp.extra) { "warning", "caution", "danger", "important" -> t.calloutWarning; "tip", "success", "hint" -> t.calloutTip; else -> t.calloutNote }
                    para(BlockSpan(c, t.textSize * 0.5f, prevBlock != Kind.Callout, nextBlock != Kind.Callout))
                    para(QuoteBarSpan(t.accent, t.textSize * 0.14f, t.textSize * 0.9f))
                    for (i in a until b) bold[i] = true
                }
                Kind.Bullet -> {
                    val marker = sp.extra
                    if (!editing && (marker == "-" || marker == "*" || marker == "+")) put(GlyphSpan("\u2022", t.accent, null), a, b)
                    else put(InkSpan(t.inkSoft), a, b)
                }
                Kind.Task -> {
                    val done = sp.extra == "x"
                    put(CheckboxSpan(done, t.inkSoft, t.accent, t.onAccent), a, b)
                    if (done) { put(InkSpan(t.inkSoft), b, len); put(StrikeSpan(), b, len) }
                }
                Kind.Rule -> { para(RuleSpan(t.inkFaint)); if (!editing) put(HiddenSpan(), 0, len) else put(InkSpan(t.inkFaint), 0, len) } // faint-ok: Markdown syntax ghost
                Kind.Fence -> { mono = true; para(BlockSpan(t.codeWell, t.textSize * 0.4f, prevBlock != Kind.FenceBody, nextBlock != Kind.FenceBody)); put(InkSpan(t.inkFaint), 0, len); put(SizeSpan(0.8f), 0, len) } // faint-ok: Markdown syntax ghost
                Kind.FenceBody -> { mono = true; para(BlockSpan(t.codeWell, t.textSize * 0.4f, prevBlock != Kind.Fence && prevBlock != Kind.FenceBody, nextBlock != Kind.Fence && nextBlock != Kind.FenceBody)); put(SizeSpan(0.88f), 0, len) }
                // Raw rows (the cursor's) are set in mono; rows drawn as a grid (LiveTables) in the reading face.
                Kind.TableRow -> if (editing) mono = true
            }
        }
        // A blank line (not inside a fence) is a paragraph break, set short.
        if (len == 0 && line.spans.isEmpty() && end < s.length) s.setSpan(ShortLineSpan(0.55f), o, o + 1, FLAGS)
        // Tables: the pipes and the divider row recede so the cells lead.
        if (line.spans.any { it.kind == Kind.TableRow }) {
            val divider = (0 until len).all { s[o + it] in "|-: \t" }
            for (i in 0 until len) if (divider || s[o + i] == '|') put(InkSpan(t.inkFaint), i, i + 1) // faint-ok: table pipes are syntax
        }
        // Faces: one span per run of the same (bold, italic) state.
        val role = when { mono -> LiveTheme.Role.Mono; headingLevel > 0 -> LiveTheme.Role.Heading; else -> LiveTheme.Role.Body }
        val baseWeight = if (headingLevel > 0) (if (headingLevel <= 2) 500 else 600) else 400
        if (role != LiveTheme.Role.Body) put(FaceSpan(t.face(baseWeight, false, role)), 0, len)
        var i = 0
        while (i < len) {
            val b = bold[i]; val it = italic[i]
            var j = i + 1
            while (j < len && bold[j] == b && italic[j] == it) j++
            if (b || it) put(FaceSpan(t.face(if (b) maxOf(baseWeight, 650) else baseWeight, it, role)), i, j)
            i = j
        }
        // Syntax: hidden off the cursor line, faint on it.
        for (r in line.syntax) {
            val a = r.first.coerceIn(0, len); val b = (r.last + 1).coerceIn(0, len)
            if (b <= a) continue
            if (line.spans.any { it.kind == Kind.Rule }) continue
            if (editing) put(InkSpan(t.inkFaint), a, b) else put(HiddenSpan(), a, b) // faint-ok: Markdown syntax ghost
        }
    }

    /**
     * The opening heading that says the same as the title, folded: small italic `inkSoft` words after
     * a faint `#`, no space above, and "same as title" in small type after them, so it reads as an
     * echo of the title rather than the title twice. Nothing is hidden or removed: the words are all
     * there, and putting the cursor on the line shows it as the heading it is.
     */
    private fun styleEcho(s: Spannable, o: Int, len: Int, line: LiveMarkdown.Line, t: LiveTheme) {
        val end = o + len
        fun put(span: Any, a: Int, b: Int) { if (b > a) s.setSpan(span, o + a, o + b, FLAGS) }
        put(TitleEchoSpan(), 0, len)
        put(SizeSpan(ECHO_SCALE), 0, len)
        put(InkSpan(t.inkSoft), 0, len)
        put(FaceSpan(t.face(400, true, LiveTheme.Role.Body)), 0, len)
        val heading = line.spans.first { it.kind == Kind.Heading }
        val hidden = BooleanArray(len)
        for (r in line.syntax) {
            val a = r.first.coerceIn(0, len); val b = (r.last + 1).coerceIn(0, len)
            if (b <= a) continue
            // The `# ` stays as the fold's faint mark; other syntax (emphasis, a closing `#`) hides.
            if (a == 0 && b <= heading.start) put(InkSpan(t.inkFaint), a, b) // faint-ok: Markdown syntax ghost
            else { put(HiddenSpan(), a, b); for (i in a until b) hidden[i] = true }
        }
        val last = (len - 1 downTo heading.start).firstOrNull { !hidden[it] && !s[o + it].isWhitespace() } ?: return
        if (end <= s.length) s.setSpan(EchoTailSpan("same as title", t.inkSoft), o + last, o + last + 1, FLAGS)
    }

    /** The folded title heading's size against the body. */
    const val ECHO_SCALE = 0.82f
}
