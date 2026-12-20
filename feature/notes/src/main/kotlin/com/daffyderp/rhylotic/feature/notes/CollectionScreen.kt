@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.RhyMenuItem
import com.daffyderp.rhylotic.core.designsystem.RhyButton
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.widthIn
import com.daffyderp.rhylotic.core.designsystem.RhyAlertDialog
import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhyDropdownMenu
import com.daffyderp.rhylotic.core.designsystem.RhyRule
import com.daffyderp.rhylotic.core.designsystem.RhyScaffold
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTopBar
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import com.daffyderp.rhylotic.core.model.CollectionTotals
import com.daffyderp.rhylotic.core.model.NoteCollection
import com.daffyderp.rhylotic.core.model.CollectionFilters
import com.daffyderp.rhylotic.core.model.CollectionEdits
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.daffyderp.rhylotic.core.designsystem.imageFilter
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import com.daffyderp.rhylotic.core.designsystem.sharedElement
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.designsystem.pressScale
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
    /** Any change to the collection's shape (fields, views, filters, totals). */
    val onEdit: ((NoteCollection) -> NoteCollection) -> Unit = {},
    val onRenameChoice: (fieldId: String, old: String, new: String) -> Unit = { _, _, _ -> },
    /** How many items hold a value for a field, reported to the callback (for the removal warning). */
    val countValues: (CollectionField, (Int) -> Unit) -> Unit = { _, done -> done(0) },
    val onRemoveField: (fieldId: String) -> Unit = {},
    val onUnmake: () -> Unit = {},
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
            onEdit = { change -> scope.launch { data.collections.edit(folderId, change) } },
            onRenameChoice = { id, old, new -> scope.launch { data.collections.renameChoice(folderId, id, old, new) } },
            countValues = { f, done -> scope.launch { done(data.collections.valueCount(folderId, f)) } },
            onRemoveField = { id -> scope.launch { data.collections.removeField(folderId, id) } },
            // Back to the folder it is again (it used to stay here on "Not a collection any more").
            onUnmake = { scope.launch { data.collections.removeCollection(folderId); onBack() } },
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionContent(ui: CollectionUi, actions: CollectionActions = CollectionActions(), today: LocalDate = LocalDate.now(), initialPage: CollectionPage? = null) {
    val ready = ui as? CollectionUi.Ready
    val c = ready?.state?.collection
    val view = c?.defaultView
    var sortMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var unmaking by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf(initialPage) }
    val filtered = remember(ready?.state, view) { if (ready != null && c != null && view != null) CollectionFilters.apply(ready.state.items, { it.props }, { it.note.title }, c, view, today) else emptyList() }
    if (ready != null && c != null && view != null && page != null) {
        val s = ready.state
        val shown = filtered.size
        val back = { page = when (page) { is CollectionPage.Field, CollectionPage.NewField -> CollectionPage.Fields; CollectionPage.NewView -> CollectionPage.Views; is CollectionPage.Filter -> CollectionPage.Filters; else -> null } }
        when (val p = page!!) {
            CollectionPage.Fields -> FieldsPage(c, onBack = back, onOpen = { page = it }, onEdit = actions.onEdit)
            CollectionPage.NewField -> NewFieldPage(c, onBack = back) { name, type ->
                val (_, f) = CollectionEdits.addField(c, name, type)
                actions.onEdit { CollectionEdits.addField(it, name, type).first }
                page = if (type == FieldType.CHOICE || type == FieldType.CHOICES) CollectionPage.Field(f.id) else CollectionPage.Fields
            }
            is CollectionPage.Field -> c.field(p.id)?.let { f ->
                FieldPage(c, f, onBack = back, onEdit = actions.onEdit, onRenameChoice = { o, n -> actions.onRenameChoice(f.id, o, n) }, countValues = actions.countValues,
                    onRemove = { actions.onRemoveField(f.id); page = CollectionPage.Fields })
            } ?: run { page = CollectionPage.Fields }
            CollectionPage.Views -> ViewsPage(c, onBack = back, onOpen = { page = it }, onEdit = actions.onEdit)
            CollectionPage.NewView -> NewViewPage(c, onBack = back) { type, name, board, date -> actions.onEdit { CollectionEdits.addView(it, type, name, board, date).first }; page = null }
            CollectionPage.Filters -> FiltersPage(c, view, shown, s.items.size, onBack = back, onOpen = { page = it }, onEdit = actions.onEdit, today = today)
            is CollectionPage.Filter -> FilterPage(c, p.index?.let { view.filters.getOrNull(it) }, onBack = back) { fs ->
                actions.onEdit { cc ->
                    val v = cc.views.firstOrNull { it.id == view.id } ?: return@onEdit cc
                    CollectionEdits.updateView(cc, v.copy(filters = if (p.index == null) v.filters + fs else v.filters.mapIndexed { i, old -> if (i == p.index) fs else old }))
                }
                page = CollectionPage.Filters
            }
        }
        return
    }
    RhyScaffold(
        topBar = {
            RhyTopBar(
                title = {
                    Column {
                        Text(ready?.state?.folder?.name ?: "Collection", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (ready != null) {
                            val n = ready.state.items.size
                            // Filtered, it says how many show out of how many there are, so nothing seems lost.
                            Text((if (filtered.size != n) "${filtered.size} of " else "") + "$n ${if (n == 1) c!!.item else c!!.items}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                navigationIcon = { IconButton(onClick = actions.onBack) { Icon(RhyIcons.Back, contentDescription = "Back") } },
                actions = {
                    if (view != null) Box {
                        IconButton(onClick = { sortMenu = true }) { Icon(RhyIcons.Sort, contentDescription = "Sort ${view.name}") }
                        RhyDropdownMenu(sortMenu, { sortMenu = false }) {
                            RhyMenuItem("By title", onClick = { sortMenu = false; actions.onSort(view, null) })
                            for (f in c.fields.filter { it.type !in setOf(FieldType.PICTURE, FieldType.FILE) }) {
                                val current = view.sort.firstOrNull()?.takeIf { it.field == f.id }
                                RhyMenuItem(
                                    f.name, selected = current != null, trailing = when { current == null -> null; current.descending -> "↓"; else -> "↑" },
                                    onClick = { sortMenu = false; actions.onSort(view, SortSpec(f.id, descending = current?.descending == false || (current == null && f.type.numeric))) },
                                )
                            }
                        }
                    }
                    if (view != null) Box {
                        IconButton(onClick = { moreMenu = true }) { Icon(RhyIcons.More, contentDescription = "Collection options") }
                        RhyDropdownMenu(moreMenu, { moreMenu = false }) {
                            RhyMenuItem("Filter…", trailing = view.filters.size.takeIf { it > 0 }?.toString(), onClick = { moreMenu = false; page = CollectionPage.Filters })
                            RhyMenuItem("Fields…", onClick = { moreMenu = false; page = CollectionPage.Fields })
                            RhyMenuItem("Views…", onClick = { moreMenu = false; page = CollectionPage.Views })
                            RhyRule()
                            RhyMenuItem("Turn back into a folder", onClick = { moreMenu = false; unmaking = true })
                        }
                    }
                },
)
        },
        // The one way to add an item sits in a bar under the content, never over it.
        bottomBar = { if (c != null) CollectionNewItemBar("New ${c.item}", actions.onNewItem) },
) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (ui) {
                CollectionUi.Loading -> LoadingState()
                CollectionUi.NotACollection -> MessageState(RhyIcons.Error, "Not a collection any more", "This folder is a plain folder now. Its notes are safe.", actionLabel = "Back", onAction = actions.onBack)
                is CollectionUi.Ready -> Column(Modifier.fillMaxSize()) {
                    val s = ui.state
                    if (c!!.views.size > 1) {
                        val chips = rememberScrollState()
                        Row(Modifier.fadeWhenMore(chips).horizontalScroll(chips).padding(horizontal = Rhy.spacing.gutter), horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
                            for (v in c.views) RhyChip(
                                selected = v.id == view!!.id, onClick = { actions.onChooseView(v.id) }, label = { Text(v.name.ifBlank { v.type.label }) }, modifier = Modifier.heightIn(min = 48.dp),
)
                        }
                    }
                    if (s.items.isNotEmpty()) com.daffyderp.rhylotic.core.designsystem.FirstTimeHint(
                        com.daffyderp.rhylotic.core.designsystem.HintIds.COLLECTION_VIEWS,
                        "Each view shows the ${c.items} another way. The ⋮ menu filters them, and changes the fields and views.",
                        Modifier.padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.xs),
                    )
                    val activeFilters = remember(c, view) { CollectionFilters.active(c, view!!) }
                    if (activeFilters.isNotEmpty()) {
                        // What's filtering this view, each removable; tapping one edits it.
                        val filterChips = rememberScrollState()
                        Row(Modifier.fadeWhenMore(filterChips).horizontalScroll(filterChips).padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.xs), horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                            for (fs in activeFilters) {
                                val i = view!!.filters.indexOf(fs)
                                RhyChip(
                                    selected = true, onClick = { page = CollectionPage.Filter(i) },
                                    label = { Text(CollectionFilters.describe(c, fs, today), maxLines = 1) },
                                    trailingIcon = {
                                        Icon(RhyIcons.Close, contentDescription = "Remove filter", Modifier.size(18.dp).clickable {
                                            val v = view; actions.onEdit { cc -> CollectionEdits.updateView(cc, v.copy(filters = v.filters.filterIndexed { j, _ -> j != i })) }
                                        })
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
)
                            }
                            if (activeFilters.size > 1) Text(if (view!!.matchAny) "any" else "all", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (s.items.isEmpty()) {
                        MessageState(
                            RhyIcons.Collections, "No ${c.items} yet",
                            // No button of its own: New ${c.item} is in the bar just below.
                            "Each ${c.item} is a note in this folder, with fields you can sort and group by.",
                            tip = "Tap New ${c.item} below. Its fields (like ${c.fields.take(2).joinToString(" and ") { it.name }.ifEmpty { "a status" }}) are filled in at the top of its note.",
                        )
                    } else if (filtered.isEmpty()) {
                        MessageState(
                            RhyIcons.FilterOff, "No ${c.items} match",
                            "${s.items.size} ${if (s.items.size == 1) c.item else c.items} in all; the filters hide them.",
                            actionLabel = "Clear filters", onAction = { val v = view!!; actions.onEdit { cc -> CollectionEdits.updateView(cc, v.copy(filters = emptyList())) } },
                        )
                    } else {
                        val sorted = remember(filtered, view) { FieldValues.sort(filtered, { it.props }, { it.note.title }, view!!.sort.firstOrNull(), c) }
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
    if (unmaking && c != null) RhyAlertDialog(
        onDismissRequest = { unmaking = false },
        title = { Text("Turn back into a folder?") },
        text = { Text("The ${c.items} stay as notes, and each keeps its fields as front matter, so you can make it a collection again later.") },
        confirmButton = { RhyTextButton(onClick = { unmaking = false; actions.onUnmake() }) { Text("Turn back") } },
        dismissButton = { RhyTextButton(onClick = { unmaking = false }) { Text("Cancel") } },
)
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
    val p = Rhy.palette
    // A soft wash of the choice's hue with a dot of it; sized to its words, never cut short.
    val bg = hue.copy(alpha = if (p.dark) 0.26f else 0.16f).compositeOver(if (p.dark) p.raised else p.page)
    Row(
        modifier.background(bg, com.daffyderp.rhylotic.core.designsystem.RhyShapes.pill).padding(start = 7.dp, end = 9.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(5.dp).background(hue, com.daffyderp.rhylotic.core.designsystem.RhyShapes.pill))
        Text(text, style = MaterialTheme.typography.labelMedium, color = p.ink, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 5.dp))
    }
}

/** A field's value as it shows on a card or row: pills for choices, text for the rest. */
@Composable
private fun FieldValue(item: CollectionItem, f: CollectionField, s: CollectionState, today: LocalDate, modifier: Modifier = Modifier) {
    when (f.type) {
        FieldType.CHOICE, FieldType.CHOICES -> {
            val values = FieldValues.choices(item.props, f)
            if (values.isNotEmpty()) androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(Rhy.palette.forest))
                }
                Text(" ${Math.round(frac * 100)}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        FieldType.YESNO -> Text(if (FieldValues.yes(item.props, f)) "✓ ${f.name}" else "", style = MaterialTheme.typography.labelMedium, color = Rhy.palette.ink, modifier = modifier)
        else -> {
            val t = FieldValues.display(item.props, f, s.collection, today)
            if (t.isNotEmpty()) Text(t, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
        }
    }
}

/** A jacket's byline: the first text field with a value (the author, the maker, the place). */
private fun bylineOf(item: CollectionItem, s: CollectionState, today: LocalDate): String? =
    s.collection.fields.firstOrNull { it.type == FieldType.TEXT && FieldValues.display(item.props, it, s.collection, today).isNotBlank() }
        ?.let { FieldValues.display(item.props, it, s.collection, today) }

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
private fun Cover(item: CollectionItem, field: CollectionField?, modifier: Modifier, byline: String? = null) {
    val bmp = coverOf(item, field)
    if (bmp != null) {
        // Dimmed under Lamplight, as a note's pictures are.
        androidx.compose.foundation.Image(bmp, contentDescription = null, contentScale = ContentScale.Crop, colorFilter = Rhy.palette.imageFilter(), modifier = modifier.clip(MaterialTheme.shapes.medium))
    } else {
        // No picture: a typographic jacket set from the title (and the first text field as its byline).
        BookCover(item.note.title, byline, modifier)
    }
}

/** Breathing room under the last item, above the New bar (which the content ends above, so nothing is covered). */
private val Bottom = 24.dp

/**
 * The collection's one way to add an item ("New book"): a primary button on the dock's paper strip
 * (hairline on top, grain, the gesture-bar inset below), under the content rather than floating
 * over it. Its label wraps rather than truncates at the largest text.
 */
@Composable
internal fun CollectionNewItemBar(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    DockSurface(modifier.testTag("collection-new-bar")) {
        Box(Modifier.fillMaxWidth().padding(horizontal = Rhy.spacing.gutter, vertical = 10.dp), contentAlignment = Alignment.Center) {
            RhyButton(onClick = onClick, modifier = Modifier.widthIn(min = 200.dp, max = DockMaxGroupWidth).testTag("collection-new-item")) {
                Icon(RhyIcons.Add, contentDescription = null, modifier = Modifier.size(22.dp))
                Text(label, textAlign = TextAlign.Center)
            }
        }
    }
}

/** How wide the fade is where a row scrolls on past the edge. */
internal val MoreEdgeWidth = 40.dp

/** The fade itself: the canvas rising over the last stretch, so whatever follows reads as "more this way". */
internal fun moreEdgeBrush(canvas: Color, startX: Float, endX: Float) = androidx.compose.ui.graphics.Brush.horizontalGradient(
    0f to canvas.copy(alpha = 0f), 0.55f to canvas.copy(alpha = 0.8f), 1f to canvas, startX = startX, endX = endX,
)

/** A scrolling row's end fades while more of it lies past the edge (as the folder chips do). */
@Composable
private fun Modifier.fadeWhenMore(scroll: ScrollState): Modifier {
    val canvas = Rhy.palette.canvas
    return drawWithContent {
        drawContent()
        if (scroll.canScrollForward) {
            val w = MoreEdgeWidth.toPx()
            drawRect(moreEdgeBrush(canvas, size.width - w, size.width), topLeft = androidx.compose.ui.geometry.Offset(size.width - w, 0f), size = androidx.compose.ui.geometry.Size(w, size.height))
        }
    }
}

// ---- Table ----

@Composable
private fun TableView(s: CollectionState, v: CollectionView, items: List<CollectionItem>, actions: CollectionActions, today: LocalDate) {
    val cols = visibleFields(s, v).filter { it.type != FieldType.PICTURE }
    val scroll: ScrollState = rememberScrollState()
    val p = Rhy.palette
    // The title column stays put; once the rest scrolls under it, it casts a soft edge.
    val frozenEdge = Modifier.drawWithContent {
        drawContent()
        if (scroll.value > 0) drawRect(
            androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(p.shadow.copy(alpha = if (p.dark) 0.5f else 0.12f), androidx.compose.ui.graphics.Color.Transparent), startX = size.width, endX = size.width + 10.dp.toPx()),
            topLeft = androidx.compose.ui.geometry.Offset(size.width, 0f), size = androidx.compose.ui.geometry.Size(10.dp.toPx(), size.height),
        )
    }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    // Where the table ends on screen (the totals row's foot) once it's in view, so the edge fade
    // covers the table and not the empty paper below it.
    val tableEnd by remember { androidx.compose.runtime.derivedStateOf { list.layoutInfo.visibleItemsInfo.lastOrNull()?.takeIf { it.key == "totals" }?.let { it.offset + it.size } } }
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = Bottom)) {
        item(key = "head") {
            Row(Modifier.fillMaxWidth().padding(top = Rhy.spacing.sm), verticalAlignment = Alignment.Bottom) {
                Box(frozenEdge.zIndex(1f).background(p.canvas)) { HeaderCell("Title", 168) }
                Row(Modifier.horizontalScroll(scroll), verticalAlignment = Alignment.Bottom) { for (f in cols) HeaderCell(f.name, widthFor(f)) }
            }
            Box(Modifier.padding(horizontal = Rhy.spacing.gutter).fillMaxWidth().height(1.dp).background(p.ink.copy(alpha = 0.5f)))
        }
        items(items, key = { it.note.id }) { item ->
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClickLabel = "Open ${item.note.title}") { actions.onOpenNote(item.note.id) }, verticalAlignment = Alignment.CenterVertically) {
                Box(frozenEdge.zIndex(1f).background(p.canvas)) {
                    Text(
                        item.note.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleSmall, color = p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width((168 * tableScale()).dp).padding(start = Rhy.spacing.gutter, end = 10.dp, top = 12.dp, bottom = 12.dp),
                    )
                }
                Row(Modifier.horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
                    for (f in cols) Box(Modifier.width((widthFor(f) * tableScale()).dp).padding(horizontal = 10.dp, vertical = 10.dp)) { FieldValue(item, f, s, today) }
                }
            }
        }
        item(key = "totals") {
            Box(Modifier.padding(horizontal = Rhy.spacing.gutter).fillMaxWidth().height(0.6.dp).background(p.inkFaint.copy(alpha = 0.6f)))
            TotalsRow(s, v, items, cols, scroll, actions, today)
        }
    }
    // More columns off to the right: that edge fades, so the table reads as one that scrolls
    // rather than a column cut off. It goes once the last column is in view.
    if (scroll.canScrollForward) {
        val end = tableEnd
        val h = with(androidx.compose.ui.platform.LocalDensity.current) { (end ?: 0).toDp() }
        Box(
            Modifier.align(Alignment.TopEnd).width(MoreEdgeWidth).then(if (end != null) Modifier.height(h) else Modifier.fillMaxHeight())
                .drawBehind { drawRect(moreEdgeBrush(p.canvas, 0f, size.width)) }.testTag("table-more-edge"),
        )
    }
    }
}

/** The table's footer: the count, then a total per column; tap one to choose what it shows. */
@Composable
private fun TotalsRow(s: CollectionState, v: CollectionView, items: List<CollectionItem>, cols: List<CollectionField>, scroll: ScrollState, actions: CollectionActions, today: LocalDate) {
    val c = s.collection
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("${items.size} ${if (items.size == 1) c.item else c.items}", style = Rhy.type.meta, color = Rhy.palette.inkSoft,
            modifier = Modifier.width((168 * tableScale()).dp).padding(horizontal = Rhy.spacing.gutter, vertical = 12.dp))
        Row(Modifier.horizontalScroll(scroll)) {
            for (f in cols) {
                val kind = CollectionTotals.kind(v, f)
                val value = remember(items, f, kind) { CollectionTotals.value(items, { it.props }, f, kind, c, today) }
                var menu by remember { mutableStateOf(false) }
                Box(Modifier.width((widthFor(f) * tableScale()).dp)) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Choose the total for ${f.name}") { menu = true }.padding(horizontal = 10.dp, vertical = 6.dp)
                            .semantics(mergeDescendants = true) { contentDescription = "${f.name}: " + if (kind == "none") "no total" else "${CollectionTotals.labels[kind]} $value" },
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (kind != "none") {
                            Text(CollectionTotals.labels.getValue(kind), style = Rhy.type.meta.copy(fontSize = 10.5.sp), color = Rhy.palette.inkSoft)
                            Text(value, style = Rhy.type.figures.copy(color = Rhy.palette.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        } else Text("–", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.outline) // faint-ok: a dash mark for no total
                    }
                    RhyDropdownMenu(menu, { menu = false }) {
                        for (k in CollectionTotals.kindsFor(f)) RhyMenuItem(
                            CollectionTotals.labels.getValue(k), selected = k == kind,
                            onClick = { menu = false; actions.onEdit { cc -> cc.views.firstOrNull { it.id == v.id }?.let { CollectionEdits.updateView(cc, it.copy(totals = it.totals + (f.id to k))) } ?: cc } },
                        )
                    }
                }
            }
        }
    }
}

/** Table columns widen with the text size (up to half again), so long words don't break mid-word. */
@Composable
private fun tableScale(): Float = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.5f)

private fun widthFor(f: CollectionField): Int = when (f.type) {
    FieldType.YESNO, FieldType.RATING, FieldType.NUMBER, FieldType.PERCENT -> 104
    FieldType.TEXT, FieldType.NOTE, FieldType.URL, FieldType.CHOICES -> 176
    else -> 132
}

@Composable
private fun HeaderCell(text: String, width: Int) {
    Text(
        // Two lines before an ellipsis: a long name wraps between words instead of losing its end.
        text, style = Rhy.type.meta, color = Rhy.palette.inkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.width((width * tableScale()).dp).padding(start = if (width == 168) Rhy.spacing.gutter else 10.dp, end = 10.dp, top = 10.dp, bottom = 8.dp).semantics { heading() },
    )
}

// ---- Board ----

@Composable
private fun BoardView(s: CollectionState, v: CollectionView, items: List<CollectionItem>, actions: CollectionActions, today: LocalDate) {
    val field = v.board?.let { s.collection.field(it) }?.takeIf { it.type == FieldType.CHOICE }
    if (field == null) {
        MessageState(RhyIcons.Error, "This board has no column field", "A board groups ${s.collection.items} by a Choice field. Pick another view for now.")
        return
    }
    val cover = v.cover?.let { s.collection.field(it) }
    val shown = visibleFields(s, v).filter { it.id != field.id && it.type != FieldType.PICTURE }
    val columns = field.options.map { it.name to it.color } + listOf("" to 0)
    val grouped = remember(items, field) {
        items.groupBy { item -> FieldValues.choices(item.props, field).firstOrNull()?.let { val m = field.options.firstOrNull { o -> o.name.equals(it, true) }; m?.name ?: it } ?: "" }
    }
    val extra = grouped.keys.filter { k -> k.isNotEmpty() && field.options.none { it.name == k } }.map { it to 0 }
    // Drag and drop: long-press a card, carry it to a column, let go. Column bounds are kept in
    // root coordinates so the pointer can be matched to the column under it while the row scrolls.
    val colBounds = remember { mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }
    var dragging by remember { mutableStateOf<CollectionItem?>(null) }
    var dragPos by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var board by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val row = androidx.compose.foundation.lazy.rememberLazyListState()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    // A finger past the board's edge still counts as over the column at that edge.
    // Read from state each time, so the drop sees where the finger is now.
    fun columnUnderFinger(): String? {
        val p = androidx.compose.ui.geometry.Offset(dragPos.x.coerceIn(board.left + 1f, board.right - 1f), dragPos.y.coerceIn(board.top + 1f, board.bottom - 1f))
        return colBounds.entries.firstOrNull { e -> e.value.contains(p) }?.key
    }
    val target = dragging?.let { columnUnderFinger() }
    val columnOf = { item: CollectionItem -> grouped.entries.firstOrNull { item in it.value }?.key ?: "" }
    val edge = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.toPx() }
    // What TalkBack says after a move, by drag or by the Move to menu.
    var announcement by remember { mutableStateOf("") }
    val moved: (CollectionItem, String) -> Unit = { item, to ->
        announcement = "Moved ${item.note.title.ifBlank { "Untitled" }} to " + (to.ifEmpty { "No ${field.name.lowercase()}" })
    }
    val boardActions = remember(actions, field) {
        CollectionActions(
            onBack = actions.onBack, onOpenNote = actions.onOpenNote, onNewItem = actions.onNewItem,
            onSetValue = { id, f, v ->
                actions.onSetValue(id, f, v)
                items.firstOrNull { it.note.id == id }?.let { moved(it, (v as? PropValue.One)?.value.orEmpty()) }
            },
            onChooseView = actions.onChooseView, onSort = actions.onSort, onEdit = actions.onEdit, onRenameChoice = actions.onRenameChoice,
            countValues = actions.countValues, onRemoveField = actions.onRemoveField, onUnmake = actions.onUnmake,
        )
    }
    LaunchedEffect(dragging) {
        // Near the left or right edge, the board scrolls toward the column you're reaching for.
        while (dragging != null) {
            val x = dragPos.x - board.left
            val step = when { x < edge -> -18f; x > board.width - edge -> 18f; else -> 0f }
            if (step != 0f) row.scrollBy(step)
            kotlinx.coroutines.delay(16)
        }
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { board = it.boundsInRoot() }) {
        LazyRow(Modifier.fillMaxSize(), state = row, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.sm), horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.md)) {
            items(columns.dropLast(1) + extra + columns.takeLast(1), key = { "col:" + it.first }) { (name, color) ->
                val inCol = grouped[name].orEmpty()
                if (name.isEmpty() && inCol.isEmpty() && dragging == null) return@items
                DisposableEffect(name) { onDispose { colBounds.remove(name) } }
                val highlight = target == name && dragging?.let(columnOf) != name
                Column(
                    Modifier.width(264.dp).fillMaxHeight().clip(MaterialTheme.shapes.large)
                        // A shallow paper tray per column; it brightens when a card is held over it.
                        .background(if (highlight) Rhy.palette.accentWash else Rhy.palette.sunken.copy(alpha = if (Rhy.palette.dark) 0.7f else 0.55f))
                        .onGloballyPositioned { colBounds[name] = it.boundsInRoot() }.padding(Rhy.spacing.sm),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp).semantics(mergeDescendants = true) { heading() }) {
                        if (name.isEmpty()) Text("No ${field.name.lowercase()}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) else ChoicePill(name, color)
                        Text("  ${inCol.size}", style = Rhy.type.figures.copy(fontSize = 13.sp), color = Rhy.palette.inkSoft)
                    }
                    if (inCol.isEmpty()) Text(if (dragging != null) "Drop here" else "Nothing here", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
                    // Lazy, so a column of a thousand cards only builds what's on screen.
                    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = Bottom), verticalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
                        items(inCol, key = { it.note.id }) { item ->
                            BoardCard(
                                item, s, field, cover, shown, boardActions, today, lifted = dragging?.note?.id == item.note.id,
                                onDragStart = { p -> haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); dragging = item; dragPos = p },
                                onDrag = { d -> dragPos += d },
                                onDragEnd = {
                                    val to = columnUnderFinger()
                                    val moving = dragging
                                    dragging = null
                                    if (moving != null && to != null && to != columnOf(moving)) boardActions.onSetValue(moving.note.id, field, to.takeIf { it.isNotEmpty() }?.let { PropValue.One(it) })
                                },
                                onDragCancel = { dragging = null },
                            )
                        }
                    }
                }
            }
        }
        Box(Modifier.size(1.dp).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite; if (announcement.isNotEmpty()) contentDescription = announcement })
        dragging?.let { item ->
            // The card under your finger while you carry it.
            val density = androidx.compose.ui.platform.LocalDensity.current
            val x = with(density) { (dragPos.x - board.left).toDp() - 124.dp }
            val y = with(density) { (dragPos.y - board.top).toDp() - 28.dp }
            Surface(
                color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium, shadowElevation = 8.dp, tonalElevation = 2.dp,
                modifier = Modifier.offset(x, y).width(248.dp).graphicsLayer { rotationZ = -2f },
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(item.note.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (target == null) "Drop on a column" else if (target.isEmpty()) "No ${field.name.lowercase()}" else "To $target", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun BoardCard(
    item: CollectionItem, s: CollectionState, field: CollectionField, cover: CollectionField?, shown: List<CollectionField>, actions: CollectionActions, today: LocalDate,
    lifted: Boolean = false, onDragStart: (androidx.compose.ui.geometry.Offset) -> Unit = {}, onDrag: (androidx.compose.ui.geometry.Offset) -> Unit = {},
    onDragEnd: () -> Unit = {}, onDragCancel: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    var origin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    // The gesture outlives recompositions; it must call the latest callbacks, not the first ones.
    val start by androidx.compose.runtime.rememberUpdatedState(onDragStart)
    val move by androidx.compose.runtime.rememberUpdatedState(onDrag)
    val end by androidx.compose.runtime.rememberUpdatedState(onDragEnd)
    val cancel by androidx.compose.runtime.rememberUpdatedState(onDragCancel)
    Box(
        Modifier.fillMaxWidth().graphicsLayer { alpha = if (lifted) 0.35f else 1f }
            .onGloballyPositioned { origin = it.boundsInRoot().topLeft }
            .raisedSurface(Rhy.palette, com.daffyderp.rhylotic.core.designsystem.RhyShapes.control)
            .clip(com.daffyderp.rhylotic.core.designsystem.RhyShapes.control),
    ) {
        // The long-press drag sits on the same node as the tap, ahead of it, so a press that is held
        // becomes a drag and a quick one still opens the note.
        Column(
            Modifier.pointerInput(item.note.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { o -> start(origin + o) },
                    onDrag = { change, amount -> change.consume(); move(amount) },
                    onDragEnd = { end() }, onDragCancel = { cancel() },
                )
            }.clickable(onClickLabel = "Open ${item.note.title}") { actions.onOpenNote(item.note.id) },
        ) {
            if (cover != null && coverOf(item, cover) != null) Cover(item, cover, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f).padding(start = 12.dp, top = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.note.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    for (f in shown) FieldValue(item, f, s, today)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(RhyIcons.More, contentDescription = "Move ${item.note.title}") }
                    RhyDropdownMenu(menu, { menu = false }) {
                        Text("Move to", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                        for (o in field.options) RhyMenuItem(label = o.name, onClick = { menu = false; actions.onSetValue(item.note.id, field, PropValue.One(o.name)) }) { ChoicePill(o.name, o.color) }
                        RhyMenuItem("No ${field.name.lowercase()}", onClick = { menu = false; actions.onSetValue(item.note.id, field, null) })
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
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(top = Rhy.spacing.sm, bottom = Bottom)) {
        items(items, key = { it.note.id }) { item ->
            com.daffyderp.rhylotic.core.designsystem.RhyCard(
                Modifier.fillMaxWidth().padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.cardGap / 2),
                onClick = { actions.onOpenNote(item.note.id) },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (cover != null) { Cover(item, cover, Modifier.size(width = 40.dp, height = 58.dp), bylineOf(item, s, today)); Spacer(Modifier.width(Rhy.spacing.md)) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(item.note.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleMedium, color = Rhy.palette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (f in shown.take(3)) FieldValue(item, f, s, today)
                        }
                    }
                }
            }
        }
    }
}

// ---- Gallery ----

@Composable
private fun GalleryView(s: CollectionState, v: CollectionView, items: List<CollectionItem>, actions: CollectionActions, today: LocalDate) {
    val cover = v.cover?.let { s.collection.field(it) }
    val shown = visibleFields(s, v).filter { it.type != FieldType.PICTURE }
    LazyVerticalGrid(
        GridCells.Adaptive(140.dp), Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = Rhy.spacing.gutter, end = Rhy.spacing.gutter, top = Rhy.spacing.md, bottom = Bottom),
        horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.lg), verticalArrangement = Arrangement.spacedBy(Rhy.spacing.xl),
    ) {
        items(items, key = { it.note.id }) { item ->
            val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Column(
                Modifier.pressScale(press, 0.97f).clickable(press, indication = null, onClickLabel = "Open ${item.note.title}") { actions.onOpenNote(item.note.id) },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Cover(item, cover, Modifier.fillMaxWidth().aspectRatio(2f / 3f).sharedElement(com.daffyderp.rhylotic.core.designsystem.SharedKeys.note(item.note.id)), bylineOf(item, s, today))
                Text(item.note.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleSmall, color = Rhy.palette.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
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
        MessageState(RhyIcons.Error, "This calendar has no date field", "A calendar places ${s.collection.items} by a Date field. Pick another view for now.")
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
            IconButton(onClick = { monthKey = month.minusMonths(1).toString() }) { Icon(RhyIcons.ChevronLeft, contentDescription = "Previous month") }
            Text(
                month.month.getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + month.year,
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "onum"), textAlign = TextAlign.Center, modifier = Modifier.weight(1f).semantics { heading() },
            )
            IconButton(onClick = { monthKey = month.plusMonths(1).toString() }) { Icon(RhyIcons.ChevronRight, contentDescription = "Next month") }
        }
        val first = month.atDay(1)
        val lead = (first.dayOfWeek.value % 7) // weeks start on Sunday
        Row(Modifier.padding(horizontal = Rhy.spacing.gutter)) {
            for (w in listOf("S", "M", "T", "W", "T", "F", "S")) Text(w, style = Rhy.type.meta, color = Rhy.palette.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(vertical = 6.dp))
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
                        Modifier.weight(1f).height(52.dp).padding(3.dp).clip(com.daffyderp.rhylotic.core.designsystem.RhyShapes.control)
                            .background(if (isSel) Rhy.palette.accentWash else Color.Transparent)
                            .then(if (d == today) Modifier.border(1.5.dp, Rhy.palette.accent, com.daffyderp.rhylotic.core.designsystem.RhyShapes.control) else Modifier)
                            .clickable(onClickLabel = "Show ${s.collection.items} on ${FieldValues.formatDate(d, today)}") { selected = d.toString() }
                            .semantics(mergeDescendants = true) { contentDescription = FieldValues.formatDate(d, LocalDate.MIN) + if (count > 0) ", $count ${if (count == 1) s.collection.item else s.collection.items}" else "" },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            "$idx", style = Rhy.type.figures,
                            fontWeight = if (d == today) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (d == today) Rhy.palette.accent else Rhy.palette.ink,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            repeat(count.coerceAtMost(3)) { Box(Modifier.size(5.dp).clip(MaterialTheme.shapes.extraSmall).background(Rhy.palette.gilt)) }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(Rhy.spacing.lg))
        Text(FieldValues.formatDate(day, today), style = Rhy.type.overline, color = Rhy.palette.inkSoft, modifier = Modifier.padding(horizontal = Rhy.spacing.gutter).semantics { heading() })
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
        Text("Make “$folderName” a collection", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        Text(
            "Its notes become items with fields to sort, filter and see as a table, board, gallery or calendar. Notes and text stay as they are.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = s.sm),
        )
        LazyColumn(Modifier.heightIn(max = 520.dp)) {
            items(com.daffyderp.rhylotic.core.model.CollectionStarters.all, key = { it.id }) { st ->
                // Each starter with its own small jacket, as if choosing a binding.
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(onClickLabel = "Use ${st.name}") { onPick(st.id) }.padding(vertical = s.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BookCover(if (st.id == "blank") "Blank" else st.name, null, Modifier.size(width = 40.dp, height = 58.dp))
                    Column(Modifier.weight(1f).padding(start = s.md)) {
                        Text(if (st.id == "blank") "Start empty" else st.name, style = MaterialTheme.typography.titleMedium, color = Rhy.palette.ink)
                        Text(
                            if (st.fields.isEmpty()) "Add your own fields later" else st.fields.filter { !it.hidden }.joinToString(" · ") { it.name },
                            style = Rhy.type.caption, color = Rhy.palette.inkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(s.xl)) }
        }
    }
}
