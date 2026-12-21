package com.daffyderp.rhylotic

import androidx.compose.ui.test.performSemanticsAction
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Full screen leaves only the words; back brings the bars back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class FullScreenUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun shown(desc: String) = compose.onAllNodes(hasContentDescription(desc)).fetchSemanticsNodes().isNotEmpty()

    @Test fun fullScreenHidesTheBarsAndBackRestoresThem() {
        val state = SampleData.editorFormatted.copy(formatted = false)
        compose.setContent { RhyloticTheme { EditorContent(state, emptyList(), emptyList(), EditorActions()) } }
        assertTrue(shown("Back to notes"))
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Full screen").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue("top bar hidden", !shown("Back to notes"))
        assertTrue("the words stay", shown("Note text"))
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertTrue("bars back after back", shown("Back to notes"))
    }

    @Test fun fullScreenIsOfferedOnlyWhileWriting() {
        val state = SampleData.editorFormatted.copy(formatted = true)
        compose.setContent { RhyloticTheme { EditorContent(state, emptyList(), emptyList(), EditorActions()) } }
        compose.onNodeWithContentDescription("More options").performClick()
        assertTrue(compose.onAllNodes(androidx.compose.ui.test.hasText("Full screen")).fetchSemanticsNodes().isEmpty())
    }
}
