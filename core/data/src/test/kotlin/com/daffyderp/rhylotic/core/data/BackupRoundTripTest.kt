package com.daffyderp.rhylotic.core.data

import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.data.backup.BackupArchive
import com.daffyderp.rhylotic.core.data.backup.BackupException
import com.daffyderp.rhylotic.core.data.backup.PasswordRequired
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
class BackupRoundTripTest : RepoTestBase() {
    private val backups get() = BackupRepository(db, repo)

    private fun seed() = runBlocking {
        val garden = repo.createFolder("Garden", null)
        val beds = repo.createFolder("Beds / north", garden) // slash must not break paths
        val a = repo.createNote(folderId = beds, title = "North bed", body = "Foxgloves. See [[Seed list]] #garden", now = 1_000)
        repo.save(repo.getNote(a)!!.copy(tags = listOf("work"), pinned = true))
        repo.saveEdit(repo.getNote(a)!!.copy(body = "Foxgloves moved. See [[Seed list]] #garden"), now = 10_000_000)
        repo.createNote(title = "Seed list", body = "- Foxglove\n- [ ] Sweet pea", now = 2_000)
        val trashed = repo.createNote(title = "Old idea", body = "maybe", now = 3_000)
        repo.trash(trashed)
        repo.createNote(title = "", body = "untitled scrap", now = 4_000)
        repo.createNote(title = "Seed list", body = "duplicate title", now = 5_000) // same name, needs a unique file
        // A collection folder: its definition must survive the round trip.
        db.folders().setCollection(beds, BEDS_COLLECTION)
        // A manuscript folder: its plan (order, research) must survive too.
        ManuscriptsRepository(db, repo).make(garden, author = "Jade")
        ManuscriptsRepository(db, repo).savePlan(garden, com.daffyderp.rhylotic.core.model.ManuscriptPlan(author = "Jade", order = listOf(beds), research = null, target = 90_000))
        // Margin comments, one resolved: they live outside the text, so the backup must carry them.
        val comments = CommentsRepository(db)
        comments.add(a, "Foxgloves moved", 0, "Which variety?", now = 6_000)
        comments.resolve(comments.add(a, "Seed list", 21, "Link the 2027 list", now = 7_000), now = 8_000)
    }

    private fun roundTrip(password: CharArray?) = runBlocking {
        seed()
        val before = backups.snapshot(appVersion = "test", now = 42)
        val bytes = BackupArchive.write(before, password)

        val fresh = RhyloticDatabase.inMemory(ApplicationProvider.getApplicationContext())
        try {
            val freshRepo = NotesRepository(fresh)
            val freshBackups = BackupRepository(fresh, freshRepo)
            freshBackups.restore(BackupArchive.read(bytes, password))
            val after = freshBackups.snapshot(appVersion = "test", now = 42)

            assertEquals(before, after)
            assertEquals(2, after.comments.size)
            assertEquals(listOf(null, 8_000L), after.comments.map { it.resolvedAt })
            assertEquals("plant", CollectionJson.parse(after.folders.first { it.collection != null }.collection)!!.item)
            assertEquals(90_000, ManuscriptJson.parse(after.folders.first { it.manuscript != null }.manuscript)!!.target)
            // Derived data is rebuilt: inline tags, wiki links (backlinks) and the search index.
            val north = freshRepo.activeNotes.first().first { it.title == "North bed" }
            assertEquals(listOf("work"), north.tags)
            assertEquals(listOf("garden"), north.inlineTags)
            assertEquals(listOf("North bed"), freshRepo.backlinks("Seed list").first().map { it.title })
            assertEquals(listOf(north.id), freshRepo.rankedSearchIds("foxgloves"))
        } finally {
            fresh.close()
        }
    }

    @Test fun plainBackupRestoresIdentically() = roundTrip(password = null)

    @Test fun passwordBackupRestoresIdentically() = roundTrip(password = "correct horse".toCharArray())

    @Test fun passwordProblemsGiveClearErrors() = runBlocking {
        seed()
        val sealed = BackupArchive.write(backups.snapshot(), "secret".toCharArray())
        assertTrue(BackupArchive.isPasswordProtected(sealed))
        assertThrows(PasswordRequired::class.java) { BackupArchive.read(sealed) }
        val wrong = assertThrows(BackupException::class.java) { BackupArchive.read(sealed, "nope".toCharArray()) }
        assertEquals("That password doesn't open this backup.", wrong.message)
    }

    @Test fun garbageIsRejectedWithAMessage() {
        val e = assertThrows(BackupException::class.java) { BackupArchive.read("hello".toByteArray()) }
        assertTrue(e.message!!.isNotBlank())
    }

    @Test fun zipHoldsReadableMarkdownWithUniquePaths() = runBlocking {
        seed()
        val zip = BackupArchive.write(backups.snapshot())
        val names = buildList {
            ZipInputStream(zip.inputStream()).use { z -> var e = z.nextEntry; while (e != null) { add(e.name); e = z.nextEntry } }
        }
        assertTrue(BackupArchive.JSON_ENTRY in names)
        assertTrue(names.toString(), "notes/Garden/Beds north/North bed.md" in names)
        assertTrue("notes/Seed list.md" in names && "notes/Seed list 2.md" in names)
        assertTrue("notes/Untitled.md" in names)
        assertTrue("trashed notes are not in the readable copy", names.none { "Old idea" in it })
    }

    @Test fun versionsOfNotesNotInTheBackupAreSkipped() = runBlocking {
        seed()
        val good = backups.snapshot()
        backups.restore(good.copy(versions = good.versions + com.daffyderp.rhylotic.core.data.backup.BackupVersion("missing", "t", "b", 1)))
        assertEquals(good.versions.size, backups.snapshot().versions.size)
    }

    @Test fun aRestoreThatFailsPartwayLeavesCurrentNotesUntouched() = runBlocking {
        seed()
        val before = backups.snapshot(now = 1)
        // Two folders with the same id make the insert fail after the old data was deleted.
        val bad = before.copy(folders = before.folders + before.folders.first())
        val result = runCatching { backups.restore(bad) }
        assertTrue(result.isFailure)
        assertEquals(before, backups.snapshot(now = 1))
    }
}
