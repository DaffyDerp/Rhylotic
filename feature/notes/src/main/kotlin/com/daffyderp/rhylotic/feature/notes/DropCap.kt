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
 * the body at its current size, with no line beside the cap falling short of [MIN_SIDE_FILL] of it,
 * or the paragraph is set without a cap (at large text sizes a narrow column breaks into a ragged
 * stack of single words, which no book setter would allow).
 *
 * An opening quote hangs into the margin, as in fine book typography: the letter's ink sits on the
 * text edge and the quote, smaller and top-aligned with it, hangs to its left. Only as much hangs
 * as the margin can take; if the quote is too wide even at its smallest, the rest is set inside.
 */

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
    /** Left edge of the letter's own ink: the text edge (0) unless a quote was too wide to hang. */
    val letterInkLeft: Float,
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
) {
    /** Where the top of a capital sits on line 1. */
    val line1CapTop: Float get() = line1Baseline - bodyCapHeight
}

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

/**
 * An opening quote is set at this fraction of the cap's size, or down to [MIN_OPENER_SCALE] to hang
 * in a narrow margin. Below about 40% it stops reading as the cap's quote and looks like a stray
 * body-size mark beside a huge letter, so it never shrinks further; the letter steps in instead.
 */
internal const val OPENER_SCALE = 0.42f
internal const val MIN_OPENER_SCALE = 0.38f

/** Space between a hanging quote's ink and the letter's, in fractions of the cap's size. */
private const val OPENER_GAP = 0.035f

/** A hanging quote keeps at least this far from the screen's edge (curved glass, cases, thumbs). */
internal const val MIN_EDGE_CLEARANCE_DP = 12f

/** How far a quote may hang into a margin of [gutterPx]: all of it but the edge clearance. */
internal fun hangRoomPx(gutterPx: Float, density: Float): Float = (gutterPx - MIN_EDGE_CLEARANCE_DP * density).coerceAtLeast(0f)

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

/** Cap height (of a capital H) per pixel of font size. */
internal fun capHeightRatio(typeface: Typeface): Float = -inkBounds(typeface, "H").top / REF_PX

/** The body's average character width in pixels at its current size, from [AVERAGE_SAMPLE]. */
internal fun averageCharWidth(measurer: TextMeasurer, style: TextStyle): Float =
    measurer.measure(AnnotatedString(AVERAGE_SAMPLE), style, softWrap = false).size.width.toFloat() / AVERAGE_SAMPLE.length

/**
 * Where everything goes, or null when the paragraph should be set plainly: it doesn't open with
 * a letter or figure (after at most two opening marks), it wraps to fewer than three lines at
 * [widthPx], the page is right-to-left, or the column beside the cap would hold fewer than
 * [MIN_SIDE_CHARS] average characters or set a line shorter than [MIN_SIDE_FILL] of itself. An opening quote hangs up to [hangRoomPx] into the margin.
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
    if (layoutDirection == LayoutDirection.Rtl || widthPx <= 0) return null
    val s = text.text
    var i = 0
    while (i < s.length && i < 2 && s[i] in OPENERS) i++
    if (i >= s.length) return null
    val cp = s.codePointAt(i)
    if (!Character.isLetterOrDigit(cp)) return null
    val letterEnd = i + Character.charCount(cp)
    val opener = s.substring(0, i)
    val letter = s.substring(i, letterEnd)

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
    // A hanging quote: as large as it should be, smaller if the margin is narrow, and whatever
    // still doesn't fit pushes the letter in from the text edge.
    val room = hangRoomPx.coerceAtLeast(0f)
    val openerGap = OPENER_GAP * capPx
    var openerScale = OPENER_SCALE
    var hang = 0f
    if (openerInk != null) {
        val inkPerScale = openerInk.width() * capPx / REF_PX
        if (inkPerScale * OPENER_SCALE + openerGap > room) openerScale = ((room - openerGap) / inkPerScale).coerceIn(MIN_OPENER_SCALE, OPENER_SCALE)
        hang = inkPerScale * openerScale + openerGap
    }
    val letterLeft = (hang - room).coerceAtLeast(0f)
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
    if (openerInk != null) {
        val ok = (capPx * openerScale) / REF_PX
        val laid = measurer.measure(AnnotatedString(opener), capStyle(capPx * openerScale), density = capDensity)
        // Its ink ends just before the letter's and its top is level with the cap's.
        openerInkRight = letterLeft - openerGap
        openerInkLeft = openerInkRight - openerInk.width() * ok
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
        capTop = capTop, capBaseline = b3, capInkLeft = openerInkLeft, capInkRight = letterLeft + letterInk.width() * k,
        letterInkLeft = letterLeft, openerInkRight = openerInkRight,
        bodyCapHeight = bodyCapHeight, line1Baseline = b1, line3Baseline = b3,
        sideInkLeft = sideX + sideBearing, side = side, sideStyle = sideStyle, sideX = sideX, sideWidth = sideWidth,
        rest = restText, restY = restY, height = height,
    )
}

/**
 * The opening paragraph with a three-line drop cap in the reading family's display cut, in the
 * accent. Set plainly when it wraps to fewer than three lines. TalkBack reads it as the one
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
    // A hanging quote may use the page's side margin, short of the edge clearance.
    val hangRoom = hangRoomPx(with(density) { Rhy.spacing.gutter.toPx() }, density.density)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val g = remember(text, merged, capFamily, width, density, resolver, direction, hangRoom) {
            if (constraints.hasBoundedWidth) dropCapGeometry(text, merged, capFamily, width, density, resolver, direction, hangRoom) else null
        }
        if (g == null) {
            Text(text, style = style)
            return@BoxWithConstraints
        }
        val full = text
        Layout(
            content = {
                BasicText(g.side, style = g.sideStyle, modifier = Modifier.clearAndSetSemantics { })
                if (g.rest.isNotEmpty()) BasicText(g.rest, style = merged, modifier = Modifier.clearAndSetSemantics { })
            },
            modifier = Modifier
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
