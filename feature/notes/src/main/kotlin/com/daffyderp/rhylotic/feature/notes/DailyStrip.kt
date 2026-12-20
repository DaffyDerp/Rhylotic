package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.model.DailyNotes
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** What a daily note's header needs for its strip: today, which days have notes, and a tap. */
class DailyInfo(val today: LocalDate, val withNotes: Set<LocalDate>, val onDay: (LocalDate) -> Unit)

/**
 * The calendar strip for daily notes: one week at a time, Monday first, with arrows to step back
 * and forward a week and "Today" to come home. A day with a note has a gilt dot under it; today
 * is ringed; the day being read is filled with the accent. Tapping a day opens its note, making
 * it if needed (the caller decides).
 */
@Composable
fun DailyStrip(
    today: LocalDate,
    selected: LocalDate?,
    withNotes: Set<LocalDate>,
    onDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    locale: Locale = Locale.getDefault(),
) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    // The week shown, kept as its Monday's epoch day so it survives rotation.
    var weekStart by rememberSaveable { mutableLongStateOf(DailyNotes.strip(selected ?: today, weeks = 1).first().toEpochDay()) }
    val days = (0 until 7).map { LocalDate.ofEpochDay(weekStart + it) }
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val numberScale = fontScale.coerceIn(1f, MAX_NUMBER_SCALE)
    val month = days.last().let { "${it.month.getDisplayName(TextStyle.FULL, locale)} ${it.year}" }
    Column(modifier.fillMaxWidth().testTag("daily-strip")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(month, style = Rhy.type.overline, color = pal.inkSoft, modifier = Modifier.weight(1f).padding(start = s.xs))
            if (today.toEpochDay() !in weekStart until weekStart + 7) {
                com.daffyderp.rhylotic.core.designsystem.RhyTextButton(
                    onClick = { weekStart = DailyNotes.strip(today, weeks = 1).first().toEpochDay() },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("This week") }
            }
            IconButton(onClick = { weekStart -= 7 }) { Icon(RhyIcons.ChevronLeft, contentDescription = "Previous week", tint = pal.inkSoft) }
            IconButton(onClick = { weekStart += 7 }) { Icon(RhyIcons.ChevronRight, contentDescription = "Next week", tint = pal.inkSoft) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            days.forEach { day ->
                val isSelected = day == selected
                val isToday = day == today
                val has = day in withNotes
                val label = buildString {
                    append(DailyNotes.heading(day, locale))
                    if (isToday) append(", today")
                    append(if (has) ", has a note" else ", no note yet")
                }
                Column(
                    Modifier.weight(1f).heightIn(min = 64.dp)
                        .clickable(role = Role.Button, onClickLabel = if (has) "Open" else "Start a note") { onDay(day) }
                        .semantics(mergeDescendants = true) { contentDescription = label; this.selected = isSelected },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        day.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).take(2),
                        style = Rhy.type.overline.copy(fontSize = 10.sp), color = if (isToday) pal.accent else pal.inkSoft,
                    )
                    Spacer(Modifier.height(4.dp))
                    // Seven columns share the width, so the numbers grow with the text size only to
                    // 1.35x (as the dock's labels hold), and the circle grows with them: round, whole.
                    Box(
                        Modifier.size(36.dp * numberScale).testTag("day-circle-$day")
                            .then(if (isSelected) Modifier.background(pal.accent, CircleShape) else Modifier)
                            .then(if (isToday && !isSelected) Modifier.border(1.5.dp, pal.accent, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            day.dayOfMonth.toString(), textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
                            style = Rhy.type.figures.copy(fontSize = (16f * numberScale / fontScale).sp, lineHeight = (20f * numberScale / fontScale).sp),
                            color = when { isSelected -> pal.page; day.isAfter(today) -> pal.inkSoft; else -> pal.ink },
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.size(5.dp).then(if (has) Modifier.background(pal.gilt, RoundedCornerShape(50)) else Modifier))
                }
            }
        }
    }
}

/** The day numbers' largest growth with the text size: seven 36dp circles at 1.35x still fit a 360dp phone. */
private const val MAX_NUMBER_SCALE = 1.35f
