package com.daffyderp.rhylotic.feature.update

import com.daffyderp.rhylotic.core.designsystem.RhyProgressBar
import com.daffyderp.rhylotic.core.designsystem.RhyButton
import com.daffyderp.rhylotic.core.designsystem.RhySecondaryButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

sealed interface UpdateUi {
    data object Idle : UpdateUi
    data object Checking : UpdateUi
    data object UpToDate : UpdateUi
    data class Available(val info: ReleaseInfo) : UpdateUi
    data class Downloading(val progress: Float) : UpdateUi
    data class Failed(val message: String) : UpdateUi
}

/** Settings section for checking and installing updates. */
@Composable
fun UpdateSection(updater: Updater) {
    var ui by remember { mutableStateOf<UpdateUi>(UpdateUi.Idle) }
    // Main.immediate: work that suspends on the database must resume on the main thread before it navigates or touches UI state.
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }

    fun install(info: ReleaseInfo) {
        if (!updater.canInstall()) { updater.openInstallPermission(); return }
        scope.launch {
            ui = UpdateUi.Downloading(0f)
            ui = runCatching {
                val file = updater.download(info) { p -> ui = UpdateUi.Downloading(p) }
                updater.install(file)
                UpdateUi.Available(info)
            }.getOrElse { UpdateUi.Failed("The download stopped. Check your connection and try again.") }
        }
    }

    UpdateSectionContent(
        ui = ui,
        onInstall = ::install,
        onCheck = {
            scope.launch {
                ui = UpdateUi.Checking
                ui = runCatching { updater.check() }.fold(
                    onSuccess = { info -> if (info == null) UpdateUi.UpToDate else UpdateUi.Available(info) },
                    onFailure = { UpdateUi.Failed("Couldn't reach GitHub. Check your connection and try again.") },
                )
            }
        },
    )
}

/** The updates card for a given state; stateless, so screenshots and tests can draw every state. */
@Composable
fun UpdateSectionContent(ui: UpdateUi, onInstall: (ReleaseInfo) -> Unit = {}, onCheck: () -> Unit = {}) {
    com.daffyderp.rhylotic.core.designsystem.SettingsCard("Updates") {
        when (val u = ui) {
            UpdateUi.Idle -> Text("New versions come from GitHub Releases.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            UpdateUi.Checking -> RhyProgressBar(null, Modifier.fillMaxWidth())
            UpdateUi.UpToDate -> Text("You have the latest version.", style = MaterialTheme.typography.bodyMedium)
            is UpdateUi.Available -> {
                Text("Version ${u.info.versionName} is ready.", style = MaterialTheme.typography.bodyLarge)
                if (u.info.notes.isNotBlank()) {
                    Text(u.info.notes.take(600), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                RhyButton(onClick = { onInstall(u.info) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Download and install") }
            }
            is UpdateUi.Downloading -> {
                Text("Downloading…", style = MaterialTheme.typography.bodyMedium)
                RhyProgressBar(u.progress, Modifier.fillMaxWidth())
            }
            is UpdateUi.Failed -> Text(u.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        if (ui !is UpdateUi.Available && ui !is UpdateUi.Downloading) {
            RhySecondaryButton(
                onClick = onCheck,
                modifier = Modifier.heightIn(min = 48.dp),
) { Text("Check for updates") }
        }
    }
}
