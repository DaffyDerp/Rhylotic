package com.daffyderp.rhylotic.core.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RenameTest : RepoTestBase() {

    @Test fun renameRewritesAllLinkingNotesAndTheLinkIndex() = runBlocking {
        val target = repo.createNote(title = "Old Title", body = "self [[Old Title]]")
        val a = repo.createNote(title = "A", body = "go to [[Old Title]] now")
        val b = repo.createNote(title = "B", body = "[[old title|alias]] and [[Old Title#Heading]]")
        val c = repo.createNote(title = "C", body = "[[Old Titles]] is different")
        assertEquals(setOf(a, b), repo.notesLinkingTo("Old Title", excludeId = target).toSet())

        val changed = repo.renameNote(repo.getNote(target)!!.copy(title = "New Title"), "Old Title")

        assertEquals(2, changed)
        assertEquals("self [[New Title]]", repo.getNote(target)!!.body)
        assertEquals("go to [[New Title]] now", repo.getNote(a)!!.body)
        assertEquals("[[New Title|alias]] and [[New Title#Heading]]", repo.getNote(b)!!.body)
        assertEquals("[[Old Titles]] is different", repo.getNote(c)!!.body)
        assertEquals(emptyList<String>(), repo.notesLinkingTo("Old Title"))
        assertEquals(setOf("A", "B", "New Title"), repo.backlinks("New Title").first().map { it.title }.toSet())
    }
}
