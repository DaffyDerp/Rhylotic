package com.daffyderp.rhylotic.feature.notes

import android.content.Context
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.designsystem.RhyFeatures
import com.daffyderp.rhylotic.core.designsystem.RhyFonts
import com.daffyderp.rhylotic.core.designsystem.family
import com.daffyderp.rhylotic.core.model.FontChoice
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The drop cap's geometry, checked against metrics measured here independently: the cap's top on
 * line 1's cap height and its baseline on line 3's, in every reading font at three font scales.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class DropCapGeometryTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val resolver by lazy { createFontFamilyResolver(context) }

    /** Rhy.type.reading, as the theme builds it for each font. */
    private fun reading(font: FontChoice) =
        TextStyle(fontFamily = font.family(), fontSize = 17.5.sp, lineHeight = 28.sp, fontFeatureSettings = RhyFeatures.READING)

    private val paragraph = AnnotatedString(
        "Hollyhocks went in along the north wall this morning, six of them from the seed swap, " +
            "staked against the wind that comes over the field in March. The soil there is heavy, " +
            "so each hole got a spadeful of grit and a little leaf mould before planting.",
    )

    /** The column of a 411dp phone (or [screenDp]) with the reading gutters, in pixels. */
    private fun width(d: Density, screenDp: Int = 411) = with(d) { (screenDp - 2 * 20).toFloat() * density }.toInt()

    /** The room a quote may hang into, as the paragraph gives it: most of the 20dp gutter. */
    private fun hangRoom(d: Density) = hangRoomPx(20f * d.density, d.density)

    /** The body's average character width, measured here from ordinary prose (not the code's own sample). */
    private fun averageChar(d: Density, body: TextStyle): Float {
        val prose = "the soil there is heavy, so each hole got a spadeful of grit and a little leaf mould before planting."
        return TextMeasurer(resolver, d, LayoutDirection.Ltr, 0).measure(AnnotatedString(prose), body, softWrap = false).size.width.toFloat() / prose.length
    }

    /** Ink bounds of [s] in [font] at [px], from its outline; y grows downwards. */
    private fun ink(font: androidx.compose.ui.text.font.FontFamily, s: String, px: Float): RectF {
        val face = resolveTypeface(resolver, font, null, null)
        val path = Path()
        Paint().apply { typeface = face; textSize = px }.getTextPath(s, 0, s.length, 0f, 0f, path)
        return RectF().also { path.computeBounds(it, true) }
    }

    @After fun resetScale() = RuntimeEnvironment.setFontScale(1f)

    private fun density(scale: Float): Density {
        RuntimeEnvironment.setFontScale(scale)
        return Density(context)
    }

    /** Cap height of H at [px], from its outline (integer glyph bounds are rounded at Skia's cache size). */
    private fun capHeight(font: androidx.compose.ui.text.font.FontFamily, px: Float): Float {
        val face = resolveTypeface(resolver, font, null, null)
        val path = Path()
        Paint().apply { typeface = face; textSize = px }.getTextPath("H", 0, 1, 0f, 0f, path)
        return -RectF().also { path.computeBounds(it, true) }.top
    }

    @Test fun capSpansLineOneCapHeightToLineThreeBaselineInEveryFontAndScale() {
        var checked = 0
        for (scale in listOf(1f, 1.3f, 2f)) for (font in FontChoice.entries) {
            val d = density(scale)
            val body = reading(font)
            val capFamily = dropCapFamily(body.fontFamily)
            val g = dropCapGeometry(paragraph, body, capFamily, width(d), d, resolver)
            val label = "$font at $scale"
            println("$label: ${g?.let { "side ${it.sideWidth}px = ${"%.1f".format(it.sideWidth / averageChar(d, body))} chars" } ?: "no cap"}")
            // Up to 1.3 every font has room for the cap on a phone; at 2.0 it may give way (tested below).
            if (scale < 2f) assertNotNull(label, g)
            if (g == null) continue
            checked++

            val m = TextMeasurer(resolver, d, LayoutDirection.Ltr, 0)
            val side = m.measure(g.side, g.sideStyle, constraints = Constraints(maxWidth = g.sideWidth))
            assertEquals(label, 3, side.lineCount)
            val b1 = side.getLineBaseline(0)
            val b3 = side.getLineBaseline(2)
            val bodyPx = with(d) { body.fontSize.toPx() }
            val line1CapTop = b1 - capHeight(body.fontFamily!!, bodyPx)

            // The cap as it is drawn: its layout's baseline at its origin, its cap height from the font.
            val capBaseline = g.capOrigin.y + g.capLayout.firstBaseline
            val capTop = capBaseline - capHeight(capFamily, g.capFontSizePx)
            assertTrue("$label: cap top $capTop vs line 1 cap top $line1CapTop", abs(capTop - line1CapTop) <= 1f)
            assertTrue("$label: cap baseline $capBaseline vs line 3 baseline $b3", abs(capBaseline - b3) <= 1f)

            // Tight beside it, and line 4 one line below line 3, full width.
            val gapEm = (g.sideInkLeft - g.capInkRight) / bodyPx
            assertTrue("$label: gap $gapEm em", gapEm in 0.15f..0.25f)
            assertTrue(label, g.rest.isNotEmpty())
            val rest = m.measure(g.rest, body, constraints = Constraints(maxWidth = width(d)))
            assertTrue("$label: line 4", abs(g.restY + rest.firstBaseline - (b3 + (b3 - b1) / 2)) <= 1f)
            // Nothing lost or doubled at the seams.
            assertEquals(label, paragraph.text.replace(" ", ""), (g.letter + g.side.text + g.rest.text).replace(" ", ""))
        }
        assertTrue("caps checked: $checked", checked >= 2 * FontChoice.entries.size)
    }

    @Test fun theColumnBesideTheCapHoldsARealLineOrThereIsNoCap() {
        for (screen in listOf(360, 411)) for (scale in listOf(1f, 1.3f, 2f)) for (font in FontChoice.entries) {
            val d = density(scale)
            val body = reading(font)
            val g = dropCapGeometry(paragraph, body, dropCapFamily(body.fontFamily), width(d, screen), d, resolver, hangRoomPx = hangRoom(d))
            val label = "$font at $scale on ${screen}dp"
            println("$label: ${g?.let { "side ${it.sideWidth}px, lines ${it.side.text.length / 3f} chars" } ?: "no cap"}")
            if (g == null) continue
            val avg = averageChar(d, body)
            assertTrue("$label: column ${g.sideWidth / avg} average characters", g.sideWidth / avg >= MIN_SIDE_CHARS - 1f)
            // As set: each of the three lines beside the cap holds a phrase, not a word.
            val m = TextMeasurer(resolver, d, LayoutDirection.Ltr, 0)
            val side = m.measure(g.side, g.sideStyle, constraints = Constraints(maxWidth = g.sideWidth))
            for (line in 0 until 3) {
                val chars = side.getLineEnd(line, visibleEnd = true) - side.getLineStart(line)
                assertTrue("$label: line ${line + 1} holds $chars characters", chars >= 12)
                assertTrue("$label: line ${line + 1} fills ${(side.getLineRight(line) - side.getLineLeft(line)) / g.sideWidth}", side.getLineRight(line) - side.getLineLeft(line) >= 0.55f * g.sideWidth)
            }
        }
    }

    @Test fun atTheLargestTextOnASmallPhoneTheCapGivesWayRatherThanRag() {
        // The review's case: 2.0 on a 360dp phone left "oved the / foxgloves / to the shade" beside the cap.
        val d = density(2f)
        for (font in FontChoice.entries) {
            val body = reading(font)
            val g = dropCapGeometry(paragraph, body, dropCapFamily(body.fontFamily), width(d, 360), d, resolver, hangRoomPx = hangRoom(d))
            assertNull("$font at 2.0 on a small phone: ${g?.side}", g)
            // It opens with a raised initial instead.
            assertTrue("$font: a raised initial", paragraphOpening(paragraph, body, dropCapFamily(body.fontFamily), width(d, 360), d, resolver, hangRoomPx = hangRoom(d)) is RaisedInitialGeometry)
        }
    }

    /**
     * Where the column is too narrow for a drop cap (2.0 on phones), the first letter is set larger, in
     * the cap face, standing on line 1's baseline: the paragraph keeps its opening at every scale.
     */
    @Test fun atDoubleTextOnPhonesTheParagraphOpensWithARaisedInitial() {
        val d = density(2f)
        var raised = 0
        for (screen in listOf(360, 411)) for (font in FontChoice.entries) for (text in listOf(paragraph, AnnotatedString("\u201C" + paragraph.text))) {
            val body = reading(font)
            val capFamily = dropCapFamily(body.fontFamily)
            val label = "$font at 2.0 on ${screen}dp${if (text.text.startsWith("\u201C")) ", quoted" else ""}"
            val g = paragraphOpening(text, body, capFamily, width(d, screen), d, resolver, hangRoomPx = hangRoom(d))
            // The drop cap's own threshold still holds: where its column has real lines (Work Sans on
            // the wider phone), it stays.
            if (dropCapGeometry(text, body, capFamily, width(d, screen), d, resolver, hangRoomPx = hangRoom(d)) != null) {
                assertTrue("$label: the drop cap", g is DropCapGeometry); println("$label: drop cap"); continue
            }
            raised++
            assertTrue("$label: $g", g is RaisedInitialGeometry)
            g as RaisedInitialGeometry
            val bodyPx = with(d) { body.fontSize.toPx() }
            assertTrue("$label: initial at ${g.fontSizePx / bodyPx}x the body", g.fontSizePx / bodyPx in 2f..2.4f)
            val quoted = text.text.startsWith("\u201C")
            assertEquals(label, if (quoted) "\u201CH" else "H", g.initial)
            assertEquals(label, "H", g.letter)
            // Measured here: the rest laid out as given, its line 1 baseline against the initial's as drawn.
            val m = TextMeasurer(resolver, d, LayoutDirection.Ltr, 0)
            val rest = m.measure(g.rest, g.restStyle, constraints = Constraints(maxWidth = width(d, screen)))
            val line1 = g.restY + rest.firstBaseline
            val initialBaseline = g.origin.y + g.layout.firstBaseline
            assertTrue("$label: initial baseline $initialBaseline vs line 1 $line1", abs(initialBaseline - line1) <= 1f)
            // Its ink: on the text edge (the quote's, where a phone's 8dp can't take it hanging, else the
            // letter's), rising above line 1 (taller than a body capital) but inside the paragraph's top.
            val ink = ink(capFamily, g.letter, g.fontSizePx)
            if (quoted) {
                assertEquals(label, QuoteSetting.INLINE, g.quote)
                val q = ink(capFamily, "\u201C", g.quoteFontSizePx)
                val quoteLeft = g.openerOrigin.x + q.left
                val quoteRight = g.openerOrigin.x + q.right
                assertTrue("$label: quote ink left $quoteLeft", abs(quoteLeft) <= 1f)
                assertEquals("$label: quote at the initial's size", g.fontSizePx, g.quoteFontSizePx, 0.5f)
                assertTrue("$label: ink gap ${g.origin.x + ink.left - quoteRight}px", g.origin.x + ink.left - quoteRight >= MIN_OPENER_GAP_DP * d.density - 0.5f)
                val quoteTop = g.openerOrigin.y + g.openerLayout!!.firstBaseline + q.top
                assertTrue("$label: quote top $quoteTop vs cap top ${initialBaseline - capHeight(capFamily, g.fontSizePx)}", abs(quoteTop - (initialBaseline - capHeight(capFamily, g.fontSizePx))) <= 1f)
            } else {
                assertTrue("$label: ink left ${g.origin.x + ink.left}", abs(g.origin.x + ink.left) <= 1f)
            }
            val inkTop = initialBaseline + ink.top
            assertTrue("$label: ink top $inkTop", inkTop >= -1f)
            assertTrue("$label: rises above line 1's capitals", initialBaseline - inkTop > 1.8f * capHeight(body.fontFamily!!, bodyPx))
            // Line 1 starts after the initial; line 2 at the text edge (no wrapped column).
            assertTrue("$label: line 1 from ${rest.getBoundingBox(0).left}", rest.getBoundingBox(0).left + 0.5f >= g.origin.x + ink.right)
            assertTrue(label, rest.lineCount >= 2 && rest.getLineLeft(1) <= 1f)
            // Nothing lost or doubled.
            assertEquals(label, text.text, g.initial + g.rest.text)
        }
        // Every font on the small phone, and most on the larger one.
        assertTrue("raised initials checked: $raised", raised >= 2 * (FontChoice.entries.size + 2))
    }

    @Test fun atNormalSizeThePhoneKeepsTheThreeLineDropCap() {
        for (screen in listOf(360, 411)) for (font in FontChoice.entries) {
            val d = density(1f)
            val body = reading(font)
            assertTrue("$font on ${screen}dp", paragraphOpening(paragraph, body, dropCapFamily(body.fontFamily), width(d, screen), d, resolver, hangRoomPx = hangRoom(d)) is DropCapGeometry)
        }
    }

    @Test fun literataUsesItsDisplayCutOtherFontsThemselves() {
        assertEquals(RhyFonts.LiterataDisplay, dropCapFamily(FontChoice.SERIF.family()))
        assertEquals(RhyFonts.WorkSans, dropCapFamily(FontChoice.SANS.family()))
        assertEquals(RhyFonts.PlexMono, dropCapFamily(FontChoice.MONO.family()))
    }

    @Test fun aParagraphOfTwoLinesHasNoDropCap() {
        val d = density(1f)
        val body = reading(FontChoice.SERIF)
        val two = AnnotatedString("Hollyhocks went in along the north wall this morning, six of them.")
        val lines = TextMeasurer(resolver, d, LayoutDirection.Ltr, 0).measure(two, body, constraints = Constraints(maxWidth = width(d))).lineCount
        assertEquals(2, lines)
        assertNull(dropCapGeometry(two, body, dropCapFamily(body.fontFamily), width(d), d, resolver))
        // Nor a raised initial, at any size.
        assertNull(paragraphOpening(two, body, dropCapFamily(body.fontFamily), width(d), d, resolver))
        val d2 = density(2f)
        val short = AnnotatedString("Hollyhocks went in.")
        assertNull(paragraphOpening(short, body, dropCapFamily(body.fontFamily), width(d2, 360), d2, resolver))
    }

    /** The quote as drawn, measured here: its size, ink edges and top; the letter's ink left. */
    private data class Drawn(val px: Float, val left: Float, val right: Float, val top: Float, val letterLeft: Float)

    private fun drawn(g: DropCapGeometry, capFamily: androidx.compose.ui.text.font.FontFamily, d: Density): Drawn {
        val letterInk = ink(capFamily, g.letter, g.capFontSizePx)
        val px = g.openerLayout!!.layoutInput.style.fontSize.value * d.density
        val q = ink(capFamily, g.opener, px)
        return Drawn(px, g.openerOrigin.x + q.left, g.openerOrigin.x + q.right, g.openerOrigin.y + g.openerLayout!!.firstBaseline + q.top, g.capOrigin.x + letterInk.left)
    }

    /**
     * The review's case: at body size the hanging quote was a speck off the corner of a 100px cap, and
     * in Plex Mono it touched the M's stem. Now: never under 0.38 of the cap, top-aligned with it, 2dp
     * or more of clear space between the inks; hanging only where the margin can take it that large,
     * else inline at the text edge with the letter after it.
     */
    @Test fun anOpeningQuoteIsSizedToTheCapAndNeverTouchesTheLetter() {
        var checked = 0
        for (screen in listOf(360, 411)) for (scale in listOf(1f, 1.3f, 2f)) for (font in FontChoice.entries) for (letter in listOf("H", "M")) {
            val d = density(scale)
            val body = reading(font)
            val capFamily = dropCapFamily(body.fontFamily)
            val text = AnnotatedString("\u201C" + letter + paragraph.text.drop(1))
            val room = hangRoom(d)
            val g = dropCapGeometry(text, body, capFamily, width(d, screen), d, resolver, hangRoomPx = room) ?: continue
            checked++
            val label = "$font at $scale on ${screen}dp, $letter"
            assertEquals("\u201C", g.opener)
            assertEquals(letter, g.letter)
            assertTrue(g.side.text.startsWith("ollyhocks"))
            val q = drawn(g, capFamily, d)
            println("$label: ${g.quote} quote ${q.px}px (${q.px / g.capFontSizePx} of the cap) ink ${q.left}..${q.right}, letter from ${q.letterLeft}, room $room")
            // A real size beside the cap, top-aligned with it, and clear of the letter by 2dp.
            assertTrue("$label: quote at ${q.px / g.capFontSizePx} of the cap", q.px / g.capFontSizePx in MIN_HANG_SCALE - 0.005f..OPENER_SCALE + 0.005f)
            assertTrue("$label: quote top ${q.top} vs cap top ${g.capTop}", abs(q.top - g.capTop) <= 1f)
            assertTrue("$label: ink gap ${q.letterLeft - q.right}px", q.letterLeft - q.right >= MIN_OPENER_GAP_DP * d.density - 0.5f)
            // A phone's 8dp of hang room can't hold a quote of 0.38 of a cap this size: it stands inline.
            assertEquals(label, QuoteSetting.INLINE, g.quote)
            assertTrue("$label: quote ink left ${q.left}", abs(q.left) <= 1f)
            // The column beside the cap starts its gap after the letter, which follows the quote.
            assertTrue(label, g.sideInkLeft > g.capInkRight)
        }
        assertTrue("quoted caps checked: $checked", checked >= 2 * 2 * FontChoice.entries.size)
    }

    /** With room in the margin (a 56dp margin) the quote hangs at its full size and the letter keeps the text edge. */
    @Test fun aWideMarginHangsTheQuoteAtFullSize() {
        val d = density(1f)
        val room = hangRoomPx(56f * d.density, d.density)
        for (font in FontChoice.entries) {
            val body = reading(font)
            val capFamily = dropCapFamily(body.fontFamily)
            val g = dropCapGeometry(AnnotatedString("\u201C" + paragraph.text), body, capFamily, width(d), d, resolver, hangRoomPx = room)!!
            val q = drawn(g, capFamily, d)
            val label = "$font: quote ${q.px / g.capFontSizePx} of the cap, ink ${q.left}..${q.right}, letter from ${q.letterLeft}"
            println(label)
            assertEquals(label, QuoteSetting.HANGING, g.quote)
            assertEquals(label, OPENER_SCALE, q.px / g.capFontSizePx, 0.005f)
            assertTrue(label, abs(q.letterLeft) <= 1f)
            assertTrue(label, q.left >= -room - 1f)
            assertTrue(label, q.letterLeft - q.right >= MIN_OPENER_GAP_DP * d.density - 0.5f)
            assertTrue(label, abs(q.top - g.capTop) <= 1f)
            // The column beside the cap is where it would be without the quote.
            assertEquals(label, dropCapGeometry(paragraph, body, capFamily, width(d), d, resolver, hangRoomPx = room)!!.sideX, g.sideX)
        }
    }

    /** A margin that holds the quote at 0.38 of the cap hangs it there; one pixel less and it stands inline at full size. */
    @Test fun belowTheSmallestHangingSizeTheQuoteGoesInline() {
        val d = density(1f)
        for (font in FontChoice.entries) {
            val body = reading(font)
            val capFamily = dropCapFamily(body.fontFamily)
            val text = AnnotatedString("\u201C" + paragraph.text)
            val capPx = dropCapGeometry(paragraph, body, capFamily, width(d), d, resolver)!!.capFontSizePx
            val smallest = MIN_HANG_SCALE * capPx
            val need = ink(capFamily, "\u201C", smallest).width() + quoteGap(smallest, MIN_OPENER_GAP_DP * d.density)
            val hung = dropCapGeometry(text, body, capFamily, width(d), d, resolver, hangRoomPx = need + 0.5f)!!
            assertEquals("$font with ${need + 0.5f}px", QuoteSetting.HANGING, hung.quote)
            assertTrue("$font: ${hung.quoteFontSizePx / capPx}", hung.quoteFontSizePx / capPx >= MIN_HANG_SCALE - 0.005f)
            val inline = dropCapGeometry(text, body, capFamily, width(d), d, resolver, hangRoomPx = need - 1.5f)!!
            assertEquals("$font with ${need - 1.5f}px", QuoteSetting.INLINE, inline.quote)
            assertEquals("$font", OPENER_SCALE, inline.quoteFontSizePx / inline.capFontSizePx, 0.005f)
            val q = drawn(inline, capFamily, d)
            assertTrue("$font: quote ink left ${q.left}", abs(q.left) <= 1f)
            assertTrue("$font: letter after the quote", q.letterLeft - q.right >= MIN_OPENER_GAP_DP * d.density - 0.5f)
        }
    }

    @Test fun quoteFitHangsShrinksToItsSmallestThenGoesInlineAtFullSize() {
        // A quote 0.3em wide, 60px at full size, 54px at its smallest hanging, a 4px least gap.
        val roomy = quoteFit(0.3f, 100f, 60f, 54f, 4f)
        assertEquals(QuoteFit(60f, OPENER_GAP_EM * 60f, QuoteSetting.HANGING), roomy)
        val shrunk = quoteFit(0.3f, 23f, 60f, 54f, 4f)
        assertEquals(QuoteSetting.HANGING, shrunk.setting)
        assertEquals(23f / (0.3f + OPENER_GAP_EM), shrunk.px, 0.01f)
        assertEquals(23f, 0.3f * shrunk.px + shrunk.gap, 0.01f)
        // Too small to hang: inline at full size, still 4px clear of the letter (or 0.12em, if more).
        assertEquals(QuoteFit(60f, OPENER_GAP_EM * 60f, QuoteSetting.INLINE), quoteFit(0.3f, 20f, 60f, 54f, 4f))
        assertEquals(QuoteFit(20f, 4f, QuoteSetting.INLINE), quoteFit(0.3f, 7f, 20f, 18f, 4f))
        // A small quote whose em gap is under the least gap: the least gap is kept, hanging or inline.
        val small = quoteFit(0.3f, 12f, 20f, 18f, 4f)
        assertEquals(QuoteSetting.HANGING, small.setting); assertEquals(4f, small.gap, 0.001f); assertTrue(0.3f * small.px + small.gap <= 12.001f)
    }

    /** A raised initial's quote hangs into a margin that can take it at the initial's size; the letter keeps the text edge. */
    @Test fun aRaisedInitialsQuoteHangsWhereTheMarginTakesIt() {
        val d = density(2f)
        for (font in FontChoice.entries) {
            val body = reading(font)
            val capFamily = dropCapFamily(body.fontFamily)
            val text = AnnotatedString("\u201C" + paragraph.text)
            val bodyPx = with(d) { body.fontSize.toPx() }
            val px = RAISED_SCALE * bodyPx
            val room = ink(capFamily, "\u201C", px).width() + quoteGap(px, MIN_OPENER_GAP_DP * d.density) + 1f
            val g = raisedInitialGeometry(text, body, capFamily, width(d, 360), d, resolver, hangRoomPx = room)!!
            val label = "$font"
            assertEquals(label, QuoteSetting.HANGING, g.quote)
            assertEquals(label, px, g.quoteFontSizePx, 0.5f)
            val letter = ink(capFamily, "H", g.fontSizePx)
            val q = ink(capFamily, "\u201C", g.quoteFontSizePx)
            val letterLeft = g.origin.x + letter.left
            val quoteLeft = g.openerOrigin.x + q.left
            val quoteRight = g.openerOrigin.x + q.right
            println("$label: hanging quote ink $quoteLeft..$quoteRight, letter from $letterLeft, room $room")
            assertTrue("$label: letter ink left $letterLeft", abs(letterLeft) <= 1f)
            assertTrue("$label: quote left $quoteLeft vs room $room", quoteLeft >= -room - 1f)
            assertTrue("$label: ink gap ${letterLeft - quoteRight}", letterLeft - quoteRight >= MIN_OPENER_GAP_DP * d.density - 0.5f)
            val baseline = g.origin.y + g.layout.firstBaseline
            val quoteTop = g.openerOrigin.y + g.openerLayout!!.firstBaseline + q.top
            assertTrue("$label: quote top $quoteTop", abs(quoteTop - (baseline - capHeight(capFamily, g.fontSizePx))) <= 1f)
            // Line 1 still starts after the letter.
            val rest = TextMeasurer(resolver, d, LayoutDirection.Ltr, 0).measure(g.rest, g.restStyle, constraints = Constraints(maxWidth = width(d, 360)))
            assertTrue(label, rest.getBoundingBox(0).left + 0.5f >= g.origin.x + letter.right)
            // One pixel less: inline at the initial's size, its ink on the text edge, the letter after it.
            val inline = raisedInitialGeometry(text, body, capFamily, width(d, 360), d, resolver, hangRoomPx = room - 2f - (px - px * MIN_HANG_SCALE / OPENER_SCALE))!!
            assertEquals(label, QuoteSetting.INLINE, inline.quote)
            assertTrue(label, abs(inline.openerOrigin.x + ink(capFamily, "\u201C", inline.quoteFontSizePx).left) <= 1f)
        }
    }

    /**
     * The gap is measured to the letter's ink in the rows the quote occupies. A T's crossbar is its
     * leftmost ink there (the gap counts from it, not the stem); an A's apex is far right of its foot,
     * so an inline quote tucks over the foot, still the gap clear of the A's ink in its own rows.
     */
    @Test fun theQuotesGapIsToTheLettersInkInTheQuotesRows() {
        val d = density(1f)
        for (font in FontChoice.entries) {
            val body = reading(font)
            val capFamily = dropCapFamily(body.fontFamily)
            val face = resolveTypeface(resolver, capFamily, null, null)
            val capTop = -capHeightRatio(face) * 1000f
            val band = capTop..capTop + 0.42f * 300f
            // T: the crossbar is the leftmost ink in the quote's rows, far left of the stem.
            val bar = inkLeftInRows(face, "T", band.start, band.endInclusive)
            val stem = inkLeftInRows(face, "T", capTop * 0.5f, capTop * 0.4f)
            assertTrue("$font T: crossbar from $bar, stem from $stem", bar < stem - 100f)
            // A: its ink in the quote's rows starts well right of its foot.
            val aFoot = inkBounds(face, "A").left
            val aTop = inkLeftInRows(face, "A", band.start, band.endInclusive)
            assertTrue("$font A: top ink at $aTop vs foot $aFoot", aTop > aFoot + 100f)
            for (letter in listOf("T", "A")) {
                val g = dropCapGeometry(AnnotatedString("\u201C" + letter + paragraph.text.drop(1)), body, capFamily, width(d), d, resolver, hangRoomPx = hangRoom(d))!!
                // T stands inline on a phone; over an A's foot there is room enough to hang.
                if (letter == "T") assertEquals(QuoteSetting.INLINE, g.quote)
                val q = drawn(g, capFamily, d)
                // The letter's ink in the quote's own rows (from the outline at the drawn size), and the gap to it.
                val k = g.capFontSizePx / 1000f
                val quoteBottom = (q.top - (g.capOrigin.y + g.capLayout.firstBaseline)) / k + (ink(capFamily, g.opener, q.px).height()) / k
                val rowsLeft = g.capOrigin.x + inkLeftInRows(face, letter, capTop, quoteBottom) * k
                val gap = rowsLeft - q.right
                println("$font $letter: quote ${q.left}..${q.right}, letter's ink in the quote's rows from $rowsLeft, whole from ${q.letterLeft}, gap $gap")
                assertTrue("$font $letter: gap $gap", gap >= maxOf(OPENER_GAP_EM * q.px, MIN_OPENER_GAP_DP * d.density) - 0.75f)
                if (g.quote == QuoteSetting.INLINE) assertTrue("$font $letter: quote ink on the text edge", abs(q.left) <= 1f)
                else assertTrue("$font $letter: the letter keeps the text edge", abs(q.letterLeft) <= 1f && q.left >= -hangRoom(d) - 1f)
                if (letter == "A") assertTrue("$font A: the quote tucks over the foot (letter from ${q.letterLeft}, quote to ${q.right})", q.letterLeft < q.right + OPENER_GAP_EM * q.px - 1f)
            }
        }
    }

    @Test fun aParagraphNotOpeningWithALetterIsSetPlainly() {
        val d = density(1f)
        val body = reading(FontChoice.SERIF)
        for (start in listOf("\u2014 ", "\u201C ", "* ", "\u201C\u201C\u201C")) {
            assertNull(start, dropCapGeometry(AnnotatedString(start + paragraph.text), body, dropCapFamily(body.fontFamily), width(d), d, resolver))
        }
    }

    @Test fun rightToLeftIsSetPlainly() {
        val d = density(1f)
        val body = reading(FontChoice.SERIF)
        assertNull(dropCapGeometry(paragraph, body, dropCapFamily(body.fontFamily), width(d), d, resolver, LayoutDirection.Rtl))
    }
}
