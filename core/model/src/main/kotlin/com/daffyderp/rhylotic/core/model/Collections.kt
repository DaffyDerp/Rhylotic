package com.daffyderp.rhylotic.core.model

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.round

/** A folder can be a collection: its notes are items with typed fields (Libraries 2's model). */
data class NoteCollection(
    val item: String = "item",
    val items: String = "items",
    val icon: String = "",
    val starter: String = "",
    val fields: List<CollectionField> = emptyList(),
    val views: List<CollectionView> = emptyList(),
    /** The view shown first. */
    val view: String? = null,
    /** Notes in subfolders count too (Libraries 2 default). */
    val deep: Boolean = true,
) {
    fun field(idOrKey: String): CollectionField? = fields.firstOrNull { it.id == idOrKey } ?: fields.firstOrNull { it.key == idOrKey }
    val defaultView: CollectionView? get() = views.firstOrNull { it.id == view } ?: views.firstOrNull()
}

enum class FieldType(val wire: String, val label: String, val numeric: Boolean = false) {
    TEXT("text", "Text"), NUMBER("number", "Number", true), MONEY("money", "Money", true), PERCENT("percent", "Percent", true),
    RATING("rating", "Rating (stars)", true), DATE("date", "Date"), DATERANGE("daterange", "Date range"),
    CHOICE("choice", "Choice"), CHOICES("choices", "Several choices"), YESNO("yesno", "Yes or no"),
    PROGRESS("progress", "Progress bar", true), URL("url", "Link"), PICTURE("picture", "Picture"), FILE("file", "File"),
    NOTE("note", "Link to a note"), CALC("calc", "Calculated", true);

    companion object { fun of(wire: String?): FieldType = entries.firstOrNull { it.wire == wire } ?: TEXT }
}

data class ChoiceOption(val name: String, val color: Int = 0)

data class Calc(val kind: String, val fields: List<String> = emptyList(), val a: String? = null, val b: String? = null, val expr: String? = null)

data class CollectionField(
    val id: String,
    val name: String,
    val type: FieldType,
    val key: String,
    val options: List<ChoiceOption> = emptyList(),
    val max: Int? = null,
    val currency: String = "$",
    val calc: Calc? = null,
    /** For calc fields: number, money, percent or days. */
    val format: String = "number",
    val hidden: Boolean = false,
)

enum class ViewType(val wire: String, val label: String) {
    GALLERY("gallery", "Gallery"), TABLE("table", "Table"), BOARD("board", "Board"), LIST("list", "List"), CALENDAR("calendar", "Calendar");
    companion object { fun of(wire: String?): ViewType = entries.firstOrNull { it.wire == wire } ?: LIST }
}

data class SortSpec(val field: String, val descending: Boolean = false)

data class CollectionView(
    val id: String,
    val name: String,
    val type: ViewType,
    val sort: List<SortSpec> = emptyList(),
    /** Field ids shown on cards/rows; null means all (tables). */
    val visible: List<String>? = null,
    val board: String? = null,
    val date: String? = null,
    val cover: String? = null,
    /** Libraries 2's view filters: all must match, or any with [matchAny]. */
    val filters: List<FilterSpec> = emptyList(),
    val matchAny: Boolean = false,
    /** Table footer per field: sum, avg, min, max, filled or none (absent means the field's default). */
    val totals: Map<String, String> = emptyMap(),
)

/** One filter, as Libraries 2 stored it: a field id (or "title"), an operator, and a value when the operator needs one. */
data class FilterSpec(val field: String, val op: String, val value: String? = null)

/** A value as front matter holds it: one string, or a list. */
sealed interface PropValue {
    data class One(val value: String) : PropValue
    data class Many(val values: List<String>) : PropValue
    val strings: List<String> get() = when (this) { is One -> listOf(value); is Many -> values }
}

/** Reading and writing a note's front-matter properties without disturbing its other lines. */
object Props {
    private val block = Regex("""\A\uFEFF?---\r?\n([\s\S]*?)\r?\n---[ \t]*(\r?\n|$)""")
    private val keyLine = Regex("""^([^\s:#][^:]*):(.*)$""")

    /**
     * The front-matter block of [md], looked for only within its first [Markdown.FRONT_MATTER_REACH]
     * characters: a note opening with a `---` that never closes is read that far, not to its end
     * (this runs at every keystroke, for the word goal and a collection's fields).
     */
    private fun findBlock(md: String): MatchResult? {
        if (md.length <= Markdown.FRONT_MATTER_REACH) return block.find(md)
        val head = md.substring(0, Markdown.FRONT_MATTER_REACH)
        val m = block.find(head) ?: return null
        // Closed exactly at the cut: whether the line really ends there needs the next character.
        return if (m.range.last + 1 < head.length) m else block.find(md.substring(0, Markdown.FRONT_MATTER_REACH + 2))
    }

    fun read(md: String): Map<String, PropValue> {
        val m = findBlock(md) ?: return emptyMap()
        val out = LinkedHashMap<String, PropValue>()
        val lines = m.groupValues[1].lines()
        var i = 0
        while (i < lines.size) {
            val k = keyLine.find(lines[i]) ?: run { i++; null } ?: continue
            val key = k.groupValues[1].trim()
            val rest = k.groupValues[2].trim()
            i++
            val items = mutableListOf<String>()
            while (rest.isEmpty() && i < lines.size && Regex("""^\s*- """).containsMatchIn(lines[i])) {
                items += unquote(lines[i].trimStart().removePrefix("- ").trim()); i++
            }
            out[key] = when {
                rest.startsWith("[") && rest.endsWith("]") -> PropValue.Many(splitInline(rest.drop(1).dropLast(1)))
                rest.isEmpty() && items.isNotEmpty() -> PropValue.Many(items)
                else -> PropValue.One(unquote(rest))
            }
        }
        return out
    }

    private fun splitInline(s: String): List<String> {
        val out = mutableListOf<String>(); val cur = StringBuilder(); var q: Char? = null
        for (c in s) {
            when {
                q != null -> { if (c == q) q = null; cur.append(c) }
                c == '"' || c == '\'' -> { q = c; cur.append(c) }
                c == ',' -> { out += unquote(cur.toString().trim()); cur.clear() }
                else -> cur.append(c)
            }
        }
        if (cur.isNotBlank()) out += unquote(cur.toString().trim())
        return out.filter { it.isNotEmpty() }
    }

    fun unquote(s: String): String = when {
        s.length >= 2 && s.startsWith('"') && s.endsWith('"') -> s.substring(1, s.length - 1).replace("\\\"", "\"").replace("\\\\", "\\")
        s.length >= 2 && s.startsWith('\'') && s.endsWith('\'') -> s.substring(1, s.length - 1).replace("''", "'")
        else -> s
    }

    private fun quoteIfNeeded(v: String): String =
        if (v.isEmpty() || Regex("""^[\s\-?:,\[\]{}#&*!|>'"%@`]|: |\s#|\s$""").containsMatchIn(v) || v in setOf("true", "false", "null", "yes", "no")) "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\"" else v

    /** Sets [key] (null removes it), keeping every other front-matter line and the body as they were. */
    fun write(md: String, key: String, value: PropValue?): String {
        val rendered: List<String> = when (value) {
            null -> emptyList()
            is PropValue.One -> listOf("$key: ${quoteIfNeeded(value.value)}")
            is PropValue.Many -> if (value.values.isEmpty()) emptyList() else listOf("$key: [" + value.values.joinToString(", ") { quoteIfNeeded(it) } + "]")
        }
        val m = block.find(md)
        if (m == null) return if (rendered.isEmpty()) md else "---\n" + rendered.joinToString("\n") + "\n---\n" + md
        val lines = m.groupValues[1].lines()
        val kept = mutableListOf<String>()
        var replaced = false
        var i = 0
        while (i < lines.size) {
            val k = keyLine.find(lines[i])
            if (k != null && k.groupValues[1].trim() == key) {
                i++
                while (i < lines.size && (lines[i].startsWith(" ") || lines[i].startsWith("- "))) i++
                if (!replaced) { kept += rendered; replaced = true }
                continue
            }
            kept += lines[i]; i++
        }
        if (!replaced) kept += rendered
        val rest = md.substring(m.range.last + 1)
        val body = kept.filter { it.isNotBlank() }
        return if (body.isEmpty()) rest else "---\n" + body.joinToString("\n") + "\n---\n" + rest
    }
}

/** Typed reads of field values, and display text, as Libraries 2 computed them. */
object FieldValues {
    private val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    fun raw(props: Map<String, PropValue>, f: CollectionField): PropValue? = props[f.key]?.takeIf { v -> v.strings.any { it.isNotBlank() } }

    fun number(props: Map<String, PropValue>, f: CollectionField, c: NoteCollection, today: LocalDate = LocalDate.now()): Double? {
        if (f.type == FieldType.CALC) return calc(props, f, c, today)
        val s = raw(props, f)?.strings?.firstOrNull() ?: return null
        return s.replace(Regex("[^\\d.\\-]"), "").toDoubleOrNull()
    }

    /** ISO date (yyyy-mm-dd) from the first value; accepts "2026-12-18T09:00" too. */
    fun date(props: Map<String, PropValue>, f: CollectionField): LocalDate? = raw(props, f)?.strings?.firstOrNull()?.let(::parseDate)

    fun dateRange(props: Map<String, PropValue>, f: CollectionField): Pair<LocalDate, LocalDate>? {
        val v = raw(props, f)?.strings ?: return null
        val a = v.getOrNull(0)?.let(::parseDate) ?: return null
        val b = v.getOrNull(1)?.let(::parseDate) ?: a
        return if (a <= b) a to b else b to a
    }

    fun parseDate(s: String): LocalDate? = Regex("""^(\d{4})-(\d{2})-(\d{2})""").find(s.trim())?.let { m ->
        runCatching { LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull()
    }

    fun choices(props: Map<String, PropValue>, f: CollectionField): List<String> = when (val v = raw(props, f)) {
        null -> emptyList()
        is PropValue.Many -> v.values.map { it.trim() }.filter { it.isNotEmpty() }
        is PropValue.One -> v.value.split(Regex("""\s*[,;]\s*""")).map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun yes(props: Map<String, PropValue>, f: CollectionField): Boolean =
        raw(props, f)?.strings?.firstOrNull()?.trim()?.lowercase() in setOf("true", "yes")

    fun linkedNotes(props: Map<String, PropValue>, f: CollectionField): List<String> =
        raw(props, f)?.strings.orEmpty().map { s -> Regex("""\[\[([^\]|#]+)""").find(s)?.groupValues?.get(1)?.trim() ?: s.trim() }.filter { it.isNotEmpty() }

    fun calc(props: Map<String, PropValue>, f: CollectionField, c: NoteCollection, today: LocalDate = LocalDate.now()): Double? {
        val k = f.calc ?: return null
        fun num(key: String?): Double? = key?.let(c::field)?.takeIf { it.id != f.id }?.let { number(props, it, c, today) }
        fun day(key: String?): LocalDate? = key?.let(c::field)?.let { date(props, it) }
        val nums = k.fields.map(::num)
        return when (k.kind) {
            "product" -> nums.filterNotNull().let { if (it.isNotEmpty() && it.size == nums.size) it.reduce { a, b -> a * b } else null }
            "sum" -> nums.filterNotNull().takeIf { it.isNotEmpty() }?.sum()
            "avg" -> nums.filterNotNull().takeIf { it.isNotEmpty() }?.average()
            "diff" -> { val a = num(k.a); val b = num(k.b); if (a == null || b == null) null else a - b }
            "daysSince" -> day(k.a)?.let { ChronoUnit.DAYS.between(it, today).toDouble() }
            "daysUntil" -> day(k.a)?.let { ChronoUnit.DAYS.between(today, it).toDouble() }
            "yearsSince" -> day(k.a)?.let { ChronoUnit.YEARS.between(it, today).toDouble() }
            "duration" -> {
                val range = k.a?.let(c::field)?.let { dateRange(props, it) }
                if (range != null) ChronoUnit.DAYS.between(range.first, range.second).toDouble() + 1
                else { val a = day(k.a); val b = day(k.b); if (a == null || b == null) null else ChronoUnit.DAYS.between(a, b).toDouble() }
            }
            "formula" -> Formula.eval(k.expr.orEmpty()) { name -> c.fields.firstOrNull { it.name.equals(name, true) || it.key == name }?.let { num(it.key) } }
            else -> null
        }
    }

    fun formatNumber(v: Double, decimals: Int = 2): String {
        val p = Math.pow(10.0, decimals.toDouble())
        val r = round(v * p) / p
        val whole = r == Math.floor(r)
        val s = if (whole) "%,d".format(r.toLong()) else "%,.${decimals}f".format(r).trimEnd('0').trimEnd('.')
        return s
    }

    fun formatDate(d: LocalDate, today: LocalDate = LocalDate.now()): String =
        "${months[d.monthValue - 1]} ${d.dayOfMonth}" + if (d.year == today.year) "" else ", ${d.year}"

    /** What a cell shows; empty when there's no value. */
    fun display(props: Map<String, PropValue>, f: CollectionField, c: NoteCollection, today: LocalDate = LocalDate.now()): String {
        val kind = if (f.type == FieldType.CALC) f.format else f.type.wire
        return when (f.type) {
            FieldType.NUMBER, FieldType.MONEY, FieldType.PERCENT, FieldType.RATING, FieldType.PROGRESS, FieldType.CALC -> {
                val v = number(props, f, c, today) ?: return ""
                when {
                    kind == "money" -> f.currency.ifEmpty { "$" } + "%,.2f".format(v)
                    kind == "percent" -> formatNumber(v, 1) + "%"
                    kind == "days" -> "${formatNumber(v, 0)} ${if (Math.abs(Math.round(v)) == 1L) "day" else "days"}"
                    f.type == FieldType.RATING -> "${formatNumber(v, 1)}/${f.max ?: 5}"
                    f.type == FieldType.PROGRESS -> "${Math.round((v / (f.max ?: 100)).coerceIn(0.0, 1.0) * 100)}%"
                    else -> formatNumber(v)
                }
            }
            FieldType.DATE -> date(props, f)?.let { formatDate(it, today) }.orEmpty()
            FieldType.DATERANGE -> dateRange(props, f)?.let { (a, b) -> if (a == b) formatDate(a, today) else "${formatDate(a, today)} – ${formatDate(b, today)}" }.orEmpty()
            FieldType.CHOICE, FieldType.CHOICES -> choices(props, f).joinToString(", ")
            FieldType.YESNO -> if (yes(props, f)) "Yes" else "No"
            FieldType.NOTE -> linkedNotes(props, f).joinToString(", ")
            else -> raw(props, f)?.strings?.joinToString(", ").orEmpty()
        }
    }

    /** Orders items by a field; empty values go last whichever way it runs. */
    fun <T> sort(items: List<T>, props: (T) -> Map<String, PropValue>, title: (T) -> String, spec: SortSpec?, c: NoteCollection): List<T> {
        val f = spec?.field?.let(c::field) ?: return items.sortedBy { title(it).lowercase() }
        val keyed = items.map { it to sortKey(props(it), f, c) }
        val (present, empty) = keyed.partition { it.second != null }
        val cmp = Comparator<Pair<T, Comparable<Any>?>> { a, b -> a.second!!.compareTo(b.second!!) }
        val ordered = present.sortedWith(if (spec.descending) cmp.reversed() else cmp)
        return ordered.map { it.first } + empty.map { it.first }.sortedBy { title(it).lowercase() }
    }

    @Suppress("UNCHECKED_CAST")
    private fun sortKey(p: Map<String, PropValue>, f: CollectionField, c: NoteCollection): Comparable<Any>? = when {
        f.type.numeric -> number(p, f, c)
        f.type == FieldType.DATE -> date(p, f)
        f.type == FieldType.DATERANGE -> dateRange(p, f)?.first
        f.type == FieldType.YESNO -> if (yes(p, f)) 1 else 0
        f.type == FieldType.CHOICE -> choices(p, f).firstOrNull()?.let { v -> f.options.indexOfFirst { it.name.equals(v, true) }.takeIf { it >= 0 } ?: (1000 + v.hashCode() % 1000) }
        else -> display(p, f, c).lowercase().ifEmpty { null }
    } as Comparable<Any>?
}

/** `{Price} * {Quantity} + 2`: numbers, field names in braces, + - * / % and brackets. */
object Formula {
    fun eval(expr: String, field: (String) -> Double?): Double? {
        val toks = mutableListOf<Any>()
        var i = 0
        while (i < expr.length) {
            val ch = expr[i]
            when {
                ch.isWhitespace() -> i++
                ch == '{' -> { val end = expr.indexOf('}', i); if (end < 0) return null; toks += Pair("f", expr.substring(i + 1, end).trim()); i = end + 1 }
                ch.isDigit() || ch == '.' -> { val m = Regex("""^\d+(\.\d+)?|^\.\d+""").find(expr.substring(i)) ?: return null; toks += m.value.toDouble(); i += m.value.length }
                ch in "+-*/%()×÷" -> { toks += when (ch) { '×' -> '*'; '÷' -> '/'; else -> ch }; i++ }
                else -> return null
            }
        }
        var p = 0
        var missing = false
        fun peek() = toks.getOrNull(p)
        fun expr0(): Double {
            fun factor(): Double {
                val t = toks.getOrNull(p++) ?: throw IllegalStateException()
                return when {
                    t is Double -> t
                    t is Pair<*, *> -> field(t.second as String) ?: run { missing = true; 0.0 }
                    t == '-' -> -factor()
                    t == '(' -> { val v = expr0(); if (toks.getOrNull(p++) != ')') throw IllegalStateException(); v }
                    else -> throw IllegalStateException()
                }
            }
            fun term(): Double {
                var v = factor()
                while (peek() == '*' || peek() == '/' || peek() == '%') {
                    val op = toks[p++]; val r = factor()
                    v = when (op) { '*' -> v * r; '/' -> if (r == 0.0) Double.NaN else v / r; else -> v % r }
                }
                return v
            }
            var v = term()
            while (peek() == '+' || peek() == '-') { val op = toks[p++]; val r = term(); v = if (op == '+') v + r else v - r }
            return v
        }
        return runCatching { expr0() }.getOrNull()?.takeIf { p == toks.size && !missing && !it.isNaN() && !it.isInfinite() }
    }
}
