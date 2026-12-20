package com.daffyderp.rhylotic.feature.web

/**
 * Greedy placement of the Web's names, most important first (DESIGN.md §3, Contrast: labels must be
 * read, not guessed at). Each name tries four spots around its star (below, above, right, left),
 * is pushed back inside the canvas margins rather than clipped at an edge, and takes the first spot
 * that neither overlaps a name already placed nor covers its own star or a brighter one. A name with
 * no free spot is skipped this frame.
 *
 * One instance is reused every frame: placed boxes live in a flat float array, so nothing is
 * allocated while drawing.
 */
internal class LabelPlacer(private val capacity: Int) {
    private val boxes = FloatArray(capacity * 4)
    /** Areas no name may cover (controls drawn over the chart, like the "Around this note" chip). */
    private val kept = FloatArray(MAX_KEPT * 4)
    private var keptCount = 0

    /** Names placed since [clear]. */
    var count = 0
        private set

    /** Top-left of the text of the last name placed. */
    var x = 0f
        private set
    var y = 0f
        private set

    /** Forgets the names placed; the areas kept clear by [keepClear] stay until [clearKept]. */
    fun clear() { count = 0 }

    /**
     * Keeps the box [l],[t]–[r],[b] (canvas px) free of names: a control drawn over the chart. Not a
     * placed name ([count] doesn't change). At most [MAX_KEPT]; more are ignored.
     */
    fun keepClear(l: Float, t: Float, r: Float, b: Float) {
        if (keptCount >= MAX_KEPT) return
        val o = keptCount * 4
        kept[o] = l; kept[o + 1] = t; kept[o + 2] = r; kept[o + 3] = b
        keptCount++
    }

    fun clearKept() { keptCount = 0 }

    /**
     * Places a [w]×[h] name for the star at ([cx], [cy]) of radius [r], inside a [areaW]×[areaH]
     * canvas less [margin]. The name's plate is the text box grown by [pad]; it keeps [gap] from its
     * star. Obstacles are the star itself and the first [obstacleCount] stars of [order] (brightest
     * first), at [sx]/[sy] with radii [radii]. Returns false, placing nothing, when no spot is free.
     */
    fun place(
        cx: Float, cy: Float, r: Float, w: Float, h: Float,
        self: Int, order: IntArray, obstacleCount: Int, sx: FloatArray, sy: FloatArray, radii: FloatArray,
        areaW: Float, areaH: Float, margin: Float, gap: Float, pad: Float,
    ): Boolean {
        if (count >= capacity) return false
        for (spot in 0 until 4) {
            var tx: Float; var ty: Float
            when (spot) {
                0 -> { tx = cx - w / 2f; ty = cy + r + gap + pad }
                1 -> { tx = cx - w / 2f; ty = cy - r - gap - pad - h }
                2 -> { tx = cx + r + gap + pad; ty = cy - h / 2f }
                else -> { tx = cx - r - gap - pad - w; ty = cy - h / 2f }
            }
            // Inside the margins: shift rather than clip. A name wider than the canvas starts at the margin.
            tx = if (w > areaW - 2 * margin) margin else tx.coerceIn(margin, areaW - margin - w)
            ty = if (h > areaH - 2 * margin) margin else ty.coerceIn(margin, areaH - margin - h)
            val l = tx - pad; val t = ty - pad; val rr = tx + w + pad; val b = ty + h + pad
            if (overlapsPlaced(l, t, rr, b)) continue
            if (circleHits(sx[self], sy[self], r, l, t, rr, b)) continue
            var blocked = false
            for (k in 0 until obstacleCount) {
                val j = order[k]
                if (j == self) continue
                if (circleHits(sx[j], sy[j], radii[j], l, t, rr, b)) { blocked = true; break }
            }
            if (blocked) continue
            val o = count * 4
            boxes[o] = l; boxes[o + 1] = t; boxes[o + 2] = rr; boxes[o + 3] = b
            count++
            x = tx; y = ty
            return true
        }
        return false
    }

    /** The plate of placed name [k]: left, top, right, bottom. */
    fun left(k: Int) = boxes[k * 4]
    fun top(k: Int) = boxes[k * 4 + 1]
    fun right(k: Int) = boxes[k * 4 + 2]
    fun bottom(k: Int) = boxes[k * 4 + 3]

    private fun overlapsPlaced(l: Float, t: Float, r: Float, b: Float): Boolean {
        for (k in 0 until keptCount) {
            val o = k * 4
            if (l < kept[o + 2] && r > kept[o] && t < kept[o + 3] && b > kept[o + 1]) return true
        }
        for (k in 0 until count) {
            val o = k * 4
            if (l < boxes[o + 2] && r > boxes[o] && t < boxes[o + 3] && b > boxes[o + 1]) return true
        }
        return false
    }

    private fun circleHits(cx: Float, cy: Float, radius: Float, l: Float, t: Float, r: Float, b: Float): Boolean {
        val nx = cx.coerceIn(l, r); val ny = cy.coerceIn(t, b)
        val dx = cx - nx; val dy = cy - ny
        return dx * dx + dy * dy < radius * radius
    }

    /**
     * Room for every control over the chart (each chip reports its own box) plus a full ring of
     * lonely stars (at most [com.daffyderp.rhylotic.core.data.NotesRepository.WEB_MAX_LONELY]):
     * with 8, active filter chips used them up and names landed under controls and on the selected star.
     */
    private companion object { const val MAX_KEPT = 400 }
}
