package com.daffyderp.rhylotic

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import com.daffyderp.rhylotic.feature.notes.LocalAttachments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Images in the live editor: the picture off the cursor line, its size set from a slip on it; captions when reading. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class InlineImageUiTest {
    @get:Rule val compose = createComposeRule()

    private val body = "![Harbour in March|50](att:harbour)\n\nThe lamps along the wall were still lit."

    private fun open(formatted: Boolean) {
        compose.setContent {
            CompositionLocalProvider(LocalAttachments provides SampleAttachments) {
                RhyloticTheme { EditorContent(SampleData.editorFormatted.copy(formatted = formatted, body = body), emptyList(), emptyList(), EditorActions()) }
            }
        }
        compose.waitForIdle()
    }

    private fun pictureSpans() = compose.liveEditor().editableText.let { e -> e.getSpans(0, e.length, android.text.style.ReplacementSpan::class.java).size }

    @Test fun pictureOffTheCursorLineAndResizeOnIt() {
        open(formatted = false)
        val v = compose.liveEditor()
        // Robolectric gives the editor no window focus; style the cursor line as a focused editor would.
        compose.runOnUiThread { v.isFocusedForStyling = true; v.setSelection(body.length) }
        compose.waitForIdle()
        assertEquals("the image line is drawn as a picture", 1, pictureSpans())
        assertEquals(0, compose.onAllNodes(androidx.compose.ui.test.hasTestTag("image-size")).fetchSemanticsNodes().size)
        compose.runOnUiThread { v.setSelection(3) }
        compose.waitForIdle()
        assertEquals("on its line the Markdown shows", 0, pictureSpans())
        compose.onNodeWithText("Large").performClick()
        compose.waitForIdle()
        assertTrue(compose.noteText().startsWith("![Harbour in March|75](att:harbour)\n"))
        compose.onNodeWithText("Full width").performClick()
        compose.waitForIdle()
        assertTrue(compose.noteText().startsWith("![Harbour in March](att:harbour)\n"))
        compose.runOnUiThread { v.undo() }
        assertTrue(compose.noteText().startsWith("![Harbour in March|75](att:harbour)\n"))
    }

    @Test fun readingShowsTheCaption() {
        open(formatted = true)
        // The picture loads off the main thread; its caption is read once, as the picture's description.
        compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Harbour in March")).fetchSemanticsNodes().isNotEmpty() }
    }
}
