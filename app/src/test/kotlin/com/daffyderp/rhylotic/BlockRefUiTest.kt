package com.daffyderp.rhylotic

import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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

/** Copy link to this paragraph: the paragraph gets a ^id (nothing else changes) and [[Title#^id]] is copied. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class BlockRefUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun copyLinkToAParagraph() {
        val body = "First paragraph.\n\nThe ferry did not run."
        var clip: androidx.compose.ui.platform.ClipboardManager? = null
        compose.setContent {
            clip = LocalClipboardManager.current
            RhyloticTheme { EditorContent(SampleData.editorFormatted.copy(formatted = false, title = "The storm", body = body), emptyList(), emptyList(), EditorActions()) }
        }
        compose.runOnUiThread { compose.liveEditor().setSelection(body.indexOf("ferry")) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Copy link to this paragraph").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        val text = compose.noteText()
        val id = Regex("""\^([a-z0-9]+)$""").find(text)!!.groupValues[1]
        assertEquals("$body ^$id", text)
        assertEquals("[[The storm#^$id]]", clip!!.getText()!!.text)
        assertTrue(text.startsWith("First paragraph.\n\n"))
    }
}
