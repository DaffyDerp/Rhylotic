package com.daffyderp.rhylotic.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Test

class TaskToggleTest {
    private val md = """
        ---
        title: Plan
        todo:
        - [ ] front matter, not a task
        ---
        - [ ] first
        ```
        - [ ] inside code, not a task
        ```
        1. [x] second
          - [ ] nested third
    """.trimIndent()

    private fun tasks(src: String) = parseBlocks(src).filterIsInstance<MdBlock.ListItem>().filter { it.checked != null }

    @Test fun onlyRealTasksAreRendered() {
        assertEquals(listOf("first", "second", "nested third"), tasks(md).map { it.text })
    }

    @Test fun eachRenderedCheckboxTogglesExactlyItself() {
        val before = tasks(md)
        before.forEachIndexed { i, task ->
            val after = tasks(toggleTaskAtLine(md, task.line))
            after.forEachIndexed { j, t ->
                val expected = if (i == j) !before[j].checked!! else before[j].checked
                assertEquals("toggling #$i, checking #$j", expected, t.checked)
            }
        }
    }

    @Test fun codeAndFrontMatterAreUntouched() {
        val out = toggleTaskAtLine(md, tasks(md).first().line)
        assert("- [ ] inside code, not a task" in out)
        assert("- [ ] front matter, not a task" in out)
        assert("- [x] first" in out)
    }

    @Test fun lineThatIsNotATaskIsLeftAlone() {
        assertEquals(md, toggleTaskAtLine(md, 1))
        assertEquals(md, toggleTaskAtLine(md, 999))
    }
}

class ImageBlockTest {
    @Test fun imageOnItsOwnLineIsAnImageBlock() {
        val blocks = parseBlocks("Before\n\n![Cover photo](att:abc-123)\n\nText with ![inline](att:x) stays text")
        assertEquals(MdBlock.Image("Cover photo", "att:abc-123"), blocks[1])
        assert(blocks[2] is MdBlock.Paragraph)
    }
}

class EmbedTest {
    @Test fun embedLinesParseWithOptionalHeading() {
        val blocks = parseBlocks("![[Seed list]]\n\n![[North bed#To do]]\n\ntext ![[inline]] stays")
        assertEquals(MdBlock.Embed("Seed list", null), blocks[0])
        assertEquals(MdBlock.Embed("North bed", "To do"), blocks[1])
        assert(blocks[2] is MdBlock.Paragraph)
    }

    @Test fun sectionStopsAtTheNextHeadingOfTheSameLevel() {
        val md = "# A\nintro\n## To do\n- one\n### Detail\nmore\n## Done\n- two"
        assertEquals("- one\n### Detail\nmore", sectionOf(md, "to do"))
        assertEquals(null, sectionOf(md, "Missing"))
    }
}
