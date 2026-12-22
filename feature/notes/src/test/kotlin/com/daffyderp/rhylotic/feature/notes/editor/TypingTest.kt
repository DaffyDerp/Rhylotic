package com.daffyderp.rhylotic.feature.notes.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TypingTest {
    /** Types [s] one character at a time through [Typing.smarten], as the editor does. */
    private fun type(s: String, start: String = "", inCode: Boolean = false): String {
        val b = StringBuilder(start)
        var cursor = b.length
        for (c in s) {
            b.insert(cursor, c); cursor++
            Typing.smarten(b, cursor, c, inCode)?.let { ch -> b.replace(ch.start, ch.end, ch.text); cursor = ch.cursor }
        }
        return b.toString()
    }

    @Test fun curlyQuotes() {
        assertEquals("\u201CHello,\u201D she said.", type("\"Hello,\" she said."))
        assertEquals("It\u2019s \u2018fine\u2019 (\u201Creally\u201D)", type("It's 'fine' (\"really\")"))
        assertEquals("\u201Cquoted\u201D\u2014and on", type("\"quoted\"--and on"))
    }

    @Test fun dashesAndEllipsis() {
        assertEquals("Wait\u2014what?", type("Wait--what?"))
        assertEquals("1990 \u2013 1995", type("1990 - 1995"))
        assertEquals("And then\u2026", type("And then..."))
        assertEquals("Go on\u2026 then", type("Go on... then"))
    }

    @Test fun listsRulesAndCodeAreLeftAlone() {
        assertEquals("- item", type("- item"))
        assertEquals("---", type("---"))
        assertEquals("  -- not a dash at line start", type("  -- not a dash at line start"))
        assertEquals("\"code\" -- ...", type("\"code\" -- ...", inCode = true))
    }

    @Test fun enterContinuesLists() {
        fun enter(text: String, cursor: Int = text.length) = Typing.enter(text, cursor)?.let { c -> text.substring(0, c.start) + c.text + text.substring(c.end) }
        assertEquals("- one\n- ", enter("- one"))
        assertEquals("  * one\n  * ", enter("  * one"))
        assertEquals("- [x] done\n- [ ] ", enter("- [x] done"))
        assertEquals("9. nine\n10. ", enter("9. nine"))
        assertEquals("3) three\n4) ", enter("3) three"))
        assertEquals("> quote\n> ", enter("> quote"))
        assertEquals("> - quoted\n> - ", enter("> - quoted"))
        assertNull(enter("plain"))
        // Enter on an empty item ends the list.
        assertEquals("- one\n", enter("- one\n- "))
        assertEquals("- [x] a\n", enter("- [x] a\n- [ ] "))
        // Enter in the middle of an item splits it.
        assertEquals("- ab\n- cd", Typing.enter("- abcd", 4)?.let { c -> "- abcd".substring(0, c.start) + c.text + "- abcd".substring(c.end) })
        // Enter inside the marker itself is an ordinary newline.
        assertNull(Typing.enter("- one", 1))
    }

    @Test fun enterLeavesClosingMarksOnTheirLine() {
        fun enter(before: String, after: String): String? = Typing.enter(before + after, before.length)?.let { c ->
            val t = (before + after).substring(0, c.start) + c.text + (before + after).substring(c.end)
            t.substring(0, c.cursor) + "|" + t.substring(c.cursor)
        }
        assertEquals("<u>low tide</u>\n|", enter("<u>low tide", "</u>"))
        assertEquals("<mark class=\"green\">boats</mark>\n|", enter("<mark class=\"green\">boats", "</mark>"))
        assertEquals("a **bold**\n|", enter("a **bold", "**"))
        assertEquals("***both***\n|", enter("***both", "***"))
        assertEquals("an *aside*\n|", enter("an *aside", "*"))
        assertEquals("<u>**x**</u>\n|", enter("<u>**x", "**</u>"))
        // A list goes on after them.
        assertEquals("- **nets**\n- |", enter("- **nets", "**"))
        // Before a mark that opens something, or with nothing open, Enter is an ordinary newline.
        assertNull(enter("then ", "**bold**"))
        assertNull(enter("done ", "</u>"))
        assertNull(enter("mid ", "word"))
    }

    @Test fun backspaceUndoesASmartReplacement() {
        assertEquals("\"", Typing.undoSmart("\u201C"))
        assertEquals("--", Typing.undoSmart("\u2014"))
        assertEquals("...", Typing.undoSmart("\u2026"))
        assertNull(Typing.undoSmart("a"))
    }
}
