package com.daffyderp.rhylotic

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.daffyderp.rhylotic.core.data.ResearchNote
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import com.daffyderp.rhylotic.feature.notes.ResearchShelf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Research beside the draft: a manuscript scene opens its research folder's notes from the menu or
 * with Ctrl+R; beside the column on a wide window, in a sheet on a phone. The writing under it never
 * changes: the same view, text, caret and undo history.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class ResearchPaneUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val scene = "The ferry left late, as it always did."
    private val sceneState = SampleData.editorRaw.copy(title = "The last ferry", body = scene)

    private fun show(research: ResearchShelf?, body: String = scene, onOpen: (String) -> Unit = {}) {
        compose.setContent {
            RhyloticTheme {
                EditorContent(sceneState.copy(body = body), emptyList(), emptyList(), EditorActions(onOpenNote = onOpen), research = research)
            }
        }
        compose.waitForIdle()
    }

    private fun exists(m: SemanticsMatcher) = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private val pane = hasTestTag("research-pane")
    private val sheet = hasTestTag("research-sheet")

    /** Ctrl+R as the framework delivers it to the focused writing view. */
    private fun ctrlR(): Boolean {
        val v = compose.liveEditor()
        val meta = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        var handled = false
        compose.runOnUiThread { v.requestFocus(); handled = v.dispatchKeyShortcutEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_R, 0, meta)) }
        compose.waitForIdle()
        return handled
    }

    private fun tapInSheet(tag: String) {
        compose.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun menuRows(): Boolean {
        compose.onNodeWithContentDescription("More options").performClick()
        compose.waitForIdle()
        return exists(hasText("Research"))
    }

    @Test fun noResearchRowForANoteOutsideAManuscript() {
        show(research = null)
        assertFalse(menuRows())
        assertFalse("Ctrl+R does nothing there", ctrlR())
    }

    @Test fun noResearchRowWhenTheManuscriptHasNoResearchNotes() {
        show(research = ResearchShelf(emptyList()) { null })
        assertFalse(menuRows())
        assertFalse(ctrlR())
    }

    @Test fun aManuscriptSceneWithResearchHasTheRow() {
        show(SampleManuscript.research)
        assertTrue(menuRows())
        compose.onNodeWithText("Research").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { exists(sheet) } // More options goes down first
    }

    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    @Test fun withThePaneOpenTheMenuOffersToHideIt() {
        show(SampleManuscript.research)
        assertTrue(menuRows())
        compose.onNodeWithText("Research").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { exists(pane) } // More options goes down first
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Hide research").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        assertFalse(exists(pane))
    }

    @Test fun ctrlRTogglesIt() {
        show(SampleManuscript.research)
        assertTrue(ctrlR())
        assertTrue(exists(sheet))
        assertTrue(ctrlR())
        assertFalse(exists(sheet))
    }

    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    @Test fun onAWideWindowThePaneSitsBesideTheColumnAndTheEditorKeepsItsTextCaretAndUndo() {
        show(SampleManuscript.research)
        compose.typeInNote(" Mara")
        val v = compose.liveEditor()
        val caret = v.selectionStart
        assertEquals("$scene Mara", compose.noteText())
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Research").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue(exists(pane))
        assertFalse("not a sheet over the text", exists(sheet))
        // Beside the column, not over it: the writing ends where the pane begins.
        val text = compose.onNodeWithTag("editor").getBoundsInRoot()
        val side = compose.onNodeWithTag("research-pane").getBoundsInRoot()
        assertTrue("pane ${side.left} right of the text ${text.right}", side.left >= text.right)
        assertTrue("the text keeps most of the window", text.right - text.left >= androidx.compose.ui.unit.Dp(620f))
        // The same view: text, caret and history intact.
        assertSame(v, compose.liveEditor())
        assertEquals("$scene Mara", compose.noteText())
        assertEquals(caret, v.selectionStart)
        // The first research note shows; another is a tap away.
        compose.onNodeWithTag("research-title", useUnmergedTree = true).assertExists()
        assertTrue(exists(hasText("Spring tides", substring = true)))
        compose.onNodeWithTag("research-row-r2").performClick()
        compose.waitForIdle()
        assertTrue(exists(hasText("The night boat ran until 1964", substring = true)))
        // Writing goes on beside it.
        compose.typeInNote("!")
        assertEquals("$scene Mara!", compose.noteText())
        // Closed: the full column again, and undo takes back the last edit.
        assertTrue(ctrlR())
        assertFalse(exists(pane))
        assertSame(v, compose.liveEditor())
        compose.runOnUiThread { assertTrue(v.undo()) }
        assertFalse("the last edit is taken back", compose.noteText().endsWith("!"))
        assertTrue(compose.noteText().startsWith(scene))
    }

    @Test fun onAPhoneTheSheetShowsTheChosenNoteAndClosingReturnsToTheCaret() {
        var opened: String? = null
        show(SampleManuscript.research, onOpen = { opened = it })
        compose.typeInNote(" Mara")
        val v = compose.liveEditor()
        compose.runOnUiThread { v.setSelection(4, 9) } // "ferry" chosen
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Research").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue(exists(sheet))
        assertFalse("no side pane on a phone", exists(pane))
        assertFalse("the writing gives up the keyboard while the sheet is up", v.hasFocus())
        // The first note is chosen at once; the second on a tap.
        assertTrue(exists(hasText("Spring tides", substring = true)))
        // (Clicked by their actions: Robolectric's touches miss inside the sheet's top-rounded clip, as with any bottom sheet here.)
        tapInSheet("research-row-r2")
        assertTrue(exists(hasText("The night boat ran until 1964", substring = true)))
        assertFalse(exists(hasText("Spring tides", substring = true)))
        // Open goes to it as a note.
        tapInSheet("research-open")
        assertEquals("r2", opened)
        // Closed: back in the same view, at the same selection, with focus, and undo still undoes the last edit.
        tapInSheet("research-close")
        compose.waitForIdle()
        assertFalse(exists(sheet))
        assertSame(v, compose.liveEditor())
        assertTrue(v.hasFocus())
        assertEquals(4, v.selectionStart)
        assertEquals(9, v.selectionEnd)
        assertEquals("$scene Mara", compose.noteText())
        compose.runOnUiThread { assertTrue(v.undo()) }
        assertTrue("the typing is taken back", compose.noteText().length < "$scene Mara".length)
    }

    @Test fun backClosesTheSheetFirst() {
        show(SampleManuscript.research)
        assertTrue(ctrlR())
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertFalse(exists(sheet))
    }

    @Test fun talkBackHearsALabelledPaneWithButtonRows() {
        show(SampleManuscript.research)
        assertTrue(ctrlR())
        assertTrue(exists(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Research")))
        for (id in listOf("r1", "r2")) {
            val row = compose.onNodeWithTag("research-row-$id").fetchSemanticsNode().config
            assertEquals(Role.Button, row[SemanticsProperties.Role])
        }
        val chosen = compose.onNodeWithTag("research-row-r1").fetchSemanticsNode().config
        assertTrue("the note shown is the selected row", chosen[SemanticsProperties.Selected])
        compose.onNodeWithContentDescription("Close research").assertExists()
    }

    @Test fun aLockedResearchNoteIsListedButNeverRead() {
        var reads = 0
        show(ResearchShelf(listOf(ResearchNote("sealed", "Letters", locked = true))) { reads++; "secret" })
        assertTrue(ctrlR())
        compose.onNodeWithContentDescription("Locked", useUnmergedTree = true).assertExists()
        assertTrue(exists(hasText("This note is locked", substring = true)))
        assertEquals(0, reads)
        assertFalse(exists(hasText("secret", substring = true)))
    }
}

/** Text measured for real (native graphics), so rewrapping can be seen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w840dp-h700dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ResearchPaneReflowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private fun exists(m: SemanticsMatcher) = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private val pane = hasTestTag("research-pane")

    private fun show(body: String) {
        compose.setContent {
            RhyloticTheme { EditorContent(SampleData.editorRaw.copy(title = "The storm", body = body), emptyList(), emptyList(), EditorActions(), research = SampleManuscript.research) }
        }
        compose.waitForIdle()
    }

    private fun ctrlR(): Boolean {
        val v = compose.liveEditor()
        val meta = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        var handled = false
        compose.runOnUiThread { handled = v.dispatchKeyShortcutEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_R, 0, meta)) }
        compose.waitForIdle()
        return handled
    }

    /**
     * Between 840 dp and the width that leaves the column its 620 dp, the pane narrows the text and
     * it rewraps: the line being written stays where it was on the screen, not pushed down by the
     * extra lines above it.
     */
    @Test fun theLineBeingWrittenKeepsItsPlaceWhenThePaneNarrowsTheText() {
        val long = (1..40).joinToString("\n\n") { i -> "$i. " + SampleWriting.chapterNow.replace("\n\n", " ") + " She waited by the window until the lamps came back." }
        show(long)
        val v = compose.liveEditor()
        val at = long.indexOf("30. ") + 4
        compose.runOnUiThread { v.requestFocus(); v.setSelection(at) }
        compose.waitForIdle()
        fun caretY(): Int {
            val l = v.layout
            val loc = IntArray(2)
            v.getLocationInWindow(loc)
            return loc[1] + v.totalPaddingTop + l.getLineTop(l.getLineForOffset(v.selectionStart))
        }
        val host = v.scrollHost as android.view.ViewGroup
        compose.runOnUiThread {
            val page = v.parent as android.view.View
            host.scrollTo(0, page.top + v.totalPaddingTop + v.layout.getLineTop(v.layout.getLineForOffset(at)) - 300)
        }
        compose.waitForIdle()
        val before = caretY()
        val lineBefore = v.layout.getLineForOffset(at)
        val widthBefore = v.width
        val countBefore = v.layout.lineCount
        val layoutWBefore = v.layout.width
        assertTrue(ctrlR())
        compose.waitForIdle()
        assertTrue(exists(pane))
        assertTrue("the text got narrower", v.width < widthBefore)
        assertTrue("and rewrapped (more lines above the caret)", v.layout.getLineForOffset(at) > lineBefore + 3)
        val lineHeight = v.lineHeight
        assertTrue("caret line moved from $before to ${caretY()}", kotlin.math.abs(caretY() - before) <= lineHeight)
        assertTrue(v.hasFocus())
        assertEquals(at, v.selectionStart)
    }
}
