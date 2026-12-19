package com.daffyderp.rhylotic.feature.notes.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UndoHistoryTest {
    /** Simulates typing [s] at the end of [text], recording each keystroke. */
    private fun typeInto(h: UndoHistory, text: String, s: String, t0: Long = 1_000, gap: Long = 100): String {
        var cur = text; var now = t0
        for (c in s) { h.record(cur.length, "", c.toString(), cur.length, cur.length + 1, now); cur += c; now += gap }
        return cur
    }

    @Test fun typingMergesIntoWords() {
        val h = UndoHistory()
        val t = typeInto(h, "", "Hello there")
        assertEquals(2, h.size) // "Hello " (a word and its space) and "there"
        val (a, sel) = h.undo(t)!!
        assertEquals("Hello ", a); assertEquals(6, sel)
        assertEquals("", h.undo(a)!!.first)
        assertNull(h.undo(""))
    }

    @Test fun aPauseStartsANewStep() {
        val h = UndoHistory(mergeWindowMs = 500)
        var t = typeInto(h, "", "ab")
        t = typeInto(h, t, "cd", t0 = 10_000)
        assertEquals("ab", h.undo(t)!!.first)
    }

    @Test fun redoReappliesAndNewEditsClearIt() {
        val h = UndoHistory()
        val t = typeInto(h, "", "one")
        val (u, _) = h.undo(t)!!
        assertTrue(h.canRedo)
        assertEquals("one", h.redo(u)!!.first)
        h.undo("one")
        h.record(0, "", "x", 0, 1, 99_000)
        assertFalse(h.canRedo)
    }

    @Test fun backspacesMerge() {
        val h = UndoHistory()
        var t = "hello"
        var now = 1_000L
        for (i in 4 downTo 2) { h.record(i, t[i].toString(), "", i + 1, i, now); t = t.removeRange(i, i + 1); now += 50 }
        assertEquals("he", t)
        assertEquals(1, h.size)
        assertEquals("hello", h.undo(t)!!.first)
    }

    @Test fun replacementsAreSingleSteps() {
        val h = UndoHistory()
        h.record(0, "teh", "the", 3, 3, 1)
        assertEquals("teh cat", h.undo("the cat")!!.first)
    }

    @Test fun survivesSavingAndLoading() {
        val h = UndoHistory()
        val t = typeInto(h, "", "First line. Second")
        val json = h.toJson(t)
        val back = UndoHistory.fromJson(json, t)
        assertEquals(h.size, back.size)
        assertEquals("First line.", back.undo(t)!!.first.trimEnd())
    }

    @Test fun staleOrDamagedHistoryIsIgnored() {
        val h = UndoHistory()
        val t = typeInto(h, "", "abc")
        assertEquals(0, UndoHistory.fromJson(h.toJson(t), "abc changed elsewhere").size)
        assertEquals(0, UndoHistory.fromJson("{not json", t).size)
        assertEquals(0, UndoHistory.fromJson(null, t).size)
    }

    @Test fun mismatchedTextDropsHistoryInsteadOfCorrupting() {
        val h = UndoHistory()
        typeInto(h, "", "abc")
        assertNull(h.undo("xyz"))
        assertFalse(h.canUndo)
    }

    @Test fun storageIsCapped() {
        val h = UndoHistory(maxStoredChars = 100)
        var t = ""
        var now = 0L
        repeat(50) { i -> h.record(t.length, "", "word$i ", t.length, t.length + 6, now); t += "word$i "; now += 10_000 }
        val back = UndoHistory.fromJson(h.toJson(t), t)
        assertTrue(back.size in 1..20)
    }
}
