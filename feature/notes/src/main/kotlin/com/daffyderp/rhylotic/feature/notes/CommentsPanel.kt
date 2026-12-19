package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import com.daffyderp.rhylotic.core.designsystem.RhyRule
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.model.CommentAnchor
import com.daffyderp.rhylotic.core.model.NoteComment

/**
 * The note's margin comments: each with the words it is about and when it was written. Tapping one
 * goes to its words. A comment whose words were rewritten is kept, marked as detached. Resolved
 * comments fold away under their own heading.
 */
@Composable
fun CommentsPanel(
    comments: List<NoteComment>,
    text: String,
    onGoTo: (NoteComment, IntRange) -> Unit,
    onEdit: (NoteComment) -> Unit,
    onResolve: (NoteComment, Boolean) -> Unit,
    onDelete: (NoteComment) -> Unit,
    focus: Long? = null,
) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    val open = comments.filter { it.resolvedAt == null }
    val resolved = comments.filter { it.resolvedAt != null }
    var showResolved by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(bottom = s.xl)) {
        Text("Comments", style = Rhy.type.display.copy(fontSize = 26.sp), color = pal.ink, modifier = Modifier.padding(horizontal = s.gutter).semantics { heading() })
        Text(
            if (comments.isEmpty()) "Select words and choose Comment to leave a note in the margin. The text itself never changes."
            else "Notes in the margin. They never change the text, and travel with it in backups.",
            style = Rhy.type.caption, color = pal.inkSoft, modifier = Modifier.padding(horizontal = s.gutter).padding(top = s.xxs, bottom = s.md),
        )
        LazyColumn(Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(s.sm)) {
            items(open, key = { it.id }) { c -> CommentCard(c, text, focused = c.id == focus, onGoTo, onEdit, onResolve, onDelete) }
            if (resolved.isNotEmpty()) item {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { showResolved = !showResolved }.padding(horizontal = s.gutter),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Resolved · ${resolved.size}", style = Rhy.type.overline, color = pal.inkSoft, modifier = Modifier.weight(1f))
                    Text(if (showResolved) "Hide" else "Show", style = Rhy.type.meta, color = pal.inkSoft)
                }
            }
            if (showResolved) items(resolved, key = { it.id }) { c -> CommentCard(c, text, focused = false, onGoTo, onEdit, onResolve, onDelete) }
        }
    }
}

@Composable
private fun CommentCard(
    c: NoteComment, text: String, focused: Boolean,
    onGoTo: (NoteComment, IntRange) -> Unit, onEdit: (NoteComment) -> Unit, onResolve: (NoteComment, Boolean) -> Unit, onDelete: (NoteComment) -> Unit,
) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    val at = CommentAnchor.locate(text, c.quote, c.start)
    val done = c.resolvedAt != null
    Column(
        Modifier.fillMaxWidth().padding(horizontal = s.gutter)
            .background(if (focused) pal.giltWash else pal.raised, RhyShapes.control)
            .clickable(enabled = at != null, onClickLabel = "Go to these words") { at?.let { onGoTo(c, it) } }
            .padding(start = s.md, end = s.xs, top = s.sm)
            .testTag("comment-${c.id}"),
    ) {
        // The words it is about, as a pencilled quotation with a gilt rule beside it.
        Row(Modifier.padding(end = s.sm)) {
            Box(Modifier.width(2.dp).heightIn(min = 18.dp).background(if (at == null) pal.inkFaint else pal.gilt, RhyShapes.pill))
            Text(
                c.quote, style = Rhy.type.reading.copy(fontSize = 14.sp, fontStyle = FontStyle.Italic, textDecoration = if (at == null) TextDecoration.LineThrough else null),
                color = pal.inkSoft, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = s.sm),
            )
        }
        if (at == null) Text("These words have changed; the comment is kept.", style = Rhy.type.caption, color = pal.inkSoft, modifier = Modifier.padding(top = s.xxs))
        Text(c.body, style = Rhy.type.reading.copy(fontSize = 16.sp), color = if (done) pal.inkSoft else pal.ink, modifier = Modifier.padding(top = s.xs, end = s.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(relativeTime(c.createdAt), style = Rhy.type.meta, color = pal.inkSoft, modifier = Modifier.weight(1f))
            RhyTextButton(onClick = { onEdit(c) }, contentColor = pal.ink) { Text("Edit") }
            RhyTextButton(onClick = { onResolve(c, !done) }, contentColor = pal.ink) { Text(if (done) "Reopen" else "Resolve") }
            RhyTextButton(onClick = { onDelete(c) }, contentColor = pal.danger, modifier = Modifier.semantics { contentDescription = "Delete comment" }) { Text("Delete") }
        }
    }
}

/**
 * Writing or editing a comment, on a slip under the top bar in the same window as the text (no
 * dialog over it), so the words being commented on stay in view: the quote, the field, Cancel and Save.
 */
@Composable
fun CommentSlip(quote: String, initial: String, onCancel: () -> Unit, onSave: (String) -> Unit) {
    var body by rememberSaveable(quote) { mutableStateOf(initial) }
    val pal = Rhy.palette
    val s = Rhy.spacing
    val focus = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = s.md, vertical = s.xs)
            .com_raised(pal)
            .padding(start = s.md, end = s.xs, top = s.sm)
            .testTag("comment-slip"),
    ) {
        Text(if (initial.isEmpty()) "Comment" else "Edit comment", style = Rhy.type.overline, color = pal.inkSoft)
        Row(Modifier.padding(top = s.xxs, end = s.sm)) {
            Box(Modifier.width(2.dp).heightIn(min = 18.dp).background(pal.gilt, RhyShapes.pill))
            Text("“$quote”", style = Rhy.type.reading.copy(fontSize = 14.sp, fontStyle = FontStyle.Italic), color = pal.inkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = s.sm))
        }
        RhyTextField(
            value = body, onValueChange = { body = it }, placeholder = { Text("Your note in the margin") }, minLines = 2, maxLines = 6,
            modifier = Modifier.fillMaxWidth().padding(top = s.sm, end = s.sm).focusRequester(focus).semantics { contentDescription = "Your note in the margin" },
        )
        Row(Modifier.align(Alignment.End)) {
            RhyTextButton(onClick = onCancel, contentColor = pal.ink) { Text("Cancel") }
            RhyTextButton(onClick = { onSave(body) }, enabled = body.isNotBlank()) { Text("Save") }
        }
    }
}

private fun Modifier.com_raised(pal: com.daffyderp.rhylotic.core.designsystem.RhyPalette): Modifier =
    this.raisedSurface(pal, RhyShapes.control).clip(RhyShapes.control)
