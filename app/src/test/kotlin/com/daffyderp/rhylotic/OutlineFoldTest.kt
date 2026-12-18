package com.daffyderp.rhylotic

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OutlineFoldTest {
    @get:Rule val compose = createComposeRule()

    @Test fun tappingAHeadingFoldsItsSectionUntilTheNextHeading() {
        val body = "## To do\n- sow seeds\n### Later\n- prune\n## Done\n- turned compost"
        compose.setContent {
            RhyloticTheme { EditorContent(SampleData.editorFormatted.copy(body = body), emptyList(), emptyList(), EditorActions()) }
        }
        compose.onNodeWithText("sow seeds").assertIsDisplayed()
        compose.onNodeWithText("To do").performClick()
        compose.onNodeWithText("sow seeds").assertDoesNotExist()
        compose.onNodeWithText("prune").assertDoesNotExist() // the sub-heading's section folds too
        compose.onNodeWithText("turned compost").assertIsDisplayed()
        compose.onNodeWithText("To do").performClick()
        compose.onNodeWithText("prune").assertIsDisplayed()
    }
}
