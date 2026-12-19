package com.daffyderp.rhylotic.feature.notes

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
@Composable
fun TrashScreen(onBack: () -> Unit) {
    val data = dataContainer()
    val trashed by data.notes.trashedNotes.collectAsState(initial = null)
    // Main.immediate: work that suspends on the database must resume on the main thread before it navigates or touches UI state.
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Note?>(null) }
    val s = Rhy.spacing

    Scaffold(
        topBar = {
            TopAppBar(
                expandedHeight = com.daffyderp.rhylotic.core.designsystem.rhyBarHeight(),
                title = { Text("Trash") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") } },
                actions = {
                    if (!trashed.isNullOrEmpty()) TextButton(onClick = { confirmEmpty = true }) { Text("Empty trash") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        val list = trashed
        when {
            list == null -> Unit
            list.isEmpty() -> MessageState(
                Icons.Outlined.DeleteOutline, "Trash is empty",
                "Notes you move to the trash wait here until you restore them or delete them for good.",
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = s.xxl)) {
                items(list, key = { it.id }) { note ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = s.gutter, vertical = s.md), verticalArrangement = Arrangement.spacedBy(s.xs)) {
                        Text(note.displayTitle, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val preview = Markdown.preview(note.body)
                        if (preview.isNotEmpty()) {
                            Text(preview, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                            note.trashedAt?.let {
                                Text("Trashed ${relativeTime(it)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            }
                            TextButton(onClick = { scope.launch { data.notes.restore(note.id) } }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Restore") }
                            TextButton(onClick = { confirmDelete = note }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = s.gutter))
                }
            }
        }
    }

    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("Empty the trash?") },
            text = { Text("${trashed?.size ?: 0} notes will be deleted for good, with their version history. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { scope.launch { data.notes.emptyTrash() }; confirmEmpty = false }) {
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
                TextButton(onClick = { scope.launch { data.notes.deleteForever(note.id) }; confirmDelete = null }) {
                    Text("Delete for good", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}
