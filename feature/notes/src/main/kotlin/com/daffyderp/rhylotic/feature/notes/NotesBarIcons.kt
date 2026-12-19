package com.daffyderp.rhylotic.feature.notes

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Icons the notes bars need that the shared set draws ambiguously. Same 24-unit grid and pen as RhyIcons. */
internal object NotesBarIcons {
    /**
     * The web of linked notes as a small constellation: five stars of different sizes joined by
     * fine lines into an open, lopsided figure, so it can't be read as an hourglass or an X.
     */
    val Constellation: ImageVector by lazy {
        val b = ImageVector.Builder(name = "Rhy.Constellation", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        fun line(d: String, w: Float = 1.15f) = b.addPath(addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = w, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        fun star(x: Float, y: Float, r: Float) = b.addPath(addPathNodes("M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"), fill = SolidColor(Color.Black))
        // The figure: a long arm up to the left, a short spur down, and a triangle to the right.
        line("M4.6 17.2L9.4 10.2")
        line("M9.4 10.2L16.2 5.4")
        line("M9.4 10.2L17.6 14.2")
        line("M16.2 5.4L17.6 14.2")
        line("M17.6 14.2L12.4 19.4")
        star(4.6f, 17.2f, 1.55f)
        star(9.4f, 10.2f, 2.15f)
        star(16.2f, 5.4f, 1.7f)
        star(17.6f, 14.2f, 1.9f)
        star(12.4f, 19.4f, 1.35f)
        b.build()
    }
}
