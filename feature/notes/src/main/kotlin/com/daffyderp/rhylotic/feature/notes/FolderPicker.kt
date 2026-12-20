package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhySheet
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.model.Folder
import com.daffyderp.rhylotic.core.model.Fuzzy

/** Where notes can go: No folder, then every folder by its path, alphabetically. */
fun noteMoveTargets(folders: List<Folder>): List<Pair<String?, String>> =
    listOf<Pair<String?, String>>(null to "No folder") + folders.map { it.id to folderPath(it, folders) }.sortedBy { it.second.lowercase() }

/**
 * Choosing a folder, for a library of any size: a field that narrows the folders as letters are
 * typed (a few letters of any part of the path, as the quick switcher matches titles), then the
 * folders, each a whole 48 dp row. With [onCreate], a name that isn't a folder yet can be made
 * here and used at once. Used by every Move: the chosen notes', a card's, a swipe's and a folder's.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FolderPickerSheet(
    title: String,
    targets: List<Pair<String?, String>>,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
    /** Where the note is now (marked, and still pickable: picking it changes nothing). */
    current: String? = NO_CURRENT,
    onCreate: ((String) -> Unit)? = null,
) {
    RhySheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        FolderPickerContent(title, targets, current, onPick = { onPick(it) }, onCreate = onCreate)
    }
}

/** Marks "nowhere in particular" for [FolderPickerSheet]'s current (several notes from different folders). */
const val NO_CURRENT = "\u0000none"

@Composable
fun FolderPickerContent(
    title: String,
    targets: List<Pair<String?, String>>,
    current: String? = NO_CURRENT,
    initialQuery: String = "",
    onPick: (String?) -> Unit,
    onCreate: ((String) -> Unit)? = null,
) {
    val s = Rhy.spacing
    val p = Rhy.palette
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val q = query.trim()
    val shown = remember(q, targets) { if (q.isEmpty()) targets else Fuzzy.rank(q, targets) { it.second }.map { it.first } }
    val exact = q.isNotEmpty() && targets.any { (id, label) -> id != null && (label.equals(q, true) || label.substringAfterLast(" / ").equals(q, true)) }
    Column(Modifier.padding(bottom = s.lg).testTag("folder-picker")) {
        Text(
            title, style = MaterialTheme.typography.headlineSmall, color = p.ink,
            modifier = Modifier.padding(horizontal = s.gutter).padding(bottom = s.sm).semantics { heading() },
        )
        RhyTextField(
            value = query, onValueChange = { query = it.take(80) }, singleLine = true,
            placeholder = { Text("Find a folder", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(RhyIcons.Search, contentDescription = null) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { shown.firstOrNull()?.let { onPick(it.first) } ?: if (onCreate != null && q.isNotEmpty()) onCreate(q) else Unit }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = s.gutter).testTag("folder-picker-field"),
        )
        Spacer(Modifier.size(s.xs))
        LazyColumn(Modifier.heightIn(max = 440.dp)) {
            items(shown, key = { it.first ?: "\u0000top" }) { (id, label) ->
                val here = id == current
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clickable(onClickLabel = "Move here") { onPick(id) }
                        .padding(horizontal = s.gutter, vertical = 10.dp)
                        .testTag("folder-target-${id ?: "none"}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (id == null) RhyIcons.Note else RhyIcons.Folder, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp))
                    // The whole path, wrapping rather than cut (a deep folder's name is at its end).
                    Text(label, style = Rhy.type.reading.copy(fontSize = 16.sp, lineHeight = 22.sp), color = if (here) p.accent else p.ink, modifier = Modifier.padding(start = 14.dp).weight(1f))
                    if (here) Text("Here now", style = Rhy.type.meta, color = p.inkSoft, modifier = Modifier.padding(start = s.sm))
                }
            }
            if (onCreate != null && q.isNotEmpty() && !exact) item(key = "\u0000create") {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onCreate(q) }.padding(horizontal = s.gutter, vertical = 10.dp).testTag("folder-create"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(RhyIcons.NewFolder, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp))
                    Text("New folder “$q”", style = Rhy.type.reading.copy(fontSize = 16.sp, lineHeight = 22.sp), color = p.ink, modifier = Modifier.padding(start = 14.dp).weight(1f))
                }
            }
            if (shown.isEmpty() && (onCreate == null || q.isEmpty())) item(key = "\u0000none") {
                Text("No folder by that name.", style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(horizontal = s.gutter, vertical = s.md))
            }
        }
    }
}
