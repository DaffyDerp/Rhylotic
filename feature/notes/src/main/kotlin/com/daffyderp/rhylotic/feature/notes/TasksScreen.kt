package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.LoadingState
import com.daffyderp.rhylotic.core.designsystem.MessageState
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.rhyFilterChipColors
import com.daffyderp.rhylotic.core.model.Repeat
import com.daffyderp.rhylotic.core.model.Reminder
import com.daffyderp.rhylotic.core.model.Reminders
import com.daffyderp.rhylotic.core.model.TaskBucket
import com.daffyderp.rhylotic.core.model.TaskItem
import com.daffyderp.rhylotic.core.model.TaskLine
import com.daffyderp.rhylotic.core.model.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

sealed interface TasksUi {
    data object Loading : TasksUi
    data class Ready(val tasks: List<TaskItem>) : TasksUi
}

class TasksActions(
    val onBack: () -> Unit = {},
    val onToggle: (TaskItem) -> Unit = {},
    val onAdd: (String, TaskLine.When?) -> Unit = { _, _ -> },
    val onReschedule: (TaskItem, TaskLine.When?) -> Unit = { _, _ -> },
    val onUpdate: (TaskItem, Map<String, String?>, String?) -> Unit = { _, _, _ -> },
    val onMoveOverdue: () -> Unit = {},
    val onOpenNote: (String) -> Unit = {},
    /** A reminder was just turned on: ask for notification permission if it's needed. */
    val onWantsNotifications: () -> Unit = {},
)

@Composable
fun TasksScreen(onBack: () -> Unit, onOpenNote: (String) -> Unit) {
    val data = dataContainer()
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    val ui by produceState<TasksUi>(TasksUi.Loading) { data.tasks.tasks.collect { value = TasksUi.Ready(it) } }
    val context = androidx.compose.ui.platform.LocalContext.current
    val askNotify = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    TasksContent(
        ui,
        TasksActions(
            onBack = onBack,
            onToggle = { t -> scope.launch { data.tasks.toggle(t) } },
            onAdd = { text, due -> scope.launch { data.tasks.add(text, due) } },
            onReschedule = { t, due -> scope.launch { data.tasks.reschedule(t, due) } },
            onUpdate = { t, ch, text -> scope.launch { data.tasks.update(t, ch, text) } },
            onMoveOverdue = { scope.launch { data.tasks.moveOverdueToToday() } },
            onOpenNote = onOpenNote,
            onWantsNotifications = {
                if (android.os.Build.VERSION.SDK_INT >= 33 && !com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler.canNotify(context)) {
                    askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
            },
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksContent(
    ui: TasksUi,
    actions: TasksActions = TasksActions(),
    today: LocalDate = LocalDate.now(),
    initialCalendar: Boolean = false,
    initialOpen: String? = null,
    /** The time of day, for tasks due at a time today. */
    now: java.time.LocalTime = java.time.LocalTime.now(),
) = androidx.compose.runtime.CompositionLocalProvider(LocalNow provides now) { TasksBody(ui, actions, today, initialCalendar, initialOpen) }

private val LocalNow = androidx.compose.runtime.staticCompositionLocalOf { java.time.LocalTime.MIN }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TasksBody(ui: TasksUi, actions: TasksActions, today: LocalDate, initialCalendar: Boolean, initialOpen: String?) {
    var calendar by rememberSaveable { mutableStateOf(initialCalendar) }
    var openKey by rememberSaveable { mutableStateOf(initialOpen) }
    val tasks = (ui as? TasksUi.Ready)?.tasks.orEmpty()
    val overdue = tasks.count { it.bucket(today, LocalNow.current) == TaskBucket.OVERDUE }
    Scaffold(
        topBar = {
            TopAppBar(
                expandedHeight = com.daffyderp.rhylotic.core.designsystem.rhyBarHeight(),
                title = { Text("Tasks") },
                navigationIcon = { IconButton(onClick = actions.onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Row(Modifier.padding(horizontal = Rhy.spacing.gutter), horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
                FilterChip(!calendar, { calendar = false }, label = { Text("List") }, colors = rhyFilterChipColors(), modifier = Modifier.heightIn(min = 48.dp))
                FilterChip(calendar, { calendar = true }, label = { Text("Calendar") }, colors = rhyFilterChipColors(), modifier = Modifier.heightIn(min = 48.dp))
            }
            when {
                ui is TasksUi.Loading -> LoadingState()
                calendar -> TaskCalendar(tasks, today, actions) { openKey = it.key }
                else -> {
                    QuickAdd(today, actions.onAdd)
                    if (overdue > 0) PlanMyDay(overdue, actions.onMoveOverdue)
                    if (tasks.none { it.bucket(today, LocalNow.current) != null }) {
                        MessageState(
                            Icons.Outlined.TaskAlt, "Nothing to do",
                            "Add one above, or write one in any note as a checklist line with a date, like “- [ ] Buy seeds [due:: 2026-12-20]”. Tasks stay in their notes, so they're searched and backed up with them.",
                        )
                    } else TaskList(tasks, today, actions) { openKey = it.key }
                }
            }
        }
    }
    tasks.firstOrNull { it.key == openKey }?.let { t ->
        ModalBottomSheet(onDismissRequest = { openKey = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            TaskSheetContent(t, today, actions, onDone = { openKey = null })
        }
    }
}

@Composable
private fun QuickAdd(today: LocalDate, onAdd: (String, TaskLine.When?) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var due by rememberSaveable { mutableStateOf(0) } // 0 today, 1 tomorrow, -1 no date
    val submit = {
        if (text.isNotBlank()) {
            onAdd(text, if (due < 0) null else TaskLine.When(today.plusDays(due.toLong()), null))
            text = ""
        }
    }
    Column(Modifier.padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.sm)) {
        OutlinedTextField(
            text, { text = it }, singleLine = true, placeholder = { Text("Add a task") }, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            trailingIcon = { IconButton(onClick = submit, enabled = text.isNotBlank()) { Icon(Icons.Outlined.Add, contentDescription = "Add task") } },
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
            for ((v, label) in listOf(0 to "Today", 1 to "Tomorrow", -1 to "No date")) {
                FilterChip(due == v, { due = v }, label = { Text(label) }, colors = rhyFilterChipColors(), modifier = Modifier.heightIn(min = 48.dp))
            }
        }
    }
}

@Composable
private fun PlanMyDay(overdue: Int, onMove: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f), shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth().padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.xs)) {
        val label = if (overdue == 1) "1 task is overdue" else "$overdue tasks are overdue"
        // At very large text the message and the button stack rather than squeeze each other.
        if (com.daffyderp.rhylotic.core.designsystem.largeText()) Column(Modifier.padding(start = Rhy.spacing.lg, end = Rhy.spacing.sm, top = Rhy.spacing.sm, bottom = 4.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
            TextButton(onClick = onMove, modifier = Modifier.heightIn(min = 48.dp)) { Text("Move to today") }
        } else Row(Modifier.padding(start = Rhy.spacing.lg, end = Rhy.spacing.sm, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.weight(1f))
            TextButton(onClick = onMove, modifier = Modifier.heightIn(min = 48.dp)) { Text("Move to today") }
        }
    }
}

@Composable
private fun TaskList(tasks: List<TaskItem>, today: LocalDate, actions: TasksActions, onOpen: (TaskItem) -> Unit) {
    val now = LocalNow.current
    val grouped = remember(tasks, today, now) {
        tasks.mapNotNull { t -> t.bucket(today, now)?.let { it to t } }.groupBy({ it.first }, { it.second })
            .mapValues { (b, list) ->
                if (b == TaskBucket.DONE) list.sortedByDescending { it.doneAt }
                else list.sortedWith(compareBy<TaskItem>({ it.due?.date ?: it.start?.date ?: LocalDate.MAX }, { it.due?.time }, { priorityRank(it.priority) }, { it.text.lowercase() }))
            }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        for (b in TaskBucket.entries) {
            val list = grouped[b] ?: continue
            item(key = "h-$b") {
                Text(
                    "${b.label}  ${list.size}", style = MaterialTheme.typography.labelLarge,
                    color = if (b == TaskBucket.OVERDUE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(start = Rhy.spacing.gutter, top = Rhy.spacing.lg, bottom = Rhy.spacing.xs).semantics { heading() },
                )
            }
            // Ticked tasks glide down to Done rather than vanishing.
            items(list, key = { it.key }) { t -> TaskRow(t, today, actions.onToggle, onOpen, Modifier.animateItem()) }
        }
    }
}

private fun priorityRank(p: String?) = when (p) { "high" -> 0; "medium" -> 1; "low" -> 2; else -> 3 }

@Composable
private fun TaskRow(t: TaskItem, today: LocalDate, onToggle: (TaskItem) -> Unit, onOpen: (TaskItem) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val overdue = t.bucket(today, LocalNow.current) == TaskBucket.OVERDUE
    Column(modifier) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClickLabel = "Edit task") { onOpen(t) }.padding(start = 8.dp, end = Rhy.spacing.gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(t.done, { onToggle(t) }, modifier = Modifier.semantics { contentDescription = spokenText(t.text) })
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(
                t.text.ifBlank { "Untitled task" }, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (t.done) colors.onSurfaceVariant else colors.onSurface, textDecoration = if (t.done) TextDecoration.LineThrough else null,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                t.due?.let { Text(Tasks.dueLabel(it, today), style = MaterialTheme.typography.labelMedium, color = if (overdue) colors.error else colors.primary, fontWeight = FontWeight.Medium) }
                t.repeat?.let { r -> Icon(Icons.Outlined.Repeat, contentDescription = "Repeats ${r.describe()}", tint = colors.onSurfaceVariant, modifier = Modifier.size(14.dp)) }
                if (t.subTotal > 0) Text("${t.subDone}/${t.subTotal}", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Text(t.noteTitle.ifBlank { "Untitled" }, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            }
        }
        t.priority?.let { p ->
            Icon(Icons.Outlined.Flag, contentDescription = "$p priority", tint = priorityColor(p), modifier = Modifier.size(18.dp))
        }
    }
    HorizontalDivider(Modifier.padding(start = 56.dp), color = colors.outlineVariant.copy(alpha = 0.5f))
    }
}

@Composable
private fun priorityColor(p: String): Color = when (p) {
    "high" -> MaterialTheme.colorScheme.error
    "medium" -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.outline
}

/** Everything about one task: words, date, repeat, priority, and the note it lives in. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskSheetContent(t: TaskItem, today: LocalDate, actions: TasksActions, onDone: () -> Unit) {
    val s = Rhy.spacing
    var text by rememberSaveable(t.key) { mutableStateOf(t.text) }
    var repeatText by rememberSaveable(t.key) { mutableStateOf(t.repeatRaw) }
    var picking by remember { mutableStateOf(false) }
    var pickingTime by remember { mutableStateOf(false) }
    val parsedRepeat = Repeat.parse(repeatText)
    Column(Modifier.padding(horizontal = s.gutter).padding(bottom = s.xl), verticalArrangement = Arrangement.spacedBy(s.md)) {
        OutlinedTextField(text, { text = it }, label = { Text("Task") }, modifier = Modifier.fillMaxWidth())
        Label("Due")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(s.sm)) {
            for ((label, d) in listOf("Today" to today, "Tomorrow" to today.plusDays(1), "Next week" to today.plusDays(7))) {
                FilterChip(t.due?.date == d, { actions.onReschedule(t, TaskLine.When(d, t.due?.time)) }, label = { Text(label) }, colors = rhyFilterChipColors(), modifier = Modifier.heightIn(min = 48.dp))
            }
            // When the date isn't one of the chips, this chip shows it; otherwise it offers another.
            val other = t.due?.date?.takeIf { it != today && it != today.plusDays(1) && it != today.plusDays(7) }
            FilterChip(other != null, { picking = true }, label = { Text(other?.let { Tasks.dueLabel(TaskLine.When(it, null), today) + "…" } ?: "Other date…") }, colors = rhyFilterChipColors(), modifier = Modifier.heightIn(min = 48.dp))
            if (t.due != null) FilterChip(false, { actions.onReschedule(t, null) }, label = { Text("No date") }, modifier = Modifier.heightIn(min = 48.dp))
        }
        val due = t.due
        if (due != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                FilterChip(due.time != null, { pickingTime = true }, label = { Text(due.time?.let { "At " + Tasks.dueLabel(TaskLine.When(today, it), today).removePrefix("Today ") } ?: "Add a time…") }, colors = rhyFilterChipColors(), modifier = Modifier.heightIn(min = 48.dp))
                if (due.time != null) FilterChip(false, { actions.onReschedule(t, TaskLine.When(due.date, null)) }, label = { Text("All day") }, modifier = Modifier.heightIn(min = 48.dp))
            }
            Label("Remind me")
            val current = Reminders.parse(t.remind)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                FilterChip(current.isEmpty(), { actions.onUpdate(t, mapOf("remind" to null), null) }, label = { Text("No reminder") }, colors = rhyFilterChipColors(), modifier = Modifier.heightIn(min = 48.dp))
                for (r in listOf(Reminder.AtDue, Reminder.Before(60), Reminder.Before(1440))) {
                    val on = r in current
                    FilterChip(on, {
                        val next = if (on) current - r else current + r
                        if (!on) actions.onWantsNotifications()
                        actions.onUpdate(t, mapOf("remind" to Reminders.text(next).ifEmpty { null }), null)
                    }, label = { Text(r.label) }, colors = rhyFilterChipColors(), modifier = Modifier.heightIn(min = 48.dp))
                }
            }
            if (current.isNotEmpty() && due.time == null) Text(
                "This task has no time, so reminders count from 9:00 AM on its day.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Label("Repeat")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(s.sm)) {
            for (preset in listOf("", "every day", "every weekday", "every week", "every month")) {
                FilterChip(
                    (parsedRepeat?.describe() ?: "") == (Repeat.parse(preset)?.describe() ?: ""), { repeatText = preset },
                    label = { Text(if (preset.isEmpty()) "Never" else preset.removePrefix("every ").replaceFirstChar { it.uppercase() }) },
                    colors = rhyFilterChipColors(), modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        OutlinedTextField(
            repeatText, { repeatText = it }, singleLine = true, label = { Text("Or write it out") },
            placeholder = { Text("every 2 weeks on Monday") },
            isError = repeatText.isNotBlank() && parsedRepeat == null,
            supportingText = {
                Text(
                    when {
                        repeatText.isBlank() -> "Like “every month on the last Friday” or “3 days after done”."
                        parsedRepeat == null -> "Not a repeat I understand yet."
                        else -> "Repeats ${parsedRepeat.describe()}." + (t.due?.let { " When this one's done, the next is due ${Tasks.dueLabel(TaskLine.When(parsedRepeat.next(it.date, today), null), today)}." } ?: "")
                    },
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Label("Priority")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(s.sm)) {
            for (p in listOf(null, "low", "medium", "high")) {
                FilterChip(t.priority == p, { actions.onUpdate(t, mapOf("priority" to p), null) }, label = { Text(p?.replaceFirstChar { it.uppercase() } ?: "None") }, colors = rhyFilterChipColors(), modifier = Modifier.heightIn(min = 48.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { onDone(); actions.onOpenNote(t.noteId) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Open “${t.noteTitle.ifBlank { "Untitled" }}”", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = {
                    val repeatValue = if (repeatText.isBlank()) null else parsedRepeat?.describe() ?: t.repeatRaw.ifBlank { null }
                    actions.onUpdate(t, mapOf("repeat" to repeatValue), text.takeIf { it.trim() != t.text && it.isNotBlank() })
                    onDone()
                },
                enabled = repeatText.isBlank() || parsedRepeat != null,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Done") }
        }
    }
    val dueNow = t.due
    if (pickingTime && dueNow != null) {
        val st = androidx.compose.material3.rememberTimePickerState(dueNow.time?.hour ?: 9, dueNow.time?.minute ?: 0)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pickingTime = false },
            confirmButton = { TextButton(onClick = { actions.onReschedule(t, TaskLine.When(dueNow.date, java.time.LocalTime.of(st.hour, st.minute))); pickingTime = false }) { Text("Set") } },
            dismissButton = { TextButton(onClick = { pickingTime = false }) { Text("Cancel") } },
            text = { androidx.compose.material3.TimePicker(st) },
        )
    }
    if (picking) {
        val st = rememberDatePickerState(initialSelectedDateMillis = (t.due?.date ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { actions.onReschedule(t, TaskLine.When(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate(), t.due?.time)) }
                    picking = false
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(st) }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.semantics { heading() })
}

@Composable
private fun TaskCalendar(tasks: List<TaskItem>, today: LocalDate, actions: TasksActions, onOpen: (TaskItem) -> Unit) {
    var monthKey by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var selected by rememberSaveable { mutableStateOf(today.toString()) }
    val month = YearMonth.parse(monthKey)
    val day = LocalDate.parse(selected)
    val byDay = remember(tasks) { tasks.filter { !it.done && it.due != null }.groupBy { it.due!!.date } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item(key = "month") {
            Row(Modifier.fillMaxWidth().padding(horizontal = Rhy.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { monthKey = month.minusMonths(1).toString() }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month") }
                Text(month.month.getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + month.year, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).semantics { heading() })
                IconButton(onClick = { monthKey = month.plusMonths(1).toString() }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month") }
                if (month != YearMonth.from(today) || day != today) TextButton(onClick = { monthKey = YearMonth.from(today).toString(); selected = today.toString() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Today") }
            }
        }
        item(key = "grid") {
            Column(Modifier.padding(horizontal = Rhy.spacing.gutter)) {
                Row { for (w in listOf("S", "M", "T", "W", "T", "F", "S")) Text(w, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
                val lead = month.atDay(1).dayOfWeek.value % 7
                for (week in 0 until (lead + month.lengthOfMonth() + 6) / 7) Row {
                    for (dow in 0 until 7) {
                        val idx = week * 7 + dow - lead + 1
                        if (idx < 1 || idx > month.lengthOfMonth()) { Spacer(Modifier.weight(1f).height(52.dp)); continue }
                        val d = month.atDay(idx)
                        val list = byDay[d].orEmpty()
                        val late = d.isBefore(today) && list.isNotEmpty()
                        Column(
                            Modifier.weight(1f).height(52.dp).padding(2.dp).clip(MaterialTheme.shapes.small)
                                .background(if (d == day) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .clickable(onClickLabel = "Show tasks on ${Tasks.dueLabel(TaskLine.When(d, null), today)}") { selected = d.toString() }
                                .semantics(mergeDescendants = true) { contentDescription = Tasks.dueLabel(TaskLine.When(d, null), LocalDate.MIN) + if (list.isNotEmpty()) ", ${list.size} task${if (list.size == 1) "" else "s"}" else "" },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Text("$idx", style = MaterialTheme.typography.bodyMedium, fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal, color = if (d == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                repeat(list.size.coerceAtMost(3)) { Box(Modifier.size(5.dp).clip(MaterialTheme.shapes.extraSmall).background(if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary)) }
                            }
                        }
                    }
                }
            }
        }
        item(key = "day") {
            HorizontalDivider(Modifier.padding(vertical = Rhy.spacing.sm), color = MaterialTheme.colorScheme.outlineVariant)
            Text(Tasks.dueLabel(TaskLine.When(day, null), today), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = Rhy.spacing.gutter).semantics { heading() })
            if (byDay[day].isNullOrEmpty()) Text("Nothing due.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.sm))
        }
        items(byDay[day].orEmpty(), key = { "d" + it.key }) { t -> TaskRow(t, today, actions.onToggle, onOpen) }
    }
}
