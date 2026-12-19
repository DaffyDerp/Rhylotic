package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.LoadingState
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.outlined.MoreVert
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
    TrashContent(
        trashed, folders, snackbar,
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
            onDelete = { note -> scope.launch { data.notes.deleteForever(note.id) } },
            onEmpty = { scope.launch { data.notes.emptyTrash() } },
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

    Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                expandedHeight = com.daffyderp.rhylotic.core.designsystem.rhyBarHeight(),
                title = { Text("Trash") },
                navigationIcon = { IconButton(onClick = actions.onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") } },
                actions = {
                    if (!trashed.isNullOrEmpty()) {
                        val large = com.daffyderp.rhylotic.core.designsystem.largeText()
                        // At large text the title needs the room, so Empty trash joins the menu.
                        if (!large) TextButton(onClick = { confirmEmpty = true }) { Text("Empty trash") }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "Trash options") }
                            androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
                                androidx.compose.material3.DropdownMenuItem(text = { Text("Restore all") }, onClick = { menu = false; actions.onRestoreAll() })
                                if (large) androidx.compose.material3.DropdownMenuItem(text = { Text("Empty trash") }, onClick = { menu = false; confirmEmpty = true })
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        val list = trashed
        when {
            list == null -> LoadingState(Modifier.padding(padding))
            list.isEmpty() -> MessageState(
                Icons.Outlined.DeleteOutline, "Trash is empty",
                "Notes you move to the trash wait here until you restore them or delete them for good.",
                modifier = Modifier.padding(padding),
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
                    Column(Modifier.fillMaxWidth().padding(horizontal = s.gutter, vertical = s.md), verticalArrangement = Arrangement.spacedBy(s.xs)) {
                        Text(note.displayTitle, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val preview = if (note.locked) "🔒 Locked" else Markdown.preview(note.body)
                        if (preview.isNotEmpty()) {
                            Text(preview, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        val meta = listOfNotNull(note.trashedAt?.let { "Trashed ${relativeTime(it)}" }, note.folderId?.let(folderName::get)?.let { "from $it" }).joinToString(" · ")
                        val buttons: @Composable () -> Unit = {
                            TextButton(onClick = { actions.onRestore(note) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Restore") }
                            TextButton(onClick = { confirmDelete = note }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                        if (com.daffyderp.rhylotic.core.designsystem.largeText()) {
                            Text(meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(s.sm)) { buttons() }
                        } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                            Text(meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            buttons()
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = s.gutter))
                }
            }
        }
    }

    if (confirmEmpty) {
        val n = trashed?.size ?: 0
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("Empty the trash?") },
            text = { Text((if (n == 1) "1 note" else "$n notes") + " will be deleted for good, with ${if (n == 1) "its" else "their"} version history. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { actions.onEmpty(); confirmEmpty = false }) {
                    Text("Delete for good", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmEmpty = false }) { Text("Cancel") } },
        )
    }
    confirmDelete?.let { note ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete “${note.displayTitle}”?") },
            text = { Text("It will be deleted for good, with its version history. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { actions.onDelete(note); confirmDelete = null }) {
                    Text("Delete for good", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}
