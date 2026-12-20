package com.daffyderp.rhylotic.core.model

import com.daffyderp.rhylotic.core.model.TextFind.Options
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import com.daffyderp.rhylotic.core.model.TextFind.Found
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

    /** Whole words are found in the search itself: thousands of hits inside words first can't hide the real ones. */
    @Test fun wholeWordsAreNotLostBehindHitsInsideWords() {
        val inside = List(12_000) { "concatenate" }.joinToString(" ")
        val text = "$inside cat, Cat and CAT."
        for (o in listOf(Options(wholeWord = true), Options(wholeWord = true, matchCase = true), Options(wholeWord = true, regex = true))) {
            val m = TextFind.matches(text, "cat", o, limit = 10)
            val want = if (o.matchCase) 1 else 3
            assertEquals("$o", want, m.size)
            m.forEach { assertEquals("cat", text.substring(it).lowercase()) }
        }
        assertEquals(3, TextFind.replaceAll(text, "cat", "dog", Options(wholeWord = true)).second)
        // A regex with alternatives: the whole-word one wins over a shorter one inside the word.
        assertEquals(listOf(0..2), TextFind.matches("cat", "ca|cat", Options(wholeWord = true, regex = true)))
        assertEquals("dog", TextFind.replaceAll("cat", "ca|cat", "dog", Options(wholeWord = true, regex = true)).first)
    }

    /** A catastrophic pattern gives up within its budget and says so, instead of freezing the editor. */
    @Test fun catastrophicRegexReturnsWithinTheBudget() {
        // (a+)+b is the classic; the JVM's regex memoises that one, so these two stand in for it here.
        val text = "a".repeat(60) + "!"
        val t0 = System.nanoTime()
        val found = TextFind.find(text, "(.*a){30}", Options(regex = true), budgetMs = 200)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertEquals("Pattern too slow", found.error)
        assertEquals(emptyList<IntRange>(), found.matches)
        assertTrue("took $ms ms", ms < 1_000)
        val t1 = System.nanoTime()
        try { TextFind.replaceAll(text, "((a+)\\2?)+b", "x", Options(regex = true), deadline = System.nanoTime() + 200_000_000); fail("should give up") } catch (e: TextFind.TooSlow) {}
        assertTrue((System.nanoTime() - t1) / 1_000_000 < 1_000)
        // Ordinary patterns are unaffected, and a bad one still says what's wrong.
        assertEquals(Found(listOf(4..6, 29..31)), TextFind.find(this.text, "cat", Options(wholeWord = true)))
        assertEquals(2, TextFind.find(this.text, "\\bcat\\b", Options(regex = true)).matches.size)
        assertNotNull(TextFind.find(this.text, "(", Options(regex = true)).error)
    }
}
