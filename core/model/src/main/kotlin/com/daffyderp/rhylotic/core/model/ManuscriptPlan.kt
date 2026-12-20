package com.daffyderp.rhylotic.core.model

/**
 * How a folder is laid out as a manuscript. Folders already hold the pieces: the manuscript is a
 * folder, each subfolder a chapter whose notes are its scenes, and a note placed directly in the
 * manuscript folder a chapter of one scene. One subfolder may be the research folder, kept beside
 * the draft but never compiled. The plan only adds what folders can't say: the order.
 *
 * Anything the plan doesn't list yet (a chapter or scene made since) follows the listed ones, oldest
 * first, so nothing is ever lost from the manuscript by being new.
 */
data class ManuscriptPlan(
    val author: String = "",
    /** Chapter order: subfolder ids and ids of notes directly in the manuscript folder. */
    val order: List<String> = emptyList(),
    /** Scene order inside each chapter folder. */
    val scenes: Map<String, List<String>> = emptyMap(),
    /** The research subfolder, if one is chosen. */
    val research: String? = null,
    /** Words the whole draft is aiming for (0: none). */
    val target: Int = 0,
    val sceneTitles: Boolean = false,
    val sceneBreak: String = "⁂",
)

/** A piece of the manuscript as the plan arranges it. */
data class PlanNote(val id: String, val title: String, val words: Int, val createdAt: Long)
data class PlanFolder(val id: String, val name: String, val createdAt: Long)

/** A chapter: a folder of scenes, or one note standing alone. */
data class PlannedChapter(val id: String, val title: String, val isFolder: Boolean, val scenes: List<PlanNote>) {
    val words: Int get() = scenes.sumOf { it.words }
}

data class PlannedManuscript(val chapters: List<PlannedChapter>, val research: PlanFolder?, val researchNotes: List<PlanNote>) {
    val words: Int get() = chapters.sumOf { it.words }
    val sceneCount: Int get() = chapters.sumOf { it.scenes.size }
}

object Manuscripts {
    /**
     * The manuscript as it reads: chapters in the plan's order (then new ones, oldest first),
     * scenes likewise; the research folder apart. [subfolders] are the manuscript folder's direct
     * children, [rootNotes] its own notes, [notesIn] each subfolder's notes.
     */
    fun arrange(plan: ManuscriptPlan, subfolders: List<PlanFolder>, rootNotes: List<PlanNote>, notesIn: Map<String, List<PlanNote>>): PlannedManuscript {
        val research = subfolders.firstOrNull { it.id == plan.research }
        val chapters = subfolders.filter { it.id != plan.research }.map { f ->
            PlannedChapter(f.id, f.name, true, ordered(notesIn[f.id].orEmpty(), plan.scenes[f.id].orEmpty(), { it.id }, { it.createdAt }))
        } + rootNotes.map { n -> PlannedChapter(n.id, n.title.ifBlank { "Untitled" }, false, listOf(n)) }
        val createdOf = subfolders.associate { it.id to it.createdAt } + rootNotes.associate { it.id to it.createdAt }
        return PlannedManuscript(
            ordered(chapters, plan.order, { it.id }, { createdOf[it.id] ?: 0L }),
            research,
            research?.let { r -> notesIn[r.id].orEmpty().sortedBy { it.createdAt } }.orEmpty(),
        )
    }

    private fun <T> ordered(items: List<T>, order: List<String>, id: (T) -> String, created: (T) -> Long): List<T> {
        val rank = order.withIndex().associate { (i, v) -> v to i }
        val (listed, unlisted) = items.partition { id(it) in rank }
        return listed.sortedBy { rank.getValue(id(it)) } + unlisted.sortedBy(created)
    }

    /** The plan with the chapter order written out as it now reads, [id] moved to [to]. */
    fun moveChapter(plan: ManuscriptPlan, current: PlannedManuscript, id: String, to: Int): ManuscriptPlan {
        val ids = current.chapters.map { it.id }.toMutableList()
        if (!ids.remove(id)) return plan
        ids.add(to.coerceIn(0, ids.size), id)
        return plan.copy(order = ids)
    }

    /** The plan with scene [id] moved to position [to] in chapter folder [chapter]. */
    fun moveScene(plan: ManuscriptPlan, current: PlannedManuscript, chapter: String, id: String, to: Int): ManuscriptPlan {
        val ids = current.chapters.firstOrNull { it.id == chapter && it.isFolder }?.scenes?.map { it.id }?.toMutableList() ?: return plan
        if (!ids.remove(id)) return plan
        ids.add(to.coerceIn(0, ids.size), id)
        return plan.copy(scenes = plan.scenes + (chapter to ids))
    }

    /** Words → a reading line for the binder: "84,200 words · 60% of 140,000". */
    fun progress(words: Int, target: Int): String =
        "%,d words".format(words) + if (target > 0) " · ${(words * 100L / target).coerceAtMost(999)}% of ${"%,d".format(target)}" else ""
}
