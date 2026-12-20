package com.daffyderp.rhylotic

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration

/**
 * Journey 14 through the real app (Robolectric, the real database): Settings → Markdown and
 * Obsidian → Import a vault or folder… → the system picker hands back the zipped vault → the
 * preview → Import → the report (added, updated, skipped) → the vault is a folder in Notes, and
 * importing it again adds nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class MarkdownImportThroughAppTest {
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

    private fun importThroughThePicker(zip: File) {
        compose.onNodeWithTag("import-markdown").performScrollTo().performClick()
        compose.waitForIdle()
        val asked = shadowOf(compose.activity).nextStartedActivityForResult
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, asked.intent.action)
        shadowOf(compose.activity).receiveResult(asked.intent, Activity.RESULT_OK, Intent().setData(Uri.fromFile(zip)))
        settle { has(hasTestTag("markdown-preview")) }
    }

    @Test fun aZippedObsidianVaultComesInFromSettingsWithItsReport() {
        runBlocking { data.settings.setOnboarded(true) }
        val zip = File(compose.activity.cacheDir, "obsidian-vault.zip").apply { File("../tools/e2e/fixtures/obsidian-vault.zip").copyTo(this, overwrite = true) }
        val settings = hasText("Settings") or hasContentDescription("Settings")
        settle { has(settings) }
        compose.onAllNodes(settings, useUnmergedTree = true)[0].performClick()
        settle { has(hasTestTag("import-markdown")) }

        importThroughThePicker(zip)
        compose.onNodeWithText("Import “Garden vault”?").assertExists()
        compose.onNodeWithText("7 notes · 4 folders · 4 attachments").assertExists()
        compose.onNodeWithTag("markdown-import-confirm").performClick()
        settle { has(hasTestTag("markdown-report")) }
        compose.onNodeWithText("Imported “Garden vault”").assertExists()
        compose.onNode(hasTestTag("report-Added") and hasText("7")).assertExists()
        compose.onNode(hasTestTag("report-Skipped") and hasText("0")).assertExists()
        compose.onNodeWithText("Broken/Binary.md", substring = false).assertExists() // reported, not lost
        compose.onNodeWithText("Done").performClick()
        settle { !has(hasTestTag("markdown-report")) }

        val notes = runBlocking { data.notes.activeNotes.first() }
        assertEquals(7, notes.size)
        val north = notes.single { it.title == "North bed" }
        assertTrue(north.body.contains("![[Seed list#To sow]]"))
        assertEquals(listOf("beds", "spring"), north.tags)

        // The same vault again: everything is already here, nothing doubles.
        importThroughThePicker(zip)
        compose.onNodeWithText("7 notes came in before. They're updated only if they changed there and you haven't edited them here.").assertExists()
        compose.onNodeWithTag("markdown-import-confirm").performClick()
        settle { has(hasTestTag("markdown-report")) }
        compose.onNodeWithText("Skipped notes were already here word for word, or you've edited them here since they came in (your edits are kept).").assertExists()
        compose.onNodeWithText("Done").performClick()
        assertEquals(7, runBlocking { data.notes.activeNotes.first().size })

        // In Notes, the vault is a folder with its own folders inside.
        compose.onAllNodes(hasText("Notes") or hasContentDescription("Notes"), useUnmergedTree = true)[0].performClick()
        settle { has(hasText("Garden vault")) }
        compose.onNodeWithText("Garden vault").performClick()
        settle { has(hasText("Beds")) && has(hasText("Welcome", substring = true)) }
    }
}
