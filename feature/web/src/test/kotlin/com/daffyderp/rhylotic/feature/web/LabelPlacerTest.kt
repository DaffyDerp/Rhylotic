package com.daffyderp.rhylotic.feature.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Web's names: inside the canvas, clear of each other, never over their own or a brighter star. */
class LabelPlacerTest {
    private val areaW = 400f
    private val areaH = 800f
    private val margin = 8f

    private fun placer() = LabelPlacer(8)

    @Test fun aNameSitsUnderItsStarByDefault() {
        val p = placer()
        val sx = floatArrayOf(200f); val sy = floatArrayOf(300f); val r = floatArrayOf(5f)
        assertTrue(p.place(200f, 300f, 5f, 80f, 16f, 0, intArrayOf(0), 1, sx, sy, r, areaW, areaH, margin, 2f, 3f))
        assertEquals(160f, p.x, 0.01f)
        assertTrue("below the star", p.y > 305f)
    }

    @Test fun aNameNearTheRightEdgeShiftsLeftInsteadOfClipping() {
        val p = placer()
        val sx = floatArrayOf(390f); val sy = floatArrayOf(300f); val r = floatArrayOf(5f)
        assertTrue(p.place(390f, 300f, 5f, 150f, 16f, 0, intArrayOf(0), 1, sx, sy, r, areaW, areaH, margin, 2f, 3f))
        assertEquals(areaW - margin - 150f, p.x, 0.01f)
        assertTrue(p.right(0) <= areaW)
    }

    @Test fun aNameNearTheLeftEdgeShiftsRight() {
        val p = placer()
        val sx = floatArrayOf(4f); val sy = floatArrayOf(300f); val r = floatArrayOf(3f)
        assertTrue(p.place(4f, 300f, 3f, 120f, 16f, 0, intArrayOf(0), 1, sx, sy, r, areaW, areaH, margin, 2f, 3f))
        assertEquals(margin, p.x, 0.01f)
    }

    @Test fun aSecondNameMovesAboveRatherThanOverlapping() {
        val p = placer()
        // Two stars side by side: the second name can't go under its star (the first name is there).
        val sx = floatArrayOf(200f, 230f); val sy = floatArrayOf(300f, 300f); val r = floatArrayOf(5f, 4f)
        val order = intArrayOf(0, 1)
        assertTrue(p.place(200f, 300f, 5f, 100f, 16f, 0, order, 0, sx, sy, r, areaW, areaH, margin, 2f, 3f))
        assertTrue(p.place(230f, 300f, 4f, 100f, 16f, 1, order, 1, sx, sy, r, areaW, areaH, margin, 2f, 3f))
        assertTrue("above its star", p.y + 16f < 300f)
        assertTrue(p.bottom(1) <= p.top(0) || p.top(1) >= p.bottom(0) || p.right(1) <= p.left(0) || p.left(1) >= p.right(0))
    }

    @Test fun aNameNeverCoversABrighterStar() {
        val p = placer()
        // A bright star directly below and above the dim one, and bright ones left and right: nowhere to go.
        val sx = floatArrayOf(200f, 200f, 200f, 150f, 250f); val sy = floatArrayOf(300f, 320f, 280f, 300f, 300f)
        val r = floatArrayOf(3f, 10f, 10f, 10f, 10f)
        val order = intArrayOf(1, 2, 3, 4, 0) // brightest first; the dim star is last
        assertFalse("skipped when every spot covers a brighter star", p.place(200f, 300f, 3f, 60f, 16f, 0, order, 4, sx, sy, r, areaW, areaH, margin, 2f, 3f))
        assertEquals(0, p.count)
    }

    @Test fun dimmerStarsDoNotBlockABrighterStarsName() {
        val p = placer()
        val sx = floatArrayOf(200f, 200f); val sy = floatArrayOf(300f, 318f); val r = floatArrayOf(8f, 2f)
        // Star 1 is dimmer (later in order): the bright star's name may sit over it.
        assertTrue(p.place(200f, 300f, 8f, 60f, 16f, 0, intArrayOf(0, 1), 0, sx, sy, r, areaW, areaH, margin, 2f, 3f))
        assertTrue(p.y > 300f)
    }

    @Test fun capacityIsRespected() {
        val p = LabelPlacer(2)
        val sx = floatArrayOf(50f, 200f, 350f); val sy = floatArrayOf(100f, 400f, 700f); val r = floatArrayOf(3f, 3f, 3f)
        val order = intArrayOf(0, 1, 2)
        assertTrue(p.place(50f, 100f, 3f, 40f, 16f, 0, order, 0, sx, sy, r, areaW, areaH, margin, 2f, 3f))
        assertTrue(p.place(200f, 400f, 3f, 40f, 16f, 1, order, 1, sx, sy, r, areaW, areaH, margin, 2f, 3f))
        assertFalse(p.place(350f, 700f, 3f, 40f, 16f, 2, order, 2, sx, sy, r, areaW, areaH, margin, 2f, 3f))
        p.clear()
        assertEquals(0, p.count)
    }

    /** A control over the chart (the "Around this note" chip) is kept clear: the name takes another spot, and the kept area isn't a placed name. */
    @Test fun aNameKeepsOutOfAKeptClearArea() {
        val p = placer()
        val sx = floatArrayOf(200f); val sy = floatArrayOf(300f); val r = floatArrayOf(5f)
        // The chip covers the spot under the star.
        p.keepClear(100f, 305f, 300f, 340f)
        assertTrue(p.place(200f, 300f, 5f, 80f, 16f, 0, intArrayOf(0), 1, sx, sy, r, areaW, areaH, margin, 2f, 3f))
        assertEquals("the kept area is not a name", 1, p.count)
        assertTrue("above its star instead (${p.top(0)}..${p.bottom(0)})", p.bottom(0) <= 305f)
        // Cleared each frame with the names? No: clear() keeps it; clearKept() drops it.
        p.clear()
        assertTrue(p.place(200f, 300f, 5f, 80f, 16f, 0, intArrayOf(0), 1, sx, sy, r, areaW, areaH, margin, 2f, 3f))
        assertTrue("still kept clear after clear()", p.bottom(0) <= 305f)
        p.clear(); p.clearKept()
        assertTrue(p.place(200f, 300f, 5f, 80f, 16f, 0, intArrayOf(0), 1, sx, sy, r, areaW, areaH, margin, 2f, 3f))
        assertTrue("under its star again", p.top(0) > 300f)
    }

    /**
     * Every control over the chart reports its own box (chips, active filters, hops) and lonely ring
     * stars are kept clear too: far more than 8. With room for 8, the ninth was silently dropped and
     * names drew under it (and over the selected star, kept clear last).
     */
    @Test fun manyKeptAreasAreAllKeptClear() {
        val p = placer()
        val sx = floatArrayOf(200f); val sy = floatArrayOf(300f); val r = floatArrayOf(5f)
        // Twelve small boxes far away, then the one under the star: it must still count.
        repeat(12) { k -> p.keepClear(10f + k * 30f, 700f, 30f + k * 30f, 720f) }
        p.keepClear(100f, 305f, 300f, 340f)
        assertTrue(p.place(200f, 300f, 5f, 80f, 16f, 0, intArrayOf(0), 1, sx, sy, r, areaW, areaH, margin, 2f, 3f))
        assertTrue("the 13th kept box moved the name above its star (${p.top(0)}..${p.bottom(0)})", p.bottom(0) <= 305f)
    }

    @Test fun aNameWithEverySpotUnderAKeptAreaIsSkipped() {
        val p = placer()
        val sx = floatArrayOf(200f); val sy = floatArrayOf(300f); val r = floatArrayOf(5f)
        p.keepClear(0f, 0f, areaW, areaH)
        assertFalse(p.place(200f, 300f, 5f, 80f, 16f, 0, intArrayOf(0), 1, sx, sy, r, areaW, areaH, margin, 2f, 3f))
        assertEquals(0, p.count)
    }
}
