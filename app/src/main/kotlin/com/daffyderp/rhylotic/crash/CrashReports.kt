package com.daffyderp.rhylotic.crash

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import com.daffyderp.rhylotic.core.model.RhyLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Problems made visible, on the phone only: the last crash's report (written by [CrashCatcher]),
 * the notice that offers it on the next launch, and the Send feedback file. No internet, no
 * analytics: a file leaves the phone only when the person shares it through the share sheet.
 *
 * Nothing here ever holds note text: the report is the stack trace (exception messages filtered by
 * [ReportText.safeMessage]), the thread, the app and phone, the time, and [RhyLog]'s lines.
 */
class CrashReports(
    private val context: Context,
    private val versionName: String,
    private val versionCode: Int,
    private val buildType: String,
) {
    private val dir = File(context.filesDir, "crash")
    /** The last crash's report. A newer crash replaces it. */
    val report = File(dir, "last-crash.txt")
    /** Set once the notice's Share was used: the notice stops asking, the report stays for Send feedback. */
    private val sharedMark = File(dir, "shared")

    private val _pending = MutableStateFlow(false)
    /** A crash report the notice hasn't offered to the end yet (neither shared nor dismissed). */
    val pending: StateFlow<Boolean> = _pending

    /** Looks for a report left by the last run (a stat of two tiny files; call off the main thread). */
    fun refresh() { _pending.value = report.isFile && !sharedMark.exists() }

    /**
     * Writes the report for [error] on [thread], synchronously, in one go: the whole text is built in
     * memory first, written to a temporary file, flushed to the disk and renamed over the last report.
     * Called from a crashing thread, so it uses nothing but java.io and never throws.
     */
    fun write(thread: Thread, error: Throwable, now: Long = System.currentTimeMillis()): Boolean = runCatching {
        val text = ReportText.crash(appLine(), ReportText.deviceLines(), thread, error, now, RhyLog.recent())
        dir.mkdirs()
        val tmp = File(dir, "last-crash.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
            runCatching { out.fd.sync() }
        }
        if (!tmp.renameTo(report)) { report.delete(); tmp.renameTo(report) }
        sharedMark.delete()
        true
    }.getOrDefault(false)

    /** The notice's Share: the report through the system share sheet. */
    fun shareReport(from: Context) {
        if (!report.isFile) { refresh(); return }
        share(from, report, subject = "Rhylotic crash report ($versionName)", chooserTitle = "Share the crash report")
        runCatching { sharedMark.createNewFile() }
        _pending.value = false
        RhyLog.i(TAG, "crash report shared")
    }

    /** The notice's Dismiss: the report is deleted. */
    fun dismiss() {
        report.delete(); sharedMark.delete()
        _pending.value = false
        RhyLog.i(TAG, "crash report dismissed")
    }

    /**
     * Settings → About → Send feedback: one text file with the app and phone, the recent log and
     * the last crash report (if there is one), in the share cache. Call off the main thread.
     */
    fun writeFeedback(now: Long = System.currentTimeMillis()): File {
        val crash = report.takeIf { it.isFile }?.let { runCatching { it.readText() }.getOrNull() }
        val text = ReportText.feedback(appLine(), ReportText.deviceLines() + screenLine(), now, RhyLog.recent(), crash)
        val out = File(context.cacheDir, "exports").apply { mkdirs() }.resolve(FEEDBACK_FILE)
        out.writeText(text)
        return out
    }

    fun shareFeedback(from: Context, file: File) {
        share(from, file, subject = "Rhylotic feedback ($versionName)", chooserTitle = "Send feedback",
            text = "What happened, and what did you expect?\n\n")
        RhyLog.i(TAG, "feedback file shared")
    }

    private fun share(from: Context, file: File, subject: String, chooserTitle: String, text: String? = null) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, subject)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (text != null) send.putExtra(Intent.EXTRA_TEXT, text)
        send.clipData = ClipData.newRawUri(file.name, uri)
        val chooser = Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (from !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        from.startActivity(chooser)
    }

    private fun appLine() = "Rhylotic $versionName ($versionCode), $buildType"

    private fun screenLine(): String {
        val c = context.resources.configuration
        return "Screen: ${c.screenWidthDp} × ${c.screenHeightDp} dp, text size ${"%.2f".format(Locale.US, c.fontScale)}×"
    }

    companion object {
        const val TAG = "Problems"
        const val FEEDBACK_FILE = "rhylotic-feedback.txt"
    }
}

/**
 * The uncaught-exception handler: writes the crash report, then hands the crash on to the handler
 * that was there before (on Android, the one that shows "Rhylotic keeps stopping" and ends the
 * process), so a crash still ends the app as it always did.
 */
class CrashCatcher(val reports: CrashReports, val previous: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
    private val handling = AtomicBoolean(false)

    override fun uncaughtException(thread: Thread, error: Throwable) {
        // A second crash while the first is being written (on another thread) only goes on.
        if (handling.compareAndSet(false, true)) {
            try { reports.write(thread, error) } catch (_: Throwable) { } finally { handling.set(false) }
        }
        val prev = previous
        if (prev != null) prev.uncaughtException(thread, error)
        // No handler before ours (never on Android; plain JVMs): what the JVM does by itself.
        else { System.err.print("Exception in thread \"${thread.name}\" "); error.printStackTrace() }
    }

    companion object {
        /** Makes a catcher the default handler, chaining to the one before (never to another catcher of ours). */
        fun install(reports: CrashReports): CrashCatcher {
            val current = Thread.getDefaultUncaughtExceptionHandler()
            val before = if (current is CrashCatcher) current.previous else current
            return CrashCatcher(reports, before).also { Thread.setDefaultUncaughtExceptionHandler(it) }
        }
    }
}

/** The report's words. Pure functions of what they're given, so they can be checked without a crash. */
object ReportText {
    const val PRIVACY = "This report has no note text: no titles, words, tags, folder names or searches."

    fun deviceLines(): List<String> = listOf(
        "Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})",
        "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        "ABI: ${Build.SUPPORTED_ABIS.joinToString()}",
    )

    fun crash(app: String, device: List<String>, thread: Thread, error: Throwable, now: Long, log: List<String>): String = buildString {
        appendLine("Rhylotic crash report")
        appendLine(PRIVACY)
        appendLine()
        appendLine("Time: ${time(now)}")
        appendLine("App: $app")
        device.forEach { appendLine(it) }
        appendLine("Thread: ${thread.name} (id ${thread.id}${if (thread.name == "main") ", the main thread" else ""})")
        appendLine()
        appendLine("== Stack trace ==")
        append(stackTrace(error))
        appendLine()
        appendLog(log)
    }

    fun feedback(app: String, device: List<String>, now: Long, log: List<String>, crash: String?): String = buildString {
        appendLine("Rhylotic feedback")
        appendLine("Made on this phone when you chose Send feedback. It has no note text: no titles, words, tags, folder names or searches.")
        appendLine()
        appendLine("Time: ${time(now)}")
        appendLine("App: $app")
        device.forEach { appendLine(it) }
        appendLine()
        appendLog(log)
        appendLine()
        appendLine("== Last crash report ==")
        if (crash == null) appendLine("None: Rhylotic hasn't crashed since the last report was dismissed.")
        else append(crash)
    }

    private fun StringBuilder.appendLog(log: List<String>) {
        appendLine("== Recent app log (last ${log.size} lines, oldest first) ==")
        if (log.isEmpty()) appendLine("(empty)")
        log.forEach { appendLine(it) }
    }

    fun time(now: Long): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date(now))

    /** Like printStackTrace, with every message through [safeMessage] and long traces cut. */
    fun stackTrace(error: Throwable): String = buildString {
        val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
        fun one(t: Throwable, prefix: String, indent: String, depth: Int) {
            if (!seen.add(t)) { appendLine("$indent$prefix[circular reference: ${t.javaClass.name}]"); return }
            val msg = safeMessage(t)
            appendLine("$indent$prefix${t.javaClass.name}${if (msg != null) ": $msg" else ""}")
            val frames = t.stackTrace
            frames.take(MAX_FRAMES).forEach { appendLine("$indent\tat $it") }
            if (frames.size > MAX_FRAMES) appendLine("$indent\t... ${frames.size - MAX_FRAMES} more")
            if (depth >= MAX_CAUSES) return
            t.suppressed.forEach { one(it, "Suppressed: ", "$indent\t", depth + 1) }
            t.cause?.let { one(it, "Caused by: ", indent, depth + 1) }
        }
        one(error, "", "", 0)
    }

    /**
     * An exception's message, or null to leave it out. Messages are often the most useful part of a
     * trace ("Index 5 out of bounds for length 3"), but one can quote whatever text the failing code
     * held, a note's words included. So:
     * - messages the runtime writes about code ([codeOnly]) are kept as they are;
     * - messages written by Rhylotic's own code (the top frame is ours: `require`, `check`, `error`,
     *   `throw`) are left out, since they may be built from a note;
     * - a regex's syntax error is left out (it repeats the pattern, which can be a search);
     * - any other message is kept with everything in quotes taken out (Java quotes the input it
     *   couldn't use: `For input string: "…"`, `Text '…' could not be parsed`), cut to 300 characters.
     */
    fun safeMessage(t: Throwable): String? {
        val m = t.message?.takeIf { it.isNotBlank() } ?: return null
        if (codeOnly.any { it.isInstance(t) }) return m.take(MAX_MESSAGE)
        if (t is java.util.regex.PatternSyntaxException) return "[message left out: it repeats the pattern]"
        if (t.stackTrace.firstOrNull()?.className?.startsWith("com.daffyderp.rhylotic") == true) return "[message left out: written by Rhylotic, may quote a note]"
        return quoted.replace(m, "‹…›").take(MAX_MESSAGE)
    }

    /** Errors whose messages the runtime writes from code alone (types, methods, indexes, fields). */
    private val codeOnly: List<Class<out Throwable>> = listOf(
        NullPointerException::class.java, ClassCastException::class.java, ArrayIndexOutOfBoundsException::class.java,
        ArithmeticException::class.java, UninitializedPropertyAccessException::class.java,
        OutOfMemoryError::class.java, StackOverflowError::class.java, ConcurrentModificationException::class.java,
        NoSuchMethodError::class.java, NoSuchFieldError::class.java, NoClassDefFoundError::class.java, ClassNotFoundException::class.java,
    )

    private val quoted = Regex("\"[^\"]*\"|'[^']*'|“[^”]*”|‘[^’]*’|«[^»]*»|`[^`]*`", RegexOption.DOT_MATCHES_ALL)

    private const val MAX_FRAMES = 80
    private const val MAX_CAUSES = 8
    private const val MAX_MESSAGE = 300
}
