package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

/**
 * The word goal and the tags written in the text are not worked out from the whole note on every
 * keystroke (a 100k-word note would stall typing): they are read as the note opens, then again
 * when typing pauses, off the main thread, together with the meta line's word count.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class EditorPauseCountUiTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** The goal chip says it in words (its face shows "4/10" by a ring). */
    private fun hasGoal(text: String) = compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    @Test fun theGoalAndInlineTagsFollowTypingOnceItPauses() {
        val body = "---\ngoal: 10\n---\nFour words to start."
        compose.setContent {
            RhyloticTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    EditorContent(SampleData.editorFormatted.copy(title = "Draft", body = body, formatted = false), emptyList(), emptyList(), EditorActions())
                }
            }
        }
        compose.waitForIdle()
        assertTrue("goal read as the note opens", hasGoal("4 of 10 words"))

        compose.mainClock.autoAdvance = false
        compose.typeInNote(" Then six more words and #harbour")
        compose.mainClock.advanceTimeBy(200)
        // Mid-typing the line still shows the count from before: nothing recounted per keystroke.
        assertTrue("not recounted while typing", hasGoal("4 of 10 words"))
        assertTrue(compose.onAllNodes(hasText("harbour", substring = true)).fetchSemanticsNodes().none { n ->
            n.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Text) && n.config[androidx.compose.ui.semantics.SemanticsProperties.Text].any { it.text == "harbour" || it.text == "#harbour" }
        })

        // Typing pauses: counted once, off the main thread.
        compose.mainClock.advanceTimeBy(2_000)
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000) { hasGoal("Goal reached") }
        val words = com.daffyderp.rhylotic.core.model.Markdown.wordCount(compose.noteText())
        assertTrue("goal line shows the counted $words words", hasGoal("Goal reached · $words words"))
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("harbour", substring = true)).fetchSemanticsNodes().any { n ->
                n.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Text) && n.config[androidx.compose.ui.semantics.SemanticsProperties.Text].any { it.text.trimStart('#') == "harbour" }
            }
        }
        assertEquals("---\ngoal: 10\n---\nFour words to start. Then six more words and #harbour", compose.noteText())
    }
}
