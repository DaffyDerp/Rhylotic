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
    }

    @Test fun anOpeningQuoteGoesWithTheLetterAndHangsIntoTheMargin() {
        for (scale in listOf(1f, 1.3f, 2f)) for (font in FontChoice.entries) {
            val d = density(scale)
            val body = reading(font)
            val capFamily = dropCapFamily(body.fontFamily)
            val quoted = AnnotatedString("\u201C" + paragraph.text)
            val room = hangRoom(d)
            val g = dropCapGeometry(quoted, body, capFamily, width(d), d, resolver, hangRoomPx = room) ?: continue
            val label = "$font at $scale"
            assertEquals("\u201C", g.opener)
            assertEquals("H", g.letter)
            assertTrue(g.side.text.startsWith("ollyhocks"))

            // Measured as drawn: the letter's ink from its layout origin, the quote's from its own.
            val letterInk = ink(capFamily, "H", g.capFontSizePx)
            val letterLeft = g.capOrigin.x + letterInk.left
            val openerPx = g.openerLayout!!.layoutInput.style.fontSize.value * d.density
            val q = ink(capFamily, "\u201C", openerPx)
            val quoteLeft = g.openerOrigin.x + q.left
            val quoteRight = g.openerOrigin.x + q.right
            val quoteTop = g.openerOrigin.y + g.openerLayout!!.firstBaseline + q.top
            println("$label: quote ink ${quoteLeft}..$quoteRight, letter ink from $letterLeft, room $room")
            // The letter stands on the text edge and the quote hangs outside it, within the margin; only
            // when the margin is full does the letter step in, by no more than the quote couldn't hang.
            assertTrue("$label: quote left $quoteLeft vs room $room", quoteLeft >= -room - 1f)
            assertTrue("$label: letter ink left $letterLeft", abs(letterLeft) <= 1f || (letterLeft > 0f && abs(quoteLeft + room) <= 1f))
            assertTrue("$label: quote right $quoteRight", quoteRight < letterLeft - 1f)
            assertTrue("$label: quote hangs ${-quoteLeft}", -quoteLeft > 0.5f * room)
            // 12dp clear of the screen edge (the gutter is 20dp), and never shrunk to a stray mark.
            assertTrue("$label: quote ${quoteLeft + 20f * d.density}px from the edge", quoteLeft + 20f * d.density >= MIN_EDGE_CLEARANCE_DP * d.density - 1f)
            assertTrue("$label: quote at ${openerPx / g.capFontSizePx} of the cap", openerPx / g.capFontSizePx >= MIN_OPENER_SCALE - 0.005f)
            assertTrue("$label: quote top $quoteTop vs cap top ${g.capTop}", abs(quoteTop - g.capTop) <= 1f)
            // And the column beside the cap is where it would be without the quote.
            val plain = dropCapGeometry(paragraph, body, capFamily, width(d), d, resolver, hangRoomPx = room)!!
            assertTrue("$label: column at ${g.sideX} vs ${plain.sideX} unquoted", abs(g.sideX - plain.sideX - g.letterInkLeft) <= 1f)
        }
    }

    @Test fun aQuoteTooWideForTheMarginShrinksThenSetsTheRestInside() {
        val d = density(1f)
        val body = reading(FontChoice.SERIF)
        val capFamily = dropCapFamily(body.fontFamily)
        val quoted = AnnotatedString("\u201C" + paragraph.text)
        val room = 3f * d.density
        val g = dropCapGeometry(quoted, body, capFamily, width(d), d, resolver, hangRoomPx = room)!!
        val openerPx = g.openerLayout!!.layoutInput.style.fontSize.value * d.density
        val q = ink(capFamily, "\u201C", openerPx)
        // It hangs only as far as the margin allows; the letter steps in to make up the rest.
        assertTrue(abs(g.openerOrigin.x + q.left + room) <= 1f)
        assertTrue(g.letterInkLeft > 0f)
        assertTrue(g.capOrigin.x + ink(capFamily, "H", g.capFontSizePx).left > g.openerOrigin.x + q.right)
        // Smaller than a quote with room to hang.
        val roomy = dropCapGeometry(quoted, body, capFamily, width(d), d, resolver)!!
        assertTrue(openerPx < roomy.openerLayout!!.layoutInput.style.fontSize.value * d.density)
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
