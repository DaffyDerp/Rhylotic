package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.feature.notes.MarkdownEditing as M
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** The full format bar's tools as text edits: each acts on the selection or the line, and round-trips. */
class FormatBarEditingTest {
    @Test fun headingLevelsSetToggleAndReplace() {
        val e = Edit("intro\nTitle\nbody", 8)
        val h2 = M.heading(e, 2)
        assertEquals("intro\n## Title\nbody", h2.text)
        assertEquals("the cursor stays in the word", 11, h2.start)
        assertEquals("another level replaces it", "intro\n# Title\nbody", M.heading(h2, 1).text)
        assertEquals("the same level again takes it off", "intro\nTitle\nbody", M.heading(h2, 2).text)
        assertEquals("### a\n### b", M.heading(Edit("a\nb", 0, 3), 3).text)
    }

    @Test fun underlineWrapsAndUnwrapsAsHtml() {
        val u = M.wrapPair(Edit("a word b", 2, 6), "<u>", "</u>")
        assertEquals(Edit("a <u>word</u> b", 5, 9), u)
        assertEquals(Edit("a word b", 2, 6), M.wrapPair(u, "<u>", "</u>"))
        assertEquals("the tags selected with the words come off too", Edit("a word b", 2, 6), M.wrapPair(Edit("a <u>word</u> b", 2, 13), "<u>", "</u>"))
        assertEquals("no selection: an empty pair, the cursor inside", Edit("x <u></u>", 5), M.wrapPair(Edit("x ", 2), "<u>", "</u>"))
    }

    @Test fun highlightColoursSetChangeAndRemove() {
        val yellow = M.highlight(Edit("a word b", 2, 6), "yellow")
        assertEquals(Edit("a ==word== b", 4, 8), yellow)
        val green = M.highlight(yellow, "green")
        assertEquals(Edit("a <mark class=\"green\">word</mark> b", 22, 26), green)
        assertEquals("the same colour again takes it off", Edit("a word b", 2, 6), M.highlight(green, "green"))
        assertEquals("None takes it off", Edit("a word b", 2, 6), M.highlight(green, null))
        assertEquals("None on plain words changes nothing", Edit("a word b", 2, 6), M.highlight(Edit("a word b", 2, 6), null))
        val empty = M.highlight(Edit("x ", 2), "blue")
        assertEquals("x <mark class=\"blue\"></mark>", empty.text)
        assertEquals("the cursor between the marks", "x <mark class=\"blue\">".length, empty.start)
    }

    @Test fun strikeAndCodeWrap() {
        assertEquals("a ~~word~~ b", ToolbarAction.STRIKE.apply(Edit("a word b", 2, 6))!!.text)
        assertEquals("a `word` b", ToolbarAction.CODE.apply(Edit("a word b", 2, 6))!!.text)
    }

    @Test fun quoteToggles() {
        val q = M.toggleQuote(Edit("one\ntwo", 0, 7))
        assertEquals("> one\n> two", q.text)
        assertEquals("one\ntwo", M.toggleQuote(q.copy(start = 0, end = q.text.length)).text)
    }

    @Test fun numberedListNumbersInOrderAndTogglesOff() {
        val n = M.toggleNumbered(Edit("eggs\nmilk\nflour", 0, 15))
        assertEquals("1. eggs\n2. milk\n3. flour", n.text)
        assertEquals("eggs\nmilk\nflour", M.toggleNumbered(n.copy(start = 0, end = n.text.length)).text)
        assertEquals("bullets become numbers", "1. a\n2. b", M.toggleNumbered(Edit("- a\n- b", 0, 7)).text)
    }

    @Test fun indentAndOutdentEveryTouchedLine() {
        val i = M.indent(Edit("- a\n- b", 0, 7))
        assertEquals("  - a\n  - b", i.text)
        assertEquals("- a\n- b", M.outdent(i.copy(start = 0, end = i.text.length)).text)
        assertEquals("outdent at the margin leaves the line", "- a", M.outdent(Edit("- a", 1)).text)
        assertEquals("the cursor moves with its word", 5, M.indent(Edit("- abc", 3)).start)
    }

    @Test fun dividerGoesOnItsOwnLineWithTheCursorBelow() {
        val d = M.divider(Edit("First paragraph.", 16))
        assertEquals("First paragraph.\n\n---\n\n", d.text)
        assertEquals(d.text.length, d.start)
        val mid = M.divider(Edit("one\n\ntwo", 4))
        assertEquals("one\n\n---\n\ntwo", mid.text)
        assertEquals("typing goes on before the next paragraph", mid.text.indexOf("two"), mid.start)
    }

    @Test fun webLinkWrapsWordsOrAnAddress() {
        val w = M.webLink(Edit("see the map", 8, 11))
        assertEquals("see the [map](https://)", w.text)
        assertEquals("the cursor at the address", w.text.length - 1, w.start)
        val u = M.webLink(Edit("https://example.com/a", 0, 21))
        assertEquals("[example.com/a](https://example.com/a)", u.text)
        assertEquals(1, u.start)
    }

    @Test fun calloutCodeBlockAndMathAreBlocks() {
        val c = M.callout(Edit("Before.\nAfter.", 7))
        assertEquals("Before.\n\n> [!note] Note\n> \n\nAfter.", c.text)
        assertEquals("the title is selected to type over", "Note", c.text.substring(c.start, c.end))
        val withSel = M.callout(Edit("Mind the step.", 0, 14))
        assertEquals("> [!note] Note\n> Mind the step.", withSel.text)
        val code = M.codeBlock(Edit("x", 1))
        assertEquals("x\n\n```\n\n```", code.text)
        assertEquals("the cursor inside the fences", "x\n\n```\n".length, code.start)
        val math = M.mathBlock(Edit("", 0))
        assertEquals("$$\n\n$$", math.text)
        assertEquals(3, math.start)
    }

    @Test fun footnoteTakesTheNextNumberAndItsDefinitionGoesLast() {
        val f = M.footnote(Edit("A claim.[^1]\n\nMore.\n\n[^1]: Source.", 5))
        assertTrue(f.text.startsWith("A cla[^2]im."))
        assertTrue(f.text.endsWith("[^1]: Source.\n\n[^2]: "))
        assertEquals(f.text.length, f.start)
    }

    @Test fun timestampAndTodaysDate() {
        assertEquals("At 2026-12-20 14:05", M.timestamp(Edit("At ", 3), LocalDateTime.of(2026, 12, 20, 14, 5)).text)
        val d = M.todaysDate(Edit("", 0), LocalDate.of(2026, 12, 20))
        assertTrue(d.text, d.text.contains("2026") && d.text.contains("20"))
    }

    @Test fun makeTasksTurnsLinesAndBulletsIntoTasks() {
        assertEquals("- [ ] buy eggs\n- [ ] call Ann\n\n- [ ] done", M.makeTasks(Edit("buy eggs\n- call Ann\n\n- [ ] done", 0, 30)).text)
    }

    @Test fun everyToolHasALabelAndTableAndHighlightAreTheScreens() {
        for (a in ToolbarAction.entries) assertTrue(a.name, a.label.isNotBlank() && (a.icon != null || a.glyph != null))
        assertTrue("more than seven tools", ToolbarAction.entries.size > 7)
        assertNull(ToolbarAction.TABLE.apply(Edit("", 0)))
        assertNull(ToolbarAction.HIGHLIGHT.apply(Edit("", 0)))
        assertNotNull(ToolbarAction.DIVIDER.apply(Edit("", 0)))
    }

    /** On the emulator (journey 40) Numbered list on a fresh line did nothing: blank lines were skipped even when alone. */
    @Test fun aNumberedListStartsOnAnEmptyLine() {
        val e = M.toggleNumbered(Edit("tide\n", 5))
        assertEquals("tide\n1. ", e.text)
        assertEquals("the cursor after the number", 8, e.start)
        assertEquals("and again takes it off", "tide\n", M.toggleNumbered(e).text)
        assertEquals("blank lines between chosen lines stay blank", "1. a\n\n2. b", M.toggleNumbered(Edit("a\n\nb", 0, 4)).text)
    }

    /** On the emulator (journey 41) a sketch put in while the cursor stood in a formula landed inside the formula. */
    @Test fun aBlockPutInFromInsideAFormulaOrCodeGoesAfterIt() {
        val maths = "$$\nx^2\n$$"
        assertEquals("$maths\n\n![](att:a)", M.insertBlock(Edit(maths, 6), "![](att:a)").text)
        val code = "Before\n\n```kotlin\nval a\n```\n\nAfter"
        assertEquals("Before\n\n```kotlin\nval a\n```\n\n---\n\nAfter", M.insertBlock(Edit(code, code.indexOf("val")), "---").text)
        val line = "$$ x^2 $$\nwords"
        assertEquals("a formula on one line opens nothing", "$$ x^2 $$\nwords\n\n---", M.insertBlock(Edit(line, line.length), "---").text)
        assertEquals("before the opening mark is outside", "---\n\n$maths", M.insertBlock(Edit(maths, 0), "---").text)
    }
}
