package com.daffyderp.rhylotic

import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.model.RhyLog
import com.daffyderp.rhylotic.crash.CrashCatcher
import com.daffyderp.rhylotic.crash.ReportText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The crash catcher writes the report (synchronously, on the crashing thread) and hands the crash on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrashCatcherTest {
    private val app get() = ApplicationProvider.getApplicationContext<RhyloticApplication>()
    private var before: Thread.UncaughtExceptionHandler? = null

    @Before fun remember() { before = Thread.getDefaultUncaughtExceptionHandler(); app.crashReports.dismiss() }
    @After fun restore() { Thread.setDefaultUncaughtExceptionHandler(before); app.crashReports.dismiss() }

    private class Recorder : Thread.UncaughtExceptionHandler {
        var thread: Thread? = null; var error: Throwable? = null
        override fun uncaughtException(t: Thread, e: Throwable) { thread = t; error = e }
    }

    @Test fun theAppInstallsTheCatcherWhenItStarts() {
        val installed = Thread.getDefaultUncaughtExceptionHandler()
        assertTrue("the default handler is the catcher: $installed", installed is CrashCatcher)
        assertSame("writing this app's reports", app.crashReports, (installed as CrashCatcher).reports)
        assertFalse("never chained to another catcher of ours", installed.previous is CrashCatcher)
    }

    @Test fun theCatcherWritesTheReportThenChainsToTheHandlerBefore() {
        val previous = Recorder()
        Thread.setDefaultUncaughtExceptionHandler(previous)
        CrashCatcher.install(app.crashReports)
        RhyLog.i("Nav", "note/{id}")
        val error = IllegalStateException("broken", ArithmeticException("divide by zero"))
        // A real uncaught exception on a real thread, caught by the default handler.
        val worker = Thread({ throw error }, "worker-7")
        worker.start(); worker.join()

        assertSame("the previous handler got the crash", error, previous.error)
        assertSame(worker, previous.thread)
        val report = app.crashReports.report
        assertTrue("the report was written", report.isFile)
        val text = report.readText()
        for (expected in listOf(
            "Rhylotic crash report", ReportText.PRIVACY,
            "Time: ", "App: Rhylotic ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), ${BuildConfig.BUILD_TYPE}",
            "Device: ", "Android: ", "(API 34)", "Thread: worker-7",
            "== Stack trace ==", "java.lang.IllegalStateException", "\tat ", "CrashCatcherTest",
            "Caused by: java.lang.ArithmeticException: divide by zero",
            "== Recent app log", "I Nav: note/{id}",
        )) assertTrue("the report has “$expected”:\n$text", text.contains(expected))
        assertTrue("the notice will offer it", app.crashReports.pending.value || run { app.crashReports.refresh(); app.crashReports.pending.value })
    }

    @Test fun installingTwiceNeverNests() {
        val previous = Recorder()
        Thread.setDefaultUncaughtExceptionHandler(previous)
        CrashCatcher.install(app.crashReports)
        val second = CrashCatcher.install(app.crashReports)
        assertSame(previous, second.previous)
    }

    @Test fun aReportThatCantBeWrittenStillChains() {
        val previous = Recorder()
        // The crash folder's place is taken by a file: writing fails, the crash still goes on.
        val dir = java.io.File(app.filesDir, "crash"); dir.deleteRecursively(); dir.writeText("x")
        try {
            val catcher = CrashCatcher(app.crashReports, previous)
            val error = RuntimeException("x")
            catcher.uncaughtException(Thread.currentThread(), error)
            assertSame(error, previous.error)
        } finally { dir.delete() }
    }

    @Test fun messagesKeepCodeAndLoseQuotedText() {
        val parse = runCatching { "Harbourmaster".toInt() }.exceptionOrNull()!!
        assertEquals("For input string: ‹…›", ReportText.safeMessage(parse))
        val index = runCatching { listOf(1, 2)[5] }.exceptionOrNull()!!
        assertNotNull(ReportText.safeMessage(index)); assertTrue(ReportText.safeMessage(index)!!.contains("5"))
        val ours = IllegalStateException("couldn't save Harbourmaster")
        assertFalse("a message our own code wrote is left out", ReportText.safeMessage(ours)!!.contains("Harbourmaster"))
        val regex = runCatching { Regex("(Harbourmaster") }.exceptionOrNull()!!
        assertFalse(ReportText.safeMessage(regex)!!.contains("Harbourmaster"))
    }
}
