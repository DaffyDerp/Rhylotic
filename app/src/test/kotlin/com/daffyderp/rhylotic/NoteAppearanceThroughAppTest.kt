package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import com.daffyderp.rhylotic.core.model.FontChoice
import com.daffyderp.rhylotic.core.model.NoteLooks
import com.daffyderp.rhylotic.core.model.PageWidth
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * One note's appearance through the real app: More → Appearance… changes its font, size and page
 * width while the slip is open (the writing view's text grows, its margins widen), Done keeps them
 * in the front matter, Read draws the narrower page too, and Cancel puts things back as they were.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class NoteAppearanceThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app by lazy { ThroughTheApp(compose) }

    private fun chooseText(t: String) {
        app.settle("the chip $t") { app.hasMerged(hasText(t) and hasClickAction()) }
        compose.onAllNodes(hasText(t) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(150)
    }

    private fun chooseDesc(d: String) {
        compose.onAllNodes(hasContentDescription(d) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(150)
    }

    @Test fun aNoteCarriesItsOwnFontSizeAndWidthInWriteAndRead() {
        foldHome(compose.activity) // the list's own cards, not the home's
        val id = runBlocking { app.data.settings.setOnboarded(true); app.data.notes.createNote(title = "Harbour lights", body = "The lamps along the quay went out one by one.") }
        app.settle("the list") { app.hasMerged(hasText("Harbour lights", substring = true) and hasClickAction()) }
        app.tap(hasText("Harbour lights", substring = true) and hasClickAction())
        app.settle("the note") { app.has(hasContentDescription("More options")) }
        if (!app.has(hasContentDescription("Note text"))) app.write()
        val v = compose.liveEditor()
        val size0 = v.textSize
        val pad0 = v.paddingLeft
        app.menu("Appearance…")
        app.settle("the slip") { app.has(hasTestTag("appearance-slip")) }
        chooseText("Sans")
        chooseDesc("Larger text"); chooseDesc("Larger text")
        chooseText("Narrow")
        // Shown on the note while it is chosen.
        app.settle("the larger, narrower page behind the slip") { compose.liveEditor().textSize > size0 * 1.1f && compose.liveEditor().paddingLeft > pad0 }
        assertTrue(app.shows("115%"))
        app.tap(hasTestTag("appearance-done"))
        app.settle("kept in the front matter") {
            runBlocking { NoteLooks.appearance(app.data.notes.getNote(id)!!.body) }.let { it.font == FontChoice.SANS && it.sizePercent == 115 && it.width == PageWidth.NARROW }
        }
        assertTrue("still larger once the slip has gone", compose.liveEditor().textSize > size0 * 1.1f)
        // Read draws the narrower page too.
        app.read()
        app.settle("the read page") { app.has(hasTestTag("read-page")) }
        val page = compose.onAllNodes(hasTestTag("read-page"))[0].fetchSemanticsNode().boundsInWindow.width
        val window = compose.onAllNodes(isRoot())[0].fetchSemanticsNode().boundsInWindow.width
        assertTrue("narrow page $page of $window", page < window * 0.9f)
        // Cancel puts it back as it was.
        app.write()
        val before = runBlocking { app.data.notes.getNote(id)!!.body }
        app.menu("Appearance…")
        app.settle("the slip again") { app.has(hasTestTag("appearance-slip")) }
        chooseText("Mono")
        app.tap(hasText("Cancel") and hasClickAction())
        app.idle(800)
        assertEquals(before, runBlocking { app.data.notes.getNote(id)!!.body })
        assertEquals(FontChoice.SANS, NoteLooks.appearance(compose.noteText()).font)
    }

    /** Line spacing and paper, through the same slip: the writing view's lines open up, the paper is drawn behind Write and Read. */
    @Test fun aNoteCarriesItsOwnLineSpacingAndPaper() {
        foldHome(compose.activity)
        val id = runBlocking { app.data.settings.setOnboarded(true); app.data.notes.createNote(title = "Salt road", body = "The carts went down to the pans at first light.") }
        app.settle("the list") { app.hasMerged(hasText("Salt road", substring = true) and hasClickAction()) }
        app.tap(hasText("Salt road", substring = true) and hasClickAction())
        app.settle("the note") { app.has(hasContentDescription("More options")) }
        if (!app.has(hasContentDescription("Note text"))) app.write()
        val lines0 = compose.liveEditor().lineSpacingMultiplier
        assertTrue("no paper yet", !app.has(hasTestTag("note-paper-laid")))
        app.menu("Appearance…")
        app.settle("the slip") { app.has(hasTestTag("appearance-slip")) }
        chooseText("Airy")
        chooseText("Laid")
        app.settle("airier lines and laid paper behind the slip") { compose.liveEditor().lineSpacingMultiplier > lines0 * 1.1f && app.has(hasTestTag("note-paper-laid")) }
        app.tap(hasTestTag("appearance-done"))
        app.settle("kept in the front matter") {
            runBlocking { app.data.notes.getNote(id)!!.body }.let { "line-height: airy" in it && "paper: laid" in it }
        }
        assertEquals(com.daffyderp.rhylotic.core.model.LineSpacing.AIRY, NoteLooks.appearance(compose.noteText()).lineSpacing)
        // Read is on the same paper.
        app.read()
        app.settle("the read page") { app.has(hasTestTag("read-page")) }
        assertTrue("laid paper behind Read", app.has(hasTestTag("note-paper-laid")))
        // Tight and no paper take the keys away again.
        app.write()
        app.menu("Appearance…")
        app.settle("the slip again") { app.has(hasTestTag("appearance-slip")) }
        chooseText("Tight")
        chooseText("None")
        app.tap(hasTestTag("appearance-done"))
        app.settle("tight, and the paper gone") {
            runBlocking { app.data.notes.getNote(id)!!.body }.let { "line-height: tight" in it && "paper:" !in it } && !app.has(hasTestTag("note-paper-laid"))
        }
        assertTrue("tighter than at first", compose.liveEditor().lineSpacingMultiplier < lines0)
    }
}
