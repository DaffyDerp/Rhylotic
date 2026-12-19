package com.daffyderp.rhylotic.feature.notes.garden

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.data.garden.GardenBed
import com.daffyderp.rhylotic.core.data.garden.GardenData
import com.daffyderp.rhylotic.core.data.garden.GardenPlant
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.core.model.garden.Garden
import com.daffyderp.rhylotic.feature.notes.dataContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

sealed interface GardenUi {
    data object Loading : GardenUi
    data class Failed(val message: String) : GardenUi
    data class Ready(val data: GardenData) : GardenUi
}

class GardenActions(
    val onBack: () -> Unit = {},
    val onOpenNote: (String) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onCat: (Boolean) -> Unit = {},
    val onSouthern: (Boolean) -> Unit = {},
)

/** The Garden, opened from the notes menu. A calm extra: nothing in the app sends you here. */
@Composable
fun GardenScreen(onBack: () -> Unit, onOpenNote: (String) -> Unit) {
    val data = dataContainer()
    val settings by data.settings.settings.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var attempt by remember { mutableStateOf(0) }
    val ui by produceState<GardenUi>(GardenUi.Loading, attempt) {
        value = GardenUi.Loading
        value = runCatching { GardenUi.Ready(data.garden.load()) }.getOrElse { GardenUi.Failed("The garden couldn't be planted: ${it.message ?: "unknown error"}.") }
    }
    val southern = settings?.gardenSouthern == true
    val now by produceState(java.time.LocalDateTime.now()) { while (true) { delay(60_000); value = java.time.LocalDateTime.now() } }
    val context = LocalContext.current
    val motion = remember { android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f }
    LightBars()
    GardenContent(
        ui = ui, sky = GardenSky.at(now, southern), cat = settings?.gardenCat != false, southern = southern, animate = motion,
        actions = GardenActions(
            onBack = onBack, onOpenNote = onOpenNote, onRetry = { attempt++ },
            onCat = { scope.launch { data.settings.setGarden(cat = it) } },
            onSouthern = { scope.launch { data.settings.setGarden(southern = it) } },
        ),
    )
}

/** Dark status-bar icons over the Garden's daylight, put back on the way out. */
@Composable
private fun LightBars() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? android.app.Activity)?.window
        val ctl = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        val status = ctl?.isAppearanceLightStatusBars
        val nav = ctl?.isAppearanceLightNavigationBars
        ctl?.isAppearanceLightStatusBars = true
        ctl?.isAppearanceLightNavigationBars = true
        onDispose { status?.let { ctl.isAppearanceLightStatusBars = it }; nav?.let { ctl.isAppearanceLightNavigationBars = it } }
    }
}

/**
 * Seconds since the screen opened, ticking with frames only while [animate]. Returned as State
 * and read only inside the sky and cat layers' draw blocks, so only those layers redraw each
 * frame: the room and its plants are drawn once (and again only while a plant sways).
 */
@Composable
private fun rememberClock(animate: Boolean): androidx.compose.runtime.State<Float> = produceState(0f, animate) {
    if (!animate) return@produceState
    val start = withFrameMillis { it }
    while (true) { withFrameMillis { value = (it - start) / 1000f } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GardenContent(ui: GardenUi, sky: GardenSky, cat: Boolean, southern: Boolean, animate: Boolean, actions: GardenActions, initialSelected: String? = null) {
    // Daylight in every theme.
    RhyloticTheme(theme = ThemeChoice.LIGHT) {
        var selected by remember { mutableStateOf<GardenPlant?>(null) }
        val data = (ui as? GardenUi.Ready)?.data
        LaunchedEffect(data, initialSelected) { if (initialSelected != null) selected = data?.plants?.firstOrNull { it.id == initialSelected } }
        val sways = remember { mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>() }
        val scope = rememberCoroutineScope()
        val touch: (GardenPlant) -> Unit = { p ->
            val a = sways.getOrPut(p.id) { Animatable(0f) }
            scope.launch { a.snapTo(0f); a.animateTo(1f, tween(2400, easing = LinearEasing)); sways.remove(p.id) }
        }
        val sway: (String) -> Float = { id -> sways[id]?.let { swayAt(it.value * 2.4f) } ?: 0f }
        var menu by remember { mutableStateOf(false) }
        Scaffold(
            containerColor = GardenColors.wall,
            contentColor = GardenColors.ink,
            topBar = {
                TopAppBar(
                expandedHeight = com.daffyderp.rhylotic.core.designsystem.rhyBarHeight(),
                    title = { Text("Garden") },
                    navigationIcon = { IconButton(onClick = actions.onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") } },
                    actions = {
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "Garden options") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("The cat") }, leadingIcon = { Checkbox(cat, null) }, onClick = { actions.onCat(!cat); menu = false })
                                DropdownMenuItem(text = { Text("Southern hemisphere seasons") }, leadingIcon = { Checkbox(southern, null) }, onClick = { actions.onSouthern(!southern); menu = false })
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = GardenColors.wall, scrolledContainerColor = GardenColors.wall),
                )
            },
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(pad)) {
                LazyColumn(contentPadding = PaddingValues(bottom = 120.dp)) {
                    item("scene") { Corner(data, loading = ui is GardenUi.Loading, sky = sky, cat = cat, animate = animate, sway = sway, onTouch = touch, onSelect = { selected = it }) }
                    item("summary") { Summary(ui, sky, actions) }
                    if (data != null) items(data.beds, key = { it.key }) { bed -> Bed(bed, sky, sway, onSelect = { touch(it); selected = it }) }
                }
                AnimatedVisibility(
                    visible = selected != null, modifier = Modifier.align(Alignment.BottomCenter),
                    enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut(),
                ) {
                    selected?.let { PlantCard(it, onOpen = { actions.onOpenNote(it.id) }, onClose = { selected = null }) }
                }
            }
        }
    }
}

@Composable
private fun Corner(
    data: GardenData?, loading: Boolean, sky: GardenSky, cat: Boolean, animate: Boolean,
    sway: (String) -> Float, onTouch: (GardenPlant) -> Unit, onSelect: (GardenPlant) -> Unit,
) {
    val t = rememberClock(animate)
    val pet = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val petCat: () -> Unit = { scope.launch { pet.animateTo(1f, tween(300)); delay(1600); pet.animateTo(0f, tween(900)) } }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val height = minOf(maxWidth * 0.98f, 440.dp)
        val density = LocalDensity.current
        val size = with(density) { Size(maxWidth.toPx(), height.toPx()) }
        val shown = if (loading) GardenData.EMPTY else data ?: GardenData.EMPTY
        val layout = remember(size, shown, loading) { SceneLayout(size, shown, emptyPot = !loading) }
        val pen = with(density) { Pen(1.05.dp.toPx(), sky.season) }
        val featured = shown.featured.joinToString(", ") { it.title.ifBlank { "Untitled" } }
        Box(
            Modifier.fillMaxWidth().height(height)
                .semantics {
                    contentDescription = buildString {
                        append("A corner of the garden. Through the window: ${sky.words.lowercase()}. ")
                        if (cat) append(if (sky.time == Garden.TimeOfDay.NIGHT) "The cat is asleep on the sill. " else "The cat sits on the sill watching the sky. ")
                        if (featured.isNotEmpty()) append("The biggest plants: $featured. ")
                        if (shown.shelf.isNotEmpty()) append("On the shelf: ${shown.shelf.joinToString(", ") { it.title.ifBlank { "Untitled" } }}.")
                    }
                }
                .pointerInput(layout, cat) {
                    detectTapGestures { o ->
                        if (cat && layout.cat.contains(o)) petCat()
                        else layout.hit(o)?.let { onTouch(it); onSelect(it) }
                    }
                }
                .pointerInput(layout) {
                    // Brushing a finger through the corner rustles what it passes.
                    detectDragGestures { change, drag -> layout.brushed(change.position - drag, change.position).forEach(onTouch) }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) { drawSky(layout, sky, if (sky.weather == Garden.Weather.CLEAR) 0f else t.value, pen) }
            Canvas(Modifier.fillMaxSize()) { drawRoom(layout, sky, pen, sway) }
            if (cat) {
                Canvas(Modifier.fillMaxSize()) { drawCat(layout, sky, t.value, pet.value, pen) }
                // A target TalkBack can find, sitting over the cat.
                with(density) {
                    Box(
                        Modifier.offset(layout.cat.left.toDp(), layout.cat.top.toDp()).size(maxOf(48.dp, layout.cat.width.toDp()), maxOf(48.dp, layout.cat.height.toDp()))
                            .semantics { contentDescription = "The cat"; role = Role.Button; onClick(label = "Pet the cat") { petCat(); true } },
                    )
                }
            }
        }
    }
}

@Composable
private fun Summary(ui: GardenUi, sky: GardenSky, actions: GardenActions) {
    val s = Rhy.spacing
    Column(Modifier.fillMaxWidth().padding(horizontal = s.lg, vertical = s.md)) {
        when (ui) {
            GardenUi.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                // A still arc in previews and screenshots, which wait for motion to stop.
                if (androidx.compose.ui.platform.LocalInspectionMode.current) CircularProgressIndicator(progress = { 0.3f }, modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = GardenColors.sapDeep)
                else CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = GardenColors.sapDeep)
                Text("  Planting your notes…", style = MaterialTheme.typography.bodyLarge, color = GardenColors.ink)
            }
            is GardenUi.Failed -> {
                Text(ui.message, style = MaterialTheme.typography.bodyLarge, color = GardenColors.ink)
                OutlinedButton(onClick = actions.onRetry, modifier = Modifier.padding(top = s.sm).heightIn(min = 48.dp)) { Text("Try again") }
            }
            is GardenUi.Ready -> {
                val d = ui.data
                if (d.isEmpty) {
                    Text("Your first note will grow here.", style = MaterialTheme.typography.titleMedium, color = GardenColors.ink)
                    Text("Every note becomes a plant. Longer notes grow taller, linked notes grow sturdier, and anything edited this week blooms.", style = MaterialTheme.typography.bodyMedium, color = GardenColors.ink.copy(alpha = 0.72f))
                } else {
                    Text("${plural(d.plants.size, "plant")} · ${d.blooming} blooming · ${sky.words}", style = MaterialTheme.typography.titleMedium, color = GardenColors.ink)
                    Text("Longer notes grow taller, linked notes sturdier; open tasks are buds and done ones seed pods. Tap a plant to see which note it is.", style = MaterialTheme.typography.bodySmall, color = GardenColors.ink.copy(alpha = 0.72f))
                }
            }
        }
    }
}

private fun plural(n: Int, word: String) = "%,d %s".format(n, if (n == 1) word else word + "s")

private val CELL_W = 104.dp
private val PLANT_H = 128.dp
private val GROUND_H = 26.dp

@Composable
private fun Bed(bed: GardenBed, sky: GardenSky, sway: (String) -> Float, onSelect: (GardenPlant) -> Unit) {
    val s = Rhy.spacing
    Column(Modifier.fillMaxWidth().padding(top = s.md)) {
        val kind = when (bed.type) { GardenBed.Type.ORCHARD -> "Orchard"; GardenBed.Type.MEADOW -> "Meadow of daily pages"; GardenBed.Type.POTS -> "Pots"; GardenBed.Type.FIELD -> "Open field"; GardenBed.Type.BED -> "Bed" }
        val noun = if (bed.type == GardenBed.Type.ORCHARD) "tree" else "plant"
        // Read as one heading: "Bed: Garden, 12 plants".
        Row(
            Modifier.padding(horizontal = s.lg).clearAndSetSemantics {
                heading()
                contentDescription = (if (kind == bed.label) kind else "$kind: ${bed.label}") + ", " + plural(bed.plants.size, noun)
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BedSign(bed)
            Text(
                "  ${plural(bed.plants.size, if (bed.type == GardenBed.Type.ORCHARD) "tree" else "plant")}",
                style = MaterialTheme.typography.bodySmall, color = GardenColors.ink.copy(alpha = 0.7f),
            )
        }
        LazyRow(contentPadding = PaddingValues(horizontal = s.md), modifier = Modifier.padding(top = s.xs)) {
            items(bed.plants, key = { it.id }) { p -> PlantCell(p, bed.type, sky, sway(p.id)) { onSelect(p) } }
        }
    }
}

@Composable
private fun BedSign(bed: GardenBed) {
    val name = bed.label
    Surface(
        color = mix(GardenColors.wood, GardenColors.cream, 0.55f), shape = MaterialTheme.shapes.small,
        border = androidx.compose.foundation.BorderStroke(1.dp, GardenColors.ink.copy(alpha = 0.6f)),
        modifier = Modifier.semantics { heading() },
    ) {
        Text(name, style = MaterialTheme.typography.titleSmall, color = GardenColors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp).widthIn(max = IntrinsicSizeCap))
    }
}

private val IntrinsicSizeCap = 220.dp

@Composable
private fun PlantCell(p: GardenPlant, type: GardenBed.Type, sky: GardenSky, sway: Float, onClick: () -> Unit) {
    val density = LocalDensity.current
    val pen = with(density) { Pen(0.95.dp.toPx(), sky.season) }
    Column(
        Modifier.width(CELL_W).clickable(onClickLabel = "Show plant", onClick = onClick).clearAndSetSemantics {
            contentDescription = p.label; role = Role.Button; onClick(label = "Show plant") { onClick(); true }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.width(CELL_W).height(PLANT_H + GROUND_H)) {
            val groundTop = size.height - GROUND_H.toPx()
            when (type) {
                GardenBed.Type.POTS -> {
                    val soil = pot(Offset(size.width / 2, size.height - 2.dp.toPx()), size.width * 0.42f, pen)
                    drawPlant(p.plant, soil, PLANT_H.toPx() * 0.9f, pen, sway)
                }
                else -> {
                    // A run of planter box: soil over a board; neighbouring cells join into one long bed.
                    val ground = when (type) { GardenBed.Type.MEADOW -> mix(GardenColors.sap, GardenColors.cream, 0.25f); GardenBed.Type.ORCHARD -> mix(GardenColors.moss, GardenColors.soil, 0.4f); else -> GardenColors.soil }
                    drawRect(ground, Offset(0f, groundTop), Size(size.width, GROUND_H.toPx() * 0.42f))
                    if (type == GardenBed.Type.FIELD || type == GardenBed.Type.MEADOW) {
                        drawRect(mix(ground, GardenColors.soil, 0.3f), Offset(0f, groundTop + GROUND_H.toPx() * 0.42f), Size(size.width, GROUND_H.toPx() * 0.58f))
                    } else {
                        val board = androidx.compose.ui.geometry.Rect(0f, groundTop + GROUND_H.toPx() * 0.4f, size.width, size.height)
                        drawRect(GardenColors.wood, board.topLeft, board.size)
                        hatch(Path().apply { addRect(board) }, board, pen.line * 1.8f, pen.fine, 0.3f, fromRight = 1f)
                        inkLine(board.topLeft, board.topRight, pen.line)
                        inkLine(board.bottomLeft, board.bottomRight, pen.line)
                    }
                    if (type == GardenBed.Type.MEADOW) for (i in 0..6) inkLine(Offset(i * size.width / 6, groundTop + 2), Offset(i * size.width / 6 + 3.dp.toPx(), groundTop - 5.dp.toPx()), pen.fine, 0.5f)
                    drawPlant(p.plant, Offset(size.width / 2, groundTop + 3.dp.toPx()), PLANT_H.toPx(), pen, sway)
                }
            }
        }
        Text(
            p.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.labelMedium, color = GardenColors.ink, maxLines = 2,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp).heightIn(min = 36.dp),
        )
    }
}

@Composable
private fun PlantCard(p: GardenPlant, onOpen: () -> Unit, onClose: () -> Unit) {
    val s = Rhy.spacing
    Surface(
        color = mix(GardenColors.wall, Color.White, 0.55f), contentColor = GardenColors.ink, shape = MaterialTheme.shapes.large, shadowElevation = 6.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, GardenColors.ink.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().padding(s.md).navigationBarsPadding(),
    ) {
        Row(Modifier.padding(start = s.md, top = s.md, bottom = s.md, end = s.xs), verticalAlignment = Alignment.Top) {
            val density = LocalDensity.current
            Canvas(Modifier.size(72.dp, 88.dp).clearAndSetSemantics {}) {
                val pen = with(density) { Pen(0.9.dp.toPx(), Garden.Season.SUMMER) }
                drawPlant(p.plant, Offset(size.width / 2, size.height - 2.dp.toPx()), size.height * 0.98f, pen)
            }
            Column(Modifier.weight(1f).padding(start = s.md)) {
                Text(p.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleMedium, color = GardenColors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${p.plant.species.name}, ${p.plant.state.label}: ${p.plant.looks}.", style = MaterialTheme.typography.bodyMedium, color = GardenColors.ink.copy(alpha = 0.8f))
                Text(details(p.plant), style = MaterialTheme.typography.bodySmall, color = GardenColors.ink.copy(alpha = 0.65f), modifier = Modifier.padding(top = 2.dp))
                Button(onClick = onOpen, modifier = Modifier.padding(top = s.sm).heightIn(min = 48.dp)) { Text("Open note") }
            }
            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = "Close") }
        }
    }
}

private fun details(p: Garden.Plant) = buildList {
    add(plural(p.words, "word"))
    add(if (p.links == 1) "1 link" else "${p.links} links")
    if (p.openTasks > 0) add(if (p.openTasks == 1) "1 bud (open task)" else "${p.openTasks} buds (open tasks)")
    if (p.doneTasks > 0) add(if (p.doneTasks == 1) "1 seed pod (done task)" else "${p.doneTasks} seed pods (done tasks)")
}.joinToString(" · ")

/** Settings → Garden. */
@Composable
fun GardenSettingsSection() {
    val data = dataContainer()
    val settings by data.settings.settings.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    val s = settings ?: return
    GardenSettingsContent(shown = s.gardenShown, onShown = { scope.launch { data.settings.setGarden(shown = it) } })
}

@Composable
fun GardenSettingsContent(shown: Boolean, onShown: (Boolean) -> Unit) {
    val s = Rhy.spacing
    Column(Modifier.padding(top = s.lg)) {
        Text("Garden", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Switch) { onShown(!shown) }.padding(vertical = s.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = s.sm)) {
                Text("Show the Garden", style = MaterialTheme.typography.bodyLarge)
                Text("Your notes as plants in a quiet corner, listed in the notes menu. Nothing changes in your notes either way.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            androidx.compose.material3.Switch(checked = shown, onCheckedChange = null)
        }
    }
}
