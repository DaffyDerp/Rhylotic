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
import org.junit.Assert.assertTrue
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
        compose.waitForText("1 of 3")
        compose.onNodeWithContentDescription("Replace with").performTextReplacement("dog")
        compose.onNodeWithText("Replace").performClick()
        compose.waitForIdle()
        assertEquals("dog, Cat, concatenate, cat.", compose.noteText())
        compose.waitForText("1 of 2")
        compose.onNodeWithText("Replace all").performClick()
        compose.waitForNoteText("dog, dog, concatenate, dog.")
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
        compose.waitForText("1 of 1")
        compose.onNodeWithText("Replace all").performClick()
        compose.waitForNoteText("19/12/2026")
    }

    /** A runaway pattern gives up within its time budget and says so; the editor stays usable. */
    @Test fun aCatastrophicPatternSaysItIsTooSlow() {
        open("a".repeat(60) + "!")
        compose.onNodeWithText("Regex").performClick()
        val t0 = System.nanoTime()
        compose.onNodeWithContentDescription("Find in note").performTextReplacement("(.*a){30}")
        compose.waitForText("Pattern too slow")
        assertTrue("took ${(System.nanoTime() - t0) / 1_000_000} ms", (System.nanoTime() - t0) / 1_000_000 < 4_000)
        compose.onNodeWithText("Pattern?").assertExists()
        // Typing still goes straight in.
        compose.typeInNote("b")
        assertTrue(compose.noteText().endsWith("b"))
    }
}
