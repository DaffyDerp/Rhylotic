package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.data.ActivityEntry
import com.daffyderp.rhylotic.core.data.ActivityKind
import com.daffyderp.rhylotic.core.designsystem.LoadingState
import com.daffyderp.rhylotic.core.designsystem.MessageState
import com.daffyderp.rhylotic.core.designsystem.Rhy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun ActivityScreen(onBack: () -> Unit, onOpenNote: (String) -> Unit) {
    val data = dataContainer()
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    val entries by produceState<List<ActivityEntry>?>(null) { data.notes.activity.recent.collect { value = it } }
    ActivityContent(entries, onBack = onBack, onOpenNote = onOpenNote, onClear = { scope.launch { data.notes.activity.clear() } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityContent(
    entries: List<ActivityEntry>?,
    zone: ZoneId = ZoneId.systemDefault(),
    today: LocalDate = LocalDate.now(),
    onBack: () -> Unit = {},
    onOpenNote: (String) -> Unit = {},
    onClear: () -> Unit = {},
) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                expandedHeight = com.daffyderp.rhylotic.core.designsystem.rhyBarHeight(),
                title = { Text("Activity") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") } },
                actions = { if (!entries.isNullOrEmpty()) TextButton(onClick = { confirm = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Clear") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            when {
                entries == null -> LoadingState()
                entries.isEmpty() -> MessageState(Icons.Outlined.History, "Nothing recorded yet", "Notes you create, edit, trash and restore, imports and backups show here. This list stays on this phone.")
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
                    item(key = "about") {
                        Text(
                            "Kept only on this phone, never in backups. The newest 2,000 events.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.xs),
                        )
                    }
                    val byDay = entries.groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }
                    for ((day, list) in byDay) {
                        item(key = "d$day") {
                            Text(
                                dayLabel(day, today), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(start = Rhy.spacing.gutter, top = Rhy.spacing.lg, bottom = Rhy.spacing.xs).semantics { heading() },
                            )
                        }
                        items(list, key = { it.id }) { e -> ActivityRow(e, zone, onOpenNote) }
                    }
                }
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Clear the activity list?") },
        text = { Text("Only this list is cleared. Your notes, trash and backups aren't touched.") },
        confirmButton = { TextButton(onClick = { confirm = false; onClear() }) { Text("Clear list") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

private fun dayLabel(d: LocalDate, today: LocalDate): String = when (d) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> d.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }.take(3) + ", " + d.month.name.lowercase().replaceFirstChar { it.uppercase() }.take(3) + " " + d.dayOfMonth + if (d.year != today.year) ", ${d.year}" else ""
}

private fun icon(k: ActivityKind): ImageVector = when (k) {
    ActivityKind.CREATED -> Icons.Outlined.Add; ActivityKind.EDITED -> Icons.Outlined.Edit
    ActivityKind.TRASHED -> Icons.Outlined.DeleteOutline; ActivityKind.RESTORED -> Icons.Outlined.Restore
    ActivityKind.DELETED, ActivityKind.EMPTIED -> Icons.Outlined.DeleteForever
    ActivityKind.IMPORTED -> Icons.Outlined.Download; ActivityKind.BACKED_UP -> Icons.Outlined.Backup
    ActivityKind.RESTORED_BACKUP -> Icons.Outlined.SettingsBackupRestore
}

@Composable
private fun ActivityRow(e: ActivityEntry, zone: ZoneId, onOpenNote: (String) -> Unit) {
    val time = Instant.ofEpochMilli(e.at).atZone(zone).toLocalTime()
    val opens = e.noteId != null && e.kind != ActivityKind.DELETED
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .then(if (opens) Modifier.clickable(onClickLabel = "Open ${e.title.ifBlank { "the note" }}") { onOpenNote(e.noteId!!) } else Modifier)
            .padding(horizontal = Rhy.spacing.gutter, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon(e.kind), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.size(Rhy.spacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                e.kind.verb + if (e.title.isNotBlank()) ": " + e.title else if (e.noteId != null) ": Untitled" else "",
                style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            e.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Text(com.daffyderp.rhylotic.core.model.TemplateEngine.formatTime(LocalDate.now().atTime(time)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The Settings row that opens the activity list. */
@Composable
fun ActivityLink(onOpen: () -> Unit) {
    Column(Modifier.padding(top = Rhy.spacing.lg)) {
        Text("Activity", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClickLabel = "Open the activity list", onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("What happened to your notes and when. Stays on this phone.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}
