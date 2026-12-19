package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.model.Calc
import com.daffyderp.rhylotic.core.model.ChoiceOption
import com.daffyderp.rhylotic.core.model.CollectionField
import com.daffyderp.rhylotic.core.model.CollectionView
import com.daffyderp.rhylotic.core.model.FieldType
import com.daffyderp.rhylotic.core.model.FilterSpec
import com.daffyderp.rhylotic.core.model.NoteCollection
import com.daffyderp.rhylotic.core.model.SortSpec
import com.daffyderp.rhylotic.core.model.ViewType
import org.json.JSONArray
import org.json.JSONObject

/**
 * Collections are stored in Libraries 2's JSON shape, so imported ones are read as they are
 * (filters, match and totals included) and anything Rhylotic doesn't use (groups, shapes)
 * survives a save untouched.
 */
object CollectionJson {
    fun parse(json: String?): NoteCollection? {
        if (json.isNullOrBlank()) return null
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val fields = o.optJSONArray("fields").objs().mapNotNull { f ->
            val id = f.optString("id").ifEmpty { return@mapNotNull null }
            CollectionField(
                id = id, name = f.optString("name").ifEmpty { "Field" }, type = FieldType.of(f.optString("type")),
                key = f.optString("key").ifEmpty { f.optString("name").lowercase() },
                options = f.optJSONArray("options").objs().map { ChoiceOption(it.optString("name"), it.optInt("color") % 12) }.filter { it.name.isNotEmpty() },
                max = if (f.has("max")) f.optInt("max") else null,
                currency = f.optString("currency").ifEmpty { "$" },
                calc = f.optJSONObject("calc")?.let { c ->
                    Calc(c.optString("kind"), c.optJSONArray("fields").strings(), c.optStringOrNull("a"), c.optStringOrNull("b"), c.optStringOrNull("expr"))
                },
                format = f.optString("format").ifEmpty { "number" },
                hidden = f.optBoolean("hidden"),
            )
        }
        val views = o.optJSONArray("views").objs().mapNotNull { v ->
            val id = v.optString("id").ifEmpty { return@mapNotNull null }
            CollectionView(
                id = id, name = v.optString("name"), type = ViewType.of(v.optString("type")),
                sort = v.optJSONArray("sort").objs().map { SortSpec(it.optString("field"), descending = it.optInt("dir", 1) < 0) },
                visible = if (v.isNull("visible") || !v.has("visible")) null else v.optJSONArray("visible").strings(),
                board = v.optStringOrNull("board"), date = v.optStringOrNull("date"), cover = v.optStringOrNull("cover"),
                filters = v.optJSONArray("filters").objs().mapNotNull { fo ->
                    val field = fo.optString("field").ifEmpty { return@mapNotNull null }
                    FilterSpec(field, fo.optString("op"), if (fo.isNull("value") || !fo.has("value")) null else fo.opt("value").toString())
                },
                matchAny = v.optString("match") == "any",
                totals = v.optJSONObject("totals")?.let { t -> t.keys().asSequence().associateWith { t.optString(it) } }.orEmpty(),
            )
        }
        return NoteCollection(
            item = o.optString("item").ifEmpty { "item" }, items = o.optString("items").ifEmpty { "items" },
            icon = o.optString("icon"), starter = o.optString("starter"), fields = fields, views = views,
            view = o.optStringOrNull("view"), deep = o.opt("deep") != false,
        )
    }

    /** Writes [c] over [previous] (the stored JSON), keeping keys Rhylotic doesn't model. */
    fun write(c: NoteCollection, previous: String? = null): String {
        val o = previous?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject().put("v", 1).put("summary", true)
        val oldFields = o.optJSONArray("fields").objs().associateBy { it.optString("id") }
        val oldViews = o.optJSONArray("views").objs().associateBy { it.optString("id") }
        o.put("item", c.item).put("items", c.items).put("icon", c.icon).put("starter", c.starter).put("view", c.view ?: JSONObject.NULL)
        if (!c.deep) o.put("deep", false) else o.remove("deep")
        o.put("fields", JSONArray(c.fields.map { f ->
            (oldFields[f.id] ?: JSONObject()).apply {
                put("id", f.id); put("name", f.name); put("type", f.type.wire); put("key", f.key)
                if (f.type == FieldType.CHOICE || f.type == FieldType.CHOICES) put("options", JSONArray(f.options.map { JSONObject().put("name", it.name).put("color", it.color) })) else remove("options")
                if (f.max != null) put("max", f.max) else remove("max")
                if (f.type == FieldType.MONEY) put("currency", f.currency)
                f.calc?.let { k ->
                    put("calc", JSONObject().put("kind", k.kind).apply {
                        if (k.fields.isNotEmpty()) put("fields", JSONArray(k.fields)); k.a?.let { put("a", it) }; k.b?.let { put("b", it) }; k.expr?.let { put("expr", it) }
                    })
                    put("format", f.format)
                }
                if (f.hidden) put("hidden", true) else remove("hidden")
            }
        }))
        o.put("views", JSONArray(c.views.map { v ->
            (oldViews[v.id] ?: JSONObject().put("filters", JSONArray()).put("match", "all").put("group", JSONObject.NULL).put("totals", JSONObject())).apply {
                put("id", v.id); put("name", v.name); put("type", v.type.wire)
                put("sort", JSONArray(v.sort.map { JSONObject().put("field", it.field).put("dir", if (it.descending) -1 else 1) }))
                put("visible", v.visible?.let { JSONArray(it) } ?: JSONObject.NULL)
                // Explicit nulls, so a removed field's board, date or cover doesn't linger from the old JSON.
                put("board", v.board ?: JSONObject.NULL); put("date", v.date ?: JSONObject.NULL); put("cover", v.cover ?: JSONObject.NULL)
                put("filters", JSONArray(v.filters.map { f -> JSONObject().put("field", f.field).put("op", f.op).put("value", f.value ?: JSONObject.NULL) }))
                put("match", if (v.matchAny) "any" else "all")
                put("totals", JSONObject().apply { v.totals.forEach { (k, kind) -> put(k, kind) } })
            }
        }))
        return o.toString()
    }

    private fun JSONArray?.objs(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
    private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).mapNotNull { opt(it)?.toString() }
    private fun JSONObject.optStringOrNull(k: String): String? = if (isNull(k)) null else optString(k).ifEmpty { null }
}
