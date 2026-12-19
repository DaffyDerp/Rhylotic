package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** Expected values come from Libraries 2's own code (tools/l2_tasks.js) run on the same inputs. */
class TasksTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun rep(text: String, due: String?, today: String): Pair<String, String>? =
        Repeat.parse(text)?.let { it.describe() to it.next(due?.let(::d), d(today)).toString() }

    @Test fun repeatRulesMatchLibraries2() {
        assertEquals("every day" to "2026-12-19", rep("every day", "2026-12-18", "2026-12-18"))
        assertEquals("every weekday" to "2026-12-21", rep("every weekday", "2026-12-18", "2026-12-18"))
        assertEquals("every 2 weeks on Monday and Thursday" to "2026-12-28", rep("every 2 weeks on mon and thu", "2026-12-17", "2026-12-18"))
        assertEquals("every week on Tuesday and Friday" to "2026-12-22", rep("every week on tue, fri", "2026-12-18", "2026-12-18"))
        assertEquals("every month on the last Friday" to "2027-01-29", rep("every month on the last friday", "2026-12-25", "2026-12-26"))
        assertEquals("every month on the 31st" to "2027-01-31", rep("every month on the 31st", "2026-12-31", "2026-12-31"))
        assertEquals("every month" to "2026-02-28", rep("monthly", "2026-01-31", "2026-02-01"))
        assertEquals("3 days after done" to "2026-12-21", rep("3 days after done", "2026-12-01", "2026-12-18"))
        assertEquals("every year" to "2025-02-28", rep("every year", "2024-02-29", "2026-12-18"))
        assertEquals("2 weeks after done" to "2027-01-01", rep("every other week when done", "2026-12-01", "2026-12-18"))
        assertEquals("every month on the 1st Monday" to "2027-01-04", rep("every first monday of the month", "2026-12-07", "2026-12-07"))
        assertNull(rep("sometimes", null, "2026-12-18"))
    }

    @Test fun writingFieldsMatchesLibraries2() {
        assertEquals("- [ ] Water ferns [due:: 2026-12-20] [priority:: high] [repeat:: every week]",
            TaskLine.write("- [ ] Water ferns [due:: 2026-12-20]", mapOf("priority" to "high", "repeat" to "every week")))
        assertEquals("  * [ ] Done thing [id:: abc123]",
            TaskLine.write("  * [x] Done thing [done:: 2026-12-01] [id:: abc123]", mapOf("done" to null), done = false))
        assertEquals("- [ ] [due:: 2026-12-20]", TaskLine.write("- [ ] ", mapOf("due" to "2026-12-20")))
    }

    private fun toggle(body: String, line: Int, today: String): String {
        var n = 0
        val lines = body.split("\n").toMutableList()
        Tasks.toggle(lines, line, d(today)) { "id" + (++n).toString().padStart(4, '0') }
        return lines.joinToString("\n")
    }

    @Test fun completingMatchesLibraries2() {
        assertEquals(
            "# List\n- [ ] Pay rent [due:: 2027-01-01] [repeat:: every month] [id:: id0001]\n  - [ ] Check balance\n  - [ ] Transfer\n" +
                "- [x] Pay rent [due:: 2026-12-01] [repeat:: every month] [done:: 2026-12-03] [next:: id0001] [id:: id0002]\n  - [x] Check balance\n  - [ ] Transfer\nAfter",
            toggle("# List\n- [ ] Pay rent [due:: 2026-12-01] [repeat:: every month]\n  - [x] Check balance\n  - [ ] Transfer\nAfter", 1, "2026-12-03"),
        )
        assertEquals(
            "- [x] Call Aunt May [due:: 2026-12-18 09:30] [start:: 2026-12-16] [done:: 2026-12-18] [id:: id0001]",
            toggle("- [ ] Call Aunt May [due:: 2026-12-18 09:30] [start:: 2026-12-16]", 0, "2026-12-18"),
        )
        assertEquals(
            "- [ ] Water ferns [due:: 2026-12-21] [repeat:: every 3 days] [id:: id0001]\n- [x] Water ferns [due:: 2026-12-18] [repeat:: every 3 days] [done:: 2026-12-19] [next:: id0001] [id:: aaaaaa]",
            toggle("- [ ] Water ferns [due:: 2026-12-18] [repeat:: every 3 days] [id:: aaaaaa]", 0, "2026-12-19"),
        )
    }

    @Test fun untickingARepeatRemovesItsOpenCopy() {
        val done = toggle("- [ ] Water ferns [due:: 2026-12-18] [repeat:: every 3 days] [id:: aaaaaa]\n  - [ ] Mist too\nEnd", 0, "2026-12-19")
        val lines = done.split("\n").toMutableList()
        val at = lines.indexOfFirst { it.startsWith("- [x]") }
        Tasks.toggle(lines, at, d("2026-12-19")) { "zzzzzz" }
        assertEquals("- [ ] Water ferns [due:: 2026-12-18] [repeat:: every 3 days] [id:: aaaaaa]\n  - [ ] Mist too\nEnd", lines.joinToString("\n"))
    }

    @Test fun extractFindsTasksBucketsAndSubtasks() {
        val body = "Intro\n- [ ] Plain checkbox\n- [ ] Pay rent [due:: 2026-12-17] [priority:: high]\n  - [x] Check\n  - [ ] Send\n```\n- [ ] Not a task [due:: 2026-12-18]\n```\n- [x] Old [done:: 2026-12-15] [id:: old001]\n- [ ] Someday [repeat:: weekly]"
        val ts = Tasks.extract("n", "Bills", null, body)
        assertEquals(listOf("Pay rent", "Old", "Someday"), ts.map { it.text })
        val today = d("2026-12-18")
        assertEquals(TaskBucket.OVERDUE, ts[0].bucket(today))
        assertEquals(1 to 2, ts[0].subDone to ts[0].subTotal)
        assertEquals("high", ts[0].priority)
        assertEquals(TaskBucket.DONE, ts[1].bucket(today))
        assertEquals(TaskBucket.NONE, ts[2].bucket(today))
        assertEquals("every week", ts[2].repeat!!.describe())
        assertEquals(8, Tasks.locate(body.split("\n"), ts[1]))
        assertEquals("Yesterday", Tasks.dueLabel(ts[0].due!!, today))
        assertEquals("Mon, Dec 28", Tasks.dueLabel(TaskLine.When(d("2026-12-28"), null), today))
        assertEquals("Today 9:30 AM", Tasks.dueLabel(TaskLine.parseWhen("2026-12-18 09:30")!!, today))
    }
}
