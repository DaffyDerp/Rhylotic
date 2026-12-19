package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TagRenameTest {
    @Test fun inlineTagsRenameButNotInCodeOrHeadings() {
        val md = "# Plan\nSow #Garden beds, see #garden/herbs and #gardening.\n`#garden` stays\n```\n#garden\n```\nEnd #garden-"
        val out = Markdown.renameInlineTag(md, "garden", "allotment")
        assertEquals("# Plan\nSow #allotment beds, see #allotment/herbs and #gardening.\n`#garden` stays\n```\n#garden\n```\nEnd #allotment-", out)
        assertEquals(listOf("allotment", "allotment/herbs", "gardening"), Markdown.inlineTags(out))
        assertEquals(md, Markdown.renameInlineTag(md, "", "x"))
    }
}
