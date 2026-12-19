package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.system.measureTimeMillis

/** A 2,000-item collection: filtering, sorting and every table total stay well inside a frame budget's worth of work. */
class CollectionScaleTest {
    @Test fun twoThousandItemsFilterSortAndTotalQuickly() {
        val today = LocalDate.of(2026, 12, 18)
        val c0 = CollectionStarters.build("books")
        val (c, price) = CollectionEdits.addField(c0, "Price", FieldType.MONEY)
        val statuses = listOf("Want to read", "Reading", "Finished", "Stopped")
        val items = (0 until 2_000).map { i ->
            val body = "---\nstatus: ${statuses[i % 4]}\nrating: ${1 + i % 5}\npages: ${100 + i}\nprice: ${5 + i % 30}.99\nfinished on: 2026-${1 + i % 12}-${1 + i % 28}\ngenre: [Fantasy, Mystery]\n---\nNotes on book $i."
            "Book $i" to Props.read(body.replace(Regex("-(\\d)-"), "-0$1-").replace(Regex("-(\\d)\n"), "-0$1\n"))
        }
        val status = c.field("status")!!; val rating = c.field("rating")!!
        val view = c.views.first { it.type == ViewType.TABLE }.copy(
            filters = listOf(FilterSpec(status.id, "not", "Stopped"), FilterSpec(rating.id, "gte", "3"), FilterSpec("title", "contains", "1")),
            sort = listOf(SortSpec(price.id, descending = true)),
        )
        var shown = 0
        val ms = measureTimeMillis {
            repeat(3) {
                val filtered = CollectionFilters.apply(items, { it.second }, { it.first }, c, view, today)
                val sorted = FieldValues.sort(filtered, { it.second }, { it.first }, view.sort.first(), c)
                for (f in c.fields) CollectionTotals.value(sorted, { it.second }, f, CollectionTotals.kind(view, f), c, today)
                shown = sorted.size
            }
        } / 3
        println("CollectionScaleTest: $shown of 2000 shown, filter+sort+totals in $ms ms")
        assertTrue(shown in 1..1_999)
        assertTrue("took $ms ms", ms < 400)
    }
}
