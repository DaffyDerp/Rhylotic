package com.daffyderp.rhylotic.core.data

import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Locking a note must leave its words nowhere readable on disk: not in freed database pages, the
 * full-text index's old segments, or the write-ahead log. The database file and its -wal/-shm are
 * read raw after the lock and searched for the note's words.
 */
@RunWith(RobolectricTestRunner::class)
class LockedTextOnDiskTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun aLockedNotesWordsAreNotLeftInTheDatabaseFiles() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.deleteDatabase("rhylotic.db")
        val db = RhyloticDatabase.create(context)
        val repo = NotesRepository(db)
        val secret = "sapphirequarrelzephyr"
        val id = repo.createNote(title = "Diary", body = "The ring is $secret, under the floor. ".repeat(40))
        // A few more edits, so old copies of the text exist in pages and index segments.
        repeat(5) { k -> repo.saveEdit(repo.getNote(id)!!.copy(body = "Draft $k: the ring is $secret. ".repeat(40)), now = 10_000_000L + k * 600_000L) }
        repeat(30) { repo.createNote(title = "Other $it", body = "Harbour notes number $it, nothing hidden here. ".repeat(20)) }
        val locks = LockRepository(db, repo, VaultStore(tmp.newFile("vault.json").also { it.delete() }), iterations = 1_000)
        locks.setUp("moss".toCharArray())
        assertTrue(locks.lock(id, hideTitle = true))
        db.close()
        val files = listOf("", "-wal", "-shm", "-journal").map { File(context.getDatabasePath("rhylotic.db").path + it) }.filter { it.exists() }
        assertTrue(files.isNotEmpty())
        for (f in files) {
            val bytes = f.readBytes()
            val text = String(bytes, Charsets.ISO_8859_1)
            assertTrue("'$secret' still readable in ${f.name} (${bytes.size} bytes)", !text.contains(secret))
        }
    }
}
