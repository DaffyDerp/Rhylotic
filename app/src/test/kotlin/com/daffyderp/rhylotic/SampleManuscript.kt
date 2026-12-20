package com.daffyderp.rhylotic

import com.daffyderp.rhylotic.core.data.ManuscriptState
import com.daffyderp.rhylotic.core.model.Folder
import com.daffyderp.rhylotic.core.model.ManuscriptPlan
import com.daffyderp.rhylotic.core.model.Manuscripts
import com.daffyderp.rhylotic.core.model.Markdown
import com.daffyderp.rhylotic.core.model.PlanFolder
import com.daffyderp.rhylotic.core.model.PlanNote

/** The novel as a manuscript: a prologue, three chapters of scenes, and a research folder. */
object SampleManuscript {
    private val bodies = linkedMapOf(
        "pro" to "---\nsynopsis: An old woman remembers the night the lamps went out.\nstatus: revised\n---\nNobody on the island talks about the winter of 1962.",
        "s1" to "---\nsynopsis: Mara misses the last ferry and takes the night boat instead.\nstatus: draft\n---\nThe ferry left late, as it always did. Mara counted the lamps along the wall and lost count twice.",
        "s2" to "---\nsynopsis: On deck, a stranger knows her name.\nstatus: draft\n---\nWind and spray, and a man in a grey coat who said her name as if he had been waiting.",
        "s3" to "---\nstatus: notes\n---\nThe quay was empty. Nobody met the boat, and the harbour-master's window was dark.",
        "s4" to "Ada keeps the eggs in a blue bowl and counts them twice. The letter is folded into a seed packet.",
        "s5" to "By noon the light went flat and the gulls came inland.",
        "r1" to "Tide tables for March 1962: high water 06:10 and 18:32.",
        "r2" to "Interview with the harbour museum: the night boat ran until 1964.",
    )
    private val titles = mapOf("pro" to "Prologue", "s1" to "The last ferry", "s2" to "On deck", "s3" to "The quay", "s4" to "Ada's bowl", "s5" to "The storm", "r1" to "Tide tables", "r2" to "Museum interview")
    private fun note(id: String, created: Long) = PlanNote(id, titles.getValue(id), Markdown.wordCount(bodies.getValue(id)), created)

    val plan = ManuscriptPlan(author = "Jade Ledbetter", order = listOf("pro", "c1", "c2", "c3"), research = "res", target = 90_000)
    val state: ManuscriptState by lazy {
        val folders = listOf(PlanFolder("c1", "One: The night boat", 10), PlanFolder("c2", "Two: The island", 20), PlanFolder("c3", "Three: The storm", 30), PlanFolder("res", "Research", 5))
        val planned = Manuscripts.arrange(
            plan, folders, listOf(note("pro", 1)),
            mapOf("c1" to listOf(note("s1", 11), note("s2", 12)), "c2" to listOf(note("s3", 21), note("s4", 22)), "c3" to listOf(note("s5", 31)), "res" to listOf(note("r1", 6), note("r2", 7))),
        )
        ManuscriptState(Folder("book", "The Crossing", null, 0, 0), plan, planned, bodies)
    }

    /** The same book with two scenes locked (their text sealed, so compiling leaves them out). */
    val locked: ManuscriptState by lazy {
        state.copy(planned = state.planned.copy(chapters = state.planned.chapters.map { c -> c.copy(scenes = c.scenes.map { if (it.id == "s2" || it.id == "s4") it.copy(locked = true, words = 0) else it }) }))
    }

    /** The research notes written out more fully, as the research pane reads them. */
    val researchPages = mapOf(
        "r1" to "Tide tables for March 1962, from the harbour office ledger.\n\n| Day | High | Low |\n|---|---|---|\n| 14 March | 06:10 | 12:24 |\n| 15 March | 06:52 | 13:05 |\n| 16 March | 07:31 | 13:47 |\n\nSpring tides on the 16th: the night boat would have crossed on a full flood, with the wind against it.",
        "r2" to "Interview with the harbour museum, 3 October.\n\n> The night boat ran until 1964. After that the island had the morning ferry and nothing else.\n\n- A crew of four: master, mate, engineer, and a boy for the ropes.\n- The lamps along the harbour wall were lit by hand until 1958.\n- The archivist thinks the logbook for the winter of 1962 survives.",
    )

    /** The research folder as the editor's research pane gets it. */
    val research: com.daffyderp.rhylotic.feature.notes.ResearchShelf by lazy {
        com.daffyderp.rhylotic.feature.notes.ResearchShelf(state.planned.researchNotes.map { com.daffyderp.rhylotic.core.data.ResearchNote(it.id, it.title) }) { researchPages[it] ?: state.bodies[it] }
    }
}
