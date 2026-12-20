package com.daffyderp.rhylotic.feature.backup

import com.daffyderp.rhylotic.core.designsystem.RhySecondaryButton
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.data.importer.ImportReport
import com.daffyderp.rhylotic.core.data.importer.Libraries2Importer
import kotlinx.coroutines.Dispatchers

/**
 * Remembers an import flow: a file picker plus its dialogs. Returns the
 * function that opens the picker; the dialogs are drawn where this is called.
 */
@Composable
fun rememberLibraries2Import(importer: Libraries2Importer, onImported: suspend (ImportReport) -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    val controller = remember(importer) {
        val locks = (context.applicationContext as? com.daffyderp.rhylotic.core.data.DataContainerOwner)?.data?.locks
        ImportController(context.applicationContext, importer, scope, onImported, locks)
    }
    val step by controller.step.collectAsState()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? -> if (uri != null) controller.picked(uri) }
    ImportDialogs(step, ImportActions(
        onPassword = controller::password, onConfirm = controller::confirm, onDismiss = controller::dismiss,
        onStartUnlock = controller::startUnlock, onUnlock = controller::unlock,
    ))
    return { pick.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }
}

@Composable
fun ImportSection(importer: Libraries2Importer) {
    val open = rememberLibraries2Import(importer)
    ImportSectionContent(onImport = open)
}

@Composable
fun ImportSectionContent(onImport: () -> Unit) {
    com.daffyderp.rhylotic.core.designsystem.SettingsCard("Libraries 2") {
        Text(
            "Bring notes across from a Libraries 2 backup (.zip or password-protected) or its Markdown export. Importing again only adds what's new.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // The card is titled Libraries 2, so the button needn't repeat it: "Import from Libraries 2…"
        // wrapped at 2.0x with "2…" alone on a line. Full width, it grows with its text if it ever wraps.
        RhySecondaryButton(onClick = onImport, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("import-libraries2")) {
            Text("Import notes…", textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
        }
    }
}
