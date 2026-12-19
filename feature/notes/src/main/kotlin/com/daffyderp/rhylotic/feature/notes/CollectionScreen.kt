package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.data.CollectionItem
import com.daffyderp.rhylotic.core.data.CollectionState
import com.daffyderp.rhylotic.core.designsystem.LoadingState
import com.daffyderp.rhylotic.core.designsystem.MessageState
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.rhyFilterChipColors
import com.daffyderp.rhylotic.core.model.CollectionField
import com.daffyderp.rhylotic.core.model.CollectionView
import com.daffyderp.rhylotic.core.model.FieldType
import com.daffyderp.rhylotic.core.model.FieldValues
import com.daffyderp.rhylotic.core.model.PropValue
import com.daffyderp.rhylotic.core.model.SortSpec
import com.daffyderp.rhylotic.core.model.ViewType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

sealed interface CollectionUi {
    data object Loading : CollectionUi
    data object NotACollection : CollectionUi
    data class Ready(val state: CollectionState) : CollectionUi
}

class CollectionActions(
    val onBack: () -> Unit = {},
    val onOpenNote: (String) -> Unit = {},
    val onNewItem: () -> Unit = {},
    /** Board moves: set the board field of a note to a value (null clears it). */
    val onSetValue: (noteId: String, field: CollectionField, value: PropValue?) -> Unit = { _, _, _ -> },
    val onChooseView: (String) -> Unit = {},
    val onSort: (CollectionView, SortSpec?) -> Unit = { _, _ -> },
)

@Composable
fun CollectionScreen(folderId: String, onBack: () -> Unit, onOpenNote: (String) -> Unit, onOpenNewNote: (String) -> Unit) {
    val data = dataContainer()
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    val state by produceState<CollectionUi>(CollectionUi.Loading, folderId) {
        data.collections.state(folderId).collect { value = if (it == null) CollectionUi.NotACollection else CollectionUi.Ready(it) }
    }
    CollectionContent(
        state,
        CollectionActions(
            onBack = onBack, onOpenNote = onOpenNote,
            onNewItem = {
                (state as? CollectionUi.Ready)?.let { s -> scope.launch { onOpenNewNote(data.collections.newItem(folderId, s.state.collection)) } }
            },
            onSetValue = { id, f, v -> scope.launch { data.collections.setValue(id, f, v) } },
            onChooseView = { id -> (state as? CollectionUi.Ready)?.let { s -> scope.launch { data.collections.save(folderId, s.state.collection.copy(view = id)) } } },
            onSort = { view, spec ->
                (state as? CollectionUi.Ready)?.let { s ->
                    val c = s.state.collection
                    scope.launch { data.collections.save(folderId, c.copy(views = c.views.map { if (it.id == view.id) it.copy(sort = listOfNotNull(spec)) else it })) }
                }
            },
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionContent(ui: CollectionUi, actions: CollectionActions = CollectionActions(), today: LocalDate = LocalDate.now()) {
    val ready = ui as? CollectionUi.Ready
    val c = ready?.state?.collection
    val view = c?.defaultView
    var sortMenu by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(ready?.state?.folder?.name ?: "Collection", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (ready != null) {
                            val n = ready.state.items.size
                            Text("$n ${if (n == 1) c!!.item else c!!.items}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                navigationIcon = { IconButton(onClick = actions.onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") } },
                actions = {
                    if (view != null) Box {
                        IconButton(onClick = { sortMenu = true }) { Icon(Icons.Outlined.Sort, contentDescription = "Sort ${view.name}") }
                        DropdownMenu(sortMenu, { sortMenu = false }) {
                            DropdownMenuItem(text = { Text("By title") }, onClick = { sortMenu = false; actions.onSort(view, null) })
                            for (f in c.fields.filter { it.type !in setOf(FieldType.PICTURE, FieldType.FILE) }) {
                                val current = view.sort.firstOrNull()?.takeIf { it.field == f.id }
                                DropdownMenuItem(
                                    text = { Text(f.name + when { current == null -> ""; current.descending -> "  ↓"; else -> "  ↑" }) },
                                    onClick = { sortMenu = false; actions.onSort(view, SortSpec(f.id, descending = current?.descending == false || (current == null && f.type.numeric))) },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            if (c != null) ExtendedFloatingActionButton(
                onClick = actions.onNewItem,
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("New ${c.item}", Modifier.clearAndSetSemantics { }) },
                modifier = Modifier.semantics { contentDescription = "New ${c.item}" },
                containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (ui) {
                CollectionUi.Loading -> LoadingState()
                CollectionUi.NotACollection -> MessageState(Icons.Outlined.ErrorOutline, "Not a collection any more", "This folder is a plain folder now. Its notes are safe.", actionLabel = "Back", onAction = actions.onBack)
                is CollectionUi.Ready -> Column(Modifier.fillMaxSize()) {
                    val s = ui.state
                    if (c!!.views.size > 1) {
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Rhy.spacing.gutter), horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
                            for (v in c.views) FilterChip(
                                selected = v.id == view!!.id, onClick = { actions.onChooseView(v.id) }, label = { Text(v.name.ifBlank { v.type.label }) },
                                colors = rhyFilterChipColors(), modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                    if (s.items.isEmpty()) {
                        MessageState(
                            Icons.Outlined.CollectionsBookmark, "No ${c.items} yet",
                            "Each ${c.item} is a note in this folder, with fields you can sort and group by.",
                            actionLabel = "New ${c.item}", onAction = actions.onNewItem,
                        )
                    } else {
                        val sorted = remember(s, view) { FieldValues.sort(s.items, { it.props }, { it.note.title }, view!!.sort.firstOrNull(), c) }
                        // A quick fade between views, so switching tabs reads as one screen changing shape.
                        androidx.compose.animation.Crossfade(targetState = view!!, animationSpec = androidx.compose.animation.core.tween(180), label = "collection view") { v ->
                            when (v.type) {
                                ViewType.TABLE -> TableView(s, v, sorted, actions, today)
                                ViewType.BOARD -> BoardView(s, v, sorted, actions, today)
                                ViewType.LIST -> ListView(s, v, sorted, actions, today)
                                ViewType.GALLERY -> GalleryView(s, v, sorted, actions, today)
                                ViewType.CALENDAR -> CalendarView(s, v, sorted, actions, today)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---- Shared pieces ----

/** Libraries 2's 12 choice colours, as hues mixed into the theme so they suit every theme. */
private val choiceHues = listOf(
    0xFF8C8C8C, 0xFFB5523B, 0xFFC27C2C, 0xFFB59A2E, 0xFF6E8F3A, 0xFF3F8A6B,
    0xFF3B7F8C, 0xFF4569A8, 0xFF6B5BA8, 0xFF9A4F94, 0xFFB04A6A, 0xFF7A5C46,
).map { Color(it) }

@Composable
internal fun ChoicePill(text: String, color: Int, modifier: Modifier = Modifier) {
    val hue = choiceHues[color.mod(12)]
    val bg = hue.copy(alpha = 0.22f).compositeOver(MaterialTheme.colorScheme.surface)
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.background(bg, MaterialTheme.shapes.small).border(1.dp, hue.copy(alpha = 0.45f), MaterialTheme.shapes.small).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** A field's value as it shows on a card or row: pills for choices, text for the rest. */
@Composable
private fun FieldValue(item: CollectionItem, f: CollectionField, s: CollectionState, today: LocalDate, modifier: Modifier = Modifier) {
    when (f.type) {
        FieldType.CHOICE, FieldType.CHOICES -> {
            val values = FieldValues.choices(item.props, f)
            if (values.isNotEmpty()) Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (v in values.take(3)) ChoicePill(v, f.options.firstOrNull { it.name.equals(v, true) }?.color ?: 0)
            }
        }
        FieldType.RATING -> FieldValues.number(item.props, f, s.collection, today)?.let { r ->
            val max = f.max ?: 5
            Text("★".repeat(r.toInt().coerceIn(0, max)) + (if (r % 1 >= 0.5) "½" else "") + "☆".repeat((max - r.toInt() - if (r % 1 >= 0.5) 1 else 0).coerceAtLeast(0)),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.tertiary, modifier = modifier.semantics { contentDescription = "${FieldValues.formatNumber(r, 1)} of $max stars" })
        }
        FieldType.PROGRESS -> FieldValues.number(item.props, f, s.collection, today)?.let { v ->
            val frac = (v / (f.max ?: 100)).toFloat().coerceIn(0f, 1f)
            Row(modifier, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(64.dp).height(6.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(MaterialTheme.colorScheme.primary))
                }
                Text(" ${Math.round(frac * 100)}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        FieldType.YESNO -> Text(if (FieldValues.yes(item.props, f)) "✓ ${f.name}" else "", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = modifier)
        else -> {
            val t = FieldValues.display(item.props, f, s.collection, today)
            if (t.isNotEmpty()) Text(t, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
        }
    }
}

private fun visibleFields(s: CollectionState, v: CollectionView): List<CollectionField> =
    v.visible?.mapNotNull { id -> s.collection.fields.firstOrNull { it.id == id } } ?: s.collection.fields.filter { !it.hidden }

/** A picture field's attachment as a small bitmap, or null. */
@Composable
private fun coverOf(item: CollectionItem, coverField: CollectionField?): ImageBitmap? {
    val att = coverField?.let { f -> item.props[f.key]?.strings?.firstOrNull() }?.let { Regex("""^\[?\[?att:([\w-]+)""").find(it.trim())?.groupValues?.get(1) } ?: return null
    val resolver = LocalAttachments.current
    val inspection = LocalInspectionMode.current
    return produceState(if (inspection) resolver?.file(att)?.let { decodeSampled(it, 480) } else null, att) {
        if (value == null) value = kotlinx.coroutines.withContext(Dispatchers.IO) { resolver?.file(att)?.let { decodeSampled(it, 480) } }
    }.value
}

@Composable
private fun Cover(item: CollectionItem, field: CollectionField?, modifier: Modifier) {
    val bmp = coverOf(item, field)
    if (bmp != null) {
        androidx.compose.foundation.Image(bmp, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier.clip(MaterialTheme.shapes.medium))
    } else {
        // No picture: the title's first letter on a tint taken from the title, so cards still differ.
        val hue = choiceHues[(item.note.title.hashCode().mod(11)) + 1]
        Box(modifier.clip(MaterialTheme.shapes.medium).background(hue.copy(alpha = 0.18f).compositeOver(MaterialTheme.colorScheme.surfaceContainer)), contentAlignment = Alignment.Center) {
            Text(item.note.title.trim().take(1).uppercase().ifEmpty { "·" }, style = MaterialTheme.typography.headlineMedium, color = hue.copy(alpha = 0.9f).compositeOver(MaterialTheme.colorScheme.onSurface))
        }
    }
}

private val Bottom = 96.dp // room for the FAB

// ---- Table ----

@Composable
private fun TableView(s: CollectionState, v: CollectionView, items: List<CollectionItem>, actions: CollectionActions, today: LocalDate) {
    val cols = visibleFields(s, v).filter { it.type != FieldType.PICTURE }
    val scroll: ScrollState = rememberScrollState()
    val line = MaterialTheme.colorScheme.outlineVariant
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = Bottom)) {
        item(key = "head") {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)) {
                HeaderCell("Title", 168)
                Row(Modifier.horizontalScroll(scroll)) { for (f in cols) HeaderCell(f.name, widthFor(f)) }
            }
            HorizontalDivider(color = line)
        }
        items(items, key = { it.note.id }) { item ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Open ${item.note.title}") { actions.onOpenNote(item.note.id) }, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.note.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(168.dp).padding(horizontal = Rhy.spacing.gutter, vertical = 10.dp),
                )
                Row(Modifier.horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
                    for (f in cols) Box(Modifier.width(widthFor(f).dp).padding(horizontal = 10.dp, vertical = 10.dp)) { FieldValue(item, f, s, today) }
                }
            }
            HorizontalDivider(color = line.copy(alpha = 0.5f))
        }
    }
}

private fun widthFor(f: CollectionField): Int = when (f.type) {
    FieldType.YESNO, FieldType.RATING, FieldType.NUMBER, FieldType.PERCENT -> 104
    FieldType.TEXT, FieldType.NOTE, FieldType.URL, FieldType.CHOICES -> 176
    else -> 132
}

@Composable
private fun HeaderCell(text: String, width: Int) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.width(width.dp).padding(horizontal = if (width == 168) Rhy.spacing.gutter else 10.dp, vertical = 12.dp).semantics { heading() },
    )
}

// ---- Board ----

@Composable
private fun BoardView(s: CollectionState, v: CollectionView, items: List<CollectionItem>, actions: CollectionActions, today: LocalDate) {
    val field = v.board?.let { s.collection.field(it) }?.takeIf { it.type == FieldType.CHOICE }
    if (field == null) {
        MessageState(Icons.Outlined.ErrorOutline, "This board has no column field", "A board groups ${s.collection.items} by a Choice field. Pick another view for now.")
        return
    }
    val cover = v.cover?.let { s.collection.field(it) }
    val shown = visibleFields(s, v).filter { it.id != field.id && it.type != FieldType.PICTURE }
    val columns = field.options.map { it.name to it.color } + listOf("" to 0)
    val grouped = remember(items, field) {
        items.groupBy { item -> FieldValues.choices(item.props, field).firstOrNull()?.let { val m = field.options.firstOrNull { o -> o.name.equals(it, true) }; m?.name ?: it } ?: "" }
    }
    val extra = grouped.keys.filter { k -> k.isNotEmpty() && field.options.none { it.name == k } }.map { it to 0 }
    LazyRow(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.sm), horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.md)) {
        items(columns.dropLast(1) + extra + columns.takeLast(1), key = { "col:" + it.first }) { (name, color) ->
            val inCol = grouped[name].orEmpty()
            if (name.isEmpty() && inCol.isEmpty()) return@items
            Column(Modifier.width(264.dp).fillMaxHeight().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(Rhy.spacing.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp).semantics(mergeDescendants = true) { heading() }) {
                    if (name.isEmpty()) Text("No ${field.name.lowercase()}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) else ChoicePill(name, color)
                    Text("  ${inCol.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // Lazy, so a column of a thousand cards only builds what's on screen.
                LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = Bottom), verticalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
                    items(inCol, key = { it.note.id }) { item -> BoardCard(item, s, field, cover, shown, actions, today) }
                }
            }
        }
    }
}

@Composable
private fun BoardCard(item: CollectionItem, s: CollectionState, field: CollectionField, cover: CollectionField?, shown: List<CollectionField>, actions: CollectionActions, today: LocalDate) {
    var menu by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.clickable(onClickLabel = "Open ${item.note.title}") { actions.onOpenNote(item.note.id) }) {
            if (cover != null && coverOf(item, cover) != null) Cover(item, cover, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f).padding(start = 12.dp, top = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.note.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    for (f in shown) FieldValue(item, f, s, today)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "Move ${item.note.title}") }
                    DropdownMenu(menu, { menu = false }) {
                        Text("Move to", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                        for (o in field.options) DropdownMenuItem(text = { ChoicePill(o.name, o.color) }, onClick = { menu = false; actions.onSetValue(item.note.id, field, PropValue.One(o.name)) })
                        DropdownMenuItem(text = { Text("No ${field.name.lowercase()}") }, onClick = { menu = false; actions.onSetValue(item.note.id, field, null) })
                    }
                }
            }
        }
    }
}

// ---- List ----

@Composable
private fun ListView(s: CollectionState, v: CollectionView, items: List<CollectionItem>, actions: CollectionActions, today: LocalDate) {
    val cover = v.cover?.let { s.collection.field(it) }
    val shown = visibleFields(s, v).filter { it.type != FieldType.PICTURE }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = Bottom)) {
        items(items, key = { it.note.id }) { item ->
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = "Open ${item.note.title}") { actions.onOpenNote(item.note.id) }.padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (cover != null) { Cover(item, cover, Modifier.size(52.dp)); Spacer(Modifier.width(Rhy.spacing.md)) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.note.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        for (f in shown.take(3)) FieldValue(item, f, s, today)
                    }
                }
            }
            HorizontalDivider(Modifier.padding(start = Rhy.spacing.gutter), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    }
}

// ---- Gallery ----

@Composable
private fun GalleryView(s: CollectionState, v: CollectionView, items: List<CollectionItem>, actions: CollectionActions, today: LocalDate) {
    val cover = v.cover?.let { s.collection.field(it) }
    val shown = visibleFields(s, v).filter { it.type != FieldType.PICTURE }
    LazyVerticalGrid(
        GridCells.Adaptive(150.dp), Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = Rhy.spacing.gutter, end = Rhy.spacing.gutter, top = Rhy.spacing.sm, bottom = Bottom),
        horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.md), verticalArrangement = Arrangement.spacedBy(Rhy.spacing.lg),
    ) {
        items(items, key = { it.note.id }) { item ->
            Column(Modifier.clickable(onClickLabel = "Open ${item.note.title}") { actions.onOpenNote(item.note.id) }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Cover(item, cover, Modifier.fillMaxWidth().aspectRatio(3f / 4f))
                Text(item.note.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                for (f in shown.take(2)) FieldValue(item, f, s, today)
            }
        }
    }
}

// ---- Calendar ----

@Composable
private fun CalendarView(s: CollectionState, v: CollectionView, items: List<CollectionItem>, actions: CollectionActions, today: LocalDate) {
    val field = v.date?.let { s.collection.field(it) }?.takeIf { it.type == FieldType.DATE || it.type == FieldType.DATERANGE }
    if (field == null) {
        MessageState(Icons.Outlined.ErrorOutline, "This calendar has no date field", "A calendar places ${s.collection.items} by a Date field. Pick another view for now.")
        return
    }
    fun span(item: CollectionItem): Pair<LocalDate, LocalDate>? =
        if (field.type == FieldType.DATE) FieldValues.date(item.props, field)?.let { it to it } else FieldValues.dateRange(item.props, field)
    var monthKey by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val month = YearMonth.parse(monthKey)
    var selected by rememberSaveable { mutableStateOf(today.toString()) }
    val day = LocalDate.parse(selected)
    val dated = items.mapNotNull { i -> span(i)?.let { i to it } }
    val undated = items.size - dated.size
    fun on(d: LocalDate) = dated.filter { (_, r) -> !d.isBefore(r.first) && !d.isAfter(r.second) }.map { it.first }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Bottom)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Rhy.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { monthKey = month.minusMonths(1).toString() }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month") }
            Text(
                month.month.getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + month.year,
                style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).semantics { heading() },
            )
            IconButton(onClick = { monthKey = month.plusMonths(1).toString() }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month") }
        }
        val first = month.atDay(1)
        val lead = (first.dayOfWeek.value % 7) // weeks start on Sunday
        Row(Modifier.padding(horizontal = Rhy.spacing.gutter)) {
            for (w in listOf("S", "M", "T", "W", "T", "F", "S")) Text(w, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        }
        val cells = lead + month.lengthOfMonth()
        for (week in 0 until (cells + 6) / 7) {
            Row(Modifier.padding(horizontal = Rhy.spacing.gutter)) {
                for (dow in 0 until 7) {
                    val idx = week * 7 + dow - lead + 1
                    if (idx < 1 || idx > month.lengthOfMonth()) { Spacer(Modifier.weight(1f).height(52.dp)); continue }
                    val d = month.atDay(idx)
                    val count = on(d).size
                    val isSel = d == day
                    Column(
                        Modifier.weight(1f).height(52.dp).padding(2.dp).clip(MaterialTheme.shapes.small)
                            .background(if (isSel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable(onClickLabel = "Show ${s.collection.items} on ${FieldValues.formatDate(d, today)}") { selected = d.toString() }
                            .semantics(mergeDescendants = true) { contentDescription = FieldValues.formatDate(d, LocalDate.MIN) + if (count > 0) ", $count ${if (count == 1) s.collection.item else s.collection.items}" else "" },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            "$idx", style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal,
                            color = if (d == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            repeat(count.coerceAtMost(3)) { Box(Modifier.size(5.dp).clip(MaterialTheme.shapes.extraSmall).background(MaterialTheme.colorScheme.tertiary)) }
                        }
                    }
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = Rhy.spacing.sm), color = MaterialTheme.colorScheme.outlineVariant)
        Text(FieldValues.formatDate(day, today), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = Rhy.spacing.gutter).semantics { heading() })
        val list = on(day)
        if (list.isEmpty()) Text("Nothing on this day.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.sm))
        for (item in list) {
            Text(
                item.note.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Open ${item.note.title}") { actions.onOpenNote(item.note.id) }.padding(horizontal = Rhy.spacing.gutter, vertical = 12.dp),
            )
        }
        if (undated > 0) Text(
            "$undated ${if (undated == 1) s.collection.item else s.collection.items} without a ${field.name.lowercase()}",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.sm),
        )
    }
}

// ---- Making a collection ----

/** The starters, as a picker: each shows its fields so the choice is informed. */
@Composable
fun CollectionStarterContent(folderName: String, onPick: (String) -> Unit) {
    val s = Rhy.spacing
    Column(Modifier.padding(horizontal = s.gutter)) {
        Text("Make “$folderName” a collection", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        Text(
            "Its notes become items with fields to sort, filter and see as a table, board, gallery or calendar. Notes and text stay as they are.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = s.sm),
        )
        LazyColumn(Modifier.heightIn(max = 520.dp)) {
            items(com.daffyderp.rhylotic.core.model.CollectionStarters.all, key = { it.id }) { st ->
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClickLabel = "Use ${st.name}") { onPick(st.id) }.padding(vertical = s.sm),
                ) {
                    Text(if (st.id == "blank") "Start empty" else st.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (st.fields.isEmpty()) "Add your own fields later" else st.fields.filter { !it.hidden }.joinToString(" · ") { it.name },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
            item { Spacer(Modifier.height(s.xl)) }
        }
    }
}
