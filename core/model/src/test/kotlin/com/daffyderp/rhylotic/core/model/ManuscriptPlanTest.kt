package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ManuscriptPlanTest {
    private val ch1 = PlanFolder("c1", "One", 10)
    private val ch2 = PlanFolder("c2", "Two", 20)
    private val research = PlanFolder("r", "Research", 5)
    private val prologue = PlanNote("p", "Prologue", 300, 1)
    private val notes = mapOf(
        "c1" to listOf(PlanNote("a", "A", 1000, 11), PlanNote("b", "B", 500, 12)),
        "c2" to listOf(PlanNote("c", "C", 800, 21)),
        "r" to listOf(PlanNote("t", "Tide tables", 200, 6)),
    )

    @Test fun withNoPlanEverythingReadsOldestFirstAndResearchIsApart() {
        val m = Manuscripts.arrange(ManuscriptPlan(research = "r"), listOf(ch2, research, ch1), listOf(prologue), notes)
        assertEquals(listOf("p", "c1", "c2"), m.chapters.map { it.id })
        assertEquals(listOf("a", "b"), m.chapters[1].scenes.map { it.id })
        assertEquals("Research", m.research?.name)
        assertEquals(listOf("t"), m.researchNotes.map { it.id })
        assertEquals("research words don't count", 2600, m.words)
        assertEquals(4, m.sceneCount)
    }

    @Test fun thePlanOrdersAndNewPiecesFollow() {
        val plan = ManuscriptPlan(order = listOf("c2", "p"), scenes = mapOf("c1" to listOf("b")))
        val m = Manuscripts.arrange(plan, listOf(ch1, ch2), listOf(prologue), notes)
        assertEquals(listOf("c2", "p", "c1"), m.chapters.map { it.id })
        assertEquals("b first, then a (unlisted)", listOf("b", "a"), m.chapters.last().scenes.map { it.id })
        assertNull(m.research)
    }

    @Test fun movingWritesTheWholeOrder() {
        val plan = ManuscriptPlan()
        val m = Manuscripts.arrange(plan, listOf(ch1, ch2), listOf(prologue), notes)
        val moved = Manuscripts.moveChapter(plan, m, "p", 2)
        assertEquals(listOf("c1", "c2", "p"), moved.order)
        val scenes = Manuscripts.moveScene(plan, m, "c1", "b", 0)
        assertEquals(listOf("b", "a"), scenes.scenes["c1"])
        assertEquals("a lone-note chapter has no scenes to move", plan, Manuscripts.moveScene(plan, m, "p", "p", 0))
    }

    @Test fun progressReads() {
        assertEquals("84,200 words · 60% of 140,000", Manuscripts.progress(84_200, 140_000))
        assertEquals("1,200 words", Manuscripts.progress(1_200, 0))
    }
}
