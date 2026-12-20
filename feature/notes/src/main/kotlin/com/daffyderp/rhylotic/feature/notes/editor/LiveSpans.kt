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
        val t = top.toFloat(); val b = bottom.toFloat()
        c.drawRect(x.toFloat(), t, x + dir * width, b, p)
        p.color = old; p.style = style
    }
}

/** A tinted block behind whole lines: code fences and callouts. */
internal class BlockSpan(private val color: Int, private val radius: Float, private val first: Boolean, private val last: Boolean) : LineBackgroundSpan, LiveMark {
    override fun drawBackground(c: Canvas, p: Paint, left: Int, right: Int, top: Int, baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int, lineNumber: Int) {
        val old = p.color
        p.color = color
        val t = top.toFloat(); val b = bottom.toFloat()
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
internal class ShortLineSpan(private val factor: Float) : android.text.style.LineHeightSpan, LiveMark {
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
        val h = fm.descent - fm.ascent
        val target = (h * factor).toInt()
        val cut = h - target
        fm.ascent += cut / 2; fm.descent -= cut - cut / 2
        fm.top = minOf(fm.top, fm.ascent).let { fm.ascent }; fm.bottom = fm.descent
    }
}


/** Space above a heading (on its first line), so sections breathe as they do in the reading view. */
internal class SpaceAboveSpan(private val px: Int) : android.text.style.LineHeightSpan, LiveMark {
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
        if (start == 0) return
        if (text is android.text.Spanned && text.getSpanStart(this) != start) return
        fm.ascent -= px; fm.top -= px
    }
}

/** Marks the opening heading folded because it repeats the title (see LiveStyler.styleEcho). Draws nothing. */
internal class TitleEchoSpan : LiveMark

/**
 * The last visible character of the folded title heading, drawn as itself followed by [label] in
 * small capitals, so the line says why it is quiet. Only drawing: the text is unchanged.
 */
internal class EchoTailSpan(private val label: String, private val color: Int) : ReplacementSpan(), LiveMark {
    private fun labelPaint(p: Paint) = TextPaint(p).apply {
        textSize = p.textSize * 0.8f; fontFeatureSettings = "smcp, c2sc"; letterSpacing = 0.05f; color = this@EchoTailSpan.color
    }
    private fun gap(p: Paint) = p.textSize * 0.6f
    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) paint.getFontMetricsInt(fm)
        return (paint.measureText(text, start, end) + gap(paint) + labelPaint(paint).measureText(label)).toInt()
    }
    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val old = paint.color
        paint.color = color
        canvas.drawText(text, start, end, x, y.toFloat(), paint)
        paint.color = old
        canvas.drawText(label, x + paint.measureText(text, start, end) + gap(paint), y.toFloat(), labelPaint(paint))
    }
}

/**
 * Table preview: the pipe (with the spaces around it) between two cells, drawn as [width] px of
 * space so the next cell starts at its column, with a faint hairline at [ruleAt] px in (none if
 * negative). The pipe is still the text underneath; on the cursor's row the raw Markdown shows.
 */
internal class CellGapSpan(val width: Int, private val ruleAt: Float, private val color: Int) : ReplacementSpan(), LiveMark {
    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) paint.getFontMetricsInt(fm)
        return width
    }
    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        if (ruleAt < 0) return
        val old = paint.color; val w = paint.strokeWidth
        paint.color = color; paint.strokeWidth = maxOf(1f, paint.textSize / 18f)
        val rx = x + ruleAt
        canvas.drawLine(rx, y - paint.textSize * 0.82f, rx, y + paint.textSize * 0.24f, paint)
        paint.color = old; paint.strokeWidth = w
    }
}

/** Table preview: the divider row under the header, drawn as one hairline [length] px long. */
internal class TableRuleSpan(private val color: Int, private val length: Float) : LineBackgroundSpan, LiveMark {
    override fun drawBackground(c: Canvas, p: Paint, left: Int, right: Int, top: Int, baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int, lineNumber: Int) {
        val old = p.color; val w = p.strokeWidth
        p.color = color; p.strokeWidth = maxOf(1f, p.textSize / 18f)
        val cy = (top + bottom) / 2f
        c.drawLine(left.toFloat(), cy, minOf(right.toFloat(), left + length), cy, p)
        p.color = old; p.strokeWidth = w
    }
}
