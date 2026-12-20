package com.daffyderp.rhylotic

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.palette
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.feature.backup.BackupNudgeContent
import com.daffyderp.rhylotic.feature.notes.DockPrimary
import com.daffyderp.rhylotic.feature.notes.DockWay
import com.daffyderp.rhylotic.feature.notes.Place
import com.daffyderp.rhylotic.feature.notes.PlacesDock
import com.daffyderp.rhylotic.feature.notes.newNoteDockPrimary
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** How the dock, the two panes and the backup nudge actually draw: read back from real pixels. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-hdpi")
class DockLooksTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** The window's content as drawn (a software draw of the compose view), in root coordinates. */
    private class Pixels(val bitmap: android.graphics.Bitmap) {
        val width get() = bitmap.width
        val height get() = bitmap.height
        operator fun get(x: Int, y: Int) = Color(bitmap.getPixel(x.coerceIn(0, width - 1), y.coerceIn(0, height - 1)))
    }

    private fun drawn(): Pixels {
        compose.waitForIdle()
        val view = compose.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
        val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnIdle { view.draw(android.graphics.Canvas(bitmap)) }
        return Pixels(bitmap)
    }

    private val themes = listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.NIGHT)

    private fun contrast(a: Color, b: Color): Float {
        val la = a.luminance(); val lb = b.luminance()
        return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
    }

    private val primary = DockPrimary("New task", RhyIcons.Tasks, onClick = {}, ways = listOf(DockWay("Voice note", RhyIcons.Mic, start = {})))

    /**
     * The current place wears a silk bookmark in the accent, hanging from the dock's top edge and
     * centred over its cell, wide enough to read as a marker (not a 3dp bar like a text cursor);
     * the other places wear none. Checked in Paper, Ink and Lamplight.
     */
    private fun assertBookmarkOnTasks(where: String) {
        var theme by mutableStateOf(themes.first())
        compose.setContent { Inspecting { key(theme) { RhyloticTheme(theme = theme) { PlacesDock(current = Place.Tasks, onPlace = {}, primary = primary) } } } }
        for (t in themes) {
            theme = t
            compose.waitForIdle()
            val p = t.palette(false)
            val dock = compose.onNodeWithTag("places-dock").fetchSemanticsNode().boundsInRoot
            val image = drawn()
            // The centre near the top (above the swallowtail's notch); the sides lower down, where
            // a long, wide ribbon still is and a short or thin one (the old 7dp tab, the 3dp bar) is not.
            val top = with(compose.density) { 5.dp.toPx() }.toInt()
            val low = with(compose.density) { 9.dp.toPx() }.toInt()
            val half = with(compose.density) { 5.dp.toPx() }
            for (place in Place.entries) {
                val cell = compose.onNode(hasText(place.label) and hasClickAction() and hasAnyAncestor(hasTestTag("places-dock"))).fetchSemanticsNode().boundsInRoot
                val cx = cell.center.x
                for (dx in listOf(-half, 0f, half)) {
                    val px = image[(cx + dx).toInt(), dock.top.toInt() + if (dx == 0f) top else low]
                    val c = contrast(px, p.page)
                    if (place == Place.Tasks) assertTrue("$where ${p.name}: the bookmark over Tasks at dx=$dx reads (contrast ${"%.2f".format(c)}:1)", c >= 3f)
                    else assertTrue("$where ${p.name}: no bookmark over ${place.label} (contrast ${"%.2f".format(c)}:1)", c < 1.35f)
                }
            }
        }
    }

    @Test fun theCurrentPlaceWearsABookmarkCentredOverItsCell() = assertBookmarkOnTasks("1.0x")

    @Config(qualifiers = "w360dp-h640dp-hdpi", fontScale = 2f)
    @Test fun theBookmarkStillReadsAtDoubleTextSize() = assertBookmarkOnTasks("2.0x")

    /**
     * Font scale 2.0 on a 360dp phone, New note's label shown under its pill: the labels don't clump.
     * Every pair of neighbouring labels (New note's included) is at least 16dp apart and the outer ones at least 12dp from the
     * screen's edges, the labels still enlarged (at least 1.1x), all on one row, and the dock no
     * more than 14% of a 640dp phone's height.
     */
    @Config(qualifiers = "w360dp-h640dp-hdpi", fontScale = 2f)
    @Test fun largeTextLabelsKeepTheirDistanceFromEachOtherAndTheEdges() {
        compose.setContent {
            RhyloticTheme {
                Box(Modifier.fillMaxSize()) {
                    PlacesDock(current = Place.Notes, onPlace = {}, primary = newNoteDockPrimary({}, {}, {}, {}, {}), modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
                }
            }
        }
        compose.waitForIdle()
        fun dp(px: Float) = with(compose.density) { px.toDp().value }
        val inDock = hasAnyAncestor(hasTestTag("places-dock"))
        fun label(text: String): androidx.compose.ui.geometry.Rect {
            val node = compose.onNode(hasText(text) and inDock, useUnmergedTree = true)
            val results = mutableListOf<TextLayoutResult>()
            node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
            val l = results.single()
            assertTrue("$text still enlarged (${l.layoutInput.density.fontScale}x)", l.layoutInput.density.fontScale >= 1.1f - 1e-3f)
            assertEquals("$text on one line", 1, l.lineCount)
            assertTrue("$text whole: its line (${l.getLineRight(0) - l.getLineLeft(0)}px) fits its box (${l.size.width}px)", l.getLineRight(0) - l.getLineLeft(0) <= l.size.width + 1f)
            // The label's box is its one line's width (it is laid out unwrapped), in root coordinates.
            return node.fetchSemanticsNode().boundsInRoot
        }
        val boxes = Place.entries.map { label(it.label) }
        // New note keeps its visible label at every size (the empty list says "Tap New note below").
        val newNote = label("New note")
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("every label on one row (${boxes.map { it.top }})", boxes.maxOf { it.top } - boxes.minOf { it.top } < 2f)
        val gaps = boxes.zipWithNext { a, b -> dp(b.left - a.right) }
        val face = compose.onNodeWithTag("dock-primary-face", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        // Notes-Tasks and Web-Settings are neighbours; Tasks and Web have New note between them.
        assertTrue("NOTES to TASKS is ${gaps[0]}dp", gaps[0] >= 16f - 0.5f)
        assertTrue("WEB to SETTINGS is ${gaps[2]}dp", gaps[2] >= 16f - 0.5f)
        assertTrue("TASKS to New note is ${dp(face.left - boxes[1].right)}dp", dp(face.left - boxes[1].right) >= 16f - 0.5f)
        assertTrue("New note to WEB is ${dp(boxes[2].left - face.right)}dp", dp(boxes[2].left - face.right) >= 16f - 0.5f)
        assertTrue("TASKS to NEW NOTE is ${dp(newNote.left - boxes[1].right)}dp", dp(newNote.left - boxes[1].right) >= 16f - 0.5f)
        assertTrue("NEW NOTE to WEB is ${dp(boxes[2].left - newNote.right)}dp", dp(boxes[2].left - newNote.right) >= 16f - 0.5f)
        assertTrue("NEW NOTE is on the row with the places (${newNote.top} vs ${boxes.map { it.top }})", kotlin.math.abs(newNote.top - boxes[0].top) < 2f)
        assertTrue("NEW NOTE is under the pill ($newNote, $face)", newNote.top >= face.bottom - 0.5f)
        assertTrue("NOTES is ${dp(boxes[0].left - screen.left)}dp from the left edge", dp(boxes[0].left - screen.left) >= 12f - 0.5f)
        assertTrue("SETTINGS is ${dp(screen.right - boxes[3].right)}dp from the right edge", dp(screen.right - boxes[3].right) >= 12f - 0.5f)
        val dock = compose.onNodeWithTag("places-dock").fetchSemanticsNode().boundsInRoot
        assertTrue("the dock is ${dp(dock.height)}dp, ${dock.height / screen.height * 100}% of the screen", dock.height <= screen.height * 0.14f)
        assertTrue("the screen is a 640dp phone (${dp(screen.height)}dp)", kotlin.math.abs(dp(screen.height) - 640f) < 1f)
    }

    /** On a tablet the dock's labels start larger than on a phone (12.5sp read as a whisper there). */
    @Config(qualifiers = "w1024dp-h768dp-large-notlong-notround-land-mdpi")
    @Test fun tabletDockLabelsAreAReadableSize() {
        compose.setContent { RhyloticTheme { NotesTwoPane(list = { PlacesDock(current = Place.Notes, onPlace = {}, primary = primary) }, detail = null) } }
        for (label in listOf("Notes", "Tasks", "Web", "Settings")) {
            val results = mutableListOf<TextLayoutResult>()
            compose.onNode(hasText(label) and hasAnyAncestor(hasTestTag("places-dock")), useUnmergedTree = true)
                .fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
            val l = results.single()
            assertTrue("$label at ${l.layoutInput.density.fontScale}x", l.layoutInput.density.fontScale >= 1.15f)
            for (i in 0 until l.lineCount) assertTrue("$label line $i fits its box", l.getLineRight(i) - l.getLineLeft(i) <= l.size.width + 1f)
        }
    }

    /** Nothing in the list pane (here, something far too wide for it) draws over the note pane beside it. */
    @Config(qualifiers = "w1024dp-h768dp-large-notlong-notround-land-mdpi")
    @Test fun theListPaneIsClippedToItsPane() {
        compose.setContent {
            Inspecting {
            RhyloticTheme {
                NotesTwoPane(
                    list = { Box(Modifier.requiredWidth(2000.dp).fillMaxHeight().background(Color.Red).testTag("too-wide")) },
                    detail = { Box(Modifier.fillMaxSize()) },
                )
            }
            }
        }
        val image = drawn()
        val listWidth = with(compose.density) { 400.dp.toPx() }.toInt() // 1024dp wide: the list pane is 400dp
        var red = 0
        for (x in listWidth + 1 until image.width step 3) for (y in 0 until image.height step 7) {
            val c = image[x, y]
            if (c.red > 0.9f && c.green < 0.15f && c.blue < 0.15f) red++
        }
        assertEquals("red pixels right of the list pane", 0, red)
        // And the list pane itself is drawn (the clip doesn't hide it).
        val inside = image[listWidth / 2, image.height / 2]
        assertTrue(inside.red > 0.9f && inside.green < 0.15f)
    }

    private fun nudgeText(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("backup-nudge-text").fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.single()
    }

    /** "Last backup 3 weeks ago" sits on one line with Back up now under it: no word stranded on a line of its own. */
    @Config(qualifiers = "w411dp-h891dp-hdpi")
    @Test fun theBackupNudgeKeepsItsWordsTogether() {
        var message by mutableStateOf("Last backup 3 weeks ago")
        compose.setContent { RhyloticTheme { BackupNudgeContent(message, "Back up now", {}, {}) } }
        val l = nudgeText()
        assertEquals("one line", 1, l.lineCount)
        val text = compose.onNodeWithTag("backup-nudge-text").fetchSemanticsNode().boundsInRoot
        val action = compose.onNode(hasText("Back up now") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertTrue("the action ($action) is under the words ($text)", action.top >= text.bottom - 1f)
        // A longer message wraps balanced: its last line is never a lone word.
        message = "Your notes live only on this phone. A backup keeps them safe."
        compose.waitForIdle()
        val long = nudgeText()
        val last = long.layoutInput.text.text.substring(long.getLineStart(long.lineCount - 1)).trim()
        assertTrue("last line '$last' has more than one word", last.split(" ").size > 1)
    }

    @Config(qualifiers = "w360dp-h640dp-hdpi", fontScale = 1.3f)
    @Test fun theBackupNudgeKeepsItsWordsTogetherOnASmallPhoneWithLargerText() {
        compose.setContent { RhyloticTheme { BackupNudgeContent("Last backup 3 weeks ago", "Back up now", {}, {}) } }
        val l = nudgeText()
        val last = l.layoutInput.text.text.substring(l.getLineStart(l.lineCount - 1)).trim()
        assertTrue("last line '$last' has more than one word (${l.lineCount} lines)", last.split(" ").size > 1)
    }
}


/** Inspection mode, like the screenshot tests: the paper grain is the baked tile, which a software draw can render. */
@androidx.compose.runtime.Composable
private fun Inspecting(content: @androidx.compose.runtime.Composable () -> Unit) =
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true, content = content)
