package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    /** Names a kept version (a named one is never pruned); null where versions can't be named. */
    onName: ((NoteVersion) -> Unit)? = null,
    /** Keeps the note as it is now as a named snapshot. */
    onSnapshot: (() -> Unit)? = null,
) {
    val s = Rhy.spacing
    var openId by rememberSaveable { mutableStateOf(initiallyOpen) }
    val open = versions.firstOrNull { it.id == openId }
    // Each version's differences from the text as it is now, worked out once (off the main thread)
    // and shared by the list and the compare view.
    val diffs = remember(current) { HashMap<NoteVersion, Diffed>() }
    // The list (or the compare's cards) takes the room left between the header and the button, so
    // the button stays on screen at any text size and a tall screen is used to its foot.
    Column(Modifier.padding(bottom = s.xl)) {
        if (open == null) VersionList(versions, current, diffs, onSnapshot) { openId = it.id }
        else VersionCompare(open, current, diffs, onBack = { openId = null }, onRestoreWhole = { onRestoreWhole(open) }, onRestoreParagraph = onRestoreParagraph, onName = onName?.let { f -> { f(open) } })
    }
}

/** A version's differences from [against], the text they were worked out on. */
private class Diffed(val against: String, val chunks: List<VersionDiff.Chunk>) {
    val summary = VersionDiff.summary(chunks)
}

/**
 * [v]'s differences from [current]: worked out on [Dispatchers.Default], since pairing the
 * paragraphs of a rewritten chapter can take a while; null until the first result is in. After
 * [current] changes, the last result stays until the new one arrives (check [Diffed.against]).
 * Previews and screenshots work it out at once.
 */
@Composable
private fun rememberDiff(v: NoteVersion, current: String, cache: MutableMap<NoteVersion, Diffed>): Diffed? {
    if (androidx.compose.ui.platform.LocalInspectionMode.current) return remember(v, current) { cache.getOrPut(v) { Diffed(current, VersionDiff.diff(v.body, current)) } }
    val known = cache[v]
    val state = produceState(known, v, current) {
        cache[v]?.let { value = it; return@produceState }
        val d = withContext(Dispatchers.Default) { Diffed(current, VersionDiff.diff(v.body, current)) }
        cache[v] = d
        value = d
    }
    return state.value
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

/** Binds the words of one part of a summary together, so a line breaks only between parts. */
private const val NBSP = '\u00A0'

/**
 * How a version differs from now, by paragraph, in parts that each hold together: ["1 paragraph
 * added"], ["2 paragraphs changed", "1 cut"], or ["Same as now"]. Drawn with [VersionMeta].
 */
internal fun describeParts(sum: VersionDiff.Summary): List<String> {
    if (sum.none) return listOf("Same${NBSP}as${NBSP}now")
    val parts = listOf(sum.changed to "changed", sum.added to "added", sum.removed to "cut").filter { it.first > 0 }
    return parts.mapIndexed { i, (n, what) -> if (i == 0) "$n$NBSP${if (n == 1) "paragraph" else "paragraphs"}$NBSP$what" else "$n$NBSP$what" }
}

/**
 * A summary line set the way the editor's meta line is ([wrapMeta]): parts joined by a dot while
 * they fit, and a line break in place of the dot where they don't, so no line starts or ends on a
 * "·" and no part is split.
 */
@Composable
private fun VersionMeta(parts: List<String>, color: Color, modifier: Modifier = Modifier, tag: String? = null) {
    val style = Rhy.type.meta
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        val max = constraints.maxWidth
        val text = remember(parts, max, style, measurer) {
            fun width(t: String) = measurer.measure(t, style, softWrap = false, maxLines = 1).size.width
            // A part too wide for a line even alone may break between its words, never inside one.
            wrapMeta(parts, max, ::width).split('\n').joinToString("\n") { if (width(it) > max) it.replace(NBSP, ' ') else it }
        }
        Text(text, style = style, color = color, modifier = if (tag != null) Modifier.testTag(tag) else Modifier)
    }
}

@Composable
private fun ColumnScope.VersionList(versions: List<NoteVersion>, current: String, diffs: MutableMap<NoteVersion, Diffed>, onSnapshot: (() -> Unit)?, onOpen: (NoteVersion) -> Unit) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    Text("Version history", style = Rhy.type.display.copy(fontSize = 26.sp), color = pal.ink, modifier = Modifier.padding(horizontal = s.gutter).semantics { heading() })
    Text(
        if (versions.isEmpty()) "Earlier versions appear here as you write. One is kept every ten minutes of writing."
        else "Open a version to see what changed and put back a paragraph, or all of it.",
        style = Rhy.type.caption, color = pal.inkSoft, modifier = Modifier.padding(horizontal = s.gutter).padding(top = s.xxs, bottom = if (onSnapshot != null) 0.dp else s.md),
    )
    // A snapshot of the note as it is now, named: kept for good (the ten-minute ones are pruned past fifty).
    if (onSnapshot != null) RhyTextButton(onClick = onSnapshot, contentColor = pal.ink, modifier = Modifier.padding(horizontal = s.gutter - 14.dp).padding(bottom = s.xs).testTag("version-snapshot")) {
        Icon(RhyIcons.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
        Text("Keep a snapshot of now…", modifier = Modifier.padding(start = s.xs))
    }
    if (versions.isEmpty()) return
    LazyColumn(Modifier.weight(1f, fill = false)) {
        items(versions, key = { it.id }) { v ->
            val d = rememberDiff(v, current, diffs)
            // The chevron sits by the date, so the summary under it has the row's whole width
            // (at the largest text "2 paragraphs changed" needs all of it).
            Column(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClickLabel = "Compare with now") { onOpen(v) }
                    .padding(horizontal = s.gutter, vertical = s.sm).testTag("version-${v.id}"),
                verticalArrangement = Arrangement.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // A named snapshot leads with its name (a small flag beside it), the date under it.
                    if (v.name != null) Icon(RhyIcons.Flag, contentDescription = "Named snapshot", tint = pal.gilt, modifier = Modifier.padding(end = s.xs).size(16.dp))
                    Text(v.name ?: versionStamp(v.savedAt), style = Rhy.type.reading.copy(fontSize = 16.sp, fontWeight = if (v.name != null) androidx.compose.ui.text.font.FontWeight.Medium else null), color = pal.ink, modifier = Modifier.weight(1f))
                    Icon(RhyIcons.ChevronRight, contentDescription = null, tint = pal.inkFaint)
                }
                if (v.name != null) Text(versionStamp(v.savedAt) + " · kept for good", style = Rhy.type.meta, color = pal.inkSoft)
                // Until it's worked out, a quiet line holds the row's height.
                if (d == null) Text("Comparing\u2026", style = Rhy.type.meta, color = pal.inkSoft)
                else VersionMeta(describeParts(d.summary), pal.inkSoft, tag = "version-summary-${v.id}")
            }
            RhyRule(Modifier.padding(horizontal = s.gutter))
        }
    }
}

@Composable
private fun ColumnScope.VersionCompare(
    v: NoteVersion, current: String, diffs: MutableMap<NoteVersion, Diffed>,
    onBack: () -> Unit, onRestoreWhole: () -> Unit, onRestoreParagraph: (VersionDiff.Restored) -> Unit,
    onName: (() -> Unit)? = null,
) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    val d = rememberDiff(v, current, diffs)
    // The back arrow and the date stay put; the summary and the key scroll away with the cards, so
    // at the largest text the cards still get most of the sheet.
    // The arrow sits by the date's first line, however many lines large text makes of it.
    val (title, time) = remember(v.savedAt) { versionTitle(v.savedAt) }
    Row(Modifier.fillMaxWidth().padding(start = s.sm, end = s.gutter), verticalAlignment = Alignment.Top) {
        IconButton(onClick = onBack) { Icon(RhyIcons.Back, contentDescription = "All versions") }
        Column(Modifier.weight(1f).heightIn(min = 48.dp), verticalArrangement = Arrangement.Center) {
            Text(v.name ?: title, style = Rhy.type.display.copy(fontSize = 22.sp), color = pal.ink, modifier = Modifier.semantics { heading() })
        }
    }
    if (onName != null) RhyTextButton(onClick = onName, contentColor = pal.ink, modifier = Modifier.padding(start = s.gutter - 14.dp).testTag("version-name")) {
        Icon(RhyIcons.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(if (v.name != null) "Rename this version…" else "Name this version…", modifier = Modifier.padding(start = s.xs))
    }
    // Unchanged runs fold into one quiet line, so the eye goes straight to what changed.
    val rows = remember(d) { d?.let { fold(it.chunks) } }
    // The list's foot fades while more lies below, so the last card never looks cut off by the button.
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyColumn(
        Modifier.weight(1f, fill = false).fadeFootWhenMore(list).testTag("version-changes"),
        state = list,
        verticalArrangement = Arrangement.spacedBy(s.sm),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = s.md),
    ) {
        item(key = "head") {
            Column(Modifier.padding(horizontal = s.gutter)) {
                val parts = listOfNotNull(if (v.name != null) title.replace(' ', NBSP) else null, time?.replace(' ', NBSP)) + (d?.let { describeParts(it.summary) } ?: listOf("Comparing\u00A0with\u00A0now\u2026"))
                VersionMeta(parts, pal.inkSoft, tag = "version-summary")
                Text(
                    "Struck through: only in this version. Underlined: written since.",
                    style = Rhy.type.caption, color = pal.inkSoft, modifier = Modifier.padding(top = s.xs),
                )
            }
        }
        if (rows != null) items(rows.size) { i ->
            when (val r = rows[i]) {
                is Row_.Unchanged -> Text(
                    if (r.count == 1) "· one paragraph unchanged ·" else "· ${r.count} paragraphs unchanged ·",
                    style = Rhy.type.caption, color = pal.inkSoft, modifier = Modifier.fillMaxWidth().padding(horizontal = s.gutter, vertical = s.xxs),
                )
                // Only from a result worked out on the text as it is: a stale one's offsets are wrong.
                is Row_.Change -> ChangeCard(r.chunk) { if (d?.against == current) VersionDiff.restore(current, r.chunk)?.let(onRestoreParagraph) }
            }
        }
    }
    if (d != null && d.chunks.any { it.kind != Kind.Same }) {
        RhyButton(onClick = onRestoreWhole, modifier = Modifier.fillMaxWidth().padding(horizontal = s.gutter).padding(top = s.md).testTag("version-restore-whole")) { Text("Restore the whole version") }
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
