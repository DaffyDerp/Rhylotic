package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

class RemindersTest {
    @Test fun parseAndTextRoundTripLikeLibraries2() {
        val r = Reminders.parse("At due, 1 hour before, 9:30, 2 days before, 90 minutes before, 1 week before, nonsense")
        assertEquals(listOf(Reminder.AtDue, Reminder.Before(60), Reminder.AtTime(LocalTime.of(9, 30)), Reminder.Before(2880), Reminder.Before(90), Reminder.Before(10080)), r)
        assertEquals("at due, 1 hour before, 09:30, 2 days before, 90 minutes before, 1 week before", Reminders.text(r))
        assertEquals(listOf("At due time", "1 hour before", "9:30 AM that day"), r.take(3).map { it.label })
    }

    @Test fun firingTimesFollowTheDueDateAndDefaultTime() {
        val untimed = TaskLine.parseWhen("2026-12-20")!!
        val timed = TaskLine.parseWhen("2026-12-20 14:00")!!
        assertEquals(LocalDateTime.of(2026, 12, 20, 9, 0), Reminders.at(Reminder.AtDue, untimed))
        assertEquals(LocalDateTime.of(2026, 12, 20, 13, 0), Reminders.at(Reminder.Before(60), timed))
        assertEquals(LocalDateTime.of(2026, 12, 19, 9, 0), Reminders.at(Reminder.Before(1440), untimed))
        assertEquals(LocalDateTime.of(2026, 12, 20, 7, 30), Reminders.at(Reminder.AtTime(LocalTime.of(7, 30)), timed))
    }

    @Test fun upcomingSkipsDonePastAndIdlessTasks() {
        val body = "- [ ] Call the supplier [due:: 2026-12-20 14:00] [remind:: at due, 1 day before] [id:: call01]\n" +
            "- [x] Old [due:: 2026-12-21] [remind:: at due] [done:: 2026-12-18] [id:: old001]\n" +
            "- [ ] Earlier [due:: 2026-12-18 08:00] [remind:: at due] [id:: early1]\n" +
            "- [ ] No id [due:: 2026-12-21] [remind:: at due]"
        val up = Reminders.upcoming(Tasks.extract("n", "Shop", null, body), LocalDateTime.of(2026, 12, 18, 10, 0))
        assertEquals(listOf("call01#1", "call01#0"), up.map { it.key })
        assertEquals("Call the supplier", up[0].title)
        assertEquals(LocalDateTime.of(2026, 12, 19, 14, 0), up[0].at)
    }
}
