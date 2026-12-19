package com.daffyderp.rhylotic.core.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ActivityLogTest : RepoTestBase() {
    private suspend fun kinds() = repo.activity.recent.first().map { it.kind to it.title }

    @Test fun noteEventsAreRecordedAndEditsCoalesce() = runBlocking {
        val id = repo.createNote(title = "Seed list", body = "a", now = 1_000)
        repo.saveEdit(repo.getNote(id)!!.copy(body = "ab"), now = 2_000)
        repo.saveEdit(repo.getNote(id)!!.copy(body = "abc"), now = 3_000) // same 10 minutes: one line
        repo.saveEdit(repo.getNote(id)!!.copy(body = "abc"), now = 4_000) // no change: nothing
        repo.saveEdit(repo.getNote(id)!!.copy(title = "Seeds", body = "abcd"), now = 1_000 + ActivityLog.EDIT_WINDOW_MS + 5_000)
        repo.trash(id); repo.restore(id); repo.trash(id); repo.emptyTrash()
        assertEquals(
            listOf(ActivityKind.EMPTIED to "1 note", ActivityKind.TRASHED to "Seeds", ActivityKind.RESTORED to "Seeds", ActivityKind.TRASHED to "Seeds",
                ActivityKind.EDITED to "Seeds", ActivityKind.EDITED to "Seed list", ActivityKind.CREATED to "Seed list"),
            kinds(),
        )
        assertEquals(3_000, repo.activity.recent.first().first { it.title == "Seed list" && it.kind == ActivityKind.EDITED }.at)
    }

    @Test fun theLogIsBoundedClearableAndSurvivesRestore() = runBlocking {
        repeat(ActivityLog.KEEP + 150) { repo.activity.record(ActivityKind.CREATED, "n$it", now = it.toLong()) }
        val all = repo.activity.recent.first()
        assertEquals(ActivityLog.KEEP, all.size)
        assertEquals("n${ActivityLog.KEEP + 149}", all.first().title)
        repo.activity.clear()
        assertEquals(0, repo.activity.recent.first().size)

        val backups = BackupRepository(db, repo)
        repo.createNote(title = "Kept")
        val snap = backups.snapshot()
        backups.restore(snap)
        assertEquals(listOf(ActivityKind.RESTORED_BACKUP to "1 note", ActivityKind.CREATED to "Kept"), kinds())
    }
}
