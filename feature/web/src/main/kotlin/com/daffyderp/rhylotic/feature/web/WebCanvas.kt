package com.daffyderp.rhylotic.feature.web

import androidx.compose.ui.platform.testTag
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.data.WebGraph
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyPalette
import com.daffyderp.rhylotic.core.designsystem.SharedKeys
import com.daffyderp.rhylotic.core.designsystem.reducedMotion
import com.daffyderp.rhylotic.core.designsystem.sharedElement
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The Web as a celestial chart (DESIGN.md §2 showpiece). Notes are stars coloured by folder and
 * sized by links; links are curved threads; an engraved graticule (AGSL on Android 13+) moves
 * with the chart, and in the dark themes the sky has nebula and twinkling dust.
 *
 * Cost per frame stays flat at 2,000 notes: nodes are bucketed by colour, size and dimming into
 * one flat float array and drawn with a handful of point calls; links are two reusable paths;
 * nothing is allocated per frame. Physics runs only until settled; after that only the drift moves.
 */
@Composable
internal fun WebChart(
    graph: WebGraph,
    layout: ForceLayout,
    initialFocus: String?,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    centreRequest: String?,
    onCentred: () -> Unit,
    onOpen: (String) -> Unit,
    bottomRoom: Float,
) {
    val p = Rhy.palette
    val density = LocalDensity.current
    val inspection = LocalInspectionMode.current
    val still = inspection || reducedMotion()
    val px = with(density) { 1.dp.toPx() }
    val measurer = rememberTextMeasurer(cacheSize = 160)
    val labelStyle = Rhy.type.caption.copy(fontSize = 12.5.sp, lineHeight = 16.sp, color = p.ink)
    val labels = remember(graph, labelStyle) { HashMap<Int, TextLayoutResult>() }
    val onSelectNow by rememberUpdatedState(onSelect)
    val onOpenNow by rememberUpdatedState(onOpen)

    // Folders → colours: the largest folders get the strongest hues.
    val groupIndex = remember(graph) { groupIndexOf(graph) }
    val colours = remember(p) { webColours(p) }
    val paints = remember(p) { WebPaints(p, colours) }

    var frame by remember { mutableIntStateOf(0) }
    var clock by remember { mutableLongStateOf(0L) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val size = IntSize(constraints.maxWidth, constraints.maxHeight)
        val initial = remember(graph, size) {
            if (inspection) layout.settle()
            initialFocus?.takeIf { graph.nodes.size > SHOW_WHOLE_UP_TO }?.let(graph::indexOf)?.takeIf { it >= 0 }
                ?.let { centredOn(layout, it, size, 1.4f) }
                ?: fitAll(layout, size, labelRoom = 36 * px, topRoom = 64 * px, bottomRoom = bottomRoom)
        }
        var scale by remember(initial) { mutableFloatStateOf(if (still) initial.first else initial.first * 0.82f) }
        var offset by remember(initial) { mutableStateOf(initial.second) }
        val reveal = remember(initial) { Animatable(if (still) 1f else 0f) }
        LaunchedEffect(initial) {
            if (still) return@LaunchedEffect
            // Fit to the screen on open: the chart settles in from a little farther away.
            val from = scale; val centre = Offset(size.width / 2f, size.height / 2f)
            val fromOffset = offset
            launch { reveal.animateTo(1f, spring(dampingRatio = 1f, stiffness = 120f)) }
            androidx.compose.animation.core.animate(0f, 1f, animationSpec = spring(dampingRatio = 0.9f, stiffness = 90f)) { t, _ ->
                val s = from + (initial.first - from) * t
                // Zoom about the centre, landing exactly on the fitted offset.
                val base = centre - (centre - fromOffset) * (s / from)
                offset = androidx.compose.ui.geometry.lerp(base, initial.second, t)
                scale = s
            }
        }

        val neighbours = remember(graph) {
            Array(graph.nodes.size) { IntArray(0) }.also { adj ->
                val lists = Array(graph.nodes.size) { ArrayList<Int>() }
                graph.edges.forEach { (a, b) -> lists[a] += b; lists[b] += a }
                for (i in lists.indices) adj[i] = lists[i].toIntArray()
            }
        }
        val rank = remember(graph) {
            IntArray(graph.nodes.size).also { r -> (0 until graph.nodes.size).sortedByDescending { graph.nodes[it].degree }.forEachIndexed { k, i -> r[i] = k } }
        }
        val byDegree = remember(graph) { (0 until graph.nodes.size).sortedByDescending { graph.nodes[it].degree }.toIntArray() }
        val selectedIndex = selectedId?.let(graph::indexOf)?.takeIf { it >= 0 }
        val highlighted = remember(selectedIndex, graph) { selectedIndex?.let { BooleanArray(graph.nodes.size).also { h -> h[it] = true; neighbours[it].forEach { n -> h[n] = true } } } }
        val focus = remember { Animatable(0f) }
        LaunchedEffect(selectedIndex) { focus.animateTo(if (selectedIndex != null) 1f else 0f, spring(dampingRatio = 0.9f, stiffness = 260f)) }

        // Physics while it moves, then ambient drift (unless motion is reduced).
        if (!inspection) LaunchedEffect(layout) {
            val start = withFrameNanos { it }
            while (true) {
                withFrameNanos { now -> clock = now - start }
                // The physics tick runs on a background core, so the frame's main-thread work is
                // only drawing. Drawing may read positions mid-tick: a node is at worst one tick
                // (well under a pixel at rest) behind its neighbours, never torn.
                if (!layout.settled) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    android.os.Trace.beginSection("web.layoutStep"); layout.step(); android.os.Trace.endSection()
                }
                frame++
                if (layout.settled && still) break
            }
        }

        // Draw positions: layout plus drift, shared by drawing and hit-testing.
        val sx = remember(layout) { FloatArray(layout.size) }
        val sy = remember(layout) { FloatArray(layout.size) }
        // Each node's drift phase, kept as sines and cosines: with the angle-addition identities a
        // frame needs four trig calls in all instead of two per node (benchmark traces, Phase 4).
        val phaseSin = remember(layout) { FloatArray(layout.size) { sin((it * 2.3999632f) % (2f * PI.toFloat())) } }
        val phaseCos = remember(layout) { FloatArray(layout.size) { cos((it * 2.3999632f) % (2f * PI.toFloat())) } }
        val phase2Sin = remember(layout) { FloatArray(layout.size) { sin(((it * 2.3999632f) % (2f * PI.toFloat())) * 1.7f) } }
        val phase2Cos = remember(layout) { FloatArray(layout.size) { cos(((it * 2.3999632f) % (2f * PI.toFloat())) * 1.7f) } }
        fun place() {
            val t = clock / 1e9f
            val amp = if (still) 0f else DRIFT * (1f - layout.alpha).coerceIn(0f, 1f)
            val k = scale; val ox = offset.x; val oy = offset.y
            val x = layout.x; val y = layout.y
            if (amp > 0f) {
                // sin(a + p) = sin a cos p + cos a sin p;  cos(b + q) = cos b cos q - sin b sin q
                val sa = sin(t * 0.31f) * amp; val ca = cos(t * 0.31f) * amp
                val sb = sin(t * 0.27f) * amp; val cb = cos(t * 0.27f) * amp
                for (i in 0 until layout.size) {
                    sx[i] = (x[i] + sa * phaseCos[i] + ca * phaseSin[i]) * k + ox
                    sy[i] = (y[i] + cb * phase2Cos[i] - sb * phase2Sin[i]) * k + oy
                }
            } else for (i in 0 until layout.size) {
                sx[i] = x[i] * k + ox
                sy[i] = y[i] * k + oy
            }
        }
        fun radius(i: Int) = (2.6f + sqrt(graph.nodes[i].degree.toFloat()) * 1.5f).coerceAtMost(11f) * px

        LaunchedEffect(centreRequest, graph) {
            val target = centreRequest?.let(graph::indexOf)?.takeIf { it >= 0 } ?: return@LaunchedEffect
            val (toScale, toOffset) = centredOn(layout, target, size, maxOf(scale, 1.4f))
            onCentred()
            val fromScale = scale; val fromOffset = offset
            androidx.compose.animation.core.animate(0f, 1f, animationSpec = spring(dampingRatio = 0.9f, stiffness = 200f)) { t, _ ->
                scale = fromScale + (toScale - fromScale) * t
                offset = androidx.compose.ui.geometry.lerp(fromOffset, toOffset, t)
            }
        }

        val scope = rememberCoroutineScope()
        val background = remember(p) { WebBackground(p) }
        // Threads as batched line segments, two per thread through its bow's midpoint: one
        // drawLines call for thousands of threads, where stroking one long path was the most
        // expensive thing on the render thread (benchmark traces, Phase 4).
        val edgeA = remember(graph) { IntArray(graph.edges.size) { graph.edges[it].first } }
        val edgeB = remember(graph) { IntArray(graph.edges.size) { graph.edges[it].second } }
        val edgeLines = remember(graph) { FloatArray(graph.edges.size * 8) }
        val litLines = remember(graph) { FloatArray(graph.edges.size * 8) }
        val buckets = remember(layout) { NodeBuckets(layout.size) }
        val taken = remember { ArrayList<Rect>(64) }

        Canvas(
            Modifier.fillMaxSize().testTag("web")
                .semantics { contentDescription = "Web of ${graph.nodes.size} notes and ${graph.edges.size} links. Use Find a note to browse them as a list." }
                .pointerInput(graph) {
                    // Pan and pinch with fling: the chart glides on after a quick swipe.
                    val tracker = VelocityTracker()
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        tracker.resetTracking()
                        var moved = false
                        do {
                            val event = awaitPointerEvent()
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (zoom != 1f || pan != Offset.Zero) {
                                if (!moved && hypot(pan.x, pan.y) < viewConfiguration.touchSlop / 4 && zoom == 1f) continue
                                moved = true
                                val newScale = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
                                offset = centroid - (centroid - offset) * (newScale / scale) + pan
                                scale = newScale
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                            if (event.changes.size == 1) tracker.addPosition(event.changes[0].uptimeMillis, event.changes[0].position)
                        } while (event.changes.any { it.pressed })
                        if (moved && !still) {
                            val v = tracker.calculateVelocity()
                            scope.launch {
                                coroutineScope {
                                    launch { animateDecay(offset.x, v.x, androidx.compose.animation.core.FloatExponentialDecaySpec(frictionMultiplier = 1.6f)) { x, _ -> offset = Offset(x, offset.y) } }
                                    launch { animateDecay(offset.y, v.y, androidx.compose.animation.core.FloatExponentialDecaySpec(frictionMultiplier = 1.6f)) { y, _ -> offset = Offset(offset.x, y) } }
                                }
                            }
                        }
                    }
                }
                .pointerInput(graph) {
                    fun hit(at: Offset): Int? {
                        var best: Int? = null; var bestD = 28.dp.toPx()
                        for (i in 0 until layout.size) {
                            val d = hypot(sx[i] - at.x, sy[i] - at.y)
                            if (d < bestD) { bestD = d; best = i }
                        }
                        return best
                    }
                    detectTapGestures(
                        onTap = { at -> onSelectNow(hit(at)?.let { graph.nodes[it].id }) },
                        onDoubleTap = { at -> hit(at)?.let { onOpenNow(graph.nodes[it].id) } },
                    )
                },
        ) {
            frame // each tick redraws
            android.os.Trace.beginSection("web.frame")
            android.os.Trace.beginSection("web.place")
            place()
            android.os.Trace.endSection()
            val f = focus.value
            val shown = reveal.value
            android.os.Trace.beginSection("web.sky")
            background.draw(this, offset, scale, clock / 1e9f, inspection)
            android.os.Trace.endSection()

            // ---- threads
            android.os.Trace.beginSection("web.threads")
            val n = layout.size
            val w = this.size.width; val h = this.size.height
            var ne = 0; var nl = 0
            for (k in edgeA.indices) {
                val a = edgeA[k]; val b = edgeB[k]
                val ax = sx[a]; val ay = sy[a]; val bx = sx[b]; val by = sy[b]
                if ((ax < 0 && bx < 0) || (ay < 0 && by < 0) || (ax > w && bx > w) || (ay > h && by > h)) continue
                // A gentle bow, always to the same side, like threads pinned between pins: the
                // midpoint of the quadratic bow, (a + 2m + b) / 4, with m offset sideways.
                val qx = (ax + bx) / 2 - (by - ay) * 0.06f
                val qy = (ay + by) / 2 + (bx - ax) * 0.06f
                val lit = highlighted != null && (a == selectedIndex || b == selectedIndex)
                val arr = if (lit) litLines else edgeLines
                var o = if (lit) nl else ne
                arr[o++] = ax; arr[o++] = ay; arr[o++] = qx; arr[o++] = qy
                arr[o++] = qx; arr[o++] = qy; arr[o++] = bx; arr[o++] = by
                if (lit) nl = o else ne = o
            }
            val zoomFade = ((scale - MIN_SCALE) / 1.2f).coerceIn(0.35f, 1f)
            drawIntoCanvas { c ->
                paints.edge.alpha = (255 * paints.edgeAlpha * zoomFade * shown * (1f - 0.82f * f)).toInt()
                paints.edge.strokeWidth = (0.8f + 0.4f * zoomFade) * px
                if (ne > 0) c.nativeCanvas.drawLines(edgeLines, 0, ne, paints.edge)
                if (f > 0f && nl > 0) {
                    paints.edgeLit.alpha = (255 * f * shown).toInt()
                    paints.edgeLit.strokeWidth = 1.8f * px
                    c.nativeCanvas.drawLines(litLines, 0, nl, paints.edgeLit)
                }
            }
            android.os.Trace.endSection()

            // ---- stars, batched by colour, size and dimming
            android.os.Trace.beginSection("web.stars")
            buckets.fill(n, groupIndex, colours.size, highlighted, sx, sy, w, h) { i -> radius(i) / px }
            drawIntoCanvas { c ->
                val canvas = c.nativeCanvas
                buckets.forEach { colour, sizeLevel, dim, pts, start, count ->
                    val r = NodeBuckets.levelRadius(sizeLevel) * px
                    val fade = shown * (if (dim) 1f - 0.75f * f else 1f)
                    paints.drawStars(canvas, colour, r, fade, pts, start, count)
                }
            }
            android.os.Trace.endSection()

            // ---- the selection: a lamplit ring that breathes
            if (selectedIndex != null) {
                val cpos = Offset(sx[selectedIndex], sy[selectedIndex])
                val r = radius(selectedIndex)
                val breathe = if (still) 0f else (sin(clock / 1e9f * 2.2f) + 1f) / 2f
                drawCircle(p.accent.copy(alpha = 0.16f * f), r * (3.2f + 0.5f * breathe), cpos)
                drawCircle(p.accent.copy(alpha = f), r + 4.5f * px, cpos, style = Stroke(1.6f * px))
            }

            // ---- labels: more appear as you zoom in; the selection's neighbours first when focused
            android.os.Trace.beginSection("web.labels")
            taken.clear()
            val budget = labelBudget(scale, initial.first)
            var drawn = 0
            fun label(i: Int, alpha: Float) {
                if (drawn >= MAX_LABELS) return
                val x = sx[i]; val y = sy[i]
                if (x < 0 || y < 0 || x > w || y > h) return
                val t = labels.getOrPut(i) { measurer.measure(graph.nodes[i].title.take(40), labelStyle) }
                val topLeft = Offset(x - t.size.width / 2f, y + radius(i) + 4f * px)
                val rect = Rect(topLeft, Size(t.size.width.toFloat(), t.size.height.toFloat())).inflate(3f * px)
                for (r in taken) if (r.overlaps(rect)) return
                taken += rect
                drawRoundRect(paints.labelBack.copy(alpha = paints.labelBack.alpha * alpha), rect.topLeft, rect.size, androidx.compose.ui.geometry.CornerRadius(4f * px))
                drawText(t, topLeft = topLeft, alpha = alpha)
                drawn++
            }
            if (selectedIndex != null && f > 0.05f) {
                label(selectedIndex, shown)
                for (nb in neighbours[selectedIndex]) label(nb, shown * f)
            }
            for (k in byDegree.indices) {
                val i = byDegree[k]
                if (rank[i] >= budget) break
                if (highlighted != null && highlighted[i] && f > 0.05f) continue
                // The last few labels within the budget fade in as the zoom reaches them.
                val edge = ((budget - rank[i]) / 3f).coerceIn(0f, 1f)
                val dim = if (highlighted != null) 1f - 0.8f * f else 1f
                label(i, shown * edge * dim)
            }
            android.os.Trace.endSection()
            android.os.Trace.endSection() // web.frame
        }

        // The selected star as a shared element: opening the note grows its page out of the star.
        if (selectedIndex != null && !inspection) {
            val r = radius(selectedIndex)
            val d = with(density) { (r * 2.4f).toDp() }
            Box(
                Modifier
                    .offset { IntOffset((sx[selectedIndex] - r * 1.2f).roundToInt(), (sy[selectedIndex] - r * 1.2f).roundToInt()) }
                    .size(d)
                    .sharedElement(SharedKeys.note(graph.nodes[selectedIndex].id)),
            )
        }
    }
}

// ------------------------------------------------------------------ colour

/** Folder index per node: 0 is the largest folder; notes outside folders get the last colour. */
private fun groupIndexOf(graph: WebGraph): IntArray {
    val counts = graph.nodes.mapNotNull { it.group }.groupingBy { it }.eachCount()
    val order = counts.entries.sortedByDescending { it.value }.map { it.key }
    val idx = order.withIndex().associate { (i, g) -> g to minOf(i, WEB_HUES - 2) }
    return IntArray(graph.nodes.size) { i -> graph.nodes[i].group?.let { idx[it] } ?: (WEB_HUES - 1) }
}

private const val WEB_HUES = 9

/** Eight folder hues tuned to each theme, then a neutral for notes outside folders. */
internal fun webColours(p: RhyPalette): List<Color> = if (!p.dark) listOf(
    Color(0xFF7B2C30), Color(0xFF2F5040), Color(0xFFA27A32), Color(0xFF3E5873),
    Color(0xFF6A3C5E), Color(0xFF2E6A6A), Color(0xFF9A5634), Color(0xFF6B6B2E), Color(0xFF5E554A),
) else listOf(
    Color(0xFFE7B08F), Color(0xFF9DCBA6), Color(0xFFE8C67E), Color(0xFFA3BCDF),
    Color(0xFFD0A6CA), Color(0xFF8ED0C8), Color(0xFFE9A880), Color(0xFFCDCE8E), Color(0xFFCFC8B6),
)

private class WebPaints(val p: RhyPalette, colours: List<Color>) {
    val edgeAlpha = if (p.dark) 0.30f else 0.34f
    val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = (if (p.dark) p.ink else p.inkSoft).toArgb(); strokeCap = Paint.Cap.BUTT }
    val edgeLit = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = p.accent.toArgb(); strokeCap = Paint.Cap.ROUND }
    val labelBack = (if (p.dark) p.canvas else p.page).copy(alpha = 0.78f)
    private val core = colours.map { c -> Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.toArgb(); strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE } }
    private val glow = colours.map { c -> Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.toArgb(); strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE } }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (if (p.dark) Color.Black else p.ink).toArgb(); strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE }
    private val heart = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (if (p.dark) Color(0xFFFFF6E4) else p.raised).toArgb(); strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE }

    /** One bucket of stars: a soft wash (paper) or glow (dark), an ink rim, the body, a bright heart. */
    fun drawStars(canvas: android.graphics.Canvas, colour: Int, r: Float, fade: Float, pts: FloatArray, start: Int, count: Int) {
        if (count == 0) return
        val off = start * 2; val len = count * 2
        val g = glow[colour]
        if (p.dark) {
            g.strokeWidth = r * 8.4f; g.alpha = (255 * 0.06f * fade).toInt(); canvas.drawPoints(pts, off, len, g)
            g.strokeWidth = r * 4.2f; g.alpha = (255 * 0.15f * fade).toInt(); canvas.drawPoints(pts, off, len, g)
        } else {
            g.strokeWidth = r * 3.8f; g.alpha = (255 * 0.16f * fade).toInt(); canvas.drawPoints(pts, off, len, g)
            rim.strokeWidth = r * 2f + 2.2f; rim.alpha = (255 * 0.55f * fade).toInt(); canvas.drawPoints(pts, off, len, rim)
        }
        val c = core[colour]
        c.strokeWidth = r * 2f; c.alpha = (255 * fade).toInt(); canvas.drawPoints(pts, off, len, c)
        heart.strokeWidth = r * 0.7f; heart.alpha = (255 * (if (p.dark) 0.75f else 0.5f) * fade).toInt(); canvas.drawPoints(pts, off, len, heart)
    }
}

// ------------------------------------------------------------------ batching

/**
 * Sorts on-screen nodes into buckets of (colour, size level, dimmed) inside one flat array, by
 * counting sort, so each bucket is one drawPoints call. Reused every frame: no allocation.
 */
private class NodeBuckets(capacity: Int) {
    private val pts = FloatArray(capacity * 2)
    private var counts = IntArray(0)
    private var starts = IntArray(0)
    private val key = IntArray(capacity)
    private var colours = 0

    fun fill(n: Int, group: IntArray, colourCount: Int, highlighted: BooleanArray?, sx: FloatArray, sy: FloatArray, w: Float, h: Float, radius: (Int) -> Float) {
        colours = colourCount
        val buckets = colourCount * LEVELS * 2
        if (counts.size != buckets) { counts = IntArray(buckets); starts = IntArray(buckets + 1) } else counts.fill(0)
        val margin = 60f
        for (i in 0 until n) {
            if (sx[i] < -margin || sy[i] < -margin || sx[i] > w + margin || sy[i] > h + margin) { key[i] = -1; continue }
            val dim = highlighted != null && !highlighted[i]
            val k = ((group[i] * LEVELS) + level(radius(i))) * 2 + if (dim) 1 else 0
            key[i] = k; counts[k]++
        }
        starts[0] = 0
        for (b in 0 until buckets) starts[b + 1] = starts[b] + counts[b]
        counts.fill(0)
        for (i in 0 until n) {
            val k = key[i]; if (k < 0) continue
            val at = (starts[k] + counts[k]++) * 2
            pts[at] = sx[i]; pts[at + 1] = sy[i]
        }
    }

    /** Dimmed buckets first, so the lit constellation draws on top. */
    inline fun forEach(block: (colour: Int, level: Int, dim: Boolean, pts: FloatArray, start: Int, count: Int) -> Unit) {
        for (dimPass in intArrayOf(1, 0)) for (c in 0 until colours) for (l in 0 until LEVELS) {
            val k = (c * LEVELS + l) * 2 + dimPass
            block(c, l, dimPass == 1, pts, starts[k], starts[k + 1] - starts[k])
        }
    }

    companion object {
        const val LEVELS = 7
        private val radii = floatArrayOf(3f, 4f, 5f, 6.3f, 7.6f, 9f, 11f)
        fun levelRadius(level: Int) = radii[level]
        /** A radius in dp → the nearest size level at or above it. */
        fun level(rDp: Float): Int { var l = 0; while (l < LEVELS - 1 && rDp > radii[l] * 1.08f) l++; return l }
    }
}

// ------------------------------------------------------------------ background

/**
 * The chart's ground: an engraved graticule (rings every 160 units around the centre, a radial
 * line every 30°) that moves with pan and zoom, and in dark themes a night sky with faint nebula
 * and twinkling dust at a slower parallax. AGSL on Android 13+, simple drawing elsewhere.
 */
private class WebBackground(val p: RhyPalette) {
    private val shader: Any? = if (Build.VERSION.SDK_INT >= 33) runCatching { Agsl.make(p) }.getOrNull() else null

    fun draw(scope: DrawScope, origin: Offset, scale: Float, time: Float, inspection: Boolean) {
        val s = shader
        if (!inspection && s != null && Build.VERSION.SDK_INT >= 33) {
            Agsl.update(s, scope.size, origin, scale, time)
            scope.drawRect(ShaderBrush(s as RuntimeShader))
        } else fallback(scope, origin, scale)
    }

    private fun fallback(scope: DrawScope, origin: Offset, scale: Float) = with(scope) {
        if (p.dark) drawRect(Brush.radialGradient(listOf(lerp(p.canvas, p.accent, 0.05f), p.canvas), center = Offset(size.width * 0.5f, size.height * 0.4f), radius = size.maxDimension * 0.8f))
        val line = p.ink.copy(alpha = if (p.dark) 0.07f else 0.09f)
        val step = 160f * scale
        if (step < 18f) return@with
        val far = hypot(maxOf(origin.x, size.width - origin.x), maxOf(origin.y, size.height - origin.y))
        var r = step
        while (r < far) { drawCircle(line, r, origin, style = Stroke(1f)); r += step }
        for (k in 0 until 12) {
            val a = k * PI / 6
            drawLine(line, origin + Offset((cos(a) * step).toFloat(), (sin(a) * step).toFloat()), origin + Offset((cos(a) * far).toFloat(), (sin(a) * far).toFloat()), strokeWidth = 1f)
        }
    }

    @RequiresApi(33)
    private object Agsl {
        private const val SRC = """
            uniform float2 res;
            uniform float2 origin;
            uniform float scale;
            uniform float time;
            uniform float dark;
            layout(color) uniform half4 inkC;
            layout(color) uniform half4 skyA;
            layout(color) uniform half4 skyB;
            float hash(float2 q) { q = fract(q * float2(123.34, 456.21)); q += dot(q, q + 45.32); return fract(q.x * q.y); }
            float noise(float2 q) {
                float2 i = floor(q); float2 f = fract(q); f = f * f * (3.0 - 2.0 * f);
                return mix(mix(hash(i), hash(i + float2(1, 0)), f.x), mix(hash(i + float2(0, 1)), hash(i + float2(1, 1)), f.x), f.y);
            }
            half4 main(float2 xy) {
                float2 w = (xy - origin) / scale;
                float r = length(w);
                float ringPx = abs(fract(r / 160.0 + 0.5) - 0.5) * 160.0 * scale;
                float ring = (1.0 - smoothstep(0.0, 1.1, ringPx)) * step(80.0, r);
                float seg = 0.5235988;
                float ang = atan(w.y, w.x);
                float radPx = abs(fract(ang / seg + 0.5) - 0.5) * seg * r * scale;
                float radial = (1.0 - smoothstep(0.0, 0.9, radPx)) * smoothstep(60.0, 200.0, r);
                float lines = max(ring, radial * 0.7) * smoothstep(14.0, 40.0, 160.0 * scale);
                if (dark > 0.5) {
                    float2 nq = w * 0.0035;
                    float neb = noise(nq + 3.7) * 0.65 + noise(nq * 2.7 + 9.1) * 0.35;
                    float2 uv = xy / res - 0.5;
                    float vig = 1.0 - smoothstep(0.25, 0.85, length(uv * float2(1.0, 0.8)));
                    half3 col = mix(skyA.rgb, skyB.rgb, half(smoothstep(0.35, 0.95, neb)));
                    col *= half(0.72 + 0.28 * vig);
                    float2 dq = (xy - origin * 0.35) / 7.0;
                    float hcell = hash(floor(dq));
                    float d = length(fract(dq) - 0.5);
                    float twinkle = 0.55 + 0.45 * sin(time * 1.3 + hcell * 60.0);
                    float star = step(0.986, hcell) * (1.0 - smoothstep(0.05, 0.22, d)) * twinkle;
                    col += half3(star * 0.55);
                    col = mix(col, inkC.rgb, half(lines * 0.13));
                    return half4(col, 1.0);
                }
                float a = lines * 0.11;
                return half4(inkC.rgb * half(a), half(a));
            }
        """

        fun make(p: RhyPalette): RuntimeShader = RuntimeShader(SRC).apply {
            setFloatUniform("dark", if (p.dark) 1f else 0f)
            setColorUniform("inkC", p.ink.toArgb())
            setColorUniform("skyA", p.canvas.toArgb())
            setColorUniform("skyB", lerp(p.canvas, lerp(p.forest, p.accent, 0.4f), 0.16f).toArgb())
        }

        fun update(s: Any, size: Size, origin: Offset, scale: Float, time: Float) {
            val sh = s as RuntimeShader
            sh.setFloatUniform("res", size.width, size.height)
            sh.setFloatUniform("origin", origin.x, origin.y)
            sh.setFloatUniform("scale", scale)
            sh.setFloatUniform("time", time)
        }
    }
}

// ------------------------------------------------------------------ layout helpers

/** Webs up to this size open fitted to the screen, even when started from a note. */
internal const val SHOW_WHOLE_UP_TO = 80

/** Most labels drawn at once: beyond this, names overlap and the chart turns to noise. */
private const val MAX_LABELS = 60
private const val MIN_SCALE = 0.12f
private const val MAX_SCALE = 6f

/** How far a settled star wanders, in layout units: enough to feel alive, never enough to misread. */
private const val DRIFT = 1.6f

/** Names shown at this zoom, by link rank: a handful when fitted, more as you lean in. */
internal fun labelBudget(scale: Float, fitScale: Float): Int {
    val zoom = (scale / fitScale.coerceAtLeast(0.01f)).coerceAtLeast(0.3f)
    return (8f * zoom * zoom).toInt().coerceIn(4, 400)
}

/** Scale and offset that show the whole layout with a margin. */
internal fun fitAll(layout: ForceLayout, size: IntSize, labelRoom: Float = 0f, topRoom: Float = 0f, bottomRoom: Float = labelRoom): Pair<Float, Offset> {
    if (layout.size == 0 || size.width == 0) return 1f to Offset(size.width / 2f, size.height / 2f)
    var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
    for (i in 0 until layout.size) { minX = minOf(minX, layout.x[i]); maxX = maxOf(maxX, layout.x[i]); minY = minOf(minY, layout.y[i]); maxY = maxOf(maxY, layout.y[i]) }
    val w = (maxX - minX).coerceAtLeast(1f); val h = (maxY - minY).coerceAtLeast(1f)
    val availW = (size.width - 2 * labelRoom).coerceAtLeast(size.width * 0.5f)
    val availH = (size.height - topRoom - bottomRoom).coerceAtLeast(size.height * 0.35f)
    val scale = minOf(availW / w, availH / h).coerceIn(MIN_SCALE, 2.5f)
    return scale to Offset(size.width / 2f - (minX + w / 2) * scale, topRoom + availH / 2f - (minY + h / 2) * scale)
}

/** Scale and offset that put node [i] a little above the middle (the selection card sits below). */
internal fun centredOn(layout: ForceLayout, i: Int, size: IntSize, scale: Float): Pair<Float, Offset> =
    scale to Offset(size.width / 2f - layout.x[i] * scale, size.height * 0.38f - layout.y[i] * scale)
