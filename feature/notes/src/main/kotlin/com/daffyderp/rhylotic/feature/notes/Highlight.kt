package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.model.scan

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle

/** Finding and drawing search matches. The range logic is pure so it can be tested. */
object Highlight {
    private const val START = '\u0001'
    private const val END = '\u0002'

    /** Ranges where any word starts with one of [terms] (search uses prefix matching, so "chap" marks "chapter"). */
    fun termRanges(text: String, terms: List<String>): List<IntRange> {
        if (terms.isEmpty()) return emptyList()
        val out = mutableListOf<IntRange>()
        Regex("""[\p{L}\p{N}_]+""").scan(text).forEach { w ->
            val lower = w.value.lowercase()
            val t = terms.filter { lower.startsWith(it) }.maxByOrNull { it.length } ?: return@forEach
            out += w.range.first until w.range.first + t.length
        }
        return out
    }

    /** Text without the snippet markers, and where the marked words were. */
    fun markers(text: String): Pair<String, List<IntRange>> {
        val sb = StringBuilder(); val ranges = mutableListOf<IntRange>()
        var open = -1
        for (c in text) when (c) {
            START -> open = sb.length
            END -> { if (open >= 0 && sb.length > open) ranges += open until sb.length; open = -1 }
            else -> sb.append(c)
        }
        return sb.toString() to ranges
    }

    fun annotate(text: String, ranges: List<IntRange>, style: SpanStyle): AnnotatedString = buildAnnotatedString {
        var last = 0
        for (r in ranges.sortedBy { it.first }) {
            if (r.first < last) continue
            append(text.substring(last, r.first))
            withStyle(style) { append(text.substring(r.first, r.last + 1)) }
            last = r.last + 1
        }
        append(text.substring(last))
    }
}
