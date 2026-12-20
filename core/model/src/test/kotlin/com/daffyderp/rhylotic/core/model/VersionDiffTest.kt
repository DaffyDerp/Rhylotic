package com.daffyderp.rhylotic.core.model

import com.daffyderp.rhylotic.core.model.VersionDiff.Kind
import com.daffyderp.rhylotic.core.model.VersionDiff.Segment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionDiffTest {
    private val old = "# Title\n\nThe first paragraph.\n\nThe second, which goes.\n\nThe third stays."
    private val now = "# Title\n\nThe first paragraph, edited.\n\nThe third stays.\n\nA new ending."

    @Test fun paragraphsKeepTheirOffsets() {
        val t = "\n\nOne\ntwo\n\n\n  \nThree"
        val ps = VersionDiff.paragraphs(t)
        assertEquals(listOf("One\ntwo", "Three"), ps.map { it.text })
        ps.forEach { assertEquals(it.text, t.substring(it.start, it.end)) }
    }

    @Test fun diffFindsChangedRemovedAndAdded() {
        val d = VersionDiff.diff(old, now)
        assertEquals(listOf(Kind.Same, Kind.Changed, Kind.Removed, Kind.Same, Kind.Added), d.map { it.kind })
        assertEquals("The first paragraph.", d[1].old!!.text)
        assertEquals("The first paragraph, edited.", d[1].new!!.text)
        assertEquals("The second, which goes.", d[2].old!!.text)
        assertEquals(VersionDiff.Summary(added = 1, removed = 1, changed = 1), VersionDiff.summary(d))
        assertTrue(VersionDiff.summary(VersionDiff.diff(now, now)).none)
    }

    @Test fun wordLevelChanges() {
        val w = VersionDiff.words("The quick brown fox.", "The slow brown fox jumps.")
        fun wordsOf(k: Kind) = w.filter { it.kind != k }.joinToString("") { it.text }.split(Regex("\\s+")).filter { it.isNotEmpty() }
        assertEquals("The quick brown fox.".split(" "), wordsOf(Kind.Added))
        assertEquals("The slow brown fox jumps.".split(" "), wordsOf(Kind.Removed))
        assertTrue(w.any { it.kind == Kind.Removed && it.text == "quick" })
        assertTrue(w.any { it.kind == Kind.Added && it.text == "slow" })
        assertEquals("The quick slow brown fox. fox jumps.", w.joinToString("") { it.text })
    }

    /** A paragraph's last word is the same word inside a longer one: not cut and written again. */
    @Test fun aParagraphsLastWordMatchesTheSameWordMidParagraph() {
        val w = VersionDiff.words("The ferry turned inland.", "The ferry turned inland. Gulls followed it.")
        assertEquals(
            listOf(Segment(Kind.Same, "The ferry turned inland. "), Segment(Kind.Added, "Gulls followed it.")),
            w,
        )
        assertTrue(w.none { it.kind == Kind.Removed })
    }

    /** Only words are marked: a run never starts or ends with a space; the spaces inside a run go with it. */
    @Test fun marksNeverTakeTheSpacesAtTheirEdges() {
        val w = VersionDiff.words("She walked down to the old harbour at dusk.", "She ran to the harbour at dawn, quickly.")
        for (s in w.filter { it.kind != Kind.Same }) {
            assertEquals("'${s.text}' has no edge spaces", s.text.trim(), s.text)
        }
        assertTrue(w.any { it.kind == Kind.Removed && it.text == "walked down" })
        assertTrue(w.any { it.kind == Kind.Added && it.text == "ran" })
        // Line breaks inside a paragraph stay where they were.
        val lines = VersionDiff.words("One line\nand another.", "One line\nand one more.")
        assertEquals("One line\nand ", lines.first().text)
    }

    @Test fun restoringEachChunkPutsThatParagraphBackOnly() {
        val d = VersionDiff.diff(old, now)
        val changed = VersionDiff.restore(now, d[1])!!
        assertEquals("# Title\n\nThe first paragraph.\n\nThe third stays.\n\nA new ending.", changed.text)
        val removed = VersionDiff.restore(now, d[2])!!
        assertEquals("# Title\n\nThe first paragraph, edited.\n\nThe second, which goes.\n\nThe third stays.\n\nA new ending.", removed.text)
        assertEquals(removed.text.indexOf("The second"), removed.at)
        val added = VersionDiff.restore(now, d[4])!!
        assertEquals("# Title\n\nThe first paragraph, edited.\n\nThe third stays.", added.text)
        assertNull(VersionDiff.restore(now, d[0]))
    }

    @Test fun restoringEverythingOneByOneGivesTheOldVersion() {
        var cur = now
        // Restore from the end so earlier offsets stay valid, recomputing each time like the UI does.
        while (true) {
            val chunk = VersionDiff.diff(old, cur).lastOrNull { it.kind != Kind.Same } ?: break
            cur = VersionDiff.restore(cur, chunk)!!.text
        }
        assertEquals(old, cur)
    }

    @Test fun removedFirstParagraphAndAddedFirstParagraph() {
        val d = VersionDiff.diff("Gone.\n\nKept.", "Kept.")
        assertEquals(listOf(Kind.Removed, Kind.Same), d.map { it.kind })
        assertEquals("Gone.\n\nKept.", VersionDiff.restore("Kept.", d[0])!!.text)
        val e = VersionDiff.diff("Kept.", "New.\n\nKept.")
        assertEquals("Kept.", VersionDiff.restore("New.\n\nKept.", e.first { it.kind == Kind.Added })!!.text)
    }

    @Test fun blankLinesElsewhereAreUntouched() {
        val o = "A\n\n\n\nB\n\nC"
        val n = "A\n\n\n\nB edited\n\nC"
        val r = VersionDiff.restore(n, VersionDiff.diff(o, n).first { it.kind == Kind.Changed })!!
        assertEquals(o, r.text)
    }

    @Test fun aLongNoteStaysQuick() {
        val paras = (1..20_000).map { "Paragraph number $it with some words in it." }
        val o = paras.joinToString("\n\n")
        val n = paras.toMutableList().also { it[10_000] = "Paragraph number 10001, changed, with some words in it."; it.removeAt(15_000) }.joinToString("\n\n")
        val t0 = System.nanoTime()
        val d = VersionDiff.diff(o, n)
        val ms = (System.nanoTime() - t0) / 1e6
        assertEquals(VersionDiff.Summary(0, 1, 1), VersionDiff.summary(d))
        assertTrue("took $ms ms", ms < 2000)
    }

    // Exactly the sample in the editor-version-compare screenshot (app ScreenshotTest's SampleWriting).
    private val chapterNow = """
        By noon the light went flat and the gulls came inland. Ada closed the shutters on the sea side first.

        The ferry did not run. She counted the eggs twice and wrote the number on the back of the letter.

        That night the harbour lamps went out one by one, as if someone were walking along the wall.
    """.trimIndent()
    private val chapterThen = """
        By noon the sky was grey and the gulls came inland.

        The storm reached the island before dark.

        The ferry did not run. She counted the eggs and wrote the number down.
    """.trimIndent()

    @Test fun paragraphsArePairedByLikenessNotPlace() {
        val d = VersionDiff.diff(chapterThen, chapterNow)
        assertEquals(listOf(Kind.Changed, Kind.Removed, Kind.Changed, Kind.Added), d.map { it.kind })
        assertTrue(d[0].old!!.text.startsWith("By noon the sky") && d[0].new!!.text.startsWith("By noon the light"))
        assertEquals("The storm reached the island before dark.", d[1].old!!.text)
        assertTrue(d[2].old!!.text.startsWith("The ferry") && d[2].new!!.text.startsWith("The ferry"))
        assertTrue(d[3].new!!.text.startsWith("That night"))
        assertEquals(VersionDiff.Summary(added = 1, removed = 1, changed = 2), VersionDiff.summary(d))
    }

    @Test fun eachParagraphOfTheSampleRestoresTheRightOne() {
        val d = VersionDiff.diff(chapterThen, chapterNow)
        val paras = chapterNow.split("\n\n")
        // The storm goes back between the first paragraph and the ferry, where it was.
        assertEquals(listOf(paras[0], "The storm reached the island before dark.", paras[1], paras[2]).joinToString("\n\n"), VersionDiff.restore(chapterNow, d[1])!!.text)
        assertEquals(listOf(paras[0], "The ferry did not run. She counted the eggs and wrote the number down.", paras[2]).joinToString("\n\n"), VersionDiff.restore(chapterNow, d[2])!!.text)
        assertEquals(listOf("By noon the sky was grey and the gulls came inland.", paras[1], paras[2]).joinToString("\n\n"), VersionDiff.restore(chapterNow, d[0])!!.text)
        assertEquals(listOf(paras[0], paras[1]).joinToString("\n\n"), VersionDiff.restore(chapterNow, d[3])!!.text)
        var cur = chapterNow
        while (true) {
            val chunk = VersionDiff.diff(chapterThen, cur).lastOrNull { it.kind != Kind.Same } ?: break
            cur = VersionDiff.restore(cur, chunk)!!.text
        }
        assertEquals(chapterThen, cur)
    }

    @Test fun unlikeParagraphsAreCutAndWrittenNotChanged() {
        val d = VersionDiff.diff("Intro.\n\nApples are red.\n\nOutro.", "Intro.\n\nThe train left at nine.\n\nOutro.")
        assertEquals(listOf(Kind.Same, Kind.Added, Kind.Removed, Kind.Same), d.map { it.kind })
        // Put back, the cut paragraph lands where it was, after what replaced it.
        assertEquals("Intro.\n\nThe train left at nine.\n\nApples are red.\n\nOutro.", VersionDiff.restore("Intro.\n\nThe train left at nine.\n\nOutro.", d[2])!!.text)
    }

    @Test fun pairsKeepTheirOrderAndUnevenRunsPairTheBestMatch() {
        // Two old paragraphs became one, which is most like the second.
        val d = VersionDiff.diff("A dog barked at the gate all night.\n\nThe kettle boiled over on the stove.", "The kettle boiled over on the hot stove again.")
        assertEquals(listOf(Kind.Removed, Kind.Changed), d.map { it.kind })
        assertEquals("A dog barked at the gate all night.", d[0].old!!.text)
        assertEquals(0, d[0].insertAt)
        assertEquals("A dog barked at the gate all night.\n\nThe kettle boiled over on the hot stove again.", VersionDiff.restore("The kettle boiled over on the hot stove again.", d[0])!!.text)
        // Swapped paragraphs can't both pair in order: one changed, the other cut and written.
        val e = VersionDiff.diff("one two three four.\n\nfive six seven eight.", "five six seven eight!\n\none two three four!")
        assertEquals(1, e.count { it.kind == Kind.Changed })
        assertEquals(VersionDiff.Summary(added = 1, removed = 1, changed = 1), VersionDiff.summary(e))
    }

    @Test fun similarityIsAWordRatio() {
        fun w(s: String) = s.lowercase().split(" ")
        assertEquals(1.0, VersionDiff.similarity(w("a b c"), w("a b c")), 1e-9)
        assertEquals(0.0, VersionDiff.similarity(w("a b c"), w("x y z")), 1e-9)
        assertEquals(2.0 * 2 / 7, VersionDiff.similarity(w("a b c"), w("a x y c")), 1e-9)
    }

    @Test fun aWholeRewriteStaysQuick() {
        // Every paragraph different (one long run): pairing must not blow up.
        val o = (1..3_000).joinToString("\n\n") { "Old paragraph $it about the harbour and the boats." }
        val n = (1..3_000).joinToString("\n\n") { "New paragraph $it about the harbour and the ships today." }
        val t0 = System.nanoTime()
        val d = VersionDiff.diff(o, n)
        val ms = (System.nanoTime() - t0) / 1e6
        assertTrue("took $ms ms", ms < 3000)
        assertEquals(o.split("\n\n").size, d.count { it.old != null })
    }
}
