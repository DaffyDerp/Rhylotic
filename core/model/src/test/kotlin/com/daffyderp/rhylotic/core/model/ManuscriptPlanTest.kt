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

    @Test fun aSceneMovesAcrossChapters() {
        val m = Manuscripts.arrange(ManuscriptPlan(), listOf(ch1, ch2), listOf(prologue), notes)
        val p = Manuscripts.moveSceneAcross(ManuscriptPlan(), m, "c1", "c2", "a", 1)
        assertEquals(mapOf("c1" to listOf("b"), "c2" to listOf("c", "a")), p.scenes)
        // Arranged once the note is in c2's folder, it reads where it was dropped.
        val moved = Manuscripts.arrange(p, listOf(ch1, ch2), listOf(prologue), mapOf("c1" to notes.getValue("c1").drop(1), "c2" to notes.getValue("c2") + notes.getValue("c1")[0]))
        assertEquals(listOf("c", "a"), moved.chapters.first { it.id == "c2" }.scenes.map { it.id })
        assertEquals("past the end: last", mapOf("c1" to listOf("b"), "c2" to listOf("c", "a")), Manuscripts.moveSceneAcross(ManuscriptPlan(), m, "c1", "c2", "a", 99).scenes)
        assertEquals("within one chapter it's a move", listOf("b", "a"), Manuscripts.moveSceneAcross(ManuscriptPlan(), m, "c1", "c1", "a", 1).scenes["c1"])
        assertEquals("not into a one-note chapter", ManuscriptPlan(), Manuscripts.moveSceneAcross(ManuscriptPlan(), m, "c1", "p", "a", 0))
        assertEquals("not a scene of that chapter", ManuscriptPlan(), Manuscripts.moveSceneAcross(ManuscriptPlan(), m, "c2", "c1", "a", 0))
    }

    @Test fun aWordTargetIsReadAsTyped() {
        assertEquals(90_000, Manuscripts.parseTarget("90000"))
        assertEquals(90_000, Manuscripts.parseTarget("90,000"))
        assertEquals("a space or a dot groups too", 90_000, Manuscripts.parseTarget(" 90 000 "))
        assertEquals(90_000, Manuscripts.parseTarget("90.000"))
        assertEquals(90_000, Manuscripts.parseTarget("90\u202F000"))
        assertEquals("empty: no target", 0, Manuscripts.parseTarget(""))
        assertEquals(0, Manuscripts.parseTarget("   "))
        assertNull("not a number", Manuscripts.parseTarget("ninety thousand"))
        assertNull(Manuscripts.parseTarget("-5"))
        assertNull("past any book", Manuscripts.parseTarget("10,000,001"))
        assertNull(Manuscripts.parseTarget("99999999999999"))
        assertEquals(Manuscripts.MAX_TARGET, Manuscripts.parseTarget("10,000,000"))
    }

    @Test fun lockedScenesAreListedInReadingOrderAndResearchIsApart() {
        val sealed = mapOf(
            "c1" to listOf(PlanNote("a", "A", 0, 11, locked = true), PlanNote("b", "B", 500, 12)),
            "c2" to listOf(PlanNote("c", "C", 0, 21, locked = true)),
            "r" to listOf(PlanNote("t", "Tide tables", 0, 6, locked = true)),
        )
        val m = Manuscripts.arrange(ManuscriptPlan(research = "r", order = listOf("c2", "c1")), listOf(ch1, ch2, research), listOf(prologue), sealed)
        assertEquals(listOf("c", "a"), m.lockedScenes.map { it.id })
        assertEquals(emptyList<PlanNote>(), Manuscripts.arrange(ManuscriptPlan(), listOf(ch1, ch2), listOf(prologue), notes).lockedScenes)
    }
}
