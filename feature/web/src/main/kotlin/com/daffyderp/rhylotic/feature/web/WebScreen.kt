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
import com.daffyderp.rhylotic.core.data.WebGraph
import com.daffyderp.rhylotic.core.designsystem.EngravingArt
import com.daffyderp.rhylotic.core.designsystem.Engraving
import com.daffyderp.rhylotic.core.designsystem.MessageState
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyButton
import com.daffyderp.rhylotic.core.designsystem.RhyCard
import com.daffyderp.rhylotic.core.designsystem.RhyChip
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
    /** [layout] is already warmed up, so the first frame isn't an explosion of dots. */
    class Loaded(val graph: WebGraph, val layout: ForceLayout) : WebLoad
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

@Composable
fun WebScreen(focusId: String?, onOpenNote: (String) -> Unit, onBack: (() -> Unit)?, onNotes: () -> Unit = { onBack?.invoke() }) {
    val data = (LocalContext.current.applicationContext as DataContainerOwner).data
    val load by produceState<WebLoad>(WebLoad.Loading) {
        value = try {
            withContext(Dispatchers.Default) {
                val g = data.notes.webGraph()
                WebLoad.Loaded(g, layoutFor(g).apply { repeat(WARM_UP_TICKS) { step() } })
            }
        } catch (e: Exception) {
            WebLoad.Failed("Couldn't build the Web. Your notes are fine; try again later.")
        }
    }
    WebContent(load, focusId, onOpenNote, onBack, onNotes)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
/** [onBack] null: the Web is a place in the dock, so no back arrow; [onNotes] is where "Back to notes" goes. */
fun WebContent(load: WebLoad, focusId: String?, onOpenNote: (String) -> Unit = {}, onBack: (() -> Unit)? = {}, onNotes: () -> Unit = { onBack?.invoke() }) {
    val s = Rhy.spacing
    val p = Rhy.palette
    var aroundOnly by rememberSaveable { mutableStateOf(focusId != null) }
    var listOpen by rememberSaveable { mutableStateOf(false) }
    var centreRequest by remember { mutableStateOf<String?>(null) }
    var selectedId by rememberSaveable { mutableStateOf(focusId) }

    val loaded = load as? WebLoad.Loaded
    val focusInGraph = focusId != null && loaded != null && loaded.graph.indexOf(focusId) >= 0
    val shown: Pair<WebGraph, ForceLayout>? = remember(loaded, aroundOnly, focusInGraph) {
        when {
            loaded == null -> null
            aroundOnly && focusInGraph -> loaded.graph.neighbourhood(focusId!!).let { g -> g to layoutFor(g).apply { settle(400) } }
            else -> loaded.graph to loaded.layout
        }
    }
    val focusTitle = loaded?.graph?.nodes?.firstOrNull { it.id == focusId }?.title

    RhyScaffold(
        topBar = {
            RhyTopBar(
                // Around a note, the bar names the note; the selected "Around this note" chip says the rest
                // ("Around Character notes" was cut to "Around Char…" at large text).
                title = { Text(if (aroundOnly && focusTitle != null) focusTitle else "Web", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { onBack?.let { b -> IconButton(onClick = b) { Icon(RhyIcons.Back, contentDescription = "Back") } } },
                actions = {
                    if (shown != null && !shown.first.isEmpty) {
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
        Box(Modifier.padding(padding).fillMaxSize().onGloballyPositioned { chartAt = it.positionInRoot() }) {
            when {
                load is WebLoad.Loading -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(s.md, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                    EngravingArt(Engraving.Constellation, Modifier.size(132.dp))
                    Text("Charting your Web…", style = Rhy.type.caption, color = p.inkSoft)
                    RhyInkDots()
                }
                load is WebLoad.Failed -> MessageState(RhyIcons.Error, "The Web didn't load", load.message, actionLabel = "Back to notes", onAction = onNotes)
                shown == null || shown.first.isEmpty -> MessageState(
                    RhyIcons.Web, "No links yet",
                    "The Web grows as you link notes with [[double brackets]]. Each linked note becomes a star, each link a thread.",
                    actionLabel = "Back to notes", onAction = onNotes,
                )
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
                    Column(
                        Modifier.align(Alignment.TopStart).padding(horizontal = s.gutter, vertical = s.sm).testTag("web-overlay"),
                        verticalArrangement = Arrangement.spacedBy(s.xs),
                    ) {
                        if (focusId != null) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                                if (focusInGraph) RhyChip(selected = aroundOnly, onClick = { aroundOnly = true }, label = { Text("Around this note") }, modifier = keptClear("around"))
                                RhyChip(selected = !aroundOnly || !focusInGraph, onClick = { aroundOnly = false }, label = { Text("Whole Web") }, modifier = keptClear("whole"))
                            }
                            if (!focusInGraph) Text("This note has no links yet, so it isn't in the Web.", style = Rhy.type.caption, color = p.inkSoft, modifier = keptClear("unlinked"))
                        }
                        if (!aroundOnly && graph.nodes.size >= NotesRepository.WEB_MAX_NODES) {
                            Text("The ${"%,d".format(graph.nodes.size)} most-linked notes", style = Rhy.type.meta, color = p.inkSoft, modifier = keptClear("count"))
                        }
                    }
                    val sel = selectedId?.let { id -> graph.nodes.firstOrNull { it.id == id } }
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
                                title = n.title, links = n.degree, onOpen = { onOpenNote(n.id) }, onCentre = { centreRequest = n.id },
                                modifier = Modifier.onSizeChanged { if (openedSelected && openingCard == 0f) openingCard = kotlin.math.ceil(it.height + with(density) { 24.dp.toPx() }) },
                            )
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
    val p = Rhy.palette
    // At large text the card is one row (name, Open, Centre as an icon), so the chart keeps its room:
    // the full card took about 45% of the canvas at 2.0.
    if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.5f) {
        RhyCard(modifier.fillMaxWidth().navigationBarsPadding().padding(s.gutter).testTag("web-card-compact"), lifted = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { contentDescription = "$title, linked with $links ${if (links == 1) "note" else "notes"}" })
                RhyButton(onClick = onOpen, modifier = Modifier.padding(start = s.sm)) { Text("Open") }
                IconButton(onClick = onCentre) { Icon(RhyIcons.Focus, contentDescription = "Centre on $title") }
            }
        }
        return
    }
    RhyCard(modifier.fillMaxWidth().navigationBarsPadding().padding(s.gutter), lifted = true) {
        // A no-break space keeps the number with its noun ("LINKED WITH 5 / NOTES" broke at 2.0x).
        Text(if (links == 1) "Linked with 1\u00A0note" else "Linked with $links\u00A0notes", style = Rhy.type.meta, color = p.inkSoft)
        Spacer(Modifier.size(s.xs))
        Text(title, style = MaterialTheme.typography.headlineSmall, color = p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.size(s.md))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.sm)) {
            RhyButton(onClick = onOpen) { Text("Open note") }
            RhySecondaryButton(onClick = onCentre) {
                Icon(RhyIcons.Focus, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Centre")
            }
        }
    }
}

/** The Web as a list: findable by name, and the way TalkBack users explore it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NodeListSheet(graph: WebGraph, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val s = Rhy.spacing
    val p = Rhy.palette
    var filter by rememberSaveable { mutableStateOf("") }
    val rows = remember(graph, filter) {
        graph.nodes.filter { filter.isBlank() || it.title.contains(filter.trim(), ignoreCase = true) }.sortedByDescending { it.degree }
    }
    // Fully open straight away: the keyboard and the list need the room.
    RhySheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = s.gutter)) {
            Text("Notes in the Web", style = MaterialTheme.typography.headlineSmall)
            RhyTextField(filter, { filter = it }, singleLine = true, label = { Text("Find a note") }, modifier = Modifier.fillMaxWidth().padding(vertical = s.md))
            LazyColumn(Modifier.heightIn(max = 480.dp)) {
                items(rows, key = { it.id }) { n ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClickLabel = "Centre on ${n.title}") { onPick(n.id) },
                    ) {
                        Text(n.title, style = MaterialTheme.typography.titleMedium, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(if (n.degree == 1) "1 link" else "${n.degree} links", style = Rhy.type.meta, color = p.inkSoft)
                    }
                }
            }
            Spacer(Modifier.size(s.xl))
        }
    }
}
