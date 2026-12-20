package com.daffyderp.rhylotic.core.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyNotesTest {
    @Test fun titlesAreIsoDatesBothWays() {
        val d = LocalDate.of(2026, 12, 19)
        assertEquals("2026-12-19", DailyNotes.title(d))
        assertEquals(d, DailyNotes.dateOf("2026-12-19"))
        assertEquals(d, DailyNotes.dateOf(" 2026-12-19 "))
        assertNull(DailyNotes.dateOf("2026-13-40"))
        assertNull(DailyNotes.dateOf("Chapter 2026-12-19"))
        assertNull(DailyNotes.dateOf("The crossing"))
    }

    @Test fun headingReadsAsADate() = assertEquals("Saturday 19 December 2026", DailyNotes.heading(LocalDate.of(2026, 12, 19), Locale.UK))

    @Test fun stripEndsWithTheCurrentWeekFromMonday() {
        val sat = LocalDate.of(2026, 12, 19)
        val days = DailyNotes.strip(sat)
        assertEquals(14, days.size)
        assertEquals(LocalDate.of(2026, 12, 7), days.first())
        assertEquals(LocalDate.of(2026, 12, 20), days.last())
        assertEquals(DayOfWeek.MONDAY, days.first().dayOfWeek)
        // A Sunday-first strip, one week, on a Sunday starts that day.
        val sun = LocalDate.of(2026, 12, 20)
        assertEquals(sun, DailyNotes.strip(sun, weeks = 1, firstDay = DayOfWeek.SUNDAY).first())
    }
}
