package com.daffyderp.rhylotic.feature.notes

import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EditorDiscardTest : EditorTestBase() {

    @Test fun newNoteNeverWrittenInIsDiscarded() = runTest(dispatcher) {
        val id = repo.createNote()
        val vm = EditorViewModel(id, isNew = true, notes = repo, appScope = appScope)
        advanceUntilIdle()
        vm.finalSave()
        advanceUntilIdle()
        assertNull(repo.getNote(id))
    }

    @Test fun newNoteTypedThenClearedGoesToTrashWithItsText() = runTest(dispatcher) {
        val id = repo.createNote()
        val vm = EditorViewModel(id, isNew = true, notes = repo, appScope = appScope)
        advanceUntilIdle()
        vm.setBody("hello there")
        advanceUntilIdle() // autosave
        vm.setBody("")
        advanceUntilIdle()
        vm.finalSave()
        advanceUntilIdle()
        val note = assertNotNull(repo.getNote(id))
        assertNotNull("emptied note must be trashed", note.trashedAt)
        assertEquals("last real text is kept", "hello there", note.body)
    }

    @Test fun existingNoteEmptiedGoesToTrashNeverDeleted() = runTest(dispatcher) {
        val id = repo.createNote(title = "Shopping", body = "eggs")
        val vm = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope)
        advanceUntilIdle()
        vm.setTitle("")
        vm.setBody("")
        advanceUntilIdle()
        vm.finalSave()
        advanceUntilIdle()
        val note = assertNotNull(repo.getNote(id))
        assertNotNull(note.trashedAt)
        assertEquals("Shopping", note.title)
        assertEquals("eggs", note.body)
    }

    @Test fun existingBlankNoteIsTrashedNotDeleted() = runTest(dispatcher) {
        val id = repo.createNote()
        val vm = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope)
        advanceUntilIdle()
        vm.finalSave()
        advanceUntilIdle()
        assertNotNull(assertNotNull(repo.getNote(id)).trashedAt)
    }

    private fun <T> assertNotNull(value: T?): T { assertNotNull(null, value); return value!! }
}
