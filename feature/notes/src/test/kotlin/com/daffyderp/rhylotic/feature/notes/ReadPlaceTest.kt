package com.daffyderp.rhylotic.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which of Read's blocks holds a place in the text, and back: the map behind keeping the writer's place. */
class ReadPlaceTest {
    private val md = "# Slack Water\n\nThe quay at ten.\nStill the quay.\n\n# Manifest\n\n- crates\n- oil\n- post\n\n> A log entry.\n\nShe read the list[^1].\n\n[^1]: A note."

    @Test fun eachPlaceFindsItsBlock() {
        val blocks = withoutRepeatedTitle(parseBlocks(md), "Slack Water")
        fun at(words: String) = blocks[ReadPlace.blockAt(md, "Slack Water", md.indexOf(words))]
        assertEquals(MdBlock.Paragraph("The quay at ten. Still the quay."), at("Still the quay"))
        assertEquals(MdBlock.Heading(1, "Manifest"), at("Manifest"))
        assertEquals("oil", (at("oil") as MdBlock.ListItem).text)
        assertEquals(MdBlock.Quote("A log entry."), at("A log entry"))
        assertEquals(MdBlock.Paragraph("She read the list[^1]."), at("She read"))
    }

    @Test fun eachBlockFindsWhereItBegins() {
        val blocks = withoutRepeatedTitle(parseBlocks(md), "Slack Water")
        for (i in blocks.indices) {
            if (blocks[i] is MdBlock.Footnotes) continue
            val at = ReadPlace.offsetOf(md, "Slack Water", i)
            assertEquals("block $i begins where it is found", i, ReadPlace.blockAt(md, "Slack Water", at))
        }
        assertEquals(md.indexOf("The quay"), ReadPlace.offsetOf(md, "Slack Water", 0))
        assertEquals(md.indexOf("- oil"), ReadPlace.offsetOf(md, "Slack Water", blocks.indexOfFirst { it is MdBlock.ListItem && it.text == "oil" }))
    }
}
