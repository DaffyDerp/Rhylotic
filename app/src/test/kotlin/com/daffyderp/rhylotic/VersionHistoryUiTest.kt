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

    private val then = "The first paragraph.\n\nThe second, which goes.\n\nThe third stays."
    private val version = NoteVersion(7, "n", "T", then, savedAt = 1_766_000_000_000)

    @Test fun listShowsHowFarEachVersionIsFromNow() {
        compose.setContent { RhyloticTheme { VersionHistoryPanel(listOf(version), "The first paragraph, edited.\n\nThe third stays.", {}, {}) } }
        compose.onNodeWithText("1\u00A0paragraph changed\u00A0· 1\u00A0cut").assertExists()
    }

    @Test fun putOneParagraphBackThenTheRest() {
        var now by mutableStateOf("The first paragraph, edited.\n\nThe third stays.")
        var whole: NoteVersion? = null
        compose.setContent { RhyloticTheme { VersionHistoryPanel(listOf(version), now, onRestoreWhole = { whole = it }, onRestoreParagraph = { now = it.text }) } }
        compose.onNodeWithTag("version-7").performClick()
        compose.onNodeWithContentDescription("Only in this version: The second, which goes.").assertExists()
        compose.onNodeWithText("Put it back").performClick()
        compose.waitForIdle()
        assertEquals("The first paragraph, edited.\n\nThe second, which goes.\n\nThe third stays.", now)
        // The paragraph is no longer a difference; the changed one still is.
        assertEquals(0, compose.onAllNodesWithText("Put it back").fetchSemanticsNodes().size)
        compose.onNodeWithText("Put this paragraph back").performClick()
        compose.waitForIdle()
        assertEquals(then, now)
        compose.onNodeWithText("Same as now", substring = true).assertExists() // after the time, for a version from another year
        assertEquals(0, compose.onAllNodesWithText("Restore the whole version").fetchSemanticsNodes().size)
        compose.onNodeWithContentDescription("All versions").performClick()
        compose.onNodeWithText("Same as now").assertExists()
        assertEquals(null, whole)
    }

    @Test fun restoreTheWholeVersion() {
        var whole: NoteVersion? = null
        compose.setContent { RhyloticTheme { VersionHistoryPanel(listOf(version), "Something else entirely.", onRestoreWhole = { whole = it }, onRestoreParagraph = {}, initiallyOpen = 7) } }
        compose.onNodeWithText("Restore the whole version").performClick()
        assertEquals(version, whole)
    }

    /** The screenshot's sample: the storm is a cut paragraph (not "changed" into the ferry), and goes back where it was. */
    @Test fun theSamplePairsParagraphsByLikeness() {
        var now by mutableStateOf(SampleWriting.chapterNow)
        compose.setContent { RhyloticTheme { VersionHistoryPanel(SampleWriting.versions, now, {}, onRestoreParagraph = { now = it.text }, initiallyOpen = 2) } }
        compose.onNodeWithText("2\u00A0paragraphs changed\u00A0· 1\u00A0added\u00A0· 1\u00A0cut", substring = true).assertExists()
        compose.onNodeWithContentDescription("Only in this version: The storm reached the island before dark.").assertExists()
        compose.onNodeWithText("Put it back").performClick()
        compose.waitForIdle()
        val paras = SampleWriting.chapterNow.split("\n\n")
        assertEquals(listOf(paras[0], "The storm reached the island before dark.", paras[1], paras[2]).joinToString("\n\n"), now)
    }
}
