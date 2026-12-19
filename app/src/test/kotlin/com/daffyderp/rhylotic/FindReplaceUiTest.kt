package com.daffyderp.rhylotic

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class FindReplaceUiTest {
    @get:Rule val compose = createComposeRule()

    private fun open(body: String) {
        val state = SampleData.editorFormatted.copy(formatted = false, body = body)
        compose.setContent { RhyloticTheme { EditorContent(state, emptyList(), emptyList(), EditorActions(), initialFind = "") } }
        compose.onNodeWithContentDescription("Replace and options").performClick()
    }

    @Test fun replaceOneThenAll() {
        open("cat, Cat, concatenate, cat.")
        compose.onNodeWithContentDescription("Find in note").performTextReplacement("cat")
        compose.onNodeWithText("Whole words").performClick()
        compose.onNodeWithText("1 of 3").assertExists()
        compose.onNodeWithContentDescription("Replace with").performTextReplacement("dog")
        compose.onNodeWithText("Replace").performClick()
        compose.waitForIdle()
        assertEquals("dog, Cat, concatenate, cat.", compose.noteText())
        compose.onNodeWithText("All").performClick()
        compose.waitForIdle()
        assertEquals("dog, dog, concatenate, dog.", compose.noteText())
        // One step undoes the whole Replace all.
        compose.runOnUiThread { compose.liveEditor().undo() }
        assertEquals("dog, Cat, concatenate, cat.", compose.noteText())
    }

    @Test fun regexWithGroupsAndABadPattern() {
        open("2026-12-19")
        compose.onNodeWithText("Regex").performClick()
        compose.onNodeWithContentDescription("Find in note").performTextReplacement("(")
        compose.onNodeWithText("Pattern?").assertExists()
        compose.onNodeWithContentDescription("Find in note").performTextReplacement("(\\d+)-(\\d+)-(\\d+)")
        compose.onNodeWithContentDescription("Replace with").performTextReplacement("$3/$2/$1")
        compose.onNodeWithText("All").performClick()
        compose.waitForIdle()
        assertEquals("19/12/2026", compose.noteText())
    }
}
