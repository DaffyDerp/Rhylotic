package com.daffyderp.rhylotic.core.data

import androidx.test.core.app.ApplicationProvider
import androidx.room.withTransaction
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StorageRepositoryTest : RepoTestBase() {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun unusedMeansNoNoteTrashedNoteOrLockedNoteUsesIt() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val atts = AttachmentRepository(ctx, db)
        for (id in listOf("a1", "a2", "a3", "a4")) atts.put(id, "$id.jpg", "image/jpeg", 0, ByteArray(100))
        val locks = LockRepository(db, repo, VaultStore(tmp.newFile("v.json").also { it.delete() }), iterations = 1_000)
        val storage = StorageRepository(ctx, db, atts, locks)
        repo.createNote(title = "Fern", body = "![frond](att:a1)")
        repo.trash(repo.createNote(title = "Old", body = "![x](att:a2)"))
        val secret = repo.createNote(title = "Diary", body = "![me](att:a4)")
        locks.setUp("pw".toCharArray()); locks.lock(secret, hideTitle = false); locks.close()

        // A closed locked note might use any picture, so nothing is called unused.
        val closed = storage.report()
        assertEquals(1, closed.lockedUnchecked); assertTrue(closed.unused.isEmpty())
        assertEquals(4, closed.attachments); assertEquals(400L, closed.attachmentBytes)
        assertEquals(2, closed.notes); assertEquals(1, closed.trashed)
        assertEquals(0, storage.deleteUnused(listOf("a3")))

        locks.open("pw".toCharArray())
        val open = storage.report()
        assertEquals(listOf("a3"), open.unused.map { it.id })
        // Asking to delete a used one is refused; the unused one goes, file and all.
        assertEquals(1, storage.deleteUnused(listOf("a1", "a3")))
        assertNull(atts.get("a3")); assertNull(atts.file("a3"))
        assertTrue(atts.file("a1") != null)
    }

    @Test fun fiveThousandNotesAndTwoThousandAttachmentsCheckQuickly() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val atts = AttachmentRepository(ctx, db)
        repeat(2_000) { atts.put("p$it", "p$it.jpg", "image/jpeg", 0, ByteArray(8)) }
        db.withTransaction {
            repeat(5_000) { i -> repo.save(com.daffyderp.rhylotic.core.model.Note("n$i", "Note $i", "Some text. ".repeat(20) + "![p](att:p${i % 1_900})", null, emptyList(), false, false, i.toLong(), i.toLong())) }
        }
        val storage = StorageRepository(ctx, db, atts, LockRepository(db, repo, VaultStore(tmp.newFile("v2.json").also { it.delete() }), iterations = 1_000))
        val t0 = System.nanoTime()
        val r = storage.report()
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("StorageRepositoryTest: ${r.notes} notes, ${r.attachments} attachments, ${r.unused.size} unused in $ms ms")
        assertEquals(100, r.unused.size)
        assertTrue("took $ms ms", ms < 3_000)
    }
}
