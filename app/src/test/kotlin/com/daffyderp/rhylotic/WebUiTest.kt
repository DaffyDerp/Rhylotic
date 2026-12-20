package com.daffyderp.rhylotic

import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performSemanticsAction
import com.daffyderp.rhylotic.core.data.WebGraph
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.web.ForceLayout
import com.daffyderp.rhylotic.feature.web.WebContent
import com.daffyderp.rhylotic.feature.web.WebLoad
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-hdpi")
class WebUiTest {
    @get:Rule val compose = createComposeRule()

    /** The list sheet is how TalkBack users reach notes, so it must select and open them. */
    @Test fun findANoteSelectsItAndOpens() {
        var opened: String? = null
        compose.setContent { RhyloticTheme { WebContent(SampleData.webLoaded(), focusId = null, onOpenNote = { opened = it }) } }
        compose.onNodeWithContentDescription("Find a note in the Web (as a list)").performClick()
        compose.onNodeWithText("Find a note").performTextInput("ferry")
        // The same action TalkBack performs on a double tap.
        compose.onNodeWithText("Ferry timetable").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText("Linked with 2\u00A0notes").assertIsDisplayed()
        compose.onNodeWithText("Open note").performClick()
        assertEquals("w3", opened)
    }

    @Test fun aroundAndWholeWebSwitch() {
        compose.setContent { RhyloticTheme { WebContent(SampleData.webLoaded(), focusId = "w1") } }
        // Around a note, the bar names the note and the chip says "Around this note".
        compose.onAllNodesWithText("Character notes")[0].assertIsDisplayed()
        compose.onNodeWithText("Around this note").assertIsDisplayed()
        compose.onNodeWithText("Whole Web").performClick()
        compose.onNodeWithText("Web").assertIsDisplayed()
    }

    @Test fun unlinkedNoteExplainsWhyItIsMissing() {
        compose.setContent { RhyloticTheme { WebContent(SampleData.webLoaded(), focusId = "not-linked") } }
        compose.onNodeWithText("This note has no links yet, so it isn't in the Web.").assertIsDisplayed()
    }

    @Test fun emptyWebTeachesLinking() {
        compose.setContent { RhyloticTheme { WebContent(WebLoad.Loaded(WebGraph(emptyList(), emptyList()), ForceLayout(0, emptyList())), focusId = null) } }
        compose.onNodeWithText("No links yet").assertIsDisplayed()
    }

    @Test fun failureSaysNotesAreSafe() {
        compose.setContent { RhyloticTheme { WebContent(WebLoad.Failed("Couldn't build the Web. Your notes are fine; try again later."), focusId = null) } }
        compose.onNodeWithText("The Web didn't load").assertIsDisplayed()
    }
}
