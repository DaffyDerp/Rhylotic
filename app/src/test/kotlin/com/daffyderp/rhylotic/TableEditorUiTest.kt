package com.daffyderp.rhylotic

import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.MarkdownTable
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tables edited as a grid: cells, rows, written back as one undo step; a new table inserted on its own lines. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class TableEditorUiTest {
    @get:Rule val compose = createComposeRule()

    private val body = "Plan.\n\n| Chapter | Words |\n|---|---|\n| One | 3200 |\n\nAfter."

    private fun open(text: String) {
        compose.setContent { RhyloticTheme { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = text), emptyList(), emptyList(), EditorActions()) } }
        compose.waitForIdle()
    }

    @Test fun editACellAddARowAndUndoItAll() {
        open(body)
        compose.runOnUiThread { compose.liveEditor().setSelection(body.indexOf("3200")) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Edit table").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Row 1, column 2").performTextReplacement("3,450")
        compose.onNodeWithText("Add row below").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Row 2, column 1").performTextReplacement("Two")
        compose.onNodeWithText("Done").performScrollTo().performClick()
        compose.waitForIdle()
        val t = MarkdownTable.at(compose.noteText(), compose.noteText().indexOf("Two"))!!.table
        assertEquals(listOf(listOf("Chapter", "Words"), listOf("One", "3,450"), listOf("Two", "")), t.rows)
        assertTrue(compose.noteText().startsWith("Plan.\n\n| Chapter |"))
        assertTrue(compose.noteText().endsWith("|\n\nAfter."))
        compose.runOnUiThread { compose.liveEditor().undo() }
        assertEquals(body, compose.noteText())
    }

    @Test fun insertATableOnItsOwnLines() {
        open("Notes for the chapter.")
        compose.runOnUiThread { compose.liveEditor().setSelection("Notes for the chapter.".length) }
        compose.waitForIdle()
        // The format bar's Table (More options no longer repeats it).
        compose.onNodeWithContentDescription("Table").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Insert table").performScrollTo().performClick()
        compose.waitForIdle()
        val text = compose.noteText()
        assertTrue(text, text.startsWith("Notes for the chapter.\n\n| Column 1 | Column 2 |"))
        assertEquals(3, MarkdownTable.at(text, text.length - 1)!!.table.rows.size)
    }

    @Test fun cancelLeavesTheNoteAlone() {
        open(body)
        compose.runOnUiThread { compose.liveEditor().setSelection(body.indexOf("One")) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Edit table").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.onNodeWithContentDescription("Row 1, column 1").performTextReplacement("Changed")
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(body, compose.noteText())
    }
}
