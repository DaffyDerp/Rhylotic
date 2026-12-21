package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhySectionLabel
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhySheet
import com.daffyderp.rhylotic.core.designsystem.RhySwitch
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons

/** Everything a note's More options can do. The sheet says which are offered ([NoteActions.sections]). */
enum class NoteAction {
    PIN, FAVOURITE, SHARE, INFO,
    FIND_REPLACE, OUTLINE, RESEARCH, EDIT_TABLE, COMMENT_ON_SELECTION, COMMENTS, COPY_PARAGRAPH_LINK,
    WRITING_SESSION, END_WRITING_SESSION, WORD_GOAL, FOCUS_MODE, TYPEWRITER, FULL_SCREEN, DROP_CAP,
    LOOKS, STATUS, APPEARANCE, COVER, REMOVE_COVER,
    VERSION_HISTORY, SNAPSHOT,
    REMIND, WRITING_TOOLS, SHOW_IN_WEB, ATTACHMENTS, OPEN_BESIDE, SAVE_AS_TEMPLATE, LOCK, REMOVE_LOCK, ARCHIVE,
    TRASH,
}

/**
 * What the note is like as More options opens: the sheet offers only what can be done now (a closed
 * locked note never gets the sheet at all). Read once as it opens, never per keystroke.
 */
data class NoteActionsState(
    /** Write (not Read), with a note open. */
    val writing: Boolean,
    val reading: Boolean = !writing,
    val pinned: Boolean = false,
    val favourite: Boolean = false,
    val archived: Boolean = false,
    /** Locked, but open: no front matter in the clear, so no looks, goals or snapshots. */
    val locked: Boolean = false,
    val canShare: Boolean = true,
    val canResearch: Boolean = false,
    val showingResearch: Boolean = false,
    val sessionRunning: Boolean = false,
    val focusMode: Boolean = false,
    val typewriter: Boolean = false,
    val dropCap: Boolean = false,
    /** Words at the cursor or selected, so a comment has something to hold on to. */
    val commentable: Boolean = false,
    val canComment: Boolean = true,
    val openComments: Int = 0,
    val inTable: Boolean = false,
    val canLinkParagraph: Boolean = false,
    val hasCover: Boolean = false,
    val hasAttachments: Boolean = false,
    val isTemplate: Boolean = false,
    val canOpenBeside: Boolean = false,
)

/**
 * One row of the sheet; [checked] non-null makes it a switch (a top button: a checkbox). [on] marks a
 * top button whose label already flips (Pin/Unpin): drawn on, but read as a plain button.
 */
data class NoteActionRow(val action: NoteAction, val label: String, val icon: ImageVector, val checked: Boolean? = null, val danger: Boolean = false, val on: Boolean = false)

data class NoteActionSection(val title: String, val rows: List<NoteActionRow>)

/**
 * The note's More options (DESIGN.md §6 "Note actions sheet"), as data: four buttons on top (Pin,
 * Favourite, Share…, Note info), then the sections Write, Focus, Look, History and Note, then Move
 * to trash on its own. Pure, so the conditions are tested without drawing the sheet, and the Help
 * guides' "More options → Section → Row" paths are checked against it.
 */
object NoteActions {
    const val WRITE = "Write"
    const val FOCUS = "Focus"
    const val LOOK = "Look"
    const val HISTORY = "History"
    const val NOTE = "Note"

    /** The buttons along the top: the note's own state, one tap each. */
    fun top(s: NoteActionsState): List<NoteActionRow> = listOfNotNull(
        // Pin says what a tap does (Pin, or Unpin when pinned), its wash showing the note is pinned.
        NoteActionRow(NoteAction.PIN, if (s.pinned) "Unpin" else "Pin", RhyIcons.Pin, on = s.pinned),
        NoteActionRow(NoteAction.FAVOURITE, "Favourite", if (s.favourite) RhyIcons.StarFilled else RhyIcons.Star, checked = s.favourite),
        if (s.canShare) NoteActionRow(NoteAction.SHARE, "Share…", RhyIcons.Share) else null,
        NoteActionRow(NoteAction.INFO, "Note info", RhyIcons.Info),
    )

    fun sections(s: NoteActionsState): List<NoteActionSection> = listOf(
        NoteActionSection(WRITE, listOfNotNull(
            NoteActionRow(NoteAction.FIND_REPLACE, "Find and replace", RhyIcons.Search),
            if (s.writing) NoteActionRow(NoteAction.OUTLINE, "Outline", RhyIcons.List) else null,
            if (s.canResearch) NoteActionRow(NoteAction.RESEARCH, if (s.showingResearch) "Hide research" else "Research", RhyIcons.Book) else null,
            if (s.writing && s.inTable) NoteActionRow(NoteAction.EDIT_TABLE, "Edit table", RhyIcons.Table) else null,
            if (s.writing && s.canComment && s.commentable) NoteActionRow(NoteAction.COMMENT_ON_SELECTION, "Comment on selection", RhyIcons.Comment) else null,
            if (s.canComment) NoteActionRow(NoteAction.COMMENTS, if (s.openComments > 0) "Comments (${s.openComments})" else "Comments", RhyIcons.Quote) else null,
            if (s.writing && !s.locked && s.canLinkParagraph) NoteActionRow(NoteAction.COPY_PARAGRAPH_LINK, "Copy link to this paragraph", RhyIcons.Link) else null,
        )),
        NoteActionSection(FOCUS, listOfNotNull(
            if (s.sessionRunning) NoteActionRow(NoteAction.END_WRITING_SESSION, "End writing session", RhyIcons.Stop)
            else if (!s.locked) NoteActionRow(NoteAction.WRITING_SESSION, "Writing session…", RhyIcons.Clock) else null,
            if (!s.locked) NoteActionRow(NoteAction.WORD_GOAL, "Word goal…", RhyIcons.Sprout) else null,
            if (s.reading) null else NoteActionRow(NoteAction.FOCUS_MODE, "Focus mode", RhyIcons.Focus, checked = s.focusMode),
            if (s.reading) null else NoteActionRow(NoteAction.TYPEWRITER, "Typewriter scrolling", RhyIcons.Title, checked = s.typewriter),
            if (s.writing) NoteActionRow(NoteAction.FULL_SCREEN, "Full screen", RhyIcons.Expand) else null,
            if (s.reading) NoteActionRow(NoteAction.DROP_CAP, "Drop cap in Read", RhyIcons.Quill, checked = s.dropCap) else null,
        )),
        NoteActionSection(LOOK, listOfNotNull(
            if (!s.locked) NoteActionRow(NoteAction.LOOKS, "Icon and colour…", RhyIcons.Palette) else null,
            if (!s.locked) NoteActionRow(NoteAction.STATUS, "Status…", RhyIcons.Flag) else null,
            if (!s.locked) NoteActionRow(NoteAction.APPEARANCE, "Appearance…", RhyIcons.TextSize) else null,
            NoteActionRow(NoteAction.COVER, if (s.hasCover) "Change cover picture" else "Add cover picture", RhyIcons.Image),
            if (s.hasCover) NoteActionRow(NoteAction.REMOVE_COVER, "Remove cover picture", RhyIcons.Close) else null,
        )),
        NoteActionSection(HISTORY, listOfNotNull(
            NoteActionRow(NoteAction.VERSION_HISTORY, "Version history", RhyIcons.History),
            if (!s.locked) NoteActionRow(NoteAction.SNAPSHOT, "Keep a snapshot…", RhyIcons.BackupRestore) else null,
        )),
        NoteActionSection(NOTE, listOfNotNull(
            if (!s.locked) NoteActionRow(NoteAction.REMIND, "Remind me…", RhyIcons.Bell) else null,
            NoteActionRow(NoteAction.WRITING_TOOLS, "Writing tools", RhyIcons.Chart),
            NoteActionRow(NoteAction.SHOW_IN_WEB, "Show in Web", RhyIcons.Web),
            if (s.hasAttachments) NoteActionRow(NoteAction.ATTACHMENTS, "Attachments", RhyIcons.Attach) else null,
            if (s.canOpenBeside) NoteActionRow(NoteAction.OPEN_BESIDE, "Open beside…", RhyIcons.Board) else null,
            // Not for locked notes: a template is an ordinary note, so it would expose the text.
            if (!s.isTemplate && !s.locked) NoteActionRow(NoteAction.SAVE_AS_TEMPLATE, "Save as template", RhyIcons.Template) else null,
            if (s.locked) NoteActionRow(NoteAction.REMOVE_LOCK, "Remove lock", RhyIcons.Unlock) else NoteActionRow(NoteAction.LOCK, "Lock note…", RhyIcons.Lock),
            NoteActionRow(NoteAction.ARCHIVE, if (s.archived) "Unarchive" else "Archive", RhyIcons.Archive),
        )),
    ).filter { it.rows.isNotEmpty() }

    val trash = NoteActionRow(NoteAction.TRASH, "Move to trash", RhyIcons.Delete, danger = true)

    /** Every label each section can show, whatever the note is like: what Help may name. */
    val allLabels: Map<String, Set<String>> by lazy {
        val states = listOf(true, false).flatMap { w -> listOf(true, false).flatMap { on ->
            listOf(
                NoteActionsState(writing = w, locked = false, canResearch = true, showingResearch = on, sessionRunning = on, commentable = true, openComments = if (on) 2 else 0,
                    inTable = true, canLinkParagraph = true, hasCover = on, hasAttachments = true, canOpenBeside = true, archived = on, pinned = on, favourite = on),
                NoteActionsState(writing = w, locked = true, archived = on),
            )
        } }
        val out = linkedMapOf<String, MutableSet<String>>()
        for (st in states) {
            out.getOrPut("") { mutableSetOf() } += top(st).map { it.label } + trash.label
            for (sec in sections(st)) out.getOrPut(sec.title) { mutableSetOf() } += sec.rows.map { it.label.substringBefore(" (") }
        }
        out
    }
}

/**
 * The note's More options as a sheet: Pin (or Unpin), Favourite, Share… and Note info as four labelled buttons,
 * then small-caps sections of 48 dp rows, each with its icon (switches for the modes), then Move to
 * trash in the danger colour. Every row is one focus stop with its own words, for keyboards and
 * TalkBack; the sheet scrolls when the text is large.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun NoteActionsSheet(state: NoteActionsState, onAction: (NoteAction) -> Unit, onDismiss: () -> Unit) {
    val s = Rhy.spacing
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var acting by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    // The sheet goes down first, then the row acts: what it opens (another sheet, a slip, the picker)
    // never rises under a sheet still on screen. One row per opening, however fast the taps.
    val act: (NoteAction) -> Unit = { a ->
        if (!acting) {
            acting = true
            scope.launch { sheetState.hide() }.invokeOnCompletion { cause -> if (cause == null) onAction(a) }
        }
    }
    RhySheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = s.lg).testTag("note-actions")) {
            Row(Modifier.fillMaxWidth().padding(horizontal = s.sm), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (b in NoteActions.top(state)) TopAction(b, Modifier.weight(1f)) { act(b.action) }
            }
            for (sec in NoteActions.sections(state)) {
                RhySectionLabel(sec.title, Modifier.padding(start = s.gutter, end = s.gutter, top = s.md, bottom = s.xxs))
                for (r in sec.rows) ActionRow(r) { act(r.action) }
            }
            Spacer(Modifier.heightIn(min = s.md))
            ActionRow(NoteActions.trash) { act(NoteAction.TRASH) }
        }
    }
}

/**
 * One of the top buttons: its icon over its word, 72 dp tall. Pin and Favourite are toggles: on, the
 * button sits on the accent's wash with its icon in the accent (the star in gilt). Favourite is a
 * checkbox to TalkBack ("checked"); Pin says what a tap does, "Pin" or "Unpin". The words hold at 1.3× text so the four keep one row on a 360 dp phone at 2.0.
 */
@Composable
private fun TopAction(row: NoteActionRow, modifier: Modifier, onClick: () -> Unit) {
    val p = Rhy.palette
    val on = row.checked == true || row.on
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press = if (row.checked != null) Modifier.toggleable(on, interaction, indication = null, role = Role.Checkbox) { onClick() }
    else Modifier.clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
    Column(
        modifier.padding(horizontal = 2.dp).clip(RhyShapes.control)
            .background(when { on -> p.accentWash; pressed -> p.ink.copy(alpha = 0.08f); else -> Color.Transparent })
            .then(press)
            .heightIn(min = 72.dp).padding(vertical = 10.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val tint = when { row.action == NoteAction.FAVOURITE && on -> p.gilt; on -> p.accent; else -> p.ink }
        Icon(row.icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.heightIn(min = 6.dp))
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f))) {
            // As wide as the button, so the centred words are laid out in the width they are drawn in.
            Text(row.label, style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp), color = p.ink, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** A row: its icon in a 24 dp slot, its words in the label face, a switch at the end for a mode. */
@Composable
private fun ActionRow(row: NoteActionRow, onClick: () -> Unit) {
    val p = Rhy.palette
    val ink = if (row.danger) p.danger else p.ink
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press = if (row.checked != null) Modifier.toggleable(row.checked, interaction, indication = null, role = Role.Switch) { onClick() }
    else Modifier.clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .background(if (pressed) ink.copy(alpha = 0.08f) else Color.Transparent)
            .then(press)
            .padding(start = Rhy.spacing.gutter, end = Rhy.spacing.md, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            Icon(row.icon, contentDescription = null, tint = if (row.danger) p.danger else p.inkSoft, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(16.dp))
        Text(row.label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, lineHeight = 21.sp), color = ink, modifier = Modifier.weight(1f))
        if (row.checked != null) RhySwitch(checked = row.checked, onCheckedChange = null)
    }
}
