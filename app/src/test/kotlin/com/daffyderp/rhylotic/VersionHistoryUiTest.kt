package com.daffyderp.rhylotic

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.NoteVersion
import com.daffyderp.rhylotic.feature.notes.VersionHistoryPanel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Version history: what changed since a version, putting one paragraph back, or all of it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class VersionHistoryUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** Between a summary's parts (the editor's meta-line separator). */
    private val dot = "\u00A0\u00A0·  "

    private fun waitFor(text: String, substring: Boolean = false) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForGone(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

    private val then = "The first paragraph.\n\nThe second, which goes.\n\nThe third stays."
    private val version = NoteVersion(7, "n", "T", then, savedAt = 1_766_000_000_000)

    @Test fun listShowsHowFarEachVersionIsFromNow() {
        compose.setContent { RhyloticTheme { VersionHistoryPanel(listOf(version), "The first paragraph, edited.\n\nThe third stays.", {}, {}) } }
        waitFor("1\u00A0paragraph\u00A0changed${dot}1\u00A0cut")
    }

    @Test fun putOneParagraphBackThenTheRest() {
        var now by mutableStateOf("The first paragraph, edited.\n\nThe third stays.")
        var whole: NoteVersion? = null
        compose.setContent { RhyloticTheme { VersionHistoryPanel(listOf(version), now, onRestoreWhole = { whole = it }, onRestoreParagraph = { now = it.text }) } }
        compose.onNodeWithTag("version-7").performClick()
        waitFor("Put it back")
        compose.onNodeWithContentDescription("Only in this version: The second, which goes.").assertExists()
        compose.onNodeWithText("Put it back").performClick()
        compose.waitForIdle()
        assertEquals("The first paragraph, edited.\n\nThe second, which goes.\n\nThe third stays.", now)
        // The paragraph is no longer a difference (once worked out again); the changed one still is.
        waitForGone("Put it back")
        compose.onNodeWithText("Put this paragraph back").performClick()
        compose.waitForIdle()
        assertEquals(then, now)
        waitFor("Same\u00A0as\u00A0now", substring = true) // after the time, for a version from another year
        waitForGone("Restore the whole version")
        compose.onNodeWithContentDescription("All versions").performClick()
        waitFor("Same\u00A0as\u00A0now")
        assertEquals(null, whole)
    }

    @Test fun restoreTheWholeVersion() {
        var whole: NoteVersion? = null
        compose.setContent { RhyloticTheme { VersionHistoryPanel(listOf(version), "Something else entirely.", onRestoreWhole = { whole = it }, onRestoreParagraph = {}, initiallyOpen = 7) } }
        waitFor("Restore the whole version")
        compose.onNodeWithText("Restore the whole version").performClick()
        assertEquals(version, whole)
    }

    /** The screenshot's sample: the storm is a cut paragraph (not "changed" into the ferry), and goes back where it was. */
    @Test fun theSamplePairsParagraphsByLikeness() {
        var now by mutableStateOf(SampleWriting.chapterNow)
        compose.setContent { RhyloticTheme { VersionHistoryPanel(SampleWriting.versions, now, {}, onRestoreParagraph = { now = it.text }, initiallyOpen = 2) } }
        waitFor("2\u00A0paragraphs\u00A0changed${dot}1\u00A0added${dot}1\u00A0cut", substring = true)
        compose.onNodeWithContentDescription("Only in this version: The storm reached the island before dark.").assertExists()
        compose.onNodeWithText("Put it back").performClick()
        compose.waitForIdle()
        val paras = SampleWriting.chapterNow.split("\n\n")
        assertEquals(listOf(paras[0], "The storm reached the island before dark.", paras[1], paras[2]).joinToString("\n\n"), now)
    }

    /**
     * The differences are worked out off the main thread: a rewritten chapter (200 paragraphs, each
     * alike enough to the others to be weighed word by word) shows a quiet placeholder at once, then
     * the summary. Worked out during composition, the first frame would wait for it all.
     */
    @Test fun aLongRewriteIsComparedOffTheMainThread() {
        val vocab = (1..60).map { "word$it" }
        val rnd = java.util.Random(7)
        fun para() = vocab.shuffled(rnd).joinToString(" ") + "."
        val longThen = List(200) { para() }.joinToString("\n\n")
        val longNow = List(200) { para() }.joinToString("\n\n")
        val v = NoteVersion(9, "n", "T", longThen, savedAt = 1_766_000_000_000)
        val t0 = System.nanoTime()
        compose.setContent { RhyloticTheme { VersionHistoryPanel(listOf(v), longNow, {}, {}, initiallyOpen = 9) } }
        val firstFrameMs = (System.nanoTime() - t0) / 1_000_000
        compose.onNodeWithText("Comparing\u00A0with\u00A0now\u2026", substring = true).assertExists()
        assertEquals(0, compose.onAllNodesWithText("Restore the whole version").fetchSemanticsNodes().size)
        compose.waitUntil(60_000) { compose.onAllNodesWithText("Restore the whole version").fetchSemanticsNodes().isNotEmpty() }
        val allMs = (System.nanoTime() - t0) / 1_000_000
        assertEquals(0, compose.onAllNodesWithText("Comparing\u00A0with\u00A0now\u2026", substring = true).fetchSemanticsNodes().size)
        println("first frame $firstFrameMs ms, compared in $allMs ms")
    }
}
