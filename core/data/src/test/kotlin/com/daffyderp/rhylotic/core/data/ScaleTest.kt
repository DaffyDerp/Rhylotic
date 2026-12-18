package com.daffyderp.rhylotic.core.data

import androidx.paging.PagingSource
import androidx.paging.testing.asSnapshot
import androidx.room.withTransaction
import com.daffyderp.rhylotic.core.model.Note
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random
import kotlin.system.measureTimeMillis

/** 5,000 generated notes: paging stays light, search stays ranked and quick. */
@RunWith(RobolectricTestRunner::class)
class ScaleTest : RepoTestBase() {
    private val words = "garden ink letter moss window cat frost seed lamp river stone paper bread quiet north orchard".split(' ')

    @Before fun seed() = runBlocking {
        val rnd = Random(42)
        val ms = measureTimeMillis {
            db.withTransaction {
                repeat(5_000) { i ->
                    val body = buildString {
                        repeat(300) { append(words[rnd.nextInt(words.size)]).append(if (it % 12 == 11) ".\n" else " ") }
                    }
                    repo.save(
                        Note("n$i", "Note $i ${words[i % words.size]}", body, null, emptyList(), pinned = false, favorite = false,
                            createdAt = i.toLong(), updatedAt = i.toLong()),
                    )
                }
            }
        }
        println("ScaleTest: seeded 5,000 notes (~300 words each) in $ms ms")
    }

    @Test fun firstPageOfTheListLoadsOnlyAPage() = runBlocking {
        val source = db.notes().pageByUpdated(null)
        var page: PagingSource.LoadResult.Page<Int, *>? = null
        val ms = measureTimeMillis {
            page = source.load(PagingSource.LoadParams.Refresh(null, NotesRepository.PAGE_SIZE, false)) as PagingSource.LoadResult.Page<Int, *>
        }
        println("ScaleTest: first list page in $ms ms")
        assertEquals(NotesRepository.PAGE_SIZE, page!!.data.size)
        assertTrue("first page should be fast, took $ms ms", ms < 2_000)
    }

    @Test fun searchRanksTitleMatchesFirstThenRecency() = runBlocking {
        // One body-only mention, newest of all.
        repo.save(Note("body", "Shopping", "remember the zephyrine thing", null, emptyList(), false, false, 10_000, 10_000))
        // Title matches, older; the newer of the two must come first.
        repo.save(Note("t-old", "Zephyrine plans", "nothing else", null, emptyList(), false, false, 9_000, 9_000))
        repo.save(Note("t-new", "Zephyrine plans", "nothing else", null, emptyList(), false, false, 9_500, 9_500))

        var ids: List<String> = emptyList()
        val ms = measureTimeMillis { ids = repo.rankedSearchIds("zephyrine") }
        println("ScaleTest: ranked search over 5,003 notes in $ms ms")
        assertEquals(listOf("t-new", "t-old", "body"), ids)
    }

    @Test fun pagedSearchDeliversRankedSummariesWithPreviews() = runBlocking {
        repo.save(Note("x1", "Quillwort", "a fern of wet places", null, emptyList(), false, false, 1, 1))
        repo.save(Note("x2", "Pond notes", "found quillwort at the edge", null, emptyList(), false, false, 2, 2))
        val items = repo.pagedSearch("quillwort")!!.asSnapshot()
        assertEquals(listOf("x1", "x2"), items.map { it.id })
        assertEquals("a fern of wet places", items.first().preview)
    }

    @Test fun commonWordSearchStaysQuickAtScale() = runBlocking {
        var ids: List<String> = emptyList()
        val ms = measureTimeMillis { ids = repo.rankedSearchIds("garden") }
        println("ScaleTest: 'garden' matched ${ids.size} notes, ranked in $ms ms")
        assertTrue(ids.size > 4_000)
        // Notes with "garden" in the title (every 16th) rank above body-only matches.
        val titled = (0 until 5_000).filter { it % words.size == 0 }.map { "n$it" }.toSet()
        assertTrue("title matches first", ids.take(titled.size).all { it in titled })
        assertTrue("ranking 5,000 matches should be quick, took $ms ms", ms < 1_000)
    }
}
