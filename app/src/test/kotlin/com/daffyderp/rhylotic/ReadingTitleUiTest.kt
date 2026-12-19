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
        show(SampleData.editorFormatted.copy(title = "The North Bed", body = "# *The north bed.*\n\nFoxgloves by the wall.\n\n## To do\n- Mend the gate"))
        compose.onAllNodesWithText("The North Bed", ignoreCase = true).assertCountEquals(1)
        compose.onAllNodesWithText("The north bed.", ignoreCase = true).assertCountEquals(0)
        // Other headings stay.
        compose.onAllNodesWithText("To do").assertCountEquals(1)
    }

    @Test fun aDifferentOpeningHeadingStays() {
        show(SampleData.editorFormatted.copy(title = "The north bed", body = "# Where it went\n\nFoxgloves by the wall."))
        compose.onAllNodesWithText("Where it went").assertCountEquals(1)
    }

    @Test fun rawModeStillShowsTheHeading() {
        show(SampleData.editorFormatted.copy(title = "The north bed", body = "# The north bed\n\nFoxgloves by the wall.", formatted = false))
        // Writing mode is the native live editor: the heading is in its text (shown as a heading).
        org.junit.Assert.assertTrue(compose.noteText().startsWith("# The north bed"))
    }
}
