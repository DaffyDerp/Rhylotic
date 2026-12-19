package com.daffyderp.rhylotic.core.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Tasks are checklist lines with inline fields, written the way Libraries 2 wrote them:
 * `- [ ] Water the ferns [due:: 2026-12-20] [repeat:: every week] [id:: k3x9a1]`.
 * A line with at least one field is a task; plain checkboxes stay plain checklists.
 */
object TaskLine {
    /** Field order when writing, as Libraries 2 kept it. */
    val ORDER = listOf("due", "start", "priority", "repeat", "remind", "estimate", "postponed", "created", "done", "next", "id")
    private val head = Regex("""^(\s*)([-*+]) \[( |x|X)](?:[ \t]|$)""")
    private val field = Regex("""[ \t]*\[(${ORDER.joinToString("|")})::[ \t]*([^\]\n]*?)[ \t]*(?:]|$)""")

    data class Parsed(val indent: Int, val done: Boolean, val prefix: String, val title: String, val fields: Map<String, String>) {
        val isTask: Boolean get() = fields.isNotEmpty()
    }

    fun parse(line: String): Parsed? {
        val h = head.find(line) ?: return null
        val fields = LinkedHashMap<String, String>()
        val cuts = mutableListOf<IntRange>()
        for (m in field.findAll(line)) {
            if (m.range.first < h.value.length - 1) continue
            fields[m.groupValues[1]] = m.groupValues[2]
            cuts += m.range
        }
        var rest = line.substring(h.value.length)
        for (c in cuts.reversed()) rest = rest.substring(0, c.first - h.value.length) + rest.substring(c.last + 1 - h.value.length)
        return Parsed(h.groupValues[1].replace("\t", "    ").length, h.groupValues[3] != " ", h.value.trimEnd(' ', '\t') + " ", rest.trim(), fields)
    }

    /** Sets fields (null or "" removes one) and optionally ticks or unticks the box. */
    fun write(line: String, changes: Map<String, String?>, done: Boolean? = null): String {
        val p = parse(line) ?: return line
        val f = LinkedHashMap(p.fields)
        for ((k, v) in changes) if (v.isNullOrEmpty()) f.remove(k) else f[k] = v
        var prefix = p.prefix
        if (done != null) prefix = prefix.replace(Regex("""\[( |x|X)]"""), if (done) "[x]" else "[ ]")
        val tail = ORDER.filter { f[it] != null }.joinToString(" ") { "[$it:: ${f[it]}]" }
        return (prefix + p.title).trimEnd() + if (tail.isNotEmpty()) " $tail" else if (p.title.isNotEmpty()) "" else " "
    }

    /** "2026-12-20" or "2026-12-20 14:30" (Libraries 2's due format). */
    data class When(val date: LocalDate, val time: LocalTime?) {
        override fun toString() = date.toString() + (time?.let { " %02d:%02d".format(it.hour, it.minute) } ?: "")
    }

    fun parseWhen(s: String?): When? {
        val m = Regex("""^(\d{4}-\d{2}-\d{2})(?:[ T](\d{1,2}):(\d{2}))?$""").find(s?.trim().orEmpty()) ?: return null
        val d = runCatching { LocalDate.parse(m.groupValues[1]) }.getOrNull() ?: return null
        val t = if (m.groupValues[2].isNotEmpty()) runCatching { LocalTime.of(m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull() else null
        return When(d, t)
    }
}

/** A repeat rule, parsed from Libraries 2's plain-English phrases ("every 2 weeks on Mon and Thu"). */
data class Repeat(
    val unit: String, // day, weekday, week, month, year
    val every: Int = 1,
    val days: List<DayOfWeek> = emptyList(),
    val nth: Int? = null, // 1..5, or -1 for last
    val nthDay: DayOfWeek? = null,
    val monthDay: Int? = null,
    val afterDone: Boolean = false,
) {
    companion object {
        private const val DAY = "(sunday|monday|tuesday|wednesday|thursday|friday|saturday|sun|mon|tues?|wed|thu(?:rs?)?|fri|sat)"
        private val numbers = mapOf("a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "other" to 2)
        private val nths = mapOf("first" to 1, "1st" to 1, "second" to 2, "2nd" to 2, "third" to 3, "3rd" to 3, "fourth" to 4, "4th" to 4, "fifth" to 5, "5th" to 5, "last" to -1)
        private fun num(s: String) = s.toIntOrNull() ?: numbers[s.lowercase()] ?: 1
        private fun day(s: String): DayOfWeek? = when (s.lowercase().take(3)) {
            "sun" -> DayOfWeek.SUNDAY; "mon" -> DayOfWeek.MONDAY; "tue" -> DayOfWeek.TUESDAY; "wed" -> DayOfWeek.WEDNESDAY
            "thu" -> DayOfWeek.THURSDAY; "fri" -> DayOfWeek.FRIDAY; "sat" -> DayOfWeek.SATURDAY; else -> null
        }
        /** Days in the order Libraries 2 sorted them: Monday first. */
        private fun days(s: String) = Regex(DAY).findAll(s).mapNotNull { day(it.value) }.distinct().sortedBy { it.value }.toList()
        private fun unit(s: String) = when { s.startsWith("day") -> "day"; s.startsWith("week") -> "week"; s.startsWith("month") -> "month"; else -> "year" }

        fun parse(text: String?): Repeat? {
            var t = text.orEmpty().lowercase().trim().replace(Regex("\\s+"), " ").removeSuffix(".")
            if (t.isEmpty()) return null
            Regex("""^(\d+|a|one|two|three|four|five|six|seven) (day|week|month)s? after (?:done|i finish(?: it)?|finishing|it'?s done)$""").find(t)?.let {
                return Repeat(it.groupValues[2], num(it.groupValues[1]), afterDone = true)
            }
            var afterDone = false
            t = t.replace(Regex(""" (?:when done|after (?:done|i finish(?: it)?|finishing|it'?s done))$""")) { afterDone = true; "" }
            t = when (t) { "daily" -> "every day"; "weekly" -> "every week"; "monthly" -> "every month"; "yearly", "annually" -> "every year"; "weekdays" -> "every weekday"; else -> t }
            if (!t.startsWith("every ")) return null
            t = t.removePrefix("every ")
            if (Regex("""^week ?days?$""").matches(t)) return Repeat("weekday")
            Regex("""^(first|second|third|fourth|fifth|last|1st|2nd|3rd|4th|5th) $DAY(?: of (?:the|every) month)?$""").find(t)?.let {
                return Repeat("month", nth = nths[it.groupValues[1]], nthDay = day(it.groupValues[2]), afterDone = afterDone)
            }
            if (Regex("""^$DAY(?:\s*(?:,|and|&)\s*$DAY)*$""").matches(t)) return Repeat("week", days = days(t), afterDone = afterDone)
            val m = Regex("""^(?:(\d+|other|two|three|four|five|six) )?(days?|weeks?|months?|years?)(?: on (?:the )?(.+))?$""").find(t) ?: return null
            var r = Repeat(unit(m.groupValues[2]), if (m.groupValues[1].isEmpty()) 1 else num(m.groupValues[1]), afterDone = afterDone)
            val on = m.groupValues[3]
            if (on.isNotEmpty()) {
                r = when (r.unit) {
                    "week" -> days(on).takeIf { it.isNotEmpty() }?.let { r.copy(days = it) } ?: return null
                    "month" -> Regex("""^(first|second|third|fourth|fifth|last|1st|2nd|3rd|4th|5th) $DAY$""").find(on)?.let { r.copy(nth = nths[it.groupValues[1]], nthDay = day(it.groupValues[2])) }
                        ?: Regex("""^(\d{1,2})(?:st|nd|rd|th)?$""").find(on)?.let { r.copy(monthDay = it.groupValues[1].toInt().coerceIn(1, 31)) }
                        ?: return null
                    else -> return null
                }
            }
            return r
        }

        private fun ordinal(n: Int) = "$n" + if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
        private fun name(d: DayOfWeek) = d.name.lowercase().replaceFirstChar { it.uppercase() }
    }

    /** Libraries 2's wording (cr), so a rule round-trips to the same text. */
    fun describe(): String {
        fun n(word: String, k: Int) = if (k == 1) word else "$k ${word}s"
        if (afterDone) return "$every ${if (unit == "weekday") "day" else unit}${if (every == 1) "" else "s"} after done"
        if (unit == "weekday") return "every weekday"
        if (unit == "week" && days.isNotEmpty()) {
            val names = days.map(::name)
            return "every ${n("week", every)} on " + if (names.size > 1) names.dropLast(1).joinToString(", ") + " and " + names.last() else names[0]
        }
        if (unit == "month" && nth != null && nthDay != null) return "every ${n("month", every)} on the ${if (nth < 0) "last" else ordinal(nth)} ${name(nthDay)}"
        if (unit == "month" && monthDay != null) return "every ${n("month", every)} on the ${ordinal(monthDay)}"
        return "every ${n(unit, every)}"
    }

    /** The next due date after completing on [today], from the old due [due] (Libraries 2's u8). */
    fun next(due: LocalDate?, today: LocalDate): LocalDate {
        val base = if (afterDone || due == null) today else due
        if (afterDone) return when (unit) {
            "month" -> addMonths(base, every, null); "year" -> base.plusYears(every.toLong())
            else -> base.plusDays(every.toLong() * if (unit == "week") 7 else 1)
        }
        return when (unit) {
            "day" -> base.plusDays(every.toLong())
            "weekday" -> { var d = base.plusDays(1); while (d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY) d = d.plusDays(1); d }
            "week" -> if (days.isEmpty()) base.plusWeeks(every.toLong()) else {
                val later = days.filter { it.value > base.dayOfWeek.value }.minByOrNull { it.value }
                val monday = base.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                if (later != null) monday.plusDays(later.value - 1L) else monday.plusWeeks(every.toLong()).plusDays(days.minOf { it.value } - 1L)
            }
            "month" -> if (nth != null && nthDay != null) nthWeekday(YearMonth.from(base).plusMonths(every.toLong()), nthDay, nth) else addMonths(base, every, monthDay ?: (due ?: base).dayOfMonth)
            "year" -> base.plusYears(every.toLong())
            else -> base.plusDays(1)
        }
    }

    private fun addMonths(d: LocalDate, k: Int, day: Int?): LocalDate {
        val ym = YearMonth.from(d).plusMonths(k.toLong())
        return ym.atDay(minOf(day ?: d.dayOfMonth, ym.lengthOfMonth()))
    }

    private fun nthWeekday(ym: YearMonth, dow: DayOfWeek, n: Int): LocalDate =
        if (n > 0) {
            var d = ym.atDay(1).with(TemporalAdjusters.nextOrSame(dow)).plusWeeks(n - 1L)
            while (d.month != ym.month) d = d.minusWeeks(1)
            d
        } else ym.atEndOfMonth().with(TemporalAdjusters.previousOrSame(dow))
}

enum class TaskBucket(val label: String) { OVERDUE("Overdue"), TODAY("Today"), TOMORROW("Tomorrow"), WEEK("This week"), LATER("Later"), NONE("No date"), DONE("Done") }

/** One task found in a note. */
data class TaskItem(
    val noteId: String,
    val noteTitle: String,
    val folderId: String?,
    /** 0-based line in the note body. */
    val line: Int,
    val text: String,
    val done: Boolean,
    val due: TaskLine.When?,
    val start: TaskLine.When?,
    val priority: String?,
    val repeat: Repeat?,
    val repeatRaw: String,
    val remind: String,
    val doneAt: LocalDate?,
    val id: String?,
    val postponed: Int,
    val subDone: Int,
    val subTotal: Int,
) {
    val key: String get() = noteId + ":" + (id ?: "L$line")

    /** [now] decides whether a task timed for today is already overdue; without it, today's tasks count as today. */
    fun bucket(today: LocalDate, now: LocalTime = LocalTime.MIN): TaskBucket? {
        if (done) return if (doneAt != null && ChronoUnit.DAYS.between(doneAt, today) <= 7) TaskBucket.DONE else null
        val d = due?.date ?: start?.date ?: return TaskBucket.NONE
        if (due != null && (due.date.isBefore(today) || (due.date == today && due.time != null && due.time.isBefore(now)))) return TaskBucket.OVERDUE
        val days = ChronoUnit.DAYS.between(today, d)
        return when { days <= 0 -> TaskBucket.TODAY; days == 1L -> TaskBucket.TOMORROW; days < 7 -> TaskBucket.WEEK; else -> TaskBucket.LATER }
    }
}

object Tasks {
    private val fence = Regex("""^\s*(```|~~~)""")

    /** Every task in a note, skipping code blocks; subtasks are counted for their parent. */
    fun extract(noteId: String, title: String, folderId: String?, body: String): List<TaskItem> {
        if (!body.contains("::")) return emptyList()
        val lines = body.split("\n")
        val out = mutableListOf<TaskItem>()
        var inCode = false
        for ((i, l) in lines.withIndex()) {
            if (fence.containsMatchIn(l)) { inCode = !inCode; continue }
            if (inCode) continue
            val p = TaskLine.parse(l) ?: continue
            if (!p.isTask) continue
            var subDone = 0; var subTotal = 0
            var j = i + 1
            while (j < lines.size && lines[j].isNotBlank()) {
                val indent = lines[j].takeWhile { it == ' ' || it == '\t' }.replace("\t", "    ").length
                if (indent <= p.indent) break
                TaskLine.parse(lines[j])?.let { subTotal++; if (it.done) subDone++ }
                j++
            }
            val f = p.fields
            out += TaskItem(
                noteId, title, folderId, i, p.title, p.done,
                TaskLine.parseWhen(f["due"]), TaskLine.parseWhen(f["start"]),
                f["priority"]?.lowercase()?.takeIf { it in setOf("high", "medium", "low") },
                Repeat.parse(f["repeat"]), f["repeat"].orEmpty(), f["remind"].orEmpty(),
                f["done"]?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                f["id"], f["postponed"]?.toIntOrNull() ?: 0, subDone, subTotal,
            )
        }
        return out
    }

    /** Finds a task's line again after edits: by id first, then by its old line number. */
    fun locate(lines: List<String>, t: TaskItem): Int {
        t.id?.let { id -> lines.indexOfFirst { "[id:: $id]" in it }.takeIf { it >= 0 }?.let { return it } }
        return if (t.line < lines.size && TaskLine.parse(lines[t.line]) != null) t.line else -1
    }

    /**
     * Ticks or unticks the task at [index] (Libraries 2's n1). Completing a repeating task
     * inserts its next copy above it, due on the next date, with open subtasks; unticking
     * removes that copy if it is still open. [newId] makes ids (6 letters/digits).
     */
    fun toggle(lines: MutableList<String>, index: Int, today: LocalDate, newId: () -> String): Boolean {
        val p = TaskLine.parse(lines[index]) ?: return false
        if (p.done) {
            val next = p.fields["next"]
            lines[index] = TaskLine.write(lines[index], mapOf("done" to null, "next" to null), done = false)
            if (next != null) {
                val g = lines.indexOfFirst { "[id:: $next]" in it }
                val copy = if (g >= 0) TaskLine.parse(lines[g]) else null
                if (copy != null && !copy.done) {
                    val indent = { s: String -> s.takeWhile { it == ' ' }.length }
                    var end = g + 1
                    while (end < lines.size && lines[end].isNotBlank() && indent(lines[end]) > indent(lines[g]) && TaskLine.parse(lines[end]) != null) end++
                    repeat(end - g) { lines.removeAt(g) }
                }
            }
            return true
        }
        val rule = Repeat.parse(p.fields["repeat"])
        if (rule == null) {
            val ownId = if (p.fields["id"] == null) mapOf("id" to newId()) else emptyMap()
            lines[index] = TaskLine.write(lines[index], mapOf("done" to today.toString()) + ownId, done = true)
            return true
        }
        val due = TaskLine.parseWhen(p.fields["due"])
        val start = TaskLine.parseWhen(p.fields["start"])
        var r = rule
        if (r.unit == "month" && r.nth == null && r.monthDay == null && due != null && due.date.dayOfMonth > 28) r = r.copy(monthDay = due.date.dayOfMonth)
        val nextDue = r.next(due?.date, today)
        val gap = if (due != null && start != null) ChronoUnit.DAYS.between(start.date, due.date) else null
        // The copy's id is made first, then the original's if it had none (Libraries 2's order).
        val id = newId()
        val ownId = if (p.fields["id"] == null) mapOf("id" to newId()) else emptyMap()
        val copy = TaskLine.write(lines[index], mapOf(
            "due" to TaskLine.When(nextDue, due?.time).toString(),
            "start" to start?.let { TaskLine.When(nextDue.minusDays(gap ?: 0), it.time).toString() },
            "repeat" to if (r.describe() != rule.describe()) r.describe() else p.fields["repeat"],
            "id" to id, "done" to null, "next" to null, "postponed" to null,
        ), done = false)
        val subs = mutableListOf<String>()
        var m = index + 1
        while (m < lines.size && lines[m].isNotBlank() && lines[m].takeWhile { it == ' ' || it == '\t' }.replace("\t", "    ").length > p.indent) {
            subs += if (TaskLine.parse(lines[m]) != null) lines[m].replace(Regex("""\[(x|X)]"""), "[ ]") else lines[m]
            m++
        }
        lines[index] = TaskLine.write(lines[index], mapOf("done" to today.toString(), "next" to id) + ownId, done = true)
        lines.addAll(index, listOf(copy) + subs)
        return true
    }

    /** "Today", "Tomorrow", "Yesterday", a weekday this week, or "Mon, Dec 21" (Libraries 2's qn). */
    fun dueLabel(w: TaskLine.When, today: LocalDate): String {
        val d = ChronoUnit.DAYS.between(today, w.date)
        val day = when {
            d == 0L -> "Today"; d == 1L -> "Tomorrow"; d == -1L -> "Yesterday"
            d in 2..6 -> w.date.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
            else -> {
                val wd = w.date.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
                val mo = w.date.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
                if (w.date.year == today.year) "$wd, $mo ${w.date.dayOfMonth}" else "$mo ${w.date.dayOfMonth}, ${w.date.year}"
            }
        }
        return day + (w.time?.let { " " + TemplateEngine.formatTime(java.time.LocalDateTime.of(w.date, it)) } ?: "")
    }

    private val idChars = "abcdefghijklmnopqrstuvwxyz0123456789"
    fun newId(taken: Set<String> = emptySet(), random: kotlin.random.Random = kotlin.random.Random): String {
        while (true) {
            val id = (1..6).map { idChars[random.nextInt(idChars.length)] }.joinToString("")
            if (id !in taken) return id
        }
    }
}
