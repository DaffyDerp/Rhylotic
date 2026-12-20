package com.daffyderp.rhylotic.feature.notes.dictionary

import com.daffyderp.rhylotic.feature.notes.lookUpRange
import com.daffyderp.rhylotic.feature.notes.matchCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LookUpRangeTest {
    private fun picked(text: String, sel: String): String? {
        val a = text.indexOf(sel)
        return lookUpRange(text, a, a + sel.length)?.let { text.substring(it) }
    }

    @Test fun theWordWithoutWhatSurroundsIt() {
        assertEquals("Happy", picked("She was Happy, at last.", "Happy, "))
        assertEquals("harbour", picked("The harbour's wall.", "harbour's"))
        assertEquals("ice cream", picked("Some “ice cream”!", "“ice cream”!"))
        // Part of a word grows to the whole word.
        assertEquals("harbour", picked("The harbour wall.", "arbo"))
        assertNull(picked("A -- B", " -- "))
    }

    @Test fun synonymsTakeTheWordsCapitals() {
        assertEquals("Glad", matchCase("Happy", "glad"))
        assertEquals("GLAD", matchCase("HAPPY", "glad"))
        assertEquals("glad", matchCase("happy", "glad"))
        assertEquals("DNA", matchCase("gene", "DNA"))
    }
}
