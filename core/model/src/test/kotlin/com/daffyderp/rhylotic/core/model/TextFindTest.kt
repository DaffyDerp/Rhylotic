package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TextFindTest {
    @Test fun findsEveryPlaceIgnoringCaseAndAccents() {
        val t = "Café notes. The CAFE opens at nine; café au lait."
        val m = TextFind.matches(t, "cafe")
        assertEquals(listOf(0..3, 16..19, 36..39), m)
        assertEquals(listOf("Café", "CAFE", "café"), m.map { t.substring(it) })
        assertEquals(emptyList<IntRange>(), TextFind.matches(t, "   "))
        assertEquals(emptyList<IntRange>(), TextFind.matches(t, "tea"))
        // Non-overlapping, like every editor's find.
        assertEquals(listOf(0..1, 2..3), TextFind.matches("aaaa", "aa"))
    }

    @Test fun startsNearTheCursorAndCountsReadingTime() {
        val m = listOf(0..3, 16..19, 37..40)
        assertEquals(1, TextFind.nearest(m, 10)); assertEquals(0, TextFind.nearest(m, 50)); assertEquals(0, TextFind.nearest(m, 0))
        assertEquals(0, TextFind.readingMinutes(0)); assertEquals(1, TextFind.readingMinutes(40)); assertEquals(5, TextFind.readingMinutes(1000))
    }
}
