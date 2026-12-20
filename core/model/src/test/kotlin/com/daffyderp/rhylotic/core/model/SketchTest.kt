package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SketchTest {
    @Test fun strokesRoundTrip() {
        val s = Sketch(800f, 600f, listOf(
            Sketch.Stroke(Sketch.Tool.PEN, 0xFF1D1A15.toInt(), 6f, listOf(Sketch.Point(10f, 20.5f, 0.4f), Sketch.Point(30.25f, 40f, 1f))),
            Sketch.Stroke(Sketch.Tool.HIGHLIGHTER, 0xFFC9962E.toInt(), 26f, listOf(Sketch.Point(1f, 2f))),
            Sketch.Stroke(Sketch.Tool.ERASER, 0xFF000000.toInt(), 30f, listOf(Sketch.Point(5f, 5f, 0.5f))),
        ))
        val text = s.encode()
        assertEquals("rhylotic-sketch 1 800 600", text.lines().first())
        assertEquals(s, Sketch.decode(text))
    }

    @Test fun notASketchIsNull() {
        assertNull(Sketch.decode("hello"))
        assertNull(Sketch.decode("rhylotic-sketch 1 0 0"))
        assertEquals("an unreadable stroke is skipped", 0, Sketch.decode("rhylotic-sketch 1 10 10\nquill #FF000000 3 1,1")!!.strokes.size)
    }
}
