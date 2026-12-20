package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.feature.notes.MarkdownEditing as M
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarkdownEditingTest {
    @Test fun boldWrapsUnwrapsAndInserts() {
        assertEquals(Edit("a **bold** c", 4, 8), M.wrap(Edit("a bold c", 2, 6), "**"))
        assertEquals(Edit("a bold c", 2, 6), M.wrap(Edit("a **bold** c", 4, 8), "**"))
        assertEquals(Edit("x ****", 4), M.wrap(Edit("x ", 2), "**"))
        assertEquals(Edit("a bold c", 2, 6), M.wrap(Edit("a **bold** c", 2, 10), "**"))
    }

    @Test fun listsToggleAndReplaceMarkersAcrossLines() {
        val two = Edit("eggs\nmilk", 0, 9)
        val bulleted = M.toggleList(two, "- ")
        assertEquals("- eggs\n- milk", bulleted.text)
        assertEquals("eggs\nmilk", M.toggleList(bulleted.copy(start = 0, end = bulleted.text.length), "- ").text)
        assertEquals("- [ ] eggs\n- [ ] milk", M.toggleList(bulleted.copy(start = 0, end = bulleted.text.length), "- [ ] ").text)
        assertEquals("  - [ ] nested", M.toggleList(Edit("  - nested", 5), "- [ ] ").text)
    }

    @Test fun headingCyclesOnTheCurrentLineOnly() {
        val e = Edit("intro\nTitle\nbody", 8)
        val h1 = M.cycleHeading(e); assertEquals("intro\n# Title\nbody", h1.text); assertEquals(10, h1.start)
        val h2 = M.cycleHeading(h1); assertEquals("intro\n## Title\nbody", h2.text)
        val h3 = M.cycleHeading(h2); val none = M.cycleHeading(h3)
        assertEquals("intro\nTitle\nbody", none.text); assertEquals(8, none.start)
    }

    @Test fun linkAndAutocomplete() {
        val opened = M.link(Edit("see ", 4))
        assertEquals(Edit("see [[]]", 6), opened)
        assertEquals("", M.linkQuery(opened))
        val typed = Edit("see [[Gar]]", 9)
        assertEquals("Gar", M.linkQuery(typed))
        assertEquals(Edit("see [[Garden plan]]", 19), M.completeLink(typed, "Garden plan"))
        // No closing brackets yet: they are added.
        assertEquals(Edit("x [[Seed list]] y", 15), M.completeLink(Edit("x [[se y", 6), "Seed list"))
        assertNull(M.linkQuery(Edit("done [[Note]] after", 19)))
    }

    @Test fun theLinkBeingTypedIsReadBackFromTheCursorOnly() {
        assertEquals("abc", M.linkQuery(Edit("x [[[abc", 8)))
        assertNull(M.linkQuery(Edit("[[a[b", 5)))
        assertNull("a link never spans lines", M.linkQuery(Edit("[[Note\nmore", 11)))
        assertNull(M.linkQuery(Edit("[[Note|label", 12)))
        assertNull(M.linkQuery(Edit("[[Note#part", 11)))
        // A 100,000-word note: the cursor near the end, after a `[[` early on that never closed.
        val long = "[[" + "word ".repeat(100_000)
        assertNull("only the last ${M.LINK_QUERY_REACH} characters are read", M.linkQuery(Edit(long, long.length)))
        val typing = long + "\nsee [[Gar"
        val t0 = System.nanoTime()
        repeat(10_000) { assertEquals("Gar", M.linkQuery(Edit(typing, typing.length))) }
        val each = (System.nanoTime() - t0) / 10_000
        assert(each < 50_000) { "each look took ${each / 1000} µs" }
        // Whole-note copies and a regex over them took milliseconds each: about 0.5 MB per keystroke.
    }

    @Test fun aPastedAddressCanBecomeALink() {
        val old = "See  for details"
        val new = "See https://www.example.com/seeds/ for details"
        val r = M.pastedUrl(old, new)!!
        org.junit.Assert.assertEquals("https://www.example.com/seeds/", new.substring(r))
        val e = M.linkifyPaste(Edit(new, r.last + 1), r)
        org.junit.Assert.assertEquals("See [example.com/seeds](https://www.example.com/seeds/) for details", e.text)
        org.junit.Assert.assertEquals("example.com/seeds", e.text.substring(e.start, e.end))
        // Typing, pasting words, or pasting inside link syntax doesn't count.
        org.junit.Assert.assertNull(M.pastedUrl("abc", "abcd"))
        org.junit.Assert.assertNull(M.pastedUrl("See ", "See some pasted words here"))
        org.junit.Assert.assertNull(M.pastedUrl("[a]()", "[a](https://example.com)"))
        org.junit.Assert.assertEquals("a.example.org/very/long/path/that/goes…", M.linkLabel("https://a.example.org/very/long/path/that/goes/on/and/on"))
    }
}
