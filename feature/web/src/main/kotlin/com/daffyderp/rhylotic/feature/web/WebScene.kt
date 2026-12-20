package com.daffyderp.rhylotic.feature.web

import androidx.compose.animation.core.FastOutSlowInEasing
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin

/**
 * The chart's per-frame arithmetic, apart from the drawing calls: where each star is on screen
 * (layout plus drift, then pan and zoom), the threads as line segments, and the lonely notes on
 * their ring. Everything is sized once; a frame writes into the same arrays and allocates nothing
 * (WebSceneTest counts the bytes at 2,000 notes).
 *
 * Indexes 0 until [n] are the linked notes, in layout order; [n] until [total] the lonely notes.
 */
internal class WebScene(val layout: ForceLayout, edges: List<Pair<Int, Int>>, val ringCount: Int) {
    val n = layout.size
    val total = n + ringCount

    /** Screen positions, shared by drawing and hit-testing. */
    val sx = FloatArray(total)
    val sy = FloatArray(total)

    // Each node's drift phase, kept as sines and cosines: with the angle-addition identities a
    // frame needs four trig calls in all instead of two per node (benchmark traces, Phase 4).
    private val phaseSin = FloatArray(n) { sin((it * 2.3999632f) % (2f * PI.toFloat())) }
    private val phaseCos = FloatArray(n) { cos((it * 2.3999632f) % (2f * PI.toFloat())) }
    private val phase2Sin = FloatArray(n) { sin(((it * 2.3999632f) % (2f * PI.toFloat())) * 1.7f) }
    private val phase2Cos = FloatArray(n) { cos(((it * 2.3999632f) % (2f * PI.toFloat())) * 1.7f) }

    // Threads as batched line segments, two per thread through its bow's midpoint: one drawLines
    // call for thousands of threads (benchmark traces, Phase 4).
    private val edgeA = IntArray(edges.size) { edges[it].first }
    private val edgeB = IntArray(edges.size) { edges[it].second }
    val edgeLines = FloatArray(edges.size * 8)
    val litLines = FloatArray(edges.size * 8)
    var edgeFloats = 0; private set
    var litFloats = 0; private set

    // The lonely notes: layout units, placed by [placeRing]; drawn only while [ringShown].
    val ringX = FloatArray(ringCount)
    val ringY = FloatArray(ringCount)
    var ringCx = 0f; private set
    var ringCy = 0f; private set
    var ringR = 0f; private set
    var ringShown = false
    /** On-screen ring stars as (x, y) pairs for one drawPoints call; [ringPoints] fills it. */
    val ringPts = FloatArray(ringCount * 2)

    /** Stars that can be drawn, hit and named: the ring's only while it shows. */
    val visible: Int get() = if (ringShown) total else n

    /** Puts the lonely notes on a ring just outside the chart as laid out now. */
    fun placeRing() {
        val r = ringAround(layout.x, layout.y, n, ringCount, ringX, ringY)
        ringCx = r[0]; ringCy = r[1]; ringR = r[2]
    }

    /** World (layout) position of star [i]. */
    fun worldX(i: Int) = if (i < n) layout.x[i] else ringX[i - n]
    fun worldY(i: Int) = if (i < n) layout.y[i] else ringY[i - n]

    /** Screen positions at zoom [k] and pan ([ox], [oy]), with drift of [amp] layout units at time [t] s. */
    fun place(t: Float, amp: Float, k: Float, ox: Float, oy: Float) {
        val x = layout.x; val y = layout.y
        if (amp > 0f) {
            // sin(a + p) = sin a cos p + cos a sin p;  cos(b + q) = cos b cos q - sin b sin q
            val sa = sin(t * 0.31f) * amp; val ca = cos(t * 0.31f) * amp
            val sb = sin(t * 0.27f) * amp; val cb = cos(t * 0.27f) * amp
            for (i in 0 until n) {
                sx[i] = (x[i] + sa * phaseCos[i] + ca * phaseSin[i]) * k + ox
                sy[i] = (y[i] + cb * phase2Cos[i] - sb * phase2Sin[i]) * k + oy
            }
        } else for (i in 0 until n) {
            sx[i] = x[i] * k + ox
            sy[i] = y[i] * k + oy
        }
        // The ring is still: lonely notes don't drift, and cost nothing while hidden.
        if (ringShown) for (j in 0 until ringCount) {
            sx[n + j] = ringX[j] * k + ox
            sy[n + j] = ringY[j] * k + oy
        }
    }

    /** Thread segments on a [w]×[h] canvas; those of the [selected] star (or -1) go to [litLines]. */
    fun threads(w: Float, h: Float, selected: Int) {
        var ne = 0; var nl = 0
        for (e in edgeA.indices) {
            val a = edgeA[e]; val b = edgeB[e]
            val ax = sx[a]; val ay = sy[a]; val bx = sx[b]; val by = sy[b]
            if ((ax < 0 && bx < 0) || (ay < 0 && by < 0) || (ax > w && bx > w) || (ay > h && by > h)) continue
            // A gentle bow, always to the same side, like threads pinned between pins: the
            // midpoint of the quadratic bow, (a + 2m + b) / 4, with m offset sideways.
            val qx = (ax + bx) / 2 - (by - ay) * 0.06f
            val qy = (ay + by) / 2 + (bx - ax) * 0.06f
            val lit = selected >= 0 && (a == selected || b == selected)
            val arr = if (lit) litLines else edgeLines
            var o = if (lit) nl else ne
            arr[o++] = ax; arr[o++] = ay; arr[o++] = qx; arr[o++] = qy
            arr[o++] = qx; arr[o++] = qy; arr[o++] = bx; arr[o++] = by
            if (lit) nl = o else ne = o
        }
        edgeFloats = ne; litFloats = nl
    }

    /** Writes the on-screen ring stars into [ringPts]; returns how many floats. */
    fun ringPoints(w: Float, h: Float, margin: Float): Int {
        if (!ringShown) return 0
        var o = 0
        for (j in 0 until ringCount) {
            val x = sx[n + j]; val y = sy[n + j]
            if (x < -margin || y < -margin || x > w + margin || y > h + margin) continue
            ringPts[o++] = x; ringPts[o++] = y
        }
        return o
    }
}

/** Lonely notes stand at least this far (layout units) outside the chart's box. */
internal const val RING_GAP = 90f
/** And at least this far apart round the ring. */
internal const val RING_SPACING = 30f

/**
 * Places [count] points evenly round a ring outside the bounding box of the first [n] points of
 * [x]/[y], the first at the top and on clockwise (the newest lonely note first). Returns the
 * ring's centre and radius as [cx, cy, r].
 */
internal fun ringAround(x: FloatArray, y: FloatArray, n: Int, count: Int, outX: FloatArray, outY: FloatArray): FloatArray {
    var minX = 0f; var maxX = 0f; var minY = 0f; var maxY = 0f
    if (n > 0) {
        minX = Float.MAX_VALUE; maxX = -Float.MAX_VALUE; minY = Float.MAX_VALUE; maxY = -Float.MAX_VALUE
        for (i in 0 until n) { minX = minOf(minX, x[i]); maxX = maxOf(maxX, x[i]); minY = minOf(minY, y[i]); maxY = maxOf(maxY, y[i]) }
    }
    val cx = (minX + maxX) / 2; val cy = (minY + maxY) / 2
    // Past the box's corners (its half-diagonal), so no lonely star sits among linked ones.
    val half = hypot(maxX - minX, maxY - minY) / 2
    val r = maxOf(half + maxOf(RING_GAP, half * 0.12f), count * RING_SPACING / (2 * PI.toFloat()))
    for (j in 0 until count) {
        val a = -PI.toFloat() / 2 + j * 2 * PI.toFloat() / count
        outX[j] = cx + cos(a) * r
        outY[j] = cy + sin(a) * r
    }
    return floatArrayOf(cx, cy, r)
}

// ------------------------------------------------------------------ the camera's flight

/** How long a flight to a note takes; with reduced motion the camera jumps. */
internal const val FLY_MS = 450

/** A camera: zoom and the screen position of the layout's origin. */
internal class Camera(var scale: Float = 1f, var x: Float = 0f, var y: Float = 0f)

/**
 * The camera [t] (0..1) of the way from (s0, x0, y0) to (s1, x1, y1). The layout point under the
 * screen point ([ax], [ay]) glides in a straight line while the zoom eases geometrically; a far
 * flight rises (zooms out) midway, as a map does, so the stars in between pass at a readable pace.
 * Ends exactly on the target.
 */
internal fun flyCamera(
    out: Camera, s0: Float, x0: Float, y0: Float, s1: Float, x1: Float, y1: Float,
    ax: Float, ay: Float, viewW: Float, viewH: Float, t: Float,
) {
    if (t >= 1f) { out.scale = s1; out.x = x1; out.y = y1; return }
    if (t <= 0f) { out.scale = s0; out.x = x0; out.y = y0; return }
    val e = FastOutSlowInEasing.transform(t)
    val w0x = (ax - x0) / s0; val w0y = (ay - y0) / s0
    val w1x = (ax - x1) / s1; val w1y = (ay - y1) / s1
    val far = hypot(w1x - w0x, w1y - w0y) * minOf(s0, s1) / maxOf(viewW, viewH, 1f)
    val rise = ((far - 0.6f) * 0.6f).coerceIn(0f, 1.2f)
    val s = exp(ln(s0) + (ln(s1) - ln(s0)) * e) / (1f + rise * sin(PI.toFloat() * e))
    val wx = w0x + (w1x - w0x) * e; val wy = w0y + (w1y - w0y) * e
    out.scale = s; out.x = ax - wx * s; out.y = ay - wy * s
}
