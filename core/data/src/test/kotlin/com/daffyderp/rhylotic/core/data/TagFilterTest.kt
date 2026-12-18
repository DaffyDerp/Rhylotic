package com.daffyderp.rhylotic.core.data

import androidx.paging.testing.asSnapshot
import com.daffyderp.rhylotic.core.model.NoteSort
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TagFilterTest : RepoTestBase() {
    @Test fun tagFilterFindsExplicitAndInlineTagsInEveryFolderIgnoringCase() = runBlocking {
        val f = repo.createFolder("Deep", null)
        val a = repo.createNote(folderId = f, title = "A", body = "about #Garden", now = 1)
        val b = repo.createNote(title = "B", body = "plain", now = 2).also { repo.save(repo.getNote(it)!!.copy(tags = listOf("garden"))) }
        repo.createNote(title = "C", body = "#gardening is different", now = 3)
        val trashed = repo.createNote(title = "D", body = "#garden", now = 4).also { repo.trash(it) }

        val ids = repo.pagedNotesWithTag("GARDEN", NoteSort.TITLE).asSnapshot().map { it.id }
        assertEquals(listOf(a, b), ids)
        assert(trashed !in ids)
    }
}
