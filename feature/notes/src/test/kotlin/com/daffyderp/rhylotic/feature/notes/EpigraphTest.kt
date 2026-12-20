package com.daffyderp.rhylotic.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Test

class EpigraphTest {
    @Test fun attributionOnItsOwnLine() =
        assertEquals("The sea has never been friendly to man." to "— Joseph Conrad", Epigraphs.split("The sea has never been friendly to man.\n— Joseph Conrad"))

    @Test fun attributionAfterADashOnTheSameLine() =
        assertEquals("Every draft is a map." to "— Anonymous", Epigraphs.split("Every draft is a map. — Anonymous"))

    @Test fun enDashAndDoubleHyphenCountToo() {
        assertEquals("— Woolf", Epigraphs.split("Words.\n– Woolf").second)
        assertEquals("— Woolf", Epigraphs.split("Words.\n-- Woolf").second)
    }

    @Test fun noAttributionLeavesTheQuoteAlone() {
        assertEquals("Just a quote, no author." to null, Epigraphs.split("Just a quote, no author."))
        // Dashes inside a sentence aren't an attribution.
        assertEquals(null, Epigraphs.split("The ferry — late again — left at six, and we watched it go").second)
        assertEquals(null, Epigraphs.split("She said it plainly — there would be no ferry until the storm had passed over the island").second)
    }
}
