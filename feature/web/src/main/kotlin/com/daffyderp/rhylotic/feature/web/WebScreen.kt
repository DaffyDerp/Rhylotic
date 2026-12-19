@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.daffyderp.rhylotic.feature.web

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.data.DataContainerOwner
import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.data.WebGraph
import com.daffyderp.rhylotic.core.designsystem.LoadingState
import com.daffyderp.rhylotic.core.designsystem.MessageState
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.rhyFilterChipColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.sqrt

sealed interface WebLoad {
    data object Loading : WebLoad
    /** [layout] is already warmed up, so the first frame isn't an explosion of dots. */
    class Loaded(val graph: WebGraph, val layout: ForceLayout) : WebLoad
    data class Failed(val message: String) : WebLoad
}

/** Warm-up ticks before the first frame: the worst of the movement happens off screen. */
private const val WARM_UP_TICKS = 120

@Composable
fun WebScreen(focusId: String?, onOpenNote: (String) -> Unit, onBack: () -> Unit) {
    val data = (LocalContext.current.applicationContext as DataContainerOwner).data
    val load by produceState<WebLoad>(WebLoad.Loading) {
        value = try {
            withContext(Dispatchers.Default) {
                val g = data.notes.webGraph()
                WebLoad.Loaded(g, ForceLayout(g.nodes.size, g.edges).apply { repeat(WARM_UP_TICKS) { step() } })
            }
        } catch (e: Exception) {
            WebLoad.Failed("Couldn't build the Web. Your notes are fine; try again later.")
        }
    }
    WebContent(load, focusId, onOpenNote, onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebContent(load: WebLoad, focusId: String?, onOpenNote: (String) -> Unit = {}, onBack: () -> Unit = {}) {
    val s = Rhy.spacing
    var aroundOnly by rememberSaveable { mutableStateOf(focusId != null) }
    var listOpen by rememberSaveable { mutableStateOf(false) }
    var centreRequest by remember { mutableStateOf<String?>(null) }
    var selectedId by rememberSaveable { mutableStateOf(focusId) }

    val loaded = load as? WebLoad.Loaded
    val focusInGraph = focusId != null && loaded != null && loaded.graph.indexOf(focusId) >= 0
    val shown: Pair<WebGraph, ForceLayout>? = remember(loaded, aroundOnly, focusInGraph) {
        when {
            loaded == null -> null
            aroundOnly && focusInGraph -> loaded.graph.neighbourhood(focusId!!).let { g -> g to ForceLayout(g.nodes.size, g.edges).apply { settle(400) } }
            else -> loaded.graph to loaded.layout
        }
    }
    val focusTitle = loaded?.graph?.nodes?.firstOrNull { it.id == focusId }?.title

    Scaffold(
        topBar = {
            TopAppBar(
                expandedHeight = com.daffyderp.rhylotic.core.designsystem.rhyBarHeight(),
                title = { Text(if (aroundOnly && focusTitle != null) "Around $focusTitle" else "Web", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") } },
                actions = {
                    if (shown != null && !shown.first.isEmpty) {
                        IconButton(onClick = { listOpen = true }) { Icon(Icons.Outlined.Search, contentDescription = "Find a note in the Web (as a list)") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                load is WebLoad.Loading -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    LoadingState(Modifier.heightIn(max = 80.dp))
                    Text("Laying out your Web…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                load is WebLoad.Failed -> MessageState(Icons.Outlined.ErrorOutline, "The Web didn't load", load.message, actionLabel = "Back", onAction = onBack)
                shown == null || shown.first.isEmpty -> MessageState(
                    Icons.Outlined.Hub, "No links yet",
                    "The Web grows as you link notes with [[double brackets]]. Each linked note becomes a point, each link a thread.",
                    actionLabel = "Back to notes", onAction = onBack,
                )
                else -> {
                    val (graph, layout) = shown
                    GraphCanvas(
                        graph = graph, layout = layout,
                        initialFocus = focusId,
                        selectedId = selectedId, onSelect = { selectedId = it },
                        centreRequest = centreRequest, onCentred = { centreRequest = null },
                        onOpen = onOpenNote,
                    )
                    Column(Modifier.align(Alignment.TopStart).padding(horizontal = s.gutter, vertical = s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
                        if (focusId != null) {
                            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                                if (focusInGraph) FilterChip(selected = aroundOnly, onClick = { aroundOnly = true }, label = { Text("Around this note") }, colors = rhyFilterChipColors(), modifier = Modifier.heightIn(min = 48.dp))
                                FilterChip(selected = !aroundOnly || !focusInGraph, onClick = { aroundOnly = false }, label = { Text("Whole Web") }, colors = rhyFilterChipColors(), modifier = Modifier.heightIn(min = 48.dp))
                            }
                            if (!focusInGraph) Text("This note has no links yet, so it isn't in the Web.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!aroundOnly && graph.nodes.size >= NotesRepository.WEB_MAX_NODES) {
                            Text("Showing the ${"%,d".format(graph.nodes.size)} most-linked notes", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    val sel = selectedId?.let { id -> graph.nodes.firstOrNull { it.id == id } }
                    // Keeps showing the last selection while it slides away.
                    var lastSel by remember { mutableStateOf(sel) }
                    if (sel != null) lastSel = sel
                    androidx.compose.animation.AnimatedVisibility(
                        visible = sel != null,
                        enter = androidx.compose.animation.slideInVertically(tween(220)) { it / 2 } + androidx.compose.animation.fadeIn(tween(220)),
                        exit = androidx.compose.animation.slideOutVertically(tween(160)) { it / 2 } + androidx.compose.animation.fadeOut(tween(160)),
                        modifier = Modifier.align(Alignment.BottomCenter),
                    ) {
                        lastSel?.let { n ->
                            SelectionCard(title = n.title, links = n.degree, onOpen = { onOpenNote(n.id) }, onCentre = { centreRequest = n.id })
                        }
                    }
                }
            }
        }
    }

    if (listOpen && shown != null) {
        NodeListSheet(shown.first, onPick = { id -> selectedId = id; centreRequest = id; listOpen = false }, onDismiss = { listOpen = false })
    }
}

@Composable
private fun SelectionCard(title: String, links: Int, onOpen: () -> Unit, onCentre: () -> Unit, modifier: Modifier = Modifier) {
    val s = Rhy.spacing
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.large,
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(s.gutter),
    ) {
        Column(Modifier.padding(s.lg), verticalArrangement = Arrangement.spacedBy(s.sm)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (links == 1) "Linked with 1 note" else "Linked with $links notes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
                Button(onClick = onOpen, modifier = Modifier.heightIn(min = 48.dp)) { Text("Open note") }
                OutlinedButton(onClick = onCentre, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Outlined.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(s.xs)); Text("Centre")
                }
            }
        }
    }
}

/** The Web as a list: findable by name, and the way TalkBack users explore it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NodeListSheet(graph: WebGraph, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val s = Rhy.spacing
    var filter by rememberSaveable { mutableStateOf("") }
    val rows = remember(graph, filter) {
        graph.nodes.filter { filter.isBlank() || it.title.contains(filter.trim(), ignoreCase = true) }.sortedByDescending { it.degree }
    }
    // Fully open straight away: the keyboard and the list need the room.
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = s.gutter)) {
            Text("Notes in the Web", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(filter, { filter = it }, singleLine = true, label = { Text("Find a note") }, modifier = Modifier.fillMaxWidth().padding(vertical = s.sm))
            LazyColumn(Modifier.heightIn(max = 480.dp)) {
                items(rows, key = { it.id }) { n ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Centre on ${n.title}") { onPick(n.id) },
                    ) {
                        Text(n.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(if (n.degree == 1) "1 link" else "${n.degree} links", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.size(s.xl))
        }
    }
}

/** Webs up to this size open fitted to the screen, even when started from a note. */
private const val SHOW_WHOLE_UP_TO = 80

/** Long enough to follow by eye, short enough not to feel like waiting. */
private const val CENTRE_MS = 420

/** Most labels drawn at once: beyond this, names overlap and the map turns to noise. */
private const val MAX_LABELS = 60

@Composable
private fun GraphCanvas(
    graph: WebGraph,
    layout: ForceLayout,
    initialFocus: String?,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    centreRequest: String?,
    onCentred: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val inspection = LocalInspectionMode.current
    val measurer = rememberTextMeasurer(cacheSize = 128)
    val labelStyle = MaterialTheme.typography.labelMedium.copy(color = colors.onSurface)
    val labels = remember(graph, labelStyle) { HashMap<Int, TextLayoutResult>() }
    var frame by remember { mutableIntStateOf(0) }
    val px = with(density) { 1.dp.toPx() }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    val size = IntSize(constraints.maxWidth, constraints.maxHeight)
    // The first frame is already fitted (or centred on the requested note): no jump, no off-screen start.
    val initial = remember(graph, size) {
        if (inspection) layout.settle()
        // A small web (a note's neighbourhood) is shown whole; in a big one, start at the note.
        initialFocus?.takeIf { graph.nodes.size > SHOW_WHOLE_UP_TO }?.let(graph::indexOf)?.takeIf { it >= 0 }?.let { centredOn(layout, it, size, 1.4f) }
            // With a note selected, the card covers the bottom: fit above it.
            ?: fitAll(layout, size, labelRoom = 64 * px, topRoom = 64 * px, bottomRoom = (if (selectedId != null) 190 else 40) * px)
    }
    var scale by remember(initial) { mutableFloatStateOf(initial.first) }
    var offset by remember(initial) { mutableStateOf(initial.second) }

    val neighbours = remember(graph) {
        Array(graph.nodes.size) { mutableListOf<Int>() }.also { adj -> graph.edges.forEach { (a, b) -> adj[a] += b; adj[b] += a } }
    }
    val byDegree = remember(graph) { (0 until graph.nodes.size).sortedByDescending { graph.nodes[it].degree } }
    val selectedIndex = selectedId?.let(graph::indexOf)?.takeIf { it >= 0 }
    val highlighted = selectedIndex?.let { (neighbours[it] + it).toHashSet() }

    if (!inspection) LaunchedEffect(layout) {
        // Physics runs only while it's still moving, then costs nothing.
        while (!layout.settled) { withFrameNanos { }; layout.step(); frame++ }
    }

    fun screen(i: Int) = Offset(layout.x[i] * scale + offset.x, layout.y[i] * scale + offset.y)
    fun radius(i: Int) = (3f + sqrt(graph.nodes[i].degree.toFloat()) * 1.6f).coerceAtMost(12f) * px

    LaunchedEffect(centreRequest, graph) {
        val target = centreRequest?.let(graph::indexOf)?.takeIf { it >= 0 } ?: return@LaunchedEffect
        val (toScale, toOffset) = centredOn(layout, target, size, maxOf(scale, 1.4f))
        onCentred()
        // Glide rather than jump, so it's clear where the note sits relative to where you were.
        val fromScale = scale; val fromOffset = offset
        androidx.compose.animation.core.animate(0f, 1f, animationSpec = tween(CENTRE_MS, easing = FastOutSlowInEasing)) { t, _ ->
            scale = fromScale + (toScale - fromScale) * t
            offset = androidx.compose.ui.geometry.lerp(fromOffset, toOffset, t)
        }
    }

    Canvas(
        Modifier.fillMaxSize()
            .semantics { contentDescription = "Web of ${graph.nodes.size} notes and ${graph.edges.size} links. Use Find a note to browse them as a list." }
            .pointerInput(graph) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(0.15f, 6f)
                    offset = centroid - (centroid - offset) * (newScale / scale) + pan
                    scale = newScale
                }
            }
            .pointerInput(graph) {
                fun hit(p: Offset): Int? {
                    var best: Int? = null; var bestD = 28.dp.toPx()
                    for (i in 0 until layout.size) {
                        val d = hypot(layout.x[i] * scale + offset.x - p.x, layout.y[i] * scale + offset.y - p.y)
                        if (d < bestD) { bestD = d; best = i }
                    }
                    return best
                }
                detectTapGestures(
                    onTap = { p -> onSelect(hit(p)?.let { graph.nodes[it].id }) },
                    onDoubleTap = { p -> hit(p)?.let { onOpen(graph.nodes[it].id) } },
                )
            },
    ) {
        frame // read so each physics tick redraws
        val faded = highlighted != null
        for ((a, b) in graph.edges) {
            val on = highlighted != null && a in highlighted && b in highlighted && (a == selectedIndex || b == selectedIndex)
            drawLine(
                color = if (on) colors.primary else colors.outline.copy(alpha = if (faded) 0.15f else 0.45f),
                start = screen(a), end = screen(b), strokeWidth = if (on) 2f * px else 1f * px,
            )
        }
        for (i in 0 until layout.size) {
            val c = screen(i)
            if (c.x < -40 || c.y < -40 || c.x > this.size.width + 40 || c.y > this.size.height + 40) continue
            val r = radius(i)
            val dim = faded && i !in highlighted!!
            if (i == selectedIndex) drawCircle(colors.primary.copy(alpha = 0.18f), r * 2.6f, c)
            drawCircle(colors.background, r + 1.5f * px, c)
            drawCircle(if (i == selectedIndex) colors.secondary else colors.primary.copy(alpha = if (dim) 0.3f else 1f), r, c)
            drawCircle(colors.onSurface.copy(alpha = if (dim) 0.1f else 0.35f), r, c, style = Stroke(0.75f * px))
        }
        // Labels: the selection and its neighbours, or the best-connected notes once zoomed in.
        // Best-connected first; the collision check below keeps it readable at any zoom.
        val candidates = highlighted?.toList() ?: byDegree
        // Each label claims its space; one that would overlap a better-connected neighbour is skipped.
        val taken = ArrayList<androidx.compose.ui.geometry.Rect>()
        val ordered = if (selectedIndex != null) listOf(selectedIndex) + candidates.filter { it != selectedIndex } else candidates
        for (i in ordered) {
            if (taken.size >= MAX_LABELS) break
            val c = screen(i)
            if (c.x < 0 || c.y < 0 || c.x > this.size.width || c.y > this.size.height) continue
            val t = labels.getOrPut(i) { measurer.measure(graph.nodes[i].title.take(40), labelStyle) }
            val topLeft = Offset(c.x - t.size.width / 2f, c.y + radius(i) + 3f * px)
            val rect = androidx.compose.ui.geometry.Rect(topLeft, androidx.compose.ui.geometry.Size(t.size.width.toFloat(), t.size.height.toFloat())).inflate(2f * px)
            if (taken.any { it.overlaps(rect) }) continue
            taken += rect
            drawRect(colors.background.copy(alpha = 0.75f), rect.topLeft, rect.size)
            drawText(t, topLeft = topLeft)
        }
    }
    }
}

/** Scale and offset that show the whole layout with a margin. */
internal fun fitAll(layout: ForceLayout, size: IntSize, labelRoom: Float = 0f, topRoom: Float = 0f, bottomRoom: Float = labelRoom): Pair<Float, Offset> {
    if (layout.size == 0 || size.width == 0) return 1f to Offset(size.width / 2f, size.height / 2f)
    var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
    for (i in 0 until layout.size) { minX = minOf(minX, layout.x[i]); maxX = maxOf(maxX, layout.x[i]); minY = minOf(minY, layout.y[i]); maxY = maxOf(maxY, layout.y[i]) }
    val w = (maxX - minX).coerceAtLeast(1f); val h = (maxY - minY).coerceAtLeast(1f)
    // Labels are centred under their dots, so the edges need room for half a name.
    val availW = (size.width - 2 * labelRoom).coerceAtLeast(size.width * 0.5f)
    val availH = (size.height - topRoom - bottomRoom).coerceAtLeast(size.height * 0.35f)
    val scale = minOf(availW / w, availH / h).coerceIn(0.15f, 2.5f)
    return scale to Offset(size.width / 2f - (minX + w / 2) * scale, topRoom + availH / 2f - (minY + h / 2) * scale)
}

/** Scale and offset that put node [i] a little above the middle (the selection card sits below). */
internal fun centredOn(layout: ForceLayout, i: Int, size: IntSize, scale: Float): Pair<Float, Offset> =
    scale to Offset(size.width / 2f - layout.x[i] * scale, size.height * 0.38f - layout.y[i] * scale)
