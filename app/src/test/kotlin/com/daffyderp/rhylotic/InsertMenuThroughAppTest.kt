package com.daffyderp.rhylotic

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.daffyderp.rhylotic.core.model.DailyNotes
import com.daffyderp.rhylotic.core.model.Sketch
import com.daffyderp.rhylotic.feature.notes.LinkPreview
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Insert menu through the real app: "/" at the start of a line opens it and filters it as you
 * type (Esc or deleting the slash puts it away), the + button opens it too; callouts, toggles,
 * maths, dates, embeds and templates go in as one edit; a picture comes back from the system
 * picker as an attachment; a link card is made offline from its address; a sketch is drawn, kept
 * as a picture with its strokes, shown inline, and opened again from Write and from Read.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class InsertMenuThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app by lazy { ThroughTheApp(compose) }

    private fun menuShowing() = app.has(hasTestTag("insert-menu"))
    private fun esc() { val v = compose.liveEditor(); compose.runOnUiThread { v.onKeyDown(KeyEvent.KEYCODE_ESCAPE, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ESCAPE)) }; app.idle() }
    private fun backspace() { val v = compose.liveEditor(); compose.runOnUiThread { val at = v.selectionStart; v.editableText.delete(at - 1, at) }; app.idle() }
    /** An item of the menu, scrolled to first (the menu scrolls when it holds more than fit). */
    private fun pick(tag: String) { compose.onNodeWithTag(tag, useUnmergedTree = true).performScrollTo().performClick(); app.idle(200) }

    private fun start(title: String) { app.pastWelcome(); app.newNote(title) }

    @Test fun slashOpensFiltersAndPutsAway() {
        start("Slash")
        app.type("/")
        app.settle("the Insert menu") { menuShowing() }
        assertTrue(app.has(hasTestTag("insert-callout")) && app.has(hasTestTag("insert-table")) && app.has(hasTestTag("insert-sketch")))
        app.type("tab")
        app.settle("only Table left") { app.has(hasTestTag("insert-table")) && !app.has(hasTestTag("insert-callout")) }
        esc()
        assertFalse("Esc puts it away", menuShowing())
        assertEquals("/tab", app.text())
        app.type("l")
        assertFalse("and it stays away on that line", menuShowing())
        repeat(5) { backspace() }
        assertEquals("", app.text())
        app.type("/")
        app.settle("back with a new slash") { menuShowing() }
        backspace()
        app.settle("deleting the slash puts it away") { !menuShowing() }
    }

    @Test fun slashItemsReplaceTheCommandInOneEdit() {
        start("Blocks")
        app.type("/call")
        app.settle("Callout") { app.has(hasTestTag("insert-callout")) }
        pick("insert-callout")
        assertEquals("> [!note] Note\n> ", app.text())
        assertFalse(menuShowing())
        app.undo()
        app.settle("Undo brings the slash back") { app.text() == "/call" }
        repeat(5) { backspace() }

        app.type("/toggle")
        pick("insert-toggle")
        assertEquals("> [!toggle]- Section\n> ", app.text())
        app.cursorAt(app.text().length)
        app.type("Hidden words.")
        app.cursorAt(app.text().length)
        app.type("\n\n/math")
        pick("insert-math")
        app.type("x^2")
        assertTrue(app.text(), app.text().endsWith("\n\n$$\nx^2\n$$"))
        app.cursorAt(app.text().length)
        app.type("\n\n/today")
        pick("insert-date")
        assertTrue(app.text().endsWith(DailyNotes.heading(java.time.LocalDate.now())))
        app.type("\n\n/embed")
        pick("insert-embed")
        assertTrue(app.text().endsWith("![[]]"))
        app.settle("the note suggestions for the embed") { app.has(hasTestTag("link-suggestions")) }

    }

    /** What the menu writes reads as it should: the toggle folded until tapped, the maths typeset. */
    @Test fun readFoldsTheToggleAndSetsTheMaths() {
        foldHome(compose.activity) // the list's own card, not the home's copy
        runBlocking {
            app.data.settings.setOnboarded(true)
            app.data.notes.createNote(title = "Blocks", body = "> [!toggle]- Section\n> Hidden words.\n\n\$\$\nx^2\n\$\$")
        }
        app.settle("the note") { app.shows("Blocks") }
        app.tap(hasText("Blocks", substring = true) and androidx.compose.ui.test.hasClickAction())
        app.settle("Read") { app.has(hasTestTag("read-toggle")) }
        assertFalse("folded at first", app.shows("Hidden words."))
        app.tap(hasText("Section"))
        app.settle("unfolded") { app.shows("Hidden words.") }
        assertTrue("the maths is typeset", app.has(hasTestTag("read-math")) && app.has(hasContentDescription("Equation: x^2")))
    }

    @Test fun thePlusButtonALinkCardOfflineAndATemplate() {
        start("Cards")
        app.tapDesc("Insert")
        app.settle("the menu from +") { menuShowing() }
        pick("insert-link_card")
        app.settle("the address slip") { app.has(hasTestTag("link-card-slip")) }
        LinkPreview.timeoutMs = 1500
        compose.onAllNodes(hasSetTextAction() and hasAnyAncestor(hasTestTag("link-card-slip")))[0].performTextInput("unreachable.invalid/page")
        app.idle()
        app.tapText("Add card")
        app.settle("the card", timeoutMs = 20_000) { app.text().contains("> [!link] [unreachable.invalid/page](https://unreachable.invalid/page)") }
        assertFalse(app.has(hasTestTag("link-card-slip")))

        app.cursorAt(app.text().length)
        app.type("\n\n")
        app.tapDesc("Insert")
        pick("insert-template")
        app.settle("the templates") { app.has(hasTestTag("template-snippets")) && !app.shows("Finding templates") }
        val before = app.text()
        val first = runBlocking { app.data.templates.starters.first() }
        app.tap(hasText(first.name))
        app.settle("the snippet in") { app.text().length > before.length }
        app.read()
        assertTrue(app.has(hasTestTag("read-link-card")))
    }

    @Test fun aPictureFromThePickerIsKeptAndShown() {
        start("Picture")
        app.tapDesc("Insert")
        pick("insert-image")
        val shadow = shadowOf(compose.activity)
        val asked = shadow.nextStartedActivityForResult
        assertNotNull("the photo picker was asked for", asked)
        val png = java.io.File(compose.activity.cacheDir, "pick.png").apply {
            val bmp = android.graphics.Bitmap.createBitmap(40, 30, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.RED) }
            outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        compose.runOnUiThread { shadow.receiveResult(asked.intent, Activity.RESULT_OK, Intent().setData(Uri.fromFile(png))) }
        app.settle("the picture in the note") { Regex("""!\[]\(att:[\w-]+\)""").containsMatchIn(app.text()) }
        val id = Regex("""att:([\w-]+)""").find(app.text())!!.groupValues[1]
        val kept = runBlocking { app.data.attachments.get(id) }
        assertNotNull("kept as an attachment", kept)
        assertEquals(png.length(), kept!!.size)
    }

    @Test fun aSketchIsDrawnKeptShownAndOpenedAgain() {
        start("Sketch")
        app.tapDesc("Insert")
        pick("insert-sketch")
        app.settle("the sketch sheet") { app.has(hasTestTag("sketch-editor")) }
        compose.onNodeWithTag("sketch-canvas").performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * 0.2f, height * 0.3f), androidx.compose.ui.geometry.Offset(width * 0.8f, height * 0.7f), 300) }
        app.idle()
        assertTrue("one stroke on the paper", app.has(hasContentDescription("Drawing paper, 1 strokes")))
        app.tapText("Done")
        app.settle("the sketch in the note") { !app.has(hasTestTag("sketch-editor")) && app.text().contains("](att:") }
        val id = Regex("""att:([\w-]+)""").find(app.text())!!.groupValues[1]
        val files = compose.activity.application.let { a -> (a as RhyloticApplication).data.attachments }
        val picture = files.file(id)!!
        val strokes = files.file(id + Sketch.STROKES)!!
        assertEquals("its strokes are kept beside it", 1, Sketch.decode(strokes.readText())!!.strokes.size)
        val bmp = android.graphics.BitmapFactory.decodeFile(picture.path)
        assertTrue("the picture holds the stroke", (0 until bmp.width step 4).any { x -> (0 until bmp.height step 4).any { y -> bmp.getPixel(x, y) != 0xFFFFFCF5.toInt() } })

        // Write: on its line, Edit sketch opens it again with its stroke; a second stroke and Done replace the picture.
        app.cursorAt(app.text().indexOf("att:") + 2)
        app.settle("Edit sketch on the picture's line") { app.has(hasTestTag("edit-sketch")) }
        compose.onAllNodes(hasTestTag("edit-sketch"), useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        app.settle("the sheet again") { app.has(hasTestTag("sketch-editor")) }
        assertTrue(app.has(hasContentDescription("Drawing paper, 1 strokes")))
        compose.onNodeWithTag("sketch-canvas").performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * 0.8f, height * 0.2f), androidx.compose.ui.geometry.Offset(width * 0.2f, height * 0.8f), 300) }
        app.idle()
        app.tapText("Done")
        app.settle("the new picture in its place") { !app.has(hasTestTag("sketch-editor")) && !app.text().contains(id) }
        assertEquals("still one picture line", 1, Regex("""att:""").findAll(app.text()).count())
        val id2 = Regex("""att:([\w-]+)""").find(app.text())!!.groupValues[1]
        assertEquals(2, Sketch.decode(files.file(id2 + Sketch.STROKES)!!.readText())!!.strokes.size)
        app.undo()
        app.settle("Undo puts the first picture back") { app.text().contains(id) }

        // Read: the sketch is a picture; tapping it opens the sheet (in Write).
        app.read()
        app.settle("the sketch in Read") { app.has(hasTestTag("read-sketch")) }
        compose.onAllNodes(hasTestTag("read-sketch"))[0].performClick()
        app.settle("the sheet from Read") { app.has(hasTestTag("sketch-editor")) }
    }

    @Test fun recordingAsksForTheMicrophoneAndCanBeCancelled() {
        shadowOf(compose.activity.application).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        start("Voice")
        app.tapDesc("Insert")
        pick("insert-audio")
        app.settle("the recording slip") { app.has(hasTestTag("recording-slip")) }
        app.tapText("Cancel")
        app.settle("gone") { !app.has(hasTestTag("recording-slip")) }
        assertEquals("nothing written", "", app.text())
    }
}
