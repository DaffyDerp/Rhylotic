package com.daffyderp.rhylotic.core.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UnlinkedMentionsTest : RepoTestBase() {
    @Test fun findsPlainMentionsAndLinksOne() = runBlocking {
        val ada = repo.createNote(title = "Ada", body = "Keeper of the ferry eggs.")
        val storm = repo.createNote(title = "The storm", body = "Ada closed the shutters. Later ada slept.")
        repo.createNote(title = "Letters", body = "Already linked: [[Ada]].")
        repo.createNote(title = "Adams", body = "Adam is someone else.")
        val found = repo.unlinkedMentions("Ada", excludeId = ada)
        assertEquals(listOf(storm), found.map { it.noteId })
        assertEquals(2, found.single().ranges.size)
        assertEquals("Ada closed the shutters.", found.single().contexts[0])

        assertTrue(repo.linkMention(storm, found.single().ranges[1], "Ada"))
        assertEquals("Ada closed the shutters. Later [[Ada|ada]] slept.", repo.getNote(storm)!!.body)
        assertEquals(1, repo.unlinkedMentions("Ada", excludeId = ada).single().ranges.size)
        // A stale range (the text moved) links nothing.
        assertFalse(repo.linkMention(storm, 40..42, "Ada"))
    }
}
