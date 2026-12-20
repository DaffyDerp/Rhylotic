package com.daffyderp.rhylotic

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Reading a note shows where other notes name it without linking it, with a Link for each. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class MentionsUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun mentionedInWithLink() {
        var linked: Pair<String, IntRange>? = null
        val m = NotesRepository.Mention("n9", "The storm", listOf(0..2), listOf("Ada closed the shutters."))
        compose.setContent { RhyloticTheme { EditorContent(SampleData.editorFormatted, emptyList(), emptyList(), EditorActions(onLinkMention = { id, r -> linked = id to r }), mentions = listOf(m)) } }
        compose.onNodeWithText("Mentioned in · 1").performScrollTo().assertExists()
        compose.onNodeWithText("Ada closed the shutters.").performScrollTo().assertExists()
        compose.onNodeWithText("Link").performScrollTo().performClick()
        assertEquals("n9" to 0..2, linked)
    }
}
