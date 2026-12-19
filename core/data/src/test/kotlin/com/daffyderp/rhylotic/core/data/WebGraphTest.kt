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
}
