package com.daffyderp.rhylotic.core.data

import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.data.backup.BackupException
import com.daffyderp.rhylotic.core.data.backup.PasswordRequired
import com.daffyderp.rhylotic.core.data.importer.FrontMatter
import com.daffyderp.rhylotic.core.data.importer.Libraries2Importer
import com.daffyderp.rhylotic.core.data.importer.Libraries2Reader
import com.daffyderp.rhylotic.core.database.AttachmentFiles
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class Libraries2ImportTest : RepoTestBase() {
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private lateinit var files: AttachmentRepository
    private lateinit var importer: Libraries2Importer

    @Before fun setUpImporter() {
        AttachmentFiles.dir(context).deleteRecursively()
        files = AttachmentRepository(context, db)
        importer = Libraries2Importer(db, repo, files)
    }

    private fun importBackup(bytes: ByteArray = FakeLibraries2.backupZip(), password: String? = null) = runBlocking {
        importer.import(Libraries2Reader.read(bytes, password?.toCharArray()))
    }

    /** The backup journey 2 imports on the emulator (tools/e2e/make_l2_fixture.py) reads and imports whole. */
    @Test fun theEndToEndFixtureImports() = runBlocking {
        val bytes = java.io.File("../../tools/e2e/fixtures/libraries2-backup.zip").readBytes()
        val report = importer.import(Libraries2Reader.read(bytes))
        assertEquals(5, report.added)
        assertEquals(1, report.attachments)
        val north = repo.getNote("l2:n1")!!
        assertEquals("l2f:fBeds", north.folderId)
        assertEquals(listOf("garden", "spring"), north.tags)
        assertTrue(north.body.contains("![Ferry sign](att:a1)"))
        assertEquals(listOf("North bed"), repo.backlinks("Seed list").first().map { it.title })
        assertEquals("ferry sign.png", files.get("a1")!!.name)
        assertNotNull(repo.getNote("l2:n5")!!.trashedAt)
        val folders = repo.folderList.first().map { it.name }.toSet()
        assertTrue(folders.containsAll(listOf("Personal", "Work", "Garden", "Beds", "Projects")))
    }

    @Test fun backupImportBringsEverythingAcross() = runBlocking {
        val pkg = Libraries2Reader.read(FakeLibraries2.backupZip())
        val preview = importer.preview(pkg)
        assertEquals(6, preview.notes); assertEquals(2, preview.lockedNotes); assertEquals(1, preview.encryptedAttachments); assertEquals(0, preview.alreadyImported)
        assertEquals(3, preview.trashedNotes) // Old idea, plus the notes in a trashed folder and a deleted notebook
        assertEquals(1, preview.versions); assertEquals(1, preview.templates)

        val report = importer.import(pkg)
        assertEquals(6, report.added)
        assertEquals(listOf("Diary", "Locked note"), report.lockedSkipped)
        assertEquals(1, report.versions); assertEquals(1, report.encryptedVersionsSkipped); assertEquals(1, report.templates)
        assertEquals(1, report.encryptedAttachmentsSkipped)
        assertEquals(1, report.attachments)

        // Folders: two notebooks become top-level folders, with the old tree inside.
        val folders = repo.folderList.first().associateBy { it.id }
        val beds = folders.getValue("l2f:fBeds"); val garden = folders.getValue(beds.parentId!!)
        assertEquals("Garden", garden.name)
        assertEquals("Personal", folders.getValue(garden.parentId!!).name)
        assertEquals("Work", folders.getValue(folders.getValue("l2f:fProj").parentId!!).name)

        val north = repo.getNote("l2:k3x9a1")!!
        assertEquals("North bed", north.title)
        assertEquals("l2f:fBeds", north.folderId)
        assertEquals(listOf("garden", "spring"), north.tags)
        assertEquals(listOf("compost"), north.inlineTags)
        assertTrue(north.favorite)
        assertEquals(FrontMatter.parseDate("2026-03-01T10:00:00.000Z"), north.createdAt)
        assertEquals(FrontMatter.parseDate("2026-10-02T09:30:00.000Z"), north.updatedAt)
        assertTrue("unknown properties are kept", north.body.startsWith("---\ncover: att:a1\nmood: calm\n---\n"))
        assertTrue(north.body.contains("![Cover](att:a1)"))

        // Links work by title; attachments are stored with their old ids.
        assertEquals(listOf("North bed"), repo.backlinks("Seed list").first().map { it.title })
        assertArrayEquals(FakeLibraries2.PNG, files.bytes("a1"))
        assertEquals("cover photo.png", files.get("a1")!!.name)
        assertNull(files.get("a2"))

        assertEquals("Quarter plan: Q1", repo.getNote("l2:w1")!!.title)
        assertNotNull("trashed notes arrive in the trash", repo.getNote("l2:old1")!!.trashedAt)
        assertNull("locked notes are not imported", repo.getNote("l2:lk1"))

        // Trashed folders aren't recreated; their notes, and a deleted notebook's, arrive in the trash.
        assertNull(folders["l2f:fOld"])
        assertEquals(null, repo.getNote("l2:inTrashedFolder")!!.folderId)
        assertNotNull(repo.getNote("l2:inTrashedFolder")!!.trashedAt)
        assertNotNull(repo.getNote("l2:inDeletedNotebook")!!.trashedAt)
        assertEquals(setOf("Personal", "Work", "Garden", "Beds", "Projects", "Templates"), folders.values.map { it.name }.toSet())

        // Version history and templates came across.
        assertEquals(listOf("Older text about foxgloves."), repo.versions("l2:k3x9a1").first().map { it.body })
        // The Beds folder came across as a collection, unchanged.
        val bedsFolder = db.folders().all().first { it.name == "Beds" }
        assertEquals("plant", CollectionJson.parse(bedsFolder.collection)!!.item)
        val tpl = repo.getNote("l2tpl:daily page")!!
        val parsed = com.daffyderp.rhylotic.core.model.TemplateEngine.fromNote(tpl.id, tpl.title, tpl.body)
        assertEquals("## Today\n\n- [ ] \n", parsed.body)
        assertEquals("{{date:YYYY-MM-DD}}", parsed.newTitle)
        assertEquals("One page a day", parsed.description)
        assertEquals(mapOf("mood" to "{{ask:Mood}}"), parsed.props)
        assertEquals("rhy:templates", repo.getNote("l2tpl:daily page")!!.folderId)
    }

    @Test fun importingAgainNeverDuplicates() = runBlocking {
        importBackup()
        val again = importBackup()
        assertEquals(0, again.added); assertEquals(0, again.updated); assertEquals(6, again.unchanged)
        assertEquals(4, repo.activeNotes.first().size) // North bed, Seed list, Quarter plan, Daily page template
        assertEquals(6, repo.folderList.first().size) // Personal, Work, Garden, Beds, Projects, Templates
        assertEquals("versions aren't duplicated", 1, repo.versions("l2:k3x9a1").first().size)
    }

    @Test fun newerLibraries2NoteUpdatesButARhyloticEditWins() = runBlocking {
        importBackup()
        val newer = FakeLibraries2.backupJson(northUpdated = "2026-11-01T00:00:00.000Z")
        assertEquals(1, importBackup(FakeLibraries2.backupZip(newer)).updated)

        // Edit in Rhylotic after that; a later import of the same file must not overwrite it.
        repo.saveEdit(repo.getNote("l2:k3x9a1")!!.copy(body = "my Rhylotic edit"))
        val third = importBackup(FakeLibraries2.backupZip(newer))
        assertEquals(0, third.updated)
        assertEquals("my Rhylotic edit", repo.getNote("l2:k3x9a1")!!.body)
    }

    /** Rhylotic has no Garden: Libraries 2's garden settings and state in a backup are skipped quietly. */
    @Test fun gardenDataInABackupIsSkipped() = runBlocking {
        val json = FakeLibraries2.backupJson().apply {
            put("garden", org.json.JSONObject().put("cat", true).put("southern", false).put("plants", org.json.JSONArray().put(org.json.JSONObject().put("noteId", "n1").put("species", "fern"))))
            getJSONObject("meta").put("garden", org.json.JSONObject().put("shown", true).put("lastVisit", "2026-12-01T00:00:00.000Z"))
            val notes = getJSONArray("notes")
            for (i in 0 until notes.length()) notes.getJSONObject(i).put("garden", org.json.JSONObject().put("species", "bellflower"))
        }
        val plain = Libraries2Reader.read(FakeLibraries2.backupZip())
        val withGarden = Libraries2Reader.read(FakeLibraries2.backupZip(json))
        assertEquals(plain.notes.map { it.title to it.body }, withGarden.notes.map { it.title to it.body })
        val report = importer.import(withGarden)
        assertEquals(6, report.added)
        assertTrue(repo.folderList.first().none { "garden" in it.name.lowercase() && it.name != "Garden" })
        assertTrue(db.notes().allWithTags().none { "species" in it.note.body || "bellflower" in it.note.body })
    }

    @Test fun sealedBackupNeedsItsPassword() {
        val sealed = FakeLibraries2.seal(FakeLibraries2.backupZip(), "garden gate")
        assertThrows(PasswordRequired::class.java) { Libraries2Reader.read(sealed) }
        val wrong = assertThrows(BackupException::class.java) { Libraries2Reader.read(sealed, "nope".toCharArray()) }
        assertEquals("That password doesn't open this backup.", wrong.message)
        assertEquals(6, importBackup(sealed, "garden gate").added)
    }

    @Test fun markdownExportImportsWithFoldersAndAttachments() = runBlocking {
        val report = importer.import(Libraries2Reader.read(FakeLibraries2.markdownExportZip()))
        assertEquals(2, report.added)
        assertEquals(listOf("Diary"), report.lockedSkipped)
        val north = repo.activeNotes.first().first { it.title == "North bed" }
        val folders = repo.folderList.first().associateBy { it.id }
        assertEquals(listOf("Personal", "Garden", "Beds"), generateSequence(folders[north.folderId]) { f -> f.parentId?.let(folders::get) }.map { it.name }.toList().reversed())
        val attId = Regex("att:([\\w-]+)").find(north.body)!!.groupValues[1]
        assertTrue("relative attachment link rewritten", "![Cover](att:$attId)" in north.body)
        assertTrue("front-matter cover rewritten", "cover: \"att:$attId\"" in north.body)
        assertArrayEquals(FakeLibraries2.PNG, files.bytes(attId))
        assertEquals(0, importer.import(Libraries2Reader.read(FakeLibraries2.markdownExportZip())).added)
    }

    @Test fun wrongFilesGiveClearMessages() {
        assertThrows(BackupException::class.java) { Libraries2Reader.read("not a zip".toByteArray()) }
        val e = assertThrows(BackupException::class.java) {
            Libraries2Reader.read(FakeLibraries2.backupZip().let { _ ->
                java.io.ByteArrayOutputStream().also { out ->
                    java.util.zip.ZipOutputStream(out).use { z -> z.putNextEntry(java.util.zip.ZipEntry("backup/libraries-backup.json")); z.write("{}".toByteArray()); z.closeEntry() }
                }.toByteArray()
            })
        }
        assertTrue(e.message!!.contains("original Libraries"))
    }

    @Test fun lockedNotesComeAcrossLockedWithTheLibraries2Pin() = runBlocking {
        val pkg = Libraries2Reader.read(FakeLibraries2.backupZip())
        importer.import(pkg)
        assertEquals(2, importer.lockedCount(pkg))
        val key = com.daffyderp.rhylotic.core.data.importer.Libraries2Vault.unlockWithPin(pkg.vault!!, L2_PIN)!!
        val tmp = java.io.File.createTempFile("vault", ".json").also { it.delete() }
        val locks = LockRepository(db, repo, VaultStore(tmp), iterations = 1_000)
        assertEquals(0, importer.importLocked(pkg, key, locks)) // Rhylotic's vault isn't open yet
        locks.setUp("fern".toCharArray())
        assertEquals(1, importer.importLocked(pkg, key, locks)) // lk2's payload is empty: skipped, not broken
        val n = repo.getNote("l2:lk1")!!
        assertTrue(n.locked)
        assertEquals("", n.body)
        val open = locks.read("l2:lk1")!!
        assertEquals("Diary", open.title)
        assertEquals("---\nmood: calm\n---\nDear diary, the paring knife is finally sharp.", open.body)
        assertEquals(listOf("private"), n.tags)
        assertEquals(emptyList<String>(), repo.rankedSearchIds("paring"))
        assertEquals("running it again changes nothing", 1, importer.importLocked(pkg, key, locks))
    }
}
