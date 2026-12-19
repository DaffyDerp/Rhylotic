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

/** 5,000 notes of ~300 words, 1,000 of them books: the collection opens without reading the rest. */
@RunWith(RobolectricTestRunner::class)
class CollectionScaleTest : RepoTestBase() {
    @Test fun aCollectionInALargeNotebookOpensQuickly() = runBlocking {
        val collections = CollectionsRepository(db, repo)
        val books = repo.createFolder("Books", null)
        val sub = repo.createFolder("Lent out", books)
        val words = "garden ink letter moss window cat frost seed lamp river stone paper bread quiet north orchard ".repeat(19)
        db.withTransaction {
            repeat(5_000) { i ->
                val folder = when { i % 50 == 0 -> sub; i % 5 == 0 -> books; else -> null }
                val fm = if (folder != null) "---\nstatus: ${listOf("Reading", "Finished", "Want to read")[i % 3]}\nrating: ${i % 5 + 1}\n---\n" else ""
                repo.save(Note("n$i", "Note $i", fm + words, folder, emptyList(), false, false, i.toLong(), i.toLong()))
            }
        }
        collections.makeCollection(books, "books")
        lateinit var s: CollectionState
        val ms = measureTimeMillis { s = collections.state(books).first()!! }
        println("CollectionScaleTest: ${s.items.size} items from 5,000 notes in $ms ms")
        assertEquals(1_000, s.items.size)
        assertTrue("took $ms ms", ms < 3_000)
    }
}
