package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.LookMark
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.designsystem.family
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.noteIcon
import com.daffyderp.rhylotic.core.designsystem.noteIconLabel
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.designsystem.shade
import com.daffyderp.rhylotic.core.model.FontChoice
import com.daffyderp.rhylotic.core.model.NoteAppearance
import com.daffyderp.rhylotic.core.model.NoteIcons
import com.daffyderp.rhylotic.core.model.NoteStatus
import com.daffyderp.rhylotic.core.model.NoteTint
import com.daffyderp.rhylotic.core.model.PageWidth

/** The slips the note's More opens under the bar for its depth: looks, status, appearance, a snapshot's name. */
enum class DepthSlip { LOOKS, STATUS, APPEARANCE, SNAPSHOT }

/** The frame every depth slip shares: a raised slip in the reading column, scrolling within 72% of the window. */
@Composable
private fun SlipFrame(tag: String, label: String, content: @Composable () -> Unit) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.72f).dp
    Column(
        Modifier.readingColumn().padding(horizontal = s.md, vertical = s.xs)
            .raisedSurface(pal, RhyShapes.control).clip(RhyShapes.control)
            .heightIn(max = maxH).verticalScroll(rememberScrollState())
            .padding(start = s.md, end = s.xs, top = s.sm)
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(s.xs),
    ) {
        Text(label, style = Rhy.type.meta, color = pal.inkSoft)
        content()
    }
}

/**
 * Choosing an icon and a colour: a preview of the mark, then the icons (a grid of 48 dp squares,
 * the chosen one on an accent wash) and the curated colours (48 dp swatches, the chosen one ringed
 * in ink). Shared by a note's slip and a folder's sheet. Nothing changes until Done.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LooksChooser(
    icon: String?, color: String?, onIcon: (String?) -> Unit, onColor: (String?) -> Unit,
    fallback: androidx.compose.ui.graphics.vector.ImageVector = RhyIcons.Note,
) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = s.xs)) {
        Box(Modifier.size(44.dp).background(pal.sunken, RhyShapes.control), contentAlignment = Alignment.Center) {
            if (icon == null && color == null) Icon(fallback, contentDescription = null, tint = pal.inkSoft, modifier = Modifier.size(24.dp))
            else LookMark(icon, color, size = 24.dp, fallback = fallback)
        }
        Text(
            listOfNotNull(icon?.let(::noteIconLabel), NoteTint.of(color)?.label).joinToString(" · ").ifEmpty { "No icon or colour" },
            style = Rhy.type.caption, color = pal.ink, modifier = Modifier.padding(start = s.md).testTag("looks-preview"),
        )
    }
    Text("Icon", style = Rhy.type.meta, color = pal.inkSoft, modifier = Modifier.padding(top = s.xs))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(end = s.sm)) {
        LookOption(selected = icon == null, label = "No icon", onClick = { onIcon(null) }) {
            Icon(RhyIcons.Close, contentDescription = null, tint = pal.inkSoft, modifier = Modifier.size(18.dp))
        }
        for (k in NoteIcons.KEYS) {
            LookOption(selected = icon == k, label = "Icon ${noteIconLabel(k)}", onClick = { onIcon(k) }) {
                Icon(noteIcon(k)!!, contentDescription = null, tint = NoteTint.of(color)?.shade(pal) ?: pal.ink, modifier = Modifier.size(22.dp))
            }
        }
    }
    Text("Colour", style = Rhy.type.meta, color = pal.inkSoft, modifier = Modifier.padding(top = s.sm))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(end = s.sm)) {
        LookOption(selected = color == null, label = "No colour", onClick = { onColor(null) }) {
            Box(Modifier.size(22.dp).border(1.5.dp, pal.inkFaint, RhyShapes.pill))
        }
        for (t in NoteTint.entries) {
            LookOption(selected = color == t.key, label = "Colour ${t.label}", onClick = { onColor(t.key) }) {
                Box(Modifier.size(24.dp).background(t.shade(pal), RhyShapes.pill))
            }
        }
    }
}

/** One choice in the grid: a 48 dp target, ringed in ink and washed with the accent when chosen. */
@Composable
private fun LookOption(selected: Boolean, label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    val pal = Rhy.palette
    Box(
        Modifier.size(48.dp).clip(RhyShapes.control)
            .then(if (selected) Modifier.background(pal.accentWash, RhyShapes.control).border(1.5.dp, pal.ink, RhyShapes.control) else Modifier)
            .clickable(role = Role.RadioButton, onClickLabel = "Choose") { onClick() }
            .semantics { contentDescription = label; this.selected = selected },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** A note's icon and colour (More → Icon and colour…), kept in its front matter. */
@Composable
internal fun LooksSlip(icon: String?, color: String?, onCancel: () -> Unit, onDone: (String?, String?) -> Unit) {
    var i by rememberSaveable { mutableStateOf(icon) }
    var c by rememberSaveable { mutableStateOf(color) }
    SlipFrame("looks-slip", "Icon and colour") {
        LooksChooser(i, c, { i = it }, { c = it })
        SlipButtons(onCancel = onCancel, confirm = "Done", confirmTag = "looks-done", onConfirm = { onDone(i, c) })
    }
}

/**
 * A note's status (More → Status…): the four labels as chips, the ones already used in other notes,
 * and a field for a label of the writer's own. Kept in the front matter as `status:`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatusSlip(current: String?, known: List<String>, onCancel: () -> Unit, onSet: (String?) -> Unit) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    var custom by rememberSaveable { mutableStateOf("") }
    val choices = (NoteStatus.BUILT_IN + known + listOfNotNull(current)).distinctBy { it.lowercase() }
    SlipFrame("status-slip", "Status") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs), modifier = Modifier.padding(end = s.sm)) {
            for (c in choices) RhyChip(
                selected = c.equals(current, ignoreCase = true), onClick = { onSet(c) },
                label = { Text(c, maxLines = 1) },
                leadingIcon = { Box(Modifier.size(8.dp).background(NoteStatus.tint(c).shade(pal), RhyShapes.pill)) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
        RhyTextField(
            value = custom, onValueChange = { custom = it.take(24) },
            label = { Text("Your own label") }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { NoteStatus.tidy(custom)?.let(onSet) }),
            modifier = Modifier.fillMaxWidth().padding(end = s.sm).testTag("status-custom"),
        )
        Text("Statuses show on the note's card. Search status:draft, or keep one as a smart folder.", style = Rhy.type.caption, color = pal.inkSoft, modifier = Modifier.padding(end = s.sm))
        SlipButtons(
            onCancel = onCancel,
            remove = if (current != null) ({ onSet(null) }) else null, removeLabel = "Clear status",
            confirm = "Use label", confirmTag = "status-use", enabled = NoteStatus.tidy(custom) != null,
            onConfirm = { NoteStatus.tidy(custom)?.let(onSet) },
        )
    }
}

/**
 * One note's appearance (More → Appearance…): its font, size and page width over the app's, shown
 * at once on the note behind the slip (each choice is applied as it is made, Done keeps it, Cancel
 * puts it back). Kept in the front matter (`font:`, `font-size:`, `width:`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceSlip(current: NoteAppearance, onChange: (NoteAppearance) -> Unit, onCancel: () -> Unit, onDone: () -> Unit) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    SlipFrame("appearance-slip", "Appearance of this note") {
        Text("Font", style = Rhy.type.meta, color = pal.inkSoft, modifier = Modifier.padding(top = s.xxs))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), modifier = Modifier.padding(end = s.sm)) {
            RhyChip(selected = current.font == null, onClick = { onChange(current.copy(font = null)) }, label = { Text("As the app", maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp))
            for (f in FontChoice.entries) RhyChip(
                selected = current.font == f, onClick = { onChange(current.copy(font = f)) },
                label = { Text(f.label, maxLines = 1, fontFamily = f.family()) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
        Text("Size", style = Rhy.type.meta, color = pal.inkSoft, modifier = Modifier.padding(top = s.xs))
        val size = current.sizePercent ?: 100
        val i = NoteAppearance.SIZES.indexOf(size).takeIf { it >= 0 } ?: NoteAppearance.SIZES.indexOf(100)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = s.sm)) {
            SizeStep("Smaller text", enabled = i > 0, scale = 0.75f) { onChange(current.copy(sizePercent = NoteAppearance.SIZES[(i - 1).coerceAtLeast(0)])) }
            Text("$size%", style = Rhy.type.figures, color = pal.ink, modifier = Modifier.weight(1f).testTag("appearance-size"), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            SizeStep("Larger text", enabled = i < NoteAppearance.SIZES.lastIndex, scale = 1.15f) { onChange(current.copy(sizePercent = NoteAppearance.SIZES[(i + 1).coerceAtMost(NoteAppearance.SIZES.lastIndex)])) }
        }
        Text("Page width", style = Rhy.type.meta, color = pal.inkSoft, modifier = Modifier.padding(top = s.xs))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), modifier = Modifier.padding(end = s.sm)) {
            for (w in PageWidth.entries) RhyChip(
                selected = (current.width ?: PageWidth.NORMAL) == w, onClick = { onChange(current.copy(width = w)) },
                label = { Text(w.label, maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp),
            )
        }
        Text("Only this note. Wide shows on wider screens.", style = Rhy.type.caption, color = pal.inkSoft, modifier = Modifier.padding(end = s.sm))
        SlipButtons(
            onCancel = onCancel,
            remove = if (!current.isDefault) ({ onChange(NoteAppearance.NONE) }) else null, removeLabel = "As the app",
            confirm = "Done", confirmTag = "appearance-done", onConfirm = onDone,
        )
    }
}

/** A step of the size: a 48 dp "A", small or large, in ink (faint when it can go no further). */
@Composable
private fun SizeStep(label: String, enabled: Boolean, scale: Float, onClick: () -> Unit) {
    val pal = Rhy.palette
    Box(
        Modifier.size(48.dp).clip(RhyShapes.control).clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text("A", style = Rhy.type.reading.copy(fontSize = Rhy.type.reading.fontSize * scale), color = if (enabled) pal.ink else pal.inkFaint, maxLines = 1) // faint-ok: a disabled control's glyph
    }
}

/** Naming a snapshot: the note as it is now ([versionId] null) or a kept version, given a name of the writer's. */
@Composable
internal fun SnapshotSlip(initial: String, naming: Boolean, onCancel: () -> Unit, onSave: (String) -> Unit) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    var name by rememberSaveable { mutableStateOf(initial) }
    val focus = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    SlipFrame("snapshot-slip", if (naming) "Name this version" else "Keep a snapshot") {
        RhyTextField(
            value = name, onValueChange = { name = it.take(60) },
            placeholder = { Text("Such as “before the big rewrite”", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onSave(name) }),
            modifier = Modifier.fillMaxWidth().padding(end = s.sm).focusRequester(focus).semantics { contentDescription = "Snapshot name" }.testTag("snapshot-name"),
        )
        Text(
            if (naming) "A named version is kept for good: it is never cleared away with older ones."
            else "The note as it is now, kept for good in Version history under this name.",
            style = Rhy.type.caption, color = pal.inkSoft, modifier = Modifier.padding(end = s.sm),
        )
        SlipButtons(onCancel = onCancel, confirm = if (naming) "Name it" else "Keep snapshot", confirmTag = "snapshot-save", enabled = name.isNotBlank(), onConfirm = { onSave(name) })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SlipButtons(
    onCancel: () -> Unit, confirm: String, confirmTag: String, onConfirm: () -> Unit, enabled: Boolean = true,
    remove: (() -> Unit)? = null, removeLabel: String = "",
) {
    val pal = Rhy.palette
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        if (remove != null) RhyTextButton(onClick = remove, contentColor = pal.ink) { Text(removeLabel, maxLines = 1, softWrap = false) }
        RhyTextButton(onClick = onCancel, contentColor = pal.ink) { Text("Cancel", maxLines = 1, softWrap = false) }
        RhyTextButton(onClick = onConfirm, enabled = enabled, modifier = Modifier.testTag(confirmTag)) { Text(confirm, maxLines = 1, softWrap = false) }
    }
}


/**
 * The note's More, its depth rows (after Remind me…): Favourite, Icon and colour…, Status…,
 * Appearance…, Keep a snapshot…, Archive. Not for a closed locked note (nothing to act on); a locked
 * note keeps no front matter in the clear, so it offers only Favourite and Archive.
 */
@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.DepthMenuItems(state: EditorState, onSlip: (DepthSlip) -> Unit, onFavorite: (Boolean) -> Unit, onArchive: (Boolean) -> Unit) {
    val note = state.note ?: return
    if (state.lockedClosed) return
    val p = Rhy.palette
    com.daffyderp.rhylotic.core.designsystem.RhyMenuItem(
        if (note.favorite) "Remove from favourites" else "Add to favourites", onClick = { onFavorite(!note.favorite) },
        leading = { Icon(if (note.favorite) RhyIcons.StarFilled else RhyIcons.Star, contentDescription = null, tint = if (note.favorite) p.gilt else p.inkSoft, modifier = Modifier.size(20.dp)) },
    )
    if (!state.isLocked) {
        com.daffyderp.rhylotic.core.designsystem.RhyMenuItem("Icon and colour…", onClick = { onSlip(DepthSlip.LOOKS) },
            leading = { Icon(RhyIcons.Palette, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) })
        com.daffyderp.rhylotic.core.designsystem.RhyMenuItem("Status…", onClick = { onSlip(DepthSlip.STATUS) },
            leading = { Icon(RhyIcons.Flag, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) })
        com.daffyderp.rhylotic.core.designsystem.RhyMenuItem("Appearance…", onClick = { onSlip(DepthSlip.APPEARANCE) },
            leading = { Icon(RhyIcons.TextSize, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) })
        com.daffyderp.rhylotic.core.designsystem.RhyMenuItem("Keep a snapshot…", onClick = { onSlip(DepthSlip.SNAPSHOT) },
            leading = { Icon(RhyIcons.History, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) })
    }
    com.daffyderp.rhylotic.core.designsystem.RhyMenuItem(if (note.archived) "Unarchive" else "Archive", onClick = { onArchive(!note.archived) },
        leading = { Icon(RhyIcons.Archive, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) })
}

/**
 * The open depth slip, under the bar. Front-matter changes are one edit each (Undo takes one out),
 * the cursor moving with its words. [onPreview] shows an appearance on the note while it is chosen.
 */
@Composable
internal fun DepthSlipHost(
    slip: DepthSlip, text: String, naming: com.daffyderp.rhylotic.core.model.NoteVersion?,
    knownStatuses: List<String>,
    onText: (String) -> Unit, onClose: () -> Unit,
    onPreview: (NoteAppearance?) -> Unit,
    onSnapshot: (String) -> Unit, onNameVersion: (Long, String) -> Unit,
) {
    androidx.activity.compose.BackHandler { onPreview(null); onClose() }
    when (slip) {
        DepthSlip.LOOKS -> {
            val looks = androidx.compose.runtime.remember { com.daffyderp.rhylotic.core.model.NoteLooks.read(text) }
            LooksSlip(looks.icon, looks.color, onCancel = onClose) { i, c ->
                var b = com.daffyderp.rhylotic.core.model.NoteLooks.setIcon(text, i)
                b = com.daffyderp.rhylotic.core.model.NoteLooks.setColor(b, c)
                if (b != text) onText(b)
                onClose()
            }
        }
        DepthSlip.STATUS -> {
            val current = androidx.compose.runtime.remember { com.daffyderp.rhylotic.core.model.NoteLooks.read(text).status }
            StatusSlip(current, knownStatuses, onCancel = onClose) { st ->
                val b = com.daffyderp.rhylotic.core.model.NoteLooks.setStatus(text, st)
                if (b != text) onText(b)
                onClose()
            }
        }
        DepthSlip.APPEARANCE -> {
            val start = androidx.compose.runtime.remember { com.daffyderp.rhylotic.core.model.NoteLooks.appearance(text) }
            var chosen by androidx.compose.runtime.remember { mutableStateOf(start) }
            AppearanceSlip(
                chosen,
                onChange = { chosen = it; onPreview(it) },
                onCancel = { onPreview(null); onClose() },
                onDone = {
                    val b = com.daffyderp.rhylotic.core.model.NoteLooks.setAppearance(text, chosen)
                    if (b != text) onText(b)
                    onPreview(null)
                    onClose()
                },
            )
        }
        DepthSlip.SNAPSHOT -> SnapshotSlip(
            initial = naming?.name.orEmpty(), naming = naming != null, onCancel = onClose,
            onSave = { name -> if (naming != null) onNameVersion(naming.id, name) else onSnapshot(name); onClose() },
        )
    }
}

/** A folder's icon and colour (its chip's long press → Icon and colour…), in a sheet over the list. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun FolderLooksSheet(folder: com.daffyderp.rhylotic.core.model.Folder, onDismiss: () -> Unit, onDone: (icon: String?, color: Int) -> Unit) {
    val s = Rhy.spacing
    var i by rememberSaveable { mutableStateOf(folder.icon) }
    var c by rememberSaveable { mutableStateOf(NoteTint.ofIndex(folder.color)?.key) }
    com.daffyderp.rhylotic.core.designsystem.RhySheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = s.gutter).padding(bottom = s.lg).verticalScroll(rememberScrollState()).testTag("folder-looks"), verticalArrangement = Arrangement.spacedBy(s.xs)) {
            Text(folder.name, style = Rhy.type.display.copy(fontSize = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp)), color = Rhy.palette.ink)
            LooksChooser(i, c, { i = it }, { c = it }, fallback = RhyIcons.Folder)
            SlipButtons(onCancel = onDismiss, confirm = "Done", confirmTag = "folder-looks-done", onConfirm = { onDone(i, NoteTint.of(c)?.index ?: 0) })
        }
    }
}

/** Every status label in use with how many notes wear it; picking one searches `status:` across all folders. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun StatusSheet(statuses: List<com.daffyderp.rhylotic.core.database.TagCount>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val s = Rhy.spacing
    val p = Rhy.palette
    com.daffyderp.rhylotic.core.designsystem.RhySheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = s.gutter).padding(bottom = s.xl).testTag("status-sheet")) {
            Text("Statuses", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = s.sm))
            if (statuses.isEmpty()) Text(
                "No statuses yet. Give a note one from its More → Status…: Idea, Draft, Revising, Done, or your own.",
                style = Rhy.type.caption, color = p.inkSoft,
            )
            for (t in statuses) Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Show notes with status ${t.tag}") { onPick(t.tag) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.daffyderp.rhylotic.core.designsystem.StatusPill(t.tag)
                Box(Modifier.weight(1f))
                Text(if (t.count == 1) "1 note" else "${t.count} notes", style = Rhy.type.meta, color = p.inkSoft)
            }
        }
    }
}

/** The search a status filter runs: `status:Draft`, quoted when the label has spaces. */
internal fun statusQuery(status: String) = "status:" + if (' ' in status) "\"$status\"" else status
