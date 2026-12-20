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
}
