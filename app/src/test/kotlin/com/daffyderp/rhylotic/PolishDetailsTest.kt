package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getAlignmentLinePosition
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.designsystem.stackedCardSurface
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.core.model.UserSettings
import com.daffyderp.rhylotic.feature.notes.LockedNotesSectionContent
import com.daffyderp.rhylotic.feature.settings.SettingsContent
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * Small typographic details the last review caught: the reading-font specimens on one baseline, theme
 * swatches capped at a phone's size, the Locks card's names on one edge, and the New note fan's
 * overlapping cards each with an edge of their own.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class PolishDetailsTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun settings() = compose.setContent {
        RhyloticTheme { Surface { SettingsContent(UserSettings(), versionName = "1.0", onBack = null) } }
    }

    /** Where each node's first baseline (or top) falls in the window, in dp. */
    private fun baselines(text: String): List<Float> = compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().indices.map { i ->
        val n = compose.onAllNodes(hasText(text), useUnmergedTree = true)[i]
        val top = with(compose.density) { n.fetchSemanticsNode().boundsInWindow.top.toDp().value }
        top + n.getAlignmentLinePosition(FirstBaseline).value
    }

    @Test fun theFontSpecimensAndTheirNamesEachSitOnOneBaseline() {
        settings()
        // Appearance has grown (eight themes, accents, app icons): the fonts are below the fold.
        compose.onNode(hasText("Mono") and androidx.compose.ui.test.isSelectable(), useUnmergedTree = false).performScrollTo()
        val aa = baselines("Aa")
        assertTrue("three specimens: $aa", aa.size == 3)
        // Within a device pixel (each baseline is rounded to one).
        val px = 1.01f / compose.density.density
        assertTrue("\"Aa\" on one baseline: $aa", aa.max() - aa.min() <= px)
        val names = listOf("Serif", "Sans", "Mono").flatMap { baselines(it) }
        assertTrue("the names on one baseline: $names", names.size == 3 && names.max() - names.min() <= px)
    }

    private fun swatchWidthDp(): Float = with(compose.density) {
        compose.onNode(hasText("Paper") and androidx.compose.ui.test.isSelectable()).fetchSemanticsNode().boundsInWindow.width.toDp().value
    }

    /** Nine choices, three abreast (DESIGN.md §6): on a phone each fills a third of the row, at most 104 dp. */
    @Test fun onAPhoneTheSwatchesFillTheirRow() {
        settings()
        val w = swatchWidthDp()
        assertTrue("a phone's swatch is $w dp", w in 90f..104.5f)
    }

    @Test @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun onATabletTheSwatchesAreNoLargerThanOnAPhone() {
        settings()
        val w = swatchWidthDp()
        assertTrue("a tablet's swatch is $w dp, over a phone's 104", w <= 104.5f)
    }

    @Test fun everyLocksActionStartsOnOneEdge() {
        compose.setContent {
            RhyloticTheme {
                Surface {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        LockedNotesSectionContent(setUp = true, appLockOn = false, fingerprintOn = false, fingerprintAvailable = true, hasRecoveryKey = true, message = null)
                    }
                }
            }
        }
        val lefts = listOf("Lock now", "New password", "New recovery key", "Forgot password?").associateWith { t ->
            with(compose.density) { compose.onNode(hasText(t), useUnmergedTree = true).fetchSemanticsNode().boundsInWindow.left.toDp().value }
        }
        assertTrue("the names start on one edge: $lefts", lefts.values.max() - lefts.values.min() <= 0.5f)
    }

    /**
     * Two fan cards of one colour, the nearer lying over the head of the farther: across the line where
     * they meet there must be something to see (an edge, a shadow), in every theme, or the hand reads as
     * one jagged shape.
     */
    @Test fun overlappingFanCardsEachShowAnEdge() {
        var theme by mutableStateOf(ThemeChoice.LIGHT)
        compose.setContent {
            RhyloticTheme(theme = theme) {
                Box(Modifier.size(300.dp, 200.dp)) {
                    val p = Rhy.palette
                    Box(Modifier.offset(20.dp, 20.dp).size(240.dp, 70.dp).stackedCardSurface(p))
                    Box(Modifier.offset(20.dp, 76.dp).size(240.dp, 70.dp).stackedCardSurface(p).testTag("front"))
                }
            }
        }
        val problems = mutableListOf<String>()
        for (t in listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.NIGHT)) {
            theme = t
            compose.waitForIdle()
            val view = compose.activity.window.decorView
            val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
            val front = compose.onNodeWithTag("front").fetchSemanticsNode().boundsInWindow
            val x = front.center.x.toInt()
            val d = compose.density.density
            fun lum(y: Int): Float { val c = bmp.getPixel(x, y); return 0.299f * ((c shr 16) and 0xFF) + 0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF) }
            // Deep inside the farther card, then across the nearer card's top edge.
            val card = lum((front.top - 16 * d).toInt())
            val across = ((front.top - 6 * d).toInt()..(front.top + 2 * d).toInt()).map { y -> abs(lum(y) - card) }
            val contrast = across.max()
            println("$t: card lum $card, largest step across the edge $contrast")
            if (contrast < 8f) problems += "$t: the cards merge (step $contrast)"
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
