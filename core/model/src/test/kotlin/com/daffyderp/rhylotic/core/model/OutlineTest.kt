package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OutlineTest {
    private val doc = """
        Preface text.
        # One
        a
        ## One.1
        b
        # Two
        c
        ## Two.1
        d
        ## Two.2
        e
    """.trimIndent()

    @Test fun headingsAndSectionEnds() {
        val hs = Outline.headings(doc)
        assertEquals(listOf("One", "One.1", "Two", "Two.1", "Two.2"), hs.map { it.title })
        assertEquals(listOf(1, 2, 1, 2, 2), hs.map { it.level })
        // "One" runs up to "# Two", taking its subsection along.
        assertEquals(doc.indexOf("# Two"), hs[0].end)
        assertEquals(doc.length, hs[2].end)
        assertEquals(doc.indexOf("## Two.2"), hs[3].end)
    }

    @Test fun fencedHashesAreNotHeadings() {
        val t = "# Real\n```\n# not a heading\n```\n~~~\n## nor this\n~~~\n## Also real"
        assertEquals(listOf("Real", "Also real"), Outline.headings(t).map { it.title })
    }

    @Test fun closingHashesAndSpacesAreTrimmed() {
        assertEquals("Title", Outline.headings("## Title ##").single().title)
        assertEquals(emptyList<Outline.Heading>(), Outline.headings("#nospace\n####### seven"))
    }

    @Test fun movingAChapterCarriesItsScenes() {
        val moved = Outline.move(doc, index = 2, before = 0)!!
        assertEquals("""
            Preface text.
            # Two
            c
            ## Two.1
            d
            ## Two.2
            e
            # One
            a
            ## One.1
            b
        """.trimIndent(), moved.text)
        assertEquals(moved.text.indexOf("# Two"), moved.start)
    }

    @Test fun movingToTheEndAndIntoItselfIsRefused() {
        val end = Outline.move(doc, 0, Outline.headings(doc).size)!!
        assertEquals(listOf("Two", "Two.1", "Two.2", "One", "One.1"), Outline.headings(end.text).map { it.title })
        assertEquals(false, end.text.endsWith("\n"))
        // Dropping a section on itself or inside its own subtree changes nothing.
        assertNull(Outline.move(doc, 0, 0))
        assertNull(Outline.move(doc, 0, 1))
        assertNull(Outline.move(doc, 0, 2))
    }

    @Test fun moveUpAndDownStayAmongSiblings() {
        val down = Outline.moveDown(doc, 3)!!
        assertEquals(listOf("One", "One.1", "Two", "Two.2", "Two.1"), Outline.headings(down.text).map { it.title })
        assertEquals(down.text.indexOf("## Two.1"), down.start)
        val up = Outline.moveUp(down.text, 4)!!
        assertEquals(doc, up.text)
        assertEquals(doc.indexOf("## Two.1"), up.start)
        // The first child has no sibling above it, the last none below.
        assertNull(Outline.moveUp(doc, 3))
        assertNull(Outline.moveDown(doc, 4))
        assertNull(Outline.moveUp(doc, 0))
    }

    @Test fun preambleNeverMovesAndTextIsKept() {
        val moved = Outline.moveUp(doc, 2)!!
        assert(moved.text.startsWith("Preface text.\n# Two"))
        assertEquals(doc.lines().sorted(), moved.text.lines().sorted())
    }

    @Test fun headingAtFindsTheSectionUnderTheCursor() {
        val hs = Outline.headings(doc)
        assertNull(Outline.headingAt(hs, 3))
        assertEquals(1, Outline.headingAt(hs, doc.indexOf("b")))
        assertEquals(4, Outline.headingAt(hs, doc.length))
    }
}
