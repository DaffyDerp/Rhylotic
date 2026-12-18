package com.daffyderp.rhylotic.feature.notes

import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EditorRenameTest : EditorTestBase() {

    @Test fun renamingAsksWithCountAndRewritesOnConfirm() = runTest(dispatcher) {
        val id = repo.createNote(title = "Cats", body = "about cats")
        val other1 = repo.createNote(title = "X", body = "see [[Cats]]")
        repo.createNote(title = "Y", body = "and [[Cats|kitties]]")
        val vm = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope)
        advanceUntilIdle()
        vm.setTitle("Felines")
        advanceUntilIdle()

        val prompt = vm.renamePrompt()!!
        assertEquals(RenamePrompt("Cats", "Felines", 2), prompt)
        assertEquals(2, vm.applyRename(prompt))
        assertEquals("see [[Felines]]", repo.getNote(other1)!!.body)
        assertNull("no second prompt after renaming", vm.renamePrompt())
    }

    @Test fun noPromptForCaseOnlyChangeOrWhenNothingLinks() = runTest(dispatcher) {
        val id = repo.createNote(title = "Cats", body = "x")
        repo.createNote(title = "X", body = "see [[Cats]]")
        val vm = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope)
        advanceUntilIdle()
        vm.setTitle("cats")
        assertNull(vm.renamePrompt())

        val lonely = repo.createNote(title = "Lonely", body = "x")
        val vm2 = EditorViewModel(lonely, isNew = false, notes = repo, appScope = appScope)
        advanceUntilIdle()
        vm2.setTitle("Alone")
        assertNull(vm2.renamePrompt())
    }
}
