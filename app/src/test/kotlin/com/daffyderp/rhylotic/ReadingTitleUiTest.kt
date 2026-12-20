package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import com.daffyderp.rhylotic.feature.notes.EditorState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A body opening with the title as a heading shows the title once when reading; raw mode keeps it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class ReadingTitleUiTest {
    @get:Rule val compose = createComposeRule()

    private fun show(state: EditorState) = compose.setContent {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            RhyloticTheme { Surface(Modifier.fillMaxSize()) { EditorContent(state, emptyList(), emptyList(), EditorActions()) } }
        }
    }

    @Test fun readingShowsTheTitleOnce() {
        show(SampleData.editorFormatted.copy(title = "The Crossing", body = "# *The crossing.*\n\nMara takes the night ferry.\n\n## To do\n- Cut the prologue"))
        compose.onAllNodesWithText("The Crossing", ignoreCase = true).assertCountEquals(1)
        compose.onAllNodesWithText("The crossing.", ignoreCase = true).assertCountEquals(0)
        // Other headings stay.
        compose.onAllNodesWithText("To do").assertCountEquals(1)
    }

    @Test fun aDifferentOpeningHeadingStays() {
        show(SampleData.editorFormatted.copy(title = "The crossing", body = "# Where she went\n\nMara takes the night ferry."))
        compose.onAllNodesWithText("Where she went").assertCountEquals(1)
    }

    @Test fun rawModeStillShowsTheHeading() {
        show(SampleData.editorFormatted.copy(title = "The crossing", body = "# The crossing\n\nMara takes the night ferry.", formatted = false))
        // Writing mode is the native live editor: the heading is in its text (shown as a heading).
        org.junit.Assert.assertTrue(compose.noteText().startsWith("# The crossing"))
    }
}
