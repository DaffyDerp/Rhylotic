package com.daffyderp.rhylotic

import androidx.compose.ui.test.performSemanticsAction
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.WordGoal
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * The word goal is set in a slip under the bar while writing (a dialog over the writing view froze
 * it, labelled its field "Name", couldn't take a goal off, and left the cursor where the words had
 * been before the goal was written above them).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class GoalSlipUiTest {
    @get:Rule val compose = createComposeRule()

    private val words = "The last ferry left Garrow at ten in winter. Marit watched the tide come up the weed."
    private var body by mutableStateOf(words)

    private fun settle() {
        compose.runOnUiThread { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300)) }
        compose.waitForIdle()
    }

    private fun openGoal() {
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Word goal…").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle()
    }

    @Test fun setAGoalAndTheCursorStaysInItsWordThenTakeItOff() {
        val at = words.indexOf("Marit")
        compose.setContent {
            RhyloticTheme { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = body), emptyList(), emptyList(), EditorActions(onBody = { body = it }), initialCursor = at) }
        }
        settle()
        compose.runOnUiThread { compose.liveEditor().apply { requestFocus(); setSelection(at) } }
        openGoal()
        compose.onNodeWithTag("goal-slip").assertExists()
        compose.onNodeWithText("Word goal").assertExists()
        compose.onNodeWithContentDescription("Words to write").performTextInput("3000")
        compose.onNodeWithText("Set goal").performClick()
        settle()
        assertEquals(3000, WordGoal.goal(body))
        assertTrue("the slip goes", compose.onAllNodes(hasText("Set goal")).fetchSemanticsNodes().isEmpty())
        val v = compose.liveEditor()
        assertEquals("the cursor is still before “Marit”", body.indexOf("Marit"), v.selectionStart)
        assertTrue("and back in the text", v.hasFocus())
        compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("of 3,000 words", substring = true)).fetchSemanticsNodes().isNotEmpty() }

        openGoal()
        compose.onNodeWithText("Remove goal").performClick()
        settle()
        assertNull(WordGoal.goal(body))
        assertEquals(words, body)
    }
}
