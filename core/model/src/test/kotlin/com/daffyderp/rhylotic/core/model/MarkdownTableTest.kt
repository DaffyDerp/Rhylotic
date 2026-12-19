package com.daffyderp.rhylotic.core.model

import com.daffyderp.rhylotic.core.model.MarkdownTable.Align
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarkdownTableTest {
    private val note = """
        Before the table.

        | Chapter | Words | Status |
        |:--|--:|:-:|
        | One | 3200 | done |
        | Two | 1450 | draft |

        After.
    """.trimIndent()

    @Test fun findsTheTableAroundTheCursor() {
        val f = MarkdownTable.at(note, note.indexOf("1450"))!!
        assertEquals(listOf("Chapter", "Words", "Status"), f.table.rows[0])
        assertEquals(listOf(Align.Left, Align.Right, Align.Center), f.table.aligns)
        assertEquals(listOf("Two", "1450", "draft"), f.table.rows[2])
        assertEquals(note.indexOf("| Chapter"), f.start)
        assertEquals(note.indexOf("draft |") + "draft |".length, f.end)
        assertNull(MarkdownTable.at(note, 3))
        assertNull(MarkdownTable.at("a | b\nnot a divider", 1))
    }

    @Test fun rendersPaddedColumnsWithAlignment() {
        val f = MarkdownTable.at(note, note.indexOf("One"))!!
        assertEquals("""
            | Chapter | Words | Status |
            | :------ | ----: | :----: |
            | One     |  3200 |  done  |
            | Two     |  1450 | draft  |
        """.trimIndent(), f.table.render())
        // Rendered output parses back to the same table.
        assertEquals(f.table, MarkdownTable.at(f.table.render(), 0)!!.table)
    }

    @Test fun rowsAndColumnsChange() {
        val t = MarkdownTable.at(note, note.indexOf("One"))!!.table
        val more = t.addRow(after = 1).set(2, 0, "One and a half")
        assertEquals(listOf("One and a half", "", ""), more.rows[2])
        assertEquals(t, t.removeRow(0)) // the header stays
        assertEquals(listOf("Two", "1450", "draft"), t.moveRow(2, 1).rows[1])
        val col = t.addColumn(after = 0, header = "POV")
        assertEquals(listOf("Chapter", "POV", "Words", "Status"), col.rows[0])
        assertEquals(Align.None, col.aligns[1])
        assertEquals(listOf("Words", "Chapter", "Status"), t.moveColumn(0, 1).rows[0])
        assertEquals(listOf(Align.Right, Align.Left, Align.Center), t.moveColumn(0, 1).aligns)
        assertEquals(2, t.removeColumn(1).columns)
        assertEquals(t.align(0, Align.Right).aligns[0], Align.Right)
        val tiny = MarkdownTable.blank(1, 1)
        assertEquals(tiny, tiny.removeColumn(0))
        assertEquals(tiny, tiny.removeRow(1))
    }

    @Test fun pipesInCellsStayInTheirCell() {
        val t = MarkdownTable.blank(2, 1).set(1, 0, "either | or")
        val back = MarkdownTable.at(t.render(), 0)!!.table
        assertEquals("either \\| or", back.rows[1][0])
        assertEquals(2, back.columns)
    }

    @Test fun raggedRowsAreEvenedOut() {
        val t = MarkdownTable.parse(listOf("| a | b | c |", "|---|---|", "| 1 |", "| 1 | 2 | 3 | 4 |"))!!
        assertEquals(3, t.columns)
        assertEquals(listOf("1", "", ""), t.rows[1])
        assertEquals(listOf("1", "2", "3"), t.rows[2])
    }
}
