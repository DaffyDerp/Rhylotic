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

    /** The column of a 411dp phone with the reading gutters, in pixels. */
    private fun width(d: Density) = with(d) { (411 - 2 * 20).toFloat() * density }.toInt()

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
        for (scale in listOf(1f, 1.3f, 2f)) for (font in FontChoice.entries) {
            val d = density(scale)
            val body = reading(font)
            val capFamily = dropCapFamily(body.fontFamily)
            val g = dropCapGeometry(paragraph, body, capFamily, width(d), d, resolver)
            val label = "$font at $scale"
            assertNotNull(label, g); g!!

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

    @Test fun anOpeningQuoteGoesWithTheLetter() {
        val d = density(1f)
        val body = reading(FontChoice.SERIF)
        val quoted = AnnotatedString("\u201C" + paragraph.text)
        val g = dropCapGeometry(quoted, body, dropCapFamily(body.fontFamily), width(d), d, resolver)!!
        assertEquals("\u201C", g.opener)
        assertEquals("H", g.letter)
        assertTrue(g.side.text.startsWith("ollyhocks"))
        // The quote sits inside the cap's box, top-aligned, before the letter.
        assertNotNull(g.openerLayout)
        assertTrue(g.openerOrigin.x + 0.5f >= -g.openerLayout!!.size.width)
        assertTrue(g.capOrigin.x > g.openerOrigin.x)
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
