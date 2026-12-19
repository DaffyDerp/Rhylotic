package com.daffyderp.rhylotic.core.model

import com.daffyderp.rhylotic.core.model.VersionDiff.Kind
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
        assertEquals("The quick brown fox.", w.filter { it.kind != Kind.Added }.joinToString("") { it.text })
        assertEquals("The slow brown fox jumps.", w.filter { it.kind != Kind.Removed }.joinToString("") { it.text })
        assertTrue(w.any { it.kind == Kind.Removed && it.text.startsWith("quick") })
        assertTrue(w.any { it.kind == Kind.Added && it.text.startsWith("slow") })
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
        val n = paras.toMutableList().also { it[10_000] = "Changed."; it.removeAt(15_000) }.joinToString("\n\n")
        val t0 = System.nanoTime()
        val d = VersionDiff.diff(o, n)
        val ms = (System.nanoTime() - t0) / 1e6
        assertEquals(VersionDiff.Summary(0, 1, 1), VersionDiff.summary(d))
        assertTrue("took $ms ms", ms < 2000)
    }
}
