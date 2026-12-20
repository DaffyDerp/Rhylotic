package com.daffyderp.rhylotic.feature.notes.editor

import org.junit.Assert.assertEquals
import org.junit.Test

/** Speech broken off with a dash closes with a closing quote, as typed on a phone (two hyphens, a straight quote). */
class BrokenSpeechQuoteTest {
    private fun type(s: String): String {
        val b = StringBuilder()
        var cursor = 0
        for (c in s) {
            b.insert(cursor, c); cursor++
            Typing.smarten(b, cursor, c, inCode = false)?.let { ch -> b.replace(ch.start, ch.end, ch.text); cursor = ch.cursor }
        }
        return b.toString()
    }

    @Test fun aQuoteAfterADashClosesOpenSpeech() {
        assertEquals("\u201CThe coastguard, or\u2014\u201D", type("\"The coastguard, or--\""))
        assertEquals("\u201CWait\u2014\u201D she began. \u201CNo\u2014\u201D", type("\"Wait--\" she began. \"No--\""))
    }

    @Test fun withNoSpeechOpenItStillOpens() {
        assertEquals("He said\u2014\u201Cstop.\u201D", type("He said--\"stop.\""))
        assertEquals("\u201CYes,\u201D she said\u2014\u201Cgo.\u201D", type("\"Yes,\" she said--\"go.\""))
    }
}
