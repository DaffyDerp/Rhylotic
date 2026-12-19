package com.daffyderp.rhylotic.feature.web

import kotlin.math.sqrt

/**
 * A small force-directed layout (in the spirit of d3-force), written to stay
 * smooth with thousands of nodes on a phone:
 * - repulsion only between nearby nodes, found through a spatial grid (O(n)),
 * - springs along links pulling linked notes to a comfortable distance,
 * - a gentle pull to the centre so islands don't drift away,
 * - "alpha" cooling, so the motion settles and then stops costing anything.
 * Units are abstract; the screen scales them.
 */
class ForceLayout(val size: Int, private val edges: List<Pair<Int, Int>>) {
    val x = FloatArray(size)
    val y = FloatArray(size)
    private val vx = FloatArray(size)
    private val vy = FloatArray(size)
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
        for ((a, b) in edges) {
            val dx = x[b] - x[a]; val dy = y[b] - y[a]
            val d = sqrt(dx * dx + dy * dy).coerceAtLeast(0.01f)
            val f = (d - LINK_DISTANCE) * SPRING * alpha / d
            vx[a] += dx * f; vy[a] += dy * f
            vx[b] -= dx * f; vy[b] -= dy * f
        }
        for (i in 0 until size) {
            vx[i] -= x[i] * GRAVITY * alpha; vy[i] -= y[i] * GRAVITY * alpha
            vx[i] *= DAMPING; vy[i] *= DAMPING
            x[i] += vx[i]; y[i] += vy[i]
        }
        alpha *= COOLING
        return true
    }

    private fun repel() {
        val cells = HashMap<Long, MutableList<Int>>(size)
        fun key(cx: Int, cy: Int) = (cx.toLong() shl 32) or (cy.toLong() and 0xffffffffL)
        for (i in 0 until size) cells.getOrPut(key((x[i] / CELL).toInt(), (y[i] / CELL).toInt())) { mutableListOf() } += i
        for (i in 0 until size) {
            val cx = (x[i] / CELL).toInt(); val cy = (y[i] / CELL).toInt()
            for (gx in cx - 1..cx + 1) for (gy in cy - 1..cy + 1) {
                val bucket = cells[key(gx, gy)] ?: continue
                for (j in bucket) {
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
        const val GRAVITY = 0.012f
        const val DAMPING = 0.62f
        /** ~300 ticks from 1 to ALPHA_MIN: about five seconds of gentle motion at 60 fps. */
        const val COOLING = 0.985f
        const val ALPHA_MIN = 0.01f
    }
}
