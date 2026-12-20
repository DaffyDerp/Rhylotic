@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.RhySlider
import com.daffyderp.rhylotic.core.designsystem.RhyAlertDialog
import com.daffyderp.rhylotic.core.designsystem.RhyCheckbox
import com.daffyderp.rhylotic.core.designsystem.RhyRadio
import com.daffyderp.rhylotic.core.designsystem.RhySwitch
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.size
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.model.CollectionField
import com.daffyderp.rhylotic.core.model.FieldType
import com.daffyderp.rhylotic.core.model.FieldValues
import com.daffyderp.rhylotic.core.model.NoteCollection
import com.daffyderp.rhylotic.core.model.PropValue
import com.daffyderp.rhylotic.core.model.Props
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * A collection item's fields, above its text. Every change is written into the note's
 * front matter, so it goes through the editor's normal undo and save.
 */
@Composable
fun PropertiesPanel(
    collection: NoteCollection,
    body: String,
    onBody: (String) -> Unit,
    onPickPicture: (CollectionField) -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
) {
    val props = remember(body) { Props.read(body) }
    var open by rememberSaveable { mutableStateOf(true) }
    var editing by remember { mutableStateOf<CollectionField?>(null) }
    val fields = collection.fields.filter { !it.hidden }
    fun set(f: CollectionField, v: PropValue?) = onBody(Props.write(body, f.key, v))
    // A catalogue card: small-caps labels, values in Literata, on a sheet of paper.
    val pal = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
    Box(modifier.fillMaxWidth().raisedSurface(pal, com.daffyderp.rhylotic.core.designsystem.RhyShapes.card).clip(com.daffyderp.rhylotic.core.designsystem.RhyShapes.card)) {
        Column(Modifier.padding(vertical = 6.dp)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = if (open) "Hide details" else "Show details") { open = !open }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(collection.item.uppercase() + " DETAILS", style = com.daffyderp.rhylotic.core.designsystem.Rhy.type.overline, color = pal.inkSoft, modifier = Modifier.weight(1f))
                Icon(if (open) RhyIcons.ChevronUp else RhyIcons.ChevronDown, contentDescription = null, tint = pal.inkFaint, modifier = Modifier.size(18.dp))
            }
            if (open) for (f in fields) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clickable(enabled = f.type != FieldType.CALC && f.type != FieldType.YESNO, onClickLabel = "Edit ${f.name}") {
                            if (f.type == FieldType.PICTURE) onPickPicture(f) else editing = f
                        }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(f.name, style = com.daffyderp.rhylotic.core.designsystem.Rhy.type.meta, color = pal.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(112.dp))
                    when (f.type) {
                        FieldType.YESNO -> {
                            val on = FieldValues.yes(props, f)
                            Row(Modifier.weight(1f)) {}
                            RhySwitch(checked = on, onCheckedChange = { set(f, if (it) PropValue.One("true") else null) }, modifier = Modifier.semantics { contentDescription = f.name })
                        }
                        FieldType.CHOICE, FieldType.CHOICES -> androidx.compose.foundation.layout.FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val vs = FieldValues.choices(props, f)
                            if (vs.isEmpty()) Placeholder() else vs.take(3).forEach { v -> ChoicePill(v, f.options.firstOrNull { it.name.equals(v, true) }?.color ?: 0) }
                        }
                        else -> {
                            val shown = FieldValues.display(props, f, collection, today)
                            if (shown.isEmpty()) Row(Modifier.weight(1f)) { Placeholder(if (f.type == FieldType.CALC) "—" else "Empty") }
                            else Text(shown, style = MaterialTheme.typography.bodyLarge.copy(color = pal.ink), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
    editing?.let { f -> FieldEditor(f, props[f.key], onSave = { v -> set(f, v); editing = null }, onDismiss = { editing = null }) }
}

@Composable
private fun Placeholder(text: String = "Empty") {
    Text(text, style = com.daffyderp.rhylotic.core.designsystem.Rhy.type.caption, color = com.daffyderp.rhylotic.core.designsystem.Rhy.palette.inkFaint) // faint-ok: placeholder of a labelled field (its name stands beside it)
}

/** Edits one field in the way its type asks for. Save with null clears the field. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FieldEditor(f: CollectionField, current: PropValue?, onSave: (PropValue?) -> Unit, onDismiss: () -> Unit) {
    val first = current?.strings?.firstOrNull().orEmpty()
    when (f.type) {
        FieldType.DATE -> {
            val st = rememberDatePickerState(initialSelectedDateMillis = FieldValues.parseDate(first)?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli())
            DatePickerDialog(
                onDismissRequest = onDismiss,
                confirmButton = { RhyTextButton(onClick = { onSave(st.selectedDateMillis?.let { PropValue.One(iso(it)) }) }) { Text("Set") } },
                dismissButton = { Row { RhyTextButton(onClick = { onSave(null) }) { Text("Clear") }; RhyTextButton(onClick = onDismiss) { Text("Cancel") } } },
            ) { DatePicker(st, title = { Text(f.name, Modifier.padding(start = 24.dp, top = 16.dp)) }) }
        }
        FieldType.DATERANGE -> {
            val now = current?.strings.orEmpty().mapNotNull(FieldValues::parseDate)
            val st = rememberDateRangePickerState(
                initialSelectedStartDateMillis = now.getOrNull(0)?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
                initialSelectedEndDateMillis = now.getOrNull(1)?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            )
            DatePickerDialog(
                onDismissRequest = onDismiss,
                confirmButton = {
                    RhyTextButton(onClick = {
                        val a = st.selectedStartDateMillis
                        onSave(a?.let { PropValue.Many(listOf(iso(it), iso(st.selectedEndDateMillis ?: it))) })
                    }) { Text("Set") }
                },
                dismissButton = { Row { RhyTextButton(onClick = { onSave(null) }) { Text("Clear") }; RhyTextButton(onClick = onDismiss) { Text("Cancel") } } },
            ) { DateRangePicker(st, Modifier.heightIn(max = 520.dp), title = { Text(f.name, Modifier.padding(start = 24.dp, top = 16.dp)) }) }
        }
        else -> {
            var text by rememberSaveable { mutableStateOf(first) }
            var number by remember { mutableFloatStateOf(first.toFloatOrNull() ?: 0f) }
            val picked = remember { mutableStateListOf<String>().apply { addAll(current?.strings.orEmpty().flatMap { it.split(Regex("""\s*[,;]\s*""")) }.filter { it.isNotBlank() }) } }
            val result: () -> PropValue? = {
                when (f.type) {
                    FieldType.RATING, FieldType.PROGRESS -> if (number <= 0f) null else PropValue.One(FieldValues.formatNumber(number.toDouble(), 1).replace(",", ""))
                    FieldType.CHOICE -> picked.firstOrNull()?.let { PropValue.One(it) }
                    FieldType.CHOICES -> if (picked.isEmpty()) null else PropValue.Many(picked.toList())
                    else -> text.trim().takeIf { it.isNotEmpty() }?.let { PropValue.One(it) }
                }
            }
            RhyAlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(f.name) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(Rhy.spacing.xs)) {
                        when (f.type) {
                            FieldType.RATING -> {
                                val max = f.max ?: 5
                                Row {
                                    for (i in 1..max) IconButton(onClick = { number = if (number == i.toFloat()) 0f else i.toFloat() }, modifier = Modifier.semantics { stateDescription = if (number >= i) "On" else "Off" }) {
                                        Icon(if (number >= i) RhyIcons.StarFilled else RhyIcons.Star, contentDescription = "$i of $max", tint = MaterialTheme.colorScheme.tertiary)
                                    }
                                }
                            }
                            FieldType.PROGRESS -> {
                                val max = (f.max ?: 100).toFloat()
                                Text("${Math.round(number / max * 100)}%", style = MaterialTheme.typography.headlineSmall)
                                RhySlider(number.coerceIn(0f, max), { number = Math.round(it).toFloat() }, valueRange = 0f..max, modifier = Modifier.semantics { contentDescription = f.name })
                            }
                            FieldType.CHOICE -> for (o in f.options) Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.RadioButton) { picked.clear(); picked += o.name },
                                verticalAlignment = Alignment.CenterVertically,
                            ) { RhyRadio(selected = picked.firstOrNull() == o.name, onClick = null); ChoicePill(o.name, o.color, Modifier.padding(start = 8.dp)) }
                            FieldType.CHOICES -> for (o in f.options) Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Checkbox) { if (o.name in picked) picked.remove(o.name) else picked += o.name },
                                verticalAlignment = Alignment.CenterVertically,
                            ) { RhyCheckbox(checked = o.name in picked, onCheckedChange = null); ChoicePill(o.name, o.color, Modifier.padding(start = 8.dp)) }
                            else -> RhyTextField(
                                text, { text = it }, singleLine = f.type != FieldType.TEXT, label = { Text(f.name) },
                                prefix = if (f.type == FieldType.MONEY) ({ Text(f.currency) }) else null,
                                suffix = if (f.type == FieldType.PERCENT) ({ Text("%") }) else null,
                                keyboardOptions = KeyboardOptions(keyboardType = when (f.type) {
                                    FieldType.NUMBER, FieldType.MONEY, FieldType.PERCENT -> KeyboardType.Decimal
                                    FieldType.URL -> KeyboardType.Uri
                                    else -> KeyboardType.Text
                                }),
                                supportingText = if (f.type == FieldType.NOTE) ({ Text("A note's title; it becomes a link") }) else null,
                                modifier = Modifier.fillMaxWidth(),
)
                        }
                    }
                },
                confirmButton = { RhyTextButton(onClick = { onSave(result()?.let { if (f.type == FieldType.NOTE && it is PropValue.One && !it.value.startsWith("[[")) PropValue.One("[[${it.value}]]") else it }) }) { Text("Save") } },
                dismissButton = { Row { RhyTextButton(onClick = { onSave(null) }) { Text("Clear") }; RhyTextButton(onClick = onDismiss) { Text("Cancel") } } },
)
        }
    }
}

private fun iso(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
