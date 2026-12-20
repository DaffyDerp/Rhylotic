package com.daffyderp.rhylotic.core.data

import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.data.backup.BackupException
import com.daffyderp.rhylotic.core.data.importer.MarkdownVaultImporter
import com.daffyderp.rhylotic.core.data.importer.MarkdownVaultReader
import com.daffyderp.rhylotic.core.data.importer.VaultLinks
import com.daffyderp.rhylotic.core.database.AttachmentFiles
import com.daffyderp.rhylotic.core.model.PropValue
import com.daffyderp.rhylotic.core.model.Props
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class MarkdownVaultImportTest : RepoTestBase() {
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private lateinit var files: AttachmentRepository
    private lateinit var importer: MarkdownVaultImporter
    private val temp get() = File(context.cacheDir, "md-test")

    @Before fun setUpImporter() {
        AttachmentFiles.dir(context).deleteRecursively()
        files = AttachmentRepository(context, db)
        importer = MarkdownVaultImporter(db, repo, files)
    }

    private fun zip(entries: Map<String, ByteArray>, time: Long = 1_700_000_000_000): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> entries.forEach { (k, v) -> z.putNextEntry(ZipEntry(k).apply { this.time = time }); z.write(v); z.closeEntry() } }
        return out.toByteArray()
    }

    private fun read(bytes: ByteArray, name: String = "vault.zip") = MarkdownVaultReader.read(bytes.inputStream(), name, temp)
    private suspend fun byTitle(t: String) = repo.activeNotes.first().single { it.title == t }

    /** The vault journey 14 imports on the emulator (tools/e2e/make_obsidian_fixture.py), whole. */
    @Test fun theObsidianFixtureComesInWhole() = runBlocking {
        val vault = read(File("../../tools/e2e/fixtures/obsidian-vault.zip").readBytes(), "obsidian-vault.zip")
        assertEquals("Garden vault", vault.name)
        assertTrue(vault.isObsidian)
        val preview = importer.preview(vault)
        assertEquals(7, preview.notes) // Binary.md is a file, not a note; .trash and .obsidian stay behind
        val report = importer.import(vault)
        assertEquals(7, report.added); assertEquals(0, report.updated); assertEquals(0, report.skipped)
        assertEquals(4, report.attachments) // the picture, the map, the receipt, and Binary.md kept whole

        // Folders: the vault as one folder, its own folders inside.
        val folders = repo.folderList.first()
        val root = folders.single { it.name == "Garden vault" }
        assertEquals(null, root.parentId)
        val beds = folders.single { it.name == "Beds" }
        assertEquals(root.id, beds.parentId)
        assertTrue(folders.none { it.name == ".obsidian" || it.name == ".trash" || it.name == "__MACOSX" || it.name == "attachments" })
        assertEquals(5, folders.size)
        assertTrue(repo.activeNotes.first().none { it.title == "Old idea" })

        // Front matter kept (tags taken out into tags), links by title, the picture in the store.
        val welcome = byTitle("Welcome")
        assertEquals(root.id, welcome.folderId)
        assertEquals(listOf("garden", "start"), welcome.tags)
        assertEquals(listOf("inbox"), welcome.inlineTags)
        val props = Props.read(welcome.body)
        assertEquals(PropValue.Many(listOf("Start here")), props["aliases"])
        assertEquals(PropValue.One("wide"), props["cssclass"])
        assertFalse(props.containsKey("tags"))
        assertTrue(welcome.body, welcome.body.contains("The beds are in [[North bed]] and the seeds in [[Seed list|the seed list]]."))
        assertTrue(welcome.body.contains("[[Spring plan#March]]"))
        val sign = Regex("""!\[]\(att:([\w.-]+)\)""").find(welcome.body)!!.groupValues[1]
        assertEquals("ferry sign.png", files.get(sign)!!.name)
        assertTrue(AttachmentFiles.file(context, sign).readBytes().take(4) == listOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte()))
        assertEquals(java.time.LocalDateTime.of(2026, 3, 1, 9, 30), java.time.Instant.ofEpochMilli(welcome.createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime())

        val north = byTitle("North bed")
        assertEquals(beds.id, north.folderId)
        assertEquals(listOf("beds", "spring"), north.tags)
        assertEquals(PropValue.One("planted"), Props.read(north.body)["status"])
        assertTrue(north.body.contains("![[Seed list#To sow]]")) // a note embed stays an embed
        assertTrue(north.body.contains("See [[Spring plan|the plan]] and the map:"))
        assertTrue(north.body, Regex("""!\[Garden map]\(att:mda-[0-9a-f]+\)""").containsMatchIn(north.body))
        assertTrue(Regex("""\[📎 receipt\.pdf]\(att:mda-[0-9a-f]+\)""").containsMatchIn(north.body))
        assertEquals(setOf("Welcome", "2026-12-19"), repo.backlinks("North bed").first().map { it.title }.toSet())

        // Code is left exactly as written.
        assertTrue(byTitle("Seed list").body.contains("[[not a link]] and ![[nope.png]] stay as written in code"))

        // Malformed files: nothing lost, each reported.
        assertEquals("Notes from the café: crème brûlée.\n", byTitle("Café notes").body)
        assertEquals("---\ntitle: never closed\nThe rest of the note is still here.\n", byTitle("Unclosed").body)
        val binary = files.all().single { it.name == "Binary.md" }
        assertEquals(15L, binary.size)
        val problems = report.problems.associate { it.path to it.what }
        assertTrue(problems.keys.toString(), problems.keys.containsAll(listOf("Broken/Café notes.md", "Broken/Unclosed.md", "Broken/Binary.md")))
    }

    @Test fun importingAgainUpdatesWhatChangedThereAndKeepsEditsMadeHere() = runBlocking {
        val first = mapOf(
            "Notes/A.md" to "Apple".toByteArray(), "Notes/B.md" to "Banana".toByteArray(), "Notes/C.md" to "Cherry".toByteArray(),
        )
        assertEquals(3, importer.import(read(zip(first, time = 1_700_000_000_000))).added)
        // B is edited here; A and B change in the vault later.
        val b = byTitle("B")
        repo.saveEdit(b.copy(body = "Banana, edited here"), now = 1_800_000_000_000)
        val second = mapOf(
            "Notes/A.md" to "Apple, changed there".toByteArray(), "Notes/B.md" to "Banana, changed there".toByteArray(), "Notes/C.md" to "Cherry".toByteArray(),
            "Notes/D.md" to "Damson".toByteArray(),
        )
        val r = importer.import(read(zip(second, time = 1_750_000_000_000)))
        assertEquals(1 to 1, r.added to r.updated)
        assertEquals(2, r.skipped) // C unchanged, B edited here
        assertEquals("Apple, changed there", byTitle("A").body)
        assertEquals("Banana, edited here", byTitle("B").body)
        assertEquals(4, repo.activeNotes.first().size)
        assertEquals("one folder for the vault, not two", 1, repo.folderList.first().count { it.name == "Notes" })
    }

    @Test fun aNoteAlreadyHereWordForWordIsNotDoubled() = runBlocking {
        repo.createNote(title = "Seed list", body = "Sweet peas\n")
        val r = importer.import(read(zip(mapOf("Seed list.md" to "Sweet peas\n".toByteArray(), "Other.md" to "x".toByteArray())), "My vault.zip"))
        assertEquals(1 to 1, r.added to r.skipped)
        assertEquals(1, repo.activeNotes.first().count { it.title == "Seed list" })
        // No top folder in the zip: the vault is named after the zip.
        assertNotNull(repo.folderList.first().singleOrNull { it.name == "My vault" })
    }

    @Test fun linksResolveTheWayObsidianFindsThem() {
        val links = VaultLinks(listOf("A/Note one.md", "B/Note two.md"), mapOf("A/pics/cat.png" to "c1", "files/report final.pdf" to "r1"))
        assertEquals("![](att:c1)", links.rewrite("![[cat.png]]", "B/x.md"))
        assertEquals("![](att:c1)", links.rewrite("![[cat.png|300]]", "B/x.md"))
        assertEquals("![A cat](att:c1)", links.rewrite("![A cat](pics/cat.png)", "A/x.md"))
        assertEquals("[📎 report final.pdf](att:r1)", links.rewrite("[[report final.pdf]]", "A/x.md"))
        assertEquals("[📎 the report](att:r1)", links.rewrite("[the report](../files/report%20final.pdf)", "A/x.md"))
        assertEquals("[[Note two#Part|two]]", links.rewrite("[[B/Note two#Part|two]]", "A/x.md"))
        assertEquals("[[Note one]]", links.rewrite("[Note one](Note%20one.md)", "A/x.md"))
        assertEquals("[[Missing note]]", links.rewrite("[[Missing note]]", "A/x.md"))
        assertEquals("[site](https://example.com/a.md) ![[gone.png]]", links.rewrite("[site](https://example.com/a.md) ![[gone.png]]", "A/x.md"))
        assertEquals("`![[cat.png]]`", links.rewrite("`![[cat.png]]`", "A/x.md"))
    }

    @Test fun aZipWithoutNotesOrNotAZipSaysSo() {
        assertThrows(BackupException::class.java) { read("not a zip at all".toByteArray()) }
        assertThrows(BackupException::class.java) { read(zip(mapOf("photo.png" to byteArrayOf(1, 2, 3)))) }
    }

    @Test fun windowsLineEndingsAndABomAreReadCleanly() = runBlocking {
        importer.import(read(zip(mapOf("Win.md" to "\uFEFF---\r\ntags: [a]\r\n---\r\nLine one\r\nLine two".toByteArray()))))
        val n = byTitle("Win")
        assertEquals(listOf("a"), n.tags)
        assertEquals("Line one\nLine two", n.body)
    }
}
