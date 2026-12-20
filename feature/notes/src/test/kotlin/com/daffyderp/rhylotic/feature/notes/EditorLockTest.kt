package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.data.LockRepository
import com.daffyderp.rhylotic.core.data.VaultStore
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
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
class EditorLockTest : EditorTestBase() {
    @get:Rule val tmp = TemporaryFolder()
    private val locks by lazy { LockRepository(db, repo, VaultStore(java.io.File(tmp.root, "vault.json")), iterations = 1_000, io = dispatcher) }

    @Test fun lockEditCloseAndUnlockAgain() = runTest(dispatcher) {
        val id = repo.createNote(title = "Codes", body = "garage 1234")
        val vm = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope, locks = locks)
        advanceUntilIdle()
        var result: String? = "pending"
        vm.lock(hideTitle = false, password = "abc".toCharArray()) { result = it }
        advanceUntilIdle()
        assertEquals("Choose a password of at least 4 characters.", result)
        vm.lock(hideTitle = false, password = "moss".toCharArray()) { result = it }
        advanceUntilIdle()
        assertNull(result)
        assertTrue(vm.state.value.isLocked)
        assertEquals("", repo.getNote(id)!!.body)

        // Editing a locked note saves sealed, never as plain text.
        vm.setBody("garage 5678")
        vm.saveNow(); advanceUntilIdle()
        assertEquals("", repo.getNote(id)!!.body)
        assertEquals("garage 5678", locks.read(id)!!.body)
        assertEquals(0, db.notes().latestVersion(id)?.let { 1 } ?: 0)

        // Re-opened after the vault closed: the unlock screen, not the text.
        locks.close()
        val again = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope, locks = locks)
        advanceUntilIdle()
        assertTrue(again.state.value.lockedClosed)
        assertEquals("", again.state.value.body)
        again.unlockWith("nope".toCharArray()); advanceUntilIdle()
        assertEquals("That isn't the lock password.", again.state.value.lockError)
        again.unlockWith("moss".toCharArray()); advanceUntilIdle()
        assertFalse(again.state.value.lockedClosed)
        assertEquals("garage 5678", again.state.value.body)

        again.removeLock(); advanceUntilIdle()
        assertEquals("garage 5678", repo.getNote(id)!!.body)
        assertFalse(repo.getNote(id)!!.locked)
    }

    @Test fun aClosedLockedNoteNeverSavesOrTrashes() = runTest(dispatcher) {
        val id = repo.createNote(title = "Diary", body = "secret")
        locks.setUp("moss".toCharArray()); locks.lock(id, hideTitle = true); locks.close()
        val vm = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope, locks = locks)
        advanceUntilIdle()
        vm.flush(); advanceUntilIdle()
        val n = repo.getNote(id)!!
        assertTrue(n.locked)
        assertNull(n.trashedAt)
    }
}
