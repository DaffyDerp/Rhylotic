package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.RhySegmented
import com.daffyderp.rhylotic.core.designsystem.RhyAlertDialog
import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhyDropdownMenu
import com.daffyderp.rhylotic.core.designsystem.RhyRule
import com.daffyderp.rhylotic.core.designsystem.RhyScaffold
import com.daffyderp.rhylotic.core.designsystem.RhySecondaryButton
import com.daffyderp.rhylotic.core.designsystem.RhySwitch
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.designsystem.RhyTopBar
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.semantics.customActions
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.model.ChoiceOption
import com.daffyderp.rhylotic.core.model.CollectionEdits
import com.daffyderp.rhylotic.core.model.CollectionField
import com.daffyderp.rhylotic.core.model.CollectionFilters
import com.daffyderp.rhylotic.core.model.CollectionView
import com.daffyderp.rhylotic.core.model.FieldType
import com.daffyderp.rhylotic.core.model.FieldValues
import com.daffyderp.rhylotic.core.model.FilterSpec
import com.daffyderp.rhylotic.core.model.NoteCollection
import com.daffyderp.rhylotic.core.model.ViewType
import java.time.LocalDate

/** Which editing page the collection screen shows, if any. */
sealed interface CollectionPage {
    data object Fields : CollectionPage
    data class Field(val id: String) : CollectionPage
    data object NewField : CollectionPage
    data object Views : CollectionPage
    data object NewView : CollectionPage
    data object Filters : CollectionPage
    /** [index] of the filter being edited, or null for a new one. */
    data class Filter(val index: Int?) : CollectionPage
}

/** Types offered for new fields. Calculated and file fields come only from starters and Libraries 2. */
internal val newFieldTypes = FieldType.entries.filter { it != FieldType.CALC && it != FieldType.FILE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorScaffold(title: String, onBack: () -> Unit, action: (@Composable () -> Unit)? = null, content: @Composable (PaddingValues) -> Unit) {
    BackHandler(onBack = onBack)
    RhyScaffold(
        topBar = {
            RhyTopBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(RhyIcons.Back, contentDescription = "Back") } },
                actions = { action?.invoke() },
)
        },
        content = content,
)
}

/**
 * Reordering a slip: a grip of six inked dots at its end. Drag it up or down and the slip moves
 * one place for every slip-height dragged, following the finger; TalkBack offers "Move up" and
 * "Move down" as actions on the grip instead.
 */
@Composable
private fun DragGrip(name: String, canUp: Boolean, canDown: Boolean, onMove: (Int) -> Unit, onDrag: (Float) -> Unit) {
    val p = Rhy.palette
    val step = with(androidx.compose.ui.platform.LocalDensity.current) { 64.dp.toPx() }
    val latestUp by androidx.compose.runtime.rememberUpdatedState(canUp)
    val latestDown by androidx.compose.runtime.rememberUpdatedState(canDown)
    val latestMove by androidx.compose.runtime.rememberUpdatedState(onMove)
    val haptics = com.daffyderp.rhylotic.core.designsystem.rememberHaptics()
    Box(
        Modifier.size(48.dp)
            .pointerInput(Unit) {
                var acc = 0f
                detectVerticalDragGestures(
                    onDragStart = { acc = 0f; haptics.tick() },
                    onDragEnd = { acc = 0f; onDrag(0f) },
                    onDragCancel = { acc = 0f; onDrag(0f) },
                ) { change, dy ->
                    change.consume()
                    acc += dy
                    if (acc > step / 2 && latestDown) { latestMove(1); acc -= step; haptics.tick() }
                    else if (acc < -step / 2 && latestUp) { latestMove(-1); acc += step; haptics.tick() }
                    onDrag(acc)
                }
            }
            .semantics {
                contentDescription = "Reorder $name"
                customActions = listOfNotNull(
                    if (canUp) androidx.compose.ui.semantics.CustomAccessibilityAction("Move up") { onMove(-1); true } else null,
                    if (canDown) androidx.compose.ui.semantics.CustomAccessibilityAction("Move down") { onMove(1); true } else null,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(width = 10.dp, height = 16.dp)) {
            val r = 1.6.dp.toPx()
            for (col in 0..1) for (row in 0..2) drawCircle(p.inkFaint, r, androidx.compose.ui.geometry.Offset(r + col * (size.width - 2 * r), r + row * (size.height - 2 * r) / 2))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text.uppercase(), style = Rhy.type.overline, color = Rhy.palette.inkSoft,
        modifier = Modifier.padding(start = Rhy.spacing.gutter + 6.dp, end = Rhy.spacing.gutter, top = Rhy.spacing.xl, bottom = Rhy.spacing.sm).semantics { heading() })
}

// ---- Fields ----

@Composable
fun FieldsPage(c: NoteCollection, onBack: () -> Unit, onOpen: (CollectionPage) -> Unit, onEdit: ((NoteCollection) -> NoteCollection) -> Unit) {
    EditorScaffold("Fields", onBack) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = Rhy.spacing.xl)) {
            item { Text("Every ${c.item} has these. Values live in each note's front matter, so they travel with it.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.sm)) }
            items(c.fields, key = { it.id }) { f ->
                val i = c.fields.indexOf(f)
                var drag by remember { mutableFloatStateOf(0f) }
                Row(
                    Modifier.fillMaxWidth().zIndex(if (drag != 0f) 1f else 0f).graphicsLayer { translationY = drag; shadowElevation = if (drag != 0f) 8.dp.toPx() else 0f; shape = com.daffyderp.rhylotic.core.designsystem.RhyShapes.control }.padding(horizontal = Rhy.spacing.gutter, vertical = 4.dp).raisedSurface(Rhy.palette, com.daffyderp.rhylotic.core.designsystem.RhyShapes.control).clip(com.daffyderp.rhylotic.core.designsystem.RhyShapes.control).heightIn(min = 56.dp).clickable(onClickLabel = "Edit ${f.name}") { onOpen(CollectionPage.Field(f.id)) }.padding(start = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(f.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            if (f.hidden) Icon(RhyIcons.Hidden, contentDescription = "Hidden", Modifier.padding(start = 6.dp).size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(fieldSummary(f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DragGrip(f.name, i > 0, i < c.fields.size - 1, onMove = { by -> onEdit { CollectionEdits.moveField(it, f.id, by) } }, onDrag = { drag = it })
                }
            }
            item {
                RhySecondaryButton(onClick = { onOpen(CollectionPage.NewField) }, modifier = Modifier.padding(Rhy.spacing.gutter).heightIn(min = 48.dp)) {
                    Icon(RhyIcons.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(Rhy.spacing.xs)); Text("Add a field")
                }
            }
        }
    }
}

private fun fieldSummary(f: CollectionField): String = when (f.type) {
    FieldType.CHOICE, FieldType.CHOICES -> f.type.label + if (f.options.isEmpty()) ": no choices yet" else ": " + f.options.joinToString(", ") { it.name }
    FieldType.RATING -> "Rating out of ${f.max ?: 5}"
    FieldType.MONEY -> "Money in ${f.currency}"
    FieldType.CALC -> "Calculated"
    else -> f.type.label
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewFieldPage(c: NoteCollection, onBack: () -> Unit, onAdd: (String, FieldType) -> Unit) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(FieldType.TEXT) }
    EditorScaffold("New field", onBack, action = { RhyTextButton(onClick = { onAdd(name, type) }, enabled = name.isNotBlank()) { Text("Add") } }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(horizontal = Rhy.spacing.gutter)) {
            RhyTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, placeholder = { Text("Like Author or Price") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onAdd(name, type) }),
                modifier = Modifier.fillMaxWidth().padding(top = Rhy.spacing.sm))
            Text("Kind of value", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Rhy.spacing.lg, bottom = Rhy.spacing.xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm), verticalArrangement = Arrangement.spacedBy(Rhy.spacing.xs)) {
                for (t in newFieldTypes) RhyChip(selected = t == type, onClick = { type = t }, label = { Text(t.label) }, modifier = Modifier.heightIn(min = 48.dp))
            }
            Text(typeHint(type, c), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Rhy.spacing.md))
        }
    }
}

private fun typeHint(t: FieldType, c: NoteCollection) = when (t) {
    FieldType.CHOICE -> "One of a list you choose next, like a status. Boards make a column for each."
    FieldType.CHOICES -> "Any of a list, like genres."
    FieldType.RATING -> "Stars, out of 5 unless you change it."
    FieldType.DATE, FieldType.DATERANGE -> "Shows on the calendar view."
    FieldType.NOTE -> "Links to another note by its title."
    FieldType.PICTURE -> "A photo, shown as the cover in gallery and list views."
    FieldType.MONEY -> "Totals add up under tables."
    else -> "Shown on each ${c.item} and in tables."
}

/**
 * One field: name, the settings its type has, its choices, and removal. Choice renames rewrite
 * every item holding them ([onRenameChoice]); removing asks first, saying how many values go.
 */
@Composable
fun FieldPage(
    c: NoteCollection, field: CollectionField, onBack: () -> Unit,
    onEdit: ((NoteCollection) -> NoteCollection) -> Unit, onRenameChoice: (old: String, new: String) -> Unit,
    countValues: (CollectionField, (Int) -> Unit) -> Unit, onRemove: () -> Unit,
) {
    var name by remember(field.id) { mutableStateOf(field.name) }
    var confirm by remember { mutableStateOf<Int?>(null) }
    val commitName = { if (name.isNotBlank() && name.trim() != field.name) onEdit { CollectionEdits.renameField(it, field.id, name) } }
    EditorScaffold(field.name, { commitName(); onBack() }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = Rhy.spacing.xl)) {
            item {
                RhyTextField(name, { name = it }, label = { Text("Name") }, singleLine = true,
                    supportingText = { Text("${field.type.label}. Renaming keeps every ${c.item}'s value.") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { commitName() }),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.sm).onFocusChanged { if (!it.isFocused) commitName() })
            }
            if (field.type == FieldType.RATING) item {
                SectionLabel("Out of")
                RhySegmented(
                    options = listOf(3, 5, 10), selected = field.max ?: 5,
                    onSelect = { n -> onEdit { CollectionEdits.updateField(it, field.copy(max = n)) } },
                    label = { "$it stars" },
                    modifier = Modifier.padding(horizontal = Rhy.spacing.gutter).fillMaxWidth(),
                )
            }
            if (field.type == FieldType.MONEY) item {
                var cur by remember(field.id) { mutableStateOf(field.currency) }
                RhyTextField(cur, { cur = it.take(3) }, label = { Text("Currency sign") }, singleLine = true,
                    modifier = Modifier.padding(horizontal = Rhy.spacing.gutter).width(160.dp).onFocusChanged { if (!it.isFocused && cur.isNotBlank() && cur != field.currency) onEdit { c2 -> CollectionEdits.updateField(c2, field.copy(currency = cur)) } })
            }
            item {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Switch) { onEdit { CollectionEdits.updateField(it, field.copy(hidden = !field.hidden)) } }.padding(horizontal = Rhy.spacing.gutter),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Hide on cards", style = MaterialTheme.typography.bodyLarge)
                        Text("Still in the note and in tables.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    RhySwitch(checked = field.hidden, onCheckedChange = null)
                }
            }
            if (field.type == FieldType.CHOICE || field.type == FieldType.CHOICES) {
                item { SectionLabel("Choices") }
                items(field.options, key = { "opt:" + it.name }) { o ->
                    val i = field.options.indexOf(o)
                    ChoiceRow(o, canUp = i > 0, canDown = i < field.options.size - 1,
                        onColor = { onEdit { c2 -> CollectionEdits.setOptions(c2, field.id, field.options.map { if (it.name == o.name) it.copy(color = (it.color + 1) % 12) else it }) } },
                        onRename = { new -> if (new.isNotBlank() && new.trim() != o.name && field.options.none { it.name.equals(new.trim(), true) && it.name != o.name }) onRenameChoice(o.name, new.trim()) },
                        onMove = { by -> onEdit { c2 -> CollectionEdits.setOptions(c2, field.id, field.options.toMutableList().apply { val j = (i + by).coerceIn(0, size - 1); add(j, removeAt(i)) }) } },
                        onRemove = { onEdit { c2 -> CollectionEdits.setOptions(c2, field.id, field.options.filter { it.name != o.name }) } },
                    )
                }
                item {
                    var adding by remember { mutableStateOf("") }
                    val add = {
                        val n = adding.trim()
                        if (n.isNotEmpty() && field.options.none { it.name.equals(n, true) }) onEdit { CollectionEdits.setOptions(it, field.id, field.options + ChoiceOption(n, field.options.size % 12)) }
                        adding = ""
                    }
                    Row(Modifier.padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                        RhyTextField(adding, { adding = it }, label = { Text("New choice") }, singleLine = true, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }))
                        IconButton(onClick = add, enabled = adding.isNotBlank()) { Icon(RhyIcons.Add, contentDescription = "Add choice") }
                    }
                    Text("Removing a choice keeps it on ${c.items} that have it; it just isn't offered.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Rhy.spacing.gutter))
                }
            }
            item {
                RhySecondaryButton(
                    onClick = { countValues(field) { confirm = it } },
                    modifier = Modifier.padding(Rhy.spacing.gutter).padding(top = Rhy.spacing.lg).heightIn(min = 48.dp),
) { Icon(RhyIcons.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.width(Rhy.spacing.xs)); Text("Remove field") }
            }
        }
    }
    confirm?.let { n ->
        RhyAlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Remove “${field.name}”?") },
            text = { Text(if (n == 0 || field.type == FieldType.CALC) "No ${c.item} has a value for it yet." else "Its value comes out of ${n} ${if (n == 1) c.item else c.items}. The notes stay; the rest of their text doesn't change.") },
            confirmButton = { RhyTextButton(onClick = { confirm = null; onRemove() }) { Text("Remove") } },
            dismissButton = { RhyTextButton(onClick = { confirm = null }) { Text("Keep it") } },
)
    }
}

@Composable
private fun ChoiceRow(o: ChoiceOption, canUp: Boolean, canDown: Boolean, onColor: () -> Unit, onRename: (String) -> Unit, onMove: (Int) -> Unit, onRemove: () -> Unit) {
    var text by remember(o.name) { mutableStateOf(o.name) }
    Row(Modifier.fillMaxWidth().padding(start = Rhy.spacing.sm, end = Rhy.spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        // The colour dot cycles through Libraries 2's twelve colours.
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Change colour of ${o.name}", onClick = onColor), contentAlignment = Alignment.Center) {
            ChoicePill("", o.color, Modifier.size(22.dp))
        }
        RhyTextField(text, { text = it }, singleLine = true, modifier = Modifier.weight(1f).onFocusChanged { if (!it.isFocused) onRename(text) }.semantics { contentDescription = "Choice ${o.name}" },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onRename(text) }))
        // Reorder and remove live in a menu, so the name gets the room on small phones.
        var menu by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { menu = true }) { Icon(RhyIcons.More, contentDescription = "Options for ${o.name}") }
            RhyDropdownMenu(menu, { menu = false }) {
                androidx.compose.material3.DropdownMenuItem(text = { Text("Move up") }, enabled = canUp, onClick = { menu = false; onMove(-1) })
                androidx.compose.material3.DropdownMenuItem(text = { Text("Move down") }, enabled = canDown, onClick = { menu = false; onMove(1) })
                androidx.compose.material3.DropdownMenuItem(text = { Text("Remove") }, onClick = { menu = false; onRemove() })
            }
        }
    }
}

// ---- Views ----

@Composable
fun ViewsPage(c: NoteCollection, onBack: () -> Unit, onOpen: (CollectionPage) -> Unit, onEdit: ((NoteCollection) -> NoteCollection) -> Unit) {
    var renaming by remember { mutableStateOf<CollectionView?>(null) }
    EditorScaffold("Views", onBack) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = Rhy.spacing.xl)) {
            item { Text("Each view shows the same ${c.items} a different way. The first is where the collection opens.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.sm)) }
            items(c.views, key = { it.id }) { v ->
                val i = c.views.indexOf(v)
                var drag by remember { mutableFloatStateOf(0f) }
                Row(Modifier.fillMaxWidth().zIndex(if (drag != 0f) 1f else 0f).graphicsLayer { translationY = drag; shadowElevation = if (drag != 0f) 8.dp.toPx() else 0f; shape = com.daffyderp.rhylotic.core.designsystem.RhyShapes.control }.padding(horizontal = Rhy.spacing.gutter, vertical = 4.dp).raisedSurface(Rhy.palette, com.daffyderp.rhylotic.core.designsystem.RhyShapes.control).clip(com.daffyderp.rhylotic.core.designsystem.RhyShapes.control).heightIn(min = 56.dp).clickable(onClickLabel = "Rename ${v.name}") { renaming = v }.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(v.name.ifBlank { v.type.label }, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(viewSummary(c, v), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DragGrip(v.name, i > 0, i < c.views.size - 1, onMove = { by -> onEdit { CollectionEdits.moveView(it, v.id, by) } }, onDrag = { drag = it })
                    IconButton(onClick = { onEdit { CollectionEdits.removeView(it, v.id) } }, enabled = c.views.size > 1) { Icon(RhyIcons.Delete, contentDescription = "Remove ${v.name}") }
                }
            }
            item {
                RhySecondaryButton(onClick = { onOpen(CollectionPage.NewView) }, modifier = Modifier.padding(Rhy.spacing.gutter).heightIn(min = 48.dp)) {
                    Icon(RhyIcons.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(Rhy.spacing.xs)); Text("Add a view")
                }
            }
        }
    }
    renaming?.let { v ->
        var name by remember(v.id) { mutableStateOf(v.name) }
        RhyAlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename view") },
            text = { RhyTextField(name, { name = it }, singleLine = true, label = { Text("Name") }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { RhyTextButton(enabled = name.isNotBlank(), onClick = { onEdit { CollectionEdits.renameView(it, v.id, name) }; renaming = null }) { Text("Rename") } },
            dismissButton = { RhyTextButton(onClick = { renaming = null }) { Text("Cancel") } },
)
    }
}

private fun viewSummary(c: NoteCollection, v: CollectionView): String = when (v.type) {
    ViewType.BOARD -> "Board by " + (v.board?.let { c.field(it)?.name } ?: "nothing yet")
    ViewType.CALENDAR -> "Calendar by " + (v.date?.let { c.field(it)?.name } ?: "nothing yet")
    else -> v.type.label
} + (if (v.filters.isNotEmpty()) " · ${v.filters.size} ${if (v.filters.size == 1) "filter" else "filters"}" else "")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewViewPage(c: NoteCollection, onBack: () -> Unit, onAdd: (ViewType, String, String?, String?) -> Unit) {
    val choiceFields = c.fields.filter { it.type == FieldType.CHOICE }
    val dateFields = c.fields.filter { it.type == FieldType.DATE || it.type == FieldType.DATERANGE }
    var type by remember { mutableStateOf(ViewType.TABLE) }
    var name by remember { mutableStateOf("") }
    var board by remember { mutableStateOf(choiceFields.firstOrNull()?.id) }
    var date by remember { mutableStateOf(dateFields.firstOrNull()?.id) }
    val possible = when (type) { ViewType.BOARD -> board != null; ViewType.CALENDAR -> date != null; else -> true }
    val shownName = name.ifBlank { when (type) { ViewType.BOARD -> "By " + (choiceFields.firstOrNull { it.id == board }?.name?.lowercase() ?: "status"); else -> type.label } }
    EditorScaffold("New view", onBack, action = { RhyTextButton(onClick = { onAdd(type, shownName, board, date) }, enabled = possible) { Text("Add") } }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(horizontal = Rhy.spacing.gutter)) {
            Text("Show ${c.items} as", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Rhy.spacing.sm, bottom = Rhy.spacing.xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm), verticalArrangement = Arrangement.spacedBy(Rhy.spacing.xs)) {
                for (t in ViewType.entries) RhyChip(selected = t == type, onClick = { type = t }, label = { Text(t.label) }, modifier = Modifier.heightIn(min = 48.dp))
            }
            if (type == ViewType.BOARD) FieldPicker("Columns from", choiceFields, board, "A board needs a Choice field for its columns. Add one under Fields first.") { board = it }
            if (type == ViewType.CALENDAR) FieldPicker("Days from", dateFields, date, "A calendar needs a Date field. Add one under Fields first.") { date = it }
            RhyTextField(name, { name = it }, label = { Text("Name") }, placeholder = { Text(shownName) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = Rhy.spacing.lg))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldPicker(label: String, fields: List<CollectionField>, selected: String?, none: String, onPick: (String) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Rhy.spacing.lg, bottom = Rhy.spacing.xs))
    if (fields.isEmpty()) Text(none, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    else FlowRow(horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
        for (f in fields) RhyChip(selected = f.id == selected, onClick = { onPick(f.id) }, label = { Text(f.name) }, modifier = Modifier.heightIn(min = 48.dp))
    }
}

// ---- Filters ----

@Composable
fun FiltersPage(c: NoteCollection, view: CollectionView, shown: Int, total: Int, onBack: () -> Unit, onOpen: (CollectionPage) -> Unit, onEdit: ((NoteCollection) -> NoteCollection) -> Unit, today: LocalDate = LocalDate.now()) {
    val update: (CollectionView) -> Unit = { v -> onEdit { CollectionEdits.updateView(it, v) } }
    EditorScaffold("Filter", onBack, action = {
        if (view.filters.isNotEmpty()) RhyTextButton(onClick = { update(view.copy(filters = emptyList())) }, contentColor = Rhy.palette.ink) { Text("Clear") }
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = Rhy.spacing.xl)) {
            item {
                Text(
                    (if (view.filters.isEmpty()) "Showing all $total ${c.items}" else "Showing $shown of $total ${c.items}") + " in “${view.name.ifBlank { view.type.label }}”.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.sm).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
                )
            }
            if (view.filters.size > 1) item {
                RhySegmented(
                    options = listOf(false, true), selected = view.matchAny,
                    onSelect = { any -> update(view.copy(matchAny = any)) },
                    label = { if (it) "Match any" else "Match all" },
                    modifier = Modifier.padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.xs).fillMaxWidth(),
                )
            }
            itemsIndexedCompat(view.filters) { i, fs ->
                Row(Modifier.fillMaxWidth().padding(horizontal = Rhy.spacing.gutter, vertical = 4.dp).raisedSurface(Rhy.palette, com.daffyderp.rhylotic.core.designsystem.RhyShapes.control).clip(com.daffyderp.rhylotic.core.designsystem.RhyShapes.control).heightIn(min = 56.dp).clickable(onClickLabel = "Edit filter") { onOpen(CollectionPage.Filter(i)) }.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(CollectionFilters.describe(c, fs, today), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { update(view.copy(filters = view.filters.filterIndexed { j, _ -> j != i })) }) { Icon(RhyIcons.Close, contentDescription = "Remove filter ${CollectionFilters.describe(c, fs, today)}") }
                }
            }
            item {
                RhySecondaryButton(onClick = { onOpen(CollectionPage.Filter(null)) }, modifier = Modifier.padding(Rhy.spacing.gutter).heightIn(min = 48.dp)) {
                    Icon(RhyIcons.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(Rhy.spacing.xs)); Text("Add a filter")
                }
            }
        }
    }
}

/** LazyListScope helper so the filter rows know their index. */
private fun <T> androidx.compose.foundation.lazy.LazyListScope.itemsIndexedCompat(list: List<T>, content: @Composable (Int, T) -> Unit) {
    for (i in list.indices) item(key = "filter:$i") { content(i, list[i]) }
}


/** One filter: field, operator, then a value in the form that suits the field. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterPage(c: NoteCollection, initial: FilterSpec?, onBack: () -> Unit, onSave: (FilterSpec) -> Unit) {
    val fields = listOf(CollectionFilters.TITLE) + c.fields
    var fieldId by remember { mutableStateOf(initial?.field ?: fields[1.coerceAtMost(fields.size - 1)].id) }
    val field = fields.firstOrNull { it.id == fieldId } ?: fields.first()
    val ops = CollectionFilters.ops(field)
    var opId by remember(fieldId) { mutableStateOf(initial?.takeIf { it.field == fieldId }?.op ?: ops.first().id) }
    val op = ops.firstOrNull { it.id == opId } ?: ops.first()
    var value by remember(fieldId) { mutableStateOf(initial?.takeIf { it.field == fieldId }?.value.orEmpty()) }
    val ready = !op.needsValue || value.isNotBlank()
    EditorScaffold(if (initial == null) "New filter" else "Edit filter", onBack, action = {
        RhyTextButton(enabled = ready, onClick = { onSave(FilterSpec(field.id, op.id, value.takeIf { op.needsValue }?.trim())) }) { Text("Done") }
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize().padding(horizontal = Rhy.spacing.gutter), contentPadding = PaddingValues(bottom = Rhy.spacing.xl)) {
            item {
                Text("Field", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Rhy.spacing.sm, bottom = Rhy.spacing.xs))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm), verticalArrangement = Arrangement.spacedBy(Rhy.spacing.xs)) {
                    for (f in fields) RhyChip(selected = f.id == field.id, onClick = { fieldId = f.id }, label = { Text(f.name) }, modifier = Modifier.heightIn(min = 48.dp))
                }
                Text("Condition", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Rhy.spacing.lg, bottom = Rhy.spacing.xs))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm), verticalArrangement = Arrangement.spacedBy(Rhy.spacing.xs)) {
                    for (o in ops) RhyChip(selected = o.id == op.id, onClick = { opId = o.id }, label = { Text(o.label) }, modifier = Modifier.heightIn(min = 48.dp))
                }
                if (op.needsValue) {
                    Text("Value", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Rhy.spacing.lg, bottom = Rhy.spacing.xs))
                    FilterValue(field, op.id, value) { value = it }
                }
                Text(
                    "Preview: " + CollectionFilters.describe(c, FilterSpec(field.id, op.id, value.ifBlank { "…" }.takeIf { op.needsValue })),
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = Rhy.spacing.lg).clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceContainer).padding(Rhy.spacing.sm),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterValue(f: CollectionField, op: String, value: String, onValue: (String) -> Unit) {
    when {
        f.type == FieldType.CHOICE || f.type == FieldType.CHOICES -> FlowRow(horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm), verticalArrangement = Arrangement.spacedBy(Rhy.spacing.xs)) {
            for (o in f.options) RhyChip(selected = o.name.equals(value, true), onClick = { onValue(o.name) }, label = { Text(o.name) }, modifier = Modifier.heightIn(min = 48.dp))
        }
        (f.type == FieldType.DATE || f.type == FieldType.DATERANGE) && op in setOf("past", "next") ->
            RhyTextField(value, { onValue(it.filter(Char::isDigit).take(4)) }, label = { Text("Days") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(160.dp))
        f.type == FieldType.DATE || f.type == FieldType.DATERANGE -> DateValue(value, onValue)
        f.type == FieldType.RATING -> FlowRow(horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
            for (n in 1..(f.max ?: 5)) RhyChip(selected = value == "$n", onClick = { onValue("$n") }, label = { Text("$n ★") }, modifier = Modifier.heightIn(min = 48.dp))
        }
        f.type.numeric -> RhyTextField(value, { onValue(it.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' }) }, label = { Text("Number") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.width(200.dp))
        else -> RhyTextField(value, onValue, label = { Text("Text") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateValue(value: String, onValue: (String) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val shown = FieldValues.parseDate(value)?.let { FieldValues.formatDate(it, LocalDate.of(0, 1, 1)) }
    RhySecondaryButton(onClick = { picking = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text(shown ?: "Choose a date") }
    if (picking) {
        val state = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = FieldValues.parseDate(value)?.atStartOfDay(java.time.ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        )
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = { RhyTextButton(onClick = { state.selectedDateMillis?.let { onValue(java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()) }; picking = false }) { Text("OK") } },
            dismissButton = { RhyTextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { androidx.compose.material3.DatePicker(state) }
    }
}
