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
        val body = "## To do\n- draft the quay scene\n### Later\n- revise\n## Done\n- cut the prologue"
        compose.setContent {
            RhyloticTheme { EditorContent(SampleData.editorFormatted.copy(body = body), emptyList(), emptyList(), EditorActions()) }
        }
        compose.onNodeWithText("draft the quay scene").assertIsDisplayed()
        compose.onNodeWithText("To do").performClick()
        compose.onNodeWithText("draft the quay scene").assertDoesNotExist()
        compose.onNodeWithText("revise").assertDoesNotExist() // the sub-heading's section folds too
        compose.onNodeWithText("cut the prologue").assertIsDisplayed()
        compose.onNodeWithText("To do").performClick()
        compose.onNodeWithText("revise").assertIsDisplayed()
    }
}
