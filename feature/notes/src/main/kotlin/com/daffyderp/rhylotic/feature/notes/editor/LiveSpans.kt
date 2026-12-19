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
 * spell-check suggestions, selection).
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

/** A task checkbox drawn in place of `- [ ] ` / `- [x] `; tapping it toggles the task. */
internal class CheckboxSpan(val done: Boolean, private val ink: Int, private val accent: Int, private val onAccent: Int) : ReplacementSpan(), LiveMark {
    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) paint.getFontMetricsInt(fm)
        return (paint.textSize * 1.55f).toInt()
    }
    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val size = paint.textSize * 0.92f
        val cy = y - paint.textSize * 0.36f
        val r = RectF(x + paint.textSize * 0.04f, cy - size / 2, x + paint.textSize * 0.04f + size, cy + size / 2)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val corner = size * 0.24f
        if (done) {
            p.color = accent; p.style = Paint.Style.FILL
            canvas.drawRoundRect(r, corner, corner, p)
            p.color = onAccent; p.style = Paint.Style.STROKE; p.strokeWidth = size * 0.12f; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
            val path = android.graphics.Path().apply {
                moveTo(r.left + size * 0.24f, r.top + size * 0.52f)
                lineTo(r.left + size * 0.43f, r.top + size * 0.70f)
                lineTo(r.left + size * 0.77f, r.top + size * 0.32f)
            }
            canvas.drawPath(path, p)
        } else {
            p.color = ink; p.style = Paint.Style.STROKE; p.strokeWidth = size * 0.09f; p.alpha = 150
            r.inset(p.strokeWidth / 2, p.strokeWidth / 2)
            canvas.drawRoundRect(r, corner, corner, p)
        }
    }
}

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

/** Footnote references sit raised and small. */
internal class RaiseSpan : MetricAffectingSpan(), LiveMark {
    override fun updateMeasureState(p: TextPaint) { p.baselineShift += (p.ascent() / 3).toInt(); p.textSize *= 0.72f }
    override fun updateDrawState(p: TextPaint) { p.baselineShift += (p.ascent() / 3).toInt(); p.textSize *= 0.72f }
}

/** A quote's rule in the margin. */
internal class QuoteBarSpan(private val color: Int, private val width: Float, private val gap: Float) : LeadingMarginSpan, LiveMark {
    override fun getLeadingMargin(first: Boolean) = (width + gap).toInt()
    override fun drawLeadingMargin(c: Canvas, p: Paint, x: Int, dir: Int, top: Int, baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int, first: Boolean, layout: Layout) {
        val old = p.color; val style = p.style
        p.color = color; p.style = Paint.Style.FILL
        val (t, b) = withoutEdgeInsets(p, top, baseline, bottom, text, start, end)
        c.drawRect(x.toFloat(), t, x + dir * width, b, p)
        p.color = old; p.style = style
    }
}

/** A tinted block behind whole lines: code fences and callouts. */
internal class BlockSpan(private val color: Int, private val radius: Float, private val first: Boolean, private val last: Boolean) : LineBackgroundSpan, LiveMark {
    override fun drawBackground(c: Canvas, p: Paint, left: Int, right: Int, top: Int, baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int, lineNumber: Int) {
        val old = p.color
        p.color = color
        val (t, b) = withoutEdgeInsets(p, top, baseline, bottom, text, start, end)
        val r = RectF(left.toFloat(), t, right.toFloat(), b)
        if (first || last) {
            c.save(); c.clipRect(r)
            val grown = RectF(r.left, if (first) r.top else r.top - radius * 2, r.right, if (last) r.bottom else r.bottom + radius * 2)
            c.drawRoundRect(grown, radius, radius, p)
            c.restore()
        } else c.drawRect(r, p)
        p.color = old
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
internal class ShortLineSpan(private val factor: Float) : android.text.style.LineHeightSpan, LiveMark {
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
        val h = fm.descent - fm.ascent
        val target = (h * factor).toInt()
        val cut = h - target
        fm.ascent += cut / 2; fm.descent -= cut - cut / 2
        fm.top = minOf(fm.top, fm.ascent).let { fm.ascent }; fm.bottom = fm.descent
    }
}

/**
 * Room above the first line and below the last, as line height rather than view padding: a text
 * view clips scrolling text at its padding, which would leave dead bands under a header drawn over
 * the top and above the toolbar. Covering the whole text, it survives every edit.
 */
internal class EdgeInsetSpan(val top: Int, val bottom: Int) : android.text.style.LineHeightSpan {
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
        if (start == 0) { fm.ascent -= top; fm.top -= top }
        if (end >= text.length) { fm.descent += bottom; fm.bottom += bottom }
    }
}

/**
 * The first and last lines carry the editor's edge insets in their height; backgrounds and margin
 * rules drawn on those lines stop at the text, not at the inset.
 */
internal fun withoutEdgeInsets(p: Paint, top: Int, baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int): Pair<Float, Float> {
    val fm = p.fontMetrics
    val pad = p.textSize * 0.35f
    val t = if (start == 0) maxOf(top.toFloat(), baseline + fm.ascent - pad) else top.toFloat()
    val b = if (end >= text.length) minOf(bottom.toFloat(), baseline + fm.descent + pad) else bottom.toFloat()
    return t to b
}

/** Space above a heading (on its first line), so sections breathe as they do in the reading view. */
internal class SpaceAboveSpan(private val px: Int) : android.text.style.LineHeightSpan, LiveMark {
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
        if (start == 0) return
        if (text is android.text.Spanned && text.getSpanStart(this) != start) return
        fm.ascent -= px; fm.top -= px
    }
}
