package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MentionsTest {
    @Test fun wholeWordsOutsideLinksAndCode() {
        val body = "Ada met Tom at the harbour. [[Ada]] waved. `Ada` is code. Adam is not Ada! See https://x.org/Ada too."
        val found = Mentions.find(body, "Ada")
        assertEquals(listOf("Ada", "Ada"), found.map { body.substring(it.first, it.last + 1) })
        assertEquals(listOf(0, body.indexOf("Ada!")), found.map { it.first })
    }

    @Test fun anyCaseAndMultiWordTitles() {
        val body = "We sailed past the north bed and The North Bed again."
        assertEquals(2, Mentions.find(body, "The north bed").size)
        assertEquals(2, Mentions.find(body, "north bed").size)
    }

    @Test fun linkingKeepsTheWordsAsWritten() {
        val body = "Tell ada about the ferry."
        val r = Mentions.find(body, "Ada").single()
        assertEquals("Tell [[Ada|ada]] about the ferry.", Mentions.link(body, r, "Ada"))
        val exact = "Tell Ada."
        assertEquals("Tell [[Ada]].", Mentions.link(exact, Mentions.find(exact, "Ada").single(), "Ada"))
    }

    @Test fun fencedCodeIsSkippedAndContextIsTheSentence() {
        val body = "First line.\n```\nAda in code\n```\nThen the storm came. Ada closed the shutters. Later."
        val r = Mentions.find(body, "Ada").single()
        assertEquals("Ada closed the shutters.", Mentions.context(body, r))
    }
}
