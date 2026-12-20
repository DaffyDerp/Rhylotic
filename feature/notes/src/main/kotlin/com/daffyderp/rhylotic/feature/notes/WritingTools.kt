package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhySectionLabel
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.model.TextFind
import com.daffyderp.rhylotic.core.model.WritingAnalysis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

/** The long-sentence lines the sheet offers, in words. */
val LongSentenceChoices = listOf(20, 25, 30, 40)

/** How many frequent words show before "Show more", and at most. */
private const val WORDS_SHOWN = 12
private const val WORDS_MOST = 40

/**
 * The Writing tools sheet (More → Writing tools, or Note info): how readable the note is, set as
 * a colophon under a large Flesch score and its plain name; its long sentences, with a line to
 * choose and "Highlight long sentences" to mark them in the text; then the words it uses most
 * (common words left out), each a row that finds that word in the note. [analysis] is worked out
 * off the main thread by the caller; until it comes, the sheet says so.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WritingToolsPanel(
    title: String,
    analysis: WritingAnalysis.Result?,
    longOver: Int,
    onLongOver: (Int) -> Unit,
    onHighlightLong: () -> Unit,
    onFindWord: (String) -> Unit,
) {
    val p = Rhy.palette
    val s = Rhy.spacing
    val figures = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, lnum, tnum")
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = s.gutter).padding(bottom = s.xxl).testTag("writing-tools")) {
        Text("Writing tools", style = MaterialTheme.typography.headlineSmall, color = p.ink, modifier = Modifier.semantics { heading() })
        Text(title.ifBlank { "Untitled" }, style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(top = 2.dp, bottom = s.md))
        if (analysis == null) {
            Text("Reading the note…", style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.height(160.dp))
            return@Column
        }
        RhySectionLabel("Readability", Modifier.padding(bottom = 4.dp))
        val ease = analysis.readingEase
        if (ease == null) {
            Text("Nothing to measure yet: write a few sentences and look again.", style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(vertical = 6.dp))
        } else {
            val shown = ease.coerceIn(0.0, 100.0)
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.semantics(mergeDescendants = true) {}.testTag("readability-score")) {
                Text("%.0f".format(Locale.ROOT, shown), style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "lnum, tnum"), color = p.ink)
                Column(Modifier.padding(start = s.md, bottom = 8.dp)) {
                    Text(WritingAnalysis.band(ease), style = MaterialTheme.typography.titleMedium, color = p.ink)
                    Text("Flesch reading ease, out of 100", style = Rhy.type.caption, color = p.inkSoft)
                }
            }
            // The scale under it: where the note sits between very difficult and very easy.
            ScaleLine(shown.toFloat() / 100f, Modifier.padding(top = s.sm, bottom = 2.dp))
            Row(Modifier.fillMaxWidth()) {
                Text("Hard", style = figures, color = p.inkSoft, modifier = Modifier.weight(1f))
                Text("Easy", style = figures, color = p.inkSoft)
            }
            Text(
                "Higher is easier to read. Most readers find 60 and above comfortable." +
                    (analysis.grade?.let { g -> " About " + gradeWords(g) + "." } ?: ""),
                style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(top = s.xs),
            )
            Fact("Sentences", "%,d".format(analysis.sentences.size))
            Fact("Average sentence", "%.1f words".format(Locale.ROOT, analysis.averageSentence))
            Fact("Average word", "%.1f letters · %.2f syllables".format(Locale.ROOT, analysis.averageWordLetters, analysis.syllablesPerWord))
            analysis.longest?.let { Fact("Longest sentence", "${"%,d".format(it.words)} ${if (it.words == 1) "word" else "words"}") }

            Spacer(s.lg)
            val long = analysis.longSentences(longOver)
            RhySectionLabel(if (long.isEmpty()) "Long sentences" else "Long sentences · ${long.size}", Modifier.padding(bottom = 4.dp))
            Text(
                if (long.isEmpty()) "No sentence runs over $longOver words." else if (long.size == 1) "One sentence runs over $longOver words." else "${long.size} sentences run over $longOver words.",
                style = MaterialTheme.typography.bodyLarge, color = p.ink, modifier = Modifier.testTag("long-sentences-count"),
            )
            FlowRow(Modifier.padding(top = s.xs), horizontalArrangement = Arrangement.spacedBy(s.xs), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Over", style = Rhy.type.meta, color = p.inkSoft, modifier = Modifier.align(Alignment.CenterVertically).padding(end = 2.dp))
                LongSentenceChoices.forEach { n ->
                    // Read as "Over 25 words" (the chip merges its label's words).
                    RhyChip(n == longOver, { onLongOver(n) }, label = {
                        Text("$n", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "lnum, tnum"), modifier = Modifier.semantics { contentDescription = "Over $n words" })
                    })
                }
                Text("words", style = Rhy.type.meta, color = p.inkSoft, modifier = Modifier.align(Alignment.CenterVertically).padding(start = 2.dp))
            }
            // Pulled left by its inner padding, so its words start on the text's edge.
            if (long.isNotEmpty()) RhyTextButton(onClick = onHighlightLong, contentColor = p.ink, modifier = Modifier.padding(top = 2.dp).offset(x = (-14).dp)) { Text("Highlight long sentences") }
        }

        Spacer(s.lg)
        RhySectionLabel("Most used words", Modifier.padding(bottom = 2.dp))
        Text("Words used more than once; common words like “the” and “and” are left out. Tap a word to find it in the note.", style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(bottom = 4.dp))
        val words = analysis.frequent.filter { it.count > 1 }
        if (words.isEmpty()) Text(if (analysis.words == 0) "No words to count yet." else "No word is used more than once yet.", style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(vertical = 6.dp))
        var more by remember(analysis) { mutableStateOf(false) }
        val list = words.take(if (more) WORDS_MOST else WORDS_SHOWN)
        val top = words.firstOrNull()?.count?.coerceAtLeast(1) ?: 1
        list.forEach { w ->
            Column(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Find in note") { onFindWord(w.word) }.padding(vertical = 8.dp)
                    .semantics(mergeDescendants = true) {}.testTag("frequent-${w.word.lowercase()}"),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(w.word, style = Rhy.type.reading.copy(fontSize = 16.sp, lineHeight = 22.sp), color = p.ink, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (w.count == 1) "1 time" else "${"%,d".format(w.count)} times", style = figures, color = p.inkSoft, modifier = Modifier.padding(start = 12.dp))
                }
                Canvas(Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp)) {
                    drawRoundRect(p.inkFaint.copy(alpha = 0.25f), cornerRadius = CornerRadius(size.height / 2))
                    drawRoundRect(p.forest, size = Size(size.width * w.count / top, size.height), cornerRadius = CornerRadius(size.height / 2))
                }
            }
        }
        if (words.size > WORDS_SHOWN) RhyTextButton(onClick = { more = !more }, contentColor = p.ink, modifier = Modifier.offset(x = (-14).dp)) { Text(if (more) "Show fewer" else "Show more") }
    }
}

/** "a 7th-grade reader", "a university reader". */
internal fun gradeWords(grade: Double): String {
    val g = Math.round(grade).toInt()
    return when {
        g <= 1 -> "an early reader's level"
        g <= 12 -> "the level of a ${ordinal(g)}-grade reader (Flesch–Kincaid)"
        else -> "the level of a university reader (Flesch–Kincaid grade $g)"
    }
}

private fun ordinal(n: Int) = "$n" + when { n % 100 in 11..13 -> "th"; n % 10 == 1 -> "st"; n % 10 == 2 -> "nd"; n % 10 == 3 -> "rd"; else -> "th" }

/** A hairline scale with a dot where the score sits: forest on a faint track, as Statistics' share lines. */
@Composable
private fun ScaleLine(at: Float, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val y = size.height / 2
        val h = 3.dp.toPx()
        drawRoundRect(p.inkFaint.copy(alpha = 0.25f), topLeft = androidx.compose.ui.geometry.Offset(0f, y - h / 2), size = Size(size.width, h), cornerRadius = CornerRadius(h / 2))
        drawRoundRect(p.forest, topLeft = androidx.compose.ui.geometry.Offset(0f, y - h / 2), size = Size(size.width * at.coerceIn(0f, 1f), h), cornerRadius = CornerRadius(h / 2))
        drawCircle(p.forest, radius = 5.dp.toPx(), center = androidx.compose.ui.geometry.Offset(size.width * at.coerceIn(0f, 1f), y))
    }
}

@Composable
private fun Fact(label: String, value: String) {
    val p = Rhy.palette
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
        Text(label.uppercase(), style = Rhy.type.meta, color = p.inkSoft)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = p.ink, modifier = Modifier.padding(top = 1.dp))
    }
}

@Composable
private fun Spacer(h: androidx.compose.ui.unit.Dp) = androidx.compose.foundation.layout.Spacer(Modifier.height(h))

/**
 * The long sentences marked in the text: found off the main thread when typing pauses, carried
 * with each edit meanwhile (as find's highlights are), so the marks never blink at a keystroke.
 */
class LongSentenceMarks {
    /** The text the marks were found in or carried to, and the marks. */
    var text by mutableStateOf("")
        private set
    var ranges by mutableStateOf<List<IntRange>>(emptyList())
        private set
    var current by mutableStateOf(0)
    /** Whether a result for this very text and line has come (the count is final). */
    var settled by mutableStateOf(false)
        private set

    fun marksFor(t: String): List<IntRange> = if (t == text) ranges else emptyList()

    /** The text changed by [edits] into [newText]: the marks move with it until the next result. */
    fun edited(edits: List<com.daffyderp.rhylotic.feature.notes.editor.TextEdit>, newText: String) {
        if (ranges.isEmpty()) return
        var r = ranges
        for (e in edits) r = TextFind.shifted(r, e.at, e.removed, e.inserted)
        ranges = r; text = newText; settled = false
    }

    internal fun found(t: String, r: List<IntRange>) { text = t; ranges = r; settled = true; current = current.coerceAtMost((r.size - 1).coerceAtLeast(0)) }
    internal fun clear() { ranges = emptyList(); text = ""; settled = false; current = 0 }
}

/** Finds [text]'s sentences over [over] words while [on], a moment after typing pauses (at once when turned on). */
@Composable
fun rememberLongSentences(text: String, on: Boolean, over: Int): LongSentenceMarks {
    val marks = remember { LongSentenceMarks() }
    val inspecting = androidx.compose.ui.platform.LocalInspectionMode.current
    if (inspecting && on && !marks.settled) marks.found(text, WritingAnalysis.analyse(text).longSentences(over).map { it.start until it.end })
    LaunchedEffect(text, on, over) {
        if (!on) { marks.clear(); return@LaunchedEffect }
        if (marks.settled || marks.ranges.isNotEmpty()) delay(LONG_SENTENCE_DEBOUNCE_MS)
        val r = withContext(Dispatchers.Default) { WritingAnalysis.analyse(text).longSentences(over).map { it.start until it.end } }
        marks.found(text, r)
    }
    return marks
}

private const val LONG_SENTENCE_DEBOUNCE_MS = 600L

/**
 * The slip under the bar while long sentences are marked: how many run over the line, where you
 * are among them, the way through, and Close (or Back).
 */
@Composable
fun LongSentencesBar(count: Int, over: Int, current: Int, settled: Boolean, onPrevious: () -> Unit, onNext: () -> Unit, onClose: () -> Unit) {
    val p = Rhy.palette
    val s = Rhy.spacing
    Box(Modifier.readingColumn().padding(horizontal = s.md, vertical = s.xs).testTag("long-sentences-slip")) {
        val words: @Composable (Modifier) -> Unit = { m ->
            Column(m.padding(vertical = 8.dp)) {
                Text("Long sentences", style = Rhy.type.meta, color = p.inkSoft)
                Text(
                    when {
                        count == 0 && !settled -> "Looking…"
                        count == 0 -> "None over $over words"
                        else -> "${current + 1} of $count, over $over words"
                    },
                    style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "lnum, tnum"), color = p.ink,
                    modifier = Modifier.testTag("long-sentences-where").semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        val buttons: @Composable () -> Unit = {
            IconButton(onClick = onPrevious, enabled = count > 0) { Icon(RhyIcons.ChevronUp, contentDescription = "Previous long sentence") }
            IconButton(onClick = onNext, enabled = count > 0) { Icon(RhyIcons.ChevronDown, contentDescription = "Next long sentence") }
            IconButton(onClick = onClose) { Icon(RhyIcons.Close, contentDescription = "Stop highlighting", modifier = Modifier.size(22.dp)) }
        }
        val surface = Modifier.fillMaxWidth().raisedSurface(p, RhyShapes.control).clip(RhyShapes.control).padding(start = s.lg, end = s.xs)
        // At large text the words take the width and the way through sits under them, so neither squeezes.
        if (com.daffyderp.rhylotic.core.designsystem.largeText()) Column(surface) {
            words(Modifier.fillMaxWidth().padding(end = s.sm))
            Row(Modifier.align(Alignment.End)) { buttons() }
        } else Row(surface, verticalAlignment = Alignment.CenterVertically) {
            words(Modifier.weight(1f))
            buttons()
        }
    }
}
