package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.model.NoteReminder
import com.daffyderp.rhylotic.core.model.NoteReminders
import com.daffyderp.rhylotic.core.model.ReminderRepeat
import com.daffyderp.rhylotic.core.model.TemplateEngine
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Notes' reminders by note id, for the list's cards (provided by the notes list). */
val LocalNoteReminders = compositionLocalOf<Map<String, NoteReminder>> { emptyMap() }

/** Provides [LocalNoteReminders] from the database for [content] (the notes list). */
@Composable
fun NoteRemindersProvider(content: @Composable () -> Unit) {
    val data = dataContainer()
    val all by remember(data) { data.notes.noteReminders }.collectAsState(initial = emptyMap())
    val byId = remember(all) { all.mapValues { it.value.second } }
    CompositionLocalProvider(LocalNoteReminders provides byId, content = content)
}

/** On a note card, beside the date: a small bell and when ("Tomorrow 9:00 AM"); passed ones in danger. */
@Composable
fun NoteReminderMeta(noteId: String) {
    val r = LocalNoteReminders.current[noteId] ?: return
    val pal = Rhy.palette
    val passed = !r.at.isAfter(LocalDateTime.now())
    val color = if (passed) pal.danger else pal.inkSoft
    val label = NoteReminders.label(r, LocalDate.now())
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.testTag("card-reminder-$noteId").semantics(mergeDescendants = true) { contentDescription = (if (passed) "Reminder passed: " else "Reminder: ") + label },
    ) {
        Icon(RhyIcons.Bell, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        // Wraps (at large text on a narrow card) rather than being cut off.
        Text(label, style = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, lnum, tnum"), color = color, maxLines = 2, modifier = Modifier.padding(start = 4.dp))
    }
}

/**
 * Under the note's title (beside the word goal): the bell, when, and how it repeats, in small caps;
 * a reminder whose time has passed reads in danger. Tap to change it.
 */
@Composable
fun ReminderLine(r: NoteReminder, onEdit: () -> Unit, now: LocalDateTime = LocalDateTime.now()) {
    val pal = Rhy.palette
    val passed = !r.at.isAfter(now)
    val color = if (passed) pal.danger else pal.inkSoft
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RhyShapes.small).clickable(onClickLabel = "Change reminder", onClick = onEdit)
            .padding(bottom = 2.dp).testTag("editor-reminder"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The bell beside the first line, however many lines the words take at large text.
        val firstLine = with(androidx.compose.ui.platform.LocalDensity.current) { Rhy.type.meta.lineHeight.toDp() }
        Row(verticalAlignment = Alignment.Top) {
            Icon(RhyIcons.Bell, contentDescription = null, tint = color, modifier = Modifier.padding(top = ((firstLine - 18.dp) / 2).coerceAtLeast(0.dp)).size(18.dp))
            DotLine(
                listOf(if (passed) "Reminder passed" else "Reminder", NoteReminders.label(r, now.toLocalDate()), r.repeat.every),
                style = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, lnum, tnum"), color = color, modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/**
 * "Remind me…": a slip under the bar, in the window (never a dialog over the writing view), as the
 * word goal is set. REMIND ME in small caps; one-tap times; the week strip to choose the day; the time
 * as typed ("9:30", "6 pm") with a quarter-hour back and on; how it repeats; what it will say; then
 * Remove reminder (when there is one) and Cancel in ink, Set reminder in the accent.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderSlip(current: NoteReminder?, onCancel: () -> Unit, onSet: (NoteReminder?) -> Unit, now: LocalDateTime = LocalDateTime.now()) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    val start = current?.at ?: NoteReminders.suggestions(now).first().second
    var day by rememberSaveable { mutableLongStateOf(start.toLocalDate().toEpochDay()) }
    var timeText by rememberSaveable { mutableStateOf(timeLabel(start.toLocalTime())) }
    var repeat by rememberSaveable { mutableStateOf(current?.repeat ?: ReminderRepeat.NONE) }
    val time = NoteReminders.parseTime(timeText)
    val at = time?.let { LocalDate.ofEpochDay(day).atTime(it) }
    val ok = at != null && at.isAfter(now)
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.72f).dp
    Column(
        Modifier.readingColumn().padding(horizontal = s.md, vertical = s.xs)
            .raisedSurface(pal, RhyShapes.control).clip(RhyShapes.control)
            .heightIn(max = maxH).verticalScroll(rememberScrollState())
            .padding(start = s.md, end = s.xs, top = s.sm)
            .testTag("reminder-slip"),
        verticalArrangement = Arrangement.spacedBy(s.xs),
    ) {
        Text("Remind me", style = Rhy.type.meta, color = pal.inkSoft)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), modifier = Modifier.padding(end = s.sm)) {
            NoteReminders.suggestions(now).forEach { (label, t) ->
                RhyChip(selected = at == t, onClick = { day = t.toLocalDate().toEpochDay(); timeText = timeLabel(t.toLocalTime()) }, label = { Text(label, maxLines = 1) })
            }
        }
        DailyStrip(today = now.toLocalDate(), selected = LocalDate.ofEpochDay(day), withNotes = emptySet(), onDay = { d -> if (!d.isBefore(now.toLocalDate())) day = d.toEpochDay() }, modifier = Modifier.padding(end = s.sm))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = s.sm)) {
            IconButton(onClick = { (time ?: LocalTime.of(9, 0)).minusMinutes(15).let { timeText = timeLabel(it) } }, modifier = Modifier.semantics { contentDescription = "A quarter of an hour earlier" }) {
                Icon(RhyIcons.ChevronLeft, contentDescription = null)
            }
            RhyTextField(
                value = timeText, onValueChange = { timeText = it.take(12) },
                label = { Text("Time") }, singleLine = true,
                isError = time == null,
                supportingText = if (time == null) ({ Text("A time such as 9:30 or 6 pm") }) else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (ok) onSet(NoteReminder(at!!, repeat)) }),
                modifier = Modifier.weight(1f).widthIn(min = 120.dp).testTag("reminder-time"),
            )
            IconButton(onClick = { (time ?: LocalTime.of(9, 0)).plusMinutes(15).let { timeText = timeLabel(it) } }, modifier = Modifier.semantics { contentDescription = "A quarter of an hour later" }) {
                Icon(RhyIcons.ChevronRight, contentDescription = null)
            }
        }
        Text("Repeat", style = Rhy.type.meta, color = pal.inkSoft, modifier = Modifier.padding(top = s.xs))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), modifier = Modifier.padding(end = s.sm)) {
            ReminderRepeat.entries.forEach { r -> RhyChip(selected = repeat == r, onClick = { repeat = r }, label = { Text(r.label, maxLines = 1) }) }
        }
        // What it will be, in words; or why it can't be.
        Text(
            when {
                at == null -> "Choose a time."
                !ok -> "That time has passed. Choose a later one."
                else -> NoteReminders.fullLabel(NoteReminder(at, repeat), now.toLocalDate())
            },
            style = Rhy.type.caption, color = if (at != null && !ok) pal.danger else pal.ink,
            modifier = Modifier.padding(top = s.xs).testTag("reminder-summary"),
        )
        FlowRow(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.End) {
            if (current != null) RhyTextButton(onClick = { onSet(null) }, contentColor = pal.ink) { Text("Remove reminder", maxLines = 1, softWrap = false) }
            RhyTextButton(onClick = onCancel, contentColor = pal.ink) { Text("Cancel", maxLines = 1, softWrap = false) }
            RhyTextButton(onClick = { onSet(NoteReminder(at!!, repeat)) }, enabled = ok, modifier = Modifier.testTag("reminder-set")) { Text("Set reminder", maxLines = 1, softWrap = false) }
        }
    }
}

/** Asks for permission to show notifications (Android 13 on) when it isn't given yet; returns the asking function. */
@Composable
fun rememberAskToNotify(): () -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    return {
        if (android.os.Build.VERSION.SDK_INT >= 33 && !com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler.canNotify(context)) {
            runCatching { ask.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
}

private fun timeLabel(t: LocalTime) = TemplateEngine.formatTime(LocalDateTime.of(2000, 1, 1, t.hour, t.minute))
