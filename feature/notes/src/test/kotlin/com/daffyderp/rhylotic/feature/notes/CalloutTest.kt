package com.daffyderp.rhylotic.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Test

class CalloutTest {
    @Test fun calloutsBecomeCards() {
        val b = parseBlocks("> [!tip] Decisions\n> What was agreed,\n> and who it affects.\n\nAfter")
        assertEquals(MdBlock.Callout(CalloutKind.Tip, "Decisions", "What was agreed, and who it affects."), b[0])
        assertEquals(MdBlock.Paragraph("After"), b[1])
    }

    @Test fun calloutWithoutTitleUsesItsKind() {
        assertEquals(MdBlock.Callout(CalloutKind.Warning, "Warning", "Careful"), parseBlocks("> [!warning]\n> Careful")[0])
        assertEquals(CalloutKind.Note, (parseBlocks("> [!abstract]- Folded\n> x")[0] as MdBlock.Callout).kind)
    }

    @Test fun plainQuotesJoinLinesAndKeepParagraphs() {
        assertEquals(MdBlock.Quote("one two\n\nthree"), parseBlocks("> one\n> two\n>\n> three")[0])
    }
}
