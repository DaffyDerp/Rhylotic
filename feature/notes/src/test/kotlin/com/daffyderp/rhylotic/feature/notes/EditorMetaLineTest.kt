package com.daffyderp.rhylotic.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * The editor header's meta line: a number is bound to its unit with a no-break space (DESIGN §
 * typography), and each part holds together, so a wrapped line breaks only after a " · ".
 */
class EditorMetaLineTest {
    private val now = 1_750_000_000_000L
    private val body = List(102) { "word" }.joinToString(" ")

    @Test fun numbersAreBoundToTheirUnitsAndLinesBreakOnlyAtTheSeparator() {
        val line = metaLine(now - 2 * 3_600_000L, body, saved = true, now = now)
        assertEquals("Edited\u00A02h\u00A0ago\u00A0\u00A0·  102\u00A0words", line)
        // The only breakable spaces are the two after each dot.
        val breakable = line.indices.filter { line[it] == ' ' }
        assertEquals(listOf(line.indexOf('·') + 1, line.indexOf('·') + 2), breakable)
    }

    @Test fun everyPartHoldsTogether() {
        val long = List(1234) { "word" }.joinToString(" ")
        val line = metaLine(now - 5 * 60_000L, long, saved = false, now = now)
        for (part in line.split("  ")) assertFalse("“$part” has a breakable space", part.trim().contains(' '))
        assertEquals(listOf("Edited\u00A05m\u00A0ago\u00A0\u00A0·", "1,234\u00A0words\u00A0\u00A0·", "Saving…"), line.split("  ").filter { "min" !in it })
    }
}
