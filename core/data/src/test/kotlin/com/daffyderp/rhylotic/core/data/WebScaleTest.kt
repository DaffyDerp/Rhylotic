package com.daffyderp.rhylotic.core.data

import androidx.room.withTransaction
import com.daffyderp.rhylotic.core.model.Note
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random
import kotlin.system.measureTimeMillis

/** 5,000 notes with ~15,000 links: the Web is built from links and titles only, quickly. */
@RunWith(RobolectricTestRunner::class)
class WebScaleTest : RepoTestBase() {
    @Test fun webOfFiveThousandNotesBuildsQuicklyAndIsCapped() = runBlocking {
        val rnd = Random(7)
        db.withTransaction {
            repeat(5_000) { i ->
                // Some notes are hubs (linked often), as in real notebooks.
                val links = (0 until 3).joinToString(" ") { "[[Note ${if (rnd.nextInt(4) == 0) rnd.nextInt(40) else rnd.nextInt(5_000)}]]" }
                repo.save(Note("n$i", "Note $i", "Words and $links.", null, emptyList(), pinned = false, favorite = false, createdAt = i.toLong(), updatedAt = i.toLong()))
            }
        }
        lateinit var g: WebGraph
        val ms = measureTimeMillis { g = repo.webGraph() }
        println("WebScaleTest: Web of ${g.nodes.size} notes / ${g.edges.size} links built in $ms ms")
        assertEquals(NotesRepository.WEB_MAX_NODES, g.nodes.size)
        // The cap keeps the hubs.
        assertTrue(g.nodes.take(40).map { it.id }.containsAll((0 until 10).map { "n$it" }))
        assertTrue("built in $ms ms", ms < 5_000)
    }
}
