package com.daffyderp.rhylotic.core.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Rhylotic's own log: the last [CAPACITY] lines the app wrote, kept in memory only, for a crash
 * report or Send feedback. Nothing is written to disk or sent anywhere by this object.
 *
 * **The privacy rule:** a line says what the app did (a screen opened, a backup failed with which
 * kind of error, a step took 80 ms), never what a note says. Callers pass fixed words and numbers
 * from code: never a note's title, text, tag, folder name, file name, search or an exception's
 * message (which can quote any of those). [e] takes a throwable and keeps only its class name.
 */
object RhyLog {
    const val CAPACITY = 200

    /** Also hands each line to the platform log (the app sets this to logcat). */
    @Volatile var sink: ((level: Char, tag: String, message: String) -> Unit)? = null

    private val lines = ArrayDeque<String>(CAPACITY)
    private val stamp = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    }

    fun i(tag: String, message: String) = add('I', tag, message)
    fun w(tag: String, message: String) = add('W', tag, message)

    /** An error: [error]'s class name is kept, its message is not (it may quote a note). */
    fun e(tag: String, message: String, error: Throwable? = null) =
        add('E', tag, if (error == null) message else "$message (${error.javaClass.name})")

    private fun add(level: Char, tag: String, message: String) {
        val line = "${stamp.get()!!.format(Date())} $level $tag: ${message.take(MAX_LINE)}"
        synchronized(lines) {
            if (lines.size == CAPACITY) lines.removeFirst()
            lines.addLast(line)
        }
        runCatching { sink?.invoke(level, tag, message) }
    }

    /** The recent lines, oldest first. Safe to call from any thread, a crashing one included. */
    fun recent(): List<String> = synchronized(lines) { lines.toList() }

    fun clear() = synchronized(lines) { lines.clear() }

    private const val MAX_LINE = 300
}
