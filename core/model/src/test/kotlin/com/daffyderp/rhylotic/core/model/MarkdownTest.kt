package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownTest {
    @Test fun wikiLinksHandleAliasesHeadingsAndCode() {
        val md = "See [[Garden Plans|the plans]] and [[Cat#Names]].\n```\n[[Ignored]]\n```\nAlso `[[nope]]` and [[garden plans]]."
        assertEquals(listOf("Garden Plans", "Cat"), Markdown.wikiLinks(md))
    }

    @Test fun inlineTagsSkipNumbersAndHeadings() {
        val md = "# Heading\nTagged #reading and #ideas/later, issue #12, url a.com/#frag"
        assertEquals(listOf("reading", "ideas/later"), Markdown.inlineTags(md))
    }

    @Test fun previewStripsMarkup() {
        assertEquals("Title A list item with link and Note", Markdown.preview("# Title\n- A **list** item with [link](http://x)\n- and [[Note]]"))
    }
}
