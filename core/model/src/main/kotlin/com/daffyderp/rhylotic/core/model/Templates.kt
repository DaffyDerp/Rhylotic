package com.daffyderp.rhylotic.core.model

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/**
 * A recipe for new notes. [newTitle] and [body] may hold placeholders:
 * `{{date}}`, `{{date+1}}`, `{{date:MMM D}}`, `{{time}}`, `{{title}}`, `{{cursor}}`,
 * `{{ask:Question}}`. The grammar is Libraries 2's, so imported templates behave the same.
 */
data class NoteTemplate(
    val id: String,
    val name: String,
    val description: String = "",
    val newTitle: String = "",
    val body: String = "",
    /** Front-matter properties the new note gets (values may hold placeholders). */
    val props: Map<String, String> = emptyMap(),
    val category: String = "",
    val builtIn: Boolean = false,
    /** Extra words that help search find it. */
    val keywords: String = "",
) {
    /** The questions to ask before creating a note from it, in order, without repeats. */
    val questions: List<String> get() = TemplateEngine.questions(newTitle, body, *props.values.toTypedArray())

    fun matches(query: String): Boolean {
        val q = query.trim().lowercase()
        return q.isEmpty() || "$name $category $description $keywords".lowercase().contains(q)
    }
}

/** What a template produces: a title, the body (front matter included) and where to put the cursor. */
data class FilledTemplate(val title: String, val body: String, val cursor: Int?)

object TemplateEngine {
    private val token = Regex("""\{\{\s*(date|time|title|cursor|ask)\s*([+-]\s*\d+)?\s*(?::([^}]*))?\}\}""", RegexOption.IGNORE_CASE)
    const val DEFAULT_DATE = "dddd, MMMM D, YYYY"

    /** Marks an empty answer, so the emphasis around it can be cleaned up afterwards. */
    private const val EMPTY = "\u0000"
    private const val CURSOR = "\u0001"
    private const val MARKS = """\*\*|__|==|~~|\*|_|`"""

    fun questions(vararg texts: String): List<String> {
        val out = mutableListOf<String>()
        for (t in texts) for (m in token.findAll(t)) {
            if (!m.groupValues[1].equals("ask", true)) continue
            val q = m.groupValues[3].trim()
            if (q.isNotEmpty() && out.none { it.equals(q, true) }) out += q
        }
        return out
    }

    data class Expanded(val text: String, val cursor: Int?)

    fun expand(text: String, title: String = "", answers: Map<String, String> = emptyMap(), now: LocalDateTime = LocalDateTime.now()): Expanded {
        val byKey = answers.mapKeys { it.key.lowercase() }
        val sb = StringBuilder()
        var last = 0
        var cursorPlaced = false
        for (m in token.findAll(text)) {
            sb.append(text, last, m.range.first)
            last = m.range.last + 1
            val kind = m.groupValues[1].lowercase()
            val arg = m.groupValues[3].trim()
            val lineStart = text.lastIndexOf('\n', m.range.first) + 1
            val inTable = Regex("""^\s*\|""").containsMatchIn(text.substring(lineStart, m.range.first + 1))
            fun value(v: String?): String {
                val t = v?.trim().orEmpty()
                return if (t.isEmpty()) EMPTY else if (inTable) t.replace("|", "\\|") else t
            }
            when (kind) {
                "cursor" -> if (!cursorPlaced) { cursorPlaced = true; sb.append(CURSOR) }
                "date" -> {
                    val shift = m.groupValues[2].replace(Regex("\\s+"), "").toLongOrNull() ?: 0
                    sb.append(formatDate(now.plusDays(shift), arg.ifEmpty { DEFAULT_DATE }))
                }
                "time" -> sb.append(formatTime(now))
                "title" -> sb.append(value(title))
                "ask" -> sb.append(value(byKey[arg.lowercase()]))
            }
        }
        val joined = cleanEmpties(sb.append(text, last, text.length).toString())
        val at = joined.indexOf(CURSOR)
        return Expanded(joined.replace(CURSOR, ""), at.takeIf { it >= 0 })
    }

    /** An unanswered question leaves no stray `** **` or dangling space behind (as Libraries 2 did). */
    private fun cleanEmpties(s: String): String = s
        .replace(Regex("""[ \t]*($MARKS)[ \t]*$EMPTY[ \t]*\1(?=[?.!,:;)]|$)""", RegexOption.MULTILINE), "")
        .replace(Regex("""($MARKS)[ \t]*$EMPTY[ \t]*\1"""), "")
        .replace(Regex("""($MARKS)$EMPTY[ \t]*"""), "$1")
        .replace(Regex("""[ \t]*$EMPTY($MARKS)"""), "$1")
        .replace(Regex("""[ \t]+$EMPTY(?=[?.!,:;)])"""), "")
        .replace(EMPTY, "")

    fun formatDate(d: LocalDateTime, pattern: String = DEFAULT_DATE): String =
        Regex("YYYY|YY|MMMM|MMM|MM|M|dddd|ddd|DD|D").replace(pattern) { m ->
            when (m.value) {
                "YYYY" -> d.year.toString()
                "YY" -> d.year.toString().takeLast(2)
                "MMMM" -> d.month.full()
                "MMM" -> d.month.full().take(3)
                "MM" -> d.monthValue.toString().padStart(2, '0')
                "M" -> d.monthValue.toString()
                "dddd" -> d.dayOfWeek.full()
                "ddd" -> d.dayOfWeek.full().take(3)
                "DD" -> d.dayOfMonth.toString().padStart(2, '0')
                else -> d.dayOfMonth.toString()
            }
        }

    fun formatTime(t: LocalDateTime): String {
        val h = t.hour % 12
        return "${if (h == 0) 12 else h}:${t.minute.toString().padStart(2, '0')} ${if (t.hour < 12) "AM" else "PM"}"
    }

    private fun Month.full() = getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    private fun DayOfWeek.full() = getDisplayName(TextStyle.FULL, Locale.ENGLISH)

    /**
     * Fills a template. The title falls back to the template's name when its pattern
     * needs an answer that wasn't given (as Libraries 2 did); props become front matter.
     */
    fun fill(t: NoteTemplate, answers: Map<String, String> = emptyMap(), now: LocalDateTime = LocalDateTime.now()): FilledTemplate {
        val pattern = t.newTitle.trim().ifEmpty { t.name }
        val needed = questions(pattern)
        val title = if (needed.any { q -> answers.entries.none { it.key.equals(q, true) && it.value.isNotBlank() } }) t.name
        else expand(pattern, answers = answers, now = now).text.replace(Regex("\\s+"), " ").trim().ifEmpty { t.name }
        val props = t.props.mapValues { expand(it.value, title, answers, now).text.trim() }.filterValues { it.isNotEmpty() }
        val front = if (props.isEmpty()) "" else "---\n" + props.entries.joinToString("\n") { "${it.key}: ${it.value}" } + "\n---\n"
        val body = expand(t.body.removePrefix("\n"), title, answers, now)
        return FilledTemplate(title, front + body.text, body.cursor?.let { it + front.length })
    }

    // ---- Templates kept as notes ----

    private val frontMatter = Regex("""\A---\n(.*?)\n---\n?""", RegexOption.DOT_MATCHES_ALL)
    const val KEY_NEW_TITLE = "new-title"
    const val KEY_DESCRIPTION = "description"
    const val KEY_TEMPLATE_PROP = "prop-"

    /**
     * A note in the Templates folder is a template. Its own front matter holds
     * `new-title:` and `description:`; `prop-<name>:` lines become the new note's properties.
     */
    fun fromNote(id: String, name: String, md: String): NoteTemplate {
        val m = frontMatter.find(md)
        val fields = linkedMapOf<String, String>()
        m?.groupValues?.get(1)?.lines()?.forEach { line ->
            val i = line.indexOf(':')
            if (i > 0) fields[line.substring(0, i).trim().lowercase()] = line.substring(i + 1).trim()
        }
        val body = if (m != null) md.substring(m.range.last + 1) else md
        return NoteTemplate(
            id = id, name = name.ifBlank { "Untitled template" },
            description = fields[KEY_DESCRIPTION].orEmpty(),
            newTitle = fields[KEY_NEW_TITLE].orEmpty(),
            body = body,
            props = fields.filterKeys { it.startsWith(KEY_TEMPLATE_PROP) }.mapKeys { it.key.removePrefix(KEY_TEMPLATE_PROP) },
        )
    }

    /** The reverse of [fromNote]: how a template is written into a note. */
    fun toNoteBody(t: NoteTemplate): String {
        val lines = buildList {
            if (t.newTitle.isNotBlank()) add("$KEY_NEW_TITLE: ${t.newTitle.trim()}")
            if (t.description.isNotBlank()) add("$KEY_DESCRIPTION: ${t.description.trim()}")
            t.props.forEach { (k, v) -> add("$KEY_TEMPLATE_PROP$k: $v") }
        }
        return (if (lines.isEmpty()) "" else "---\n" + lines.joinToString("\n") + "\n---\n") + t.body
    }
}
