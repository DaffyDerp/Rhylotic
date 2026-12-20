package com.daffyderp.rhylotic.core.model

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** How a note's reminder comes round again once it is done. */
enum class ReminderRepeat(val key: String, val label: String, val every: String) {
    NONE("", "Once", ""), DAY("day", "Daily", "every day"), WEEK("week", "Weekly", "every week"),
    MONTH("month", "Monthly", "every month"), YEAR("year", "Yearly", "every year");

    fun after(t: LocalDateTime): LocalDateTime = when (this) {
        NONE -> t; DAY -> t.plusDays(1); WEEK -> t.plusWeeks(1); MONTH -> t.plusMonths(1); YEAR -> t.plusYears(1)
    }

    companion object { fun of(key: String?) = entries.firstOrNull { it.key.isNotEmpty() && it.key == key?.trim()?.lowercase() } ?: NONE }
}

/** A reminder on a note (any note, not only a task), kept in its front matter so it travels with it. */
data class NoteReminder(val at: LocalDateTime, val repeat: ReminderRepeat = ReminderRepeat.NONE)

/**
 * A note's reminder, written as front matter: `remind: 2026-12-21 09:00` and, when it repeats,
 * `remind-repeat: week`. Any Markdown app reads these as ordinary properties; Rhylotic schedules
 * them with the task reminders' WorkManager jobs.
 */
object NoteReminders {
    const val KEY = "remind"
    const val REPEAT_KEY = "remind-repeat"

    fun read(md: String): NoteReminder? {
        val props = Props.read(md)
        val raw = (props[KEY] as? PropValue.One)?.value ?: return null
        val w = TaskLine.parseWhen(raw) ?: return null
        return NoteReminder(w.date.atTime(w.time ?: Reminders.DEFAULT_TIME), ReminderRepeat.of((props[REPEAT_KEY] as? PropValue.One)?.value))
    }

    /** Sets (or with null, removes) the reminder, leaving every other line as it was. */
    fun write(md: String, r: NoteReminder?): String {
        val at = r?.at?.let { "%s %02d:%02d".format(it.toLocalDate(), it.hour, it.minute) }
        val withAt = Props.write(md, KEY, at?.let { PropValue.One(it) })
        return Props.write(withAt, REPEAT_KEY, r?.repeat?.takeIf { it != ReminderRepeat.NONE }?.let { PropValue.One(it.key) })
    }

    /** After "Done": a repeating reminder's next time still to come (from [now]); a one-off is gone. */
    fun next(r: NoteReminder, now: LocalDateTime): NoteReminder? {
        if (r.repeat == ReminderRepeat.NONE) return null
        var t = r.repeat.after(r.at)
        var guard = 0
        while (!t.isAfter(now) && guard++ < 10_000) t = r.repeat.after(t)
        return r.copy(at = t)
    }

    /** "Tomorrow 9:00 AM", "Monday 6:00 PM", "Wed, Dec 30 9:00 AM": as task due dates read. */
    fun label(r: NoteReminder, today: LocalDate): String = Tasks.dueLabel(TaskLine.When(r.at.toLocalDate(), r.at.toLocalTime()), today)

    /** "Tomorrow 9:00 AM · every week". */
    fun fullLabel(r: NoteReminder, today: LocalDate): String = label(r, today) + if (r.repeat != ReminderRepeat.NONE) " · " + r.repeat.every else ""

    /** A time as people type it: "9", "9:30", "09.30", "18:00", "6pm", "6:30 PM", "noon". Null if it isn't one. */
    fun parseTime(text: String): LocalTime? {
        val t = text.trim().lowercase().replace(" ", "").replace("\u202f", "")
        if (t == "noon" || t == "midday") return LocalTime.NOON
        if (t == "midnight") return LocalTime.MIDNIGHT
        val m = Regex("""^(\d{1,2})(?:[:.h](\d{2}))?(am|pm|a|p)?$""").matchEntire(t) ?: return null
        var h = m.groupValues[1].toInt()
        val min = m.groupValues[2].ifEmpty { "0" }.toInt()
        val ap = m.groupValues[3]
        if (ap.isNotEmpty()) {
            if (h !in 1..12) return null
            h = h % 12 + if (ap.startsWith("p")) 12 else 0
        }
        return if (h in 0..23 && min in 0..59) LocalTime.of(h, min) else null
    }

    /** Times offered as one tap: later today (if there's still a "later"), tomorrow morning, next Monday morning. */
    fun suggestions(now: LocalDateTime): List<Pair<String, LocalDateTime>> {
        val morning = LocalTime.of(9, 0)
        val out = mutableListOf<Pair<String, LocalDateTime>>()
        val evening = now.toLocalDate().atTime(18, 0)
        if (now.isBefore(evening.minusMinutes(30))) out += "This evening" to evening
        out += "Tomorrow morning" to now.toLocalDate().plusDays(1).atTime(morning)
        // The coming Monday, unless that is tomorrow (already offered): then the one after.
        val monday = now.toLocalDate().let { d -> d.plusDays(((8 - d.dayOfWeek.value) % 7).toLong().let { if (it < 2L) it + 7L else it }) }
        out += "Next week" to monday.atTime(morning)
        return out
    }
}
