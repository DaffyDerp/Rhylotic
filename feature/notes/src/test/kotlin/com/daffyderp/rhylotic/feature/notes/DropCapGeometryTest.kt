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
            assertEquals(label, if (text.text.startsWith("\u201C")) "\u201CH" else "H", g.initial)
            // Measured here: the rest laid out as given, its line 1 baseline against the initial's as drawn.
            val m = TextMeasurer(resolver, d, LayoutDirection.Ltr, 0)
            val rest = m.measure(g.rest, g.restStyle, constraints = Constraints(maxWidth = width(d, screen)))
            val line1 = g.restY + rest.firstBaseline
            val initialBaseline = g.origin.y + g.layout.firstBaseline
            assertTrue("$label: initial baseline $initialBaseline vs line 1 $line1", abs(initialBaseline - line1) <= 1f)
            // Its ink: on the text edge, rising above line 1 (taller than a body capital) but inside the paragraph's top.
            val ink = ink(capFamily, g.initial, g.fontSizePx)
            assertTrue("$label: ink left ${g.origin.x + ink.left}", abs(g.origin.x + ink.left) <= 1f)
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

    @Test fun anOpeningQuoteGoesWithTheLetterAndHangsIntoTheMargin() {
        var checked = 0
        for (screen in listOf(360, 411)) for (scale in listOf(1f, 1.3f, 2f)) for (font in FontChoice.entries) {
            val d = density(scale)
            val body = reading(font)
            val capFamily = dropCapFamily(body.fontFamily)
            val quoted = AnnotatedString("\u201C" + paragraph.text)
            val room = hangRoom(d)
            val g = dropCapGeometry(quoted, body, capFamily, width(d, screen), d, resolver, hangRoomPx = room) ?: continue
            checked++
            val label = "$font at $scale on ${screen}dp"
            assertEquals("\u201C", g.opener)
            assertEquals("H", g.letter)
            assertTrue(g.side.text.startsWith("ollyhocks"))
            // At normal size every font's quote hangs; at 1.3 Plex Mono's wide quote (0.42em) outgrows a
            // phone's 8dp even at body size and is set inline (checked in aMarginTooNarrow…).
            if (scale == 1f) assertEquals(label, QuoteSetting.HANGING, g.quote)
            if (g.quote == QuoteSetting.INLINE) { println("$label: quote inline"); continue }

            // Measured as drawn: the letter's ink from its layout origin, the quote's from its own.
            val letterInk = ink(capFamily, "H", g.capFontSizePx)
            val letterLeft = g.capOrigin.x + letterInk.left
            val openerPx = g.openerLayout!!.layoutInput.style.fontSize.value * d.density
            val q = ink(capFamily, "\u201C", openerPx)
            val quoteLeft = g.openerOrigin.x + q.left
            val quoteRight = g.openerOrigin.x + q.right
            val quoteTop = g.openerOrigin.y + g.openerLayout!!.firstBaseline + q.top
            println("$label: quote ${openerPx}px ink ${quoteLeft}..$quoteRight, letter ink from $letterLeft, room $room")
            // The letter never steps in: its ink is on the text edge. The quote hangs left of it,
            // within the margin, at least 12dp off the screen's edge (the gutter is 20dp).
            assertTrue("$label: letter ink left $letterLeft", abs(letterLeft) <= 1f)
            assertTrue("$label: quote left $quoteLeft vs room $room", quoteLeft >= -room - 1f)
            assertTrue("$label: quote ${quoteLeft + 20f * d.density}px from the edge", quoteLeft + 20f * d.density >= MIN_EDGE_CLEARANCE_DP * d.density - 1f)
            assertTrue("$label: quote right $quoteRight", quoteRight < letterLeft)
            // Shrunk to fit, but never below body size nor above its full size.
            val bodyPx = with(d) { body.fontSize.toPx() }
            assertTrue("$label: quote ${openerPx}px vs body ${bodyPx}px", openerPx >= bodyPx - 0.5f)
            assertTrue("$label: quote at ${openerPx / g.capFontSizePx} of the cap", openerPx / g.capFontSizePx <= OPENER_SCALE + 0.005f)
            assertTrue("$label: quote top $quoteTop vs cap top ${g.capTop}", abs(quoteTop - g.capTop) <= 1f)
            // And the column beside the cap is where it would be without the quote.
            val plain = dropCapGeometry(paragraph, body, capFamily, width(d, screen), d, resolver, hangRoomPx = room)!!
            assertEquals(label, plain.sideX, g.sideX)
        }
        assertTrue("quoted caps checked: $checked", checked >= 2 * FontChoice.entries.size)
    }

    /** With room to spare (a tablet's 32dp gutter) the quote is set at its full size. */
    @Test fun aWideMarginTakesTheQuoteAtFullSize() {
        val d = density(1f)
        for (font in FontChoice.entries) {
            val body = reading(font)
            val g = dropCapGeometry(AnnotatedString("\u201C" + paragraph.text), body, dropCapFamily(body.fontFamily), width(d), d, resolver, hangRoomPx = hangRoomPx(32f * d.density, d.density))!!
            val room = hangRoomPx(32f * d.density, d.density)
            val q = ink(dropCapFamily(body.fontFamily), "\u201C", g.quoteFontSizePx)
            // Full size, or (Plex Mono's wide quote) as large as fills the room, well above body size.
            val full = abs(g.quoteFontSizePx / g.capFontSizePx - OPENER_SCALE) <= 0.005f
            val fills = abs(q.width() + OPENER_GAP_EM * g.quoteFontSizePx - room) <= 1f
            assertTrue("$font: quote at ${g.quoteFontSizePx / g.capFontSizePx} of the cap", full || (fills && g.quoteFontSizePx / g.capFontSizePx >= 0.38f))
            assertEquals("$font", QuoteSetting.HANGING, g.quote)
            assertTrue("$font", abs(g.letterInkLeft) <= 0.01f)
        }
    }

    /** Body size with its gap won't fit, but body size alone will: it closes up to the letter, its left on the 12dp line. */
    @Test fun aTightMarginClosesTheBodySizeQuoteUpToTheLetter() {
        val d = density(1f)
        val body = reading(FontChoice.SERIF)
        val capFamily = dropCapFamily(body.fontFamily)
        val bodyPx = with(d) { body.fontSize.toPx() }
        val quoteInk = ink(capFamily, "\u201C", bodyPx).width()
        val room = quoteInk + 1f * d.density // ink plus 1dp: less than the 0.08em gap a body quote wants
        assertTrue(room < quoteInk + OPENER_GAP_EM * bodyPx)
        val g = dropCapGeometry(AnnotatedString("\u201C" + paragraph.text), body, capFamily, width(d), d, resolver, hangRoomPx = room)!!
        assertEquals(QuoteSetting.HANGING, g.quote)
        assertEquals(bodyPx, g.quoteFontSizePx, 0.5f)
        val q = ink(capFamily, "\u201C", g.quoteFontSizePx)
        assertTrue("quote left ${g.openerOrigin.x + q.left} vs -$room", abs(g.openerOrigin.x + q.left + room) <= 1f)
        assertTrue(abs(g.letterInkLeft) <= 0.01f)
        assertTrue(g.openerOrigin.x + q.right < g.capOrigin.x + ink(capFamily, "H", g.capFontSizePx).left)
    }

    /** A margin narrower than a body-size quote (no real gutter is): the quote is set inline at body size, at the text edge. */
    @Test fun aMarginTooNarrowForEvenABodySizeQuoteSetsItInline() {
        val d = density(1f)
        val body = reading(FontChoice.SERIF)
        val capFamily = dropCapFamily(body.fontFamily)
        val g = dropCapGeometry(AnnotatedString("\u201C" + paragraph.text), body, capFamily, width(d), d, resolver, hangRoomPx = 3f * d.density)!!
        assertEquals(QuoteSetting.INLINE, g.quote)
        val bodyPx = with(d) { body.fontSize.toPx() }
        assertEquals(bodyPx, g.quoteFontSizePx, 0.5f)
        val q = ink(capFamily, "\u201C", g.quoteFontSizePx)
        assertTrue("quote left ${g.openerOrigin.x + q.left}", abs(g.openerOrigin.x + q.left) <= 1f)
        val letterLeft = g.capOrigin.x + ink(capFamily, "H", g.capFontSizePx).left
        assertTrue("letter after the quote: $letterLeft", letterLeft > g.openerOrigin.x + q.right)
        // Top-aligned with the cap, on line 1.
        assertTrue(abs(g.openerOrigin.y + g.openerLayout!!.firstBaseline + q.top - g.capTop) <= 1f)
    }

    @Test fun quoteFitShrinksToBodySizeThenClosesUpThenGoesInline() {
        // A quote 0.3em wide, a 26px body, a 60px full size, 12px of room, 1.5px least gap.
        val roomy = quoteFit(0.3f, 100f, 26f, 60f, 1.5f)
        assertEquals(QuoteFit(60f, OPENER_GAP_EM * 60f, QuoteSetting.HANGING), roomy)
        val shrunk = quoteFit(0.3f, 12f, 26f, 60f, 1.5f)
        assertEquals(QuoteSetting.HANGING, shrunk.setting)
        assertEquals(12f / (0.3f + OPENER_GAP_EM), shrunk.px, 0.01f)
        assertEquals(12f, 0.3f * shrunk.px + shrunk.gap, 0.01f)
        val closed = quoteFit(0.3f, 9.5f, 26f, 60f, 1.5f)
        assertEquals(QuoteSetting.HANGING, closed.setting); assertEquals(26f, closed.px, 0.001f); assertEquals(9.5f - 0.3f * 26f, closed.gap, 0.001f)
        assertEquals(QuoteSetting.INLINE, quoteFit(0.3f, 8f, 26f, 60f, 1.5f).setting)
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
