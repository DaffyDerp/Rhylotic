package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Opening a 100,000-word manuscript in Read froze the app (the benchmark's emulator killed it as
 * not responding): Read drew every paragraph at once in a plain column. Read is a lazy list now,
 * so only the paragraphs on screen are composed, and the end of the book is there when scrolled to.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class LongNoteReadUiTest {
    @get:Rule val compose = createComposeRule()

    private fun manuscript(words: Int): String = buildString {
        var written = 0; var chapter = 1
        val lexicon = listOf("the", "lantern", "harbour", "and", "of", "a", "quiet", "road", "she", "remembered", "letters", "under", "frost")
        while (written < words) {
            append("# Chapter ").append(chapter++).append("\n\n")
            repeat(18) { p ->
                for (w in 0 until 100) append(lexicon[(w * 7 + p) % lexicon.size]).append(if (w == 99) ". " else " ")
                append("\n\n"); written += 100
            }
        }
        append("Last words of the book.")
    }

    @Test fun aHundredThousandWordNoteOpensInReadWithoutDrawingEveryParagraph() {
        val body = manuscript(100_000)
        val start = System.nanoTime()
        compose.setContent {
            RhyloticTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    EditorContent(SampleData.editorFormatted.copy(title = "Long manuscript", body = body, formatted = true), emptyList(), emptyList(), EditorActions())
                }
            }
        }
        compose.waitForIdle()
        val openMs = (System.nanoTime() - start) / 1_000_000
        println("Read opened a ${body.length}-character note in $openMs ms")
        assertTrue("the opening chapter is drawn", compose.onAllNodes(hasText("Chapter 1", substring = true)).fetchSemanticsNodes().isNotEmpty())
        assertTrue("the end of the book is not composed until scrolled to", compose.onAllNodes(hasText("Last words of the book", substring = true)).fetchSemanticsNodes().isEmpty())
        // Scrolled to the end, it is there.
        compose.onNodeWithTag("read-page").performScrollToNode(hasText("Last words of the book", substring = true))
        assertTrue(compose.onAllNodes(hasText("Last words of the book", substring = true)).fetchSemanticsNodes().isNotEmpty())
    }
}
