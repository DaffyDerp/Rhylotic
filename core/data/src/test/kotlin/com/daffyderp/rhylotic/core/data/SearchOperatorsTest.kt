package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.data.ParsedSearch.Has
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchOperatorsTest {
    private val today = LocalDate.of(2026, 12, 19)
    private fun parse(s: String) = SearchOperators.parse(s, today)

    @Test fun plainWordsStayText() {
        val p = parse("lighthouse keeper")
        assertEquals("lighthouse keeper", p.text)
        assertFalse(p.hasFilters)
        assertEquals("lighthouse* keeper*", p.match())
    }

    @Test fun tagsByOperatorOrHash() {
        val p = parse("tag:novel #research -tag:old -#draft storm")
        assertEquals(listOf("novel", "research"), p.tags)
        assertEquals(listOf("old", "draft"), p.notTags)
        assertEquals("storm", p.text)
    }

    @Test fun quotedFolderHoldsSpaces() {
        val p = parse("folder:\"Novel drafts\" in:Letters")
        assertEquals(listOf("Novel drafts", "Letters"), p.folders)
        assertEquals("", p.text)
        assertTrue(p.hasFilters)
        assertNull(p.match())
    }

    @Test fun titleWordsSearchTheTitleColumn() {
        val p = parse("title:chapter rain")
        assertEquals("rain* title:chapter*", p.match())
    }

    @Test fun minusLeavesOutWordsAndPhrases() {
        val p = parse("sea -storm -\"tall ships\"")
        assertEquals(listOf("storm", "tall ships"), p.exclude)
        assertEquals("sea", p.text)
    }

    @Test fun hasAndIs() {
        val p = parse("has:task has:images is:pinned is:locked has:comment has:link has:done")
        assertEquals(setOf(Has.TASK, Has.IMAGE, Has.COMMENT, Has.LINK, Has.DONE), p.has)
        assertTrue(p.pinned); assertTrue(p.locked)
    }

    @Test fun dates() {
        assertEquals(LocalDate.of(2026, 12, 1), parse("before:2026-12-01").before)
        assertEquals(LocalDate.of(2026, 11, 30), parse("after:2026-11-30").after)
        val on = parse("on:yesterday")
        assertEquals(LocalDate.of(2026, 12, 18), on.after)
        assertEquals(LocalDate.of(2026, 12, 19), on.before)
        assertEquals(today, parse("since:today").after)
        val r = on.editedRange(ZoneOffset.UTC)
        assertEquals(LocalDate.of(2026, 12, 18).atStartOfDay().toEpochSecond(ZoneOffset.UTC) * 1000, r.first)
        assertEquals(LocalDate.of(2026, 12, 19).atStartOfDay().toEpochSecond(ZoneOffset.UTC) * 1000 - 1, r.last)
    }

    @Test fun unknownOperatorsAndBadValuesStayAsText() {
        assertEquals("meet at 10:30", parse("meet at 10:30").text)
        assertEquals("note:thing", parse("note:thing").text)
        assertEquals("before:someday", parse("before:someday").text)
        assertEquals("has:wings", parse("has:wings").text)
        assertNull(parse("before:someday").before)
    }

    @Test fun strayPunctuationIsSafe() {
        val p = parse("- # \" tag: -")
        assertTrue(p.tags.isEmpty())
        // Whatever is left must still make a valid (or no) MATCH.
        p.match()?.let { assertFalse(it.contains("\"\"")) }
    }

    @Test fun labelsReadAsPlainWords() {
        assertEquals(
            listOf("#novel", "not #old", "in Letters", "title: rain", "without “storm”", "open tasks", "pinned", "edited 2026-12-18"),
            parse("tag:novel -tag:old in:Letters title:rain -storm has:task is:pinned on:yesterday").labels(),
        )
    }

    @Test fun operatorsKnowWhereTheyWereTyped() {
        val input = "storm tag:novel folder:\"Novel drafts\" -ending on:yesterday"
        val p = parse(input)
        assertEquals(listOf("#novel", "in Novel drafts", "without “ending”", "edited 2026-12-18"), p.operators.map { it.label })
        assertEquals("storm folder:\"Novel drafts\" -ending on:yesterday", p.without(input, 0))
        assertEquals("storm tag:novel -ending on:yesterday", p.without(input, 1))
        assertEquals(input, p.without(input, 9))
    }

    @Test fun emptyInput() {
        assertTrue(parse("   ").isEmpty)
        assertFalse(parse("is:pinned").isEmpty)
    }
}
