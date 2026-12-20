package com.daffyderp.rhylotic.feature.web

import androidx.compose.ui.platform.testTag
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Text
import com.daffyderp.rhylotic.core.data.WebGraph
import com.daffyderp.rhylotic.core.data.WebNode
import com.daffyderp.rhylotic.core.designsystem.RhyCard
import kotlinx.coroutines.Job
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
/**
 * For tests: when set, each frame reports the plates of the names it drew (canvas px, in the order
 * placed) and their texts. Null in the app, so drawing allocates nothing for it.
 */
@androidx.annotation.VisibleForTesting
var webLabelProbe: ((plates: List<androidx.compose.ui.geometry.Rect>, names: List<String>) -> Unit)? = null

/** For tests: when set, each frame reports where a note's star is (canvas px), or null when it isn't drawn. */
@androidx.annotation.VisibleForTesting
var webStarProbe: ((positionOf: (String) -> Offset?) -> Unit)? = null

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
    /** Controls drawn over the chart (canvas px): no name is placed under them. */
    keepClear: List<androidx.compose.ui.geometry.Rect> = emptyList(),
    /** The height (px) of the controls over the chart's top: fitting the whole Web keeps its stars below them. */
    topRoom: Float = 0f,
    /** When this changes the whole-Web fit is worked out again (a measurement it depends on arrived). */
    fitKey: Any? = null,
    /** Notes with no links, drawn as dim stars on a ring outside the chart while [showRing]. */
    lonely: List<WebNode> = emptyList(),
    showRing: Boolean = false,
    /** Each increase flies the camera out to show the chart and its ring. */
    ringFitRequest: Int = 0,
    /** The first lines of a note for the long-press preview (null: none to show). */
    notePreview: suspend (String) -> String? = { null },
    /** For screenshots: the note whose preview is open, as if long-pressed. */
    initialPreview: String? = null,
) {
    val p = Rhy.palette
    val density = LocalDensity.current
    val inspection = LocalInspectionMode.current
    val still = inspection || reducedMotion()
    val px = with(density) { 1.dp.toPx() }
    val measurer = rememberTextMeasurer(cacheSize = 160)
    val labelStyle = Rhy.type.caption.copy(fontSize = 12.5.sp, lineHeight = 16.sp, color = p.ink)  // full ink: ≥ 4.5:1 on its plate
    val onSelectNow by rememberUpdatedState(onSelect)
    val onOpenNow by rememberUpdatedState(onOpen)
    val haptics = LocalHapticFeedback.current

    // Folders → colours: the largest folders get the strongest hues.
    val groupIndex = remember(graph) { groupIndexOf(graph) }
    val style = remember(p) { webStyle(p) }
    val colours = style.stars
    val paints = remember(style, px) { WebPaints(style, px) }

    // Linked notes first (layout order), then the lonely ones (ring order).
    val scene = remember(layout, graph, lonely) { WebScene(layout, graph.edges, lonely.size) }
    val n = scene.n
    // Text measured once per name; an array, not a map, so a frame boxes no Int keys.
    val labels = remember(scene, labelStyle) { arrayOfNulls<TextLayoutResult>(scene.total) }
    fun idOf(i: Int) = if (i < n) graph.nodes[i].id else lonely[i - n].id
    fun titleOf(i: Int) = if (i < n) graph.nodes[i].title else lonely[i - n].title
    fun degreeOf(i: Int) = if (i < n) graph.nodes[i].degree else 0
    fun indexOfId(id: String): Int? = graph.indexOf(id).takeIf { it >= 0 }
        ?: if (scene.ringShown) lonely.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.plus(n) else null

    // The ring sits outside the chart as laid out when it is shown; it doesn't follow the physics.
    remember(scene, showRing) { if (showRing && scene.ringCount > 0) scene.placeRing(); scene.ringShown = showRing && scene.ringCount > 0 }

    var frame by remember { mutableIntStateOf(0) }
    var clock by remember { mutableLongStateOf(0L) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val size = IntSize(constraints.maxWidth, constraints.maxHeight)
        val top = maxOf(64 * px, topRoom)
        val initial = remember(graph, size, top, fitKey) {
            if (inspection) layout.settle()
            initialFocus?.takeIf { graph.nodes.size > SHOW_WHOLE_UP_TO }?.let(graph::indexOf)?.takeIf { it >= 0 }
                ?.let { centredOn(layout, it, size, 1.4f) }
                // Opening with the ring shown takes it in too; opened from a lonely note, at the
                // same zoom that note's star sits in the room left between the controls and the card.
                ?: if (scene.ringShown) fitCircle(scene.ringCx, scene.ringCy, scene.ringR, size, 36 * px, top, bottomRoom).let { (k, o) ->
                    initialFocus?.let(::indexOfId)?.takeIf { it >= n }
                        ?.let { i -> k to Offset(size.width / 2f - scene.worldX(i) * k, (top + size.height - bottomRoom) / 2f - scene.worldY(i) * k) } ?: (k to o)
                }
                else fitAll(layout, size, labelRoom = 36 * px, topRoom = top, bottomRoom = bottomRoom)
        }
        var scale by remember(initial) { mutableFloatStateOf(if (still) initial.first else initial.first * 0.82f) }
        var offset by remember(initial) { mutableStateOf(initial.second) }
        val reveal = remember(initial) { Animatable(if (still) 1f else 0f) }
        val scope = rememberCoroutineScope()
        // The one camera motion running (a flight or a fling): a new one, or a touch, stops it.
        val motion = remember { arrayOfNulls<Job>(1) }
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

        /** Flies the camera so the layout point under ([ax], [ay]) ends at that target; reduced motion jumps. */
        fun flyTo(toScale: Float, toOffset: Offset, ax: Float, ay: Float) {
            motion[0]?.cancel()
            if (still) { scale = toScale; offset = toOffset; return }
            val s0 = scale; val o0 = offset
            motion[0] = scope.launch {
                val cam = Camera()
                androidx.compose.animation.core.animate(0f, 1f, animationSpec = tween(FLY_MS, easing = LinearEasing)) { t, _ ->
                    flyCamera(cam, s0, o0.x, o0.y, toScale, toOffset.x, toOffset.y, ax, ay, size.width.toFloat(), size.height.toFloat(), t)
                    scale = cam.scale; offset = Offset(cam.x, cam.y)
                }
                scale = toScale; offset = toOffset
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
        val selectedIndex = selectedId?.let(::indexOfId)
        // A lonely note's selection dims every linked star: it has no neighbours to light.
        val highlighted = remember(selectedIndex, graph, scene) {
            selectedIndex?.let { BooleanArray(n).also { h -> if (it < n) { h[it] = true; neighbours[it].forEach { nb -> h[nb] = true } } } }
        }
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

        val sx = scene.sx
        val sy = scene.sy
        fun radius(i: Int) = if (i >= n) LONELY_RADIUS_DP * px else (2.6f + sqrt(graph.nodes[i].degree.toFloat()) * 1.5f).coerceAtMost(11f) * px
        val radii = remember(scene, px) { FloatArray(scene.total) { radius(it) } }
        val levels = remember(scene, px) { IntArray(n) { NodeBuckets.level(radii[it] / px) } }

        /** The camera that puts layout point ([wx], [wy]) a little above the middle (the selection card sits below). */
        fun centreOn(wx: Float, wy: Float) {
            val toScale = maxOf(scale, 1.4f)
            val ax = size.width / 2f; val ay = size.height * 0.38f
            flyTo(toScale, Offset(ax - wx * toScale, ay - wy * toScale), ax, ay)
        }
        LaunchedEffect(centreRequest, graph, scene) {
            val target = centreRequest?.let(::indexOfId) ?: return@LaunchedEffect
            onCentred()
            centreOn(scene.worldX(target), scene.worldY(target))
        }
        // Showing the ring flies out to take it in.
        LaunchedEffect(ringFitRequest) {
            if (ringFitRequest == 0 || !scene.ringShown) return@LaunchedEffect
            val (toScale, toOffset) = fitCircle(scene.ringCx, scene.ringCy, scene.ringR, size, 36 * px, top, bottomRoom)
            flyTo(toScale, toOffset, size.width / 2f, (top + size.height - bottomRoom) / 2f)
        }

        // The long-press preview: the star, and where it was when the press began.
        var preview by remember(scene) { mutableStateOf(initialPreview?.let(::indexOfId)) }
        var previewAt by remember { mutableStateOf<Offset?>(null) }

        val background = remember(p) { WebBackground(style) }
        val buckets = remember(layout) { NodeBuckets(layout.size) }
        val placer = remember { LabelPlacer(MAX_LABELS) }

        Canvas(
            Modifier.fillMaxSize().testTag("web")
                .semantics { contentDescription = "Web of ${graph.nodes.size} notes and ${graph.edges.size} links. Use Find a note to browse them as a list." }
                .pointerInput(graph) {
                    // Pan and pinch with fling: the chart glides on after a quick swipe.
                    val tracker = VelocityTracker()
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        motion[0]?.cancel()
                        tracker.resetTracking()
                        var moved = false
                        var travelled = 0f
                        do {
                            val event = awaitPointerEvent()
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (zoom != 1f || pan != Offset.Zero) {
                                if (!moved && hypot(pan.x, pan.y) < viewConfiguration.touchSlop / 4 && zoom == 1f) continue
                                // A preview stays through a trembling finger; a real drag puts it away and pans.
                                if (preview != null) {
                                    travelled += hypot(pan.x, pan.y)
                                    if (travelled < viewConfiguration.touchSlop && zoom == 1f) continue
                                    preview = null
                                }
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
                            motion[0] = scope.launch {
                                coroutineScope {
                                    launch { animateDecay(offset.x, v.x, androidx.compose.animation.core.FloatExponentialDecaySpec(frictionMultiplier = 1.6f)) { x, _ -> offset = Offset(x, offset.y) } }
                                    launch { animateDecay(offset.y, v.y, androidx.compose.animation.core.FloatExponentialDecaySpec(frictionMultiplier = 1.6f)) { y, _ -> offset = Offset(offset.x, y) } }
                                }
                            }
                        }
                    }
                }
                .pointerInput(graph, scene) {
                    fun hit(at: Offset): Int? {
                        var best: Int? = null; var bestD = 28.dp.toPx()
                        for (i in 0 until scene.visible) {
                            val d = hypot(sx[i] - at.x, sy[i] - at.y)
                            if (d < bestD) { bestD = d; best = i }
                        }
                        return best
                    }
                    detectTapGestures(
                        // Lifting the finger (or the press being taken over by a pan) ends a preview.
                        onPress = { tryAwaitRelease(); preview = null; previewAt = null },
                        onTap = { at -> onSelectNow(hit(at)?.let(::idOf)) },
                        onDoubleTap = { at -> hit(at)?.let { onOpenNow(idOf(it)) } },
                        onLongPress = { at ->
                            hit(at)?.let { i ->
                                previewAt = Offset(sx[i], sy[i]); preview = i
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        },
                    )
                },
        ) {
            frame // each tick redraws
            android.os.Trace.beginSection("web.frame")
            android.os.Trace.beginSection("web.place")
            scene.place(clock / 1e9f, if (still) 0f else DRIFT * (1f - layout.alpha).coerceIn(0f, 1f), scale, offset.x, offset.y)
            android.os.Trace.endSection()
            val f = focus.value
            val shown = reveal.value
            android.os.Trace.beginSection("web.sky")
            background.draw(this, offset, scale, clock / 1e9f, inspection, px)
            android.os.Trace.endSection()

            // ---- threads
            android.os.Trace.beginSection("web.threads")
            val w = this.size.width; val h = this.size.height
            scene.threads(w, h, if (selectedIndex != null && selectedIndex < n) selectedIndex else -1)
            val ne = scene.edgeFloats; val nl = scene.litFloats
            val zoomFade = ((scale - MIN_SCALE) / 1.2f).coerceIn(0.35f, 1f)
            drawIntoCanvas { c ->
                paints.edge.alpha = (255 * paints.edgeAlpha * zoomFade * shown * (1f - 0.82f * f)).toInt()
                paints.edge.strokeWidth = (0.8f + 0.4f * zoomFade) * px
                if (ne > 0) c.nativeCanvas.drawLines(scene.edgeLines, 0, ne, paints.edge)
                if (f > 0f && nl > 0) {
                    paints.edgeLit.alpha = (255 * f * shown).toInt()
                    paints.edgeLit.strokeWidth = 1.8f * px
                    c.nativeCanvas.drawLines(scene.litLines, 0, nl, paints.edgeLit)
                }
            }
            android.os.Trace.endSection()

            // ---- the lonely notes: a faint orbit and small dim stars, nothing at all while hidden
            if (scene.ringShown) {
                android.os.Trace.beginSection("web.ring")
                val count = scene.ringPoints(w, h, 20f * px)
                val fade = shown * (1f - 0.6f * f)
                drawIntoCanvas { c -> paints.drawRing(c.nativeCanvas, scene.ringCx * scale + offset.x, scene.ringCy * scale + offset.y, scene.ringR * scale, scene.ringPts, count, fade) }
                android.os.Trace.endSection()
            }

            // ---- stars, batched by colour, size and dimming
            android.os.Trace.beginSection("web.stars")
            buckets.fill(n, groupIndex, colours.size, highlighted, sx, sy, w, h, levels)
            drawIntoCanvas { c ->
                val canvas = c.nativeCanvas
                buckets.forEach { colour, sizeLevel, dim, pts, start, count ->
                    val r = NodeBuckets.levelRadius(sizeLevel) * px
                    val fade = shown * (if (dim) 1f - 0.75f * f else 1f)
                    paints.drawStars(canvas, colour, r, fade, pts, start, count, spikes = sizeLevel >= SPIKE_LEVEL)
                }
            }
            android.os.Trace.endSection()

            // ---- the selection: a lamplit ring that breathes
            if (selectedIndex != null) {
                val cpos = Offset(sx[selectedIndex], sy[selectedIndex])
                val r = radii[selectedIndex]
                val breathe = if (still) 0f else (sin(clock / 1e9f * 2.2f) + 1f) / 2f
                drawCircle(p.accent.copy(alpha = 0.16f * f), r * (3.2f + 0.5f * breathe), cpos)
                drawCircle(p.accent.copy(alpha = f), r + 4.5f * px, cpos, style = paints.selectionStroke)
            }

            // ---- labels: more appear as you zoom in; the selection's neighbours first when focused
            android.os.Trace.beginSection("web.labels")
            // Greedy, most important first: the selection, its neighbours, then by links. Each name
            // keeps clear of names already placed and of brighter stars, and stays inside the canvas.
            // A dimmed or fading name never drops below 3:1 on its plate (style.labelDimAlpha).
            placer.clear()
            placer.clearKept()
            // The selected and previewed stars first, so no other name ever covers them.
            selectedIndex?.let { i -> val r = radii[i] + 6f * px; placer.keepClear(sx[i] - r, sy[i] - r, sx[i] + r, sy[i] + r) }
            preview?.let { i -> if (i < sx.size) { val r = radii[i] + 6f * px; placer.keepClear(sx[i] - r, sy[i] - r, sx[i] + r, sy[i] + r) } }
            for (k in keepClear.indices) { val r = keepClear[k]; placer.keepClear(r.left, r.top, r.right, r.bottom) }
            // Lonely stars on the ring are not names' obstacles otherwise (they're not in byDegree):
            // keep linked notes' names off the ones on screen.
            if (scene.ringShown) for (i in n until n + scene.ringCount) {
                if (i >= sx.size) break
                val x = sx[i]; val y = sy[i]
                if (x < 0 || y < 0 || x > w || y > h) continue
                // Within its own name's gap (2 px), so its own name still fits beside it.
                val r = radii[i] + 1f * px
                placer.keepClear(x - r, y - r, x + r, y + r)
            }
            val budget = labelBudget(scale, initial.first)
            val probe = webLabelProbe
            val probed = if (probe != null) ArrayList<String>() else null
            fun label(i: Int, fade: Float) {
                val x = sx[i]; val y = sy[i]
                if (x < 0 || y < 0 || x > w || y > h) return
                val t = labels[i] ?: measurer.measure(titleOf(i).take(40), labelStyle).also { labels[i] = it }
                val brighter = if (i < n) minOf(rank[i], LABEL_OBSTACLES) else minOf(n, LABEL_OBSTACLES)
                if (!placer.place(x, y, radii[i], t.size.width.toFloat(), t.size.height.toFloat(), i, byDegree, brighter, sx, sy, radii, w, h, LABEL_MARGIN_DP * px, (if (i == selectedIndex) 7f else 2f) * px, 3f * px)) return
                val k = placer.count - 1
                probed?.add(titleOf(i))
                drawRoundRect(
                    paints.labelBack.copy(alpha = paints.labelBack.alpha * shown),
                    Offset(placer.left(k), placer.top(k)), Size(placer.right(k) - placer.left(k), placer.bottom(k) - placer.top(k)),
                    androidx.compose.ui.geometry.CornerRadius(4f * px),
                )
                drawText(t, topLeft = Offset(placer.x, placer.y), alpha = shown * maxOf(fade, paints.labelDimAlpha))
            }
            if (selectedIndex != null) {
                if (f > 0.05f) label(selectedIndex, 1f)
                // No other name covers the selected star and its ring (at 2.0x a lonely note's
                // star sat under "Character notes").
                if (f > 0.05f && selectedIndex < n) for (nb in neighbours[selectedIndex]) label(nb, f)
            }
            for (k in byDegree.indices) {
                val i = byDegree[k]
                if (rank[i] >= budget) break
                if (highlighted != null && highlighted[i] && f > 0.05f) continue
                // The last few labels within the budget fade in as the zoom reaches them.
                val edge = ((budget - rank[i]) / 3f).coerceIn(0f, 1f)
                val dim = if (highlighted != null) 1f - 0.8f * f else 1f
                label(i, edge * dim)
            }
            // Lonely notes are named once you lean in, like the quieter linked ones.
            if (scene.ringShown && budget >= LONELY_LABEL_BUDGET) {
                val dim = if (highlighted != null) 1f - 0.8f * f else 1f
                for (j in 0 until scene.ringCount) if (n + j != selectedIndex) label(n + j, dim)
            }
            if (probe != null && probed != null) probe(List(placer.count) { k -> androidx.compose.ui.geometry.Rect(placer.left(k), placer.top(k), placer.right(k), placer.bottom(k)) }, probed)
            webStarProbe?.let { sp ->
                val drawn = scene.visible
                sp { id -> indexOfId(id)?.takeIf { it < drawn }?.let { Offset(sx[it], sy[it]) } }
            }
            android.os.Trace.endSection()
            android.os.Trace.endSection() // web.frame
        }

        // The selected star as a shared element: opening the note grows its page out of the star.
        if (selectedIndex != null && !inspection) {
            val r = radii[selectedIndex]
            val d = with(density) { (r * 2.4f).toDp() }
            Box(
                Modifier
                    .offset { IntOffset((sx[selectedIndex] - r * 1.2f).roundToInt(), (sy[selectedIndex] - r * 1.2f).roundToInt()) }
                    .size(d)
                    .sharedElement(SharedKeys.note(idOf(selectedIndex))),
            )
        }

        preview?.takeIf { it < scene.total }?.let { i ->
            WebPreviewCard(
                id = idOf(i), title = titleOf(i), links = degreeOf(i), lonely = i >= n,
                // Where the star was when pressed; an opening preview (screenshots) follows the camera.
                anchor = previewAt ?: Offset(scene.worldX(i) * scale + offset.x, scene.worldY(i) * scale + offset.y),
                starRadius = radii[i], load = notePreview,
            )
        }
    }
}

/** Lonely stars' radius (dp): smaller than the least-linked note's. */
private const val LONELY_RADIUS_DP = 2.8f
/** Lonely notes are named from this label budget on (about 1.7× the fitted zoom). */
private const val LONELY_LABEL_BUDGET = 24

/**
 * The long-press preview: the note's name, its first lines in Read's face and how many links it
 * has, floating beside its star (above it when there is room) without touching the selection.
 */
@Composable
private fun WebPreviewCard(id: String, title: String, links: Int, lonely: Boolean, anchor: Offset, starRadius: Float, load: suspend (String) -> String?) {
    val p = Rhy.palette
    val s = Rhy.spacing
    val large = LocalDensity.current.fontScale >= 1.5f
    val text by androidx.compose.runtime.produceState<String?>(null, id) { value = runCatching { load(id) }.getOrNull() }
    RhyCard(
        Modifier
            .layout { m, c ->
                val margin = 16.dp.roundToPx()
                val maxW = minOf(320.dp.roundToPx(), c.maxWidth - 2 * margin).coerceAtLeast(0)
                val pl = m.measure(androidx.compose.ui.unit.Constraints(maxWidth = maxW, maxHeight = (c.maxHeight - 2 * margin).coerceAtLeast(0)))
                val x = (anchor.x - pl.width / 2f).roundToInt().coerceIn(margin, maxOf(margin, c.maxWidth - margin - pl.width))
                val gap = (starRadius + 14.dp.toPx()).roundToInt()
                val above = anchor.y.roundToInt() - gap - pl.height
                val y = if (above >= margin) above else (anchor.y.roundToInt() + gap).coerceAtMost(maxOf(margin, c.maxHeight - margin - pl.height))
                layout(c.maxWidth, c.maxHeight) { pl.place(x, y) }
            }
            .testTag("web-preview")
            .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
        lifted = true,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(s.md),
    ) {
        Text(
            when { lonely -> "Not linked yet"; links == 1 -> "Linked with 1\u00A0note"; else -> "Linked with $links\u00A0notes" },
            style = Rhy.type.meta, color = p.inkSoft,
        )
        Spacer(Modifier.size(s.xs))
        Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = p.ink, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        text?.trim()?.takeIf { it.isNotBlank() }?.let { lines ->
            Spacer(Modifier.size(s.xs))
            Text(
                previewCut(lines, if (large) 48 else 170),
                style = Rhy.type.reading.copy(fontSize = 15.sp, lineHeight = 23.sp), color = p.ink,
                maxLines = if (large) 3 else 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.testTag("web-preview-text"),
            )
        }
    }
}

/** [text] cut to at most [max] characters at a word boundary, with an ellipsis when cut. */
internal fun previewCut(text: String, max: Int): String {
    if (text.length <= max) return text
    val cut = text.lastIndexOf(' ', max - 1).takeIf { it > max / 2 } ?: (max - 1)
    return text.take(cut).trimEnd(' ', ',', ';', ':', '—', '–') + "…"
}

/** Scale and offset that show a circle (the ring) whole between [topRoom] and [bottomRoom]. */
internal fun fitCircle(cx: Float, cy: Float, r: Float, size: IntSize, labelRoom: Float, topRoom: Float, bottomRoom: Float): Pair<Float, Offset> {
    val availW = (size.width - 2 * labelRoom).coerceAtLeast(size.width * 0.5f)
    val availH = (size.height - topRoom - bottomRoom).coerceAtLeast(size.height * 0.2f)
    val scale = (minOf(availW, availH) / (2 * r).coerceAtLeast(1f)).coerceIn(MIN_SCALE, 2.5f)
    return scale to Offset(size.width / 2f - cx * scale, (topRoom + size.height - bottomRoom) / 2f - cy * scale)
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

/** Stars at this size level and above carry diffraction spikes in crisp skies. */
private const val SPIKE_LEVEL = 3

/** Paints for one theme's stars and threads, made once per palette (see [WebStyle]). */
private class WebPaints(private val st: WebStyle, px: Float) {
    /** The selection's ring: made once, not per frame. */
    val selectionStroke = Stroke(1.6f * px)
    private val lonelyStar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = st.stars.last().toArgb(); strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE; strokeWidth = 2 * 2.8f * px }
    private val lonelyHeart = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = st.heart.toArgb(); strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE; strokeWidth = 1.6f * px }
    private val orbit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = st.thread.toArgb(); strokeWidth = 0.8f * px
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(2f * px, 5f * px), 0f)
    }

    /** The lonely notes: a dashed orbit at radius [r] round ([cx], [cy]) and small, dim stars on it. */
    fun drawRing(canvas: android.graphics.Canvas, cx: Float, cy: Float, r: Float, pts: FloatArray, floats: Int, fade: Float) {
        orbit.alpha = (255 * edgeAlpha * 0.7f * fade).toInt()
        canvas.drawCircle(cx, cy, r, orbit)
        if (floats == 0) return
        lonelyStar.alpha = (255 * 0.8f * fade).toInt(); canvas.drawPoints(pts, 0, floats, lonelyStar)
        lonelyHeart.alpha = (255 * st.heartAlpha * 0.5f * fade).toInt(); canvas.drawPoints(pts, 0, floats, lonelyHeart)
    }

    val edgeAlpha = st.threadAlpha
    val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = st.thread.toArgb(); strokeCap = Paint.Cap.BUTT }
    val edgeLit = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = st.accent.toArgb(); strokeCap = Paint.Cap.ROUND }
    val labelBack = st.labelBack
    val labelDimAlpha = st.labelDimAlpha
    private fun dot(c: Color) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.toArgb(); strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE }
    private val core = st.stars.map(::dot)
    private val glow = st.stars.map(::dot)
    private val rim = st.rim?.let(::dot)
    private val heart = dot(st.heart)
    private val spike = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = st.heart.toArgb(); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val halos = st.halos.map { it.first }.toFloatArray()
    private val haloAlphas = st.halos.map { it.second }.toFloatArray()
    /** Spike segments for one bucket; grows to the largest bucket once, then is reused. */
    private var spikeLines = FloatArray(0)

    /** One bucket of stars: halos (or a paper wash and ink rim), the body, a bright heart, and spikes in crisp air. */
    fun drawStars(canvas: android.graphics.Canvas, colour: Int, r: Float, fade: Float, pts: FloatArray, start: Int, count: Int, spikes: Boolean) {
        if (count == 0) return
        val off = start * 2; val len = count * 2
        val g = glow[colour]
        for (k in halos.indices) { g.strokeWidth = r * halos[k]; g.alpha = (255 * haloAlphas[k] * fade).toInt(); canvas.drawPoints(pts, off, len, g) }
        rim?.let { it.strokeWidth = r * 2f + 2.2f; it.alpha = (255 * 0.55f * fade).toInt(); canvas.drawPoints(pts, off, len, it) }
        val c = core[colour]
        c.strokeWidth = r * 2f; c.alpha = (255 * fade).toInt(); canvas.drawPoints(pts, off, len, c)
        heart.strokeWidth = r * st.heartSize; heart.alpha = (255 * st.heartAlpha * fade).toInt(); canvas.drawPoints(pts, off, len, heart)
        if (spikes && st.crisp) {
            // A fine cross of starlight, as a lens draws it: thin, long, faint at the tips.
            if (spikeLines.size < count * 8) spikeLines = FloatArray(count * 8)
            val arm = r * 2.9f
            var o = 0
            for (k in 0 until count) {
                val x = pts[off + k * 2]; val y = pts[off + k * 2 + 1]
                spikeLines[o++] = x - arm; spikeLines[o++] = y; spikeLines[o++] = x + arm; spikeLines[o++] = y
                spikeLines[o++] = x; spikeLines[o++] = y - arm; spikeLines[o++] = x; spikeLines[o++] = y + arm
            }
            spike.strokeWidth = (r * 0.16f).coerceAtLeast(1f); spike.alpha = (255 * 0.34f * fade).toInt()
            canvas.drawLines(spikeLines, 0, o, spike)
        }
    }
}

// ------------------------------------------------------------------ batching

/**
 * Sorts on-screen nodes into buckets of (colour, size level, dimmed) inside one flat array, by
 * counting sort, so each bucket is one drawPoints call. Reused every frame: no allocation.
 */
internal class NodeBuckets(capacity: Int) {
    private val pts = FloatArray(capacity * 2)
    private var counts = IntArray(0)
    private var starts = IntArray(0)
    private val key = IntArray(capacity)
    private var colours = 0

    /** [level] is each node's size level ([level] of its radius), worked out once: no lambda per frame. */
    fun fill(n: Int, group: IntArray, colourCount: Int, highlighted: BooleanArray?, sx: FloatArray, sy: FloatArray, w: Float, h: Float, level: IntArray) {
        colours = colourCount
        val buckets = colourCount * LEVELS * 2
        if (counts.size != buckets) { counts = IntArray(buckets); starts = IntArray(buckets + 1) } else counts.fill(0)
        val margin = 60f
        for (i in 0 until n) {
            if (sx[i] < -margin || sy[i] < -margin || sx[i] > w + margin || sy[i] > h + margin) { key[i] = -1; continue }
            val dim = highlighted != null && !highlighted[i]
            val k = ((group[i] * LEVELS) + level[i]) * 2 + if (dim) 1 else 0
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
        for (pass in 0..1) for (c in 0 until colours) for (l in 0 until LEVELS) {
            val dimPass = 1 - pass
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
 * The chart's ground, laid over the window's own canvas (so Lamplight's lamp pool, grain and
 * vignette show through): an engraved graticule (rings every 160 units around the centre with a
 * tick every 10°, a radial line every 30°) that moves with pan and zoom, and in dark themes a sky
 * of faint nebula in the theme's own tints and dust at a slower parallax. AGSL on Android 13+,
 * plain drawing elsewhere and in previews. Everything is made once per palette; drawing a frame
 * allocates nothing.
 */
private class WebBackground(private val st: WebStyle) {
    private val shader: Any? = if (Build.VERSION.SDK_INT >= 33) runCatching { Agsl.make(st) }.getOrNull() else null
    /** The shader's brush, made once: a new ShaderBrush each frame was the sky's one allocation. */
    private val brush: ShaderBrush? = if (Build.VERSION.SDK_INT >= 33) (shader as? RuntimeShader)?.let(::ShaderBrush) else null

    fun draw(scope: DrawScope, origin: Offset, scale: Float, time: Float, inspection: Boolean, px: Float) {
        val s = shader
        if (!inspection && s != null && Build.VERSION.SDK_INT >= 33) {
            Agsl.update(s, scope.size, origin, scale, time, px)
            scope.drawRect(brush!!)
        } else scope.drawIntoCanvas { fallback(it.nativeCanvas, scope.size, origin, scale, px) }
    }

    // ---- the plain-drawing sky

    private val matrix = android.graphics.Matrix()
    private fun cloud(c: Color, a: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.RadialGradient(
            0f, 0f, 1f,
            intArrayOf(c.copy(alpha = a).toArgb(), c.copy(alpha = a * 0.45f).toArgb(), c.copy(alpha = 0f).toArgb()),
            floatArrayOf(0f, 0.5f, 1f), android.graphics.Shader.TileMode.CLAMP,
        )
    }
    private val nebulaA = cloud(st.nebulaA, st.nebulaAlpha)
    private val nebulaB = cloud(st.nebulaB, st.nebulaAlpha * 0.85f)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = st.graticule.copy(alpha = st.graticuleAlpha).toArgb() }

    /** Dust: three brightness classes of points in a unit tile, scattered once. */
    private val dustUnit: Array<FloatArray> = run {
        val rnd = java.util.Random(1618)
        arrayOf(90, 26, 7).map { n -> FloatArray(n * 2) { rnd.nextFloat() } }.toTypedArray()
    }
    private val dustPaints = (if (st.crisp) floatArrayOf(1.1f, 1.7f, 2.4f) else floatArrayOf(1.5f, 2.2f, 3.2f)).zip(floatArrayOf(0.30f, 0.55f, 0.85f)).map { (w, a) ->
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = w; color = st.dust.copy(alpha = a * st.dustAlpha).toArgb() }
    }
    private var dustScreen = Array(3) { FloatArray(0) }
    private var ticks = FloatArray(0)

    private fun fallback(canvas: android.graphics.Canvas, size: Size, origin: Offset, scale: Float, px: Float) {
        val w = size.width; val h = size.height
        if (st.dark) {
            // Nebula at half parallax, anchored to the chart so it drifts with the stars.
            val cx = w / 2f; val cy = h / 2f
            val ox = cx + (origin.x - cx) * NEBULA_PARALLAX; val oy = cy + (origin.y - cy) * NEBULA_PARALLAX
            val k = sqrt(scale.coerceAtLeast(0.05f)) * px
            fun blob(paint: Paint, wx: Float, wy: Float, r: Float) {
                matrix.setScale(r * k, r * k); matrix.postTranslate(ox + wx * k, oy + wy * k)
                paint.shader.setLocalMatrix(matrix)
                canvas.drawRect(0f, 0f, w, h, paint)
            }
            blob(nebulaA, -120f, -150f, 300f)
            blob(nebulaB, 150f, 130f, 250f)
            blob(nebulaA, 210f, -40f, 150f)

            // Dust at a third of the chart's motion, tiled across the window.
            val tile = DUST_TILE_DP * px
            val sx = ((origin.x * DUST_PARALLAX) % tile + tile) % tile
            val sy = ((origin.y * DUST_PARALLAX) % tile + tile) % tile
            val cols = (w / tile).toInt() + 2; val rows = (h / tile).toInt() + 2
            for (c in 0 until 3) {
                val unit = dustUnit[c]
                val need = unit.size * cols * rows
                if (dustScreen[c].size < need) dustScreen[c] = FloatArray(need)
                val out = dustScreen[c]
                var o = 0
                for (ty in 0 until rows) for (tx in 0 until cols) {
                    val bx = sx + (tx - 1) * tile; val by = sy + (ty - 1) * tile
                    var j = 0
                    while (j < unit.size) { out[o++] = bx + unit[j] * tile; out[o++] = by + unit[j + 1] * tile; j += 2 }
                }
                canvas.drawPoints(out, 0, o, dustPaints[c])
            }
        }

        // The graticule.
        val step = 160f * scale
        if (step < 18f) return
        line.strokeWidth = px * 0.75f
        val far = hypot(maxOf(origin.x, w - origin.x), maxOf(origin.y, h - origin.y))
        val near = maxOf(0f, maxOf(maxOf(-origin.x, origin.x - w), maxOf(-origin.y, origin.y - h)))
        val tickLen = (step * 0.035f).coerceIn(2f * px, 5f * px)
        val showTicks = step >= 70f * px
        var nt = 0
        var r = step
        while (r < far) {
            if (r + tickLen >= near) {
                canvas.drawCircle(origin.x, origin.y, r, line)
                if (showTicks) {
                    if (ticks.size < nt + 36 * 4) ticks = ticks.copyOf(nt + 36 * 4 * 8)
                    for (t in 0 until 36) {
                        val c = TICK_COS[t]; val sn = TICK_SIN[t]
                        ticks[nt++] = origin.x + c * r; ticks[nt++] = origin.y + sn * r
                        ticks[nt++] = origin.x + c * (r + tickLen); ticks[nt++] = origin.y + sn * (r + tickLen)
                    }
                }
            }
            r += step
        }
        if (nt > 0) canvas.drawLines(ticks, 0, nt, line)
        for (t in 0 until 36 step 3) {
            canvas.drawLine(origin.x + TICK_COS[t] * step, origin.y + TICK_SIN[t] * step, origin.x + TICK_COS[t] * far, origin.y + TICK_SIN[t] * far, line)
        }
    }

    @RequiresApi(33)
    private object Agsl {
        private const val SRC = """
            uniform float2 res;
            uniform float2 origin;
            uniform float scale;
            uniform float time;
            uniform float px;
            uniform float dark;
            uniform float lineA;
            uniform float nebA;
            uniform float dustA;
            layout(color) uniform half4 lineC;
            layout(color) uniform half4 nebC1;
            layout(color) uniform half4 nebC2;
            layout(color) uniform half4 dustC;
            float hash(float2 q) { q = fract(q * float2(123.34, 456.21)); q += dot(q, q + 45.32); return fract(q.x * q.y); }
            float noise(float2 q) {
                float2 i = floor(q); float2 f = fract(q); f = f * f * (3.0 - 2.0 * f);
                return mix(mix(hash(i), hash(i + float2(1, 0)), f.x), mix(hash(i + float2(0, 1)), hash(i + float2(1, 1)), f.x), f.y);
            }
            // src over dst, both premultiplied
            half4 over(half4 src, half4 dst) { return src + dst * (1.0 - src.a); }
            half4 main(float2 xy) {
                float2 w = (xy - origin) / scale;
                float r = length(w);
                float ringD = fract(r / 160.0 + 0.5) - 0.5;
                float ringPx = abs(ringD) * 160.0 * scale;
                float ring = (1.0 - smoothstep(0.0, 0.9 * px, ringPx)) * step(80.0, r);
                float ang = atan(w.y, w.x);
                float seg = 0.5235988;
                float radPx = abs(fract(ang / seg + 0.5) - 0.5) * seg * r * scale;
                float radial = (1.0 - smoothstep(0.0, 0.8 * px, radPx)) * smoothstep(60.0, 200.0, r);
                // Ticks every 10 degrees, just outside each ring, once the rings are far enough apart.
                float tseg = 0.1745329;
                float tickPx = abs(fract(ang / tseg + 0.5) - 0.5) * tseg * r * scale;
                float outPx = (fract(r / 160.0) * 160.0) * scale;
                float tickLen = clamp(160.0 * scale * 0.035, 2.0 * px, 5.0 * px);
                float tick = (1.0 - smoothstep(0.0, 0.8 * px, tickPx)) * step(outPx, tickLen) * step(80.0, r) * smoothstep(60.0 * px, 80.0 * px, 160.0 * scale);
                float lines = max(max(ring, radial), tick) * smoothstep(14.0, 40.0, 160.0 * scale);
                half4 col = half4(0.0);
                if (dark > 0.5) {
                    float2 cxy = res * 0.5;
                    float2 nw = (xy - (cxy + (origin - cxy) * 0.5)) / (sqrt(max(scale, 0.05)) * px);
                    float2 nq = nw * 0.004;
                    float n1 = noise(nq + 3.7) * 0.65 + noise(nq * 2.7 + 9.1) * 0.35;
                    float n2 = noise(nq * 1.6 + 21.3) * 0.6 + noise(nq * 4.1 + 2.2) * 0.4;
                    col = nebC1 * half(smoothstep(0.40, 0.95, n1) * nebA);
                    col = over(nebC2 * half(smoothstep(0.50, 1.0, n2) * nebA * 0.85), col);
                    float2 dq = (xy - origin * 0.33) / (7.0 * px);
                    float hcell = hash(floor(dq));
                    float d = length(fract(dq) - 0.5);
                    float twinkle = 0.6 + 0.4 * sin(time * 1.3 + hcell * 60.0);
                    float star = step(0.985, hcell) * (1.0 - smoothstep(0.04, 0.2, d)) * twinkle * mix(0.35, 1.0, fract(hcell * 91.7));
                    col = over(dustC * half(star * dustA), col);
                }
                return over(lineC * half(lines * lineA), col);
            }
        """

        fun make(st: WebStyle): RuntimeShader = RuntimeShader(SRC).apply {
            setFloatUniform("dark", if (st.dark) 1f else 0f)
            setFloatUniform("lineA", st.graticuleAlpha * 1.15f)
            setFloatUniform("nebA", st.nebulaAlpha * 1.6f)
            setFloatUniform("dustA", st.dustAlpha)
            setColorUniform("lineC", st.graticule.toArgb())
            setColorUniform("nebC1", st.nebulaA.toArgb())
            setColorUniform("nebC2", st.nebulaB.toArgb())
            setColorUniform("dustC", st.dust.toArgb())
        }

        fun update(s: Any, size: Size, origin: Offset, scale: Float, time: Float, px: Float) {
            val sh = s as RuntimeShader
            sh.setFloatUniform("res", size.width, size.height)
            sh.setFloatUniform("origin", origin.x, origin.y)
            sh.setFloatUniform("scale", scale)
            sh.setFloatUniform("time", time)
            sh.setFloatUniform("px", px)
        }
    }
}

private const val NEBULA_PARALLAX = 0.5f
private const val DUST_PARALLAX = 0.33f
private const val DUST_TILE_DP = 420f
private val TICK_COS = FloatArray(36) { cos(it * PI / 18).toFloat() }
private val TICK_SIN = FloatArray(36) { sin(it * PI / 18).toFloat() }

// ------------------------------------------------------------------ layout helpers

/** Webs up to this size open fitted to the screen, even when started from a note. */
internal const val SHOW_WHOLE_UP_TO = 80

/** Most labels drawn at once: beyond this, names overlap and the chart turns to noise. */
private const val MAX_LABELS = 60
/** A name keeps clear of at most this many brighter stars (the brightest first): bounded work per frame. */
private const val LABEL_OBSTACLES = 160
/** Names stay this far inside the canvas edges. */
private const val LABEL_MARGIN_DP = 8f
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
    // Never less than a fifth of the canvas: at 2.0x on a small phone the chips and a note's card
    // leave about a quarter, and a larger floor pushed the note's own star under its card.
    val availH = (size.height - topRoom - bottomRoom).coerceAtLeast(size.height * 0.2f)
    val scale = minOf(availW / w, availH / h).coerceIn(MIN_SCALE, 2.5f)
    return scale to Offset(size.width / 2f - (minX + w / 2) * scale, topRoom + availH / 2f - (minY + h / 2) * scale)
}

/** Scale and offset that put node [i] a little above the middle (the selection card sits below). */
internal fun centredOn(layout: ForceLayout, i: Int, size: IntSize, scale: Float): Pair<Float, Offset> =
    scale to Offset(size.width / 2f - layout.x[i] * scale, size.height * 0.38f - layout.y[i] * scale)
