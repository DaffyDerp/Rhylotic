package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.RhyMenuItem
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyDropdownMenu
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.model.Folder

/**
 * The top of the list while notes are chosen: a close mark and "2 selected" in Literata, then
 * Select all and the rarer actions under More: Pin and Add to favourites side by side, each
 * saying what it does; Duplicate, Export as Markdown, Archive, Lock note… (Lock notes… for several). Each reads the chosen
 * notes: Unpin when all are pinned, Remove from favourites when all are starred, Unarchive when
 * all are archived, and no Lock note… when all are locked. It is a plain row rather than a
 * fixed-height bar, so at the largest text the words wrap and the row grows instead of
 * shrinking to a bare number.
 */
@Composable
internal fun SelectionTopBar(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: (() -> Unit)? = null,
    onDuplicate: (() -> Unit)? = null,
    onExport: (() -> Unit)? = null,
    onLock: (() -> Unit)? = null,
    onFavorite: ((Boolean) -> Unit)? = null,
    onArchive: (() -> Unit)? = null,
    allPinned: Boolean = false,
    onPin: ((Boolean) -> Unit)? = null,
    allFavourite: Boolean = false,
    allArchived: Boolean = false,
    onUnarchive: (() -> Unit)? = null,
) {
    val p = Rhy.palette
    var more by remember { mutableStateOf(false) }
    val roomyText = androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.5f
    Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .testTag("selection-top-bar"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) { Icon(RhyIcons.Close, contentDescription = "Leave selection", tint = p.ink) }
        Text(
            "$count selected",
            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "lnum"),
            color = p.ink,
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp)
                .semantics { heading(); liveRegion = LiveRegionMode.Polite },
        )
        // At the largest text sizes "Select all" moves under the count, so "2 selected" keeps its words whole.
        val roomy = androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.5f
        if (roomy && onSelectAll != null) com.daffyderp.rhylotic.core.designsystem.RhyTextButton(onClick = onSelectAll, contentColor = p.ink) {
            Text("Select all", maxLines = 1, softWrap = false)
        }
        if (onDuplicate != null || onExport != null || onLock != null || onFavorite != null || onArchive != null) Box {
            IconButton(onClick = { more = true }) { Icon(RhyIcons.More, contentDescription = "More for the selected notes", tint = p.ink) }
            RhyDropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                if (onPin != null) ExplainedMenuItem(if (allPinned) "Unpin" else "Pin", if (count == 1) PinAndStar.PIN_ONE else PinAndStar.PIN_MANY, RhyIcons.Pin, onClick = { more = false; onPin(!allPinned) })
                if (onFavorite != null) ExplainedMenuItem(
                    if (allFavourite) "Remove from favourites" else "Add to favourites", if (count == 1) PinAndStar.STAR_ONE else PinAndStar.STAR_MANY,
                    if (allFavourite) RhyIcons.StarFilled else RhyIcons.Star, onClick = { more = false; onFavorite(!allFavourite) },
                )
                if (onDuplicate != null) RhyMenuItem("Duplicate", onClick = { more = false; onDuplicate() },
                    leading = { Icon(RhyIcons.Copy, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) })
                if (onExport != null) RhyMenuItem("Export as Markdown…", onClick = { more = false; onExport() },
                    leading = { Icon(RhyIcons.Download, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) })
                if (allArchived && onUnarchive != null) RhyMenuItem("Unarchive", onClick = { more = false; onUnarchive() },
                    leading = { Icon(RhyIcons.Archive, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) })
                else if (onArchive != null) RhyMenuItem("Archive", onClick = { more = false; onArchive() },
                    leading = { Icon(RhyIcons.Archive, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) })
                if (onLock != null) RhyMenuItem(if (count == 1) "Lock note…" else "Lock notes…", onClick = { more = false; onLock() },
                    leading = { Icon(RhyIcons.Lock, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) })
            }
        }
    }
    if (!roomyText && onSelectAll != null) com.daffyderp.rhylotic.core.designsystem.RhyTextButton(onClick = onSelectAll, contentColor = p.ink, modifier = Modifier.padding(start = 52.dp)) {
        Text("Select all")
    }
    }
}

/**
 * What can be done to the chosen notes, in the dock's place while choosing: each action an icon
 * over its name in small capitals (Pin or Unpin, Move, Tag, Trash). Move opens the folder picker:
 * a field that narrows the folders as you type, then every folder by its path (and a new folder
 * of the typed name), so it works with hundreds of folders.
 */
@Composable
internal fun NotesSelectionDock(
    allPinned: Boolean,
    folders: List<Folder>,
    onPin: (Boolean) -> Unit,
    onMove: (String?) -> Unit,
    onTag: () -> Unit,
    onTrash: () -> Unit,
    modifier: Modifier = Modifier,
    /** Where the chosen notes all are now, or [NO_CURRENT]. */
    current: String? = NO_CURRENT,
    count: Int = 1,
    onMoveToNew: ((String) -> Unit)? = null,
) {
    val p = Rhy.palette
    var moveMenu by remember { mutableStateOf(false) }
    val labels = listOf(if (allPinned) "Unpin" else "Pin", "Move", "Tag", "Trash")
    DockSurface(modifier.testTag("selection-dock")) {
        DockLayout(labels = labels) { i, m, look, style ->
            when (i) {
                0 -> DockCell(labels[0], RhyIcons.Pin, look, style, onClick = { onPin(!allPinned) }, modifier = m, tint = p.ink,
                    onClickLabel = if (allPinned) "Unpin selected" else "Pin selected")
                1 -> DockCell(labels[1], RhyIcons.Move, look, style, onClick = { moveMenu = true }, modifier = m, tint = p.ink,
                    onClickLabel = "Move selected to a folder")
                2 -> DockCell(labels[2], RhyIcons.Tag, look, style, onClick = onTag, modifier = m, tint = p.ink, onClickLabel = "Tag selected")
                else -> DockCell(labels[3], RhyIcons.Delete, look, style, onClick = onTrash, modifier = m, tint = p.danger, onClickLabel = "Move selected to trash")
            }
        }
    }
    if (moveMenu) FolderPickerSheet(
        title = if (count == 1) "Move 1 note to" else "Move $count notes to",
        targets = noteMoveTargets(folders), current = current,
        onPick = { f -> moveMenu = false; onMove(f) }, onDismiss = { moveMenu = false },
        onCreate = onMoveToNew?.let { make -> { name: String -> moveMenu = false; make(name) } },
    )
}
