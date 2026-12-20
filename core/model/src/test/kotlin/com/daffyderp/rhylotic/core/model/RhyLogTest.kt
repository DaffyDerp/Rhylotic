package com.daffyderp.rhylotic.core.model

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RhyLogTest {
    @Before fun clean() { RhyLog.clear(); RhyLog.sink = null }
    @After fun after() { RhyLog.clear(); RhyLog.sink = null }

    @Test fun keepsTheLastTwoHundredLinesOldestFirst() {
        repeat(250) { RhyLog.i("Test", "line $it") }
        val lines = RhyLog.recent()
        assertEquals(RhyLog.CAPACITY, lines.size)
        assertTrue(lines.first().endsWith("I Test: line 50"))
        assertTrue(lines.last().endsWith("I Test: line 249"))
    }

    @Test fun anErrorKeepsItsKindButNotItsMessage() {
        RhyLog.e("Backup", "backup failed", IllegalStateException("could not write “Letters to Mara.md”"))
        val line = RhyLog.recent().single()
        assertTrue(line, line.contains("E Backup: backup failed (java.lang.IllegalStateException)"))
        assertFalse(line, line.contains("Mara"))
    }

    @Test fun eachLineAlsoGoesToTheSink() {
        val seen = mutableListOf<String>()
        RhyLog.sink = { level, tag, msg -> seen += "$level/$tag/$msg" }
        RhyLog.w("App", "low memory")
        assertEquals(listOf("W/App/low memory"), seen)
    }
}
