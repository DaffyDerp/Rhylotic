package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.RhyMenuItem
import com.daffyderp.rhylotic.core.designsystem.RhyAlertDialog
import com.daffyderp.rhylotic.core.designsystem.RhyDropdownMenu
import com.daffyderp.rhylotic.core.designsystem.RhyRule
import com.daffyderp.rhylotic.core.designsystem.RhyScaffold
import com.daffyderp.rhylotic.core.designsystem.RhySnackbarHost
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTopBar
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.LoadingState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.MessageState
import com.daffyderp.rhylotic.core.designsystem.Rhy
import androidx.compose.ui.draw.clip
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.model.Markdown
import com.daffyderp.rhylotic.core.model.Note
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Trashed notes: restore them, or delete them for good (each permanent step asks first). */
@OptIn(ExperimentalMaterial3Api::class)
class TrashActions(
    val onBack: () -> Unit = {},
    val onRestore: (Note) -> Unit = {},
    val onRestoreAll: () -> Unit = {},
    val onDelete: (Note) -> Unit = {},
    val onEmpty: () -> Unit = {},
)

@Composable
fun TrashScreen(onBack: () -> Unit, onOpenNote: (String) -> Unit = {}) {
    val data = dataContainer()
    val trashed by data.notes.trashedNotes.collectAsState(initial = null)
    val folders by data.notes.folderList.collectAsState(initial = emptyList())
    // Main.immediate: work that suspends on the database must resume on the main thread before it navigates or touches UI state.
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    // Deleting for good waits for its Undo: the notes leave the list at once, the database after.
    val deleting = rememberPendingDeletes { ids -> ids.forEach { data.notes.deleteForever(it) } }
    val emptying = rememberPendingDeletes { ids -> data.notes.deleteTrashedForever(ids) }
    val shown = trashed?.filter { it.id !in deleting.hidden && it.id !in emptying.hidden }
    TrashContent(
        shown, folders, snackbar,
        TrashActions(
            onBack = onBack,
            onRestore = { note ->
                scope.launch {
                    data.notes.restore(note.id)
                    val r = snackbar.showSnackbar("Restored “${note.displayTitle}”", actionLabel = "Open", withDismissAction = true)
                    if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) onOpenNote(note.id)
                }
            },
            onRestoreAll = { scope.launch { val n = data.notes.restoreAll(); snackbar.showSnackbar(if (n == 1) "Restored 1 note" else "Restored $n notes", withDismissAction = true) } },
            onDelete = { note -> scope.launch { deleting.offer(snackbar, listOf(note.id), "Deleted “${note.displayTitle}” for good") } },
            onEmpty = {
                val ids = shown.orEmpty().map { it.id }
                scope.launch { emptying.offer(snackbar, ids, "Emptied the trash: ${notesCount(ids.size)} deleted for good") }
            },
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashContent(trashed: List<Note>?, folders: List<com.daffyderp.rhylotic.core.model.Folder>, snackbar: androidx.compose.material3.SnackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }, actions: TrashActions = TrashActions()) {
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Note?>(null) }
    var menu by remember { mutableStateOf(false) }
    val s = Rhy.spacing
    val folderName = remember(folders) { folders.associate { it.id to it.name } }

    RhyScaffold(
        snackbarHost = { RhySnackbarHost(snackbar) },
        topBar = {
            RhyTopBar(
                title = { Text("Trash") },
                navigationIcon = { IconButton(onClick = actions.onBack) { Icon(RhyIcons.Back, contentDescription = "Back") } },
                actions = {
                    if (!trashed.isNullOrEmpty()) {
                        val large = com.daffyderp.rhylotic.core.designsystem.largeText()
                        // At large text the title needs the room, so Empty trash joins the menu.
                        if (!large) RhyTextButton(onClick = { confirmEmpty = true }, contentColor = Rhy.palette.ink) { Text("Empty trash") }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(RhyIcons.More, contentDescription = "Trash options") }
                            RhyDropdownMenu(menu, { menu = false }) {
                                RhyMenuItem("Restore all", onClick = { menu = false; actions.onRestoreAll() })
                                if (large) RhyMenuItem("Empty trash", onClick = { menu = false; confirmEmpty = true })
                            }
                        }
                    }
                },
)
        },
) { padding ->
        val list = trashed
        when {
            list == null -> LoadingState(Modifier.padding(padding))
            list.isEmpty() -> MessageState(
                RhyIcons.Delete, "Trash is empty",
                "Notes you move to the trash wait here until you restore them or delete them for good.",
                modifier = Modifier.padding(padding),
                tip = trashTip(LocalSwipeActions.current),
            )
            else -> LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = s.xxl)) {
                item {
                    Text(
                        (if (list.size == 1) "1 note" else "${list.size} notes") + ", newest first. They stay until you restore or delete them.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = s.gutter, vertical = s.xs),
                    )
                }
                items(list, key = { it.id }) { note ->
                    // A discarded page: the same paper card as in the list, a shade dimmer.
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = s.gutter, vertical = s.cardGap / 2)
                            .raisedSurface(Rhy.palette, com.daffyderp.rhylotic.core.designsystem.RhyShapes.card, color = Rhy.palette.page)
                            .clip(com.daffyderp.rhylotic.core.designsystem.RhyShapes.card)
                            .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(s.xs),
                    ) {
                        Text(note.displayTitle, style = MaterialTheme.typography.titleMedium, color = Rhy.palette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val preview = if (note.locked) "Locked" else Markdown.preview(note.body)
                        if (preview.isNotEmpty()) {
                            Text(preview, style = MaterialTheme.typography.bodyMedium, color = Rhy.palette.inkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        val meta = listOfNotNull(note.trashedAt?.let { "Trashed ${trashedWhen(it)}" }, note.folderId?.let(folderName::get)?.let { "from $it" }).joinToString(" · ")
                        val buttons: @Composable () -> Unit = {
                            RhyTextButton(onClick = { actions.onRestore(note) }, modifier = Modifier.heightIn(min = 48.dp), contentColor = Rhy.palette.ink) { Text("Restore") }
                            RhyTextButton(onClick = { confirmDelete = note }, modifier = Modifier.heightIn(min = 48.dp), contentColor = Rhy.palette.danger) {
                                Text("Delete")
                            }
                        }
                        MetaAndActions(
                            meta = { Text(meta, style = Rhy.type.meta, color = Rhy.palette.inkSoft) },
                            actions = { Row(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalAlignment = Alignment.CenterVertically) { buttons() } },
                            gap = s.sm,
                        )
                    }
                }
            }
        }
    }

    if (confirmEmpty) {
        val n = trashed?.size ?: 0
        RhyAlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("Empty the trash?") },
            text = { Text((if (n == 1) "1 note" else "$n notes") + " will be deleted for good, with ${if (n == 1) "its" else "their"} version history, once the Undo on the slip has gone.") },
            confirmButton = {
                RhyTextButton(onClick = { actions.onEmpty(); confirmEmpty = false }, contentColor = Rhy.palette.danger) {
                    Text("Delete for good")
                }
            },
            dismissButton = { RhyTextButton(onClick = { confirmEmpty = false }) { Text("Cancel") } },
)
    }
    confirmDelete?.let { note ->
        RhyAlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete “${note.displayTitle}”?") },
            text = { Text("It will be deleted for good, with its version history, once the Undo on the slip has gone.") },
            confirmButton = {
                RhyTextButton(onClick = { actions.onDelete(note); confirmDelete = null }, contentColor = Rhy.palette.danger) {
                    Text("Delete for good")
                }
            },
            dismissButton = { RhyTextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
)
    }
}

/**
 * The date line and the card's actions on one row when the line fits beside them whole; otherwise
 * the line gets the card's width and the actions go under it, at the right. So "Trashed Dec 10"
 * never breaks across two lines to make room for buttons.
 */
@Composable
internal fun MetaAndActions(meta: @Composable () -> Unit, actions: @Composable () -> Unit, gap: androidx.compose.ui.unit.Dp) {
    androidx.compose.ui.layout.SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val width = constraints.maxWidth
        val gapPx = gap.roundToPx()
        val act = subcompose("actions", actions).single().measure(constraints.copy(minWidth = 0, minHeight = 0))
        val metaM = subcompose("meta", meta).single()
        val oneRow = metaM.maxIntrinsicWidth(Int.MAX_VALUE) + gapPx + act.width <= width
        if (oneRow) {
            val m = metaM.measure(androidx.compose.ui.unit.Constraints(maxWidth = width - gapPx - act.width))
            val h = maxOf(m.height, act.height)
            layout(width, h) {
                m.place(0, (h - m.height) / 2)
                act.place(width - act.width, (h - act.height) / 2)
            }
        } else {
            val m = metaM.measure(androidx.compose.ui.unit.Constraints(maxWidth = width))
            layout(width, m.height + act.height) {
                m.place(0, 0)
                act.place(width - act.width, m.height)
            }
        }
    }
}

/**
 * When a note was trashed, for its card: "3h" and "2d" for the last week, then the date, with the
 * year only when it isn't this year ("Dec 10", but "Dec 10, 2025").
 */
fun trashedWhen(
    at: Long,
    now: Long = System.currentTimeMillis(),
    zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
    locale: java.util.Locale = java.util.Locale.getDefault(),
): String {
    if (now - at < java.util.concurrent.TimeUnit.DAYS.toMillis(7)) return relativeTime(at, now)
    val day = java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    val thisYear = java.time.Instant.ofEpochMilli(now).atZone(zone).year == day.year
    val skeleton = if (thisYear) "MMMd" else "yMMMd"
    val pattern = runCatching { android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton) }.getOrNull()
        ?: if (thisYear) "MMM d" else "MMM d, y"
    return java.time.format.DateTimeFormatter.ofPattern(pattern, locale).format(day)
}

/** How notes get here, in words that match what swipes do now (Settings → Customise). */
internal fun trashTip(sw: SwipeActions): String {
    val t = com.daffyderp.rhylotic.core.model.SwipeAction.TRASH
    return when {
        sw.left == t -> "Swipe a note left in the list to move it here, or hold it to choose it and tap Trash."
        sw.right == t -> "Swipe a note right in the list to move it here, or hold it to choose it and tap Trash."
        else -> "Hold a note in the list to choose it, then tap Trash. Undo brings it straight back."
    }
}
