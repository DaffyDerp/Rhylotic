package com.daffyderp.rhylotic.feature.notes.editor

import android.content.Context
import com.daffyderp.rhylotic.core.model.WritingSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The writing session under way (one at a time, started from a note) and the sessions done, kept on
 * this phone in its own preferences file. The session is written the moment it changes (start,
 * pause, resume, a new word count), so it survives the app being left, stopped or killed: its
 * time is the wall clock's, and the next launch reads it back. The history is kept newest first,
 * at most [WritingSession.KEEP]; Statistics shows it.
 */
object WritingSessions {
    private const val FILE = "writing-sessions"
    private const val CURRENT = "current"
    private const val HISTORY = "history"

    /** Per application (a test's fresh app gets a fresh one; a killed process starts with none). */
    private val flows = java.util.WeakHashMap<Context, MutableStateFlow<WritingSession?>>()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** The session under way, read once from the phone, then kept in step with every change. */
    fun current(context: Context): StateFlow<WritingSession?> = synchronized(flows) {
        val app = context.applicationContext
        flows.getOrPut(app) { MutableStateFlow(WritingSession.decode(prefs(app).getString(CURRENT, null))) }
    }

    private fun set(context: Context, s: WritingSession?) {
        // commit, not apply: a session must be on disk before the process can be killed in the background.
        prefs(context).edit().apply { if (s == null) remove(CURRENT) else putString(CURRENT, s.encode()) }.commit()
        (current(context) as MutableStateFlow).value = s
    }

    /** Starts [s], ending (and keeping) any other session first. */
    fun start(context: Context, s: WritingSession, now: Long = System.currentTimeMillis()) {
        current(context).value?.let { old -> if (old.noteId != s.noteId || old.startedAt != s.startedAt) keep(context, old.end(now)) }
        set(context, s)
    }

    fun pause(context: Context, now: Long = System.currentTimeMillis()) { current(context).value?.let { set(context, it.pause(now)) } }
    fun resume(context: Context, now: Long = System.currentTimeMillis()) { current(context).value?.let { set(context, it.resume(now)) } }

    /** The session's note now has [words] words (counted when typing pauses, off the main thread). */
    fun counted(context: Context, noteId: String, words: Int) {
        val s = current(context).value ?: return
        if (s.noteId == noteId && s.lastWords != words) set(context, s.counted(words))
    }

    /** Ends the session (its note at [words] words), keeps it, and hands back what it came to. */
    fun end(context: Context, words: Int? = null, now: Long = System.currentTimeMillis()): WritingSession.Record? {
        val s = current(context).value ?: return null
        val r = s.end(now, words ?: s.lastWords)
        keep(context, r)
        set(context, null)
        return r
    }

    /** Drops the session without keeping it (one ended with nothing written and almost no time, say). */
    fun discard(context: Context) = set(context, null)

    private fun keep(context: Context, r: WritingSession.Record) {
        val p = prefs(context)
        p.edit().putString(HISTORY, WritingSession.encodeHistory(listOf(r) + WritingSession.decodeHistory(p.getString(HISTORY, null)))).commit()
    }

    /** The sessions done, newest first. */
    fun history(context: Context): List<WritingSession.Record> = WritingSession.decodeHistory(prefs(context).getString(HISTORY, null))

    /** For tests: forget what is held in memory, as a process that was killed would (the phone's copy stays). */
    @androidx.annotation.VisibleForTesting
    fun forgetInMemory() { synchronized(flows) { flows.clear() } }
}
