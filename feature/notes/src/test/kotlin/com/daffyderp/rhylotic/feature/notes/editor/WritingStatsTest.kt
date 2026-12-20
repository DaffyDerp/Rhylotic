package com.daffyderp.rhylotic.feature.notes.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class WritingStatsTest {
    private val today = LocalDate.of(2026, 12, 19)

    @Test fun countsWordsAddedNotDeleted() {
        val s = WritingStats()
        s.record(100, 160, today)
        s.record(160, 120, today) // revising doesn't take words away
        s.record(120, 130, today)
        assertEquals(70, s.wordsOn(today))
    }

    @Test fun streaksCountConsecutiveDays() {
        val s = WritingStats()
        for (d in 1..4L) s.record(0, 80, today.minusDays(d))
        assertEquals(4, s.streak(today)) // today not started yet: the streak still stands
        s.record(0, 60, today)
        assertEquals(5, s.streak(today))
        s.record(0, 10, today.minusDays(6))
        assertEquals(5, s.streak(today))
    }

    @Test fun aSmallDayBreaksTheStreak() {
        val s = WritingStats()
        s.record(0, 80, today.minusDays(1)); s.record(0, 20, today.minusDays(2)); s.record(0, 80, today.minusDays(3))
        assertEquals(1, s.streak(today))
    }

    @Test fun theSessionLine() {
        val s = WritingStats()
        assertNull(s.line(today))
        s.record(0, 1, today)
        assertEquals("1 word today", s.line(today))
        s.record(1, 1_312, today)
        for (d in 1..3L) s.record(0, 100, today.minusDays(d))
        assertEquals("1,312 words today  ·  4-day streak", s.line(today))
    }

    @Test fun encodesAndForgetsOldDays() {
        val s = WritingStats()
        s.record(0, 100, today.minusDays(400))
        s.record(0, 200, today)
        val back = WritingStats.decode(s.encode())
        assertEquals(200, back.wordsOn(today))
        assertEquals(0, back.wordsOn(today.minusDays(400)))
        assertEquals(0, WritingStats.decode("garbage;2026-13-40=5").wordsOn(today))
    }

    /** Statistics: the longest run, the last days for the chart, and this week (Monday on). */
    @Test fun longestStreakLastDaysAndThisWeek() {
        val s = WritingStats()
        for (d in 20L..26L) s.record(0, 100, today.minusDays(d)) // seven days in a row, weeks ago
        s.record(0, 10, today.minusDays(12)) // too little to count
        for (d in 0L..2L) s.record(0, 200, today.minusDays(d))
        assertEquals(7, s.longestStreak())
        assertEquals(3, s.streak(today))
        val last = s.lastDays(5, today)
        assertEquals(listOf(today.minusDays(4) to 0, today.minusDays(3) to 0, today.minusDays(2) to 200, today.minusDays(1) to 200, today to 200), last)
        // 19 Dec 2026 is a Saturday: Monday the 14th to today.
        s.record(0, 5, LocalDate.of(2026, 12, 13)) // Sunday before: not this week
        assertEquals(600, s.thisWeek(today))
        assertEquals(700 + 10 + 600 + 5, s.total)
    }
}
