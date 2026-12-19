package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CollectionsTest {
    private val today = LocalDate.of(2026, 12, 18)

    @Test fun propsReadScalarsInlineAndBlockLists() {
        val md = "---\ntitle: Dune\nstatus: Reading\ngenre: [Fiction, \"Science fiction\"]\nwatched:\n  - 2026-01-02\n  - 2026-01-05\nrating: 4.5\n---\nBody"
        val p = Props.read(md)
        assertEquals(PropValue.One("Reading"), p["status"])
        assertEquals(PropValue.Many(listOf("Fiction", "Science fiction")), p["genre"])
        assertEquals(PropValue.Many(listOf("2026-01-02", "2026-01-05")), p["watched"])
        assertEquals(PropValue.One("4.5"), p["rating"])
    }

    @Test fun propsWriteKeepsOtherLinesAndBody() {
        val md = "---\ntitle: Dune\nstatus: Reading\ngenre:\n  - Fiction\n---\nBody\n"
        val a = Props.write(md, "status", PropValue.One("Finished"))
        assertEquals("---\ntitle: Dune\nstatus: Finished\ngenre:\n  - Fiction\n---\nBody\n", a)
        val b = Props.write(a, "genre", PropValue.Many(listOf("Fiction", "Space: opera")))
        assertEquals("---\ntitle: Dune\nstatus: Finished\ngenre: [Fiction, \"Space: opera\"]\n---\nBody\n", b)
        assertEquals(PropValue.Many(listOf("Fiction", "Space: opera")), Props.read(b)["genre"])
        assertEquals("---\ntitle: Dune\ngenre: [Fiction, \"Space: opera\"]\n---\nBody\n", Props.write(b, "status", null))
        assertEquals("---\npages: 412\n---\nPlain", Props.write("Plain", "pages", PropValue.One("412")))
        assertEquals("Plain", Props.write("---\npages: 412\n---\nPlain", "pages", null))
        assertEquals("\"yes\"", Props.write("", "x", PropValue.One("yes")).lines()[1].removePrefix("x: "))
    }

    @Test fun startersBuildLikeLibraries2() {
        assertEquals(13, CollectionStarters.all.size)
        val books = CollectionStarters.build("books")
        assertEquals(listOf("cover", "author", "status", "rating", "genre", "pages", "progress", "finished on", "isbn"), books.fields.map { it.key })
        assertEquals(5, books.field("rating")!!.max)
        assertTrue(books.field("isbn")!!.hidden)
        val board = books.views.first { it.type == ViewType.BOARD }
        assertEquals(books.field("status")!!.id, board.board)
        assertEquals(books.field("cover")!!.id, books.views.first { it.type == ViewType.GALLERY }.cover)
        assertEquals(books.views.first().id, books.view)
        // Keys never collide with reserved front matter.
        assertEquals("title 2", CollectionStarters.keyFor("Title", emptyList()))
        assertEquals("notes 3", CollectionStarters.keyFor("Notes", listOf("notes"))) // Libraries 2 skips "2" here too
    }

    @Test fun calculatedFieldsMatchLibraries2Kinds() {
        val buys = CollectionStarters.build("purchases")
        val total = buys.fields.first { it.type == FieldType.CALC }
        val p = Props.read("---\nprice: \$12.50\nquantity: 3\n---\n")
        assertEquals(37.5, FieldValues.number(p, total, buys, today)!!, 1e-9)
        assertEquals("$37.50", FieldValues.display(p, total, buys, today))
        assertNull(FieldValues.number(Props.read("---\nprice: 4\n---\n"), total, buys, today))

        val plants = CollectionStarters.build("plants")
        val since = plants.fields.first { it.type == FieldType.CALC }
        assertEquals("3 days", FieldValues.display(Props.read("---\nlast watered: 2026-12-15\n---\n"), since, plants, today))
        assertEquals("1 day", FieldValues.display(Props.read("---\nlast watered: 2026-12-17\n---\n"), since, plants, today))
    }

    @Test fun formulasHandleFieldsPrecedenceAndMissingValues() {
        val f = mapOf("Price" to 10.0, "Qty" to 3.0)
        assertEquals(32.0, Formula.eval("{Price} * {Qty} + 2", f::get)!!, 1e-9)
        assertEquals(50.0, Formula.eval("({Price} + 15) × 2", f::get)!!, 1e-9)
        assertNull(Formula.eval("{Missing} + 1", f::get))
        assertNull(Formula.eval("1 / 0", f::get))
        assertNull(Formula.eval("2 +", f::get))
    }

    @Test fun displayAndSortFollowFieldTypes() {
        val books = CollectionStarters.build("books")
        val rating = books.field("rating")!!
        val progress = books.field("progress")!!
        val p = Props.read("---\nrating: 4.5\nprogress: 40\nfinished on: 2025-03-09\ngenre: Fiction; Fantasy\n---\n")
        assertEquals("4.5/5", FieldValues.display(p, rating, books, today))
        assertEquals("40%", FieldValues.display(p, progress, books, today))
        assertEquals("Mar 9, 2025", FieldValues.display(p, books.field("finished on")!!, books, today))
        assertEquals(listOf("Fiction", "Fantasy"), FieldValues.choices(p, books.field("genre")!!))
        data class Item(val t: String, val md: String)
        val items = listOf(Item("A", "---\nrating: 3\n---\n"), Item("B", ""), Item("C", "---\nrating: 5\n---\n"))
        val sorted = FieldValues.sort(items, { Props.read(it.md) }, { it.t }, SortSpec(rating.id, descending = true), books)
        assertEquals(listOf("C", "A", "B"), sorted.map { it.t })
        // Choice order follows the field's options, not the alphabet.
        val status = books.field("status")!!
        val byStatus = FieldValues.sort(listOf(Item("x", "---\nstatus: Finished\n---\n"), Item("y", "---\nstatus: Want to read\n---\n")), { Props.read(it.md) }, { it.t }, SortSpec(status.id), books)
        assertEquals(listOf("y", "x"), byStatus.map { it.t })
    }
}
