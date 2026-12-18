package com.daffyderp.rhylotic.core.data

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ln

/**
 * Relevance for FTS4 results, computed from matchinfo('pcnalx'):
 * Okapi BM25 per column, with the title weighted [TITLE_WEIGHT] times the body.
 *
 * Blob layout (32-bit unsigned ints, native byte order):
 *   p, c, n, a[c] (average tokens per column), l[c] (this row's tokens),
 *   x[3*p*c] (per phrase and column: hits in this row, hits in all rows, rows with a hit).
 */
object SearchRanking {
    /** Column order in notes_fts: title, body. */
    private val WEIGHTS = doubleArrayOf(TITLE_WEIGHT, 1.0)

    /** BM25's usual constants: k1 controls term-frequency saturation, b length normalisation. */
    private const val K1 = 1.2
    private const val B = 0.75

    fun ints(blob: ByteArray): IntArray {
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.nativeOrder())
        return IntArray(blob.size / 4) { buf.getInt(it * 4) }
    }

    fun bm25(info: IntArray): Double {
        if (info.size < 3) return 0.0
        val p = info[0]; val c = info[1]; val n = info[2]
        if (info.size < 3 + 2 * c + 3 * p * c) return 0.0
        val avg = IntArray(c) { info[3 + it] }
        val len = IntArray(c) { info[3 + c + it] }
        val x = 3 + 2 * c
        var score = 0.0
        for (phrase in 0 until p) {
            for (col in 0 until c) {
                val base = x + 3 * (phrase * c + col)
                val tf = info[base].toDouble()
                if (tf == 0.0) continue
                val df = info[base + 2].toDouble()
                val idf = ln((n - df + 0.5) / (df + 0.5) + 1.0)
                val norm = if (avg[col] > 0) len[col].toDouble() / avg[col] else 1.0
                val w = WEIGHTS.getOrElse(col) { 1.0 }
                score += w * idf * (tf * (K1 + 1)) / (tf + K1 * (1 - B + B * norm))
            }
        }
        return score
    }

    /** Ids ordered by relevance, then most recently edited first. */
    fun <T> rank(matches: List<T>, info: (T) -> ByteArray, updatedAt: (T) -> Long, id: (T) -> String): List<String> =
        matches.map { Triple(id(it), bm25(ints(info(it))), updatedAt(it)) }
            .sortedWith(compareByDescending<Triple<String, Double, Long>> { it.second }.thenByDescending { it.third })
            .map { it.first }
}

/** A title hit counts as much as four body hits: titles are short and chosen on purpose. */
const val TITLE_WEIGHT = 4.0
