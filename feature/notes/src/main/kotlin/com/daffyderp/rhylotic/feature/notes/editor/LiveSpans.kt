package com.daffyderp.rhylotic.feature.notes.editor

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.TextPaint
import android.text.style.BackgroundColorSpan
import android.text.style.CharacterStyle
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.LineBackgroundSpan
import android.text.style.MetricAffectingSpan
import android.text.style.RelativeSizeSpan
import android.text.style.ReplacementSpan
import android.text.style.StrikethroughSpan
import android.text.style.UnderlineSpan

/**
 * The spans live preview puts on the text. Every one implements [LiveMark], so a restyle can
 * find and remove exactly what it added without touching spans the system owns (composing text,
 * spell-check suggestions, selection). Spans that change a line's height or indent also implement
 * [android.text.style.UpdateLayout]: the editor's layout reflows only for those, so without it a
 * line set or cleared on its own (the title's echo folding as the cursor leaves) kept its old height.
 */
internal interface LiveMark

/** Find matches and focus-mode fading, kept apart so they can be updated on their own. */
internal interface OverlayMark

/** Markdown punctuation off the line being edited: takes no space and draws nothing. */
internal class HiddenSpan : ReplacementSpan(), LiveMark {
    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) paint.getFontMetricsInt(fm)
        return 0
    }
    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) = Unit
}

/**
 * The folded front matter's opening `---`, drawn as one quiet line in its place: [label]
 * ("Properties · 7") in small capitals, [scale] of the body size, in [color]. The line keeps the
 * body's height, so a tap anywhere on it puts the caret in the block (which opens it).
 */
internal class FrontMatterSpan(val label: String, private val color: Int, private val face: Typeface, private val scale: Float) : ReplacementSpan(), LiveMark {
    private val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private fun prep(paint: Paint) {
        p.set(paint); p.typeface = face; p.textSize = paint.textSize * scale; p.color = color
        p.fontFeatureSettings = "smcp, c2sc, lnum, tnum"; p.letterSpacing = 0.04f
    }
    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) paint.getFontMetricsInt(fm)
        prep(paint)
        return kotlin.math.ceil(p.measureText(label)).toInt()
    }
    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        prep(paint)
        canvas.drawText(label, x, y.toFloat(), p)
    }
}

/** Draws [glyph] in place of a list marker (`- ` becomes a bullet), as wide as the glyph and a space. */
internal class GlyphSpan(private val glyph: String, private val color: Int, private val face: Typeface?) : ReplacementSpan(), LiveMark {
    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) paint.getFontMetricsInt(fm)
        return paint.measureText("$glyph\u2002").toInt()
    }
    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val old = paint.color; val oldFace = paint.typeface
        paint.color = color; if (face != null) paint.typeface = face
        canvas.drawText(glyph, x, y.toFloat(), paint)
        paint.color = old; paint.typeface = oldFace
    }
}

/**
 * A task checkbox drawn in place of `- [ ] ` / `- [x] `; tapping it toggles the task. Drawn as Read's
 * (and the design system's) checkbox: a rounded square [TASK_BOX_EM] of the text size, outlined in
 * [inkSoft]; ticked, washed in [accentWash] with an [accent] edge and an ink tick ending in a small blot.
 * It takes [TASK_TEXT_EM] of the text size, so the task's words start where Read's do, and the box
 * sits halfway up the first line's capitals.
 */
internal class CheckboxSpan(val done: Boolean, private val ink: Int, private val inkSoft: Int, private val accent: Int, private val accentWash: Int) : ReplacementSpan(), LiveMark {
    private val bounds = android.graphics.Rect()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) paint.getFontMetricsInt(fm)
        return (paint.textSize * TASK_TEXT_EM).toInt()
    }
    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val s = paint.textSize * TASK_BOX_EM
        paint.getTextBounds("H", 0, 1, bounds)
        val cy = y + bounds.top / 2f
        val r = RectF(x, cy - s / 2, x + s, cy + s / 2)
        val u = s / 22f // the design system's checkbox is drawn on a 22-unit square
        val corner = 6f * u
        p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
        if (done) { p.color = accentWash; canvas.drawRoundRect(r, corner, corner, p) }
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f * u; p.color = if (done) accent else inkSoft
        val edge = RectF(r); edge.inset(p.strokeWidth / 2, p.strokeWidth / 2)
        canvas.drawRoundRect(edge, corner, corner, p)
        if (done) {
            p.color = ink; p.strokeWidth = 2f * u; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
            val path = android.graphics.Path().apply {
                moveTo(r.left + s * 0.24f, r.top + s * 0.53f)
                cubicTo(r.left + s * 0.33f, r.top + s * 0.60f, r.left + s * 0.38f, r.top + s * 0.67f, r.left + s * 0.43f, r.top + s * 0.75f)
                cubicTo(r.left + s * 0.55f, r.top + s * 0.52f, r.left + s * 0.68f, r.top + s * 0.36f, r.left + s * 0.86f, r.top + s * 0.20f)
            }
            canvas.drawPath(path, p)
            p.style = Paint.Style.FILL
            canvas.drawCircle(r.left + s * 0.86f, r.top + s * 0.20f, 1.35f * u, p)
        }
    }
}

/** A task box's side, and the room it takes before the task's words, as fractions of the body size (Read uses the same). */
const val TASK_BOX_EM = 22f / 17.5f
const val TASK_TEXT_EM = 1.8f

/** A list row's extra height (half above its first line, half below its last), as a fraction of the line pitch: rows step at 1.3x the leading, as in Read. */
const val LIST_ROW_EXTRA = 0.3f

/** Sets the typeface (a cut of the reading face: weight, italic, a heading's optical size, mono). */
internal class FaceSpan(private val face: Typeface) : MetricAffectingSpan(), LiveMark {
    override fun updateMeasureState(p: TextPaint) { p.typeface = face }
    override fun updateDrawState(p: TextPaint) { p.typeface = face }
}

internal class SizeSpan(scale: Float) : RelativeSizeSpan(scale), LiveMark
internal class InkSpan(color: Int) : ForegroundColorSpan(color), LiveMark
internal class WashSpan(color: Int) : BackgroundColorSpan(color), LiveMark
internal class StrikeSpan : StrikethroughSpan(), LiveMark
internal class LinkLineSpan : UnderlineSpan(), LiveMark
/** `<u>underlined</u>` words: the platform's underline, as Read draws them. */
internal class UnderSpan : UnderlineSpan(), LiveMark

/** Footnote references sit raised and small. */
internal class RaiseSpan : MetricAffectingSpan(), LiveMark {
    override fun updateMeasureState(p: TextPaint) { p.baselineShift += (p.ascent() / 3).toInt(); p.textSize *= 0.72f }
    override fun updateDrawState(p: TextPaint) { p.baselineShift += (p.ascent() / 3).toInt(); p.textSize *= 0.72f }
}

/** A quote's rule in the margin. */
internal class QuoteBarSpan(private val color: Int, private val width: Float, private val gap: Float) : LeadingMarginSpan, android.text.style.UpdateLayout, LiveMark {
    override fun getLeadingMargin(first: Boolean) = (width + gap).toInt()
    override fun drawLeadingMargin(c: Canvas, p: Paint, x: Int, dir: Int, top: Int, baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int, first: Boolean, layout: Layout) {
        val old = p.color; val style = p.style
        p.color = color; p.style = Paint.Style.FILL
        val t = top.toFloat(); val b = bottom.toFloat()
        c.drawRect(x.toFloat(), t, x + dir * width, b, p)
        p.color = old; p.style = style
    }
}

/**
 * A block quote's indent, with its opening mark hung in it as Read hangs it: a large “ in the
 * display face, [color], its ink top on the first line's capitals and its ink right [gapEm] of the
 * text size short of the words. The mark is [markEm] of the text size, or smaller if its ink would
 * not fit in the indent. Only the first line of a quote's first paragraph carries it ([mark]).
 */
internal class QuoteMarkSpan(private val color: Int, private val face: Typeface, private val textSize: Float, private val mark: Boolean) : LeadingMarginSpan, android.text.style.UpdateLayout, LiveMark {
    private val indent = (textSize * QUOTE_INDENT_EM).toInt()
    private val markPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; this.color = this@QuoteMarkSpan.color }
    private val ink = android.graphics.Rect()
    private val cap = android.graphics.Rect()
    private val size: Float = run {
        markPaint.textSize = 1000f
        markPaint.getTextBounds("\u201C", 0, 1, ink)
        val room = indent - textSize * QUOTE_GAP_EM
        if (ink.width() > 0) minOf(textSize * QUOTE_MARK_EM, room / (ink.width() / 1000f)) else textSize * QUOTE_MARK_EM
    }.also { markPaint.textSize = it; markPaint.getTextBounds("\u201C", 0, 1, ink) }
    override fun getLeadingMargin(first: Boolean) = indent
    override fun drawLeadingMargin(c: Canvas, p: Paint, x: Int, dir: Int, top: Int, baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int, first: Boolean, layout: Layout) {
        if (!mark || !first || (text as? android.text.Spanned)?.getSpanStart(this) != start) return
        p.getTextBounds("H", 0, 1, cap)
        val textLeft = x + dir * indent
        val markBaseline = baseline + cap.top - ink.top
        val markX = if (dir >= 0) textLeft - textSize * QUOTE_GAP_EM - ink.right else textLeft + textSize * QUOTE_GAP_EM - ink.left
        c.drawText("\u201C", markX, markBaseline.toFloat(), markPaint)
    }
}

/** A quote's indent, its mark's size and the space between the mark's ink and the words, in body sizes (22 dp, 58 sp and 5 dp at 17.5 sp: Read's). */
const val QUOTE_INDENT_EM = 22f / 17.5f
const val QUOTE_MARK_EM = 3.3f
const val QUOTE_GAP_EM = 5f / 17.5f

/**
 * A tinted block behind whole lines: code fences and callouts. With a [rule] colour, a thin rule
 * [ruleWidth] px wide runs down its left edge inside the rounding (the code well's ledger margin, as in Read).
 */
internal class BlockSpan(private val color: Int, private val radius: Float, private val first: Boolean, private val last: Boolean, private val rule: Int = 0, private val ruleWidth: Float = 0f) : LineBackgroundSpan, LiveMark {
    override fun drawBackground(c: Canvas, p: Paint, left: Int, right: Int, top: Int, baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int, lineNumber: Int) {
        val old = p.color; val style = p.style
        p.color = color; p.style = Paint.Style.FILL
        val t = top.toFloat(); val b = bottom.toFloat()
        val r = RectF(left.toFloat(), t, right.toFloat(), b)
        c.save(); c.clipRect(r)
        val grown = RectF(r.left, if (first) r.top else r.top - radius * 2, r.right, if (last) r.bottom else r.bottom + radius * 2)
        val shape = android.graphics.Path().apply { addRoundRect(grown, radius, radius, android.graphics.Path.Direction.CW) }
        c.clipPath(shape)
        c.drawRect(r, p)
        if (rule != 0 && ruleWidth > 0f) { p.color = rule; c.drawRect(r.left, r.top, r.left + ruleWidth, r.bottom, p) }
        c.restore()
        p.color = old; p.style = style
    }
}

/** A thematic break: the `---` hides and a short centred rule with a fleuron takes its place. */
internal class RuleSpan(private val color: Int) : LineBackgroundSpan, LiveMark {
    override fun drawBackground(c: Canvas, p: Paint, left: Int, right: Int, top: Int, baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int, lineNumber: Int) {
        val old = p.color; val w = p.strokeWidth
        p.color = color; p.strokeWidth = maxOf(1f, p.textSize / 18f)
        val cx = (left + right) / 2f; val cy = (top + bottom) / 2f; val half = (right - left) * 0.18f
        c.drawLine(cx - half, cy, cx - p.textSize * 0.6f, cy, p)
        c.drawLine(cx + p.textSize * 0.6f, cy, cx + half, cy, p)
        c.drawCircle(cx, cy, p.textSize * 0.12f, p)
        p.color = old; p.strokeWidth = w
    }
}

/** Find matches painted over the text. */
internal class MatchSpan(color: Int) : BackgroundColorSpan(color), OverlayMark

/**
 * An image line drawn as the picture: scaled to [widthFraction] of the page and centred, with its
 * caption in italic under it. The Markdown is still the text underneath (shown when the cursor is on
 * the line); this only reserves the picture's height and draws it, from the line's top.
 *
 * The layout multiplies every line's height by its line spacing ([spacing]); the picture's line
 * asks for its height divided by it, so it ends up as tall as the picture and caption, not a third
 * taller with a gap under the caption. Under Lamplight the picture is drawn at [brightness].
 */
internal class ImageBlockSpan(
    private val bitmap: android.graphics.Bitmap?,
    private val caption: String,
    private val widthFraction: Float,
    private val pageWidth: Int,
    private val ink: Int,
    private val faint: Int,
    private val captionFace: android.graphics.Typeface?,
    private val textSize: Float,
    private val spacing: Float = 1f,
    private val brightness: Float = 1f,
) : android.text.style.ReplacementSpan(), LiveMark {
    private val w: Int get() = (pageWidth * widthFraction).toInt().coerceAtLeast(1)
    private val h: Int get() = bitmap?.let { (w.toFloat() * it.height / it.width).toInt() } ?: (textSize * 3).toInt()
    private val captionH: Int get() = if (caption.isBlank()) 0 else (textSize * 1.6f).toInt()
    private val gap: Int get() = (textSize * 0.6f).toInt()
    private val gapBelow: Int get() = (textSize * 0.3f).toInt()
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        if (brightness < 1f) colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setScale(brightness, brightness, brightness, 1f) })
    }

    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) {
            val total = ((gap + h + captionH + gapBelow) / spacing.coerceAtLeast(0.5f)).toInt()
            fm.ascent = -total; fm.top = -total; fm.descent = 0; fm.bottom = 0
        }
        // A pixel short of the page, so the line's newline still fits beside it: at the full width
        // it wrapped onto a line of its own, an empty line's height of gap under every picture.
        return (pageWidth - 1).coerceAtLeast(1)
    }

    override fun draw(c: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val left = x + (pageWidth - w) / 2f
        val t = (top + gap).toFloat()
        if (bitmap != null) {
            val dst = RectF(left, t, left + w, t + h)
            val path = android.graphics.Path().apply { addRoundRect(dst, textSize * 0.5f, textSize * 0.5f, android.graphics.Path.Direction.CW) }
            c.save(); c.clipPath(path); c.drawBitmap(bitmap, null, dst, bitmapPaint); c.restore()
        } else {
            val p = Paint(paint); p.color = faint; p.style = Paint.Style.STROKE; p.strokeWidth = textSize * 0.06f
            c.drawRoundRect(RectF(left, t, left + w, t + h), textSize * 0.5f, textSize * 0.5f, p)
        }
        if (caption.isNotBlank()) {
            val p = android.text.TextPaint(paint); p.color = ink; p.textSize = textSize * 0.82f
            p.typeface = captionFace ?: android.graphics.Typeface.create(paint.typeface, android.graphics.Typeface.ITALIC)
            val shown = android.text.TextUtils.ellipsize(caption, p, pageWidth.toFloat(), android.text.TextUtils.TruncateAt.END).toString()
            c.drawText(shown, x + (pageWidth - p.measureText(shown)) / 2f, t + h + captionH * 0.8f, p)
        }
    }
}

/**
 * Room under one paragraph's last line for a row of controls attached to it (the picture size
 * picker under an image line). The line grows by [px] in all, the line spacing undone as for a
 * picture, so the row covers no text; the row itself is drawn by the editor's parent.
 */
internal class RoomBelowSpan(val px: Int, private val spacing: Float) : android.text.style.LineHeightSpan, android.text.style.UpdateLayout {
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
        // Only the visual line holding the paragraph's last character.
        val last = (text as? android.text.Spanned)?.getSpanEnd(this)?.minus(1) ?: return
        if (last !in start until end) return
        // The text's last line gets no line spacing, so it takes the room as it is.
        val add = if (end >= text.length) px else (px / spacing.coerceAtLeast(0.5f)).toInt()
        fm.descent += add; fm.bottom += add
    }
}

/** Words a margin comment is about. Only a wash: the text itself never changes. */
internal class CommentSpan(color: Int) : BackgroundColorSpan(color), OverlayMark

/** Focus mode: everything but the paragraph being written recedes. */
internal class FadeSpan(private val color: Int) : CharacterStyle(), OverlayMark {
    override fun updateDrawState(tp: TextPaint) { tp.color = color }
}

/**
 * A blank line between paragraphs is set at a fraction of a full line, so paragraphs read as
 * separated, not double-spaced.
 */
internal class ShortLineSpan(private val factor: Float) : android.text.style.LineHeightSpan, android.text.style.UpdateLayout, LiveMark {
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
        val h = fm.descent - fm.ascent
        val target = (h * factor).toInt()
        val cut = h - target
        fm.ascent += cut / 2; fm.descent -= cut - cut / 2
        fm.top = minOf(fm.top, fm.ascent).let { fm.ascent }; fm.bottom = fm.descent
    }
}


/** Space above a heading (on its first line), so sections breathe as they do in the reading view. */
internal class SpaceAboveSpan(private val px: Int) : android.text.style.LineHeightSpan, android.text.style.UpdateLayout, LiveMark {
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
        if (start == 0) return
        if (text is android.text.Spanned && text.getSpanStart(this) != start) return
        fm.ascent -= px; fm.top -= px
    }
}

/** Marks the opening heading folded because it repeats the title (see LiveStyler.styleEcho). Draws nothing. */
internal class TitleEchoSpan : LiveMark

/**
 * Table preview: the pipe (with the spaces around it) between two cells, drawn as [width] px of
 * space so the next cell starts at its column, with a faint hairline at [ruleAt] px in (none if
 * negative). The pipe is still the text underneath; on the cursor's row the raw Markdown shows.
 */
internal class CellGapSpan(val width: Int, val ruleAt: Float, private val color: Int, val pipeAt: Float = -1f, private val pipeColor: Int = color) : ReplacementSpan(), LiveMark {
    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) paint.getFontMetricsInt(fm)
        return width
    }
    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        if (pipeAt >= 0) {
            // The edited cell's pipe, drawn faint where the gap is: the syntax shows, nothing moves.
            val old = paint.color; paint.color = pipeColor
            canvas.drawText("|", x + pipeAt - paint.measureText("|") / 2, y.toFloat(), paint)
            paint.color = old
        }
        if (ruleAt < 0) return
        val old = paint.color; val w = paint.strokeWidth
        paint.color = color; paint.strokeWidth = maxOf(1f, paint.textSize / 18f)
        val rx = x + ruleAt
        canvas.drawLine(rx, y - paint.textSize * 0.82f, rx, y + paint.textSize * 0.24f, paint)
        paint.color = old; paint.strokeWidth = w
    }
}

/** Table preview: the divider row under the header, drawn as one rule [length] px long and [thickness] px thick (Read's header rule). */
internal class TableRuleSpan(private val color: Int, private val length: Float, private val thickness: Float = 0f) : LineBackgroundSpan, LiveMark {
    override fun drawBackground(c: Canvas, p: Paint, left: Int, right: Int, top: Int, baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int, lineNumber: Int) {
        val old = p.color; val w = p.strokeWidth
        p.color = color; p.strokeWidth = if (thickness > 0f) thickness else maxOf(1f, p.textSize / 18f)
        val cy = (top + bottom) / 2f
        c.drawLine(left.toFloat(), cy, minOf(right.toFloat(), left + length), cy, p)
        p.color = old; p.strokeWidth = w
    }
}

/** Table preview: the hairline under a table's last row, [length] px long, at the foot of the row (as Read closes a table). */
internal class TableEndSpan(private val color: Int, private val length: Float, private val thickness: Float) : LineBackgroundSpan, LiveMark {
    override fun drawBackground(c: Canvas, p: Paint, left: Int, right: Int, top: Int, baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int, lineNumber: Int) {
        val sp = text as? android.text.Spanned ?: return
        if (end < sp.getSpanEnd(this)) return // only the row's last line
        val old = p.color; val w = p.strokeWidth
        p.color = color; p.strokeWidth = thickness
        val y = bottom - thickness / 2
        c.drawLine(left.toFloat(), y, minOf(right.toFloat(), left + length), y, p)
        p.color = old; p.strokeWidth = w
    }
}

/** A table header cell set as Read sets it: small capitals ([features]), medium weight, [scale] of the body, tracked [tracking] em. */
internal class SmallCapsSpan(private val face: Typeface, private val scale: Float, private val tracking: Float, private val features: String) : MetricAffectingSpan(), LiveMark {
    private fun apply(p: TextPaint) { p.typeface = face; p.textSize *= scale; p.letterSpacing = tracking; p.fontFeatureSettings = features }
    override fun updateMeasureState(p: TextPaint) = apply(p)
    override fun updateDrawState(p: TextPaint) = apply(p)
}

/**
 * Sets a line to exactly [px] tall (or, with [collapse], to nothing at all), whatever its text. The
 * layout multiplies every line but the text's last by its line spacing ([spacing]), so the height
 * asked for is divided by it. Folded fences (the code well's top and bottom padding), the title's
 * echo and table rows use it.
 */
internal class ExactLineSpan(private val px: Float, private val spacing: Float, private val belowPx: Float = 0f) : android.text.style.LineHeightSpan, android.text.style.UpdateLayout, LiveMark {
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
        val lastLine = end >= text.length
        // [belowPx] more under the span's last line (the room before a table's closing hairline).
        val below = if (belowPx > 0f && end >= ((text as? android.text.Spanned)?.getSpanEnd(this) ?: Int.MAX_VALUE)) belowPx else 0f
        val want = if (lastLine) px else px / spacing.coerceAtLeast(0.5f)
        val h = (fm.descent - fm.ascent).coerceAtLeast(1)
        // Keep the glyphs centred in the line: share the change between ascent and descent.
        val total = Math.round(want)
        val asc = Math.round(fm.ascent.toFloat() * total / h)
        fm.ascent = asc; fm.descent = total + asc + Math.round(if (lastLine) below else below / spacing.coerceAtLeast(0.5f))
        fm.top = fm.ascent; fm.bottom = fm.descent
    }
}

/**
 * A list row's breathing room: [extraPx] in all, half above the row's first line and half below
 * its last, so rows step at 1.3x the leading (as Read's list rows do) while a wrapped row's own
 * lines keep the text's leading. Divided by the layout's line spacing ([spacing]) as [ExactLineSpan] is.
 */
internal class ListRowSpan(private val extraPx: Float, private val spacing: Float, private val belowPx: Float = 0f) : android.text.style.LineHeightSpan, android.text.style.UpdateLayout, LiveMark {
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
        val sp = text as? android.text.Spanned ?: return
        val half = extraPx / 2f
        if (start == sp.getSpanStart(this)) { val a = Math.round(half / spacing.coerceAtLeast(0.5f)); fm.ascent -= a; fm.top -= a }
        if (end >= sp.getSpanEnd(this)) { val d = Math.round(if (end >= text.length) half + belowPx else (half + belowPx) / spacing.coerceAtLeast(0.5f)); fm.descent += d; fm.bottom += d }
    }
}

/**
 * A heading's `#` marks on the cursor line: they take no room (so the heading's words stay where
 * Read and the folded line put them) and are drawn faint in the page margin to the left of the
 * words by the editor ([LiveEditText.onDraw]: the text itself can't draw outside its padding).
 * [size] and [face] are the heading's, recorded as the line is measured.
 */
internal class HangingMarkSpan(val color: Int) : ReplacementSpan(), LiveMark {
    var size = 0f; var face: Typeface? = null
    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) paint.getFontMetricsInt(fm)
        size = paint.textSize; face = paint.typeface
        return 0
    }
    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) = Unit
}

/**
 * Revealed inline syntax on the cursor's element (the `**`, `[[`, `` ` `` of the element being
 * edited). Like [HiddenSpan] it takes no room, over exactly the same characters, so revealing an
 * element never re-wraps its paragraph or moves a line below: Write's layout with the marks shown
 * is the folded layout, which is Read's. The editor draws the marks itself ([LiveEditText.onDraw]),
 * small, in the bold cut and [color], raised over the words' edges in the leading above the line.
 * [opening] says the mark comes before its element's words (`**` before, `](url)` after).
 * [size], [face] and [shift] are the text's where the mark sits, recorded as the line is measured.
 */
internal class GhostSpan(val color: Int, val opening: Boolean = true) : ReplacementSpan(), LiveMark {
    var size = 0f; var face: Typeface? = null; var shift = 0
    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) paint.getFontMetricsInt(fm)
        size = paint.textSize; face = paint.typeface; shift = (paint as? TextPaint)?.baselineShift ?: 0
        return 0
    }
    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) = Unit
}

/** A block marker shown on the cursor line (a quote's `> `, a list's `- `): faint, in its own room. */
internal class MarkerSpan(color: Int) : ForegroundColorSpan(color), LiveMark
