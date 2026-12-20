package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WordGoalTest {
    @Test fun goalLivesInFrontMatterAndDoesntCountItself() {
        val md = WordGoal.set("Three short words.", 1000)
        assertEquals("---\ngoal: 1000\n---\nThree short words.", md)
        val p = WordGoal.progress(md)!!
        assertEquals(3, p.words); assertEquals("3 of 1,000 words", p.text)
        val done = WordGoal.progress(WordGoal.set("one two three four", 3))!!
        assertTrue(done.reached); assertEquals(1f, done.fraction); assertEquals("Goal reached · 4 words", done.text)
        assertEquals("Three short words.", WordGoal.set(md, null))
        assertNull(WordGoal.progress("no goal here"))
        assertNull(WordGoal.goal("---\ngoal: soon\n---\n"))
    }

    /** A note opening with `---` that never closes: the goal, cover and fields are read only so far, not to the end. */
    @Test fun unclosedFrontMatterIsReadOnlySoFar() {
        val note = "---\ngoal: 500\n" + "A long line of the draft that goes on.\n".repeat(60_000) // about 2.3 MB
        assertNull(WordGoal.goal(note))
        assertEquals("", Markdown.frontMatterBlock(note))
        assertEquals(emptyMap<String, PropValue>(), Props.read(note))
        // Still found when it closes within reach, even in a long note.
        val closed = "---\ngoal: 500\n---\n" + note.drop(4)
        assertEquals(500, WordGoal.goal(closed))
        assertEquals("---\ngoal: 500\n---", Markdown.frontMatterBlock(closed))
        // A rule far down the note is not where front matter ends.
        assertEquals("", Markdown.frontMatterBlock("---\n" + "x\n".repeat(20_000) + "---\nmore"))
        // Bounded, not a pass over the 2.3 MB note (which takes tens of ms): a loose limit, since CI
        // runners are slow and shared (2 ms failed the v0.1.91 release run).
        repeat(50) { WordGoal.goal(note); Markdown.frontMatterBlock(note) } // warm up
        val t0 = System.nanoTime()
        repeat(200) { WordGoal.goal(note); Markdown.frontMatterBlock(note) }
        val each = (System.nanoTime() - t0) / 200
        assertTrue("each keystroke's read took ${each / 1000} µs", each < 15_000_000)
    }
}
