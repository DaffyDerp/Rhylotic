package com.daffyderp.rhylotic.feature.notes.editor

/**
 * Runs [block] inside a system trace section named [name] (seen by the benchmark's trace metrics
 * and in Perfetto), and logs it under the RhyBench tag when it took longer than [logOverMs]: so a
 * slow step on a long note says what it was in logcat as well as in a trace.
 */
internal inline fun <T> traced(name: String, logOverMs: Long = 50, block: () -> T): T {
    android.os.Trace.beginSection(name)
    val t0 = System.nanoTime()
    try {
        return block()
    } finally {
        android.os.Trace.endSection()
        val ms = (System.nanoTime() - t0) / 1_000_000
        if (ms >= logOverMs) android.util.Log.i("RhyBench", "$name took $ms ms")
        // The recent log (crash reports, Send feedback) keeps only the slow ones: the step's name and its time.
        if (ms >= SLOW_MS) com.daffyderp.rhylotic.core.model.RhyLog.i("Slow", "$name took $ms ms")
    }
}

/** A step this long is worth a line in the recent log (three dropped frames). */
internal const val SLOW_MS = 50L
