package com.daffyderp.rhylotic.core.model

/**
 * A drawing in a note: strokes on a page of [width] × [height] units (the canvas's size when it was
 * drawn; it scales to any width). Kept beside its picture as `<picture id>.strokes`, so the sketch
 * opens again for drawing exactly as it was left. The format is small, plain text and versioned:
 *
 *     rhylotic-sketch 1 <width> <height>
 *     <tool> <#AARRGGBB> <width> x,y,p x,y,p …
 *
 * one stroke per line, points as x, y and pressure (0–1), two decimals.
 */
data class Sketch(val width: Float, val height: Float, val strokes: List<Stroke>) {
    enum class Tool(val label: String) {
        PEN("Pen"), PENCIL("Pencil"), HIGHLIGHTER("Highlighter"), ERASER("Eraser"),
    }

    data class Point(val x: Float, val y: Float, val pressure: Float = 1f)

    /** One stroke: the tool, its colour (ARGB), its base width in page units, and its points. */
    data class Stroke(val tool: Tool, val color: Int, val width: Float, val points: List<Point>)

    fun encode(): String = buildString {
        append(HEADER).append(' ').append(fmt(width)).append(' ').append(fmt(height)).append('\n')
        for (s in strokes) {
            if (s.points.isEmpty()) continue
            append(s.tool.name.lowercase()).append(' ')
            append('#').append(String.format(java.util.Locale.ROOT, "%08X", s.color)).append(' ')
            append(fmt(s.width))
            for (p in s.points) append(' ').append(fmt(p.x)).append(',').append(fmt(p.y)).append(',').append(fmt(p.pressure))
            append('\n')
        }
    }

    companion object {
        const val HEADER = "rhylotic-sketch 1"
        /** The suffix of a sketch's stroke file, after its picture's attachment id. */
        const val STROKES = ".strokes"

        private fun fmt(v: Float): String {
            val r = Math.round(v * 100) / 100.0
            return if (r == Math.floor(r)) r.toLong().toString() else r.toString()
        }

        /** Reads [encode]'s text back; null if it isn't a sketch. Unreadable strokes are skipped. */
        fun decode(text: String): Sketch? {
            val lines = text.lines()
            val head = lines.firstOrNull()?.trim() ?: return null
            if (!head.startsWith(HEADER)) return null
            val size = head.removePrefix(HEADER).trim().split(' ').mapNotNull { it.toFloatOrNull() }
            if (size.size < 2 || size[0] <= 0f || size[1] <= 0f) return null
            val strokes = lines.drop(1).mapNotNull { line ->
                val parts = line.trim().split(' ')
                if (parts.size < 4) return@mapNotNull null
                val tool = Tool.entries.firstOrNull { it.name.equals(parts[0], ignoreCase = true) } ?: return@mapNotNull null
                val color = parts[1].removePrefix("#").toLongOrNull(16)?.toInt() ?: return@mapNotNull null
                val w = parts[2].toFloatOrNull() ?: return@mapNotNull null
                val points = parts.drop(3).mapNotNull { p ->
                    val v = p.split(',').mapNotNull { it.toFloatOrNull() }
                    if (v.size >= 2) Point(v[0], v[1], v.getOrElse(2) { 1f }.coerceIn(0f, 1f)) else null
                }
                if (points.isEmpty()) null else Stroke(tool, color, w, points)
            }
            return Sketch(size[0], size[1], strokes)
        }
    }
}
