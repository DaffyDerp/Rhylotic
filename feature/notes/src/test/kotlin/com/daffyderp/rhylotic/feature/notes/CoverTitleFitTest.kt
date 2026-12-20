package com.daffyderp.rhylotic.feature.notes

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverTitleFitTest {
    // A fake measurer: 10 px per character at 20 sp, in proportion to the size.
    private val width: (Pair<String, TextStyle>) -> Int = { (s, st) -> (s.length * 10 * st.fontSize.value / 20f).toInt() }
    private val style = TextStyle(fontSize = 20.sp, lineHeight = 24.sp)

    @Test fun aTitleThatFitsKeepsItsSize() = assertEquals(style, fitLongestWord("ON WRITING", style, 200, width))

    @Test fun theLongestWordDecidesTheSize() {
        val f = fitLongestWord("MIDDLEMARCH", style, 88, width) // 110 px at 20 sp into 88 px
        assertTrue("shrunk (${f.fontSize})", f.fontSize.value < 20f)
        assertTrue("the word now fits", width("MIDDLEMARCH" to f) <= 88)
        assertEquals("line height shrinks with it", f.fontSize.value * 24f / 20f, f.lineHeight.value, 0.01f)
    }

    @Test fun neverBelowFiftyFivePercent() = assertEquals(11f, fitLongestWord("ANTIDISESTABLISHMENTARIANISM", style, 40, width).fontSize.value, 0.01f)
}
