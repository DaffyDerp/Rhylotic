package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PlainTextTest {
    @Test fun aNoteBecomesPlainWords() {
        val md = """
            ---
            remind: 2026-12-24 09:00
            ---
            # Harbour notes

            The **ferry** left at *six*, see [[Timetable|the table]] and [the port](https://port.example). ^ab12

            - Rope
            - [ ] Buy tar [due:: 2026-12-24]
            - [x] Paint the hull
            > Fair winds.

            ![map](att:pic1)

            ```
            **not bold**
            ```
            ---
            A footnote[^1] and ==marked== words with `code`.

            [^1]: From the harbour master.
        """.trimIndent()
        assertEquals(
            """
            Harbour notes

            The ferry left at six, see the table and the port (https://port.example).

            • Rope
            ☐ Buy tar
            ☑ Paint the hull
            Fair winds.

            [map]

            **not bold**
            ———
            A footnote[1] and marked words with code.

            [1] From the harbour master.
            """.trimIndent() + "\n",
            PlainText.of("Harbour notes", md),
        )
    }

    @Test fun linksToHeadingsAndEmbedsReadAsWords() {
        assertEquals("Notes › Tides and Seeds", PlainText.inline("[[Notes#Tides]] and ![[Seeds]]"))
        assertEquals("snake_case stays", PlainText.inline("snake_case stays"))
    }
}

class PreviewFrontMatterTest {
    @Test fun thePreviewLeavesFrontMatterOut() {
        assertEquals("Beans along the fence.", Markdown.preview("---\ncover: att:pic1\nremind: 2026-12-24 09:00\n---\nBeans along the fence."))
    }
}
