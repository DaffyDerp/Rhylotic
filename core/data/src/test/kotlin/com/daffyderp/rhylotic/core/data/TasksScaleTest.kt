package com.daffyderp.rhylotic.core.data

import androidx.room.withTransaction
import com.daffyderp.rhylotic.core.model.Note
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.system.measureTimeMillis

/** 5,000 notes of ~300 words; 500 hold 4 tasks each. The Tasks screen reads only those 500. */
@RunWith(RobolectricTestRunner::class)
class TasksScaleTest : RepoTestBase() {
    @Test fun tasksOfALargeNotebookLoadQuickly() = runBlocking {
        val tasks = TasksRepository(db, repo)
        val words = "garden ink letter moss window cat frost seed lamp river stone paper bread quiet north orchard ".repeat(19)
        db.withTransaction {
            repeat(5_000) { i ->
                val body = if (i % 10 == 0) words + (0 until 4).joinToString("\n", prefix = "\n") { k -> "- [ ] Task $i.$k [due:: 2026-12-${10 + k}] [id:: t${i}x$k]" } else words
                repo.save(Note("n$i", "Note $i", body, null, emptyList(), false, false, i.toLong(), i.toLong()))
            }
        }
        lateinit var all: List<com.daffyderp.rhylotic.core.model.TaskItem>
        val ms = measureTimeMillis { all = tasks.tasks.first() }
        println("TasksScaleTest: ${all.size} tasks from 5,000 notes in $ms ms")
        assertEquals(2_000, all.size)
        assertTrue("took $ms ms", ms < 3_000)
        val tick = measureTimeMillis { tasks.toggle(all.first()) }
        println("TasksScaleTest: ticking one task took $tick ms")
        assertTrue("tick took $tick ms", tick < 2_000)
    }
}
