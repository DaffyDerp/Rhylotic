package com.daffyderp.rhylotic.feature.backup

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.data.backup.BackupException
import com.daffyderp.rhylotic.core.data.importer.MarkdownVault
import com.daffyderp.rhylotic.core.data.importer.MarkdownVaultImporter
import com.daffyderp.rhylotic.core.data.importer.MarkdownVaultReader
import com.daffyderp.rhylotic.core.data.importer.MdProblem
import com.daffyderp.rhylotic.core.data.importer.VaultPreview
import com.daffyderp.rhylotic.core.data.importer.VaultReport
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyAlertDialog
import com.daffyderp.rhylotic.core.designsystem.RhyInkDots
import com.daffyderp.rhylotic.core.designsystem.RhySecondaryButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface VaultStep {
    data object Idle : VaultStep
    data object Reading : VaultStep
    data class Preview(val vault: MarkdownVault, val preview: VaultPreview) : VaultStep
    data object Importing : VaultStep
    data class Done(val report: VaultReport) : VaultStep
    data class Failed(val message: String) : VaultStep
}

/** Import a zipped Markdown folder or Obsidian vault: pick → preview → import → report. */
class MarkdownImportController(
    private val context: Context,
    private val importer: MarkdownVaultImporter,
    private val scope: CoroutineScope,
) {
    private val _step = MutableStateFlow<VaultStep>(VaultStep.Idle)
    val step: StateFlow<VaultStep> = _step.asStateFlow()
    private val temp get() = File(context.cacheDir, "markdown-import")

    fun picked(uri: Uri) {
        _step.value = VaultStep.Reading
        scope.launch {
            _step.value = try {
                val vault = withContext(Dispatchers.IO) {
                    val name = displayName(uri) ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Imported notes"
                    context.contentResolver.openInputStream(uri)?.use { MarkdownVaultReader.read(it, name, temp) }
                        ?: throw BackupException("Couldn't open that file.")
                }
                VaultStep.Preview(vault, importer.preview(vault))
            } catch (e: BackupException) {
                VaultStep.Failed(e.message ?: "Couldn't read that file.")
            } catch (e: Exception) {
                VaultStep.Failed("Couldn't read that file.")
            }
        }
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    fun confirm() {
        val p = _step.value as? VaultStep.Preview ?: return
        _step.value = VaultStep.Importing
        scope.launch {
            _step.value = try {
                VaultStep.Done(importer.import(p.vault))
            } catch (e: Exception) {
                VaultStep.Failed("The import didn't finish. ${e.message.orEmpty()}".trim())
            } finally {
                withContext(Dispatchers.IO) { temp.deleteRecursively() }
            }
        }
    }

    fun dismiss() {
        _step.value = VaultStep.Idle
        scope.launch(Dispatchers.IO) { temp.deleteRecursively() }
    }
}

/** Settings → Markdown and Obsidian: the card beside Libraries 2's. */
@Composable
fun MarkdownImportSection(importer: MarkdownVaultImporter) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    val controller = remember(importer) { MarkdownImportController(context.applicationContext, importer, scope) }
    val step by controller.step.collectAsState()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? -> if (uri != null) controller.picked(uri) }
    MarkdownImportSectionContent(onImport = { pick.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) })
    MarkdownImportDialogs(step, onConfirm = controller::confirm, onDismiss = controller::dismiss)
}

@Composable
fun MarkdownImportSectionContent(onImport: () -> Unit) {
    com.daffyderp.rhylotic.core.designsystem.SettingsCard("Markdown and Obsidian") {
        Text(
            "Bring in a folder of Markdown notes or an Obsidian vault, zipped: its folders, front matter, tags, links and pictures come too. Importing again only updates what changed.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RhySecondaryButton(onClick = onImport, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("import-markdown")) {
            Text("Import a vault or folder…", textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
        }
    }
}

@Composable
fun MarkdownImportDialogs(step: VaultStep, onConfirm: () -> Unit = {}, onDismiss: () -> Unit = {}) {
    val pal = Rhy.palette
    when (step) {
        VaultStep.Idle -> Unit
        VaultStep.Reading -> Working("Reading the notes in the zip…")
        VaultStep.Importing -> Working("Bringing your notes in…")
        is VaultStep.Preview -> {
            val p = step.preview
            RhyAlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Import “${p.name}”?") },
                text = {
                    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).testTag("markdown-preview"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            listOfNotNull(plural(p.notes, "note"), if (p.folders > 0) plural(p.folders, "folder") else null, if (p.attachments > 0) plural(p.attachments, "attachment") else null).joinToString(" · "),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            (if (p.isObsidian) "An Obsidian vault." else "A folder of Markdown notes.") + " It comes in as a folder called “${p.name}”; Obsidian's own settings stay behind.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (p.alreadyImported > 0) Text(
                            "${plural(p.alreadyImported, "note")} came in before. They're updated only if they changed there and you haven't edited them here.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Problems(p.problems)
                        Text("Your other notes stay as they are.", style = MaterialTheme.typography.bodySmall, color = pal.inkSoft)
                    }
                },
                confirmButton = { RhyTextButton(onClick = onConfirm, modifier = Modifier.testTag("markdown-import-confirm")) { Text("Import") } },
                dismissButton = { RhyTextButton(onClick = onDismiss) { Text("Cancel") } },
            )
        }
        is VaultStep.Done -> {
            val r = step.report
            RhyAlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Imported “${r.name}”") },
                text = {
                    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).testTag("markdown-report"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReportRow("Added", r.added)
                        ReportRow("Updated", r.updated)
                        ReportRow("Skipped", r.skipped)
                        if (r.skipped > 0) Text(
                            "Skipped notes were already here word for word, or you've edited them here since they came in (your edits are kept).",
                            style = MaterialTheme.typography.bodySmall, color = pal.inkSoft,
                        )
                        if (r.attachments > 0) Text("${plural(r.attachments, "attachment")} copied into Rhylotic.", style = MaterialTheme.typography.bodyMedium)
                        Problems(r.problems)
                    }
                },
                confirmButton = { RhyTextButton(onClick = onDismiss) { Text("Done") } },
            )
        }
        is VaultStep.Failed -> RhyAlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Couldn't import") },
            text = { Text(step.message) },
            confirmButton = { RhyTextButton(onClick = onDismiss) { Text("OK") } },
        )
    }
}

/** "Added   12": the word and its figure (tabular lining) at the row's end. */
@Composable
private fun ReportRow(label: String, n: Int) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.testTag("report-$label"), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Rhy.palette.ink, modifier = Modifier.weight(1f))
        Text("%,d".format(n), style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "lnum, tnum"), color = Rhy.palette.ink)
    }
}

/** Files that came in differently from how they were written, each with what was done. */
@Composable
private fun Problems(problems: List<MdProblem>) {
    if (problems.isEmpty()) return
    val pal = Rhy.palette
    Text("Read with care", style = Rhy.type.meta, color = pal.inkSoft, modifier = Modifier.padding(top = 4.dp).semantics { heading() })
    problems.take(12).forEach { pr ->
        Column {
            Text(pr.path, style = MaterialTheme.typography.bodyMedium, color = pal.ink)
            Text(pr.what, style = Rhy.type.caption, color = pal.inkSoft)
        }
    }
    if (problems.size > 12) Text("and ${problems.size - 12} more, all kept.", style = Rhy.type.caption, color = pal.inkSoft)
}

@Composable
private fun Working(text: String) {
    RhyAlertDialog(
        onDismissRequest = {}, confirmButton = {},
        text = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) { RhyInkDots(); Text(text) } },
    )
}

private fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "%,d %ss".format(n, word)
