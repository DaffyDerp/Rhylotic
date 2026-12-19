package com.daffyderp.rhylotic.core.model

import com.daffyderp.rhylotic.core.model.TextFind.Options
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FindReplaceTest {
    private val text = "The cat sat. Concatenate the CAT and the café."

    @Test fun plainIgnoresCaseAndAccents() {
        assertEquals(3, TextFind.matches(text, "cat", Options()).size) // cat, Concatenate's cat, CAT
        assertEquals(1, TextFind.matches(text, "cafe", Options()).size)
    }

    @Test fun matchCaseAndWholeWords() {
        assertEquals(listOf(4..6, 16..18), TextFind.matches(text, "cat", Options(matchCase = true)))
        assertEquals(listOf(4..6, 29..31), TextFind.matches(text, "cat", Options(wholeWord = true)))
        assertEquals(listOf(4..6), TextFind.matches(text, "cat", Options(matchCase = true, wholeWord = true)))
    }

    @Test fun regex() {
        assertEquals(listOf("cat", "sat"), TextFind.matches(text, "[cs]at\\b", Options(regex = true, matchCase = true)).map { text.substring(it) })
        assertEquals(0, TextFind.matches(text, "(", Options(regex = true)).size)
        assertNotNull(TextFind.regexError("("))
        assertNull(TextFind.regexError("a+b"))
    }

    @Test fun replaceOneAndAll() {
        val (one, cursor) = TextFind.replaceOne(text, "cat", "dog", Options(wholeWord = true), 1)!!
        assertEquals("The cat sat. Concatenate the dog and the café.", one)
        assertEquals(32, cursor)
        val (all, n) = TextFind.replaceAll(text, "cat", "dog", Options(wholeWord = true))
        assertEquals(2, n)
        assertEquals("The dog sat. Concatenate the dog and the café.", all)
    }

    @Test fun regexGroupsInTheReplacement() {
        val (out, n) = TextFind.replaceAll("2026-12-19 and 2027-01-02", "(\\d{4})-(\\d{2})-(\\d{2})", "$3/$2/$1", Options(regex = true))
        assertEquals("19/12/2026 and 02/01/2027", out)
        assertEquals(2, n)
        assertEquals("cost \$5", TextFind.replaceAll("cost X", "X", "\\$5", Options(regex = true)).first)
    }

    @Test fun nothingToReplace() {
        assertEquals(text to 0, TextFind.replaceAll(text, "zebra", "x", Options()))
        assertNull(TextFind.replaceOne(text, "zebra", "x", Options(), 0))
    }
}
