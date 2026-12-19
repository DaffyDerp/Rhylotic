package com.daffyderp.rhylotic.core.data

import androidx.room.withTransaction
import com.daffyderp.rhylotic.core.data.garden.GardenBed
import com.daffyderp.rhylotic.core.data.garden.GardenRepository
import com.daffyderp.rhylotic.core.database.FolderEntity
import com.daffyderp.rhylotic.core.model.Note
import com.daffyderp.rhylotic.core.model.garden.Garden
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.system.measureTimeMillis

@RunWith(RobolectricTestRunner::class)
class GardenRepositoryTest : RepoTestBase() {
    @get:Rule val tmp = TemporaryFolder()
    private val now = 1797595200000L
    private val day = 86_400_000L
    private fun note(id: String, title: String, body: String, folder: String? = null, fav: Boolean = false, edited: Long = now) =
        Note(id, title, body, folder, emptyList(), pinned = false, favorite = fav, createdAt = now - 30 * day, updatedAt = edited)

    @Test fun notesGrowIntoBedsAsInLibraries2() = runBlocking {
        db.folders().upsert(FolderEntity("f-garden", "Garden", null, 0, 0, null))
        db.folders().upsert(FolderEntity("f-veg", "Vegetables", "f-garden", 0, 0, null))
        db.folders().upsert(FolderEntity("f-books", "Books", null, 0, 0, null, collection = "{\"fields\":[]}"))
        repo.save(note("a", "Tomatoes", "Grow them.\n- [ ] stake\n- [x] sow\n- [x] water\nSee [[Basil]].", folder = "f-veg"))
        repo.save(note("b", "Basil", "Leaves.", folder = "f-garden", edited = now - 120 * day))
        repo.save(note("c", "Dune", "A book.", folder = "f-books"))
        repo.save(note("d", "2026-12-18", "Today.", edited = now - 2 * day))
        repo.save(note("e", "Shop hours", "Nine to five.", fav = true))
        repo.save(note("f", "Loose thought", "Hm.", edited = now - 10 * day))
        repo.save(note("t", "Template", "{{date}}", folder = TemplatesRepository.FOLDER_ID))
        val locks = LockRepository(db, repo, VaultStore(tmp.newFile("v.json").also { it.delete() }), iterations = 1_000)
        repo.save(note("s", "Secret", "Diary text that is long enough to grow"))
        locks.setUp("pw".toCharArray()); locks.lock("s", hideTitle = false)

        val g = GardenRepository(db).load(now)
        assertEquals(setOf("a", "b", "c", "d", "e", "f"), g.plants.map { it.id }.toSet()) // no template, no locked note
        val byId = g.plants.associateBy { it.id }
        // Links count both ways.
        assertEquals(1, byId.getValue("a").plant.links); assertEquals(1, byId.getValue("b").plant.links)
        assertEquals(1, byId.getValue("a").plant.buds); assertEquals(2, byId.getValue("a").plant.fruit)
        assertTrue(byId.getValue("a").plant.bloom)
        assertTrue(byId.getValue("b").plant.dormant)
        assertEquals(Garden.Kind.ORCHARD, byId.getValue("c").plant.kind); assertEquals("tree", byId.getValue("c").plant.species.id)
        assertEquals(Garden.Kind.MEADOW, byId.getValue("d").plant.kind)
        assertEquals(Garden.Kind.POT, byId.getValue("e").plant.kind)
        // Beds: pots, meadow, the Books orchard, Garden (with its subfolder's notes), then the open field.
        assertEquals(listOf(GardenBed.Type.POTS, GardenBed.Type.MEADOW, GardenBed.Type.ORCHARD, GardenBed.Type.BED, GardenBed.Type.FIELD), g.beds.map { it.type })
        assertEquals(listOf("Pots", "Meadow", "Books", "Garden", "Open field"), g.beds.map { it.label })
        assertEquals(setOf("a", "b"), g.beds[3].plants.map { it.id }.toSet())
        assertEquals(listOf("e"), g.shelf.map { it.id })
        assertFalse(g.featured.any { it.id == "e" }) // pots stay on the shelf
        assertTrue(g.corner.none { c -> g.featured.any { it.id == c.id } })
        assertEquals("Tomatoes, blooming, 1 link, 1 bud, 2 seed pods", byId.getValue("a").label)
    }

    @Test fun emptyNotebookIsAnEmptyGarden() = runBlocking {
        val g = GardenRepository(db).load(now)
        assertTrue(g.isEmpty); assertTrue(g.beds.isEmpty()); assertTrue(g.featured.isEmpty())
    }

    @Test fun fiveThousandNotesPlantQuickly() = runBlocking {
        db.withTransaction {
            repeat(5_000) { i ->
                val body = "Some words about note $i. ".repeat(1 + i % 40) + "\n- [ ] task\n- [x] done\n[[Note ${(i * 7) % 5_000}]]"
                repo.save(Note("n$i", "Note $i", body, null, emptyList(), pinned = false, favorite = i % 500 == 0, createdAt = now - i * day / 10, updatedAt = now - (i % 200) * day))
            }
        }
        lateinit var g: com.daffyderp.rhylotic.core.data.garden.GardenData
        val ms = measureTimeMillis { g = GardenRepository(db).load(now) }
        println("GardenRepositoryTest: ${g.plants.size} plants in ${g.beds.size} beds in $ms ms")
        assertEquals(5_000, g.plants.size)
        assertEquals(GardenRepository.SHELF, g.shelf.size)
        assertEquals(GardenRepository.CORNER, g.corner.size)
        assertTrue("planted in $ms ms", ms < 8_000)
    }
}
