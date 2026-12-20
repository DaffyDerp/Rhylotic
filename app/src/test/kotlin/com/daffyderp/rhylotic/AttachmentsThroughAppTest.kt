package com.daffyderp.rhylotic

import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * Journey 15 through the real app (Robolectric, the real database): Settings → Storage →
 * Attachments lists every attachment with its type, size and the notes using it; the unused one
 * is flagged and filtered; rename; delete with Undo, then for good; "Used in" opens the note; and
 * a note's More → Attachments shows just its own.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class AttachmentsThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val data get() = (compose.activity.application as RhyloticApplication).data

    private fun settle(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            compose.waitForIdle()
            if (condition()) return
            Thread.sleep(10)
        }
        throw AssertionError("Timed out")
    }

    private fun has(m: androidx.compose.ui.test.SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun tapMenu(label: String) { compose.onNodeWithText(label).performSemanticsAction(SemanticsActions.OnClick); compose.waitForIdle() }

    /** A real picture (the vault fixture's ferry sign), so the thumbnail and the note can decode it. */
    private val png: ByteArray by lazy {
        java.util.zip.ZipFile("../tools/e2e/fixtures/obsidian-vault.zip").use { z -> z.getInputStream(z.getEntry("Garden vault/attachments/ferry sign.png")).readBytes() }
    }

    @Test fun everyAttachmentWithItsNotesRenameDeleteUndoAndOpen() {
        foldHome(compose.activity) // the list's own cards, not the home's
        val (walk, ferry) = runBlocking {
            data.settings.setOnboarded(true)
            data.attachments.put("pic1", "IMG_2041.png", "image/png", 1_766_000_000_000, png)
            data.attachments.put("pdf1", "tide table.pdf", "application/pdf", 1_765_000_000_000, ByteArray(1200))
            data.attachments.put("orphan1", "old scan.jpg", "image/jpeg", 1_764_000_000_000, ByteArray(300))
            val walk = data.notes.createNote(title = "Harbour walk", body = "![Harbour](att:pic1)\n\n[📎 tide table.pdf](att:pdf1)")
            val ferry = data.notes.createNote(title = "Ferry", body = "The quay again:\n\n![Quay](att:pic1)")
            walk to ferry
        }
        val settings = hasText("Settings") or hasContentDescription("Settings")
        settle { has(settings) }
        compose.onAllNodes(settings, useUnmergedTree = true)[0].performClick()
        settle { has(hasTestTag("storage-attachments")) }
        compose.onNodeWithTag("storage-attachments").performScrollTo().performClick()
        settle { has(hasTestTag("attachment-pic1")) }

        // Every attachment, newest first, with what it is, and the notes that use it.
        compose.onNodeWithTag("attachments-summary").assertExists()
        compose.onNodeWithContentDescription("3 attachments, ", substring = true).assertExists()
        compose.onNodeWithContentDescription(", 1 unused", substring = true).assertExists()
        compose.onNodeWithContentDescription("PNG picture", substring = true).assertExists()
        compose.onNodeWithContentDescription("PDF, 1 KB", substring = true).assertExists()
        compose.onAllNodes(hasTestTag("used-in-$walk") and hasText("Harbour walk"))[0].assertExists()
        assertEquals(2, compose.onAllNodes(hasTestTag("used-in-$walk")).fetchSemanticsNodes().size) // the picture and the PDF
        compose.onNode(hasTestTag("attachment-orphan1")).assertExists()
        compose.onNode(hasTestTag("attachment-unused"), useUnmergedTree = true).assertExists()

        // The unused filter.
        compose.onNodeWithText("Unused · 1").performClick()
        settle { !has(hasTestTag("attachment-pic1")) }
        compose.onNode(hasTestTag("attachment-orphan1")).assertExists()
        compose.onNodeWithText("All").performClick()
        settle { has(hasTestTag("attachment-pic1")) }

        // Rename, in place.
        compose.onNodeWithContentDescription("Options for IMG_2041.png").performClick()
        tapMenu("Rename…")
        settle { has(hasTestTag("attachment-rename-field")) }
        compose.onNodeWithTag("attachment-rename-field").performTextReplacement("Harbour at dusk.png")
        compose.onNodeWithText("Rename").performClick()
        settle { runBlocking { data.attachments.get("pic1")!!.name } == "Harbour at dusk.png" }
        settle { has(hasText("Harbour at dusk.png")) }

        // Delete, and Undo: it's back, file and all.
        compose.onNodeWithContentDescription("Options for old scan.jpg").performClick()
        tapMenu("Delete")
        settle { !has(hasTestTag("attachment-orphan1")) && has(hasText("Deleted “old scan.jpg”", substring = true)) }
        compose.onNodeWithText("Undo").performClick()
        settle { has(hasTestTag("attachment-orphan1")) }
        assertNotNull(runBlocking { data.attachments.get("orphan1") })
        assertNotNull(data.attachments.file("orphan1"))

        // Delete again, then leave: gone for good.
        compose.onNodeWithContentDescription("Options for old scan.jpg").performClick()
        tapMenu("Delete")
        settle { !has(hasTestTag("attachment-orphan1")) }
        assertNotNull("not until the snackbar goes", runBlocking { data.attachments.get("orphan1") })

        // "Used in": Ferry opens.
        compose.onNode(hasTestTag("used-in-$ferry")).performClick()
        settle { has(hasText("Ferry")) && has(hasContentDescription("More options")) }
        settle { runBlocking { data.attachments.get("orphan1") } == null }
        assertNull(data.attachments.file("orphan1"))
        compose.activity.onBackPressedDispatcher.onBackPressed()
        settle { has(hasTestTag("attachments-list")) }
        compose.activity.onBackPressedDispatcher.onBackPressed()
        settle { !has(hasTestTag("attachments-list")) }

        // From a note: More → Attachments shows just its own.
        compose.onAllNodes(hasText("Notes") or hasContentDescription("Notes"), useUnmergedTree = true)[0].performClick()
        settle { has(hasText("Harbour walk", substring = true)) }
        compose.onAllNodes(hasText("Harbour walk", substring = true))[0].performClick()
        settle { has(hasContentDescription("More options")) }
        compose.onNodeWithContentDescription("More options").performClick()
        tapMenu("Attachments")
        settle { has(hasText("In “Harbour walk”")) }
        compose.onNodeWithContentDescription("2 attachments", substring = true).assertExists()
        compose.onNode(hasTestTag("attachment-pdf1")).assertExists()
        compose.onNodeWithContentDescription("Show every attachment").performClick()
        settle { has(hasContentDescription("2 attachments", substring = true)) && !has(hasText("In “Harbour walk”")) }
    }
}
