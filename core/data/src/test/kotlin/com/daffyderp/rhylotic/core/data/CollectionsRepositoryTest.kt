package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.model.FilterSpec
import com.daffyderp.rhylotic.core.model.CollectionEdits
import com.daffyderp.rhylotic.core.model.CollectionStarters
import com.daffyderp.rhylotic.core.model.FieldType
import com.daffyderp.rhylotic.core.model.PropValue
import com.daffyderp.rhylotic.core.model.ViewType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CollectionsRepositoryTest : RepoTestBase() {
    private val collections by lazy { CollectionsRepository(db, repo) }

    @Test fun libraries2JsonParsesAndUnknownKeysSurviveASave() {
        val c = CollectionJson.parse(BEDS_COLLECTION)!!
        assertEquals("plant", c.item)
        assertEquals(listOf("light", "last watered", "days since watering"), c.fields.map { it.key })
        assertEquals(FieldType.CALC, c.fields[2].type)
        assertEquals("daysSince", c.fields[2].calc!!.kind)
        assertEquals(ViewType.BOARD, c.defaultView!!.type)
        assertEquals("fa1", c.defaultView!!.board)
        assertTrue(c.views[1].sort.single().descending)
        assertNull(c.views[1].visible)
        val written = JSONObject(CollectionJson.write(c.copy(item = "bed plant"), BEDS_COLLECTION))
        assertEquals("bed plant", written.getString("item"))
        assertEquals("all", written.getJSONArray("views").getJSONObject(0).getString("match"))
        assertEquals(true, written.getBoolean("summary"))
        assertEquals(c.copy(item = "bed plant"), CollectionJson.parse(written.toString()))
    }

    @Test fun itemsIncludeSubfoldersAndValuesWriteThroughNotes() = runBlocking {
        val books = repo.createFolder("Books", null)
        val sub = repo.createFolder("Lent out", books)
        collections.makeCollection(books, "books")
        val c = collections.collectionOf(books).first()!!
        val a = collections.newItem(books, c, mapOf(c.field("status")!! to PropValue.One("Reading")))
        repo.createNote(folderId = sub, title = "Dune", body = "---\nstatus: Finished\n---\nGreat")
        repo.createNote(title = "Elsewhere")
        val s = collections.state(books).first()!!
        assertEquals(setOf("New book", "Dune"), s.items.map { it.note.title }.toSet())
        assertEquals(PropValue.One("Reading"), s.items.first { it.note.id == a }.props["status"])

        collections.setValue(a, c.field("genre")!!, PropValue.One("Fantasy"))
        collections.setValue(a, c.field("rating")!!, PropValue.One("4"))
        collections.setValue(a, c.field("status")!!, null)
        val body = repo.getNote(a)!!.body
        assertEquals("---\ngenre: [Fantasy]\nrating: 4\n---\n", body)

        // Not deep: only the folder itself.
        collections.save(books, c.copy(deep = false))
        assertEquals(listOf("New book"), collections.state(books).first()!!.items.map { it.note.title })
        collections.removeCollection(books)
        assertNull(collections.state(books).first())
    }

    @Test fun fieldsAndChoicesEditAcrossEveryItem() = runBlocking {
        val books = repo.createFolder("Books", null)
        val sub = repo.createFolder("Lent out", books)
        collections.makeCollection(books, "books")
        val c = collections.collectionOf(books).first()!!
        val status = c.field("status")!!
        val dune = repo.createNote(folderId = books, title = "Dune", body = "---\nstatus: Reading\nrating: 5\n---\nSand")
        val hob = repo.createNote(folderId = sub, title = "The Hobbit", body = "---\nstatus: reading\n---\n")
        repo.createNote(folderId = books, title = "Piranesi", body = "---\nstatus: Finished\n---\n")
        // A filter that picks the choice follows the rename.
        collections.edit(books) { CollectionEdits.updateView(it, it.views.first().copy(filters = listOf(FilterSpec(status.id, "is", "Reading")), matchAny = true, totals = mapOf("f4" to "max"))) }
        assertEquals(2, collections.renameChoice(books, status.id, "Reading", "In progress"))
        assertEquals("---\nstatus: In progress\nrating: 5\n---\nSand", repo.getNote(dune)!!.body)
        assertEquals("---\nstatus: In progress\n---\n", repo.getNote(hob)!!.body)
        val after = collections.collectionOf(books).first()!!
        assertTrue(after.field(status.id)!!.options.any { it.name == "In progress" })
        assertEquals(FilterSpec(status.id, "is", "In progress"), after.views.first().filters.single())
        assertTrue(after.views.first().matchAny); assertEquals(mapOf("f4" to "max"), after.views.first().totals)
        // Removing a field takes its values out of every note, and the board view loses its column field.
        assertEquals(1, collections.valueCount(books, after.field("rating")!!))
        assertEquals(3, collections.removeField(books, status.id))
        assertEquals("---\nrating: 5\n---\nSand", repo.getNote(dune)!!.body)
        val gone = collections.collectionOf(books).first()!!
        assertNull(gone.field(status.id))
        assertTrue(gone.views.none { it.board == status.id })
        assertTrue(gone.views.first().filters.isEmpty())
    }

    @Test fun everyStarterRoundTripsThroughJson() {
        for (st in CollectionStarters.all) {
            val c = CollectionStarters.build(st.id)
            assertEquals(st.id, c, CollectionJson.parse(CollectionJson.write(c)))
        }
    }
}
