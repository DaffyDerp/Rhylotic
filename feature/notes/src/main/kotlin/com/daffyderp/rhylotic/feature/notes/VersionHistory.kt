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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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

/**
 * Version history: each kept version with how far it is from the text now; opening one shows the
 * differences paragraph by paragraph (words struck through in danger were only in that version,
 * words underlined in forest were written since), and any single paragraph can be put back, or the whole version.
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

/** A formatter for the best pattern for [skeleton] in [locale] (its own order and clock), or for [fallback]. */
private fun localPattern(locale: java.util.Locale, skeleton: String, fallback: String): java.time.format.DateTimeFormatter =
    runCatching { java.time.format.DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton), locale) }.getOrNull()
        ?: java.time.format.DateTimeFormatter.ofPattern(fallback, locale)

/**
 * When a version was kept, for the list: "Dec 18, 5:20 PM" in the person's own date and clock
 * order ("18 Dec, 17:20" elsewhere), with the year only when it isn't this year.
 */
internal fun versionStamp(
    at: Long,
    now: Long = System.currentTimeMillis(),
    zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
    locale: java.util.Locale = java.util.Locale.getDefault(),
): String {
    val time = java.time.Instant.ofEpochMilli(at).atZone(zone)
    val thisYear = java.time.Instant.ofEpochMilli(now).atZone(zone).year == time.year
    val pattern = if (thisYear) localPattern(locale, "MMMdjmm", "MMM d, h:mm a") else localPattern(locale, "yMMMdjmm", "MMM d, y, h:mm a")
    return pattern.format(time)
}

/**
 * The compare header's title, short enough for one line at the largest text: "Dec 18, 5:20 PM"
 * this year; from another year, "Dec 18, 2025" with the time ("5:20 PM") given separately for
 * the line under it.
 */
internal fun versionTitle(
    at: Long,
    now: Long = System.currentTimeMillis(),
    zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
    locale: java.util.Locale = java.util.Locale.getDefault(),
): Pair<String, String?> {
    val time = java.time.Instant.ofEpochMilli(at).atZone(zone)
    if (java.time.Instant.ofEpochMilli(now).atZone(zone).year == time.year) return versionStamp(at, now, zone, locale) to null
    fun fmt(skeleton: String, fallback: String) = localPattern(locale, skeleton, fallback).format(time)
    return fmt("yMMMd", "MMM d, y") to fmt("jmm", "h:mm a")
}

/** Binds a number to its word, and the dot to the part before it, so a summary wraps only after a dot. */
private const val NBSP = '\u00A0'

/** How a version differs from now, by paragraph: "1 paragraph added", "2 paragraphs changed · 1 cut". */
internal fun describe(sum: VersionDiff.Summary): String {
    if (sum.none) return "Same as now"
    val parts = listOf(sum.changed to "changed", sum.added to "added", sum.removed to "cut").filter { it.first > 0 }
    return parts.mapIndexed { i, (n, what) -> if (i == 0) "$n$NBSP${if (n == 1) "paragraph" else "paragraphs"} $what" else "$n$NBSP$what" }.joinToString("$NBSP· ")
}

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
                    Text(versionStamp(v.savedAt), style = Rhy.type.reading.copy(fontSize = 16.sp), color = pal.ink)
                    Text(describe(sum), style = Rhy.type.meta, color = pal.inkSoft)
                }
                Icon(RhyIcons.ChevronRight, contentDescription = null, tint = pal.inkFaint)
            }
            RhyRule(Modifier.padding(horizontal = s.gutter))
        }
    }
}

@Composable
private fun VersionCompare(v: NoteVersion, current: String, onBack: () -> Unit, onRestoreWhole: () -> Unit, onRestoreParagraph: (VersionDiff.Restored) -> Unit) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    val chunks = remember(v.body, current) { VersionDiff.diff(v.body, current) }
    // The arrow sits by the date's first line, however many lines large text makes of it.
    Row(Modifier.fillMaxWidth().padding(start = s.sm, end = s.gutter), verticalAlignment = Alignment.Top) {
        IconButton(onClick = onBack) { Icon(RhyIcons.Back, contentDescription = "All versions") }
        Column(Modifier.weight(1f).heightIn(min = 48.dp), verticalArrangement = Arrangement.Center) {
            val (title, time) = remember(v.savedAt) { versionTitle(v.savedAt) }
            Text(title, style = Rhy.type.display.copy(fontSize = 22.sp), color = pal.ink, modifier = Modifier.semantics { heading() })
            Text(listOfNotNull(time, describe(VersionDiff.summary(chunks))).joinToString("$NBSP· "), style = Rhy.type.meta, color = pal.inkSoft)
        }
    }
    Text(
        "Struck through: only in this version. Underlined: written since.",
        style = Rhy.type.caption, color = pal.inkSoft, modifier = Modifier.padding(horizontal = s.gutter).padding(top = s.xs, bottom = s.sm),
    )
    // Unchanged runs fold into one quiet line, so the eye goes straight to what changed.
    val rows = remember(chunks) { fold(chunks) }
    // The list's foot fades while more lies below, so the last card never looks cut off by the button.
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyColumn(
        Modifier.heightIn(max = 440.dp).fadeFootWhenMore(list),
        state = list,
        verticalArrangement = Arrangement.spacedBy(s.sm),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = s.md),
    ) {
        items(rows.size) { i ->
            when (val r = rows[i]) {
                is Row_.Unchanged -> Text(
                    if (r.count == 1) "· one paragraph unchanged ·" else "· ${r.count} paragraphs unchanged ·",
                    style = Rhy.type.caption, color = pal.inkSoft, modifier = Modifier.fillMaxWidth().padding(horizontal = s.gutter, vertical = s.xxs),
                )
                is Row_.Change -> ChangeCard(r.chunk) { VersionDiff.restore(current, r.chunk)?.let(onRestoreParagraph) }
            }
        }
    }
    if (chunks.any { it.kind != Kind.Same }) {
        RhyButton(onClick = onRestoreWhole, modifier = Modifier.fillMaxWidth().padding(horizontal = s.gutter).padding(top = s.md)) { Text("Restore the whole version") }
    }
}

/** Fades the bottom of a list to nothing while it can scroll further (whatever lies behind it). */
private fun Modifier.fadeFootWhenMore(list: androidx.compose.foundation.lazy.LazyListState): Modifier =
    graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (list.canScrollForward) {
                val h = 48.dp.toPx().coerceAtMost(size.height / 3)
                drawRect(
                    androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - h, endY = size.height),
                    topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - h), size = androidx.compose.ui.geometry.Size(size.width, h),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                )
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
    // Cut: struck through in danger. Written since: underlined in forest, a colour of its own (in
    // Paper the accent is a red too close to danger to tell apart).
    val cut = SpanStyle(color = pal.danger, textDecoration = TextDecoration.LineThrough, background = pal.dangerWash)
    val added = SpanStyle(color = pal.forest, textDecoration = TextDecoration.Underline, background = pal.forestWash)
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
