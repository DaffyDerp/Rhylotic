package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.model.NoteVersion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Versions are kept at most every ten minutes, so a whole drafting session used to leave one: the
 * empty page it started from. A change made all at once (Replace all, a section moved, a version
 * put back) now keeps the text as it was just before, whenever the last version was taken; and an
 * empty page is never kept.
 */
@RunWith(RobolectricTestRunner::class)
class EditorKeepVersionTest : EditorTestBase() {

    @Test fun aNewNotesEmptyStartIsNotAVersion() = runTest(dispatcher) {
        val id = repo.createNote()
        val vm = EditorViewModel(id, isNew = true, notes = repo, appScope = appScope)
        advanceUntilIdle()
        vm.setTitle("Slack Water")
        vm.setBody("The last ferry left Garrow at ten in winter.")
        advanceUntilIdle()
        assertEquals(emptyList<String>(), repo.versions(id).first().map { it.body })
    }

    @Test fun replaceAllKeepsTheTextBeforeItEvenWithinTenMinutes() = runTest(dispatcher) {
        val id = repo.createNote(title = "Slack Water", body = "Hollis went down the ladder.")
        val vm = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope)
        advanceUntilIdle()
        // A save a moment ago took the ten-minute version (of the text as opened).
        vm.setBody("Hollis went down the ladder. Hollis said nothing.")
        advanceUntilIdle()
        assertEquals(listOf("Hollis went down the ladder."), repo.versions(id).first().map { it.body })
        // More typing, not yet saved, then Replace all.
        vm.setBody("Hollis went down the ladder. Hollis said nothing at all.")
        advanceTimeBy(100)
        vm.setBodyKeepingVersion("Pascoe went down the ladder. Pascoe said nothing at all.")
        advanceUntilIdle()
        assertEquals("Pascoe went down the ladder. Pascoe said nothing at all.", repo.getNote(id)!!.body)
        assertEquals(
            "the words just before Replace all are a version",
            listOf("Hollis went down the ladder. Hollis said nothing at all.", "Hollis went down the ladder."),
            repo.versions(id).first().map { it.body },
        )
    }

    @Test fun puttingAVersionBackKeepsTheTextItReplaced() = runTest(dispatcher) {
        val id = repo.createNote(title = "Slack Water", body = "First draft.")
        val vm = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope)
        advanceUntilIdle()
        vm.setBody("Second draft, much better.")
        advanceUntilIdle()
        val first = repo.versions(id).first().single()
        vm.restoreVersion(NoteVersion(first.id, id, first.title, first.body, first.savedAt))
        advanceUntilIdle()
        assertEquals("First draft.", repo.getNote(id)!!.body)
        assertEquals(listOf("Second draft, much better.", "First draft."), repo.versions(id).first().map { it.body })
    }
}
