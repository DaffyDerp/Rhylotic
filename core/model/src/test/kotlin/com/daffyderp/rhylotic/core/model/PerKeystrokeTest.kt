package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What the editor works out at every keystroke and cursor move (the table under the cursor, the
 * cover) reads only the text around the cursor or the front matter, never the whole note: on a
 * 100,000-word note it stays in microseconds, and it gives the answers the whole-note way gave.
 */
class PerKeystrokeTest {
    /** The table finder as it was: a range for every line of the note, on every call. */
    private fun wholeNoteAt(text: String, offset: Int): MarkdownTable.Found? {
        val divider = Regex("^\\s*\\|?\\s*:?-{1,}:?\\s*(\\|\\s*:?-{1,}:?\\s*)*\\|?\\s*$")
        val lines = ArrayList<IntRange>()
        var a = 0
        while (a <= text.length) {
            val nl = text.indexOf('\n', a).let { if (it < 0) text.length else it }
            lines += a until nl
            if (nl >= text.length) break
            a = nl + 1
        }
        fun s(i: Int) = text.substring(lines[i].first, lines[i].last + 1)
        fun isRow(i: Int) = s(i).trim().let { it.contains('|') && it.isNotEmpty() }
        val here = lines.indexOfFirst { offset >= it.first && offset <= it.last + 1 }.takeIf { it >= 0 } ?: return null
        if (!isRow(here)) return null
        var first = here
        while (first > 0 && isRow(first - 1)) first--
        var last = here
        while (last < lines.lastIndex && isRow(last + 1)) last++
        if (last - first < 1 || !divider.matches(s(first + 1))) return null
        val table = MarkdownTable.parse((first..last).map(::s)) ?: return null
        return MarkdownTable.Found(table, lines[first].first, lines[last].last + 1)
    }

    private val table = "| Chapter | Words |\n|:--|--:|\n| One | 3200 |\n| Two | 1450 |"

    /** About 100,000 words in short lines (a manuscript of dialogue), a table in the middle, a cover on top. */
    private val bigNote: String by lazy {
        val sb = StringBuilder("---\ncover: att:abc-123\ngoal: 90000\n---\n# The crossing\n\n")
        for (i in 0 until 10_000) {
            sb.append("“Line ").append(i).append(" of the crossing,” she said, and the ferry turned.\n")
            if (i == 5_000) sb.append('\n').append(table).append("\n\n")
        }
        sb.toString()
    }

    @Test fun theTableAtTheCursorIsTheSameAnswerOnVariedText() {
        val rnd = java.util.Random(7)
        val pieces = listOf("| a | b |", "|---|---|", "|:-:|--:|", "a | b", "no pipe", "", "  ", "|", "| x |", "---", "| 1 | 2 | 3 |", "\\| escaped |", " | lead", "trail |")
        repeat(3_000) {
            val text = (0 until rnd.nextInt(9)).joinToString("\n") { pieces[rnd.nextInt(pieces.size)] } + if (rnd.nextBoolean()) "\n" else ""
            for (offset in -1..text.length + 1) {
                assertEquals("at $offset in ${text.replace("\n", "⏎")}", wholeNoteAt(text, offset), MarkdownTable.at(text, offset))
            }
        }
        val at = bigNote.indexOf("| Two")
        assertEquals(wholeNoteAt(bigNote, at), MarkdownTable.at(bigNote, at))
        assertEquals(listOf("Two", "1450"), MarkdownTable.at(bigNote, at)!!.table.rows[2])
    }

    @Test fun cursorMovesInAHundredThousandWordNoteDontReadTheWholeNote() {
        val text = bigNote
        assertTrue("about 100,000 words (${Markdown.wordCount(text)})", Markdown.wordCount(text) in 95_000..120_000)
        val offsets = IntArray(2_000) { (it.toLong() * 7919 % text.length).toInt() }
        // Warm up both, then time the same 2,000 cursor positions.
        for (o in offsets.take(200)) { MarkdownTable.at(text, o); wholeNoteAt(text, o) }
        val t0 = System.nanoTime()
        for (o in offsets) MarkdownTable.at(text, o)
        val nowMs = (System.nanoTime() - t0) / 1e6
        val t1 = System.nanoTime()
        for (o in offsets.take(200)) wholeNoteAt(text, o)
        val oldMs = (System.nanoTime() - t1) / 1e6 * 10
        println("PerKeystrokeTest: table at cursor x2000: now $nowMs ms, the whole-note way ~$oldMs ms")
        assertTrue("2,000 cursor moves took $nowMs ms", nowMs < 40)
    }

    @Test fun theCoverIsReadFromTheFrontMatterAlone() {
        val text = bigNote
        val block = Markdown.frontMatterBlock(text)
        assertEquals("---\ncover: att:abc-123\ngoal: 90000\n---", block)
        assertEquals("att:abc-123", Markdown.coverOf(text))
        assertEquals("att:abc-123", Markdown.coverOf(block))
        // Same answers as reading the whole note, on the cases that matter.
        for (md in listOf("", "no front matter", "---\ncover: att:x\n---\nText", "---\ngoal: 5\n---\n", "---\ncover: att:y", "---\n---\ncover: att:z\n---", "text\n---\ncover: att:q\n---", "---\n\n---\n", "---\ncover: 'att:k.png'\n---\nBody\n---\nmore")) {
            val whole = Regex("^---\\n([\\s\\S]*?)\\n---\\n?").find(md)?.groupValues?.get(1)?.let { Regex("^cover:\\s*[\"']?(att:[\\w.-]+)[\"']?\\s*$", RegexOption.MULTILINE).find(it)?.groupValues?.get(1) }
            assertEquals(md, whole, Markdown.coverOf(md))
            assertEquals(md, whole, Markdown.coverOf(Markdown.frontMatterBlock(md)))
        }
        // At every keystroke the screen asks for the block (and only re-reads the cover when it changes).
        repeat(200) { Markdown.frontMatterBlock(text) }
        val t0 = System.nanoTime()
        repeat(2_000) { Markdown.frontMatterBlock(text) }
        val ms = (System.nanoTime() - t0) / 1e6
        println("PerKeystrokeTest: front matter x2000: $ms ms")
        assertTrue("2,000 keystrokes took $ms ms", ms < 20)
        assertEquals("", Markdown.frontMatterBlock("# Title\n" + text))
    }
}
