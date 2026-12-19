package com.daffyderp.rhylotic

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class PasteLinkUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun pastingAnAddressOffersAMarkdownLink() {
        var body = ""
        val state = SampleData.editorFormatted.copy(formatted = false, body = "Seeds: ")
        compose.setContent { RhyloticTheme { EditorContent(state, emptyList(), emptyList(), EditorActions(onBody = { body = it })) } }
        compose.liveEditor().let { v -> compose.runOnUiThread { v.requestFocus(); v.editableText.insert(v.selectionStart.coerceAtLeast(0), "https://example.com/seeds") } }; compose.waitForIdle()
        compose.onNodeWithText("Link to example.com/seeds").assertExists()
        compose.onNodeWithText("Make it a link").performClick()
        assertTrue(body, body.endsWith("[example.com/seeds](https://example.com/seeds)"))
    }
}
