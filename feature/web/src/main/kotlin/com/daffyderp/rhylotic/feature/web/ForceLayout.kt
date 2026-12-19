package com.daffyderp.rhylotic.feature.web

import kotlin.math.sqrt

/**
 * A force-directed layout (in the spirit of d3-force), written to stay smooth with thousands of
 * nodes on a phone at 120 Hz:
 * - repulsion only between nearby nodes, found through a uniform grid rebuilt each tick by
 *   counting sort into flat arrays (O(n), and no allocation per tick, so no GC pauses mid-flight),
 * - springs along links pulling linked notes to a comfortable distance,
 * - clustering: each node is drawn gently toward the centre of its group (its folder), so a
 *   folder's notes gather into a constellation instead of being scattered by link order,
 * - a gentle pull to the centre so islands don't drift away,
 * - "alpha" cooling, so the motion settles and then stops costing anything.
 * Units are abstract; the screen scales them.
 */
class ForceLayout(
    val size: Int,
    private val edges: List<Pair<Int, Int>>,
    /** Group of each node (e.g. its folder), or null for no clustering. */
    private val groups: IntArray? = null,
) {
    val x = FloatArray(size)
    val y = FloatArray(size)
    private val vx = FloatArray(size)
    private val vy = FloatArray(size)
    private val edgeA = IntArray(edges.size) { edges[it].first }
    private val edgeB = IntArray(edges.size) { edges[it].second }
    private val groupCount = (groups?.maxOrNull() ?: -1) + 1
    private val gx = FloatArray(groupCount)
    private val gy = FloatArray(groupCount)
    private val gn = IntArray(groupCount)

    // Grid scratch, reused every tick.
    private val cellOf = IntArray(size)
    private var cellStart = IntArray(0)
    private var cursor = IntArray(0)
    private val order = IntArray(size)

    var alpha = 1f
        private set

    init {
        // Phyllotaxis spiral: an even, deterministic start (no random jumps between runs).
        for (i in 0 until size) {
            val r = SPACING * sqrt(i + 0.5f)
            val a = i * 2.3999632f
            x[i] = r * kotlin.math.cos(a); y[i] = r * kotlin.math.sin(a)
        }
    }

    val settled: Boolean get() = alpha < ALPHA_MIN

    /** Warms the layout up again (e.g. after the graph view is reopened). */
    fun reheat(to: Float = 0.3f) { alpha = maxOf(alpha, to) }

    /** One tick. Returns false once settled (nothing moved). */
    fun step(): Boolean {
        if (settled) return false
        repel()
        for (e in edgeA.indices) {
            val a = edgeA[e]; val b = edgeB[e]
            val dx = x[b] - x[a]; val dy = y[b] - y[a]
            val d = sqrt(dx * dx + dy * dy).coerceAtLeast(0.01f)
            val f = (d - LINK_DISTANCE) * SPRING * alpha / d
            vx[a] += dx * f; vy[a] += dy * f
            vx[b] -= dx * f; vy[b] -= dy * f
        }
        if (groups != null && groupCount > 1) cluster(groups)
        for (i in 0 until size) {
            vx[i] -= x[i] * GRAVITY * alpha; vy[i] -= y[i] * GRAVITY * alpha
            vx[i] *= DAMPING; vy[i] *= DAMPING
            x[i] += vx[i]; y[i] += vy[i]
        }
        alpha *= COOLING
        return true
    }

    private fun cluster(groups: IntArray) {
        gx.fill(0f); gy.fill(0f); gn.fill(0)
        for (i in 0 until size) { val g = groups[i]; if (g >= 0) { gx[g] += x[i]; gy[g] += y[i]; gn[g]++ } }
        for (g in 0 until groupCount) if (gn[g] > 0) { gx[g] /= gn[g]; gy[g] /= gn[g] }
        for (i in 0 until size) {
            val g = groups[i]
            if (g < 0 || gn[g] < 2) continue
            vx[i] += (gx[g] - x[i]) * CLUSTER * alpha
            vy[i] += (gy[g] - y[i]) * CLUSTER * alpha
        }
    }

    private fun repel() {
        if (size == 0) return
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (i in 0 until size) { if (x[i] < minX) minX = x[i]; if (x[i] > maxX) maxX = x[i]; if (y[i] < minY) minY = y[i]; if (y[i] > maxY) maxY = y[i] }
        val cols = ((maxX - minX) / CELL).toInt() + 1
        val rows = ((maxY - minY) / CELL).toInt() + 1
        val cells = cols * rows
        if (cellStart.size < cells + 1) { cellStart = IntArray(cells + 1); cursor = IntArray(cells + 1) }
        else java.util.Arrays.fill(cellStart, 0, cells + 1, 0)
        // Counting sort of nodes into cells.
        for (i in 0 until size) {
            val c = ((y[i] - minY) / CELL).toInt() * cols + ((x[i] - minX) / CELL).toInt()
            cellOf[i] = c; cellStart[c + 1]++
        }
        for (c in 0 until cells) cellStart[c + 1] += cellStart[c]
        System.arraycopy(cellStart, 0, cursor, 0, cells) // write cursor per cell
        for (i in 0 until size) { val c = cellOf[i]; order[cursor[c]++] = i }
        for (i in 0 until size) {
            val c = cellOf[i]
            val cx = c % cols; val cy = c / cols
            for (ny in maxOf(0, cy - 1)..minOf(rows - 1, cy + 1)) for (nx in maxOf(0, cx - 1)..minOf(cols - 1, cx + 1)) {
                val cell = ny * cols + nx
                for (k in cellStart[cell] until cellStart[cell + 1]) {
                    val j = order[k]
                    if (j <= i) continue
                    var dx = x[j] - x[i]; var dy = y[j] - y[i]
                    var d2 = dx * dx + dy * dy
                    if (d2 > CELL * CELL) continue
                    if (d2 < 0.01f) { dx = 0.1f * (j - i); dy = 0.1f; d2 = dx * dx + dy * dy }
                    val f = REPULSION * alpha / d2
                    vx[i] -= dx * f; vy[i] -= dy * f
                    vx[j] += dx * f; vy[j] += dy * f
                }
            }
        }
    }

    /** Runs until settled or [maxSteps], for laying out before showing. */
    fun settle(maxSteps: Int = 600) { var n = 0; while (n++ < maxSteps && step()) Unit }

    companion object {
        const val SPACING = 14f
        const val LINK_DISTANCE = 40f
        /** Repulsion reaches about three link lengths; farther nodes don't push each other. */
        const val CELL = 120f
        /**
         * With SPRING, two linked notes balance where REPULSION/d = SPRING*(d - LINK_DISTANCE):
         * about 65 units apart, which leaves room for a label between them.
         */
        const val REPULSION = 160f
        const val SPRING = 0.1f
        /** Weaker than a link: folders gather, but links still decide who sits beside whom. */
        const val CLUSTER = 0.018f
        const val GRAVITY = 0.012f
        const val DAMPING = 0.62f
        /** ~300 ticks from 1 to ALPHA_MIN: about five seconds of gentle motion at 60 fps. */
        const val COOLING = 0.985f
        const val ALPHA_MIN = 0.01f
    }
}
