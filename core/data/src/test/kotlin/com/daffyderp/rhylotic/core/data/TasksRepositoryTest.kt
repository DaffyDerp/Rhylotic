package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.model.TaskBucket
import com.daffyderp.rhylotic.core.model.TaskLine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class TasksRepositoryTest : RepoTestBase() {
    private val tasks by lazy { TasksRepository(db, repo) }
    private val today = LocalDate.of(2026, 12, 18)

    @Test fun tasksComeFromNotesAndChangesWriteBack() = runBlocking {
        val bills = repo.createNote(title = "Bills", body = "- [ ] Pay rent [due:: 2026-12-01] [repeat:: every month]\n- [ ] Plain line")
        repo.createNote(title = "Garden", body = "No tasks here, just text with :: in it")
        val rent = tasks.tasks.first().single()
        assertEquals("Bills", rent.noteTitle)
        assertTrue(tasks.toggle(rent, today))
        val body = repo.getNote(bills)!!.body
        assertTrue(body, body.startsWith("- [ ] Pay rent [due:: 2027-01-01] [repeat:: every month] [id:: "))
        assertTrue(body.contains("- [x] Pay rent [due:: 2026-12-01] [repeat:: every month] [done:: 2026-12-18] [next:: "))
        assertEquals(2, tasks.tasks.first().size)
        // The new copy can be found by id even after the lines move.
        val open = tasks.tasks.first().first { !it.done }
        repo.saveEdit(repo.getNote(bills)!!.let { it.copy(body = "Header line\n" + it.body) })
        assertTrue(tasks.update(open, mapOf("priority" to "high")))
        assertTrue(repo.getNote(bills)!!.body.contains("[priority:: high]"))
    }

    @Test fun inboxAddRescheduleAndPlanMyDay() = runBlocking {
        val a = tasks.add("Sharpen the paring knife", TaskLine.When(LocalDate.of(2026, 12, 10), null))!!
        tasks.add("Call the supplier", null)
        assertEquals(TasksRepository.INBOX_TITLE, repo.getNote(TasksRepository.INBOX_ID)!!.title)
        assertEquals(2, tasks.tasks.first().size)
        assertEquals(TaskBucket.OVERDUE, a.bucket(today))
        assertEquals(1, tasks.moveOverdueToToday(today))
        val moved = tasks.tasks.first().first { it.id == a.id }
        assertEquals(TaskBucket.TODAY, moved.bucket(today))
        assertEquals(1, moved.postponed)
        assertTrue(tasks.update(moved, emptyMap(), text = "Sharpen both knives"))
        assertEquals("Sharpen both knives", tasks.tasks.first().first { it.id == a.id }.text)
    }
}
