package com.daffyderp.rhylotic.core.model

import java.time.LocalDate

/** Filters, with Libraries 2's operators per field type (its xh/KL). */
object CollectionFilters {
    data class Op(val id: String, val label: String, val needsValue: Boolean)

    /** The built-in title pseudo-field Libraries 2 offered alongside real fields. */
    val TITLE = CollectionField("title", "Name", FieldType.TEXT, "\u0000title")

    fun field(c: NoteCollection, id: String): CollectionField? = if (id == "title") TITLE else c.field(id)

    private val emptiness = listOf(Op("empty", "is empty", false), Op("filled", "is not empty", false))

    fun ops(f: CollectionField): List<Op> = when {
        f.type.numeric -> listOf(Op("eq", "is", true), Op("ne", "is not", true), Op("gte", "is at least", true), Op("lte", "is at most", true), Op("gt", "is more than", true), Op("lt", "is less than", true)) + emptiness
        f.type == FieldType.DATE || f.type == FieldType.DATERANGE -> listOf(
            Op("on", "is on", true), Op("before", "is before", true), Op("after", "is after", true),
            Op("past", "in the last … days", true), Op("next", "in the next … days", true), Op("thisyear", "is this year", false),
        ) + emptiness
        f.type == FieldType.CHOICE -> listOf(Op("is", "is", true), Op("not", "is not", true)) + emptiness
        f.type == FieldType.CHOICES -> listOf(Op("has", "has", true), Op("hasnt", "doesn't have", true)) + emptiness
        f.type == FieldType.YESNO -> listOf(Op("yes", "is yes", false), Op("no", "is no", false))
        f.type == FieldType.PICTURE || f.type == FieldType.FILE -> listOf(Op("filled", "has one", false), Op("empty", "has none", false))
        else -> listOf(Op("contains", "contains", true), Op("is", "is", true), Op("not", "is not", true)) + emptiness
    }

    fun op(f: CollectionField, id: String): Op? = ops(f).firstOrNull { it.id == id }

    /** A filter whose field is gone, or that still needs a value, is left out (as Libraries 2 did). */
    fun active(c: NoteCollection, v: CollectionView): List<FilterSpec> =
        v.filters.filter { fs -> val f = field(c, fs.field); f != null && (op(f, fs.op)?.needsValue != true || !fs.value.isNullOrBlank()) }

    fun <T> apply(items: List<T>, props: (T) -> Map<String, PropValue>, title: (T) -> String, c: NoteCollection, v: CollectionView, today: LocalDate = LocalDate.now()): List<T> {
        val fs = active(c, v)
        if (fs.isEmpty()) return items
        return items.filter { item ->
            val p = props(item); val t = title(item)
            if (v.matchAny) fs.any { matches(p, t, it, c, today) } else fs.all { matches(p, t, it, c, today) }
        }
    }

    private fun norm(s: String?) = s.orEmpty().trim().lowercase()

    fun matches(props: Map<String, PropValue>, title: String, fs: FilterSpec, c: NoteCollection, today: LocalDate = LocalDate.now()): Boolean {
        val f = field(c, fs.field) ?: return true
        val isTitle = f === TITLE
        val empty = if (isTitle) title.isBlank() else FieldValues.raw(props, f) == null && !(f.type == FieldType.CALC && FieldValues.number(props, f, c, today) != null)
        val value = fs.value
        when (fs.op) { "empty" -> return empty; "filled" -> return !empty }
        if (f.type == FieldType.YESNO) return if (fs.op == "yes") FieldValues.yes(props, f) else !FieldValues.yes(props, f)
        if (f.type.numeric) {
            val n = FieldValues.number(props, f, c, today); val x = value?.toDoubleOrNull()
            if (n == null || x == null) return fs.op == "ne"
            return when (fs.op) { "eq" -> n == x; "ne" -> n != x; "gte" -> n >= x; "lte" -> n <= x; "gt" -> n > x; "lt" -> n < x; else -> true }
        }
        if (f.type == FieldType.DATE || f.type == FieldType.DATERANGE) {
            val span = if (f.type == FieldType.DATERANGE) FieldValues.dateRange(props, f) else FieldValues.date(props, f)?.let { it to it }
            span ?: return false
            val day = value?.let(FieldValues::parseDate)
            val days = value?.toIntOrNull() ?: 7
            return when (fs.op) {
                "on" -> day != null && !span.first.isAfter(day) && !day.isAfter(span.second)
                "before" -> day != null && span.first.isBefore(day)
                "after" -> day != null && span.second.isAfter(day)
                "past" -> !span.second.isAfter(today) && !span.second.isBefore(today.minusDays(days.toLong()))
                "next" -> !span.first.isBefore(today) && !span.first.isAfter(today.plusDays(days.toLong()))
                "thisyear" -> span.first.year == today.year
                else -> true
            }
        }
        if (f.type == FieldType.CHOICE) { val first = norm(FieldValues.choices(props, f).firstOrNull()); return if (fs.op == "is") first == norm(value) else first != norm(value) }
        if (f.type == FieldType.CHOICES) { val has = FieldValues.choices(props, f).any { norm(it) == norm(value) }; return if (fs.op == "has") has else !has }
        val text = norm(if (isTitle) title else FieldValues.display(props, f, c, today))
        return when (fs.op) { "contains" -> norm(value) in text; "is" -> text == norm(value); "not" -> text != norm(value); else -> true }
    }

    /** "Status is Reading", "Rating is at least 4 stars", "Started in the last 30 days". */
    fun describe(c: NoteCollection, fs: FilterSpec, today: LocalDate = LocalDate.now()): String {
        val f = field(c, fs.field) ?: return "Missing field"
        val op = op(f, fs.op) ?: return f.name
        if (!op.needsValue) return "${f.name} ${op.label}"
        var v = fs.value.orEmpty()
        if ((f.type == FieldType.DATE || f.type == FieldType.DATERANGE) && fs.op !in setOf("past", "next")) FieldValues.parseDate(v)?.let { v = FieldValues.formatDate(it, today) }
        if (f.type == FieldType.RATING) v = "$v ${if (v == "1") "star" else "stars"}"
        return if ("…" in op.label) "${f.name} ${op.label.replace("…", v)}" else "${f.name} ${op.label} $v"
    }
}

/** Table footers (Libraries 2's Aw/lN). */
object CollectionTotals {
    val kinds = listOf("sum", "avg", "min", "max", "filled", "none")
    val labels = mapOf("sum" to "Total", "avg" to "Average", "min" to "Lowest", "max" to "Highest", "filled" to "Filled", "none" to "None")

    fun defaultKind(f: CollectionField): String = when {
        f.type == FieldType.MONEY || f.type == FieldType.NUMBER || (f.type == FieldType.CALC && f.format == "money") -> "sum"
        f.type in setOf(FieldType.RATING, FieldType.PERCENT, FieldType.PROGRESS, FieldType.CALC) -> "avg"
        else -> "none"
    }

    fun kindsFor(f: CollectionField): List<String> = if (f.type.numeric) kinds else listOf("filled", "none")

    fun kind(v: CollectionView, f: CollectionField): String = v.totals[f.id]?.takeIf { it in kindsFor(f) } ?: defaultKind(f)

    fun <T> value(items: List<T>, props: (T) -> Map<String, PropValue>, f: CollectionField, kind: String, c: NoteCollection, today: LocalDate = LocalDate.now()): String {
        if (kind == "none") return ""
        if (kind == "filled") return "${items.count { FieldValues.raw(props(it), f) != null }} filled"
        val nums = items.mapNotNull { FieldValues.number(props(it), f, c, today) }
        if (nums.isEmpty()) return "–"
        val v = when (kind) { "sum" -> nums.sum(); "avg" -> nums.average(); "min" -> nums.min(); else -> nums.max() }
        if (f.type == FieldType.RATING) return FieldValues.formatNumber(v, 1) + "★"
        val shown = if (kind == "sum" && f.type == FieldType.PROGRESS) f.copy(type = FieldType.NUMBER) else f
        return FieldValues.display(mapOf(shown.key to PropValue.One(v.toString())), shown, c, today)
    }
}

/** Changes to a collection's shape. Pure: the caller saves the result. */
object CollectionEdits {
    private fun nextId(prefix: String, taken: Collection<String>): String {
        var n = taken.size + 1
        while ("$prefix$n" in taken) n++
        return "$prefix$n"
    }

    fun addField(c: NoteCollection, name: String, type: FieldType): Pair<NoteCollection, CollectionField> {
        val f = CollectionField(
            id = nextId("f", c.fields.map { it.id }), name = name.trim().ifEmpty { type.label }, type = type,
            key = CollectionStarters.keyFor(name.trim().ifEmpty { type.label }, c.fields.map { it.key }),
            max = when (type) { FieldType.RATING -> 5; FieldType.PROGRESS -> 100; else -> null },
        )
        // New fields show on tables at once, and on cards when the view lists its fields.
        val views = c.views.map { v -> if (v.visible != null && v.type != ViewType.CALENDAR && type != FieldType.PICTURE && v.visible.size < 4) v.copy(visible = v.visible + f.id) else v }
        return c.copy(fields = c.fields + f, views = views) to f
    }

    /** Renaming changes only the label: the front-matter key stays, so values aren't orphaned. */
    fun renameField(c: NoteCollection, id: String, name: String) = c.copy(fields = c.fields.map { if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }) else it })

    fun updateField(c: NoteCollection, f: CollectionField) = c.copy(fields = c.fields.map { if (it.id == f.id) f else it })

    fun moveField(c: NoteCollection, id: String, by: Int): NoteCollection = c.copy(fields = move(c.fields, c.fields.indexOfFirst { it.id == id }, by))

    /** Removes a field and every view's use of it (sort, filters, board, date, cover, columns), as Libraries 2 did. */
    fun removeField(c: NoteCollection, id: String): NoteCollection = c.copy(
        fields = c.fields.filter { it.id != id },
        views = c.views.map { v ->
            v.copy(
                visible = v.visible?.filter { it != id }, sort = v.sort.filter { it.field != id }, filters = v.filters.filter { it.field != id },
                board = v.board.takeIf { it != id }, date = v.date.takeIf { it != id }, cover = v.cover.takeIf { it != id }, totals = v.totals - id,
            )
        },
    )

    fun setOptions(c: NoteCollection, id: String, options: List<ChoiceOption>) =
        c.copy(fields = c.fields.map { if (it.id == id) it.copy(options = options.filter { o -> o.name.isNotBlank() }.distinctBy { o -> o.name.lowercase() }) else it })

    fun addView(c: NoteCollection, type: ViewType, name: String, board: String? = null, date: String? = null): Pair<NoteCollection, CollectionView> {
        val v = CollectionStarters.view(nextId("v", c.views.map { it.id }), type, name.trim().ifEmpty { type.label }, c.fields, board, date)
        return c.copy(views = c.views + v, view = v.id) to v
    }

    fun renameView(c: NoteCollection, id: String, name: String) = c.copy(views = c.views.map { if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }) else it })

    fun moveView(c: NoteCollection, id: String, by: Int) = c.copy(views = move(c.views, c.views.indexOfFirst { it.id == id }, by))

    /** The last view stays: a collection always has one. */
    fun removeView(c: NoteCollection, id: String): NoteCollection {
        if (c.views.size <= 1) return c
        val rest = c.views.filter { it.id != id }
        return c.copy(views = rest, view = if (c.view == id) rest.first().id else c.view)
    }

    fun updateView(c: NoteCollection, v: CollectionView) = c.copy(views = c.views.map { if (it.id == v.id) v else it })

    private fun <T> move(list: List<T>, i: Int, by: Int): List<T> {
        if (i < 0) return list
        val j = (i + by).coerceIn(0, list.size - 1)
        if (i == j) return list
        return list.toMutableList().apply { add(j, removeAt(i)) }
    }
}
