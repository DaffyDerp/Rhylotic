package com.daffyderp.rhylotic.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Test

class SelectionAndInfoTest {
    @Test fun copyAsMarkdownTakesInTheMarksOfWhatItCutsInto() {
        val t = "Buy **fresh** bread and [[Harbour]] rope"
        // The visible words "fresh bread" (selection inside the bold's marks): the marks come too.
        assertEquals("**fresh** bread", MarkdownEditing.markdownOf(t, t.indexOf("fresh"), t.indexOf(" and")))
        assertEquals("[[Harbour]]", MarkdownEditing.markdownOf(t, t.indexOf("Harbour"), t.indexOf("Harbour") + 7))
        assertEquals("plain words stay as they are", "Buy", MarkdownEditing.markdownOf(t, 0, 3))
        val u = "a <u>line</u> b"
        assertEquals("<u>line</u>", MarkdownEditing.markdownOf(u, u.indexOf("line"), u.indexOf("line") + 4))
    }

    @Test fun noteFactsCountLinksFilesAndTags() {
        val body = "---\ngoal: 10\n---\n# Boats\nSee [[Tides]] and [[Nets|the nets]]. #harbour\n\n![](att:p1)\n[📎 Plan.pdf](att:f1)\n![](att:p1)"
        val f = NoteFacts.of(body, listOf("Work"))
        assertEquals(listOf("Tides", "Nets"), f.linksOut)
        assertEquals(listOf("p1", "f1"), f.attachmentIds)
        assertEquals(listOf("Work", "harbour"), f.tags)
        assertEquals(1, f.readingMinutes)
        assertEquals("front matter is not counted", false, body.removePrefix("---\ngoal: 10\n---\n").length < f.characters)
        assertEquals(0, NoteFacts.of("", emptyList()).readingMinutes)
        assertEquals(5, NoteFacts.of("word ".repeat(1150), emptyList()).readingMinutes)
        assertEquals("a sketch's strokes are not listed", listOf("s1"), NoteFacts.of("![](att:s1) att:s1.strokes", emptyList()).attachmentIds)
    }

    @Test fun sizes() {
        assertEquals("812 bytes", sizeLabel(812))
        assertEquals("340 KB", sizeLabel(340_200))
        assertEquals("1.2 MB", sizeLabel(1_200_000))
    }
}
