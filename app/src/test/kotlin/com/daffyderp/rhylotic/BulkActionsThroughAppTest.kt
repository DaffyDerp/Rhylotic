package com.daffyderp.rhylotic

import android.content.Intent
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.zip.ZipFile

/**
 * FEATURES.md, Notes list → choosing several notes: a long press starts choosing, Select all, and
 * every action on the chosen notes (Pin, Move, Tag, Duplicate, Export as Markdown, Lock, Trash),
 * each change with Undo on the slip. Driven through the real app and database.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class BulkActionsThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = AppDriver(compose)

    @org.junit.Before fun roots() = forgetFileProviderRoots()

    private fun notes(vararg titles: String) = app.db { app.data.notes.activeNotes.first() }.filter { it.title in titles }
    private fun choose(vararg titles: String) {
        app.longPressText(titles.first())
        app.settle("choosing") { app.shows("1 selected") }
        titles.drop(1).forEachIndexed { i, t -> app.tapText(t); app.settle("${i + 2} chosen") { app.shows("${i + 2} selected") } }
    }

    /** A long press chooses the note at once (no menu first); Pin, Move and Tag act on every chosen note, and Undo puts each back. */
    @Test fun aLongPressChoosesAndEachActionHasUndo() {
        app.start {
            data.notes.createFolder("Archive", null)
            data.notes.createNote(title = "Alpha", body = "One.")
            data.notes.createNote(title = "Beta", body = "Two. #harbour")
            data.notes.createNote(title = "Gamma", body = "Three.")
        }
        app.settle("the notes") { app.shows("Gamma") }
        val archive = app.db { app.data.notes.folderList.first() }.single().id

        choose("Alpha", "Beta")
        app.tap(hasText("Pin"))
        app.settle("both pinned, with Undo") { notes("Alpha", "Beta").all { it.pinned } && app.shows("Pinned 2 notes") }
        assertTrue("Gamma untouched", notes("Gamma").none { it.pinned })
        app.tapText("Undo")
        app.settle("unpinned again") { notes("Alpha", "Beta").none { it.pinned } }

        choose("Alpha", "Beta")
        app.tap(hasText("Move"))
        app.choose("Archive")
        app.settle("both moved, with Undo") { notes("Alpha", "Beta").all { it.folderId == archive } && app.shows("Moved 2 notes to “Archive”") }
        app.tapText("Undo")
        app.settle("back at the top level") { notes("Alpha", "Beta").all { it.folderId == null } }

        // Tag asks on a slip above the dock: typed, or one of the library's tags as a chip.
        choose("Alpha", "Gamma")
        app.tap(hasText("Tag"))
        app.settle("the tag slip") { app.has(hasTestTag("tag-slip")) && app.shows("Tag 2 notes") && app.shows("#harbour") }
        app.type("quay notes", hasTestTag("tag-slip-field"))
        app.tapText("Add tag")
        app.settle("both tagged, with Undo") { notes("Alpha", "Gamma").all { "quay-notes" in it.tags } && app.shows("Tagged 2 notes #quay-notes") }
        app.tapText("Undo")
        app.settle("the tag taken off") { notes("Alpha", "Gamma").none { "quay-notes" in it.tags } }
        choose("Alpha")
        app.tap(hasText("Tag"))
        app.settle("the tag slip") { app.shows("Tag 1 note") }
        app.tap(hasText("#harbour") and androidx.compose.ui.test.hasAnyAncestor(hasTestTag("tag-slip")))
        app.settle("tagged from the chip") { notes("Alpha").single().tags == listOf("harbour") }
    }

    /** Select all chooses every note here (not just those drawn); Duplicate copies them; Trash and its Undo. */
    @Test fun selectAllDuplicateAndTrash() {
        app.start { for (i in 1..30) data.notes.createNote(title = "Ledger page $i", body = "Entry $i.", now = i * 1000L) }
        app.settle("the notes") { app.shows("Ledger page 30") }
        app.longPressText("Ledger page 30")
        app.settle("choosing") { app.shows("1 selected") }
        app.tapText("Select all")
        app.settle("all thirty") { app.shows("30 selected") }
        app.tapDesc("Leave selection")
        choose("Ledger page 30", "Ledger page 29")
        app.tapDesc("More for the selected notes")
        app.choose("Duplicate")
        app.settle("two copies") { app.db { app.data.notes.activeNotes.first() }.size == 32 && app.shows("Made a copy of 2 notes") }

        choose("Ledger page 30", "Ledger page 29")
        app.tap(hasText("Trash"))
        app.settle("trashed, with Undo") { app.db { app.data.notes.trashedNotes.first() }.size == 2 && app.shows("Moved 2 notes to trash") }
        app.tapText("Undo")
        app.settle("back") { app.db { app.data.notes.trashedNotes.first() }.isEmpty() }
    }

    /** Export as Markdown…: a zip through the share sheet, each note a .md in its folder, pictures in attachments/, locked notes left out. */
    @Test fun exportAsMarkdownZip() {
        app.start {
            val f = data.notes.createFolder("Garden", null)
            data.attachments.put("pic1", "north bed.png", "image/png", 1_766_000_000_000, byteArrayOf(1, 2, 3))
            data.notes.createNote(folderId = f, title = "North bed", body = "Beans.\n\n![](att:pic1)\n\nSee [[Seeds]].")
            data.notes.createNote(title = "Seeds", body = "Runner beans.")
            val secret = data.notes.createNote(title = "Diary", body = "Private words.")
            data.locks.setUp("tide".toCharArray())
            data.locks.lock(secret, hideTitle = false)
            data.locks.freshRecoveryKey.value = null
        }
        app.settle("the folder") { app.shows("Garden") }
        app.tapText("Garden")
        app.settle("in Garden") { app.shows("North bed") }
        app.longPressText("North bed")
        app.settle("one") { app.shows("1 selected") }
        app.tapDesc("More for the selected notes")
        app.choose("Export as Markdown…")
        app.settle("exported") { app.shows("Exported 1 note as Markdown") }
        val shared = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, shared.action)
        val send = shared.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals("application/zip", send.type)
        val zipFile = java.io.File(compose.activity.cacheDir, "exports/Rhylotic note.zip")
        ZipFile(zipFile).use { z ->
            val names = z.entries().toList().map { it.name }.toSet()
            assertEquals(setOf("Garden/North bed.md", "attachments/north bed.png"), names)
            val md = z.getInputStream(z.getEntry("Garden/North bed.md")).readBytes().decodeToString()
            assertTrue(md, md.contains("![](../attachments/north%20bed.png)") && md.contains("[[Seeds]]"))
        }

        // The top level: Seeds goes, the locked Diary stays out.
        app.tapDesc("Up one folder")
        app.settle("top") { app.shows("Seeds") }
        choose("Seeds", "Diary")
        app.tapDesc("More for the selected notes")
        app.choose("Export as Markdown…")
        app.settle("exported, the locked one left out") { app.shows("Exported 1 note as Markdown; 1 note locked left out") }
        ZipFile(java.io.File(compose.activity.cacheDir, "exports/Rhylotic notes.zip")).use { z ->
            assertEquals(listOf("Seeds.md"), z.entries().toList().map { it.name })
            assertFalse(z.entries().toList().any { z.getInputStream(it).readBytes().decodeToString().contains("Private") })
        }
    }

    /** Lock notes…: with the lock open it asks only about titles; the notes are sealed, and Undo takes the locks off. */
    @Test fun lockSeveralWithUndo() {
        app.start {
            data.notes.createNote(title = "Letters", body = "Dear Ada.")
            data.notes.createNote(title = "Ledger", body = "Rent paid.")
            data.locks.setUp("tide".toCharArray())
            data.locks.freshRecoveryKey.value = null
        }
        app.settle("the notes") { app.shows("Ledger") }
        choose("Letters", "Ledger")
        app.tapDesc("More for the selected notes")
        app.choose("Lock notes…")
        app.settle("the lock dialog") { app.shows("Lock 2 notes") }
        app.tapText("Lock")
        app.settle("both locked, with Undo") { notes("Letters", "Ledger").all { it.locked && it.body.isEmpty() } && app.shows("Locked 2 notes") }
        app.tapText("Undo")
        app.settle("unlocked, the words back") { notes("Letters", "Ledger").none { it.locked } && notes("Letters").single().body == "Dear Ada." }
    }
}
