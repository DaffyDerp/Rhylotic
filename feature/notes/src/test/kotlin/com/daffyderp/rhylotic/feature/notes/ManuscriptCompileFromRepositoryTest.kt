package com.daffyderp.rhylotic.feature.notes

import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.data.ManuscriptsRepository
import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A manuscript compiled from what the database holds, as the Compile sheet does it:
 * ManuscriptsRepository.state → Manuscript → HTML, EPUB and Word. Chapters and scenes come in the
 * plan's order (including a scene moved across chapters), the research folder never.
 */
@RunWith(RobolectricTestRunner::class)
class ManuscriptCompileFromRepositoryTest {
    private lateinit var db: RhyloticDatabase
    private lateinit var notes: NotesRepository
    private lateinit var manuscripts: ManuscriptsRepository

    @Before fun open() {
        db = RhyloticDatabase.inMemory(ApplicationProvider.getApplicationContext())
        notes = NotesRepository(db)
        manuscripts = ManuscriptsRepository(db, notes)
    }

    @After fun close() = db.close()

    private fun unzip(bytes: ByteArray): Map<String, String> = buildMap {
        ZipInputStream(ByteArrayInputStream(bytes)).use { z -> while (true) { val e = z.nextEntry ?: break; put(e.name, z.readBytes().toString(Charsets.UTF_8)) } }
    }

    @Test fun compilesWhatTheBinderShows() = runBlocking {
        val book = notes.createFolder("The Crossing", null)
        manuscripts.make(book, "A. Writer")
        notes.createNote(folderId = book, title = "Prologue", body = "Nobody talks about that winter.", now = 1)
        val one = manuscripts.newChapter(book, "One: The night boat")
        val two = manuscripts.newChapter(book, "Two: The island")
        val ferry = notes.createNote(folderId = one, title = "The last ferry", body = "---\nsynopsis: Mara misses the ferry.\n---\nThe ferry left late.", now = 10)
        val deck = notes.createNote(folderId = one, title = "On deck", body = "Wind and spray.\n\n![The harbour wall](att:wall)", now = 20)
        val quay = notes.createNote(folderId = two, title = "The quay", body = "The quay was empty.", now = 30)
        val research = manuscripts.setResearch(book, null, make = true)!!
        notes.createNote(folderId = research, title = "Tide tables", body = "High water at 06:10.", now = 40)
        // Rearranged in the binder: the prologue after chapter one, the deck scene to the front of chapter two.
        manuscripts.moveChapter(book, one, 0)
        manuscripts.moveSceneTo(book, one, deck, two, 0)

        val state = manuscripts.state(book).first()!!
        val m = state.toManuscript()
        assertEquals("The Crossing", m.title)
        assertEquals("A. Writer", m.author)
        assertEquals(listOf("One: The night boat", "Prologue", "Two: The island"), m.chapters.map { it.title })
        assertEquals(listOf("The last ferry"), m.chapters[0].scenes.map { it.title })
        assertEquals(listOf("On deck", "The quay"), m.chapters[2].scenes.map { it.title })
        assertFalse("research isn't compiled", m.chapters.any { c -> c.title == "Research" || c.scenes.any { it.title == "Tide tables" } })
        assertEquals("three scenes and the prologue", 4, m.chapters.sumOf { it.scenes.size })
        assertTrue(listOf(ferry, quay).all { it in state.bodies })

        val html = ManuscriptExport.html(m)
        assertTrue(html.indexOf("The ferry left late.") < html.indexOf("Nobody talks") && html.indexOf("Nobody talks") < html.indexOf("Wind and spray."))
        assertFalse("front matter left out", html.contains("synopsis:"))
        assertFalse("research left out", html.contains("High water"))

        val wall = ExportImage(byteArrayOf(1, 2, 3), "image/png", 4, 3)
        val epub = unzip(ManuscriptExport.epub(m, id = "id", modified = "2026-12-20T00:00:00Z") { if (it == "wall") wall else null })
        assertEquals(listOf("OEBPS/ch1.xhtml", "OEBPS/ch2.xhtml", "OEBPS/ch3.xhtml"), epub.keys.filter { Regex("OEBPS/ch\\d.xhtml").matches(it) }.sorted())
        assertTrue(epub.getValue("OEBPS/ch3.xhtml").contains("<img src=\"images/pic1.png\" alt=\"The harbour wall\"/>"))
        assertTrue(epub.containsKey("OEBPS/images/pic1.png"))
        assertFalse(epub.values.any { it.contains("High water") })

        val docx = unzip(ManuscriptExport.docx(m) { if (it == "wall") wall else null })
        val doc = docx.getValue("word/document.xml")
        assertTrue(doc.indexOf("One: The night boat") < doc.indexOf(">Prologue<") && doc.indexOf(">Prologue<") < doc.indexOf("Two: The island"))
        assertTrue(doc.contains("r:embed=\"rIdImg1\"") && docx.containsKey("word/media/image1.png"))
        assertFalse(doc.contains("High water"))
    }

    @Test fun lockedScenesAreLeftOutNotCompiledEmpty() = runBlocking {
        val book = notes.createFolder("The Crossing", null)
        manuscripts.make(book)
        val one = manuscripts.newChapter(book, "One")
        notes.createNote(folderId = one, title = "The last ferry", body = "The ferry left late.", now = 10)
        val sealed = notes.createNote(folderId = one, title = "Letters", body = "", now = 20)
        notes.createNote(folderId = one, title = "On deck", body = "Wind and spray.", now = 30)
        val prologue = notes.createNote(folderId = book, title = "Sealed prologue", body = "", now = 1)
        listOf(sealed, prologue).forEach { id -> notes.getNote(id)!!.let { notes.save(it.copy(lockPayload = "rv1:x")) } }
        val state = manuscripts.state(book).first()!!
        assertEquals("in reading order (the prologue, made after the chapter was ordered, follows it)", listOf("Letters", "Sealed prologue"), state.planned.lockedScenes.map { it.title })
        val m = state.toManuscript()
        assertEquals("a chapter that is one locked note goes with it", listOf("One"), m.chapters.map { it.title })
        assertEquals(listOf("The last ferry", "On deck"), m.chapters[0].scenes.map { it.title })
        val html = ManuscriptExport.html(m, CompileOptions(sceneTitles = true))
        assertEquals("one break, between the two scenes left: no empty scene between breaks", 1, Regex("class=\"break\"").findAll(html).count())
        assertFalse(html.contains("Letters"))
    }
}
