package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CollectionEditingTest {
    private val today = LocalDate.of(2026, 12, 18)
    private val books = CollectionStarters.build("books")
    private fun f(name: String) = books.fields.first { it.name == name }
    private fun p(vararg kv: Pair<String, Any>) = kv.associate { (k, v) -> k to (if (v is List<*>) PropValue.Many(v.map { it.toString() }) else PropValue.One(v.toString())) }

    @Test fun filtersFollowLibraries2Operators() {
        val status = books.fields.first { it.type == FieldType.CHOICE }
        val rating = books.fields.first { it.type == FieldType.RATING }
        val date = books.fields.first { it.type == FieldType.DATE }
        val item = p(status.key to "Reading", rating.key to 4, date.key to "2026-12-10")
        fun m(field: String, op: String, value: String? = null) = CollectionFilters.matches(item, "Dune", FilterSpec(field, op, value), books, today)
        assertTrue(m(status.id, "is", "reading")); assertFalse(m(status.id, "not", "Reading"))
        assertTrue(m(rating.id, "gte", "4")); assertFalse(m(rating.id, "gt", "4")); assertTrue(m(rating.id, "ne", "3"))
        assertTrue(m(date.id, "past", "30")); assertFalse(m(date.id, "next", "30")); assertTrue(m(date.id, "thisyear"))
        assertTrue(m(date.id, "on", "2026-12-10")); assertTrue(m(date.id, "before", "2026-12-11")); assertFalse(m(date.id, "after", "2026-12-10"))
        assertTrue(m("title", "contains", "un")); assertTrue(m("title", "is", "dune"))
        assertTrue(m(rating.id, "filled")); assertFalse(m(rating.id, "empty"))
        // A number filter on an empty value matches only "is not", as in Libraries 2.
        val blank = p()
        assertTrue(CollectionFilters.matches(blank, "x", FilterSpec(rating.id, "ne", "3"), books, today))
        assertFalse(CollectionFilters.matches(blank, "x", FilterSpec(rating.id, "lt", "3"), books, today))
    }

    @Test fun viewsApplyAllOrAnyAndSkipUnfinishedFilters() {
        val status = books.fields.first { it.type == FieldType.CHOICE }
        val rating = books.fields.first { it.type == FieldType.RATING }
        val items = listOf("A" to p(status.key to "Reading", rating.key to 5), "B" to p(status.key to "Finished", rating.key to 5), "C" to p(status.key to "Reading", rating.key to 2))
        val base = books.defaultView!!
        fun run(v: CollectionView) = CollectionFilters.apply(items, { it.second }, { it.first }, books, v, today).map { it.first }
        val both = listOf(FilterSpec(status.id, "is", "Reading"), FilterSpec(rating.id, "gte", "4"))
        assertEquals(listOf("A"), run(base.copy(filters = both)))
        assertEquals(listOf("A", "B", "C"), run(base.copy(filters = both, matchAny = true)))
        assertEquals(listOf("A", "B", "C"), run(base.copy(filters = listOf(FilterSpec(status.id, "is", "")))))
        assertEquals(listOf("A", "B", "C"), run(base.copy(filters = listOf(FilterSpec("gone", "is", "x")))))
        assertEquals("Rating is at least 4 stars", CollectionFilters.describe(books, FilterSpec(rating.id, "gte", "4"), today))
        assertEquals("${f("Finished on").name} in the last 30 days", CollectionFilters.describe(books, FilterSpec(f("Finished on").id, "past", "30"), today))
    }

    @Test fun totalsUseLibraries2Defaults() {
        val rating = books.fields.first { it.type == FieldType.RATING }
        val items = listOf(p(rating.key to 4), p(rating.key to 5), p())
        assertEquals("avg", CollectionTotals.defaultKind(rating))
        assertEquals("4.5★", CollectionTotals.value(items, { it }, rating, "avg", books, today))
        assertEquals("2 filled", CollectionTotals.value(items, { it }, rating, "filled", books, today))
        val (c, price) = CollectionEdits.addField(books, "Price", FieldType.MONEY)
        assertEquals("sum", CollectionTotals.defaultKind(price))
        assertEquals("$27.50", CollectionTotals.value(listOf(p(price.key to "12.50"), p(price.key to 15)), { it }, price, "sum", c, today))
        assertEquals("–", CollectionTotals.value(listOf(p()), { it }, price, "max", c, today))
        assertEquals(listOf("filled", "none"), CollectionTotals.kindsFor(books.fields.first { it.type == FieldType.TEXT }))
    }

    @Test fun editsKeepKeysAndCleanUpAfterThemselves() {
        val (c1, price) = CollectionEdits.addField(books, "Author", FieldType.TEXT)
        assertTrue(price.key != f("Author").key) // a second "Author" gets its own key
        assertTrue(price.id !in books.fields.map { it.id })
        val renamed = CollectionEdits.renameField(c1, price.id, "Co-author")
        assertEquals("Co-author", renamed.field(price.id)!!.name); assertEquals(price.key, renamed.field(price.id)!!.key)
        val moved = CollectionEdits.moveField(renamed, price.id, -100)
        assertEquals(price.id, moved.fields.first().id)
        // Removing the board's field clears it from every view, filters and totals included.
        val status = books.fields.first { it.type == FieldType.CHOICE }
        val withFilter = CollectionEdits.updateView(books, books.views.first().copy(filters = listOf(FilterSpec(status.id, "is", "Reading")), totals = mapOf(status.id to "filled")))
        val gone = CollectionEdits.removeField(withFilter, status.id)
        assertTrue(gone.views.all { it.board != status.id && it.filters.isEmpty() && status.id !in it.totals && it.visible?.contains(status.id) != true && it.sort.none { s -> s.field == status.id } })
        // Views: adding selects it; the last one can't be removed.
        val (c2, v) = CollectionEdits.addView(books, ViewType.BOARD, "By status")
        assertEquals(v.id, c2.view); assertEquals(status.id, v.board)
        var c3 = c2
        for (x in c2.views) c3 = CollectionEdits.removeView(c3, x.id)
        assertEquals(1, c3.views.size); assertEquals(c3.views.first().id, c3.view)
        assertNull(CollectionEdits.setOptions(books, status.id, listOf(ChoiceOption("A"), ChoiceOption("a"), ChoiceOption(" "))).field(status.id)!!.options.getOrNull(1))
    }
}
