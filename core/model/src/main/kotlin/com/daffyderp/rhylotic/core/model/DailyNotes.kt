package com.daffyderp.rhylotic.core.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Daily notes: one note a day, titled by its date in ISO form (`2026-12-19`), which sorts, searches
 * and links (`[[2026-12-19]]`) the same everywhere and is what Obsidian and Logseq use, so imported
 * journals keep working. They live in a folder called [FOLDER] (made when the first one is).
 */
object DailyNotes {
    const val FOLDER = "Daily"
    private val iso = DateTimeFormatter.ISO_LOCAL_DATE
    private val shape = Regex("""\d{4}-\d{2}-\d{2}""")

    fun title(date: LocalDate): String = date.format(iso)

    /** The day a note is for, or null when its title isn't a date. */
    fun dateOf(title: String): LocalDate? = title.trim().takeIf { shape.matches(it) }?.let { runCatching { LocalDate.parse(it, iso) }.getOrNull() }

    /** How the date reads above the note: "Friday 19 December 2026". */
    fun heading(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        "${date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)} ${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.FULL, locale)} ${date.year}"

    /**
     * The days the calendar strip shows: [weeks] whole weeks starting on [firstDay], the week
     * holding [around] last, so the strip ends with the current week and looks back.
     */
    fun strip(around: LocalDate, weeks: Int = 2, firstDay: DayOfWeek = DayOfWeek.MONDAY): List<LocalDate> {
        val weekStart = around.minusDays(((around.dayOfWeek.value - firstDay.value + 7) % 7).toLong())
        val start = weekStart.minusWeeks((weeks - 1).toLong())
        return (0 until weeks * 7).map { start.plusDays(it.toLong()) }
    }

    /** One letter or short name for a day column ("M", "T"…), in the given locale. */
    fun dayInitial(day: DayOfWeek, locale: Locale = Locale.getDefault()): String = day.getDisplayName(TextStyle.NARROW, locale)
}
