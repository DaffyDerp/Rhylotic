package com.daffyderp.rhylotic.core.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WebGraphTest : RepoTestBase() {
    @Test fun linksResolveByTitleAndOddOnesAreDropped() = runBlocking {
        val a = repo.createNote(title = "Garden", body = "[[seed list]] [[Seed list]] [[Garden]] [[Nowhere]]")
        val b = repo.createNote(title = "Seed list", body = "back to [[garden]]")
        val c = repo.createNote(title = "Frost", body = "[[Garden]]")
        repo.createNote(title = "Alone", body = "no links")
        val t = repo.createNote(title = "Trashed", body = "[[Garden]]"); repo.trash(t)

        val g = repo.webGraph()
        assertEquals(setOf(a, b, c), g.nodes.map { it.id }.toSet())
        assertEquals(2, g.edges.size) // Garden–Seed list (once, though linked both ways and twice), Garden–Frost
        assertEquals(2, g.nodes.first { it.id == a }.degree)
        assertTrue(g.edges.none { (x, y) -> x == y })
    }

    @Test fun bigWebsKeepTheMostLinkedNotes() = runBlocking {
        val hub = repo.createNote(title = "Hub", body = "")
        repeat(30) { repo.createNote(title = "Spoke $it", body = "[[Hub]]") }
        val g = repo.webGraph(maxNodes = 10)
        assertEquals(10, g.nodes.size)
        assertEquals(hub, g.nodes.first().id)
        assertTrue(g.edges.all { (x, y) -> x < 10 && y < 10 })
    }

    @Test fun neighbourhoodStopsAtTwoLinks() {
        val g = WebGraph(List(5) { WebNode("n$it", "N$it", 1) }, listOf(0 to 1, 1 to 2, 2 to 3, 3 to 4))
        assertEquals(listOf("n0", "n1", "n2"), g.neighbourhood("n0").nodes.map { it.id })
        assertEquals(2, g.neighbourhood("n0").edges.size)
    }

    @Test fun nodesCarryTagsAndFolderNamesAndLonelyNotesWaitApart() = runBlocking {
        val novel = repo.createFolder("Novel drafts", null)
        val a = repo.createNote(folderId = novel, title = "Storm", body = "#research #Research [[Ferry]]", now = 1_000)
        val b = repo.createNote(title = "Ferry", body = "", now = 2_000)
        val old = repo.createNote(folderId = novel, title = "Old idea", body = "#ideas", now = 3_000)
        val newer = repo.createNote(title = "Newer idea", body = "", now = 4_000)
        repo.createNote(folderId = TemplatesRepository.FOLDER_ID, title = "Scene card", body = "", now = 5_000)

        val g = repo.webGraph(maxNodes = 1)
        // The cap is on linked notes alone: one kept, and the lonely notes don't use it up.
        assertEquals(1, g.nodes.size)
        val storm = repo.webGraph().nodes.first { it.id == a }
        assertEquals(listOf("research"), storm.tags.map { it.lowercase() }) // once, though written twice
        assertEquals("Novel drafts", storm.folderName)
        assertEquals(null, repo.webGraph().nodes.first { it.id == b }.folderName)
        // Newest first, no templates, degree 0, and never among the nodes.
        assertEquals(listOf(newer, old), g.lonely.map { it.id })
        assertTrue(g.lonely.all { it.degree == 0 })
        assertEquals(listOf("ideas"), g.lonely.last().tags)
        assertEquals(listOf(newer), repo.webGraph(maxLonely = 1).lonely.map { it.id })
        assertEquals(listOf("Novel drafts"), g.folders.map { it.name })
    }

    @Test fun subfoldersComeWithTheirParentInTheTree() = runBlocking {
        val novel = repo.createFolder("Novel", null)
        val drafts = repo.createFolder("Drafts", novel)
        val x = repo.createNote(folderId = drafts, title = "X", body = "[[Y]]")
        repo.createNote(title = "Y", body = "")
        val g = repo.webGraph()
        // The parent holds no note itself but is in the tree, above its subfolder.
        assertEquals(listOf("Novel" to 0, "Drafts" to 1), g.folderTree().map { it.folder.name to it.depth })
        assertEquals(listOf(1, 1), g.folderTree().map { it.notes })
        assertEquals(setOf(x), g.filtered(WebFilter(folderIds = setOf(novel))).nodes.map { it.id }.toSet())
    }

    private val sample = WebGraph(
        listOf(
            WebNode("a", "A", 2, "novel", listOf("research")),
            WebNode("b", "B", 2, "drafts", listOf("Research/Sources")),
            WebNode("c", "C", 2, null, listOf("research")),
            WebNode("d", "D", 2, "novel", emptyList()),
        ),
        listOf(0 to 1, 1 to 2, 2 to 3, 3 to 0),
        lonely = listOf(WebNode("e", "E", 0, "drafts"), WebNode("f", "F", 0, null, listOf("research"))),
        folders = listOf(WebFolder("novel", "Novel drafts", null), WebFolder("drafts", "Drafts", "novel")),
    )

    @Test fun aFolderFilterTakesItsSubfoldersAndOnlyTheLinksBetween() {
        val g = sample.filtered(WebFilter(folderIds = setOf("novel")))
        assertEquals(listOf("a", "b", "d"), g.nodes.map { it.id })
        // a–b and d–a survive; b–c and c–d went with c. Edges are re-indexed into the new list.
        assertEquals(setOf(0 to 1, 2 to 0), g.edges.toSet())
        assertEquals(listOf("e"), g.lonely.map { it.id })
        assertEquals(2, g.nodes[0].degree) // degree is the note's own, not the filtered view's
        assertEquals(listOf("b"), sample.filtered(WebFilter(folderIds = setOf("drafts"))).nodes.map { it.id })
    }

    @Test fun tagFiltersIgnoreCaseTakeNestedTagsAndMeetFolders() {
        assertEquals(listOf("a", "b", "c"), sample.filtered(WebFilter(tags = setOf("RESEARCH"))).nodes.map { it.id })
        assertEquals(listOf("f"), sample.filtered(WebFilter(tags = setOf("research"))).lonely.map { it.id })
        // Both kinds: research notes in Novel drafts (with its subfolder).
        assertEquals(listOf("a", "b"), sample.filtered(WebFilter(setOf("novel"), setOf("research"))).nodes.map { it.id })
        // Around a note, that note stays even when it doesn't match.
        assertEquals(listOf("a", "b", "c", "d"), sample.filtered(WebFilter(tags = setOf("research")), keep = "d").nodes.map { it.id })
        assertTrue(sample.filtered(WebFilter()) === sample)
        assertEquals(WebFilter(tags = emptySet()), WebFilter(tags = setOf("Research")).toggleTag("research"))
    }

    @Test fun tagCountsFoldCaseAndPutTheMostUsedFirst() {
        assertEquals(listOf("research" to 3, "Research/Sources" to 1), sample.tagCounts())
    }

    @Test fun depthCountsHops() {
        val g = WebGraph(List(6) { WebNode("n$it", "N$it", 1) }, listOf(0 to 1, 1 to 2, 2 to 3, 3 to 4, 4 to 5))
        assertEquals(listOf(2, 3, 4), (1..3).map { g.neighbourhood("n0", depth = it).nodes.size })
        assertEquals(listOf(1, 2, 3), (1..3).map { g.neighbourhood("n0", depth = it).edges.size })
    }
}
