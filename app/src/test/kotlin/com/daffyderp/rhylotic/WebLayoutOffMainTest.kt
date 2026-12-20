package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import com.daffyderp.rhylotic.core.data.WebGraph
import com.daffyderp.rhylotic.core.data.WebNode
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.web.WebContent
import com.daffyderp.rhylotic.feature.web.WebLoad
import com.daffyderp.rhylotic.feature.web.layoutFor
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Changing the reach around a note (or a filter) in a 2,000-note Web lays out up to the whole graph:
 * hundreds of steps. That ran in composition, on the main thread, freezing each tap. It runs in the
 * background now and the chart keeps the last layout until the new one is ready.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class WebLayoutOffMainTest {
    @get:Rule val compose = createComposeRule()

    private fun bigGraph(n: Int): WebGraph {
        val rnd = java.util.Random(3)
        val edges = LinkedHashSet<Pair<Int, Int>>()
        for (i in 1 until n) { edges += rnd.nextInt(i) to i; if (rnd.nextFloat() < 0.4f) { val k = rnd.nextInt(i); edges += minOf(i, k) to maxOf(i, k) } }
        val e = edges.toList()
        val deg = IntArray(n).also { d -> e.forEach { (a, b) -> d[a]++; d[b]++ } }
        return WebGraph(List(n) { WebNode("n$it", "Note $it", deg[it], "f${it % 9}") }, e)
    }

    @Test fun threeHopsInABigWebDoesNotHoldUpTheTap() {
        val g = bigGraph(2_000)
        val load = WebLoad.Loaded(g, layoutFor(g).apply { repeat(30) { step() } })
        compose.setContent { RhyloticTheme { WebContent(load, focusId = "n0") } }
        compose.waitForIdle()
        val threads = java.util.concurrent.CopyOnWriteArrayList<Thread>()
        com.daffyderp.rhylotic.feature.web.webLayoutProbe = { threads += it }
        val main = Thread.currentThread()
        val start = System.nanoTime()
        compose.onNodeWithText("3\u00A0hops").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        val ms = (System.nanoTime() - start) / 1_000_000
        println("3 hops around the hub of a 2,000-note Web: the tap took $ms ms on the main thread")
        compose.waitUntil(10_000) { threads.isNotEmpty() }
        com.daffyderp.rhylotic.feature.web.webLayoutProbe = null
        assertTrue("the neighbourhood was laid out on the main thread", threads.none { it === main })
        assertTrue("the tap held the main thread for $ms ms", ms < 400)
    }

    /** Opening a note's Web in a big Web lays out its neighbourhood in the background: meanwhile it says so, never "No links yet". */
    @Test fun aBigWebNeverClaimsNoLinksWhileItIsCharting() {
        val g = bigGraph(2_000)
        val load = WebLoad.Loaded(g, layoutFor(g).apply { repeat(30) { step() } })
        val gate = java.util.concurrent.CountDownLatch(1)
        com.daffyderp.rhylotic.feature.web.webLayoutProbe = { gate.await(10, java.util.concurrent.TimeUnit.SECONDS) }
        try {
            compose.setContent { RhyloticTheme { WebContent(load, focusId = "n0") } }
            compose.waitForIdle()
            assertTrue("no false empty state", compose.onAllNodes(androidx.compose.ui.test.hasText("No links yet")).fetchSemanticsNodes().isEmpty())
            assertTrue("says it is charting", compose.onAllNodes(androidx.compose.ui.test.hasText("Charting your Web…")).fetchSemanticsNodes().isNotEmpty())
        } finally {
            gate.countDown()
            com.daffyderp.rhylotic.feature.web.webLayoutProbe = null
        }
    }
}
