package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.designsystem.rememberHaptics
import com.daffyderp.rhylotic.core.model.WritingSession
import com.daffyderp.rhylotic.feature.notes.editor.WritingSessions
import kotlinx.coroutines.delay

/**
 * Starting a writing session, in a slip under the bar (as the word goal's, never a dialog over the
 * writing): WRITING SESSION in small caps, a line on what it is, then TIMER and WORD TARGET as
 * chips (None, the usual lengths, Other with a number field), then Cancel and Start session.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionSlip(onCancel: () -> Unit, onStart: (minutes: Int?, words: Int?) -> Unit) {
    val p = Rhy.palette
    val s = Rhy.spacing
    // A choice: -1 none, 0 other (the field), else the value.
    var timer by rememberSaveable { mutableStateOf(25) }
    var target by rememberSaveable { mutableStateOf(-1) }
    var otherMinutes by rememberSaveable { mutableStateOf("") }
    var otherWords by rememberSaveable { mutableStateOf("") }
    val minutes = when (timer) { -1 -> null; 0 -> otherMinutes.filter(Char::isDigit).toIntOrNull()?.takeIf { it in 1..600 }; else -> timer }
    val words = when (target) { -1 -> null; 0 -> otherWords.filter(Char::isDigit).toIntOrNull()?.takeIf { it in 1..1_000_000 }; else -> target }
    val canStart = minutes != null || words != null
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.72f).dp
    Column(
        Modifier.readingColumn().padding(horizontal = s.md, vertical = s.xs)
            .raisedSurface(p, RhyShapes.control).clip(RhyShapes.control)
            .heightIn(max = maxHeight).verticalScroll(rememberScrollState())
            .padding(start = s.md, end = s.xs, top = s.sm)
            .testTag("session-slip"),
    ) {
        Text("Writing session", style = Rhy.type.meta, color = p.inkSoft)
        Text("A timer, a word target, or both. It keeps time if you leave the app.", style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(top = 2.dp, end = s.sm))
        Text("Timer", style = Rhy.type.meta, color = p.inkSoft, modifier = Modifier.padding(top = s.sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(s.xs)) {
            RhyChip(timer == -1, { timer = -1 }, label = { Text("None", maxLines = 1, softWrap = false) })
            WritingSession.MINUTES.forEach { m -> RhyChip(timer == m, { timer = m }, label = { Text("$m min", maxLines = 1, softWrap = false) }) }
            RhyChip(timer == 0, { timer = 0 }, label = { Text("Other", maxLines = 1, softWrap = false, modifier = Modifier.semantics { contentDescription = "Other length" }) })
        }
        if (timer == 0) NumberField(otherMinutes, { otherMinutes = it }, "Minutes, such as 30", "Minutes")
        Text("Word target", style = Rhy.type.meta, color = p.inkSoft, modifier = Modifier.padding(top = s.sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(s.xs)) {
            RhyChip(target == -1, { target = -1 }, label = { Text("None", maxLines = 1, softWrap = false, modifier = Modifier.semantics { contentDescription = "No word target" }) })
            WritingSession.TARGETS.forEach { w -> RhyChip(target == w, { target = w }, label = { Text("%,d".format(w), maxLines = 1, softWrap = false, modifier = Modifier.semantics { contentDescription = "%,d words".format(w) }) }) }
            RhyChip(target == 0, { target = 0 }, label = { Text("Other", maxLines = 1, softWrap = false, modifier = Modifier.semantics { contentDescription = "Other target" }) })
        }
        if (target == 0) NumberField(otherWords, { otherWords = it }, "Words, such as 750", "Words to write")
        FlowRow(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.End) {
            RhyTextButton(onClick = onCancel, contentColor = p.ink) { Text("Cancel", maxLines = 1, softWrap = false) }
            RhyTextButton(onClick = { onStart(minutes, words) }, enabled = canStart) { Text("Start session", maxLines = 1, softWrap = false) }
        }
    }
}

@Composable
private fun NumberField(value: String, onValue: (String) -> Unit, hint: String, description: String) {
    RhyTextField(
        value = value, onValueChange = { v -> onValue(v.filter { it.isDigit() || it == ',' }.take(7)) },
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(),
        modifier = Modifier.fillMaxWidth().padding(top = Rhy.spacing.xs, end = Rhy.spacing.sm).semantics { contentDescription = description },
    )
}

/** Now, every [everyMs] while [on]: the session line's clock. */
@Composable
internal fun ticking(on: Boolean, everyMs: Long): Long {
    val now by produceState(System.currentTimeMillis(), on, everyMs) {
        while (on) { value = System.currentTimeMillis(); delay(everyMs - value % everyMs) }
        value = System.currentTimeMillis()
    }
    return now
}

/**
 * A session running in this note, in a slip under the bar (its chip in the header opens it): WRITING
 * SESSION in small caps, a forest hairline of how far along it is and "Session · 13 min left · 180 of
 * 500 words" in small caps, then Pause (Resume), End session and Close as ink text buttons, wrapping
 * at large text. The words are the count taken when typing pauses, so typing never waits on it; the
 * clock moves every few seconds.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionNowSlip(session: WritingSession, words: Int, onPause: () -> Unit, onResume: () -> Unit, onEnd: () -> Unit, onClose: () -> Unit) {
    val p = Rhy.palette
    val s = Rhy.spacing
    androidx.activity.compose.BackHandler(onBack = onClose)
    Column(
        Modifier.readingColumn().padding(horizontal = s.md, vertical = s.xs)
            .raisedSurface(p, RhyShapes.control).clip(RhyShapes.control)
            .padding(start = s.md, end = s.xs, top = s.sm)
            .testTag("session-now"),
    ) {
        Text("Writing session", style = Rhy.type.meta, color = p.inkSoft)
        SessionLine(session, words, modifier = Modifier.padding(top = s.sm, end = s.sm))
        FlowRow(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.End) {
            if (session.paused) RhyTextButton(onClick = onResume, contentColor = p.ink) { Text("Resume", maxLines = 1, softWrap = false) }
            else RhyTextButton(onClick = onPause, contentColor = p.ink) { Text("Pause", maxLines = 1, softWrap = false) }
            RhyTextButton(onClick = onEnd, contentColor = p.ink) { Text("End session", maxLines = 1, softWrap = false) }
            RhyTextButton(onClick = onClose) { Text("Close", maxLines = 1, softWrap = false) }
        }
    }
}

/**
 * How far a session has come: a 3 dp forest hairline of how far along it is (by time, or by words
 * without a timer) on a faint track, then "Session · 13 min left · 180 of 500 words" as a `DotLine`
 * in small-caps tabular figures ("Session paused" while paused).
 */
@Composable
fun SessionLine(session: WritingSession, words: Int, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    val now = ticking(!session.paused, if ((session.remaining(System.currentTimeMillis()) ?: Long.MAX_VALUE) < 60_000) 1_000 else 5_000)
    val fraction = session.progress(now, words)
    val parts = session.line(now, words)
    Column(modifier.fillMaxWidth().testTag("session-now-line")) {
        Canvas(Modifier.fillMaxWidth().height(3.dp).semantics { contentDescription = "Session ${(fraction * 100).toInt()}% done" }) {
            drawRoundRect(p.inkFaint.copy(alpha = 0.25f), cornerRadius = CornerRadius(size.height / 2))
            drawRoundRect(p.forest, size = Size(size.width * fraction, size.height), cornerRadius = CornerRadius(size.height / 2))
        }
        DotLine(parts, style = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, lnum, tnum"), color = p.inkSoft, modifier = Modifier.padding(top = 6.dp).testTag("session-now-words"))
    }
}

/**
 * The session's end, in a slip under the bar: SESSION DONE, what it came to in Title 2 ("312 words
 * in 25 min"), the pace and whether its goal was met as a dot line, one gentle sentence, then
 * Another session (ink) and Done (accent). A goal met is felt (a confirm haptic), never shouted.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionSummary(record: WritingSession.Record, onDone: () -> Unit, onAnother: () -> Unit) {
    val p = Rhy.palette
    val s = Rhy.spacing
    val haptics = rememberHaptics()
    LaunchedEffect(record) { if (record.reached) haptics.confirm() }
    Column(
        Modifier.readingColumn().padding(horizontal = s.md, vertical = s.xs)
            .raisedSurface(p, RhyShapes.control).clip(RhyShapes.control)
            .padding(start = s.md, end = s.xs, top = s.sm)
            .testTag("session-summary"),
    ) {
        Text("Session done", style = Rhy.type.meta, color = p.inkSoft)
        Text(
            // Each figure holds to its unit ("25 min" never breaks), so a line breaks only at "in".
            "${WritingSession.words(record.words).replace(' ', '\u00A0')} in ${WritingSession.duration(record.durationMs).replace(' ', '\u00A0')}",
            style = MaterialTheme.typography.headlineSmall, color = p.ink, modifier = Modifier.padding(top = 2.dp, end = s.sm).testTag("session-summary-title"),
        )
        DotLine(summaryParts(record), style = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, lnum, tnum"), color = p.inkSoft, modifier = Modifier.padding(top = 4.dp, end = s.sm))
        Text(summarySentence(record), style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(top = s.xs, end = s.sm))
        FlowRow(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.End) {
            RhyTextButton(onClick = onAnother, contentColor = p.ink) { Text("Another session", maxLines = 1, softWrap = false) }
            RhyTextButton(onClick = onDone) { Text("Done", maxLines = 1, softWrap = false) }
        }
    }
}

internal fun summaryParts(r: WritingSession.Record): List<String> = listOfNotNull(
    if (r.words == 0) null else "${r.pace} ${if (r.pace == 1) "word" else "words"} a minute",
    r.wordTarget?.let { "Target %,d".format(it) },
    r.minutes?.let { "Timer $it min" },
)

internal fun summarySentence(r: WritingSession.Record): String = when {
    r.reached && r.wordTarget != null && r.minutes == null -> "Target met. It's kept in Statistics."
    r.reached -> "The whole session, written. It's kept in Statistics."
    r.minutes.let { m -> m != null && r.durationMs >= m * 60_000L } -> "Time's up. Every word counts, and it's kept in Statistics."
    else -> "Ended early. It's kept in Statistics all the same."
}

/**
 * Keeps the session in step with its note while the note is open: the word count (taken when typing
 * pauses) written to it, and its end when its time runs out or, without a timer, its words are
 * written; [onFinished] then shows the summary. Nothing here runs per keystroke.
 */
@Composable
fun SessionEffects(session: WritingSession?, noteId: String?, words: Int, onFinished: (WritingSession.Record) -> Unit) {
    val context = LocalContext.current.applicationContext
    val finished by rememberUpdatedState(onFinished)
    val mine = session?.takeIf { noteId != null && it.noteId == noteId }
    LaunchedEffect(mine?.noteId, mine?.startedAt, words) {
        if (mine != null) WritingSessions.counted(context, mine.noteId, words)
    }
    LaunchedEffect(mine, words) {
        val s = mine ?: return@LaunchedEffect
        while (true) {
            val now = System.currentTimeMillis()
            if (s.finished(now, words)) { WritingSessions.end(context, words, now)?.let(finished); return@LaunchedEffect }
            // A paused timer can't run out; a target is met only by words (this effect runs again on the next count).
            val left = s.remaining(now)?.takeIf { !s.paused } ?: return@LaunchedEffect
            delay(left.coerceIn(200, 60_000))
        }
    }
}
