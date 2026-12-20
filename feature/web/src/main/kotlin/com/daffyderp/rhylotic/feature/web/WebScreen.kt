@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.daffyderp.rhylotic.feature.web

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.data.DataContainerOwner
import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.data.WebFilter
import com.daffyderp.rhylotic.core.data.WebGraph
import com.daffyderp.rhylotic.core.data.WebNode
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.EngravingArt
import com.daffyderp.rhylotic.core.designsystem.Engraving
import com.daffyderp.rhylotic.core.designsystem.MessageState
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhyButton
import com.daffyderp.rhylotic.core.designsystem.RhyCard
import com.daffyderp.rhylotic.core.designsystem.RhyInkDots
import com.daffyderp.rhylotic.core.designsystem.RhyMotion
import com.daffyderp.rhylotic.core.designsystem.RhyScaffold
import com.daffyderp.rhylotic.core.designsystem.RhySecondaryButton
import com.daffyderp.rhylotic.core.designsystem.RhySheet
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.designsystem.RhyTopBar
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface WebLoad {
    data object Loading : WebLoad
    /**
     * [layout] is already warmed up, so the first frame isn't an explosion of dots. [lonely] are
     * the notes with no links, for the ring (see [lonelyNotes]).
     */
    class Loaded(val graph: WebGraph, val layout: ForceLayout, val lonely: List<WebNode> = emptyList()) : WebLoad
    data class Failed(val message: String) : WebLoad
}

/** Warm-up ticks before the first frame: the worst of the movement happens off screen. */
private const val WARM_UP_TICKS = 120

/** Folder of each node as a cluster index (-1 for notes outside folders). */
fun clusterGroups(graph: WebGraph): IntArray {
    val ids = HashMap<String, Int>()
    return IntArray(graph.nodes.size) { i -> graph.nodes[i].group?.let { g -> ids.getOrPut(g) { ids.size } } ?: -1 }
}

fun layoutFor(graph: WebGraph) = ForceLayout(graph.nodes.size, graph.edges, clusterGroups(graph))

/**
 * A layout for [sub] (a filtered part of [full]) that starts where its stars already sat in the
 * whole Web, so a filter thins the chart instead of reshuffling it. Warmed up like the whole Web;
 * the chart animates the rest. Built once per filter, never per frame.
 */
fun layoutWithin(full: WebGraph, fullLayout: ForceLayout, sub: WebGraph): ForceLayout {
    val at = HashMap<String, Int>(full.nodes.size * 2)
    full.nodes.forEachIndexed { i, n -> at[n.id] = i }
    return layoutFor(sub).apply {
        sub.nodes.forEachIndexed { i, n -> at[n.id]?.let { j -> x[i] = fullLayout.x[j]; y[i] = fullLayout.y[j] } }
        repeat(WARM_UP_TICKS) { step() }
    }
}

/** For tests: told which thread lays out each filter or neighbourhood. */
@androidx.annotation.VisibleForTesting
var webLayoutProbe: ((Thread) -> Unit)? = null

/** Up to this many notes a filter or neighbourhood is laid out at once; above it, off the main thread. */
const val WEB_SYNC_LAYOUT_MAX = 300

/** The filter survives rotation and process death as a flat list ("f:" folder ids, "t:" tags). */
val WebFilterSaver = androidx.compose.runtime.saveable.listSaver<WebFilter, String>(
    save = { f -> f.folderIds.map { "f:$it" } + f.tags.map { "t:$it" } },
    restore = { l -> WebFilter(l.filter { it.startsWith("f:") }.map { it.drop(2) }.toSet(), l.filter { it.startsWith("t:") }.map { it.drop(2) }.toSet()) },
)

@Composable
fun WebScreen(focusId: String?, onOpenNote: (String) -> Unit, onBack: (() -> Unit)?, onNotes: () -> Unit = { onBack?.invoke() }) {
    val data = (LocalContext.current.applicationContext as DataContainerOwner).data
    val load by produceState<WebLoad>(WebLoad.Loading) {
        value = try {
            withContext(Dispatchers.Default) {
                val g = data.notes.webGraph()
                WebLoad.Loaded(g, layoutFor(g).apply { repeat(WARM_UP_TICKS) { step() } }, lonelyNotes(data.notes, g))
            }
        } catch (e: Exception) {
            WebLoad.Failed("Couldn't build the Web. Your notes are fine; try again later.")
        }
    }
    WebContent(load, focusId, onOpenNote, onBack, onNotes, notePreview = { id -> withContext(Dispatchers.IO) { notePreviewText(data.notes, id) } })
}

/** A note's opening, as plain text, for the long-press preview. */
suspend fun notePreviewText(repo: NotesRepository, id: String): String? {
    val note = repo.getNote(id) ?: return null
    if (note.locked) return "This note is locked."
    return com.daffyderp.rhylotic.core.model.Markdown.preview(note.body, 400, note.title)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
/** [onBack] null: the Web is a place in the dock, so no back arrow; [onNotes] is where "Back to notes" goes. */
fun WebContent(
    load: WebLoad, focusId: String?, onOpenNote: (String) -> Unit = {}, onBack: (() -> Unit)? = {}, onNotes: () -> Unit = { onBack?.invoke() },
    initialFilter: WebFilter = WebFilter(),
    /** A note's first lines for the long-press preview and the list's "Preview" action. */
    notePreview: suspend (String) -> String? = { null },
    initialRing: Boolean = false,
    /** For screenshots: a note's long-press preview, open. */
    initialPreview: String? = null,
) {
    val s = Rhy.spacing
    val p = Rhy.palette
    var aroundOnly by rememberSaveable { mutableStateOf(focusId != null) }
    var listOpen by rememberSaveable { mutableStateOf(false) }
    var centreRequest by remember { mutableStateOf<String?>(null) }
    var selectedId by rememberSaveable { mutableStateOf(focusId) }
    var filterOpen by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable(stateSaver = WebFilterSaver) { mutableStateOf(initialFilter) }
    var depth by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(2) }
    var ringFitRequest by remember { mutableStateOf(0) }

    val loaded = load as? WebLoad.Loaded
    val focusInGraph = focusId != null && loaded != null && loaded.graph.indexOf(focusId) >= 0
    // The sheet's choices come from the whole Web, so they don't vanish as the filter narrows it.
    val folderRows = remember(loaded) { loaded?.graph?.folderTree().orEmpty() }
    val tagRows = remember(loaded) { loaded?.graph?.tagCounts().orEmpty() }
    // A saved filter naming a folder or tag the Web no longer has would quietly hide everything.
    val active = remember(loaded, filter) {
        if (loaded == null) filter else WebFilter(
            filter.folderIds.filterTo(HashSet()) { id -> folderRows.any { it.folder.id == id } },
            filter.tags.filterTo(HashSet()) { t -> tagRows.any { it.first.equals(t, ignoreCase = true) } },
        )
    }
    // Filtered once per change of filter or reach, never per frame, and off the main thread: a
    // neighbourhood or filter lays out up to the whole graph (hundreds of steps at 2,000 notes). The
    // chart keeps the last one until the new one is ready, and quick taps replace each other.
    fun shownFor(l: WebLoad.Loaded): Pair<WebGraph, ForceLayout> {
        val laidOut = aroundOnly && focusInGraph || active.isActive
        if (laidOut) webLayoutProbe?.invoke(Thread.currentThread())
        return when {
            aroundOnly && focusInGraph -> l.graph.neighbourhood(focusId!!, depth).filtered(active, keep = focusId).let { g -> g to layoutFor(g).apply { settle(400) } }
            active.isActive -> l.graph.filtered(active).let { g -> g to layoutWithin(l.graph, l.layout, g) }
            else -> l.graph to l.layout
        }
    }
    val inspecting = androidx.compose.ui.platform.LocalInspectionMode.current
    val wholeWeb = loaded != null && !(aroundOnly && focusInGraph) && !active.isActive
    // When the Web arrives: the whole Web at once (nothing to work out), or a small Web's view; a big
    // Web's neighbourhood or filter follows from the background (meanwhile "Charting your Web…").
    val firstShown = remember(loaded) { if (loaded != null && (inspecting || wholeWeb || loaded.graph.nodes.size <= WEB_SYNC_LAYOUT_MAX)) shownFor(loaded) else null }
    val shownState: Pair<WebGraph, ForceLayout>? by androidx.compose.runtime.produceState(firstShown, loaded, aroundOnly, focusInGraph, depth, active) {
        value = when {
            loaded == null -> null
            wholeWeb -> loaded.graph to loaded.layout // nothing to work out
            // Previews and screenshots draw it at once, and so does a small Web (cheap, and no flash).
            inspecting || loaded.graph.nodes.size <= WEB_SYNC_LAYOUT_MAX -> shownFor(loaded)
            else -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { shownFor(loaded) }
        }
    }
    // produceState keeps its value across key changes; a newly loaded Web uses its own first view.
    val shown = shownState ?: firstShown
    val focusTitle = loaded?.graph?.nodes?.firstOrNull { it.id == focusId }?.title
    // The ring belongs to the whole Web: "Around this note" has no lonely notes in it.
    val lonely = if (loaded != null && !(aroundOnly && focusInGraph)) loaded.lonely else emptyList()
    // Opened from a lonely note: the ring shows from the first frame, with the note selected on it.
    val focusLonely = focusId != null && loaded != null && loaded.lonely.any { it.id == focusId }
    var showRing by rememberSaveable(focusLonely) { mutableStateOf(initialRing || focusLonely) }

    RhyScaffold(
        topBar = {
            RhyTopBar(
                // Around a note, the bar names the note; the selected "Around this note" chip says the rest
                // ("Around Character notes" was cut to "Around Char…" at large text).
                title = { Text(if (aroundOnly && focusTitle != null) focusTitle else "Web", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { onBack?.let { b -> IconButton(onClick = b) { Icon(RhyIcons.Back, contentDescription = "Back") } } },
                actions = {
                    if (shown != null && shown.first.nodes.isNotEmpty() && loaded?.graph?.isEmpty == false) {
                        IconButton(onClick = { listOpen = true }) { Icon(RhyIcons.Search, contentDescription = "Find a note in the Web (as a list)") }
                    }
                },
            )
        },
    ) { padding ->
        // Each control drawn over the chart reports its box here (in the chart's coordinates), and
        // the chart places no name under it: "Around this note" sat on "The lighthouse" at 2.0x.
        // Each control's own box, not the column's: the empty corner beside a short chip stays usable.
        val kept = remember { androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }
        // Both in root coordinates, so neither callback depends on the other having run first.
        var chartAt by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
        @Composable
        fun keptClear(key: String): Modifier {
            androidx.compose.runtime.DisposableEffect(key) { onDispose { kept.remove(key) } }
            return Modifier.onGloballyPositioned { c -> kept[key] = c.boundsInRoot() }
        }
        // The chips over the chart: Around / Whole Web, Filter, the reach around a note, the filter in force.
        @Composable
        fun androidx.compose.foundation.layout.BoxScope.controls(count: Int) = WebControls(
            focusId = focusId, focusInGraph = focusInGraph, aroundOnly = aroundOnly, onAroundOnly = { aroundOnly = it },
            depth = depth, onDepth = { depth = it },
            filter = active, folders = folderRows, canFilter = folderRows.isNotEmpty() || tagRows.isNotEmpty(),
            onOpenFilter = { filterOpen = true }, onFilter = { filter = it },
            capped = !aroundOnly && count >= NotesRepository.WEB_MAX_NODES, count = count,
            keptClear = { keptClear(it) },
            modifier = Modifier.align(Alignment.TopStart),
            lonelyChip = if (lonely.isEmpty()) null else ({
                RhyChip(
                    selected = showRing,
                    onClick = {
                        showRing = !showRing
                        if (showRing) ringFitRequest++
                        else if (lonely.any { it.id == selectedId }) selectedId = null
                    },
                    label = { Text("Lonely notes\u00A0·\u00A0${lonely.size}") },
                    modifier = keptClear("lonely"),
                )
            }),
        )
        Box(Modifier.padding(padding).fillMaxSize().onGloballyPositioned { chartAt = it.positionInRoot() }) {
            when {
                load is WebLoad.Loading -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(s.md, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                    EngravingArt(Engraving.Constellation, Modifier.size(132.dp))
                    Text("Charting your Web…", style = Rhy.type.caption, color = p.inkSoft)
                    RhyInkDots()
                }
                load is WebLoad.Failed -> MessageState(RhyIcons.Error, "The Web didn't load", load.message, actionLabel = "Back to notes", onAction = onNotes)
                // A big Web's neighbourhood or filter is still being laid out: not "no links".
                loaded != null && shown == null && !loaded.graph.isEmpty -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(s.md, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                    EngravingArt(Engraving.Constellation, Modifier.size(132.dp))
                    Text("Charting your Web…", style = Rhy.type.caption, color = p.inkSoft)
                    RhyInkDots()
                }
                loaded == null || shown == null || loaded.graph.isEmpty -> MessageState(
                    RhyIcons.Web, "No links yet",
                    "The Web grows as you link notes with [[double brackets]]. Each linked note becomes a star, each link a thread.",
                    actionLabel = "Back to notes", onAction = onNotes,
                    tip = "In a note, type [[ and pick another note's name: both appear here, joined.",
                )
                // The filter left nothing: say so, and keep the controls to change it.
                shown.first.nodes.isEmpty() -> {
                    MessageState(
                        RhyIcons.FilterOff, "Nothing matches",
                        "No note in the Web is in those folders with those tags.",
                        actionLabel = "Clear filter", onAction = { filter = WebFilter() },
                    )
                    controls(0)
                }
                else -> {
                    val (graph, layout) = shown
                    val density = LocalDensity.current
                    // The card that opens with the page (a note's Web opens on it) is measured once and
                    // the fit keeps the stars above it: at 2.0x it is far taller than the 200dp allowed
                    // for it, and the note's own star ended up under it. Later selections don't refit.
                    val openedSelected = remember(graph) { selectedId != null }
                    var openingCard by remember(graph) { mutableStateOf(0f) }
                    val cardRoom = if (selectedId == null) with(density) { 48.dp.toPx() } else maxOf(with(density) { 200.dp.toPx() }, openingCard)
                    WebChart(
                        graph = graph, layout = layout,
                        lonely = lonely, showRing = showRing, ringFitRequest = ringFitRequest, notePreview = notePreview, initialPreview = initialPreview,
                        initialFocus = focusId,
                        selectedId = selectedId, onSelect = { selectedId = it },
                        centreRequest = centreRequest, onCentred = { centreRequest = null },
                        onOpen = onOpenNote,
                        bottomRoom = cardRoom,
                        keepClear = kept.values.map { it.translate(-chartAt) },
                        // Below the chips, with a name's height to spare: at 2.0x they are two rows deep.
                        topRoom = kept.values.maxOfOrNull { it.bottom - chartAt.y }?.let { b -> kotlin.math.ceil(b + with(density) { 24.dp.toPx() }) } ?: 0f,
                        fitKey = openingCard,
                    )
                    controls(graph.nodes.size)
                    val sel = selectedId?.let { id -> graph.nodes.firstOrNull { it.id == id } ?: lonely.firstOrNull { it.id == id }?.takeIf { showRing } }
                    // Keeps showing the last selection while it slides away.
                    var lastSel by remember { mutableStateOf(sel) }
                    if (sel != null) lastSel = sel
                    AnimatedVisibility(
                        visible = sel != null,
                        enter = slideInVertically(RhyMotion.settle()) { it / 2 } + fadeIn(RhyMotion.fadeIn()),
                        exit = slideOutVertically(RhyMotion.snappy()) { it / 2 } + fadeOut(RhyMotion.fadeOut()),
                        modifier = Modifier.align(Alignment.BottomCenter),
                    ) {
                        lastSel?.let { n ->
                            SelectionCard(
                                title = n.title, links = n.degree, lonely = graph.indexOf(n.id) < 0, onOpen = { onOpenNote(n.id) }, onCentre = { centreRequest = n.id },
                                modifier = Modifier.onSizeChanged { if (openedSelected && openingCard == 0f) openingCard = kotlin.math.ceil(it.height + with(density) { 24.dp.toPx() }) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (filterOpen && loaded != null) {
        WebFilterSheet(
            folders = folderRows, tags = tagRows, filter = active, onFilter = { filter = it },
            showing = shown?.first?.nodes?.size ?: 0, onDismiss = { filterOpen = false },
        )
    }
    if (listOpen && shown != null) {
        NodeListSheet(
            shown.first, lonely, notePreview,
            onPick = { id ->
                // A lonely note is on the ring: show it, then fly there.
                if (lonely.any { it.id == id }) showRing = true
                selectedId = id; centreRequest = id; listOpen = false
            },
            onDismiss = { listOpen = false },
        )
    }
}

@Composable
private fun SelectionCard(title: String, links: Int, onOpen: () -> Unit, onCentre: () -> Unit, modifier: Modifier = Modifier, lonely: Boolean = false) {
    val s = Rhy.spacing
    val p = Rhy.palette
    // At large text the card is one row (name, Open, Centre as an icon), so the chart keeps its room:
    // the full card took about 45% of the canvas at 2.0.
    if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.5f) {
        RhyCard(modifier.fillMaxWidth().navigationBarsPadding().padding(s.gutter).testTag("web-card-compact"), lifted = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { contentDescription = if (lonely) "$title, not linked yet" else "$title, linked with $links ${if (links == 1) "note" else "notes"}" })
                // One word at large text; it opens the note to add a link from it all the same.
                RhyButton(onClick = onOpen, modifier = Modifier.padding(start = s.sm).semantics { if (lonely) contentDescription = "Link from $title" }) { Text(if (lonely) "Link" else "Open") }
                IconButton(onClick = onCentre) { Icon(RhyIcons.Focus, contentDescription = "Centre on $title") }
            }
        }
        return
    }
    RhyCard(modifier.fillMaxWidth().navigationBarsPadding().padding(s.gutter), lifted = true) {
        // A no-break space keeps the number with its noun ("LINKED WITH 5 / NOTES" broke at 2.0x).
        Text(when { lonely -> "Not linked yet"; links == 1 -> "Linked with 1\u00A0note"; else -> "Linked with $links\u00A0notes" }, style = Rhy.type.meta, color = p.inkSoft)
        Spacer(Modifier.size(s.xs))
        Text(title, style = MaterialTheme.typography.headlineSmall, color = p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.size(s.md))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.sm)) {
            // A lonely note opens to be linked from: its links are written in it.
            RhyButton(onClick = onOpen) { Text(if (lonely) "Link from…" else "Open note") }
            RhySecondaryButton(onClick = onCentre) {
                Icon(RhyIcons.Focus, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Centre")
            }
        }
    }
}

/**
 * The Web as a list: findable by name, and the way TalkBack users explore it. Picking a row (or
 * Go on the keyboard, for the best match) flies the chart to that note. Each row has a "Preview"
 * action, the list's long press: the note's first lines open under it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NodeListSheet(graph: WebGraph, lonely: List<WebNode>, notePreview: suspend (String) -> String?, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val s = Rhy.spacing
    val p = Rhy.palette
    var filter by rememberSaveable { mutableStateOf("") }
    var previewing by rememberSaveable { mutableStateOf<String?>(null) }
    val rows = remember(graph, lonely, filter) {
        (graph.nodes.sortedByDescending { it.degree } + lonely).filter { filter.isBlank() || it.title.contains(filter.trim(), ignoreCase = true) }
    }
    // Fully open straight away: the keyboard and the list need the room.
    RhySheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = s.gutter)) {
            Text("Notes in the Web", style = MaterialTheme.typography.headlineSmall)
            RhyTextField(
                filter, { filter = it }, singleLine = true, label = { Text("Find a note") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { rows.firstOrNull()?.let { onPick(it.id) } }),
                modifier = Modifier.fillMaxWidth().padding(vertical = s.md),
            )
            LazyColumn(Modifier.heightIn(max = 480.dp)) {
                items(rows, key = { it.id }) { n ->
                    val open = previewing == n.id
                    Column(
                        Modifier.fillMaxWidth()
                            .clickable(onClickLabel = "Centre on ${n.title}") { onPick(n.id) }
                            .semantics {
                                customActions = listOf(CustomAccessibilityAction(if (open) "Hide preview" else "Preview") { previewing = if (open) null else n.id; true })
                            },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(n.title, style = MaterialTheme.typography.titleMedium, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(when (n.degree) { 0 -> "Not linked"; 1 -> "1 link"; else -> "${n.degree} links" }, style = Rhy.type.meta, color = p.inkSoft)
                        }
                        if (open) {
                            val text by produceState<String?>(null, n.id) { value = runCatching { notePreview(n.id) }.getOrNull() }
                            Text(
                                text?.takeIf { it.isNotBlank() }?.let { previewCut(it, 240) } ?: "Nothing written yet.",
                                style = Rhy.type.reading.copy(fontSize = 15.sp, lineHeight = 23.sp), color = p.ink,
                                modifier = Modifier.padding(bottom = s.md).testTag("web-list-preview"),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.size(s.xl))
        }
    }
}
