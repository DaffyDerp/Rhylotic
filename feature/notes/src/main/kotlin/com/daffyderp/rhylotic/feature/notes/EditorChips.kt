package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.LookMark
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.StatusPill
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.noteIconLabel
import com.daffyderp.rhylotic.core.designsystem.pressScale
import com.daffyderp.rhylotic.core.designsystem.rememberHaptics
import com.daffyderp.rhylotic.core.model.NoteLooks
import com.daffyderp.rhylotic.core.model.NoteReminder
import com.daffyderp.rhylotic.core.model.NoteReminders
import com.daffyderp.rhylotic.core.model.NoteTint
import com.daffyderp.rhylotic.core.model.WordGoal
import com.daffyderp.rhylotic.core.model.WritingSession
import java.time.LocalDateTime
import kotlin.reflect.KProperty

/**
 * The slips that open under the editor's bar, one at a time: opening one puts away whichever was
 * open. (Find and the long-sentence marks are bars over the text, not slips: they stay as they are,
 * one or the other.)
 */
enum class EditorSlip {
    GOAL, REMINDER, LOOKS, STATUS, APPEARANCE, SNAPSHOT,
    /** Starting a writing session, or (one running in this note) its controls. */
    SESSION,
    SESSION_DONE, COMMENT, COMMENT_EDIT;

    val depth: DepthSlip? get() = when (this) {
        LOOKS -> DepthSlip.LOOKS; STATUS -> DepthSlip.STATUS; APPEARANCE -> DepthSlip.APPEARANCE; SNAPSHOT -> DepthSlip.SNAPSHOT
        else -> null
    }

    companion object {
        fun of(d: DepthSlip): EditorSlip = when (d) { DepthSlip.LOOKS -> LOOKS; DepthSlip.STATUS -> STATUS; DepthSlip.APPEARANCE -> APPEARANCE; DepthSlip.SNAPSHOT -> SNAPSHOT }
    }
}

/** One slip as a yes/no, over the one open slip: true opens it (closing the rest), false closes it if it is the one open. */
internal class SlipFlag(private val open: MutableState<EditorSlip?>, private val slip: EditorSlip) {
    operator fun getValue(thisRef: Any?, property: KProperty<*>): Boolean = open.value == slip
    operator fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
        if (value) open.value = slip else if (open.value == slip) open.value = null
    }
}

/** The depth slip open (icon and colour, status, appearance, snapshot), over the one open slip. */
internal class DepthSlipState(private val open: MutableState<EditorSlip?>) {
    operator fun getValue(thisRef: Any?, property: KProperty<*>): DepthSlip? = open.value?.depth
    operator fun setValue(thisRef: Any?, property: KProperty<*>, value: DepthSlip?) {
        if (value != null) open.value = EditorSlip.of(value) else if (open.value?.depth != null) open.value = null
    }
}

/**
 * A slip that carries something (the words a comment is on, a session's summary): set, it opens
 * with it; it reads as null whenever another slip is open, so it can never show beside one.
 */
internal class SlipWith<T : Any>(private val open: MutableState<EditorSlip?>, private val slip: EditorSlip, private val held: MutableState<T?>) {
    operator fun getValue(thisRef: Any?, property: KProperty<*>): T? = if (open.value == slip) held.value else null
    operator fun setValue(thisRef: Any?, property: KProperty<*>, value: T?) {
        held.value = value
        if (value != null) open.value = slip else if (open.value == slip) open.value = null
    }
}

/** What the editor's chip row shows, read from the note (its front matter alone, never the whole text per keystroke). */
internal data class HeaderChips(
    val looks: NoteLooks.Looks = NoteLooks.Looks(),
    val favourite: Boolean = false,
    val goal: WordGoal.Progress? = null,
    val session: WritingSession? = null,
    val words: Int = 0,
    val reminder: NoteReminder? = null,
    /** "312 words today · 4-day streak", while writing. */
    val today: String? = null,
) {
    /** The front-matter keys these chips show (the folded block need not draw a line for them). */
    val frontKeys: Set<String> get() = buildSet {
        if (looks.icon != null) add(NoteLooks.ICON)
        if (looks.color != null) add(NoteLooks.COLOR)
        if (looks.status != null) add(NoteLooks.STATUS)
        if (goal != null) add(com.daffyderp.rhylotic.core.model.WordGoal.KEY)
        if (reminder != null) { add(NoteReminders.KEY); add(NoteReminders.REPEAT_KEY) }
    }

    val isEmpty: Boolean get() = looks.icon == null && looks.color == null && looks.status == null && !favourite &&
        goal == null && session == null && reminder == null && today == null
}

/**
 * Under the title and meta line, one wrapping row of small chips in place of a stack of lines: the
 * note's mark (icon and colour), its status pill and the gilt star (as its card shows them), then the
 * word goal as a ring and "66/3,000", a session running ("13 min" and Pause), the reminder (a bell
 * and "Tomorrow 9:00") and the day's words. Each is a 36 dp sunken pill, 48 dp to the touch, and
 * opens its slip; the row wraps between chips at large text, never inside one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditorChipRow(
    chips: HeaderChips,
    onSlip: (EditorSlip) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
    now: LocalDateTime = LocalDateTime.now(),
    /** The note's tags and Tag (to add one), after the settings in the same row. */
    tags: @Composable () -> Unit = {},
) {
    val p = Rhy.palette
    val meta = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, lnum, tnum")
    // The chips' words grow with the system's text size to 1.5x and no further (as the format
    // bar's do to 1.3x): at 2.0x on a phone the row stays two rows, not five, and the words
    // under it stay in the top half of the screen. The words in the text grow all the way.
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(CHIP_MAX_FONT_SCALE))) {
    FlowRow(
        modifier.fillMaxWidth().testTag("editor-chips"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        val looks = chips.looks
        if (looks.icon != null || looks.color != null) {
            val said = listOfNotNull(looks.icon?.let(::noteIconLabel), NoteTint.of(looks.color)?.label).joinToString(", ")
            Chip(onClick = { onSlip(EditorSlip.LOOKS) }, label = "Icon and colour: $said", clickLabel = "Change icon and colour", tag = "editor-look") {
                LookMark(looks.icon, looks.color, size = 18.dp)
            }
        }
        looks.status?.let { status ->
            // The card's own pill, as it is: tapping it opens the Status slip.
            ChipTarget(onClick = { onSlip(EditorSlip.STATUS) }, label = "Status: $status", clickLabel = "Change status", tag = "editor-status") {
                StatusPill(status)
            }
        }
        if (chips.favourite) Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 4.dp).testTag("editor-favourite"), contentAlignment = Alignment.Center) {
            Icon(RhyIcons.StarFilled, contentDescription = "Favourite", tint = p.gilt, modifier = Modifier.size(16.dp))
        }
        chips.goal?.let { g ->
            val ink = if (g.reached) p.forest else p.accent
            Chip(onClick = { onSlip(EditorSlip.GOAL) }, label = g.text, clickLabel = "Change word goal", tag = "editor-goal") {
                Ring(g.fraction, ink)
                Text("%,d/%,d".format(g.words, g.goal), style = meta, color = if (g.reached) p.forest else p.inkSoft, maxLines = 1, softWrap = false)
            }
        }
        chips.session?.let { s -> SessionChip(s, chips.words, meta, onOpen = { onSlip(EditorSlip.SESSION) }, onPause = onPause, onResume = onResume) }
        chips.reminder?.let { r ->
            val passed = !r.at.isAfter(now)
            val ink = if (passed) p.danger else p.inkSoft
            val whenSaid = NoteReminders.label(r, now.toLocalDate())
            val said = listOfNotNull(if (passed) "Reminder passed" else "Reminder", whenSaid, r.repeat.every.takeIf { it.isNotEmpty() }).joinToString(", ")
            Chip(onClick = { onSlip(EditorSlip.REMINDER) }, label = said, clickLabel = "Change reminder", tag = "editor-reminder") {
                Icon(RhyIcons.Bell, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
                Text(compactTime(whenSaid), style = meta, color = ink, maxLines = 1, softWrap = false)
            }
        }
        chips.today?.let { t ->
            // The day's words and the streak: figures, not controls (Statistics keeps the rest). Each
            // part is a chip of its own, so at large text they wrap between them, never cut.
            t.split("  ·  ").forEachIndexed { i, part ->
                Chip(onClick = null, label = part, tag = if (i == 0) "editor-session" else "editor-streak") {
                    if (i == 0) Icon(RhyIcons.Quill, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(16.dp))
                    Text(part, style = meta, color = p.inkSoft, maxLines = 1, softWrap = false)
                }
            }
        }
        tags()
    }
    }
}

/** A time on the hour said short, for a chip: "Tomorrow 9:00 AM" is "Tomorrow 9 AM" ("18:00" stays). */
internal fun compactTime(label: String): String = label.replace(Regex("""\b(\d{1,2}):00([\s\u00A0\u202F]?[AaPp][Mm])"""), "$1$2")

/** How far the header chips' words follow the system's text size. */
internal const val CHIP_MAX_FONT_SCALE = 1.5f

/**
 * The sunken pill a chip is drawn on, 36 dp tall (taller with its words at large text), inside a
 * 48 dp row. A chip in parts (the session's time and its Pause) rounds only its outer ends, and
 * each part draws only inside its own bounds, so neither covers the other's words.
 */
private fun Modifier.chipPill(fill: Color, start: Boolean = true, end: Boolean = true): Modifier = drawBehind {
    val h = (size.height - 12.dp.toPx()).coerceAtLeast(0f)
    val r = CornerRadius(h / 2)
    val top = (size.height - h) / 2
    val path = Path().apply {
        addRoundRect(
            RoundRect(
                0f, top, size.width, top + h,
                topLeftCornerRadius = if (start) r else CornerRadius.Zero, bottomLeftCornerRadius = if (start) r else CornerRadius.Zero,
                topRightCornerRadius = if (end) r else CornerRadius.Zero, bottomRightCornerRadius = if (end) r else CornerRadius.Zero,
            ),
        )
    }
    drawPath(path, fill)
}

/**
 * One chip: [content] on its pill; a tap ([onClick]) opens its slip. TalkBack hears [label] as one
 * phrase (null: its words as they are, for a chip that is only a word, as Pause is).
 */
@Composable
internal fun Chip(onClick: (() -> Unit)?, label: String?, tag: String, clickLabel: String? = null, start: Boolean = true, end: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val p = Rhy.palette
    val interaction = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    Row(
        Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
            .pressScale(interaction, 0.96f)
            .chipPill(p.sunken, start, end)
            .then(if (onClick != null) Modifier.clickable(interaction, indication = null, role = Role.Button, onClickLabel = clickLabel) { haptics.tick(); onClick() } else Modifier)
            .testTag(tag)
            .then(
                if (label == null) Modifier.semantics(mergeDescendants = true) {}
                else Modifier.clearAndSetSemantics {
                    contentDescription = label
                    testTag = tag
                    if (onClick != null) { role = Role.Button; onClick(clickLabel) { onClick(); true } }
                },
            )
            .padding(start = if (start) 10.dp else 6.dp, end = if (end) 12.dp else 6.dp, top = 9.dp, bottom = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** A chip whose look is its own (the status pill): only the 48 dp target around it. */
@Composable
private fun ChipTarget(onClick: () -> Unit, label: String, clickLabel: String, tag: String, content: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    Box(
        Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
            .pressScale(interaction, 0.96f)
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = clickLabel) { haptics.tick(); onClick() }
            .testTag(tag)
            .clearAndSetSemantics { contentDescription = label; testTag = tag; role = Role.Button; onClick(clickLabel) { onClick(); true } },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** How far along, as a 16 dp ring: a faint track, the done part in [ink] from twelve o'clock. */
@Composable
private fun Ring(fraction: Float, ink: Color) {
    val track = Rhy.palette.inkFaint.copy(alpha = 0.35f)
    Canvas(Modifier.size(16.dp)) {
        val w = 2.2.dp.toPx()
        val inset = w / 2
        val box = Size(size.width - w, size.height - w)
        drawArc(track, 0f, 360f, false, topLeft = Offset(inset, inset), size = box, style = Stroke(w))
        if (fraction > 0f) drawArc(ink, -90f, 360f * fraction.coerceIn(0f, 1f), false, topLeft = Offset(inset, inset), size = box, style = Stroke(w, cap = StrokeCap.Round))
    }
}

/**
 * A session running in this note: a forest ring of how far along and the time left ("13 min"; the
 * time so far without a timer, or "180/500" with only a word target), then Pause (or Resume) as
 * the chip's other half. The time half opens the session's slip (its words, End).
 */
@Composable
private fun SessionChip(s: WritingSession, words: Int, meta: androidx.compose.ui.text.TextStyle, onOpen: () -> Unit, onPause: () -> Unit, onResume: () -> Unit) {
    val p = Rhy.palette
    val now = ticking(!s.paused, if ((s.remaining(System.currentTimeMillis()) ?: Long.MAX_VALUE) < 60_000) 1_000 else 5_000)
    val shown = sessionChipLabel(s, now, words)
    Row(Modifier.testTag("session-line"), verticalAlignment = Alignment.CenterVertically) {
        Chip(onClick = onOpen, label = s.line(now, words).joinToString(", "), clickLabel = "Writing session", tag = "session-words", end = false) {
            Ring(s.progress(now, words), if (s.paused) p.inkSoft else p.forest)
            Text(shown, style = meta, color = p.inkSoft, maxLines = 1, softWrap = false)
        }
        if (s.paused) Chip(onClick = onResume, label = null, clickLabel = "Resume session", tag = "session-resume", start = false) {
            Text("Resume", style = Rhy.type.meta, color = p.ink, maxLines = 1, softWrap = false)
        } else Chip(onClick = onPause, label = null, clickLabel = "Pause session", tag = "session-pause", start = false) {
            Text("Pause", style = Rhy.type.meta, color = p.ink, maxLines = 1, softWrap = false)
        }
    }
}

/** The session chip's words: the time left ("13 min", "<1 min"), the time so far, or the words toward a target alone. */
internal fun sessionChipLabel(s: WritingSession, now: Long, words: Int): String {
    s.remaining(now)?.let { left ->
        return when {
            left <= 0 -> "Time's up"
            left < 60_000 -> "<1 min"
            else -> "${(left + 59_999) / 60_000} min"
        }
    }
    s.wordTarget?.let { return "%,d/%,d".format(s.wordsAdded(words), it) }
    return WritingSession.duration(s.elapsed(now))
}
