package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WritingSessionTest {
    private val min = 60_000L
    private fun session(minutes: Int? = 25, target: Int? = null) = WritingSession("n1", "The crossing", minutes, target, startWords = 100, startedAt = 0)

    @Test fun timeRunsOnTheWallClockAndPausesDontCount() {
        var s = session()
        assertEquals(10 * min, s.elapsed(10 * min))
        assertEquals(15 * min, s.remaining(10 * min))
        s = s.pause(10 * min)
        assertTrue(s.paused)
        // An hour on a break: still ten minutes written.
        assertEquals(10 * min, s.elapsed(70 * min))
        s = s.resume(70 * min)
        assertEquals(12 * min, s.elapsed(72 * min))
        assertFalse(s.timeUp(72 * min))
        assertTrue(s.timeUp(85 * min))
    }

    @Test fun wordsAddedNeverGoBelowNothing() {
        val s = session(target = 500)
        assertEquals(0, s.wordsAdded(80))
        assertEquals(312, s.wordsAdded(412))
        assertTrue(s.targetMet(600))
    }

    @Test fun aTargetOnlySessionEndsWithItsWordsATimedOneWithItsTime() {
        val words = session(minutes = null, target = 500)
        assertFalse(words.finished(90 * min, 599))
        assertTrue(words.finished(5 * min, 600))
        val timed = session(minutes = 25, target = 500)
        assertFalse("a timer runs on past its words", timed.finished(5 * min, 900))
        assertTrue(timed.finished(25 * min, 120))
    }

    @Test fun theSummaryCapsATimerLeftToRunOutAway() {
        val r = session(minutes = 25, target = 500).end(3 * 60 * min, 400)
        assertEquals(25 * min, r.durationMs)
        assertEquals(300, r.words)
        assertEquals(12, r.pace)
        assertFalse("300 of 500 words", r.reached)
        val done = session(minutes = 25, target = 200).end(26 * min, 400)
        assertTrue(done.reached)
    }

    @Test fun progressLineReadsQuietly() {
        val s = session(minutes = 25, target = 500).counted(280)
        assertEquals(listOf("Session", "13 min left", "180 of 500 words"), s.line(12 * min + 30_000))
        assertEquals(listOf("Session paused", "15 min left", "180 of 500 words"), s.pause(10 * min).line(50 * min))
        assertEquals(listOf("Session", "10 min", "1 word"), session(minutes = null, target = null).copy(wordTarget = null).counted(101).line(10 * min))
    }

    @Test fun keptAndReadBack() {
        val s = session(minutes = 45, target = 1000).pause(7 * min).counted(150)
        assertEquals(s, WritingSession.decode(s.encode()))
        assertNull(WritingSession.decode("garbage"))
        assertNull(WritingSession.decode(""))
        val r = s.end(9 * min, 160)
        assertEquals(listOf(r), WritingSession.decodeHistory(WritingSession.encodeHistory(listOf(r))))
    }

    @Test fun durationsInWords() {
        assertEquals("40 s", WritingSession.duration(40_000))
        assertEquals("25 min", WritingSession.duration(25 * min))
        assertEquals("1 h 5 min", WritingSession.duration(65 * min))
        assertEquals("2 h", WritingSession.duration(120 * min))
        assertEquals("Under a minute left", WritingSession.minutesLeft(30_000))
        assertEquals("25 min left", WritingSession.minutesLeft(24 * min + 1000))
    }
}
