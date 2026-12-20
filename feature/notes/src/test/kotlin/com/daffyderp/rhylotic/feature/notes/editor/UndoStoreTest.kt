package com.daffyderp.rhylotic.feature.notes.editor

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class UndoStoreTest {
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Test fun historySurvivesASecondSession() {
        val store = UndoStore(context)
        val h = UndoHistory()
        h.record(0, "", "Hello", 0, 5, 1)
        h.record(5, "", " world", 5, 11, 99_999)
        store.save("n1", h, "Hello world")
        val back = UndoStore(context).load("n1", "Hello world")
        assertEquals(2, back.size)
        assertEquals("Hello", back.undo("Hello world")!!.first)
    }

    @Test fun anEditedNoteDoesNotReuseOldHistory() {
        val store = UndoStore(context)
        val h = UndoHistory(); h.record(0, "", "abc", 0, 3, 1)
        store.save("n2", h, "abc")
        assertFalse(store.load("n2", "abc changed on another device").canUndo)
    }

    @Test fun filesAreNamedByHashAndCanBeDeleted() {
        val store = UndoStore(context)
        val h = UndoHistory(); h.record(0, "", "secret title", 0, 3, 1)
        store.save("note-with-a-telling-id", h, "secret title")
        val files = File(context.filesDir, "undo").listFiles().orEmpty()
        assertTrue(files.none { "note-with" in it.name })
        store.delete("note-with-a-telling-id")
        assertFalse(store.load("note-with-a-telling-id", "secret title").canUndo)
    }

    @Test fun emptyHistoryLeavesNoFile() {
        val store = UndoStore(context)
        store.save("n3", UndoHistory(), "x")
        store.keepOnly(emptyList())
        assertTrue(File(context.filesDir, "undo").listFiles().orEmpty().isEmpty())
    }

    private fun history(text: String) = UndoHistory().apply { record(0, "", text, 0, text.length, 1) }

    @Test fun aLockedNotesHistoryIsDeletedAndLaterSavesAreRefused() {
        val store = UndoStore(context)
        store.save("locked-1", history("sapphire"), "sapphire")
        assertTrue(store.load("locked-1", "sapphire").canUndo)
        store.refuse("locked-1")
        assertFalse("deleted on lock", store.load("locked-1", "sapphire").canUndo)
        // The editor's save on leaving was queued off the main thread before the lock: it lands after.
        val late = Thread { UndoStore(context).save("locked-1", history("sapphire"), "sapphire") }
        late.start(); late.join()
        assertFalse("a save queued before the lock writes nothing", store.load("locked-1", "sapphire").canUndo)
        assertTrue(File(context.filesDir, "undo").listFiles().orEmpty().none { it.readText().contains("sapphire") })
        // Unlocked again: its history may be kept.
        store.allow("locked-1")
        store.save("locked-1", history("sapphire"), "sapphire")
        assertTrue(store.load("locked-1", "sapphire").canUndo)
        store.delete("locked-1")
    }

    @Test fun theStartupSweepKeepsOnlyUnlockedNotes() {
        val store = UndoStore(context)
        store.save("keep", history("kept"), "kept")
        store.save("was-locked-by-an-older-build", history("sapphire"), "sapphire")
        File(context.filesDir, "undo/half-written.json.tmp").writeText("sapphire")
        store.keepOnly(listOf("keep"))
        assertTrue(store.load("keep", "kept").canUndo)
        assertEquals(1, File(context.filesDir, "undo").listFiles().orEmpty().size)
        store.delete("keep")
    }
}
