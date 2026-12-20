package com.daffyderp.rhylotic

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Words on screen that once described how the app worked and no longer do. In the notes list a
 * long press chooses the note (its actions are in the bars), so nothing may tell a person to hold
 * a note "and choose Move to trash", or to "hold its card in the list" for a menu. Scans every UI
 * source (the feature modules and the app), so a stale sentence can't come back in a new place.
 */
class StaleWordingTest {
    private val stale = listOf(
        "hold it and choose Move to trash",
        "Hold a note in the list and choose Move to trash",
        "or hold its card in the list",
        "hold its card in the list, then tap Pin",
    )

    @Test fun noScreenSaysAHoldDoesWhatItNoLongerDoes() {
        val roots = listOf(File("src/main"), File("../feature")).filter { it.exists() }
        assertTrue("found the sources from ${File(".").absolutePath}", roots.size == 2)
        val sources = roots.flatMap { r -> r.walkTopDown().filter { it.isFile && it.extension == "kt" && "/build/" !in it.absoluteFile.invariantSeparatorsPath && "/src/main/" in it.absoluteFile.invariantSeparatorsPath }.toList() }
        assertTrue("UI sources to scan", sources.size > 50)
        val found = sources.flatMap { f ->
            val text = f.readText()
            stale.filter { text.contains(it, ignoreCase = true) }.map { "${f.path}: “$it”" }
        }
        assertTrue("Stale wording on screen:\n" + found.joinToString("\n"), found.isEmpty())
    }
}
