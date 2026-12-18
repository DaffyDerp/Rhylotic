package com.daffyderp.rhylotic.feature.notes

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EditorSaveTest : EditorTestBase() {

    @Test fun finalSaveCompletesAfterViewModelScopeIsCancelled() = runTest(dispatcher) {
        val id = repo.createNote(title = "Draft", body = "first")
        val vm = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope)
        advanceUntilIdle()
        vm.setBody("first and the rest")
        vm.flush()                  // leaving the editor…
        vm.viewModelScope.cancel()  // …and the ViewModel is cleared straight away
        advanceUntilIdle()
        assertEquals("first and the rest", repo.getNote(id)!!.body)
    }

    @Test fun stopSavesImmediatelyWithoutWaitingForTheDebounce() = runTest(dispatcher) {
        val id = repo.createNote(title = "Draft", body = "a")
        val vm = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope)
        advanceUntilIdle()
        vm.setBody("typed just before switching apps")
        advanceTimeBy(50)           // far less than the 600 ms autosave delay
        vm.saveNow()                // Lifecycle ON_STOP
        runCurrent()
        assertEquals("typed just before switching apps", repo.getNote(id)!!.body)
    }
}
