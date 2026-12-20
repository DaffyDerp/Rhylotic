package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommentAnchorTest {
    @Test fun findsTheNearestOccurrence() {
        val t = "the cat sat on the cat mat"
        assertEquals(4 until 7, CommentAnchor.locate(t, "cat", 2))
        assertEquals(19 until 22, CommentAnchor.locate(t, "cat", 18))
    }

    @Test fun followsWordsWhenTextIsInsertedBefore() {
        val before = "One line. The quiet field."
        val after = "A new opening sentence. " + before
        assertEquals(after.indexOf("quiet field") until after.indexOf("quiet field") + 11, CommentAnchor.locate(after, "quiet field", before.indexOf("quiet field")))
    }

    @Test fun theNearbySearchFindsWhatTheWholeTextSearchFinds() {
        val r = java.util.Random(7)
        repeat(3_000) {
            val text = buildString { repeat(r.nextInt(12_000)) { append("ab c".random(kotlin.random.Random(r.nextLong()))) } }
            val quote = buildString { repeat(1 + r.nextInt(3)) { append("abc".random(kotlin.random.Random(r.nextLong()))) } }
            val hint = r.nextInt(text.length + 40) - 20
            assertEquals("hint $hint in ${text.length}", CommentAnchor.everywhere(text, quote, hint), CommentAnchor.locate(text, quote, hint))
        }
    }

    @Test fun wordsNearTheirPlaceAreFoundWithoutReadingTheWholeNote() {
        // A 100k-word note with the comment's words near its start: found by looking around the hint.
        val note = "The quiet field. " + "words ".repeat(100_000) + "The quiet field."
        assertEquals(4 until 15, CommentAnchor.locate(note, "quiet field", 6))
        val start = System.nanoTime()
        repeat(1_000) { CommentAnchor.locate(note, "quiet field", 6) }
        val perCall = (System.nanoTime() - start) / 1_000
        assert(perCall < 200_000) { "each look took ${perCall / 1000} µs" }
    }

    @Test fun nearLooksOnlyAroundItsPlace() {
        val note = "The quiet field. " + "words ".repeat(10_000) + "The quiet field."
        assertEquals(4 until 15, CommentAnchor.near(note, "quiet field", 6))
        assertNull("words that moved far are not looked for through the whole note", CommentAnchor.near(note, "quiet field", note.length / 2))
        val before = CommentAnchor.wholeTextSearches.get()
        assertNull(CommentAnchor.near("Entirely new text.", "quiet field", 10))
        assertEquals(before, CommentAnchor.wholeTextSearches.get())
        assertEquals(4 until 15, CommentAnchor.locate(note, "quiet field", note.length / 3))
    }

    @Test fun rewrittenWordsDetach() {
        assertNull(CommentAnchor.locate("Entirely new text.", "quiet field", 10))
        assertNull(CommentAnchor.locate("anything", "", 0))
    }

    @Test fun quoteIsTheTrimmedSelectionOrTheWordAtTheCursor() {
        val t = "Moved the foxgloves to the shade."
        assertEquals("foxgloves" to 10, CommentAnchor.quoteFor(t, 9, 20))
        assertEquals("foxgloves" to 10, CommentAnchor.quoteFor(t, 13, 13))
        assertNull(CommentAnchor.quoteFor("   ", 1, 1))
        assertEquals(CommentAnchor.MAX_QUOTE, CommentAnchor.quoteFor("x".repeat(1000), 0, 1000)!!.first.length)
    }
}
