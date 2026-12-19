package com.daffyderp.rhylotic.feature.web

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.system.measureTimeMillis

class ForceLayoutTest {
    private fun dist(l: ForceLayout, a: Int, b: Int) = hypot(l.x[a] - l.x[b], l.y[a] - l.y[b])

    @Test fun linkedNotesSettleCloserThanUnlinkedOnes() {
        // Two clusters: 0-1-2 and 3-4-5, no link between them.
        val l = ForceLayout(6, listOf(0 to 1, 1 to 2, 0 to 2, 3 to 4, 4 to 5, 3 to 5))
        l.settle()
        assertTrue(l.settled)
        val inside = listOf(dist(l, 0, 1), dist(l, 3, 4)).average()
        val across = dist(l, 0, 3)
        assertTrue("inside $inside should be < across $across", inside < across)
        assertTrue((0 until 6).all { l.x[it].isFinite() && l.y[it].isFinite() })
    }

    @Test fun nodesDoNotCollapseOntoEachOther() {
        val l = ForceLayout(40, (1 until 40).map { 0 to it }) // a star
        l.settle()
        var minD = Float.MAX_VALUE
        for (i in 0 until 40) for (j in i + 1 until 40) minD = minOf(minD, dist(l, i, j))
        assertTrue("closest pair $minD", minD > 4f)
    }

    @Test fun fiveThousandNodesStepQuickly() {
        val n = 5_000
        val edges = (1 until n).map { (it / 3) to it } // a tree
        val l = ForceLayout(n, edges)
        val ms = measureTimeMillis { repeat(60) { l.step() } }
        println("ForceLayout: 60 ticks with $n nodes in $ms ms")
        assertTrue("60 ticks took $ms ms", ms < 6_000)
        assertTrue((0 until n).all { l.x[it].isFinite() })
    }

    @Test fun aFoldersNotesGatherTogether() {
        // 40 notes in two folders, linked in a ring that ignores folders.
        val n = 40
        val edges = (0 until n).map { it to (it + 1) % n }
        val groups = IntArray(n) { it % 2 }
        fun spread(l: ForceLayout): Float {
            var within = 0f
            for (g in 0..1) {
                val idx = (0 until n).filter { groups[it] == g }
                val cx = idx.map { l.x[it] }.average().toFloat(); val cy = idx.map { l.y[it] }.average().toFloat()
                within += idx.map { hypot(l.x[it] - cx, l.y[it] - cy) }.average().toFloat()
            }
            return within
        }
        val plain = ForceLayout(n, edges).apply { settle() }
        val clustered = ForceLayout(n, edges, groups).apply { settle() }
        assertTrue("clustered ${spread(clustered)} vs plain ${spread(plain)}", spread(clustered) < spread(plain))
    }

    @Test fun twoThousandNodesFitA120HzFrame() {
        // The Web's target: 2,000 notes and 4,000 links. One physics tick has to leave most of an
        // 8.3 ms frame for drawing.
        val n = 2_000
        val rnd = java.util.Random(4)
        val edges = (1 until n).map { (it / 2) to it } + (0 until n).map { rnd.nextInt(n) to rnd.nextInt(n) }.filter { it.first != it.second }
        val l = ForceLayout(n, edges, IntArray(n) { it % 12 })
        repeat(30) { l.step() } // JIT warm-up
        val times = (0 until 60).map { val t0 = System.nanoTime(); l.step(); (System.nanoTime() - t0) / 1e6 }.sorted()
        println("ForceLayout 2,000 nodes: median tick ${"%.2f".format(times[30])} ms, worst ${"%.2f".format(times.last())} ms")
        assertTrue("median tick ${times[30]} ms", times[30] < 8.0)
    }
}
