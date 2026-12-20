package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhySectionLabel
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.model.Markdown
import com.daffyderp.rhylotic.core.model.scan
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What a note's text says about itself: its length, its links out, the files it uses, its tags. */
data class NoteFacts(
    val words: Int,
    val characters: Int,
    /** Minutes to read at [READING_WPM], at least 1 for any words. */
    val readingMinutes: Int,
    val linksOut: List<String>,
    val attachmentIds: List<String>,
    val tags: List<String>,
) {
    companion object {
        const val READING_WPM = 230
        private val att = Regex("""att:([A-Za-z0-9._-]+)""")

        /** Worked out from the body (front matter left out of the counts) and the note's own tags. */
        fun of(body: String, explicitTags: List<String>): NoteFacts {
            val words = Markdown.wordCount(body)
            val text = body.removePrefix(Markdown.frontMatterBlock(body))
            return NoteFacts(
                words = words,
                characters = text.trim().length,
                readingMinutes = if (words == 0) 0 else maxOf(1, Math.round(words / READING_WPM.toDouble()).toInt()),
                linksOut = Markdown.wikiLinks(body),
                attachmentIds = att.scan(body).map { it.groupValues[1] }.filter { !it.endsWith(".strokes") }.distinct().toList(),
                tags = (explicitTags + Markdown.inlineTags(body)).distinctBy { it.lowercase() },
            )
        }
    }
}

/** An attachment as the info panel lists it. */
data class AttachmentRow(val id: String, val name: String, val mime: String, val size: Long)

/** What the panel needs from the library: where the note is, and its attachments by id. */
data class NoteWhereabouts(val folderPath: List<String>, val attachments: List<AttachmentRow>)

/** "1.2 MB", "340 KB", "812 bytes". */
internal fun sizeLabel(bytes: Long): String = when {
    bytes >= 1_000_000 -> String.format(Locale.ROOT, "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000 -> "${Math.round(bytes / 1_000.0)} KB"
    else -> "$bytes bytes"
}

private fun dateLabel(ms: Long): String =
    DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm", Locale.getDefault()).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

/**
 * The note info panel (More → Note info), a sheet as the outline and version history are: the
 * dates, where the note is and its tags, its length, then its links out and in, its attachments
 * and its versions, each under a section label; a link, a backlink or an attachment opens from its row.
 */
@Composable
fun NoteInfoPanel(
    title: String,
    createdAt: Long,
    updatedAt: Long,
    facts: NoteFacts,
    whereabouts: NoteWhereabouts?,
    backlinks: List<Pair<String, String>>,
    versions: Int,
    onOpenLink: (String) -> Unit,
    onOpenNote: (String) -> Unit,
    onOpenAttachment: (String) -> Unit,
    onVersions: () -> Unit,
    /** Readability, long sentences and most used words, in the Writing tools sheet. */
    onWritingTools: (() -> Unit)? = null,
) {
    val p = Rhy.palette
    val s = Rhy.spacing
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = s.gutter).padding(bottom = s.xxl).testTag("note-info")) {
        Text("Note info", style = MaterialTheme.typography.headlineSmall, color = p.ink, modifier = Modifier.semantics { heading() })
        Text(title.ifBlank { "Untitled" }, style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(top = 2.dp, bottom = s.md))
        Fact("Created", dateLabel(createdAt))
        Fact("Edited", dateLabel(updatedAt))
        Fact("Folder", whereabouts?.folderPath?.takeIf { it.isNotEmpty() }?.joinToString(" › ") ?: if (whereabouts == null) "…" else "Not in a folder")
        Fact("Tags", facts.tags.takeIf { it.isNotEmpty() }?.joinToString("  ") { "#$it" } ?: "None")
        Fact(
            "Length",
            "${"%,d".format(facts.words)} ${if (facts.words == 1) "word" else "words"} · ${"%,d".format(facts.characters)} characters · " +
                if (facts.readingMinutes == 0) "nothing to read yet" else "about ${facts.readingMinutes} min to read",
        )
        if (onWritingTools != null) RhyTextButton(onClick = onWritingTools, contentColor = p.ink, modifier = Modifier.offset(x = (-14).dp)) { Text("Readability and most used words") }

        Section("Links out", facts.linksOut.size)
        if (facts.linksOut.isEmpty()) None("No links to other notes.")
        for (t in facts.linksOut) LinkRow(t) { onOpenLink(t) }
        Section("Linked from", backlinks.size)
        if (backlinks.isEmpty()) None("No note links here yet.")
        for ((id, t) in backlinks) LinkRow(t) { onOpenNote(id) }
        Section("Attachments", facts.attachmentIds.size)
        if (facts.attachmentIds.isEmpty()) None("No pictures or files.")
        val rows = whereabouts?.attachments.orEmpty().associateBy { it.id }
        for (id in facts.attachmentIds) {
            val a = rows[id]
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Open") { onOpenAttachment(id) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (a?.mime?.startsWith("image/") == true) RhyIcons.Image else if (a?.mime?.startsWith("audio/") == true) RhyIcons.Mic else RhyIcons.Attach, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(a?.name ?: "Missing file", style = Rhy.type.reading.copy(fontSize = 16.sp, lineHeight = 22.sp), color = if (a == null) p.inkSoft else p.ink, modifier = Modifier.weight(1f))
                if (a != null) Text(sizeLabel(a.size).uppercase(), style = Rhy.type.meta, color = p.inkSoft, modifier = Modifier.padding(start = 8.dp))
            }
        }
        Section("Versions", versions)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (versions) { 0 -> "No saved versions yet."; 1 -> "1 saved version."; else -> "$versions saved versions." },
                style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.weight(1f),
            )
            if (versions > 0) RhyTextButton(onClick = onVersions, contentColor = p.ink) { Text("Version history") }
        }
    }
}

/** A fact: its name in small caps over its value, as a book's colophon sets them. */
@Composable
private fun Fact(label: String, value: String) {
    val p = Rhy.palette
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
        Text(label.uppercase(), style = Rhy.type.meta, color = p.inkSoft)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = p.ink, modifier = Modifier.padding(top = 1.dp))
    }
}

@Composable
private fun Section(label: String, count: Int) {
    Spacer(Modifier.height(Rhy.spacing.lg))
    RhySectionLabel(if (count > 0) "$label · $count" else label, Modifier.padding(bottom = 4.dp))
}

@Composable
private fun None(text: String) {
    Text(text, style = Rhy.type.caption, color = Rhy.palette.inkSoft, modifier = Modifier.padding(vertical = 6.dp))
}

@Composable
private fun LinkRow(title: String, onClick: () -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium.copy(fontStyle = FontStyle.Italic),
        color = Rhy.palette.accent,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(vertical = 12.dp),
    )
}
