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
