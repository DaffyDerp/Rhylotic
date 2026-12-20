package com.daffyderp.rhylotic.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    /** Wrapped, a line never ends (or starts) with the separator's dot: the line break takes its place. */
    @Test fun wrappedLinesBreakInPlaceOfTheDot() {
        val parts = metaParts(now - 2 * 3_600_000L, List(1234) { "word" }.joinToString(" "), saved = false, now = now)
        val width: (String) -> Int = { it.length }
        // Wide enough for everything: one line, as metaLine() gives it.
        assertEquals(metaLine(now - 2 * 3_600_000L, List(1234) { "word" }.joinToString(" "), saved = false, now = now), wrapMeta(parts, 200, width))
        // Narrow (large text): one part a line, no dots left at all.
        val narrow = wrapMeta(parts, 16, width)
        assertEquals(parts.joinToString("\n"), narrow)
        assertFalse(narrow.contains('·'))
        // In between: dots only inside lines.
        val mid = wrapMeta(parts, 30, width)
        for (line in mid.lines()) {
            assertFalse("“$line” ends with a dot", line.trimEnd().endsWith("·"))
            assertFalse("“$line” starts with a dot", line.trimStart().startsWith("·"))
            assertTrue("“$line” fits", line.length <= 30 || !line.contains('·'))
        }
        assertTrue("something shares a line", mid.contains('·'))
    }
}
