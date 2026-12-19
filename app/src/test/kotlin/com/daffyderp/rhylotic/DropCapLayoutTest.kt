package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.FontChoice
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The drop cap as drawn. Measured from pixels: the cap's ink top must sit on line 1's capitals
 * and its ink bottom on line 3's baseline, within a pixel, in every reading font at three font
 * scales. And TalkBack hears the paragraph once, whole.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h1400dp-hdpi")
class DropCapLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** Capitals only (flat tops, flat bottoms), so ink edges are exactly cap height and baseline. */
    private val capitals = List(30) { i -> "HHHHHHHH".take(2 + (i * 5) % 7) }.joinToString(" ")

    private fun note(body: String) = SampleData.editorFormatted.copy(title = "Planting", body = body)

    @Test fun capTopAndBaselineMeetLinesOneAndThreeInEveryFontAndScale() {
        var font by mutableStateOf(FontChoice.SERIF)
        var density by mutableStateOf<Density?>(null)
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalDensity provides (density ?: LocalDensity.current)) {
                RhyloticTheme(font = font) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        EditorContent(note(capitals), emptyList(), emptyList(), EditorActions())
                    }
                }
            }
        }
        val problems = mutableListOf<String>()
        for (scale in listOf(1f, 1.3f, 2f)) for (choice in FontChoice.entries) {
            // The system's font scaling (non-linear above 1.0 on Android 14), without restarting the activity.
            val app = ApplicationProvider.getApplicationContext<android.content.Context>()
            density = Density(app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { fontScale = scale }))
            font = choice
            compose.waitForIdle()
            val px = paragraphPixels(capitals)
            if (!hasAccent(px)) {
                // At 2.0 a phone's column is too narrow for a real line beside the cap: set plainly.
                println("$choice at $scale: no drop cap")
                if (scale < 2f) problems += "$choice at $scale: no drop cap"
                continue
            }
            val m = measureInk(px)
            val label = "$choice at $scale: cap rows ${m.capTop}..${m.capBottom}, line 1 top ${m.line1Top}, line 3 bottom ${m.line3Bottom}, gap ${m.gap}px"
            println(label)
            if (abs(m.capTop - m.line1Top) > 1 || abs(m.capBottom - m.line3Bottom) > 1) problems += label
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** The window drawn into a bitmap, cut to the paragraph's bounds (and [leftExtra] px of margin), as rows of RGB. */
    private fun paragraphPixels(text: String, leftExtra: Int = 0): Array<IntArray> {
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        val b = compose.onNode(hasText(text)).fetchSemanticsNode().boundsInWindow
        val left = b.left.toInt() - leftExtra; val top = b.top.toInt()
        val w = (b.right.toInt() - left).coerceAtMost(bmp.width - left)
        val h = (b.bottom.toInt() - top).coerceAtMost(bmp.height - top)
        return Array(h) { y -> IntArray(w) { x -> bmp.getPixel(left + x, top + y) and 0xFFFFFF } }
    }

    /** Paper's oxblood accent: red well above green, unlike the near-black ink or the ivory page. */
    private fun accentLike(c: Int) = ((c shr 16) and 0xFF) - ((c shr 8) and 0xFF) > 45
    private fun hasAccent(px: Array<IntArray>) = px.any { row -> row.any(::accentLike) }

    private data class Ink(val capTop: Int, val capBottom: Int, val line1Top: Int, val line3Bottom: Int, val gap: Int)

    /**
     * Paper palette: the accent is a burgundy (red well above green), the ink a near-black. A pixel
     * counts as accent or ink when it is at least half covered, so both edges are judged alike.
     */
    private fun measureInk(px: Array<IntArray>): Ink {
        fun r(c: Int) = (c shr 16) and 0xFF
        fun g(c: Int) = (c shr 8) and 0xFF
        fun b(c: Int) = c and 0xFF
        fun lum(c: Int) = 0.299f * r(c) + 0.587f * g(c) + 0.114f * b(c)
        val bg = px[0][px[0].size - 1]
        val all = px.flatMap { it.asList() }
        val accentRef = all.maxBy { r(it) - g(it) }
        val inkRef = all.filter { r(it) - g(it) < 20 }.minBy { lum(it) }
        fun accentCov(c: Int) = ((r(c) - g(c)) - (r(bg) - g(bg))).toFloat() / ((r(accentRef) - g(accentRef)) - (r(bg) - g(bg)))
        fun inkCov(c: Int) = (lum(bg) - lum(c)) / (lum(bg) - lum(inkRef))
        val h = px.size
        val w = px[0].size
        val capRows = (0 until h).filter { y -> (0 until w).any { x -> accentCov(px[y][x]) >= 0.5f } }
        val capRight = (0 until w).last { x -> capRows.any { y -> accentCov(px[y][x]) >= 0.5f } }
        val inkRows = (0 until h).filter { y -> (capRight + 2 until w).any { x -> accentCov(px[y][x]) < 0.25f && inkCov(px[y][x]) >= 0.5f } }
        val bands = mutableListOf<IntRange>()
        for (y in inkRows) if (bands.isNotEmpty() && bands.last().last == y - 1) bands[bands.size - 1] = bands.last().first..y else bands += y..y
        val sideLeft = (capRight + 2 until w).first { x -> inkRows.any { y -> y <= bands[2].last && inkCov(px[y][x]) >= 0.5f && accentCov(px[y][x]) < 0.25f } }
        return Ink(capRows.first(), capRows.last(), bands[0].first, bands[2].last, sideLeft - capRight - 1)
    }

    /** The review's case: font scale 2.0 on a 360dp phone, where the cap left "oved the / foxgloves / to the shade". */
    @Test fun atTheLargestTextOnASmallPhoneTheParagraphIsSetWithoutARaggedCap() {
        val para = "Moved the foxgloves to the shade by the wall this morning, six of them from the seed swap, " +
            "staked against the wind that comes over the field in March. The soil there is heavy, so each hole got a spadeful of grit."
        var font by mutableStateOf(FontChoice.SERIF)
        var density by mutableStateOf<Density?>(null)
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalDensity provides (density ?: LocalDensity.current)) {
                RhyloticTheme(font = font) {
                    // A small phone's width inside the tall test window.
                    Surface(Modifier.width(360.dp).fillMaxHeight(), color = MaterialTheme.colorScheme.background) {
                        EditorContent(note(para), emptyList(), emptyList(), EditorActions())
                    }
                }
            }
        }
        val app = ApplicationProvider.getApplicationContext<android.content.Context>()
        for (scale in listOf(1f, 2f)) for (choice in FontChoice.entries) {
            density = Density(app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { fontScale = scale }))
            font = choice
            compose.waitForIdle()
            val px = paragraphPixels(para)
            if (scale == 1f) {
                // At normal size the small phone has room: the cap is there.
                assertTrue("$choice at 1.0 should have a drop cap", hasAccent(px))
            } else {
                assertTrue("$choice at 2.0 on a small phone should be set plainly", !hasAccent(px))
                // Plain: the first line's ink starts at the text edge (give or take a side bearing), not beside a cap.
                val bg = px[0][px[0].size - 1]
                fun lum(c: Int) = 0.299f * ((c shr 16) and 0xFF) + 0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF)
                val inkRows = px.indices.filter { y -> px[y].any { lum(bg) - lum(it) > 80 } }
                val firstLine = inkRows.takeWhile { it - inkRows.first() < 20 }
                val left = px[0].indices.first { x -> firstLine.any { y -> lum(bg) - lum(px[y][x]) > 80 } }
                assertTrue("$choice at 2.0: first line starts at x=$left", left <= 10)
            }
        }
    }

    @Test fun anOpeningQuoteHangsAsFarAsTheMarginAllows() {
        val quoted = "\u201C" + capitals
        var font by mutableStateOf(FontChoice.SERIF)
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                RhyloticTheme(font = font) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        EditorContent(note(quoted), emptyList(), emptyList(), EditorActions())
                    }
                }
            }
        }
        val margin = with(compose.density) { 20.dp.toPx() }.toInt()
        for (choice in FontChoice.entries) {
            font = choice
            compose.waitForIdle()
            // The paragraph and the whole gutter to its left; x = margin is the text edge.
            val px = paragraphPixels(quoted, leftExtra = margin)
            val accentRows = px.indices.filter { y -> px[y].any(::accentLike) }
            assertTrue("$choice: a drop cap", accentRows.isNotEmpty())
            val top = accentRows.first(); val bottom = accentRows.last()
            // The letter is the accent in the cap's lower half (the quote sits at the top only).
            val lower = (top + bottom) / 2..bottom
            val letterLeft = px[0].indices.first { x -> lower.any { y -> accentLike(px[y][x]) } }
            val quoteCols = (0 until letterLeft - 1).filter { x -> accentRows.any { y -> accentLike(px[y][x]) } }
            val label = "$choice: quote x ${quoteCols.firstOrNull()}..${quoteCols.lastOrNull()}, letter from $letterLeft, text edge $margin"
            println(label)
            assertTrue(label, quoteCols.isNotEmpty())
            // The quote hangs into the margin as far as it can while keeping 12dp off the screen's
            // edge; what doesn't fit steps the letter in, by no more than the part that couldn't hang.
            val clearance = with(compose.density) { 12.dp.toPx() }.toInt()
            assertTrue("$label: the quote keeps 12dp off the edge", quoteCols.first() >= clearance - 1)
            assertTrue("$label: the quote hangs", quoteCols.first() < margin)
            assertTrue("$label: the letter is on the text edge or stepped in", letterLeft >= margin - 1)
            assertTrue("$label: stepped in by no more than the overflow", letterLeft - margin <= (quoteCols.last() - quoteCols.first() + 1) - (margin - clearance) + with(compose.density) { 6.dp.toPx() }.toInt())
            assertTrue(label, quoteCols.last() < letterLeft)
            // Top-aligned with the cap.
            val quoteTop = accentRows.first { y -> quoteCols.any { x -> accentLike(px[y][x]) } }
            assertTrue(label, abs(quoteTop - top) <= 1)
        }
    }

    @Test fun talkBackReadsTheParagraphOnceAndWhole() {
        val para = "Moved the foxgloves to the shade by the wall this morning, six of them from the seed swap, " +
            "staked against the wind that comes over the field in March. See [[Seed list]] for the rest."
        val spoken = para.replace("[[Seed list]]", "Seed list")
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                RhyloticTheme { Surface(Modifier.fillMaxSize()) { EditorContent(note(para), emptyList(), emptyList(), EditorActions()) } }
            }
        }
        for (unmerged in listOf(false, true)) {
            val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = unmerged).fetchSemanticsNodes()
            val texts = nodes.flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }
            assertEquals("the paragraph, once (unmerged=$unmerged)", 1, texts.count { it == spoken })
            // No stray first letter, and no piece of the paragraph read on its own.
            assertTrue(texts.toString(), texts.none { it == "M" || (it != spoken && it.isNotBlank() && spoken.contains(it) && it.length > 3) })
        }
        // Its link is still reachable without touch.
        val node = compose.onNode(hasText(spoken)).fetchSemanticsNode()
        val actions = node.config.getOrNull(SemanticsActions.CustomActions).orEmpty().map { it.label }
        assertTrue(actions.toString(), "Open Seed list" in actions)
    }
}
