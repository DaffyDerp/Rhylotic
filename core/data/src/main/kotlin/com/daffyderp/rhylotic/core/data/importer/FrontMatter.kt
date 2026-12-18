package com.daffyderp.rhylotic.core.data.importer

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * Just enough YAML front matter for Libraries 2 notes: scalars (plain or
 * quoted), inline lists `[a, b]` and block lists (`- a`). Keys this importer
 * uses are taken out; any other properties are kept as raw front matter so no
 * data is lost.
 */
internal object FrontMatter {
    private val block = Regex("^\\uFEFF?---\\r?\\n([\\s\\S]*?)\\r?\\n---[ \\t]*(\\r?\\n|$)")

    private val topKey = Regex("^[A-Za-z_][\\w-]*:")

    data class Parsed(val fields: Map<String, Any>, val otherYaml: String, val body: String)

    fun parse(md: String, known: Set<String>): Parsed {
        val m = block.find(md) ?: return Parsed(emptyMap(), "", md)
        val lines = m.groupValues[1].lines()
        val fields = LinkedHashMap<String, Any>()
        val other = StringBuilder()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val key = Regex("^([A-Za-z_][\\w-]*):(.*)$").find(line)
            if (key == null) { i++; continue }
            val name = key.groupValues[1]
            val rest = key.groupValues[2].trim()
            // Gather this key's continuation lines (indented or "- " list items).
            val start = i
            i++
            while (i < lines.size && !topKey.containsMatchIn(lines[i])) i++
            val cont = lines.subList(start + 1, i)
            if (name !in known) {
                other.append(lines.subList(start, i).joinToString("\n")).append('\n')
                continue
            }
            fields[name] = when {
                rest.startsWith("[") && rest.endsWith("]") -> rest.drop(1).dropLast(1).split(',').map { unquote(it.trim()) }.filter { it.isNotEmpty() }
                rest.isEmpty() && cont.any { it.trimStart().startsWith("- ") } -> cont.map { unquote(it.trimStart().removePrefix("- ").trim()) }.filter { it.isNotEmpty() }
                else -> unquote(rest)
            }
        }
        return Parsed(fields, other.toString(), md.substring(m.range.last + 1))
    }

    fun unquote(s: String): String = when {
        s.length >= 2 && s.startsWith('"') && s.endsWith('"') -> s.substring(1, s.length - 1).replace("\\\"", "\"").replace("\\\\", "\\").replace("\\n", "\n")
        s.length >= 2 && s.startsWith('\'') && s.endsWith('\'') -> s.substring(1, s.length - 1).replace("''", "'")
        else -> s
    }

    /** Libraries 2 stored ISO dates ("2026-10-21T14:03:00.000Z" or "2026-10-21"); epoch millis also accepted. */
    fun parseDate(value: Any?): Long? {
        val s = value?.toString()?.trim().orEmpty()
        if (s.isEmpty()) return null
        s.toLongOrNull()?.let { return if (it < 100_000_000_000L) it * 1000 else it }
        return runCatching { Instant.parse(s).toEpochMilli() }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(s).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDate.parse(s.take(10)).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull()
    }

    /** Tags the way Libraries 2 normalised them: a list or a comma/space string, without '#', no pure numbers. */
    fun tags(value: Any?): List<String> {
        val raw = when (value) {
            is List<*> -> value.map { it.toString() }
            is String -> value.split(Regex("[,\\s]+"))
            else -> emptyList()
        }
        return raw.map { it.trim().trimStart('#').trimEnd('/', '-') }
            .filter { it.isNotEmpty() && !it.all(Char::isDigit) }
            .distinctBy { it.lowercase() }
    }
}
