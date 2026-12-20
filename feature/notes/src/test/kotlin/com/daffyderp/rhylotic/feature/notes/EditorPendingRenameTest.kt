package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.data.PendingRename
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EditorPendingRenameTest : EditorTestBase() {

    @Test fun renameSavedOnStopIsStillPendingAfterTheEditorIsGone() = runTest(dispatcher) {
        val id = repo.createNote(title = "Cats", body = "x")
        repo.createNote(title = "Other", body = "see [[Cats]]")
        val vm = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope)
        advanceUntilIdle()
        vm.setTitle("Felines")
        vm.saveNow() // ON_STOP, then the process dies: Back is never pressed
        runCurrent(); advanceUntilIdle()
        assertEquals(listOf(PendingRename(id, "Cats", "Felines", 1)), repo.pendingRenames())
    }

    @Test fun updatingOrKeepingLinksClearsThePendingRename() = runTest(dispatcher) {
        val id = repo.createNote(title = "Cats", body = "x")
        repo.createNote(title = "Other", body = "see [[Cats]]")
        val vm = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope)
        advanceUntilIdle()
        vm.setTitle("Felines"); advanceUntilIdle()
        vm.applyRename(vm.renamePrompt()!!)
        assertEquals(emptyList<PendingRename>(), repo.pendingRenames())

        vm.setTitle("Big cats"); advanceUntilIdle()
        assertEquals(1, repo.pendingRenames().size)
        // Leaving the note (any way) points the links at the new title and clears it.
        assertEquals(1, vm.linksFollowTitle()); advanceUntilIdle()
        assertEquals(emptyList<PendingRename>(), repo.pendingRenames())
        assertEquals("see [[Big cats]]", repo.getNote(repo.idForTitle("Other")!!)!!.body)
    }
}
