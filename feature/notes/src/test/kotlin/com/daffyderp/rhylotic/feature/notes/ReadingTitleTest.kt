package com.daffyderp.rhylotic.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingTitleTest {
    private fun shown(md: String, title: String?) = withoutRepeatedTitle(parseBlocks(md), title)

    @Test fun everyHeadingLevelRepeatingTheTitleIsHidden() {
        for (level in 1..6) {
            val md = "#".repeat(level) + " The north bed\n\nFoxgloves along the wall."
            assertEquals(listOf(MdBlock.Paragraph("Foxgloves along the wall.")), shown(md, "The north bed"))
        }
    }

    @Test fun caseAndSurroundingSpaceDoNotMatter() {
        assertTrue(repeatsTitle("  the NORTH bed  ", "The north bed"))
        assertTrue(repeatsTitle("The north bed", "  the north   BED "))
    }

    @Test fun emphasisAndLinksAreIgnored() {
        assertTrue(repeatsTitle("**The north bed**", "The north bed"))
        assertTrue(repeatsTitle("*The* _north_ bed", "The north bed"))
        assertTrue(repeatsTitle("[[The north bed]]", "The north bed"))
        assertTrue(repeatsTitle("The `north` bed", "The north bed"))
    }

    @Test fun trailingPunctuationAndClosingHashesAreIgnored() {
        assertTrue(repeatsTitle("The north bed.", "The north bed"))
        assertTrue(repeatsTitle("The north bed!?", "The north bed"))
        assertTrue(repeatsTitle("The north bed…", "The north bed"))
        assertTrue(repeatsTitle("The north bed:", "The north bed."))
        assertTrue(repeatsTitle("The north bed ##", "The north bed"))
        assertTrue(shown("## The north bed ##\n\nText", "The north bed").none { it is MdBlock.Heading })
    }

    @Test fun differentTextStays() {
        assertFalse(repeatsTitle("The south bed", "The north bed"))
        assertFalse(repeatsTitle("The north bed, again", "The north bed"))
        assertFalse(repeatsTitle("North bed", "The north bed"))
        val md = "# Where\n\nNorth bed."
        assertEquals(parseBlocks(md), shown(md, "The north bed"))
    }

    @Test fun noHeadingChangesNothing() {
        val md = "The north bed is planted.\n\nMore."
        assertEquals(parseBlocks(md), shown(md, "The north bed"))
    }

    @Test fun aMatchingHeadingThatIsNotFirstStays() {
        val md = "A first paragraph.\n\n# The north bed\n\nText."
        assertEquals(parseBlocks(md), shown(md, "The north bed"))
    }

    @Test fun onlyTheOpeningHeadingIsHidden() {
        val md = "# The north bed\n\nText.\n\n# The north bed\n\nMore."
        val blocks = shown(md, "The north bed")
        assertEquals(MdBlock.Paragraph("Text."), blocks.first())
        assertEquals(1, blocks.count { it is MdBlock.Heading })
    }

    @Test fun frontMatterBeforeTheHeadingIsSkipped() {
        val md = "---\ncover: att:fern\n---\n# The north bed\n\nText."
        assertEquals(listOf(MdBlock.Paragraph("Text.")), shown(md, "The north bed"))
    }

    @Test fun anUntitledNoteHidesNothing() {
        val md = "# \n\nText."
        assertEquals(parseBlocks(md), shown(md, ""))
        val md2 = "# Notes\n\nText."
        assertEquals(parseBlocks(md2), shown(md2, ""))
        assertEquals(parseBlocks(md2), shown(md2, null))
        assertFalse(repeatsTitle("...", "!"))
    }
}
