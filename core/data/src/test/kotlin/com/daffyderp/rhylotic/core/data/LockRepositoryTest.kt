package com.daffyderp.rhylotic.core.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LockRepositoryTest : RepoTestBase() {
    @get:Rule val tmp = TemporaryFolder()
    private val locks by lazy { LockRepository(db, repo, VaultStore(tmp.newFile("vault.json").also { it.delete() }), iterations = 1_000) }

    @Test fun onlyNotesWithoutALockMayKeepAnUndoHistory() = runBlocking {
        val open = repo.createNote(title = "Open", body = "plain")
        val trashed = repo.createNote(title = "Gone", body = "can come back")
        repo.trash(trashed)
        val secret = repo.createNote(title = "Secret", body = "sapphire")
        locks.setUp("moss".toCharArray())
        assertTrue(locks.lock(secret, hideTitle = false))
        assertEquals(setOf(open, trashed), repo.unlockedIds().toSet())
    }

    @Test fun lockedTextIsNowhereButThePayload() = runBlocking {
        val id = repo.createNote(title = "Diary", body = "The paring knife is #private and see [[Seed list]], sapphire")
        repo.saveEdit(repo.getNote(id)!!.copy(body = "sapphire, older version kept in history"), now = 10_000_000)
        CommentsRepository(db).add(id, "sapphire", 0, "Is this the ring?")
        assertFalse(locks.lock(id, hideTitle = true)) // vault not open
        locks.setUp("moss".toCharArray())
        assertTrue(locks.lock(id, hideTitle = true))

        val n = repo.getNote(id)!!
        assertEquals("", n.body)
        assertEquals(LockRepository.HIDDEN_TITLE, n.title)
        assertTrue(n.locked)
        assertEquals(emptyList<String>(), repo.rankedSearchIds("sapphire"))
        assertEquals(emptyList<String>(), repo.rankedSearchIds("Diary"))
        assertEquals(0, repo.versions(id).first().size)
        // A comment quotes the words it is about, so it goes with the lock.
        assertEquals(0, CommentsRepository(db).observe(id).first().size)
        assertEquals(LOCKED_PREVIEW, db.notes().get(id)!!.note.preview)
        assertTrue(repo.tagCounts.first().none { it.tag == "private" })
        assertEquals(emptyList<String>(), repo.backlinks("Seed list").first().map { it.id })
        assertEquals("sapphire, older version kept in history", locks.read(id)!!.body)
        // A duplicate stays locked: same sealed text, still nothing searchable.
        val copy = repo.duplicate(id)!!
        assertTrue(repo.getNote(copy)!!.locked)
        assertEquals("", repo.getNote(copy)!!.body)
        assertEquals("sapphire, older version kept in history", locks.read(copy)!!.body)
    }

    @Test fun closingNeedsThePasswordAgainAndEditsStaySealed() = runBlocking {
        val id = repo.createNote(title = "Codes", body = "garage 1234")
        locks.setUp("moss".toCharArray())
        locks.lock(id, hideTitle = false)
        assertEquals("Codes", repo.getNote(id)!!.title)
        locks.close()
        assertNull(locks.read(id))
        assertFalse(locks.open("wrong".toCharArray()))
        assertTrue(locks.open("moss".toCharArray()))
        assertTrue(locks.save(id, "Codes", "garage 5678"))
        assertEquals("garage 5678", locks.read(id)!!.body)
        assertEquals("", repo.getNote(id)!!.body)
        assertTrue(locks.changePassword("fern".toCharArray()))
        locks.close()
        assertFalse(locks.open("moss".toCharArray()))
        assertTrue(locks.open("fern".toCharArray()))
        assertTrue(locks.unlock(id))
        val back = repo.getNote(id)!!
        assertEquals("garage 5678", back.body)
        assertFalse(back.locked)
        assertEquals(listOf(id), repo.rankedSearchIds("garage"))
    }

    @Test fun forgottenPasswordIsResetWithTheRecoveryKey() = runBlocking {
        val id = repo.createNote(title = "Garnet", body = "under the floorboard")
        val recovery = locks.setUp("first".toCharArray())
        assertEquals(recovery, locks.freshRecoveryKey.value)
        assertTrue(locks.hasRecoveryKey)
        locks.lock(id, hideTitle = false); locks.close()
        assertFalse(locks.resetWithRecoveryKey("0000-0000", "second".toCharArray()))
        assertTrue(locks.resetWithRecoveryKey(recovery, "second".toCharArray()))
        locks.close()
        assertFalse(locks.open("first".toCharArray()))
        assertTrue(locks.open("second".toCharArray()))
        assertEquals("under the floorboard", locks.read(id)!!.body)
        // A new recovery key retires the old one.
        val next = locks.newRecoveryKey()!!
        assertFalse(locks.resetWithRecoveryKey(recovery, "third".toCharArray()))
        assertTrue(locks.resetWithRecoveryKey(next, "third".toCharArray()))
        // Checking the password for the app lock doesn't open locked notes.
        locks.close()
        assertTrue(locks.checkPassword("third".toCharArray()))
        assertFalse(locks.isOpen)
    }
}

@RunWith(RobolectricTestRunner::class)
class LockedBackupTest : RepoTestBase() {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun lockedNotesSurviveABackupAndOpenOnANewPhone() = runBlocking {
        val store = VaultStore(java.io.File(tmp.root, "vault.json"))
        val locks = LockRepository(db, repo, store, iterations = 1_000)
        val id = repo.createNote(title = "Codes", body = "garage 1234")
        repo.createNote(title = "Open note", body = "plain")
        locks.setUp("moss".toCharArray()); locks.lock(id, hideTitle = true)

        val backups = BackupRepository(db, repo, null, store)
        val zip = com.daffyderp.rhylotic.core.data.backup.BackupArchive.write(backups.snapshot())
        val text = String(zip, Charsets.ISO_8859_1)
        assertFalse("the zip never holds the locked text", text.contains("garage 1234"))

        // A new phone: empty database, no vault.
        val freshDb = com.daffyderp.rhylotic.core.database.RhyloticDatabase.inMemory(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        try {
            val freshRepo = NotesRepository(freshDb)
            val freshStore = VaultStore(java.io.File(tmp.root, "new/vault.json"))
            BackupRepository(freshDb, freshRepo, null, freshStore).restore(com.daffyderp.rhylotic.core.data.backup.BackupArchive.read(zip))
            val freshLocks = LockRepository(freshDb, freshRepo, freshStore, iterations = 1_000)
            assertTrue(freshLocks.isSetUp)
            assertTrue(freshLocks.open("moss".toCharArray()))
            assertEquals("garage 1234", freshLocks.read(id)!!.body)
        } finally { freshDb.close() }
    }
}
