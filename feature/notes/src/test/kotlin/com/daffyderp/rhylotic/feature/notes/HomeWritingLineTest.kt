package com.daffyderp.rhylotic.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The home's one line about the writing so far: each figure keeps its words when the line wraps. */
class HomeWritingLineTest {
    @Test fun eachFigureKeepsItsWords() {
        val line = writingLine(412, 6, 2318)
        assertEquals("412 words today · 6-day streak · 2,318 this week", line.replace('\u00A0', ' '))
        // A narrow screen may break only around the dots, never between "2,318" and "this week".
        val segments = line.split(" · ")
        assertEquals(3, segments.size)
        assertTrue("no ordinary space inside a figure: $segments", segments.none { ' ' in it })
    }

    @Test fun nothingWrittenTeachesInstead() {
        assertTrue(writingLine(0, 0, 0).startsWith("No words yet this week."))
        assertEquals("1 word today · no streak yet · 1 this week", writingLine(1, 0, 1).replace('\u00A0', ' '))
    }
}
