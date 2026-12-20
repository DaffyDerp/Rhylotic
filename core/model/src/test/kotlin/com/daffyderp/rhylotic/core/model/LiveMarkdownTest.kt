package com.daffyderp.rhylotic.core.model

import com.daffyderp.rhylotic.core.model.LiveMarkdown.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveMarkdownTest {
    private fun line(s: String, fence: Boolean = false) = LiveMarkdown.parseLine(s, fence)
    private fun LiveMarkdown.Line.text(s: String, k: Kind) = spans.filter { it.kind == k }.map { s.substring(it.start, it.end) }
    /** The line with its syntax characters removed: what live preview shows off the cursor line. */
    private fun shown(s: String): String {
        val l = line(s)
        val hidden = BooleanArray(s.length)
        l.syntax.forEach { r -> for (i in r) hidden[i] = true }
        return s.filterIndexed { i, _ -> !hidden[i] }
    }

    @Test fun headings() {
        val s = "## The north bed"
        val l = line(s)
        assertEquals(listOf("The north bed"), l.text(s, Kind.Heading))
        assertEquals(2, l.spans.single { it.kind == Kind.Heading }.level)
        assertEquals("The north bed", shown(s))
        assertTrue(line("#hashtag not heading").spans.none { it.kind == Kind.Heading })
        assertTrue(line("####### seven").spans.none { it.kind == Kind.Heading })
    }

    @Test fun emphasis() {
        val s = "Moved **the foxgloves** to *the shade* and ~~not~~ ==here=="
        val l = line(s)
        assertEquals(listOf("the foxgloves"), l.text(s, Kind.Bold))
        assertEquals(listOf("the shade"), l.text(s, Kind.Italic))
        assertEquals(listOf("not"), l.text(s, Kind.Strike))
        assertEquals(listOf("here"), l.text(s, Kind.Highlight))
        assertEquals("Moved the foxgloves to the shade and not here", shown(s))
    }

    @Test fun boldItalic() {
        val s = "a ***loud*** word"
        val l = line(s)
        assertEquals(listOf("loud"), l.text(s, Kind.Bold))
        assertEquals(listOf("loud"), l.text(s, Kind.Italic))
        assertEquals("a loud word", shown(s))
    }

    @Test fun lonelyDelimitersAreText() {
        for (s in listOf("2 * 3 * 4", "a ** b", "snake_case_name", "price: 5*", "**unclosed", "== nothing ==")) {
            assertEquals(s, s, shown(s))
        }
    }

    @Test fun underscoresNeedWordBoundaries() {
        val s = "an _aside_ and file_name_here"
        assertEquals(listOf("aside"), line(s).text(s, Kind.Italic))
    }

    @Test fun codeProtectsItsContents() {
        val s = "run `a **b** c` now"
        val l = line(s)
        assertEquals(listOf("a **b** c"), l.text(s, Kind.Code))
        assertTrue(l.spans.none { it.kind == Kind.Bold })
        assertEquals("run a **b** c now", shown(s))
    }

    @Test fun wikiLinksShowTheirLabel() {
        val s = "See [[Seed list]] and [[Frost dates|last frost]]."
        val l = line(s)
        assertEquals(listOf("Seed list", "last frost"), l.text(s, Kind.WikiLink))
        assertEquals(listOf("Seed list", "Frost dates"), l.spans.filter { it.kind == Kind.WikiLink }.map { it.extra })
        assertEquals("See Seed list and last frost.", shown(s))
    }

    @Test fun linksAndImages() {
        val s = "Read [the essay](https://example.org/a_b*c) then ![a fern](att:fern.jpg)"
        val l = line(s)
        assertEquals(listOf("the essay"), l.text(s, Kind.Link))
        assertEquals("https://example.org/a_b*c", l.spans.single { it.kind == Kind.Link }.extra)
        assertTrue("emphasis must not cut into a URL", l.spans.none { it.kind == Kind.Italic })
        assertEquals("att:fern.jpg", l.spans.single { it.kind == Kind.Image }.extra)
        assertEquals("Read the essay then ![a fern](att:fern.jpg)", shown(s))
    }

    @Test fun tags() {
        val s = "#garden and (#spring) but not a#b or # alone or #1"
        assertEquals(listOf("#garden", "#spring"), line(s).text(s, Kind.Tag))
    }

    @Test fun lists() {
        val t = "- [x] Turn the compost"
        line(t).spans.single { it.kind == Kind.Task }.let { assertEquals("x", it.extra); assertEquals("- [x] ", t.substring(it.start, it.end)) }
        assertEquals("", line("  * [ ] open").spans.single { it.kind == Kind.Task }.extra)
        assertEquals("-", line("- a bullet").spans.single { it.kind == Kind.Bullet }.extra)
        assertEquals("12.", line("12. twelfth").spans.single { it.kind == Kind.Bullet }.extra)
        assertEquals(listOf("bold"), line("- a **bold** item").let { l -> l.text("- a **bold** item", Kind.Bold) })
    }

    @Test fun quotesAndCallouts() {
        val q = "> The garden is a love song"
        line(q).let { l -> assertEquals(listOf("The garden is a love song"), l.text(q, Kind.Quote)); assertEquals("The garden is a love song", shown(q)) }
        val c = "> [!warning] Frost tonight"
        line(c).let { l ->
            assertEquals("warning", l.spans.single { it.kind == Kind.Callout }.extra)
            assertEquals("Frost tonight", shown(c))
        }
        val ql = "> - quoted item"
        assertTrue(line(ql).spans.any { it.kind == Kind.Quote } && line(ql).spans.any { it.kind == Kind.Bullet })
    }

    @Test fun footnotes() {
        val s = "As noted[^1] before."
        assertEquals(listOf("[^1]"), line(s).text(s, Kind.FootnoteRef))
        val d = "[^1]: The source."
        assertEquals(listOf("[^1]:"), line(d).text(d, Kind.FootnoteDef))
    }

    @Test fun rulesAndTables() {
        for (r in listOf("---", "***", "___", "- - -", " * * * ")) assertTrue(r, line(r).spans.single().kind == Kind.Rule)
        assertFalse(line("--").spans.any { it.kind == Kind.Rule })
        assertTrue(line("| Plant | Sown |").spans.any { it.kind == Kind.TableRow })
    }

    @Test fun fencesStopInlineParsing() {
        val doc = LiveMarkdown.parse("before **b**\n```kotlin\nval x = **y**\n```\nafter *i*")
        val kinds = doc.spans.map { it.kind }
        assertEquals(1, kinds.count { it == Kind.Bold })
        assertEquals(1, kinds.count { it == Kind.Italic })
        assertEquals(2, kinds.count { it == Kind.Fence })
        assertEquals(1, kinds.count { it == Kind.FenceBody })
    }

    @Test fun documentOffsets() {
        val text = "# Title\nSee [[Seed list]]"
        val doc = LiveMarkdown.parse(text)
        val link = doc.spans.single { it.kind == Kind.WikiLink }
        assertEquals("Seed list", text.substring(link.start, link.end))
        assertEquals(intArrayOf(0, 8).toList(), doc.lineStarts.toList())
    }

    @Test fun incrementalReparsesOnlyChangedLines() {
        val inc = LiveMarkdown.Incremental()
        val lines = List(2_000) { "Line $it with **bold** and [[link $it]]" }
        inc.update(lines.joinToString("\n"))
        val edited = lines.toMutableList().also { it[1000] = "Line 1000 *changed*" }
        val changed = inc.update(edited.joinToString("\n"))
        assertEquals(1000..1000, changed)
        assertEquals(Kind.Italic, inc.line(1000).spans.single().kind)
        val full = LiveMarkdown.parse(edited.joinToString("\n"))
        assertEquals(full.spans, inc.doc().spans)
        assertEquals(full.syntax, inc.doc().syntax)
    }

    @Test fun openingAFenceReparsesTheLinesAfterIt() {
        val inc = LiveMarkdown.Incremental()
        inc.update("a\n**b**\n*c*")
        val changed = inc.update("```\n**b**\n*c*")
        assertEquals(0..2, changed)
        assertTrue((0 until inc.lineCount).drop(1).all { inc.line(it).spans.single().kind == Kind.FenceBody })
        // and closing it again restores them
        inc.update("a\n**b**\n*c*")
        assertEquals(Kind.Bold, inc.line(1).spans.single().kind)
    }

    @Test fun incrementalMatchesAFullParseAfterRandomEdits() {
        val rnd = java.util.Random(7)
        val pieces = listOf("**b**", "*i*", "`c`", "[[L]]", "#tag", "```", "- [ ] t", "> q", "## h", "plain", "==hi==", "")
        var text = (0 until 60).joinToString("\n") { pieces[rnd.nextInt(pieces.size)] }
        val inc = LiveMarkdown.Incremental(); inc.update(text)
        repeat(300) {
            val ls = text.split('\n').toMutableList()
            when (rnd.nextInt(3)) {
                0 -> ls[rnd.nextInt(ls.size)] = pieces[rnd.nextInt(pieces.size)]
                1 -> ls.add(rnd.nextInt(ls.size + 1), pieces[rnd.nextInt(pieces.size)])
                else -> if (ls.size > 1) ls.removeAt(rnd.nextInt(ls.size))
            }
            text = ls.joinToString("\n")
            inc.update(text)
            val full = LiveMarkdown.parse(text)
            val got = inc.doc()
            assertEquals(full.spans, got.spans)
            assertEquals(full.syntax, got.syntax)
        }
    }

    @Test fun applyEditMatchesAFullParse() {
        val rnd = java.util.Random(11)
        val pieces = listOf("**b**", "*i*", "`c`", "[[L]]", "#tag", "```", "\n", "- [ ] t", "> q", "## h", "plain words", "==hi==", "x")
        var text = (0 until 40).joinToString("\n") { pieces[rnd.nextInt(pieces.size)] }
        val inc = LiveMarkdown.Incremental(); inc.update(text)
        repeat(600) {
            val at = rnd.nextInt(text.length + 1)
            val removed = if (rnd.nextBoolean()) 0 else rnd.nextInt(minOf(12, text.length - at) + 1)
            val ins = if (rnd.nextInt(3) == 0) "" else pieces[rnd.nextInt(pieces.size)]
            text = text.substring(0, at) + ins + text.substring(at + removed)
            inc.applyEdit(at, removed, ins, text)
            val full = LiveMarkdown.parse(text)
            val got = inc.doc()
            assertEquals("after edit $it", full.spans, got.spans)
            assertEquals(full.syntax, got.syntax)
            assertEquals(full.lineStarts.toList(), got.lineStarts.toList())
        }
    }

    @Test fun aHundredThousandWordsParseQuicklyAndEditsAreCheap() {
        val para = "The **foxgloves** went to the shade by the wall; see [[Seed list]] and *last frost* #garden. "
        val text = (0 until 9_000).joinToString("\n") { para.repeat(1) + "Line $it." } // ~ 150k words
        val inc = LiveMarkdown.Incremental()
        val t0 = System.nanoTime(); inc.update(text); val full = (System.nanoTime() - t0) / 1e6
        val edited = text.replaceFirst("Line 4500.", "Line 4500 edited.")
        val t1 = System.nanoTime(); val changed = inc.update(edited); val edit = (System.nanoTime() - t1) / 1e6
        assertEquals(4500..4500, changed)
        val at = edited.indexOf("Line 4500 edited.")
        val again = edited.substring(0, at) + "x" + edited.substring(at)
        val t2 = System.nanoTime(); inc.applyEdit(at, 0, "x", again); val local = (System.nanoTime() - t2) / 1e6
        assertTrue("a local edit took $local ms", local < 20)
        assertTrue("full parse took $full ms", full < 3_000)
        assertTrue("an edit took $edit ms", edit < 150)
    }

    @Test fun underlineAndColouredHighlightsAreHtmlPairs() {
        val s = "a <u>line</u> and <mark class=\"green\">green</mark> and ==gold== b"
        val l = line(s)
        assertEquals(listOf("line"), l.text(s, Kind.Underline))
        assertEquals(listOf("green", "gold"), l.text(s, Kind.Highlight))
        assertEquals(listOf("green", ""), l.spans.filter { it.kind == Kind.Highlight }.map { it.extra })
        assertEquals("the tags are syntax, folded off the cursor", "a line and green and gold b", shown(s))
        // Emphasis inside a pair still works; an unclosed tag is just text.
        val nested = "<u>**bold**</u>"
        assertEquals(listOf("bold"), line(nested).text(nested, Kind.Bold))
        assertEquals(emptyList<String>(), line("<u>open").text("<u>open", Kind.Underline))
        assertEquals(emptyList<String>(), line("`<u>x</u>`").text("`<u>x</u>`", Kind.Underline))
    }

    @Test fun aLineOfTwoDollarsIsAMathFence() {
        val doc = LiveMarkdown.parse("before\n\$\$\nx^2 + y\n\$\$\nafter")
        val kinds = doc.spans.map { it.kind }
        assertEquals(2, kinds.count { it == Kind.Fence })
        assertEquals(1, kinds.count { it == Kind.FenceBody })
        assertTrue("an inline \$\$x\$\$ is not a fence", line("costs \$\$5\$\$ more").spans.none { it.kind == Kind.Fence })
    }
}
