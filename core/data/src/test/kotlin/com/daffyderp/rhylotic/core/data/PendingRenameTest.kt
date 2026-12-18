package com.daffyderp.rhylotic.core.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PendingRenameTest : RepoTestBase() {

    @Test fun survivesARestartAndUpdatesLinksWhenApplied() = runBlocking {
        val id = repo.createNote(title = "Cats", body = "x")
        val other = repo.createNote(title = "Other", body = "see [[Cats]]")
        repo.save(repo.getNote(id)!!.copy(title = "Felines"))
        repo.recordPendingRename(id, "Cats", "Felines")

        // "Process death": a fresh repository over the same database.
        val afterRestart = NotesRepository(db)
        val pending = afterRestart.pendingRenames()
        assertEquals(listOf(PendingRename(id, "Cats", "Felines", 1)), pending)
        assertEquals(1, afterRestart.applyPendingRename(pending.single()))
        assertEquals("see [[Felines]]", afterRestart.getNote(other)!!.body)
        assertEquals(emptyList<PendingRename>(), afterRestart.pendingRenames())
    }

    @Test fun keepsTheOriginalOldTitleAcrossSeveralRenames() = runBlocking {
        val id = repo.createNote(title = "A", body = "")
        repo.createNote(title = "L", body = "[[A]]")
        repo.save(repo.getNote(id)!!.copy(title = "C"))
        repo.recordPendingRename(id, "A", "B")
        repo.recordPendingRename(id, "B", "C")
        assertEquals("A", repo.pendingRenames().single().oldTitle)
        assertEquals("C", repo.pendingRenames().single().newTitle)
    }

    @Test fun renamingBackOrLosingTheLinksClearsIt() = runBlocking {
        val id = repo.createNote(title = "A", body = "")
        val linker = repo.createNote(title = "L", body = "[[A]]")
        repo.recordPendingRename(id, "A", "B")
        repo.recordPendingRename(id, "B", "a") // back to the old name (any case)
        assertEquals(emptyList<PendingRename>(), repo.pendingRenames())

        repo.recordPendingRename(id, "A", "B")
        repo.deleteForever(linker) // nothing links to "A" any more
        assertEquals(emptyList<PendingRename>(), repo.pendingRenames())
    }
}
