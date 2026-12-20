package com.daffyderp.rhylotic.feature.notes

import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyFonts
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * A three-line drop cap, set from the type's real metrics.
 *
 * The body is measured with TextMeasurer: baselines b1 and b3 of the first and third lines beside
 * the cap. Cap heights come from the glyph outline of a capital H (Paint.getTextPath) in the
 * actual typefaces. The cap's font size is chosen so that its cap height spans
 * (b3 − b1) + body cap height; its baseline is put on b3, so its top lands on line 1's cap top.
 * The paragraph runs beside it a fifth of an em from its ink, then full width from line 4.
 *
 * The column beside the cap must hold a real line: at least [MIN_SIDE_CHARS] average characters of
 * the body at its current size, with no line beside the cap falling short of [MIN_SIDE_FILL] of it
 * (at large text sizes a narrow column breaks into a ragged stack of single words, which no book
 * setter would allow). When it can't, the paragraph opens with a raised initial instead: the
 * letter set about [RAISED_SCALE] times the body, standing on line 1's baseline and rising above
 * it, with no column to wrap ([raisedInitialGeometry]). So every paragraph of three or more lines
 * keeps its opening at every text size.
 *
 * An opening quote is set at a size matched to the cap ([OPENER_SCALE] of it), top-aligned with the
 * cap. Its gap is measured to the letter's leftmost ink in the rows the quote occupies (a T's
 * crossbar, an H's stem; the far-off foot of an A doesn't count, so the quote tucks over it):
 * [OPENER_GAP_EM] of the quote, never under [MIN_OPENER_GAP_DP]. Where the margin has room it hangs
 * there, as in fine book typography: the letter's ink keeps the text edge and the quote hangs to its
 * left, never nearer the window's edge than [MIN_EDGE_CLEARANCE_DP], shrinking to fit down to
 * [MIN_HANG_SCALE] of the cap. The margin is the real one beside the text ([LocalReadingMargin]): on a
 * tablet, the gutter and the space beside the 620dp reading column. Where it would have to shrink
 * further (a phone's 8dp of hang room beside a cap of 100px or more) it would be a speck off the cap's
 * corner, so it is set inline instead, at its full size: its ink on the text edge, the letter after it.
 * A raised initial's quote follows the same rules at the initial's size.
 */

/** How a paragraph opens: a three-line drop cap, or a raised initial where the column would be too narrow. */
internal sealed interface ParagraphOpening

/** How an opening quote is set beside a drop cap. */
internal enum class QuoteSetting {
    /** No opening quote. */
    NONE,
    /** In the margin, left of the letter, which keeps the text edge. */
    HANGING,
    /** At the text edge, at its full size beside the cap, the letter after it: where hanging would shrink it to a speck. */
    INLINE,
}

/** The cap and the paragraph around it, in pixels from the paragraph's top left. */
internal data class DropCapGeometry(
    /** The letter set large: one code point. */
    val letter: String,
    /** Opening punctuation set before the letter, smaller and top-aligned with it; "" when none. */
    val opener: String,
    val capFontSizePx: Float,
    /** The letter, laid out at [capFontSizePx]; drawn with its top left at [capOrigin]. */
    val capLayout: TextLayoutResult,
    val capOrigin: Offset,
    val openerLayout: TextLayoutResult?,
    val openerOrigin: Offset,
    /** The letter's cap-height line and baseline. */
    val capTop: Float,
    val capBaseline: Float,
    /** Left and right edges of the cap's ink (opener included: a hanging quote's left is negative). */
    val capInkLeft: Float,
    val capInkRight: Float,
    /** Left edge of the letter's own ink: the text edge (0), unless the quote had to be set inline. */
    val letterInkLeft: Float,
    val quote: QuoteSetting,
    /** The opening quote's font size in pixels; 0 when there is none. */
    val quoteFontSizePx: Float,
    /** Right edge of the opening quote's ink; equals [letterInkLeft] when there is none. */
    val openerInkRight: Float,
    val bodyCapHeight: Float,
    val line1Baseline: Float,
    val line3Baseline: Float,
    /** Where the ink of the first letter beside the cap starts. */
    val sideInkLeft: Float,
    /** The first three lines, set [sideWidth] wide at [sideX]. */
    val side: AnnotatedString,
    val sideStyle: TextStyle,
    val sideX: Int,
    val sideWidth: Int,
    /** The rest of the paragraph, full width, its top at [restY]; may be empty. */
    val rest: AnnotatedString,
    val restY: Int,
    val height: Int,
) : ParagraphOpening {
    /** Where the top of a capital sits on line 1. */
    val line1CapTop: Float get() = line1Baseline - bodyCapHeight
}

/**
 * A raised initial: the opening letter set larger in the cap face, its baseline on line 1's, rising
 * above the paragraph; line 1 starts after it and every other line at the text edge. An opening
 * quote, at the initial's size and top-aligned with it, hangs into the margin where it fits (the
 * letter on the text edge), else stands inline before the letter. In pixels from the paragraph's top left.
 */
internal data class RaisedInitialGeometry(
    /** The opening quote, if any, and the letter. */
    val initial: String,
    val letter: String,
    val opener: String,
    val fontSizePx: Float,
    /** [letter], laid out at [fontSizePx]; drawn with its top left at [origin]. */
    val layout: TextLayoutResult,
    val origin: Offset,
    /** The opening quote, laid out at [quoteFontSizePx]; drawn with its top left at [openerOrigin]. */
    val openerLayout: TextLayoutResult?,
    val openerOrigin: Offset,
    val quote: QuoteSetting,
    val quoteFontSizePx: Float,
    /** Left and right of the quote's ink; both equal [letterInkLeft] when there is none. */
    val openerInkLeft: Float,
    val openerInkRight: Float,
    /** Left of the letter's ink: the text edge (0), unless the quote stands inline before it. */
    val letterInkLeft: Float,
    /** The initial's ink, quote included (its left is negative when the quote hangs); its top at or below the paragraph's top. */
    val inkLeft: Float,
    val inkRight: Float,
    val inkTop: Float,
    /** Line 1's baseline, which the initial stands on. */
    val baseline: Float,
    /** The rest of the paragraph, full width, its first line indented past the initial; its top at [restY]. */
    val rest: AnnotatedString,
    val restStyle: TextStyle,
    val restY: Int,
    val height: Int,
) : ParagraphOpening

/** Punctuation that may open a drop-capped paragraph; it is set with the letter, never alone. */
private const val OPENERS = "\"'\u201C\u2018\u00AB\u2039\u201E\u201A(["

/** Lines beside the cap. */
internal const val DROP_CAP_LINES = 3

/** Space between the cap's ink and the text beside it, in ems of the body. */
private const val GAP_EM = 0.2f

/** Narrowest column beside the cap, in average characters of the body: below it lines rag badly. */
internal const val MIN_SIDE_CHARS = 18f

/** A line beside the cap shorter than this share of the column (a long word pushed down) is a rag. */
private const val MIN_SIDE_FILL = 0.6f

/**
 * Ordinary prose, measured to find the body's average character width at its size (lowercase,
 * spaces and punctuation in their usual proportions, as a setter's character count assumes).
 */
internal const val AVERAGE_SAMPLE = "and by noon the light had gone round to the gate, so the bed was in shadow again, which is just what they want."

/** An opening quote's size beside a drop cap, as a fraction of the cap's: inline, or hanging where the margin has room. */
internal const val OPENER_SCALE = 0.42f

/**
 * A hanging quote may shrink to fit the margin down to this fraction of the cap; any smaller and it is
 * a speck off the cap's corner, so it is set inline at [OPENER_SCALE] instead.
 */
internal const val MIN_HANG_SCALE = 0.38f

/**
 * Space between a quote's ink and the letter's (in the quote's rows), in ems of the quote. At 0.08 a
 * heavy Plex Mono quote read as touching the T's crossbar, which faces it along the same top line.
 */
internal const val OPENER_GAP_EM = 0.12f

/** The least space between an opening quote's ink and the letter's, in dp, so the two never read as one shape. */
internal const val MIN_OPENER_GAP_DP = 2f

/** A raised initial's size, in multiples of the body's. */
internal const val RAISED_SCALE = 2.2f

/** A hanging quote keeps at least this far from the screen's edge (curved glass, cases, thumbs). */
internal const val MIN_EDGE_CLEARANCE_DP = 12f

/** How far a quote may hang into a margin of [marginPx]: all of it but the edge clearance. */
internal fun hangRoomPx(marginPx: Float, density: Float): Float = (marginPx - MIN_EDGE_CLEARANCE_DP * density).coerceAtLeast(0f)

/**
 * The real margin left of the reading text, from the text edge to the window's (or pane's) edge:
 * the gutter on a phone, the gutter and the space beside the reading column on a tablet. Null where
 * nobody has said; then the gutter is assumed.
 */
internal val LocalReadingMargin = androidx.compose.runtime.compositionLocalOf<androidx.compose.ui.unit.Dp?> { null }

/** The margin beside the reading text: [LocalReadingMargin], or the gutter where it isn't given. */
@Composable
internal fun readingMargin(): androidx.compose.ui.unit.Dp = LocalReadingMargin.current ?: Rhy.spacing.gutter

/** Outlines are measured at this size and scaled, so rounding never shows. */
private const val REF_PX = 1000f

/** The display optical size of the reading family, where it has one. */
internal fun dropCapFamily(reading: FontFamily?): FontFamily = when (reading) {
    null, RhyFonts.Literata, RhyFonts.LiterataTitle -> RhyFonts.LiterataDisplay
    else -> reading
}

internal fun resolveTypeface(resolver: FontFamily.Resolver, family: FontFamily?, weight: FontWeight?, style: FontStyle?): Typeface =
    resolver.resolve(family, weight ?: FontWeight.Normal, style ?: FontStyle.Normal).value as? Typeface ?: Typeface.DEFAULT

/** Ink bounds of [s] drawn at [REF_PX] with its origin at (0, 0); y grows downwards. */
internal fun inkBounds(typeface: Typeface, s: String): RectF {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textSize = REF_PX }
    val r = RectF()
    runCatching { Path().also { paint.getTextPath(s, 0, s.length, 0f, 0f, it) }.computeBounds(r, true) }
    if (r.isEmpty) Rect().also { paint.getTextBounds(s, 0, s.length, it) }.let { r.set(it) }
    return r
}

/**
 * The left edge of [s]'s ink within the rows [top]..[bottom] (at [REF_PX], origin on the baseline, y
 * downwards), or its whole ink's left where those rows hold none.
 */
internal fun inkLeftInRows(typeface: Typeface, s: String, top: Float, bottom: Float): Float {
    val whole = inkBounds(typeface, s)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textSize = REF_PX }
    val path = Path().also { paint.getTextPath(s, 0, s.length, 0f, 0f, it) }
    // The outline cut to the band exactly (path ops, not a pixel region, so thin serifs keep their tips).
    val band = Path().apply { addRect(whole.left - 1f, top, whole.right + 1f, bottom, Path.Direction.CW) }
    val cut = RectF()
    val ok = runCatching { path.op(band, Path.Op.INTERSECT) }.getOrDefault(false)
    if (ok) path.computeBounds(cut, true)
    return if (ok && !cut.isEmpty) maxOf(cut.left, whole.left) else whole.left
}

/** Cap height (of a capital H) per pixel of font size. */
internal fun capHeightRatio(typeface: Typeface): Float = -inkBounds(typeface, "H").top / REF_PX

/** The body's average character width in pixels at its current size, from [AVERAGE_SAMPLE]. */
internal fun averageCharWidth(measurer: TextMeasurer, style: TextStyle): Float =
    measurer.measure(AnnotatedString(AVERAGE_SAMPLE), style, softWrap = false).size.width.toFloat() / AVERAGE_SAMPLE.length

/**
 * Where everything goes, or null when the paragraph should be set plainly: it doesn't open with
 * a letter or figure (after at most two opening marks), it wraps to fewer than three lines at
 * [widthPx], the page is right-to-left, or the column beside the cap would hold fewer than
 * [MIN_SIDE_CHARS] average characters or set a line shorter than [MIN_SIDE_FILL] of itself (then
 * [paragraphOpening] gives a raised initial). An opening quote hangs up to [hangRoomPx] into the margin.
 */
internal fun dropCapGeometry(
    text: AnnotatedString,
    bodyStyle: TextStyle,
    capFamily: FontFamily,
    widthPx: Int,
    density: Density,
    resolver: FontFamily.Resolver,
    layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    hangRoomPx: Float = Float.POSITIVE_INFINITY,
): DropCapGeometry? {
    val (opener, letter) = openingOf(text, layoutDirection, widthPx) ?: return null
    val letterEnd = opener.length + letter.length

    val measurer = TextMeasurer(resolver, density, layoutDirection, cacheSize = 0)
    fun measure(t: AnnotatedString, style: TextStyle, w: Int) = measurer.measure(t, style, constraints = Constraints(maxWidth = w))
    if (measure(text, bodyStyle, widthPx).lineCount < DROP_CAP_LINES) return null

    val bodyPx = with(density) { bodyStyle.fontSize.toPx() }
    val bodyFace = resolveTypeface(resolver, bodyStyle.fontFamily, bodyStyle.fontWeight, bodyStyle.fontStyle)
    val bodyCapHeight = capHeightRatio(bodyFace) * bodyPx
    val capFace = resolveTypeface(resolver, capFamily, FontWeight.Normal, FontStyle.Normal)
    val capRatio = capHeightRatio(capFace)
    val letterInk = inkBounds(capFace, letter)
    val openerInk = if (opener.isEmpty()) null else inkBounds(capFace, opener)
    // The cap is laid out without font scaling: its size is already in pixels.
    val capDensity = Density(density.density, 1f)
    fun capStyle(px: Float) = TextStyle(
        fontFamily = capFamily, fontWeight = FontWeight.Normal, fontSize = (px / density.density).sp,
        letterSpacing = 0.sp, fontFeatureSettings = "kern, lnum",
    )

    val rest = text.subSequence(letterEnd, text.length)
    // The cap's size depends only on the line spacing, so three short lines give it before the width is known.
    val probe = measure(AnnotatedString("H\nH\nH"), bodyStyle, widthPx)
    val spacing = probe.getLineBaseline(2) - probe.getLineBaseline(0)
    var capPx = (spacing + bodyCapHeight) / capRatio
    val scale = capPx / REF_PX
    // The quote hangs in the margin (the letter on the text edge) if it can stay a real size there,
    // else it stands inline at full size, the letter after it.
    // The gap is to the letter's ink in the quote's rows (the cap height down the quote's height at
    // its largest): where the letter's ink there starts right of its leftmost (an A), the quote tucks in.
    val capTopRef = -capRatio * REF_PX
    val insetPx = openerInk?.let { (inkLeftInRows(capFace, letter, capTopRef, capTopRef + it.height() * OPENER_SCALE) - letterInk.left) * scale } ?: 0f
    val room = hangRoomPx.coerceAtLeast(0f)
    val q = openerInk?.let { quoteFit(it.width() / REF_PX, room + insetPx, OPENER_SCALE * capPx, MIN_HANG_SCALE * capPx, MIN_OPENER_GAP_DP * density.density) }
    val letterLeft = if (openerInk != null && q != null && q.setting == QuoteSetting.INLINE) (openerInk.width() / REF_PX * q.px + q.gap - insetPx).coerceAtLeast(0f) else 0f
    val inkRight = letterLeft + letterInk.width() * scale
    // The gap is measured ink to ink: the first letter beside the cap has its own side bearing.
    val sideBearing = rest.text.firstOrNull()?.takeIf { !it.isWhitespace() }?.let { inkBounds(bodyFace, it.toString()).left * bodyPx / REF_PX } ?: 0f
    val sideX = (inkRight + GAP_EM * bodyPx - sideBearing).roundToInt()
    val sideWidth = widthPx - sideX
    if (sideWidth < MIN_SIDE_CHARS * averageCharWidth(measurer, bodyStyle)) return null

    // The three lines beside the cap. Set on their own they must break exactly as they did in the
    // paragraph; if the line breaker would rebalance them, both are set greedily instead.
    fun split(style: TextStyle): Pair<AnnotatedString, TextLayoutResult>? {
        val all = measure(rest, style, sideWidth)
        if (all.lineCount < DROP_CAP_LINES) return null
        val end = if (all.lineCount == DROP_CAP_LINES) rest.length else all.getLineEnd(DROP_CAP_LINES - 1, visibleEnd = false)
        val side = rest.subSequence(0, end)
        val laid = measure(side, style, sideWidth)
        return if (laid.lineCount == DROP_CAP_LINES) side to laid else null
    }
    val sideStyle = if (split(bodyStyle) != null) bodyStyle else bodyStyle.copy(lineBreak = LineBreak.Simple)
    val (side, sideLayout) = split(sideStyle) ?: return null
    // Even a wide enough column rags when a long word falls short of a line: then no cap.
    val lastIsEnd = side.length == rest.length
    for (line in 0 until DROP_CAP_LINES) {
        if (line == DROP_CAP_LINES - 1 && lastIsEnd) break
        if (sideLayout.getLineRight(line) - sideLayout.getLineLeft(line) < MIN_SIDE_FILL * sideWidth) return null
    }

    val b1 = sideLayout.getLineBaseline(0)
    val b3 = sideLayout.getLineBaseline(DROP_CAP_LINES - 1)
    capPx = (b3 - b1 + bodyCapHeight) / capRatio
    val capLayout = measurer.measure(AnnotatedString(letter), capStyle(capPx), density = capDensity)
    val capTop = b1 - bodyCapHeight
    val k = capPx / REF_PX
    val capOrigin = Offset(letterLeft - letterInk.left * k, b3 - capLayout.firstBaseline)

    var openerLayout: TextLayoutResult? = null
    var openerOrigin = Offset.Zero
    var openerInkLeft = letterLeft
    var openerInkRight = letterLeft
    if (openerInk != null && q != null) {
        val ok = q.px / REF_PX
        val laid = measurer.measure(AnnotatedString(opener), capStyle(q.px), density = capDensity)
        // Its top is level with the cap's. Hanging, its ink ends the gap short of the letter's ink in
        // its rows; inline, its ink starts on the text edge and the letter follows.
        if (q.setting == QuoteSetting.INLINE) {
            openerInkLeft = 0f
            openerInkRight = openerInk.width() * ok
        } else {
            openerInkRight = letterLeft + insetPx - q.gap
            openerInkLeft = openerInkRight - openerInk.width() * ok
        }
        val baseline = capTop - openerInk.top * ok
        openerOrigin = Offset(openerInkLeft - openerInk.left * ok, baseline - laid.firstBaseline)
        openerLayout = laid
    }

    val restText = rest.subSequence(side.length, rest.length).let { t ->
        var j = 0
        while (j < t.length && t.text[j].isWhitespace()) j++
        t.subSequence(j, t.length)
    }
    var height = max(sideLayout.size.height, ceil(b3 + letterInk.bottom * k).toInt())
    var restY = 0
    if (restText.isNotEmpty()) {
        val laid = measure(restText, bodyStyle, widthPx)
        // Line 4 keeps the paragraph's rhythm: one line's spacing below line 3.
        restY = (b3 + (b3 - b1) / (DROP_CAP_LINES - 1) - laid.firstBaseline).roundToInt()
        height = max(height, restY + laid.size.height)
    }
    return DropCapGeometry(
        letter = letter, opener = opener, capFontSizePx = capPx,
        capLayout = capLayout, capOrigin = capOrigin, openerLayout = openerLayout, openerOrigin = openerOrigin,
        capTop = capTop, capBaseline = b3, capInkLeft = minOf(openerInkLeft, letterLeft), capInkRight = letterLeft + letterInk.width() * k,
        letterInkLeft = letterLeft, quote = q?.setting ?: QuoteSetting.NONE, quoteFontSizePx = q?.px ?: 0f, openerInkRight = openerInkRight,
        bodyCapHeight = bodyCapHeight, line1Baseline = b1, line3Baseline = b3,
        sideInkLeft = sideX + sideBearing, side = side, sideStyle = sideStyle, sideX = sideX, sideWidth = sideWidth,
        rest = restText, restY = restY, height = height,
    )
}

/**
 * The opening marks (at most two) and the letter or figure after them, or null when the paragraph
 * can't open with an initial: it starts otherwise, the page is right-to-left, or there is no width.
 */
private fun openingOf(text: AnnotatedString, layoutDirection: LayoutDirection, widthPx: Int): Pair<String, String>? {
    if (layoutDirection == LayoutDirection.Rtl || widthPx <= 0) return null
    val s = text.text
    var i = 0
    while (i < s.length && i < 2 && s[i] in OPENERS) i++
    if (i >= s.length) return null
    val cp = s.codePointAt(i)
    if (!Character.isLetterOrDigit(cp)) return null
    return s.substring(0, i) to s.substring(i, i + Character.charCount(cp))
}

/** A quote's size, its gap to the letter (both in px) and how it is set. */
internal data class QuoteFit(val px: Float, val gap: Float, val setting: QuoteSetting)

/** The gap between a quote's ink and the letter's at [px]: [OPENER_GAP_EM] of the quote, never under [minGapPx]. */
internal fun quoteGap(px: Float, minGapPx: Float): Float = maxOf(OPENER_GAP_EM * px, minGapPx)

/**
 * Fits an opening quote whose ink is [inkPerPx] wide per pixel of font size into [roomPx] of margin,
 * with its gap to the letter ([quoteGap]): hanging at [largestPx] if that fits, else as large as
 * fits, down to [smallestHangPx]; where even that won't fit, inline at [largestPx].
 */
internal fun quoteFit(inkPerPx: Float, roomPx: Float, largestPx: Float, smallestHangPx: Float, minGapPx: Float): QuoteFit {
    val byEm = if (inkPerPx + OPENER_GAP_EM > 0f) roomPx / (inkPerPx + OPENER_GAP_EM) else Float.POSITIVE_INFINITY
    // Where the em gap would be under the least gap, the least gap takes its place.
    val fits = if (OPENER_GAP_EM * byEm >= minGapPx) byEm
    else if (inkPerPx > 0f) ((roomPx - minGapPx) / inkPerPx).coerceAtLeast(0f) else Float.POSITIVE_INFINITY
    val px = minOf(fits, largestPx)
    return if (px >= smallestHangPx) QuoteFit(px, quoteGap(px, minGapPx), QuoteSetting.HANGING)
    else QuoteFit(largestPx, quoteGap(largestPx, minGapPx), QuoteSetting.INLINE)
}

/**
 * A raised initial for a paragraph of three or more lines: the letter (with any opening quote) at
 * [RAISED_SCALE] times the body in [capFamily], standing on line 1's baseline. Null in the same
 * cases as [dropCapGeometry] declines outright (no letter, fewer than three lines, right-to-left).
 */
internal fun raisedInitialGeometry(
    text: AnnotatedString,
    bodyStyle: TextStyle,
    capFamily: FontFamily,
    widthPx: Int,
    density: Density,
    resolver: FontFamily.Resolver,
    layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    hangRoomPx: Float = Float.POSITIVE_INFINITY,
): RaisedInitialGeometry? {
    val (opener, letter) = openingOf(text, layoutDirection, widthPx) ?: return null
    val measurer = TextMeasurer(resolver, density, layoutDirection, cacheSize = 0)
    fun measure(t: AnnotatedString, style: TextStyle) = measurer.measure(t, style, constraints = Constraints(maxWidth = widthPx))
    if (measure(text, bodyStyle).lineCount < DROP_CAP_LINES) return null

    val bodyPx = with(density) { bodyStyle.fontSize.toPx() }
    val px = RAISED_SCALE * bodyPx
    val initial = opener + letter
    val capFace = resolveTypeface(resolver, capFamily, FontWeight.Normal, FontStyle.Normal)
    val letterInk = inkBounds(capFace, letter)
    val openerInk = if (opener.isEmpty()) null else inkBounds(capFace, opener)
    val capDensity = Density(density.density, 1f)
    fun capStyle(size: Float) =
        TextStyle(fontFamily = capFamily, fontWeight = FontWeight.Normal, fontSize = (size / density.density).sp, letterSpacing = 0.sp, fontFeatureSettings = "kern, lnum")
    val k = px / REF_PX
    val laid = measurer.measure(AnnotatedString(letter), capStyle(px), density = capDensity)
    // The quote, at the initial's size, hangs in the margin where it fits (a little smaller at most);
    // else it stands inline at the text edge and the letter follows it.
    // As beside a drop cap, the gap is to the letter's ink in the quote's rows.
    val capTopRef = -capHeightRatio(capFace) * REF_PX
    val insetPx = openerInk?.let { (inkLeftInRows(capFace, letter, capTopRef, capTopRef + it.height()) - letterInk.left) * k } ?: 0f
    val q = openerInk?.let {
        quoteFit(it.width() / REF_PX, hangRoomPx.coerceAtLeast(0f) + insetPx, px, px * MIN_HANG_SCALE / OPENER_SCALE, MIN_OPENER_GAP_DP * density.density)
    }
    val letterLeft = if (openerInk != null && q != null && q.setting == QuoteSetting.INLINE) (openerInk.width() / REF_PX * q.px + q.gap - insetPx).coerceAtLeast(0f) else 0f
    // Line 1 picks up where the letter's advance ends, as the next letter of the word would.
    val originX = letterLeft - letterInk.left * k
    val indentPx = originX + laid.getLineRight(0)
    val rest = text.subSequence(initial.length, text.length)
    val restStyle = bodyStyle.copy(textIndent = TextIndent(firstLine = with(density) { indentPx.toSp() }))
    val restLayout = measure(rest, restStyle)
    val b1 = restLayout.firstBaseline
    // The quote's top is level with the letter's cap height.
    val capTopRel = -capHeightRatio(capFace) * px
    val inkTopRel = minOf(letterInk.top * k, if (openerInk != null) capTopRel else 0f)
    // Shift the paragraph down only if the initial would rise past its top.
    val restY = ceil((-(b1 + inkTopRel)).coerceAtLeast(0f)).toInt()
    val baseline = restY + b1
    var openerLayout: TextLayoutResult? = null
    var openerOrigin = Offset.Zero
    var openerInkLeft = letterLeft
    var openerInkRight = letterLeft
    var bottom = letterInk.bottom * k
    if (openerInk != null && q != null) {
        val ok = q.px / REF_PX
        val ol = measurer.measure(AnnotatedString(opener), capStyle(q.px), density = capDensity)
        if (q.setting == QuoteSetting.INLINE) {
            openerInkLeft = 0f
            openerInkRight = openerInk.width() * ok
        } else {
            openerInkRight = letterLeft + insetPx - q.gap
            openerInkLeft = openerInkRight - openerInk.width() * ok
        }
        val ob = baseline + capTopRel - openerInk.top * ok
        openerOrigin = Offset(openerInkLeft - openerInk.left * ok, ob - ol.firstBaseline)
        openerLayout = ol
        bottom = max(bottom, ob - baseline + openerInk.bottom * ok)
    }
    val height = max(restY + restLayout.size.height, ceil(baseline + bottom).toInt())
    return RaisedInitialGeometry(
        initial = initial, letter = letter, opener = opener, fontSizePx = px, layout = laid,
        origin = Offset(originX, baseline - laid.firstBaseline),
        openerLayout = openerLayout, openerOrigin = openerOrigin,
        quote = q?.setting ?: QuoteSetting.NONE, quoteFontSizePx = q?.px ?: 0f,
        openerInkLeft = openerInkLeft, openerInkRight = openerInkRight, letterInkLeft = letterLeft,
        inkLeft = minOf(openerInkLeft, letterLeft), inkRight = letterLeft + letterInk.width() * k, inkTop = baseline + inkTopRel, baseline = baseline,
        rest = rest, restStyle = restStyle, restY = restY, height = height,
    )
}

/** The drop cap where the column beside it holds real lines, else a raised initial; null for a plain paragraph. */
internal fun paragraphOpening(
    text: AnnotatedString,
    bodyStyle: TextStyle,
    capFamily: FontFamily,
    widthPx: Int,
    density: Density,
    resolver: FontFamily.Resolver,
    layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    hangRoomPx: Float = Float.POSITIVE_INFINITY,
): ParagraphOpening? =
    dropCapGeometry(text, bodyStyle, capFamily, widthPx, density, resolver, layoutDirection, hangRoomPx)
        ?: raisedInitialGeometry(text, bodyStyle, capFamily, widthPx, density, resolver, layoutDirection, hangRoomPx)

/**
 * The opening paragraph with a three-line drop cap in the reading family's display cut, in the
 * accent, or a raised initial where the column beside a drop cap would be too narrow (large text
 * on a phone). Set plainly when it wraps to fewer than three lines. TalkBack reads it as the one
 * paragraph it is; its links stay tappable and are offered as actions.
 */
@Composable
internal fun DropCapParagraph(text: AnnotatedString, style: TextStyle) {
    val merged = LocalTextStyle.current.merge(style)
    val capColor = Rhy.palette.accent
    val density = LocalDensity.current
    val resolver = LocalFontFamilyResolver.current
    val direction = LocalLayoutDirection.current
    val capFamily = dropCapFamily(merged.fontFamily)
    // A hanging quote may use the real margin beside the text, short of the edge clearance.
    val hangRoom = hangRoomPx(with(density) { readingMargin().toPx() }, density.density)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val opening = remember(text, merged, capFamily, width, density, resolver, direction, hangRoom) {
            if (constraints.hasBoundedWidth) paragraphOpening(text, merged, capFamily, width, density, resolver, direction, hangRoom) else null
        }
        val full = text
        val whole = Modifier
            .fillMaxWidth()
            .semantics {
                this.text = full
                val links = full.getLinkAnnotations(0, full.length)
                if (links.isNotEmpty()) customActions = links.map { link ->
                    CustomAccessibilityAction("Open ${full.text.substring(link.start, link.end)}") {
                        (link.item as? LinkAnnotation.Clickable)?.linkInteractionListener?.onClick(link.item); true
                    }
                }
            }
        val g = when (opening) {
            null -> { Text(text, style = style); return@BoxWithConstraints }
            is RaisedInitialGeometry -> {
                Layout(
                    content = { BasicText(opening.rest, style = opening.restStyle, modifier = Modifier.clearAndSetSemantics { }) },
                    modifier = whole.drawBehind {
                        opening.openerLayout?.let { drawText(it, color = capColor, topLeft = opening.openerOrigin) }
                        drawText(opening.layout, color = capColor, topLeft = opening.origin)
                    },
                ) { measurables, _ ->
                    val rest = measurables[0].measure(Constraints.fixedWidth(width))
                    layout(width, opening.height) { rest.place(0, opening.restY) }
                }
                return@BoxWithConstraints
            }
            is DropCapGeometry -> opening
        }
        Layout(
            content = {
                BasicText(g.side, style = g.sideStyle, modifier = Modifier.clearAndSetSemantics { })
                if (g.rest.isNotEmpty()) BasicText(g.rest, style = merged, modifier = Modifier.clearAndSetSemantics { })
            },
            modifier = whole
                .drawBehind {
                    g.openerLayout?.let { drawText(it, color = capColor, topLeft = g.openerOrigin) }
                    drawText(g.capLayout, color = capColor, topLeft = g.capOrigin)
                },
        ) { measurables, _ ->
            val side = measurables[0].measure(Constraints.fixedWidth(g.sideWidth))
            val rest = measurables.getOrNull(1)?.measure(Constraints.fixedWidth(width))
            layout(width, g.height) {
                side.place(g.sideX, 0)
                rest?.place(0, g.restY)
            }
        }
    }
}
