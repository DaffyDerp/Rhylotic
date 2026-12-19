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
}
