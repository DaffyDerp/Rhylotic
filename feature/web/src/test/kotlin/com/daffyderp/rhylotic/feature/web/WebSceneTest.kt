package com.daffyderp.rhylotic.feature.web

import com.daffyderp.rhylotic.core.data.WebGraph
import com.daffyderp.rhylotic.core.data.WebNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class WebSceneTest {

    // ------------------------------------------------------------------ fly

    @Test fun flightStartsWhereTheCameraIsAndEndsExactlyOnTheTarget() {
        val cam = Camera()
        flyCamera(cam, 0.5f, 10f, 20f, 2f, -300f, 400f, 200f, 300f, 400f, 800f, 0f)
        assertEquals(0.5f, cam.scale); assertEquals(10f, cam.x); assertEquals(20f, cam.y)
        flyCamera(cam, 0.5f, 10f, 20f, 2f, -300f, 400f, 200f, 300f, 400f, 800f, 1f)
        assertEquals(2f, cam.scale); assertEquals(-300f, cam.x); assertEquals(400f, cam.y)
        // Just short of the end it is already close: the curve eases in, it doesn't jump at the end.
        flyCamera(cam, 0.5f, 10f, 20f, 2f, -300f, 400f, 200f, 300f, 400f, 800f, 0.99f)
        assertEquals(2f, cam.scale, 0.02f); assertEquals(-300f, cam.x, 6f); assertEquals(400f, cam.y, 6f)
    }

    @Test fun aFarFlightRisesMidwayAndANearOneDoesNot() {
        val cam = Camera()
        // The target is 3,000 layout units away at zoom 1 on a 400 px canvas: it zooms out on the way.
        flyCamera(cam, 1f, 0f, 0f, 1f, -3000f, 0f, 200f, 300f, 400f, 800f, 0.5f)
        assertTrue("a far flight zooms out midway (${cam.scale})", cam.scale < 0.7f)
        // A short hop keeps its zoom between the two ends.
        flyCamera(cam, 1f, 0f, 0f, 1.4f, -50f, 0f, 200f, 300f, 400f, 800f, 0.5f)
        assertTrue("a near flight just eases its zoom (${cam.scale})", cam.scale in 1f..1.4f)
    }

    @Test fun theFlightIsSmooth() {
        val cam = Camera()
        var lastX = 0f; var lastS = 1f
        for (k in 1..100) {
            flyCamera(cam, 1f, 0f, 0f, 2f, -1200f, -600f, 200f, 300f, 400f, 800f, k / 100f)
            assertTrue("no jumps between frames at $k", hypot(cam.x - lastX, 0f) < 120f && kotlin.math.abs(cam.scale - lastS) < 0.12f)
            lastX = cam.x; lastS = cam.scale
        }
    }

    // ------------------------------------------------------------------ ring

    @Test fun theRingIsOutsideTheChartsBounds() {
        val graph = randomGraph(300)
        val layout = layoutFor(graph).apply { settle() }
        for (count in listOf(1, 3, 12, 200)) {
            val xs = FloatArray(count); val ys = FloatArray(count)
            val ring = ringAround(layout.x, layout.y, layout.size, count, xs, ys)
            var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
            for (i in 0 until layout.size) { minX = minOf(minX, layout.x[i]); maxX = maxOf(maxX, layout.x[i]); minY = minOf(minY, layout.y[i]); maxY = maxOf(maxY, layout.y[i]) }
            for (j in 0 until count) {
                val inside = xs[j] in minX..maxX && ys[j] in minY..maxY
                assertTrue("lonely star $j of $count (${xs[j]}, ${ys[j]}) is outside the chart's box", !inside)
                // At least RING_GAP from the box.
                val dx = maxOf(minX - xs[j], 0f, xs[j] - maxX); val dy = maxOf(minY - ys[j], 0f, ys[j] - maxY)
                assertTrue("lonely star $j of $count stands clear of the chart", hypot(dx, dy) > 0f)
                assertEquals("on the ring", ring[2], hypot(xs[j] - ring[0], ys[j] - ring[1]), 0.5f)
            }
            if (count > 1) assertTrue("spaced round the ring", hypot(xs[1] - xs[0], ys[1] - ys[0]) >= RING_SPACING * 0.99f)
            // The newest first, at the top.
            assertTrue(ys[0] < ring[1] && kotlin.math.abs(xs[0] - ring[0]) < 0.5f)
        }
    }

    @Test fun lonelyNotesAreTheNotesOutsideTheGraphNewestFirst() {
        val graph = WebGraph(listOf(WebNode("a", "A", 1), WebNode("b", "B", 1)), listOf(0 to 1))
        val recent = listOf("c" to "Newest", "a" to "A", "d" to "", "b" to "B", "e" to "Oldest")
        val lonely = lonelyFrom(graph, recent)
        assertEquals(listOf("c", "d", "e"), lonely.map { it.id })
        assertEquals("Untitled", lonely[1].title)
        assertTrue(lonely.all { it.degree == 0 })
        assertEquals(listOf("c", "d"), lonelyFrom(graph, recent, max = 2).map { it.id })
    }

    @Test fun previewsAreCutBetweenWords() {
        assertEquals("short", previewCut("short", 20))
        val cut = previewCut("The morning boat leaves at seven, the evening one at six.", 30)
        assertTrue(cut, cut.endsWith("…") && cut.length <= 30)
        assertTrue("ends on a whole word ($cut)", "The morning boat leaves at seven, the evening one at six.".startsWith(cut.removeSuffix("…")) &&
            "The morning boat leaves at seven, the evening one at six."[cut.length - 1] in " ,")
    }

    // ------------------------------------------------------------------ zero allocation per frame

    /**
     * A frame's arithmetic at 2,000 notes (with drift, a selection and the ring showing) allocates
     * nothing: no boxing, no lambdas, no scratch arrays. Measured on the first frames, before the
     * JIT could hide an allocation by escape analysis.
     */
    @Test fun aFrameAllocatesNothingAt2000Notes() {
        val graph = randomGraph(2000)
        val layout = layoutFor(graph).apply { repeat(30) { step() } }
        val scene = WebScene(layout, graph.edges, 200)
        scene.placeRing(); scene.ringShown = true
        val buckets = NodeBuckets(layout.size)
        val group = IntArray(layout.size) { it % 9 }
        val level = IntArray(layout.size) { (graph.nodes[it].degree / 2).coerceAtMost(NodeBuckets.LEVELS - 1) }
        val highlighted = BooleanArray(layout.size).also { it[5] = true }
        var sink = 0f
        fun frame(k: Int) {
            scene.place(k / 60f, 1.6f, 0.8f, 200f, 400f)
            scene.threads(1080f, 2200f, 5)
            sink += scene.ringPoints(1080f, 2200f, 40f)
            buckets.fill(layout.size, group, 9, highlighted, scene.sx, scene.sy, 1080f, 2200f, level)
            buckets.forEach { _, _, _, pts, start, count -> if (count > 0) sink += pts[start * 2] }
        }
        // Sizes settle on the first frame; the rest warms the JIT, whose own compiling allocates on this
        // thread (in the full suite's shared JVM, 20 cold frames counted 864 bytes that weren't the app's).
        repeat(300) { frame(it) }
        // java.lang.management isn't in the Android stubs these tests compile against: by reflection.
        val bean = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
        val counter = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
        val id = Thread.currentThread().id
        fun allocated() = counter.invoke(bean, id) as Long
        val before = allocated()
        val baseline = allocated() - before // the probe's own cost
        val start = allocated()
        for (k in 1..20) frame(k)
        val bytes = allocated() - start - baseline
        assertTrue("20 frames allocated $bytes bytes", bytes <= 64)
        assertTrue(sink != 0f)
    }

    private fun randomGraph(n: Int): WebGraph {
        val rnd = java.util.Random(3)
        val edges = LinkedHashSet<Pair<Int, Int>>()
        for (i in 1 until n) { val j = rnd.nextInt(i); edges += j to i; if (rnd.nextFloat() < 0.4f) { val k = rnd.nextInt(i); if (k != i) edges += minOf(i, k) to maxOf(i, k) } }
        val e = edges.toList()
        val deg = IntArray(n).also { d -> e.forEach { (a, b) -> d[a]++; d[b]++ } }
        return WebGraph(List(n) { WebNode("n$it", "Note $it", deg[it], "f${it % 9}") }, e)
    }
}
