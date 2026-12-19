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

    @Volatile private var started = false

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        Thread({
            android.os.Trace.beginSection("rhy.warmup")
            runCatching {
                val resolver = createFontFamilyResolver(app)
                for (family in listOf(RhyFonts.Literata, RhyFonts.LiterataTitle)) {
                    for (w in intArrayOf(400, 500, 600)) resolver.resolve(family, FontWeight(w), FontStyle.Normal)
                    resolver.resolve(family, FontWeight.Normal, FontStyle.Italic)
                }
                resolver.resolve(RhyFonts.LiterataDisplay, FontWeight.Normal, FontStyle.Normal)
                resolver.resolve(RhyFonts.WorkSans, FontWeight.Medium, FontStyle.Normal)
                resolver.resolve(RhyFonts.WorkSans, FontWeight.SemiBold, FontStyle.Normal)
            }
            if (Build.VERSION.SDK_INT >= 33) runCatching { warmGrain() }
            android.os.Trace.endSection()
        }, "rhy-warmup").apply { priority = Thread.NORM_PRIORITY; isDaemon = true }.start()
    }
}
