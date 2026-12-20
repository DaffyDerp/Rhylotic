package com.daffyderp.rhylotic.core.designsystem

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Menus are the app's own rows (DESIGN.md: "menu rows are RhyMenuItem, never Material's
 * DropdownMenuItem"): Material's row brings its ripple, its type and its 12 dp padding, and looks
 * like any other app. This scans the app's sources so a stock row can't creep back in.
 */
class StockMenuRowsTest {
    private fun projectRoot(): File {
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "settings.gradle.kts").exists()) dir = dir.parentFile
        return checkNotNull(dir) { "no settings.gradle.kts above ${File("").absolutePath}" }
    }

    @Test fun noMenuUsesMaterialsRow() {
        val root = projectRoot()
        val sources = listOf("app/src/main", "core/designsystem/src/main").map { File(root, it) } +
            File(root, "feature").listFiles().orEmpty().map { File(it, "src/main") }
        val files = sources.filter { it.isDirectory }.flatMap { d -> d.walk().filter { it.extension == "kt" }.toList() }
        assertTrue("found no sources under $root", files.size > 20)
        val offenders = files.flatMap { f ->
            f.readLines().mapIndexedNotNull { n, line ->
                if (Regex("""\bDropdownMenuItem\b""").containsMatchIn(line.substringBefore("//"))) "${f.relativeTo(root)}:${n + 1}: ${line.trim()}" else null
            }
        }
        assertTrue("stock Material menu rows (use RhyMenuItem):\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }
}
