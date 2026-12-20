package com.daffyderp.rhylotic.feature.notes.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteWindowTest {
    private fun para(n: Int) = "Paragraph $n " + "words go on and on ".repeat(20).trim() + "."

    @Test fun windowsStartAndEndOnLinesAndParagraphs() {
        val doc = (0 until 200).joinToString("\n\n") { para(it) }
        val (a, b) = NoteWindow.around(doc, doc.length / 2, doc.length / 2, reach = 3_000)
        assertTrue(a > 0 && b < doc.length)
        assertEquals("starts a paragraph", "\n\n", doc.substring(a - 2, a))
        assertEquals("ends a paragraph", "\n\n", doc.substring(b, b + 2))
        assertTrue(a <= doc.length / 2 - 3_000 && b >= doc.length / 2 + 3_000)
    }

    @Test fun aWindowNeverStartsInsideACodeFence() {
        val code = (0 until 400).joinToString("\n") { "val x$it = $it" }
        val doc = para(1) + "\n\n```kotlin\n" + code + "\n```\n\n" + para(2)
        val fenceAt = doc.indexOf("```kotlin")
        // A start asked for in the middle of the code goes back to its opening fence.
        val s = NoteWindow.startAtOrBefore(doc, fenceAt + code.length / 2)
        assertEquals(fenceAt, s)
        assertFalse(NoteWindow.fenceOpenAt(doc, s))
        assertTrue(NoteWindow.fenceOpenAt(doc, doc.indexOf("val x200")))
        assertFalse(NoteWindow.fenceOpenAt(doc, doc.indexOf("Paragraph 2")))
        // Indented and tilde fences count too, as the live parser reads them.
        val t = "a\n  ~~~\nb\n~~~\nc"
        assertTrue(NoteWindow.fenceOpenAt(t, t.indexOf("b")))
        assertFalse(NoteWindow.fenceOpenAt(t, t.indexOf("c")))
    }

    @Test fun edgesOfTheNote() {
        val doc = "one\ntwo\nthree"
        assertEquals(0, NoteWindow.startAtOrBefore(doc, -5))
        assertEquals(doc.length, NoteWindow.endAtOrAfter(doc, doc.length + 5))
        assertEquals(4, NoteWindow.startAtOrBefore(doc, 6))
        assertEquals(7, NoteWindow.endAtOrAfter(doc, 5))
        // A start never passes its limit, even to reach a paragraph.
        assertTrue(NoteWindow.startAtOrBefore("a\n\nbb\ncc", 7, limit = 4) <= 4)
    }
}
