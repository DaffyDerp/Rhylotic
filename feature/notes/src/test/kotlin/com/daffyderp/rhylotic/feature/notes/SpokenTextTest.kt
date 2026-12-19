package com.daffyderp.rhylotic.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenTextTest {
    @Test fun marksAndLinksAreReadAsPlainWords() {
        assertEquals("Buy seeds", spokenText("**Buy** [[Seeds|seeds]]"))
        assertEquals("Order Digitalis seed", spokenText("Order *Digitalis* seed"))
        assertEquals("See Frost dates and the shop", spokenText("See [[Frost dates]] and [the shop](https://x.y)"))
    }
}
