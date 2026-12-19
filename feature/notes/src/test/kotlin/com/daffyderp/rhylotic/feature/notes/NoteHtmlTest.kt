package com.daffyderp.rhylotic.feature.notes

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteHtmlTest {
    private val body = "---\nstatus: Reading\n---\n## Plan\nSee [[Seed list]] and **foxgloves** <now>.\n- [x] Turn compost\n- [ ] Order *Digitalis*\n1. First\n> [!tip] Note\n> Water early\n| Plant | Sown |\n| --- | --- |\n| Fern | May |\n![fern](att:a1)\n![gone](att:missing)\n[🎙 Voice note](att:v1)"

    @Test fun rendersWhatTheNoteShows() {
        val html = NoteHtml.render("North <bed>", body) { id -> if (id == "a1") "data:image/png;base64,AAA" else null }
        assertTrue(html.contains("<h1 class=\"title\">North &lt;bed&gt;</h1>"))
        assertTrue(html.contains("<h3>Plan</h3>"))
        assertTrue(html.contains("<span class=\"wiki\">Seed list</span>"))
        assertTrue(html.contains("<strong>foxgloves</strong> &lt;now&gt;."))
        assertTrue(html.contains("<li style=\"margin-left:0px\" class=\"done\"><span class=\"box\">☑</span> Turn compost</li>"))
        assertTrue(html.contains("<em>Digitalis</em>"))
        assertTrue(html.contains("<ol><li"))
        assertTrue(html.contains("<aside class=\"callout tip\"><strong>Note</strong><p>Water early</p></aside>"))
        assertTrue(html.contains("<th>Plant</th>") && html.contains("<td>Fern</td>"))
        assertTrue(html.contains("<img src=\"data:image/png;base64,AAA\" alt=\"fern\">"))
        assertTrue(html.contains("<p class=\"missing\">[gone]</p>"))
        assertTrue(html.contains("🎙 Voice note"))
        assertFalse("front matter isn't printed", html.contains("status: Reading"))
    }
}
