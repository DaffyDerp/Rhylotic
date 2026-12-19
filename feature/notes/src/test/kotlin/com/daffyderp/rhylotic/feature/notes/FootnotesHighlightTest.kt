package com.daffyderp.rhylotic.feature.notes

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FootnotesHighlightTest {
    private val md = """
        The bed was dug in March.[^dig] Foxgloves came later.[^fox]

        [^fox]: From the seed swap.
        [^dig]: With a borrowed spade,
          returned in April.
        [^spare]: Never referred to.
    """.trimIndent()

    @Test fun footnotesAreNumberedByFirstReference() {
        assertEquals(mapOf("dig" to 1, "fox" to 2), footnoteNumbers(md))
    }

    @Test fun definitionsGatherAtTheEndInOrder() {
        val blocks = parseBlocks(md)
        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is MdBlock.Paragraph)
        val notes = (blocks[1] as MdBlock.Footnotes).notes
        assertEquals(listOf(1, 2, 3), notes.map { it.first })
        assertEquals("With a borrowed spade, returned in April.", notes[0].third)
        assertEquals("spare", notes[2].second)
    }

    @Test fun referencesBecomeFiguresAndMarksAWash() {
        val t = inline("Dug[^dig] in ==March== now.", Color.Red, Color.Gray, {}, {}, markBg = Color.Yellow, footnotes = mapOf("dig" to 1))
        assertEquals("Dug1 in March now.", t.text)
        assertTrue(t.spanStyles.any { it.item.background == Color.Yellow && t.text.substring(it.start, it.end) == "March" })
        assertTrue(t.spanStyles.any { it.item.baselineShift != null && t.text.substring(it.start, it.end) == "1" })
    }

    @Test fun aNoteWithoutFootnotesIsUnchanged() {
        assertTrue(parseBlocks("Plain [link](https://a.b) and [x] text.").none { it is MdBlock.Footnotes })
    }

    @Test fun printedPagesCarryThemToo() {
        val html = NoteHtml.render("Bed", "Dug[^dig] in ==March==.\n\n[^dig]: With a spade.")
        assertTrue(html.contains("<sup class=\"fn\">1</sup>"))
        assertTrue(html.contains("<mark>March</mark>"))
        assertTrue(html.contains("<li value=\"1\">With a spade.</li>"))
    }
}
