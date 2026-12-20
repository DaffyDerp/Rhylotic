package com.daffyderp.rhylotic.core.data

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DailyNotesRepoTest : RepoTestBase() {
    @Test fun aDayHasOneNoteInTheDailyFolder() = runBlocking {
        val day = LocalDate.of(2026, 12, 19)
        val id = repo.dailyNote(day)
        assertEquals("the same note the second time", id, repo.dailyNote(day))
        val note = repo.getNote(id)!!
        assertEquals("2026-12-19", note.title)
        val daily = db.folders().allActive().single { it.name == "Daily" }
        assertEquals(daily.id, note.folderId)
        val next = repo.dailyNote(day.plusDays(1))
        assertNotEquals(id, next)
        assertEquals("one Daily folder", 1, db.folders().allActive().count { it.name == "Daily" })
        assertEquals(mapOf(day to id, day.plusDays(1) to next), repo.dailyNotes.first())
    }

    @Test fun anImportedJournalEntryIsUsedNotDoubled() = runBlocking {
        val existing = repo.createNote(title = "2026-12-01", body = "From Obsidian")
        repo.createNote(title = "The crossing", body = "not a day")
        assertEquals(existing, repo.dailyNote(LocalDate.of(2026, 12, 1)))
        assertEquals(mapOf(LocalDate.of(2026, 12, 1) to existing), repo.dailyNotes.first())
    }

    @Test fun trashedDaysDontCount() = runBlocking {
        val id = repo.dailyNote(LocalDate.of(2026, 12, 2))
        repo.trash(id)
        assertEquals(emptyMap<LocalDate, String>(), repo.dailyNotes.first())
        assertNotEquals("a fresh note replaces the trashed one", id, repo.dailyNote(LocalDate.of(2026, 12, 2)))
    }
}
