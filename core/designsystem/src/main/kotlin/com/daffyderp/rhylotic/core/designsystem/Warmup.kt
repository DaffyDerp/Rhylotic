package com.daffyderp.rhylotic.core.designsystem

import android.content.Context
import android.os.Build
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver

/**
 * Work the first frame would otherwise do on the main thread, done on a background thread while
 * the activity is still being created: parsing the Literata cuts the first screen sets (each
 * weight and optical size of the variable font is its own typeface, ~0.5 MB to parse) and
 * compiling the paper-grain shader. Compose's typeface cache is process-wide, so the first
 * composition finds them ready. Safe to skip: anything not warmed loads as before.
 */
object RhyWarmup {
    private const val SAMPLE = "The crossing · Letters to send · 2h ago · Tide tables 0123456789 “quoted” — fi fl"

    @Volatile private var started = false

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        Thread({
            android.os.Trace.beginSection("rhy.warmup")
            runCatching {
                val resolver = createFontFamilyResolver(app)
                val faces = ArrayList<Any?>()
                for (family in listOf(RhyFonts.Literata, RhyFonts.LiterataTitle)) {
                    for (w in intArrayOf(400, 500, 600)) faces += resolver.resolve(family, FontWeight(w), FontStyle.Normal).value
                    faces += resolver.resolve(family, FontWeight.Normal, FontStyle.Italic).value
                }
                faces += resolver.resolve(RhyFonts.LiterataDisplay, FontWeight.Normal, FontStyle.Normal).value
                faces += resolver.resolve(RhyFonts.WorkSans, FontWeight.Medium, FontStyle.Normal).value
                faces += resolver.resolve(RhyFonts.WorkSans, FontWeight.SemiBold, FontStyle.Normal).value
                // Lay out a line in each face, so the text engine's per-face caches are built here
                // rather than in the first screen's measure pass (~100 ms there in startup traces).
                val paint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = 48f }
                for (f in faces) {
                    val tf = f as? android.graphics.Typeface ?: continue
                    paint.typeface = tf
                    android.text.StaticLayout.Builder.obtain(SAMPLE, 0, SAMPLE.length, paint, 1000).build()
                }
            }
            if (Build.VERSION.SDK_INT >= 33) runCatching { warmGrain() }
            android.os.Trace.endSection()
        }, "rhy-warmup").apply { priority = Thread.NORM_PRIORITY; isDaemon = true }.start()
    }
}
