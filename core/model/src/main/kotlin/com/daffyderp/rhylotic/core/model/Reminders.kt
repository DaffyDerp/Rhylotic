package com.daffyderp.rhylotic.core.model

import java.time.LocalDateTime
import java.time.LocalTime

/** One reminder for a task, from Libraries 2's `[remind:: at due, 1 hour before, 9:00]`. */
sealed interface Reminder {
    data object AtDue : Reminder
    data class AtTime(val time: LocalTime) : Reminder
    data class Before(val minutes: Int) : Reminder

    /** Libraries 2's label (lh): "At due time", "9:00 AM that day", "1 hour before". */
    val label: String get() = when (this) {
        AtDue -> "At due time"
        is AtTime -> TemplateEngine.formatTime(LocalDateTime.of(2000, 1, 1, time.hour, time.minute)) + " that day"
        is Before -> Reminders.beforeText(minutes).replaceFirstChar { it.uppercase() }
    }
}

/** A reminder that will fire, ready to schedule. */
data class UpcomingReminder(val key: String, val taskId: String, val noteId: String, val title: String, val note: String, val at: LocalDateTime, val due: TaskLine.When)

object Reminders {
    /** Untimed tasks are reminded at 9:00 on their day, as Libraries 2 did. */
    val DEFAULT_TIME: LocalTime = LocalTime.of(9, 0)
    /** Libraries 2 looked 400 days ahead. */
    const val HORIZON_DAYS = 400L

    fun parse(text: String?): List<Reminder> = text.orEmpty().split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }.mapNotNull { n ->
        when {
            n == "at due" || n == "due" || n == "on time" -> Reminder.AtDue
            else -> Regex("""^(?:at\s+)?(\d{1,2}):(\d{2})$""").find(n)?.let { m ->
                runCatching { Reminder.AtTime(LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt())) }.getOrNull()
            } ?: Regex("""^(\d+)\s*(minute|min|m|hour|h|day|d|week|w)s?\s+before$""").find(n)?.let { m ->
                val unit = when (m.groupValues[2]) { "minute", "min", "m" -> 1; "hour", "h" -> 60; "day", "d" -> 1440; else -> 10080 }
                Reminder.Before(m.groupValues[1].toInt() * unit)
            }
        }
    }

    /** Libraries 2's wording (jb), so the field round-trips. */
    fun text(list: List<Reminder>): String = list.joinToString(", ") {
        when (it) { Reminder.AtDue -> "at due"; is Reminder.AtTime -> "%02d:%02d".format(it.time.hour, it.time.minute); is Reminder.Before -> beforeText(it.minutes) }
    }

    internal fun beforeText(m: Int): String = when {
        m % 10080 == 0 -> "${m / 10080} week${if (m == 10080) "" else "s"} before"
        m % 1440 == 0 -> "${m / 1440} day${if (m == 1440) "" else "s"} before"
        m % 60 == 0 -> "${m / 60} hour${if (m == 60) "" else "s"} before"
        else -> "$m minutes before"
    }

    /** When [r] fires for a task due [due] (Libraries 2's b8). */
    fun at(r: Reminder, due: TaskLine.When): LocalDateTime {
        val base = due.date.atTime(due.time ?: DEFAULT_TIME)
        return when (r) {
            Reminder.AtDue -> base
            is Reminder.AtTime -> due.date.atTime(r.time)
            is Reminder.Before -> base.minusMinutes(r.minutes.toLong())
        }
    }

    /** Reminders still to come for open tasks that have an id and a due date, soonest first (o1). */
    fun upcoming(tasks: List<TaskItem>, now: LocalDateTime, limit: Int = 400): List<UpcomingReminder> {
        val end = now.plusDays(HORIZON_DAYS)
        return tasks.asSequence().filter { !it.done && it.due != null && it.id != null }.flatMap { t ->
            parse(t.remind).mapIndexedNotNull { i, r ->
                val at = at(r, t.due!!)
                if (!at.isAfter(now) || at.isAfter(end)) null
                else UpcomingReminder("${t.id}#$i", t.id!!, t.noteId, spokenText(t.text), t.noteTitle, at, t.due)
            }.asSequence()
        }.sortedBy { it.at }.take(limit).toList()
    }

    /** Markdown marks removed, for a notification line. */
    private fun spokenText(md: String): String = md
        .replace(Regex("""\[\[([^\]|]+)\|([^\]]+)]]"""), "$2").replace(Regex("""\[\[([^\]]+)]]"""), "$1")
        .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1").replace(Regex("""[*_~`]+"""), "").trim()
}
