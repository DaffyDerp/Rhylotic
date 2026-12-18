package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.model.Folder
import org.junit.Assert.assertEquals
import org.junit.Test

class HighlightTest {
    @Test fun prefixTermsMarkTheStartOfWords() {
        val text = "Garden plans: the gardener's garage"
        assertEquals(listOf(0 until 3, 18 until 21, 29 until 32), Highlight.termRanges(text, listOf("gar")))
        assertEquals(listOf(0 until 6, 18 until 24, 29 until 32), Highlight.termRanges(text, listOf("gar", "garden")))
    }

    @Test fun snippetMarkersBecomeRanges() {
        val (clean, ranges) = Highlight.markers("…moved the \u0001foxgloves\u0002 to \u0001shade\u0002…")
        assertEquals("…moved the foxgloves to shade…", clean)
        assertEquals(listOf("foxgloves", "shade"), ranges.map { clean.substring(it) })
    }

    @Test fun descendantsIncludeEveryLevel() {
        val f = listOf(Folder("a", "A", null, 0, 0), Folder("b", "B", "a", 0, 0), Folder("c", "C", "b", 0, 0), Folder("d", "D", null, 0, 0))
        assertEquals(setOf("a", "b", "c"), descendants("a", f))
    }
}
