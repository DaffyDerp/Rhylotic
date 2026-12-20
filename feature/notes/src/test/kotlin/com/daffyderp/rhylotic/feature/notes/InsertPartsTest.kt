package com.daffyderp.rhylotic.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Insert menu's parts that don't need a screen: "/" detection, filtering, link cards, maths, the blocks Read gets. */
class InsertPartsTest {
    @Test fun slashAtTheStartOfALineOnly() {
        assertEquals(SlashCommand(0, ""), slashCommand(Edit("/", 1)))
        assertEquals(SlashCommand(6, "tab"), slashCommand(Edit("Hello\n/tab", 10)))
        assertEquals(SlashCommand(6, "link card"), slashCommand(Edit("Hello\n/link card", 16)))
        assertNull("not mid-line", slashCommand(Edit("and/or", 6)))
        assertNull("not a path", slashCommand(Edit("/usr/bin", 8)))
        assertNull("not with a selection", slashCommand(Edit("/tab", 1, 4)))
        assertNull("gone once the slash is", slashCommand(Edit("tab", 3)))
    }

    @Test fun filteringAsYouType() {
        assertEquals(InsertItem.entries, InsertItem.matching(""))
        assertEquals(listOf(InsertItem.TABLE), InsertItem.matching("tab"))
        assertTrue(InsertItem.SKETCH in InsertItem.matching("draw"))
        assertTrue(InsertItem.MATH in InsertItem.matching("latex"))
        assertEquals(listOf(InsertItem.LINK_CARD), InsertItem.matching("link c"))
        assertTrue(InsertItem.matching("zzz").isEmpty())
        assertTrue(InsertItem.DATE in InsertItem.matching("todays"))
    }

    @Test fun linkPreviewReadsTheHead() {
        val html = """<html><head><title>Fallback</title><meta property="og:title" content="Tide tables &amp; charts"><meta name="description" content="  When the water
            turns. "></head><body>x</body></html>"""
        assertEquals(LinkPreview.Preview("Tide tables & charts", "When the water turns."), LinkPreview.parse(html))
        assertEquals("Fallback", LinkPreview.parse("<title>Fallback</title>")!!.title)
        assertNull(LinkPreview.parse("<p>no title</p>"))
    }

    @Test fun linkCardsWithAndWithoutAPreview() {
        assertEquals("> [!link] [Tides](https://a.b/c)\n> Water.", LinkPreview.card("https://a.b/c", LinkPreview.Preview("Tides", "Water.")))
        assertEquals("offline: titled from the address", "> [!link] [example.com/page](https://example.com/page)", LinkPreview.card("https://example.com/page", null))
        assertEquals("https://example.com/x", LinkPreview.normalise(" example.com/x "))
        assertEquals("http://a.org", LinkPreview.normalise("http://a.org"))
        assertNull(LinkPreview.normalise("not an address"))
        assertNull(LinkPreview.normalise("word"))
        assertNull(LinkPreview.normalise("ftp://a.org"))
    }

    @Test fun mathIsTypesetOrRefused() {
        assertEquals("x2 + y2", MathText.typeset("x^2 + y^2")!!.text)
        assertEquals("α + β = γ", MathText.typeset("\\alpha + \\beta = \\gamma")!!.text)
        assertEquals("(a + b)\u2044c", MathText.typeset("\\frac{a+b}{c}")!!.text)
        assertEquals("√x", MathText.typeset("\\sqrt{x}")!!.text)
        val sup = MathText.typeset("e^{i\\pi}")!!
        assertTrue("a superscript is raised", sup.spanStyles.any { it.item.baselineShift != null && sup.text.substring(it.start, it.end) == "iπ" })
        assertNull("an unknown command falls back to the source", MathText.typeset("\\begin{matrix} a \\end{matrix}"))
        assertNull("unbalanced braces too", MathText.typeset("\\frac{a}{b"))
    }

    @Test fun readGetsMathTogglesAndLinkCards() {
        val blocks = parseBlocks("Before\n\n$$\nx^2\n$$\n\n> [!toggle]- Section\n> Hidden words.\n\n> [!link] [Tides](https://a.b)\n> Water.")
        assertEquals(MdBlock.Math("x^2"), blocks[1])
        val toggle = blocks[2] as MdBlock.Callout
        assertEquals(CalloutKind.Toggle, toggle.kind); assertEquals("-", toggle.fold); assertEquals("Section", toggle.title); assertEquals("Hidden words.", toggle.text)
        val card = blocks[3] as MdBlock.Callout
        assertEquals(CalloutKind.Link, card.kind); assertEquals("[Tides](https://a.b)", card.title)
        assertEquals(MdBlock.Math("a+b"), parseBlocks("\$\$a+b\$\$").single())
        assertNotNull(NoteHtml.bodyHtml("$$\nx^2\n$$").takeIf { it.contains("class=\"math\"") })
    }

    @Test fun attachmentsAreWrittenAsCaptureWritesThem() {
        assertEquals("![](att:p1)", InsertMarkdown.attachment(PickKind.IMAGE, "x.jpg", "image/jpeg", "p1"))
        assertEquals("[📎 Plan.pdf](att:f1)", InsertMarkdown.attachment(PickKind.FILE, "Plan.pdf", "application/pdf", "f1"))
        assertEquals("[🎙 Voice recording, 1:05](att:a1)", InsertMarkdown.recording("a1", 65_400))
    }
}
