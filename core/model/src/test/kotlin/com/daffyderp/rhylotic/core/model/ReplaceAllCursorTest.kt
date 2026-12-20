package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** Replace all carries the cursor with the words it was among. */
class ReplaceAllCursorTest {
    private val t = "Hollis went below. Marit stayed. Hollis came up."

    @Test fun aCursorAfterReplacementsMovesByTheirChange() {
        val r = TextFind.replaceAll(t, "Hollis", "Trevanion", TextFind.Options(), cursor = t.indexOf("stayed"))
        assertEquals(2, r.count)
        assertEquals(r.text.indexOf("stayed"), r.cursor)
    }

    @Test fun aCursorInsideAMatchGoesAfterTheNewWords() {
        val r = TextFind.replaceAll(t, "Hollis", "Ed", TextFind.Options(), cursor = 3)
        assertEquals("Ed".length, r.cursor)
    }

    @Test fun regexReplacementsCountTheirOwnLength() {
        val r = TextFind.replaceAll("a1 b22 c333 end", "(\\d+)", "<$1$1>", TextFind.Options(regex = true), cursor = "a1 b22 c333 ".length)
        assertEquals("a<11> b<2222> c<333333> end", r.text)
        assertEquals(r.text.indexOf("end"), r.cursor)
    }

    @Test fun nothingFoundLeavesTheCursor() {
        assertEquals(TextFind.Replaced(t, 0, 7), TextFind.replaceAll(t, "Pascoe", "X", TextFind.Options(), cursor = 7))
    }
}
