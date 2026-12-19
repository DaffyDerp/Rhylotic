package com.daffyderp.rhylotic.feature.notes

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * How notes read and write, chosen from the editor's menu and kept on this phone:
 * a drop cap opening the formatted view, focus mode (everything but the paragraph being written
 * fades back) and typewriter scrolling (the line being written stays at the same height).
 */
internal class ReadingPrefs(context: Context) {
    private val store = context.getSharedPreferences("reading", Context.MODE_PRIVATE)
    var dropCap by mutableStateOf(store.getBoolean(DROP_CAP, true))
        private set
    var focus by mutableStateOf(store.getBoolean(FOCUS, false))
        private set
    var typewriter by mutableStateOf(store.getBoolean(TYPEWRITER, false))
        private set

    fun chooseDropCap(on: Boolean) { dropCap = on; store.edit().putBoolean(DROP_CAP, on).apply() }
    fun chooseFocus(on: Boolean) { focus = on; store.edit().putBoolean(FOCUS, on).apply() }
    fun chooseTypewriter(on: Boolean) { typewriter = on; store.edit().putBoolean(TYPEWRITER, on).apply() }

    private companion object {
        const val DROP_CAP = "dropCap"
        const val FOCUS = "focus"
        const val TYPEWRITER = "typewriter"
    }
}

@Composable
internal fun rememberReadingPrefs(): ReadingPrefs {
    val context = LocalContext.current.applicationContext
    return remember(context) { ReadingPrefs(context) }
}

/** The paragraph around [cursor]: text between blank lines. */
internal fun paragraphAround(text: String, cursor: Int): IntRange {
    val c = cursor.coerceIn(0, text.length)
    val start = text.lastIndexOf("\n\n", (c - 1).coerceAtLeast(0)).let { if (it < 0 || c == 0) 0 else it + 2 }.coerceAtMost(c)
    val end = text.indexOf("\n\n", c).let { if (it < 0) text.length else it }
    return start until end
}
