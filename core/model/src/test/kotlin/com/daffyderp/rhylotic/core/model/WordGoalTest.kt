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
}
