package com.daffyderp.rhylotic.feature.notes

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
import com.daffyderp.rhylotic.core.designsystem.RhyAlertDialog
import com.daffyderp.rhylotic.core.designsystem.RhyScaffold
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTopBar
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
    val snackbar = androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() }
    // Clearing waits for its Undo: the list empties at once, the record goes when the slip does.
    val clearing = rememberPendingDeletes { data.notes.activity.clear() }
    ActivityContent(
        entries?.let { if (ALL in clearing.hidden) emptyList() else it }, onBack = onBack, onOpenNote = onOpenNote, snackbar = snackbar,
        onClear = { scope.launch { clearing.offer(snackbar, listOf(ALL), "Cleared the activity list") } },
    )
}

private const val ALL = "all"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityContent(
    entries: List<ActivityEntry>?,
    zone: ZoneId = ZoneId.systemDefault(),
    today: LocalDate = LocalDate.now(),
    onBack: () -> Unit = {},
    onOpenNote: (String) -> Unit = {},
    onClear: () -> Unit = {},
    snackbar: androidx.compose.material3.SnackbarHostState = androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() },
) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    RhyScaffold(
        snackbarHost = { com.daffyderp.rhylotic.core.designsystem.RhySnackbarHost(snackbar) },
        topBar = {
            RhyTopBar(
                title = { Text("Activity") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(RhyIcons.Back, contentDescription = "Back") } },
                actions = { if (!entries.isNullOrEmpty()) RhyTextButton(onClick = { confirm = true }, modifier = Modifier.heightIn(min = 48.dp), contentColor = Rhy.palette.ink) { Text("Clear") } },
)
        },
) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            when {
                entries == null -> LoadingState()
                entries.isEmpty() -> MessageState(RhyIcons.History, "Nothing recorded yet", "Notes you create, edit, trash and restore, imports and backups show here. This list stays on this phone.", tip = "Tap an entry here later to open its note.")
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
                                dayLabel(day, today).uppercase(), style = Rhy.type.overline, color = Rhy.palette.inkSoft,
                                modifier = Modifier.padding(start = Rhy.spacing.gutter, top = Rhy.spacing.lg, bottom = Rhy.spacing.xs).semantics { heading() },
                            )
                        }
                        items(list, key = { it.id }) { e -> ActivityRow(e, zone, onOpenNote) }
                    }
                }
            }
        }
    }
    if (confirm) RhyAlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Clear the activity list?") },
        text = { Text("Only this list is cleared. Your notes, trash and backups aren't touched.") },
        confirmButton = { RhyTextButton(onClick = { confirm = false; onClear() }) { Text("Clear list") } },
        dismissButton = { RhyTextButton(onClick = { confirm = false }) { Text("Cancel") } },
)
}

private fun dayLabel(d: LocalDate, today: LocalDate): String = when (d) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> d.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }.take(3) + ", " + d.month.name.lowercase().replaceFirstChar { it.uppercase() }.take(3) + " " + d.dayOfMonth + if (d.year != today.year) ", ${d.year}" else ""
}

private fun icon(k: ActivityKind): ImageVector = when (k) {
    ActivityKind.CREATED -> RhyIcons.Add; ActivityKind.EDITED -> RhyIcons.Quill
    ActivityKind.TRASHED -> RhyIcons.Delete; ActivityKind.RESTORED -> RhyIcons.Restore
    ActivityKind.DELETED, ActivityKind.EMPTIED -> RhyIcons.DeleteForever
    ActivityKind.IMPORTED -> RhyIcons.Download; ActivityKind.BACKED_UP -> RhyIcons.Archive
    ActivityKind.RESTORED_BACKUP -> RhyIcons.BackupRestore
}

@Composable
private fun ActivityRow(e: ActivityEntry, zone: ZoneId, onOpenNote: (String) -> Unit) {
    val time = Instant.ofEpochMilli(e.at).atZone(zone).toLocalTime()
    val opens = e.noteId != null && e.kind != ActivityKind.DELETED
    val p = Rhy.palette
    // A diary ledger: the time in the margin, a thread of ink down the page with a bead for each
    // event, and what happened, the verb in small caps above the note's name.
    Row(
        Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).heightIn(min = 56.dp)
            .then(if (opens) Modifier.clickable(onClickLabel = "Open ${e.title.ifBlank { "the note" }}") { onOpenNote(e.noteId!!) } else Modifier)
            .padding(start = if (com.daffyderp.rhylotic.core.designsystem.largeText()) 4.dp else Rhy.spacing.gutter, end = Rhy.spacing.gutter),
    ) {
        val clock = com.daffyderp.rhylotic.core.model.TemplateEngine.formatTime(LocalDate.now().atTime(time))
        // At large text the margin can't hold the time: it joins the verb line instead.
        val big = com.daffyderp.rhylotic.core.designsystem.largeText()
        if (!big) Text(
            clock,
            style = Rhy.type.figures.copy(fontSize = 13.sp), color = p.inkSoft, maxLines = 1,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.width(64.dp).padding(top = 12.dp),
        )
        Box(
            Modifier.width(36.dp).fillMaxHeight().drawBehind {
                drawLine(p.inkFaint.copy(alpha = 0.35f), androidx.compose.ui.geometry.Offset(size.width / 2, 0f), androidx.compose.ui.geometry.Offset(size.width / 2, size.height), 1.dp.toPx())
            },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.padding(top = 9.dp).size(24.dp).background(p.canvas, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon(e.kind), contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(16.dp))
            }
        }
        Column(Modifier.weight(1f).padding(top = 8.dp, bottom = 10.dp)) {
            Text(if (big) "${e.kind.verb}  ·  $clock" else e.kind.verb, style = Rhy.type.meta, color = p.inkSoft)
            val title = if (e.title.isNotBlank()) e.title else if (e.noteId != null) "Untitled" else null
            if (title != null) Text(title, style = MaterialTheme.typography.bodyLarge, color = p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            e.detail?.let { Text(it, style = Rhy.type.caption, color = p.inkSoft) }
        }
    }
}

/** The Settings row that opens the activity list. */
@Composable
fun ActivityLink(onOpen: () -> Unit) {
    com.daffyderp.rhylotic.core.designsystem.SettingsCard("Activity") {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClickLabel = "Open the activity list", onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // As the card actions elsewhere in Settings: the icon leading, a chevron saying it opens a page.
            Icon(RhyIcons.History, contentDescription = null, tint = Rhy.palette.ink, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(14.dp))
            Text("What happened to your notes and when. Stays on this phone.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Icon(RhyIcons.ChevronRight, contentDescription = null, tint = Rhy.palette.inkFaint, modifier = Modifier.size(18.dp))
        }
    }
}
