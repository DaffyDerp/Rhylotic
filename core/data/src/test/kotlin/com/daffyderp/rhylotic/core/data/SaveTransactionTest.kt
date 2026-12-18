package com.daffyderp.rhylotic.core.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SaveTransactionTest : RepoTestBase() {

    @Test fun failedSaveRollsBackTheSnapshotToo() = runBlocking {
        val id = repo.createNote(title = "T", body = "original", now = 0)
        repo.faultAfterSnapshot = { throw IllegalStateException("disk full") }
        val result = runCatching { repo.saveEdit(repo.getNote(id)!!.copy(body = "changed"), now = 1_000_000) }
        repo.faultAfterSnapshot = null

        assertTrue(result.isFailure)
        assertEquals("original", repo.getNote(id)!!.body)
        assertEquals("no orphan snapshot", 0, repo.versions(id).first().size)
    }

    @Test fun successfulEditWritesSnapshotAndNote() = runBlocking {
        val id = repo.createNote(title = "T", body = "original", now = 0)
        repo.saveEdit(repo.getNote(id)!!.copy(body = "changed"), now = 1_000_000)
        assertEquals("changed", repo.getNote(id)!!.body)
        assertEquals(listOf("original"), repo.versions(id).first().map { it.body })
    }
}
