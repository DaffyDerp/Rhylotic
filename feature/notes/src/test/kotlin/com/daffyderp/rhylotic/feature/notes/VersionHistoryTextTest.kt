package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.model.VersionDiff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Locale

/** The words of version history: summaries by paragraph, and dates short enough for one line. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class VersionHistoryTextTest {
    private val nb = '\u00A0'

    @Test fun summariesNameTheParagraphsOnce() {
        assertEquals("Same as now", describe(VersionDiff.Summary(0, 0, 0)))
        assertEquals("1${nb}paragraph added", describe(VersionDiff.Summary(added = 1, removed = 0, changed = 0)))
        assertEquals("2${nb}paragraphs changed$nb· 1${nb}cut", describe(VersionDiff.Summary(added = 0, removed = 1, changed = 2)))
        assertEquals("1${nb}paragraph changed$nb· 3${nb}added$nb· 1${nb}cut", describe(VersionDiff.Summary(added = 3, removed = 1, changed = 1)))
    }

    @Test fun titlesAreShort() {
        val at = ZonedDateTime.of(2026, 12, 18, 17, 20, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
        val now = ZonedDateTime.of(2026, 12, 19, 9, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
        val (title, time) = versionTitle(at, now, ZoneOffset.UTC, Locale.US)
        assertEquals("Dec 18, 5:20\u202FPM".replace('\u202F', ' '), title.replace('\u202F', ' '))
        assertNull(time)
        assertEquals("18 Dec, 17:20", versionTitle(at, now, ZoneOffset.UTC, Locale.UK).first)
        // Another year: the year joins the date and the time moves to the line under it.
        val nextYear = ZonedDateTime.of(2027, 3, 1, 9, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
        val (t2, time2) = versionTitle(at, nextYear, ZoneOffset.UTC, Locale.US)
        assertEquals("Dec 18, 2026", t2)
        assertEquals("5:20 PM", time2!!.replace('\u202F', ' '))
    }
}
