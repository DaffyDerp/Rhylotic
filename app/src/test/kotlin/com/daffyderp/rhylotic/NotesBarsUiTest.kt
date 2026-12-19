package com.daffyderp.rhylotic

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.NoteSummary
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The notes list's buttons: one New note button with its fan, a labelled bottom bar, search alone on top. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class NotesBarsUiTest {
    @get:Rule val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val actions = NotesListActions(
        onCreateNote = { calls += "new" },
        onVoiceNote = { calls += "voice" },
        onPhotoNote = { calls += "photo" },
        onNewFromTemplate = { calls += "template" },
        onQuickCapture = { calls += "capture" },
        onOpenTasks = { calls += "tasks" },
        onOpenWeb = { calls += "web" },
        onOpenSettings = { calls += "settings" },
        onOpenFolder = { calls += "folder:$it" },
        onFilterTag = { calls += "tag:$it" },
        onSort = { calls += "sort:$it" },
        onOpenTrash = { calls += "trash" },
    )

    private fun show(notes: List<NoteSummary> = SampleData.summaries, state: com.daffyderp.rhylotic.feature.notes.NotesListState = SampleData.list) {
        compose.setContent { RhyloticTheme { NotesListContent(state, SampleData.paged(notes), actions) } }
    }

    private val newNote get() = compose.onNodeWithContentDescription("New note")
    private fun way(label: String) = compose.onNode(hasText(label) and hasClickAction() and hasAnyAncestor(hasTestTag("new-note-fan")))
    private fun fanIsOpen() = compose.onAllNodes(hasTestTag("new-note-fan")).fetchSemanticsNodes().isNotEmpty()

    @Test fun tapStartsANewNote() {
        show()
        newNote.performClick()
        assertEquals(listOf("new"), calls)
        assertFalse(fanIsOpen())
    }

    @Test fun holdOpensTheFanAndEachWayStartsItsOwnKindOfNote() {
        show()
        newNote.performTouchInput { longClick() }
        // A plain hold, no slide: the fan stays open for a tap.
        assertTrue(fanIsOpen())
        assertTrue("nothing started yet", calls.isEmpty())
        way("Voice note").assertIsDisplayed().performClick()
        assertEquals(listOf("voice"), calls)
        assertFalse("choosing closes the fan", fanIsOpen())

        newNote.performTouchInput { longClick() }
        way("From template").performClick()
        assertEquals(listOf("voice", "template"), calls)

        newNote.performTouchInput { longClick() }
        way("Photo").performClick()
        newNote.performTouchInput { longClick() }
        way("Quick capture").performClick()
        assertEquals(listOf("voice", "template", "photo", "capture"), calls)
    }

    @Test fun holdSlideOntoAWayAndLetGoStartsIt() {
        show()
        newNote.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(700)
        assertTrue(fanIsOpen())
        val button = newNote.fetchSemanticsNode().boundsInRoot
        val target = way("From template").fetchSemanticsNode().boundsInRoot
        newNote.performTouchInput {
            moveTo(Offset(target.center.x - button.left, target.center.y - button.top))
            up()
        }
        assertEquals(listOf("template"), calls)
        assertFalse(fanIsOpen())
    }

    @Test fun holdSlideAwayAndLetGoClosesWithoutStartingAnything() {
        show()
        newNote.performTouchInput {
            down(center); advanceEventTime(viewConfiguration.longPressTimeoutMillis + 80)
            moveBy(Offset(-600f, -900f)); up()
        }
        assertTrue(calls.isEmpty())
        assertFalse(fanIsOpen())
    }

    @Test fun tapOutsideClosesTheFan() {
        show()
        newNote.performTouchInput { longClick() }
        assertTrue(fanIsOpen())
        compose.onNodeWithTag("new-note-scrim").performTouchInput { click(Offset(width * 0.3f, height * 0.3f)) }
        assertFalse(fanIsOpen())
        assertTrue(calls.isEmpty())
    }

    @Test fun talkBackGetsEachWayAsACustomActionAndALongPressLabel() {
        show()
        val node = newNote.fetchSemanticsNode()
        val custom = node.config[SemanticsActions.CustomActions]
        assertEquals(listOf("Voice note", "Photo", "From template", "Quick capture"), custom.map { it.label })
        assertEquals("More ways to start a note", node.config[SemanticsActions.OnLongClick].label)
        compose.runOnIdle { custom.first { it.label == "Voice note" }.action() }
        compose.runOnIdle { custom.first { it.label == "From template" }.action() }
        assertEquals(listOf("voice", "template"), calls)
        // TalkBack's long-press opens the fan and leaves it open.
        newNote.performSemanticsAction(SemanticsActions.OnLongClick)
        assertTrue(fanIsOpen())
        way("Quick capture").performClick()
        assertEquals(listOf("voice", "template", "capture"), calls)
    }

    @Test fun everyBarPlaceHasAVisibleLabelAndGoesWhereItSays() {
        show()
        fun item(label: String) = compose.onNode(hasText(label) and hasClickAction() and hasAnyAncestor(hasTestTag("notes-bottom-bar")))
        for (label in listOf("Notes", "Tasks", "Web", "Settings")) item(label).assertIsDisplayed()
        item("Tasks").performClick()
        item("Web").performClick()
        item("Settings").performClick()
        assertEquals(listOf("tasks", "web", "settings"), calls)
        assertEquals(true, item("Notes").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected))
    }

    @Test fun notesInTheBarLeadsBackToAllNotesFromAFolder() {
        show(state = SampleData.scoped.copy(query = ""))
        compose.onNode(hasText("Notes") and hasClickAction() and hasAnyAncestor(hasTestTag("notes-bottom-bar"))).performClick()
        assertEquals(listOf("folder:null"), calls)
    }

    @Test fun theTopBarHoldsOnlySearch() {
        show()
        val density = compose.density
        val bar = with(density) { 132.dp.toPx() } // the large title bar, expanded
        val clickables = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).fetchSemanticsNodes()
            .filter { it.boundsInRoot.height > 0f && it.boundsInRoot.top < bar }
        assertEquals(listOf("Search notes"), clickables.map { it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() })
        for (gone in listOf("Sort, tags and more", "Web of linked notes", "Tasks", "Settings")) {
            assertTrue("$gone is no longer an icon up top", compose.onAllNodes(hasContentDescription(gone)).fetchSemanticsNodes().isEmpty())
        }
    }

    @Test fun sortStaysReachableAsALabelledControl() {
        show()
        compose.onNode(hasText("Sort", substring = true) and hasText("Last edited", substring = true) and hasClickAction()).performClick()
        compose.onNode(hasText("Title") and hasClickAction()).performClick()
        assertEquals(listOf("sort:TITLE"), calls)
    }

    /** A small phone and a long list: at the end, the last card sits wholly above the New note button. */
    @Config(qualifiers = "w360dp-h640dp-hdpi")
    @Test fun theLastNoteScrollsClearOfTheNewNoteButton() {
        val many = (1..30).map { i -> SampleData.summaries[i % SampleData.summaries.size].copy(id = "m$i", title = if (i == 30) "The very last note" else "Note $i") }
        show(many)
        // Folders row, the sort line, then 30 notes.
        compose.onNodeWithTag("notes").performScrollToIndex(31)
        repeat(3) { compose.onNodeWithTag("notes").performTouchInput { swipeUp() } }
        compose.waitForIdle()
        val last = compose.onNode(hasText("The very last note") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val button = newNote.fetchSemanticsNode().boundsInRoot
        val bar = compose.onNodeWithTag("notes-bottom-bar").fetchSemanticsNode().boundsInRoot
        assertTrue("last card ($last) clears the New note button ($button)", last.bottom <= button.top)
        assertTrue("the button floats above the bar", button.bottom <= bar.top)
        assertTrue("the last card is on screen", last.top >= 0f && last.height > 0f)
    }

    /** At the largest text size the bar's labels stay on one line, whole. */
    @Config(qualifiers = "w360dp-h640dp-hdpi")
    @Test fun barLabelsFitAtDoubleTextSize() {
        RuntimeEnvironment.setFontScale(2f)
        try {
            show()
            for (label in listOf("Notes", "Tasks", "Web", "Settings")) {
                val node = compose.onNode(hasText(label) and hasAnyAncestor(hasTestTag("notes-bottom-bar")), useUnmergedTree = true).fetchSemanticsNode()
                val results = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
                val layout = results.single()
                assertEquals("$label on one line", 1, layout.lineCount)
                // The words' natural one-line width fits the width the label is given.
                val natural = layout.multiParagraph.intrinsics.maxIntrinsicWidth
                assertTrue("$label fits: $natural of ${layout.layoutInput.constraints.maxWidth}", natural <= layout.layoutInput.constraints.maxWidth + 0.5f)
            }
        } finally { RuntimeEnvironment.setFontScale(1f) }
    }
}
