@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.daffyderp.rhylotic.feature.web

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.data.WebFilter
import com.daffyderp.rhylotic.core.data.WebFolderRow
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyActionChip
import com.daffyderp.rhylotic.core.designsystem.RhyButton
import com.daffyderp.rhylotic.core.designsystem.RhyCheckbox
import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhySectionLabel
import com.daffyderp.rhylotic.core.designsystem.RhySegmented
import com.daffyderp.rhylotic.core.designsystem.RhySheet
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons

/**
 * The controls over the chart, top left: "Around this note" / "Whole Web" and "Filter"; around a
 * note, how far it reaches (1 · 2 · 3 hops); the filter in force as removable chips. Each control
 * reports its own box through [keptClear], so no star's name is placed under it.
 */
@Composable
internal fun WebControls(
    focusId: String?,
    focusInGraph: Boolean,
    aroundOnly: Boolean,
    onAroundOnly: (Boolean) -> Unit,
    depth: Int,
    onDepth: (Int) -> Unit,
    filter: WebFilter,
    folders: List<WebFolderRow>,
    canFilter: Boolean,
    onOpenFilter: () -> Unit,
    onFilter: (WebFilter) -> Unit,
    capped: Boolean,
    count: Int,
    keptClear: @Composable (String) -> Modifier,
    modifier: Modifier = Modifier,
    /** The "Lonely notes · N" chip, beside the others, when there are lonely notes. */
    lonelyChip: (@Composable () -> Unit)? = null,
) {
    val s = Rhy.spacing
    val p = Rhy.palette
    Column(
        modifier.padding(horizontal = s.gutter, vertical = s.sm).testTag("web-overlay"),
        verticalArrangement = Arrangement.spacedBy(s.xs),
    ) {
        if (focusId != null || canFilter || lonelyChip != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
                if (focusId != null) {
                    if (focusInGraph) RhyChip(selected = aroundOnly, onClick = { onAroundOnly(true) }, label = { Text("Around this note") }, modifier = keptClear("around"))
                    RhyChip(selected = !aroundOnly || !focusInGraph, onClick = { onAroundOnly(false) }, label = { Text("Whole Web") }, modifier = keptClear("whole"))
                }
                if (canFilter) {
                    val n = filter.folderIds.size + filter.tags.size
                    RhyActionChip(
                        onClick = onOpenFilter,
                        label = { Text(if (n == 0) "Filter" else "Filter\u00A0·\u00A0$n", modifier = Modifier.semantics { contentDescription = if (n == 0) "Filter the Web" else "Filter the Web, $n on" }) },
                        modifier = keptClear("filter"),
                    )
                }
                lonelyChip?.invoke()
            }
        }
        if (focusId != null && !focusInGraph) Text("This note has no links yet, so it isn't in the Web.", style = Rhy.type.caption, color = p.inkSoft, modifier = keptClear("unlinked"))
        if (aroundOnly && focusInGraph) {
            RhySegmented(
                options = listOf(1, 2, 3), selected = depth, onSelect = onDepth,
                label = { if (it == 1) "1\u00A0hop" else "$it\u00A0hops" },
                modifier = keptClear("depth").widthIn(max = 300.dp).fillMaxWidth().testTag("web-depth"),
            )
        }
        if (filter.isActive) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                for (id in filter.folderIds) {
                    val name = folders.firstOrNull { it.folder.id == id }?.folder?.name ?: continue
                    ActiveFilterChip("in $name", onRemove = { onFilter(filter.toggleFolder(id)) }, modifier = keptClear("f:$id"))
                }
                for (t in filter.tags.sortedWith(String.CASE_INSENSITIVE_ORDER)) {
                    ActiveFilterChip("#$t", onRemove = { onFilter(filter.toggleTag(t)) }, modifier = keptClear("t:$t"))
                }
            }
        }
        if (capped) Text("The ${"%,d".format(count)} most-linked notes", style = Rhy.type.meta, color = p.inkSoft, modifier = keptClear("count"))
    }
}

/** A part of the filter in force: tapping it takes that part away. */
@Composable
private fun ActiveFilterChip(label: String, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    RhyChip(
        selected = true, onClick = onRemove,
        // Read as what a tap does; the chip's own toggle merges it.
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp).semantics { contentDescription = "Remove filter $label" }) },
        trailingIcon = { Icon(RhyIcons.Close, contentDescription = null, modifier = Modifier.size(16.dp)) },
        modifier = modifier,
    )
}

/**
 * Folders (a tree; a folder takes its subfolders with it) and tags, any number of each. Changes
 * apply as they are made, so the chart behind the sheet shows the answer straight away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WebFilterSheet(
    folders: List<WebFolderRow>,
    tags: List<Pair<String, Int>>,
    filter: WebFilter,
    onFilter: (WebFilter) -> Unit,
    showing: Int,
    onDismiss: () -> Unit,
) {
    RhySheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        WebFilterSheetContent(folders, tags, filter, onFilter, showing, onDismiss)
    }
}

/** The filter sheet's insides (apart from the sheet, for screenshots). */
@Composable
fun WebFilterSheetContent(
    folders: List<WebFolderRow>,
    tags: List<Pair<String, Int>>,
    filter: WebFilter,
    onFilter: (WebFilter) -> Unit,
    showing: Int,
    onDone: () -> Unit,
) {
    val s = Rhy.spacing
    val p = Rhy.palette
    Column(Modifier.padding(horizontal = s.gutter)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Filter the Web", style = MaterialTheme.typography.headlineSmall)
                Text(
                    if (!filter.isActive) "Showing every note" else if (showing == 1) "Showing 1\u00A0note" else "Showing $showing\u00A0notes",
                    style = Rhy.type.meta, color = p.inkSoft,
                )
            }
            if (filter.isActive) RhyTextButton(onClick = { onFilter(WebFilter()) }) { Text("Clear") }
        }
        Spacer(Modifier.size(s.md))
        LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 520.dp).testTag("web-filter-list")) {
            if (folders.isNotEmpty()) {
                item(key = "folders") { RhySectionLabel("Folders", Modifier.padding(vertical = s.sm)) }
                items(folders, key = { "f:" + it.folder.id }) { row ->
                    val on = row.folder.id in filter.folderIds
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .toggleable(on, role = Role.Checkbox) { onFilter(filter.toggleFolder(row.folder.id)) }
                            .padding(start = (row.depth * 24).dp),
                    ) {
                        RhyCheckbox(checked = on, onCheckedChange = null)
                        Icon(RhyIcons.Folder, contentDescription = null, tint = p.inkSoft, modifier = Modifier.padding(end = s.sm).size(20.dp))
                        Text(row.folder.name, style = MaterialTheme.typography.titleMedium, color = p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("${row.notes}", style = Rhy.type.meta, color = p.inkSoft, modifier = Modifier.padding(start = s.sm))
                    }
                }
            }
            if (tags.isNotEmpty()) {
                item(key = "tags-label") { RhySectionLabel("Tags", Modifier.padding(top = s.md, bottom = s.sm)) }
                item(key = "tags") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                        for ((t, _) in tags) {
                            RhyChip(selected = filter.tags.any { it.equals(t, ignoreCase = true) }, onClick = { onFilter(filter.toggleTag(t)) }, label = { Text("#$t") })
                        }
                    }
                }
            }
        }
        RhyButton(onClick = onDone, modifier = Modifier.fillMaxWidth().padding(top = s.md)) { Text("Done") }
        Spacer(Modifier.size(s.xl))
    }
}
