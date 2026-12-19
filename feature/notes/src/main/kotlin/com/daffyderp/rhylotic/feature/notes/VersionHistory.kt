package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyButton
import com.daffyderp.rhylotic.core.designsystem.RhyRule
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.model.NoteVersion
import com.daffyderp.rhylotic.core.model.VersionDiff
import com.daffyderp.rhylotic.core.model.VersionDiff.Kind
import java.text.DateFormat
import java.util.Date

/**
 * Version history: each kept version with how far it is from the text now; opening one shows the
 * differences paragraph by paragraph (words struck through were only in that version, underlined
 * words were written since), and any single paragraph can be put back, or the whole version.
 */
@Composable
fun VersionHistoryPanel(
    versions: List<NoteVersion>,
    current: String,
    onRestoreWhole: (NoteVersion) -> Unit,
    onRestoreParagraph: (VersionDiff.Restored) -> Unit,
    initiallyOpen: Long? = null,
) {
    val s = Rhy.spacing
    var openId by rememberSaveable { mutableStateOf(initiallyOpen) }
    val open = versions.firstOrNull { it.id == openId }
    Column(Modifier.padding(bottom = s.xl)) {
        if (open == null) VersionList(versions, current) { openId = it.id }
        else VersionCompare(open, current, onBack = { openId = null }, onRestoreWhole = { onRestoreWhole(open) }, onRestoreParagraph = onRestoreParagraph)
    }
}

private val stamp: DateFormat get() = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)

@Composable
private fun VersionList(versions: List<NoteVersion>, current: String, onOpen: (NoteVersion) -> Unit) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    Text("Version history", style = Rhy.type.display.copy(fontSize = 26.sp), color = pal.ink, modifier = Modifier.padding(horizontal = s.gutter).semantics { heading() })
    Text(
        if (versions.isEmpty()) "Earlier versions appear here as you write. One is kept every ten minutes of writing."
        else "Open a version to see what changed and put back a paragraph, or all of it.",
        style = Rhy.type.caption, color = pal.inkSoft, modifier = Modifier.padding(horizontal = s.gutter).padding(top = s.xxs, bottom = s.md),
    )
    if (versions.isEmpty()) return
    LazyColumn(Modifier.heightIn(max = 520.dp)) {
        items(versions, key = { it.id }) { v ->
            val sum = remember(v.body, current) { VersionDiff.summary(VersionDiff.diff(v.body, current)) }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClickLabel = "Compare with now") { onOpen(v) }
                    .padding(horizontal = s.gutter, vertical = s.sm).testTag("version-${v.id}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stamp.format(Date(v.savedAt)), style = Rhy.type.reading.copy(fontSize = 16.sp), color = pal.ink)
                    Text(describe(sum), style = Rhy.type.meta, color = if (sum.none) pal.inkFaint else pal.inkSoft)
                }
                Icon(RhyIcons.ChevronRight, contentDescription = null, tint = pal.inkFaint)
            }
            RhyRule(Modifier.padding(horizontal = s.gutter))
        }
    }
}

internal fun describe(sum: VersionDiff.Summary): String =
    if (sum.none) "Same as now"
    else listOfNotNull(
        sum.changed.takeIf { it > 0 }?.let { "$it changed" },
        sum.added.takeIf { it > 0 }?.let { "$it added since" },
        sum.removed.takeIf { it > 0 }?.let { "$it cut since" },
    ).joinToString(" · ")

@Composable
private fun VersionCompare(v: NoteVersion, current: String, onBack: () -> Unit, onRestoreWhole: () -> Unit, onRestoreParagraph: (VersionDiff.Restored) -> Unit) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    val chunks = remember(v.body, current) { VersionDiff.diff(v.body, current) }
    Row(Modifier.fillMaxWidth().padding(start = s.sm, end = s.gutter), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(RhyIcons.Back, contentDescription = "All versions") }
        Column(Modifier.weight(1f)) {
            Text(stamp.format(Date(v.savedAt)), style = Rhy.type.display.copy(fontSize = 22.sp), color = pal.ink, modifier = Modifier.semantics { heading() })
            Text(describe(VersionDiff.summary(chunks)), style = Rhy.type.meta, color = pal.inkSoft)
        }
    }
    Text(
        "Struck through: only in this version. Underlined: written since.",
        style = Rhy.type.caption, color = pal.inkSoft, modifier = Modifier.padding(horizontal = s.gutter).padding(top = s.xs, bottom = s.sm),
    )
    // Unchanged runs fold into one quiet line, so the eye goes straight to what changed.
    val rows = remember(chunks) { fold(chunks) }
    LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(s.sm)) {
        items(rows.size) { i ->
            when (val r = rows[i]) {
                is Row_.Unchanged -> Text(
                    if (r.count == 1) "· one paragraph unchanged ·" else "· ${r.count} paragraphs unchanged ·",
                    style = Rhy.type.caption, color = pal.inkFaint, modifier = Modifier.fillMaxWidth().padding(horizontal = s.gutter, vertical = s.xxs),
                )
                is Row_.Change -> ChangeCard(r.chunk) { VersionDiff.restore(current, r.chunk)?.let(onRestoreParagraph) }
            }
        }
    }
    if (chunks.any { it.kind != Kind.Same }) {
        RhyButton(onClick = onRestoreWhole, modifier = Modifier.fillMaxWidth().padding(horizontal = s.gutter).padding(top = s.md)) { Text("Restore the whole version") }
    }
}

private sealed interface Row_ {
    data class Unchanged(val count: Int) : Row_
    data class Change(val chunk: VersionDiff.Chunk) : Row_
}

private fun fold(chunks: List<VersionDiff.Chunk>): List<Row_> {
    val out = ArrayList<Row_>()
    var same = 0
    for (c in chunks) {
        if (c.kind == Kind.Same) { same++; continue }
        if (same > 0) { out += Row_.Unchanged(same); same = 0 }
        out += Row_.Change(c)
    }
    if (same > 0) out += Row_.Unchanged(same)
    return out
}

@Composable
private fun ChangeCard(c: VersionDiff.Chunk, onRestore: () -> Unit) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    val cut = SpanStyle(color = pal.danger, textDecoration = TextDecoration.LineThrough, background = pal.dangerWash)
    val added = SpanStyle(color = pal.accent, textDecoration = TextDecoration.Underline, background = pal.accentWash)
    val (label, action) = when (c.kind) {
        Kind.Changed -> "Changed" to "Put this paragraph back"
        Kind.Removed -> "Cut since" to "Put it back"
        else -> "Written since" to "Take it out"
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = s.gutter)
            .background(pal.raised, RhyShapes.control)
            .padding(start = s.md, end = s.md, top = s.sm)
            .testTag("change"),
    ) {
        Text(label, style = Rhy.type.overline, color = pal.inkSoft)
        val text = buildAnnotatedString {
            when (c.kind) {
                Kind.Changed -> VersionDiff.words(c.old!!.text, c.new!!.text).forEach { seg ->
                    when (seg.kind) {
                        Kind.Removed -> withStyle(cut) { append(seg.text) }
                        Kind.Added -> withStyle(added) { append(seg.text) }
                        else -> append(seg.text)
                    }
                }
                Kind.Removed -> withStyle(cut) { append(c.old!!.text) }
                else -> withStyle(added) { append(c.new!!.text) }
            }
        }
        Text(
            text, style = Rhy.type.reading.copy(fontSize = 16.sp), color = pal.ink, maxLines = 12,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = s.xxs).semantics {
                contentDescription = when (c.kind) {
                    Kind.Changed -> "Then: ${c.old!!.text}. Now: ${c.new!!.text}"
                    Kind.Removed -> "Only in this version: ${c.old!!.text}"
                    else -> "Written since: ${c.new!!.text}"
                }
            },
        )
        RhyTextButton(onClick = onRestore, modifier = Modifier.align(Alignment.End)) { Text(action) }
    }
}
