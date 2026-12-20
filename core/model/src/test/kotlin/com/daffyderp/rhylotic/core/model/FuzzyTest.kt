package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzyTest {
    private val titles = listOf("Chapter 12 — The storm", "Storm notes", "Characters", "History of the harbour", "The ferry", "Character: Ada")

    @Test fun lettersInOrderMatch() {
        assertTrue(Fuzzy.match("strm", "The storm") != null)
        assertNull(Fuzzy.match("mrts", "The storm"))
        assertEquals(listOf(4, 5, 6), Fuzzy.match("sto", "The storm")!!.positions)
    }

    @Test fun wordStartsAndRunsComeFirst() {
        val r = Fuzzy.rank("storm", titles) { it }.map { it.first }
        assertEquals("Storm notes", r[0]) // starts with it
        assertEquals("Chapter 12 — The storm", r[1])
        val c = Fuzzy.rank("char ada", titles) { it }.map { it.first }
        assertEquals("Character: Ada", c[0])
        val h = Fuzzy.rank("hh", titles) { it }.map { it.first }
        assertEquals("History of the harbour", h[0]) // two word starts
    }

    @Test fun emptyQueryKeepsOrderAndTiesStayStable() {
        assertEquals(titles, Fuzzy.rank("", titles) { it }.map { it.first })
        assertEquals(listOf("a1", "a2"), Fuzzy.rank("a", listOf("a1", "a2")) { it }.map { it.first })
    }
}
