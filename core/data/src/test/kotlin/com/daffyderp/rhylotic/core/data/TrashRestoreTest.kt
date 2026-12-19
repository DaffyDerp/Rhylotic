package com.daffyderp.rhylotic.core.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TrashRestoreTest : RepoTestBase() {
    @Test fun restoreAllPutsEveryNoteBack() = runBlocking {
        val ids = (1..3).map { repo.createNote(title = "Note $it", body = "text $it") }
        ids.forEach { repo.trash(it) }
        assertEquals(3, repo.trashedNotes.first().size)
        assertEquals(3, repo.restoreAll())
        assertEquals(0, repo.trashedNotes.first().size)
        assertEquals(3, repo.activeNotes.first().size)
        assertEquals(0, repo.restoreAll())
    }
}
