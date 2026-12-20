package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class NoteRemindersTest {
    private val at = LocalDateTime.of(2026, 12, 21, 9, 0)

    @Test fun writtenAsFrontMatterAndReadBack() {
        val md = "---\ngoal: 500\n---\nThe ferry left late."
        val set = NoteReminders.write(md, NoteReminder(at, ReminderRepeat.WEEK))
        assertEquals("---\ngoal: 500\nremind: 2026-12-21 09:00\nremind-repeat: week\n---\nThe ferry left late.", set)
        assertEquals(NoteReminder(at, ReminderRepeat.WEEK), NoteReminders.read(set))
        // Once: no repeat line; removing takes both lines and leaves the rest.
        val once = NoteReminders.write(set, NoteReminder(at.plusHours(9)))
        assertEquals("---\ngoal: 500\nremind: 2026-12-21 18:00\n---\nThe ferry left late.", once)
        assertEquals(md, NoteReminders.write(once, null))
        // A note with no front matter gets one, and loses it again.
        assertEquals("plain", NoteReminders.write(NoteReminders.write("plain", NoteReminder(at)), null))
        // A date alone means 9:00, as task reminders do; nonsense is no reminder.
        assertEquals(at, NoteReminders.read("---\nremind: 2026-12-21\n---\n")!!.at)
        assertNull(NoteReminders.read("---\nremind: soon\n---\n"))
    }

    @Test fun doneMovesARepeatToItsNextTimeToComeAndEndsAOneOff() {
        val now = LocalDateTime.of(2026, 12, 23, 10, 0)
        assertEquals(LocalDateTime.of(2026, 12, 28, 9, 0), NoteReminders.next(NoteReminder(at, ReminderRepeat.WEEK), now)!!.at)
        assertEquals(LocalDateTime.of(2026, 12, 24, 9, 0), NoteReminders.next(NoteReminder(at, ReminderRepeat.DAY), now)!!.at)
        assertEquals(LocalDateTime.of(2027, 1, 21, 9, 0), NoteReminders.next(NoteReminder(at, ReminderRepeat.MONTH), now)!!.at)
        assertNull(NoteReminders.next(NoteReminder(at), now))
    }

    @Test fun timesAsPeopleTypeThem() {
        assertEquals(LocalTime.of(9, 30), NoteReminders.parseTime("9:30"))
        assertEquals(LocalTime.of(18, 0), NoteReminders.parseTime("6 pm"))
        assertEquals(LocalTime.of(18, 30), NoteReminders.parseTime("6:30\u202FPM"))
        assertEquals(LocalTime.of(0, 15), NoteReminders.parseTime("12:15 am"))
        assertEquals(LocalTime.of(7, 5), NoteReminders.parseTime("07.05"))
        assertEquals(LocalTime.NOON, NoteReminders.parseTime("noon"))
        assertNull(NoteReminders.parseTime("25:00"))
        assertNull(NoteReminders.parseTime("13 pm"))
        assertNull(NoteReminders.parseTime("later"))
    }

    @Test fun labelsAndSuggestions() {
        val today = LocalDate.of(2026, 12, 20)
        assertEquals("Tomorrow 9:00 AM · every week", NoteReminders.fullLabel(NoteReminder(at, ReminderRepeat.WEEK), today).replace('\u202F', ' '))
        // Sunday afternoon: this evening, tomorrow (Monday) morning, and the Monday after.
        val s = NoteReminders.suggestions(LocalDateTime.of(2026, 12, 20, 14, 0))
        assertEquals(listOf("This evening", "Tomorrow morning", "Next week"), s.map { it.first })
        assertEquals(LocalDateTime.of(2026, 12, 21, 9, 0), s[1].second)
        assertEquals(LocalDateTime.of(2026, 12, 28, 9, 0), s[2].second)
        assertEquals(LocalDateTime.of(2026, 12, 21, 9, 0), NoteReminders.suggestions(LocalDateTime.of(2026, 12, 17, 9, 0))[2].second) // Thursday: the coming Monday
        // Late in the day there is no "this evening".
        assertEquals("Tomorrow morning", NoteReminders.suggestions(LocalDateTime.of(2026, 12, 20, 17, 45)).first().first)
    }
}
