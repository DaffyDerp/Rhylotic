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

class RenameLinksTest {
    @Test fun rewritesEveryLinkFormKeepingHeadingsAndAliases() {
        val md = "[[Old]] [[old|my alias]] [[Old#Part two]] [[ Old #h|a]] ![[Old]] [[Older]] [[Other]]"
        assertEquals(
            "[[New]] [[New|my alias]] [[New#Part two]] [[New#h|a]] ![[New]] [[Older]] [[Other]]",
            Markdown.renameLinks(md, "Old", "New"),
        )
    }

    @Test fun leavesLinksInsideCodeAlone() {
        val md = "see [[Old]]\n```\n[[Old]]\n```\nand `[[Old]]`"
        assertEquals("see [[New]]\n```\n[[Old]]\n```\nand `[[Old]]`", Markdown.renameLinks(md, "Old", "New"))
    }
}

class PreviewTest {
    @Test fun skipsAnOpeningHeadingThatRepeatsTheTitle() {
        assertEquals("Moved the foxgloves.", Markdown.preview("# The North Bed\nMoved the **foxgloves**.", title = "The north bed"))
        assertEquals("Other heading Body", Markdown.preview("# Other heading\nBody", title = "The north bed"))
    }
}
