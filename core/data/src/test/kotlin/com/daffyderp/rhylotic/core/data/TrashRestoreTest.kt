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

    @Test fun aTagGoesOnSeveralNotesOnce() = runBlocking {
        val a = repo.createNote(title = "A", body = "text")
        val b = repo.createNote(title = "B", body = "has #autumn inline")
        val c = repo.createNote(title = "C", body = "text")
        assertEquals(2, repo.addTag(listOf(a, b, c), "#Autumn"))
        assertEquals(listOf("Autumn"), repo.getNote(a)!!.tags)
        assertEquals(emptyList<String>(), repo.getNote(b)!!.tags) // already tagged inline
        assertEquals(3, repo.tagCounts.first().first { it.tag.equals("autumn", true) }.count)
        assertEquals(0, repo.addTag(listOf(a), "  "))
    }

    @Test fun renamingATagChangesItEverywhereAndMerges() = runBlocking {
        val a = repo.createNote(title = "A", body = "about #garden and #garden/herbs")
        val b = repo.createNote(title = "B", body = "plain")
        repo.addTag(listOf(b), "garden")
        val c = repo.createNote(title = "C", body = "already #allotment and #garden")
        assertEquals(3, repo.tagUseCount("garden"))
        assertEquals(NotesRepository.TagRename(3, 0), repo.renameTag("#garden", "allotment"))
        assertEquals("about #allotment and #allotment/herbs", repo.getNote(a)!!.body)
        assertEquals(listOf("allotment"), repo.getNote(b)!!.tags)
        assertEquals("already #allotment and #allotment", repo.getNote(c)!!.body)
        val counts = repo.tagCounts.first().associate { it.tag.lowercase() to it.count }
        assertEquals(null, counts["garden"]); assertEquals(3, counts["allotment"])
        assertEquals(NotesRepository.TagRename(0, 0), repo.renameTag("allotment", "allotment"))
    }
}
