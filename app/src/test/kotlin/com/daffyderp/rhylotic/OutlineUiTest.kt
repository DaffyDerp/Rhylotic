package com.daffyderp.rhylotic

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.Outline
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The outline: jump to a section, move sections with the grip or Move up/down, one undo each. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class OutlineUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val doc = "Opening line.\n# One\na b c\n## One.1\nd\n# Two\ne f\n## Two.1\ng\n## Two.2\nh"

    private fun openOutline() {
        val state = SampleData.editorFormatted.copy(formatted = false, body = doc)
        compose.setContent { RhyloticTheme { EditorContent(state, emptyList(), emptyList(), EditorActions()) } }
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Outline").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun titles() = Outline.headings(compose.noteText()).map { it.title }

    @Test fun listsSectionsWithWordCountsAndJumps() {
        openOutline()
        compose.onNodeWithText("5 sections", substring = true).assertExists()
        // Each row counts its whole section, scenes included.
        val two = Outline.headings(doc)[2]
        compose.onNodeWithText("${com.daffyderp.rhylotic.core.model.Markdown.wordCount(doc.substring(two.start, two.end))}\u00A0words", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("outline-row-3").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(doc.indexOf("## Two.1"), compose.liveEditor().selectionStart)
        assertEquals(doc, compose.noteText())
    }

    @Test fun moveDownThenUndoIsOneStep() {
        openOutline()
        val action = compose.onNodeWithTag("outline-row-3").fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == "Move down" }
        compose.runOnIdle { action.action() }
        compose.waitForIdle()
        assertEquals(listOf("One", "One.1", "Two", "Two.2", "Two.1"), titles())
        compose.runOnUiThread { compose.liveEditor().undo() }
        assertEquals(doc, compose.noteText())
    }

    @Test fun draggingTheGripMovesAChapterWithItsScenes() {
        // The panel on its own: Robolectric's synthetic touches don't reach a bottom sheet's window.
        var text by androidx.compose.runtime.mutableStateOf(doc)
        compose.setContent {
            RhyloticTheme {
                com.daffyderp.rhylotic.feature.notes.OutlinePanel(text, 0, onJump = {}, onMove = { i, b -> Outline.move(text, i, b)?.let { text = it.text } }, onMoveUp = {}, onMoveDown = {})
            }
        }
        val row = compose.onNodeWithTag("outline-row-2").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithContentDescription("Drag to move Two", useUnmergedTree = true).performTouchInput {
            swipe(center, Offset(center.x, center.y - (row.height * 2.6f)), durationMillis = 600)
        }
        compose.waitForIdle()
        assertEquals(listOf("Two", "Two.1", "Two.2", "One", "One.1"), Outline.headings(text).map { it.title })
        assert(text.startsWith("Opening line.\n# Two"))
        // Dropped back where it started: nothing moves.
        val before = text
        compose.onNodeWithContentDescription("Drag to move One.1", useUnmergedTree = true).performTouchInput { swipe(center, Offset(center.x, center.y + 4f), durationMillis = 300) }
        compose.waitForIdle()
        assertEquals(before, text)
    }
}
