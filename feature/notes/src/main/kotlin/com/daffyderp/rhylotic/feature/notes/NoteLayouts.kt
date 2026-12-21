package com.daffyderp.rhylotic.feature.notes

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyDropdownMenu
import com.daffyderp.rhylotic.core.designsystem.RhyMenuItem
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.imageFilter
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.model.NoteSort
import com.daffyderp.rhylotic.core.model.NoteSummary
import com.daffyderp.rhylotic.core.model.NoteView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Above the notes: how they are ordered and laid out, said in words ("Sort  Last edited ⌄" and
 * "View  List ⌄"), in ink rather than the accent. Each opens its choices; both are remembered for
 * this folder (or tag, or All notes). At the largest text the two stack.
 */
@Composable
internal fun ArrangeRow(sort: NoteSort, sorts: List<NoteSort>, view: NoteView, onSort: (NoteSort) -> Unit, onView: (NoteView) -> Unit, enabled: Boolean = true, lead: (@Composable () -> Unit)? = null) {
    val s = Rhy.spacing
    val stacked = LocalDensity.current.fontScale >= 1.6f
    // Under the home, NOTES leads the row: the picks then say only their choice beside their glyph
    // ("≡ Last edited ⌄", "☰ List ⌄"; TalkBack still hears "Sort" and "View"), so the three fit one line.
    val words = lead == null
    val sortPick: @Composable () -> Unit = { ArrangePick("Sort", RhyIcons.Sort, sort.label, sorts.map { it.label to (it == sort) }, enabled = enabled, showWhat = words) { i -> onSort(sorts[i]) } }
    val viewPick: @Composable () -> Unit = {
        ArrangePick("View", if (view == NoteView.CARDS) RhyIcons.Board else RhyIcons.List, view.label, NoteView.entries.map { it.label to (it == view) }, testTag = "view-pick", enabled = enabled, showWhat = words) { i -> onView(NoteView.entries[i]) }
    }
    Box(Modifier.fillMaxWidth().padding(start = s.gutter - 14.dp, end = s.gutter - 14.dp, top = s.xxs)) {
        if (stacked) Column { lead?.invoke(); sortPick(); viewPick() }
        // The notes' head leads the row when all three fit whole; otherwise it takes its own line
        // above Sort and View (never squeezing "Last edited" into "Last edite").
        else androidx.compose.ui.layout.Layout(contents = listOf(lead ?: {}, sortPick, viewPick)) { (leadM, sortM, viewM), c ->
            val loose = c.copy(minWidth = 0, minHeight = 0)
            val l = leadM.firstOrNull()?.measure(loose)
            val v = viewM.first().measure(loose)
            val sortWhole = sortM.first().maxIntrinsicWidth(c.maxHeight.coerceAtMost(10_000))
            val oneLine = (l?.width ?: 0) + sortWhole + v.width <= c.maxWidth
            val sp = sortM.first().measure(loose.copy(maxWidth = (c.maxWidth - v.width - if (oneLine) (l?.width ?: 0) else 0).coerceAtLeast(0)))
            val rowH = maxOf(sp.height, v.height, if (oneLine) l?.height ?: 0 else 0)
            val top = if (oneLine || l == null) 0 else l.height
            layout(c.maxWidth, top + rowH) {
                if (l != null) {
                    if (oneLine) l.place(0, (rowH - l.height) / 2) else l.place(0, 0)
                }
                val sx = if (oneLine) l?.width ?: 0 else 0
                sp.place(sx, top + (rowH - sp.height) / 2)
                v.place(c.maxWidth - v.width, top + (rowH - v.height) / 2)
            }
        }
    }
}

@Composable
private fun ArrangePick(what: String, icon: androidx.compose.ui.graphics.vector.ImageVector, current: String, choices: List<Pair<String, Boolean>>, testTag: String? = null, enabled: Boolean = true, showWhat: Boolean = true, onPick: (Int) -> Unit) {
    val p = Rhy.palette
    var menu by remember { mutableStateOf(false) }
    // Resting (faded, not tappable) while notes are chosen.
    Box(if (enabled) Modifier else Modifier.graphicsLayer { alpha = 0.45f }) {
        RhyTextButton(onClick = { menu = true }, enabled = enabled, contentColor = p.inkSoft, modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier) {
            Icon(icon, contentDescription = if (showWhat) null else what, tint = p.inkSoft, modifier = Modifier.size(18.dp))
            if (showWhat) Text(what, color = p.inkSoft, maxLines = 1, softWrap = false)
            Text(current, color = p.ink, maxLines = 1, softWrap = false)
            Icon(RhyIcons.ChevronDown, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(16.dp))
        }
        RhyDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            choices.forEachIndexed { i, (label, on) -> RhyMenuItem(label, selected = on, onClick = { menu = false; onPick(i) }) }
        }
    }
}

/** What a note's card or row does with a tap and a long press, the same in every view. */
internal class NoteGestures(
    val selecting: Boolean,
    val selected: Boolean,
    val onOpen: () -> Unit,
    val onSelect: () -> Unit,
    val onPin: () -> Unit,
    val onDuplicate: () -> Unit,
    val onTrash: () -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.noteGestures(note: NoteSummary, g: NoteGestures): Modifier = this
    .combinedClickable(
        onClick = if (g.selecting) g.onSelect else g.onOpen,
        onLongClick = g.onSelect,
        onClickLabel = if (g.selecting) (if (g.selected) "Unselect" else "Select") else null,
        onLongClickLabel = if (g.selecting) null else "Select",
    )
    .semantics {
        if (g.selecting) stateDescription = if (g.selected) "Selected" else "Not selected"
        customActions = listOf(
            CustomAccessibilityAction(if (g.selected) "Unselect" else "Select") { g.onSelect(); true },
            CustomAccessibilityAction(if (note.pinned) "Unpin" else "Pin") { g.onPin(); true },
            CustomAccessibilityAction("Duplicate") { g.onDuplicate(); true },
            CustomAccessibilityAction("Move to trash") { g.onTrash(); true },
        )
    }

/** The selection mark: a ring, filled with a tick when chosen. */
@Composable
private fun ChooseMark(selected: Boolean, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    Icon(if (selected) RhyIcons.CheckCircle else RhyIcons.Circle, contentDescription = null, tint = if (selected) p.accent else p.inkSoft, modifier = modifier.size(22.dp))
}

/**
 * Compact: one line a note, its title and when, ruled like an index; pinned notes carry a small
 * gilt pin. Many more notes fit on a screen than as cards.
 */
@Composable
internal fun CompactNoteRow(note: NoteSummary, title: androidx.compose.ui.text.AnnotatedString, folderName: String?, g: NoteGestures, modifier: Modifier = Modifier) {
    val s = Rhy.spacing
    val p = Rhy.palette
    Column(modifier.fillMaxWidth().testTag("compact-${note.id}")) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .background(if (g.selected) p.accentWash else androidx.compose.ui.graphics.Color.Transparent)
                .noteGestures(note, g)
                .padding(horizontal = s.gutter, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(s.sm),
        ) {
            if (g.selecting) ChooseMark(g.selected)
            if (note.pinned) Icon(RhyIcons.Pin, contentDescription = "Pinned", tint = p.gilt, modifier = Modifier.size(16.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (folderName != null) Text(folderName, style = Rhy.type.meta, color = p.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 110.dp))
            Text(shortWhen(note.updatedAt), style = Rhy.type.meta, color = p.inkSoft, maxLines = 1, softWrap = false)
        }
        Box(Modifier.padding(start = s.gutter).fillMaxWidth().heightIn(min = 1.dp, max = 1.dp).background(p.inkFaint.copy(alpha = 0.25f))) // faint-ok: a rule
    }
}

/**
 * Cards: a grid of small pages, each with its picture (the note's cover, or else its first
 * picture) above the title, or the opening words when it has none.
 */
@Composable
internal fun NoteTile(
    note: NoteSummary,
    title: androidx.compose.ui.text.AnnotatedString,
    preview: androidx.compose.ui.text.AnnotatedString,
    picture: String?,
    loadPicture: (suspend (String, Int) -> Bitmap?)?,
    g: NoteGestures,
    modifier: Modifier = Modifier,
) {
    val p = Rhy.palette
    val px = with(LocalDensity.current) { 220.dp.roundToPx() }
    val bitmap by produceState<Bitmap?>(null, picture, loadPicture) {
        value = if (picture == null || loadPicture == null) null else withContext(Dispatchers.IO) { runCatching { loadPicture(picture, px) }.getOrNull() }
    }
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth()
                .raisedSurface(p, RhyShapes.card, color = if (g.selected) p.accentWash else p.raised)
                .clip(RhyShapes.card)
                .noteGestures(note, g)
                .testTag("tile-${note.id}"),
        ) {
            val b = bitmap
            if (b != null) Image(
                b.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, colorFilter = p.imageFilter(),
                modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).background(p.sunken).testTag("tile-picture-${note.id}"),
            )
            Column(Modifier.padding(start = 14.dp, end = if (note.pinned) 26.dp else 14.dp, top = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (b == null && preview.isNotEmpty()) Text(preview, style = MaterialTheme.typography.bodySmall, color = p.inkSoft, maxLines = 5, overflow = TextOverflow.Ellipsis)
                Text(shortWhen(note.updatedAt), style = Rhy.type.meta, color = p.inkSoft, maxLines = 1)
            }
        }
        if (g.selecting) ChooseMark(g.selected, Modifier.align(Alignment.TopStart).padding(8.dp).background(p.raised, androidx.compose.foundation.shape.CircleShape))
        if (note.pinned) PinRibbon(Modifier.align(Alignment.TopEnd).padding(end = 10.dp))
    }
}

/** How many cards across: two on a phone, more as the window widens (at least 170 dp each). */
internal fun tileColumns(widthDp: Int): Int = (widthDp / 170).coerceIn(2, 5)

/** "now", "5m ago", "3h ago", "2d ago", or the date. */
private fun shortWhen(at: Long): String = relativeTime(at).let { if (it == "now" || it.first().isLetter()) it else if (it.last().isLetter() && it.length <= 4) "$it ago" else it }
