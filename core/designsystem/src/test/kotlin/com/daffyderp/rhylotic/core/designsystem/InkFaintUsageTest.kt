package com.daffyderp.rhylotic.core.designsystem

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * inkFaint (and Material's `outline`, which is inkFaint) only reaches 3:1, so it must not colour text
 * that carries information (DESIGN.md §3, Contrast). This scans the app's own sources for lines that
 * use it as a text colour. Markdown's syntax ghosts, ornaments and the focus-mode fade are allowed, and
 * say so on the line with a `faint-ok:` note and a reason. A placeholder qualifies only when its field
 * also has a visible label (`faint-ok: placeholder of a labelled field …`): a placeholder that is a
 * field's only label ("Add a task", "Title") carries information, so it is inkSoft (WCAG 1.4.3).
 */
class InkFaintUsageTest {

    private val faint = Regex("""inkFaint|colorScheme\.outline\b(?!Variant)""")
    private val textish = Regex("""Text\(|TextStyle\(|copy\(color|style = |InkSpan\(|SpanStyle\(|setHintTextColor|setTextColor|LocalContentColor provides|^\s*color = """)

    private fun projectRoot(): File {
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "settings.gradle.kts").exists()) dir = dir.parentFile
        return checkNotNull(dir) { "no settings.gradle.kts above ${File("").absolutePath}" }
    }

    @Test fun inkFaintIsNotUsedAsTextColour() {
        val root = projectRoot()
        val sources = listOf("app/src/main", "core/designsystem/src/main").map { File(root, it) } +
            (File(root, "feature").listFiles().orEmpty().map { File(it, "src/main") })
        val files = sources.filter { it.isDirectory }.flatMap { d -> d.walk().filter { it.extension == "kt" }.toList() }
        assertTrue("found no sources under $root", files.size > 20)
        val offenders = files.flatMap { f ->
            f.readLines().mapIndexedNotNull { n, line ->
                val code = line.substringBefore("// faint-ok:")
                if (faint.containsMatchIn(code) && textish.containsMatchIn(code) && !line.contains("// faint-ok:") && f.name != "Color.kt") {
                    "${f.relativeTo(root)}:${n + 1}: ${line.trim()}"
                } else null
            }
        }
        assertTrue("inkFaint used as a text colour (use inkSoft, or add `// faint-ok: <reason>` for a mark):\n" + offenders.joinToString("\n"), offenders.isEmpty())
        val unlabelled = files.flatMap { f ->
            f.readLines().mapIndexedNotNull { n, line ->
                val reason = line.substringAfter("// faint-ok:", "").trim()
                if (reason.startsWith("placeholder") && !reason.contains("labelled field")) "${f.relativeTo(root)}:${n + 1}: ${line.trim()}" else null
            }
        }
        assertTrue("a faint placeholder must belong to a field with a visible label; one that is the field's only label is inkSoft:\n" + unlabelled.joinToString("\n"), unlabelled.isEmpty())
    }

    /** The test's own rule, on samples: an unlabelled placeholder no longer passes as faint-ok. */
    @Test fun aPlaceholderIsFaintOkOnlyBesideAVisibleLabel() {
        fun allowed(line: String): Boolean {
            val reason = line.substringAfter("// faint-ok:", "").trim()
            return reason.isNotEmpty() && (!reason.startsWith("placeholder") || reason.contains("labelled field"))
        }
        assertTrue(allowed("Text(\"Empty\", color = p.inkFaint) // faint-ok: placeholder of a labelled field (its name stands beside it)"))
        assertTrue(allowed("Text(\"\u2042\", color = p.inkFaint) // faint-ok: ornament"))
        assertTrue(!allowed("Text(\"Add a task\", color = p.inkFaint) // faint-ok: placeholder"))
    }
}
