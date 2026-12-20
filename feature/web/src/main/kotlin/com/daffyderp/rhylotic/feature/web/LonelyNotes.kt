package com.daffyderp.rhylotic.feature.web

import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.data.WebGraph
import com.daffyderp.rhylotic.core.data.WebNode

/** Most lonely notes drawn on the ring, newest first. */
internal const val LONELY_MAX = 200

/**
 * The notes with no links: the stars on the lonely-notes ring. The one place the Web gets them,
 * so that when WebGraph carries its own `lonely` list this becomes `graph.lonely`.
 *
 * Until then: every live note not in the graph, newest first. When the graph is at its cap the
 * notes left out may well be linked, so the ring stays empty rather than call them lonely.
 */
@Suppress("UNUSED_PARAMETER")
suspend fun lonelyNotes(repo: NotesRepository, graph: WebGraph): List<WebNode> =
    // The repository builds them with the graph (newest first, capped, no templates), and knows
    // them even when the graph is at its node cap.
    graph.lonely

/** [recent] is (id, title), most recently edited first. */
internal fun lonelyFrom(graph: WebGraph, recent: List<Pair<String, String>>, max: Int = LONELY_MAX): List<WebNode> {
    val linked = HashSet<String>(graph.nodes.size * 2).apply { graph.nodes.forEach { add(it.id) } }
    return recent.asSequence().filter { it.first !in linked }.take(max)
        .map { (id, title) -> WebNode(id, title.ifBlank { "Untitled" }, 0) }.toList()
}
