package com.daffyderp.rhylotic.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.data.DataContainerOwner
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.family
import com.daffyderp.rhylotic.core.model.FontChoice
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.core.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * @param extraSections slot for sections owned by other features (updates, import),
 * so this module doesn't depend on them.
 */
@Composable
fun SettingsScreen(
    versionName: String,
    onBack: () -> Unit,
    extraSections: @Composable () -> Unit = {},
) {
    val data = (LocalContext.current.applicationContext as DataContainerOwner).data
    val settings by data.settings.settings.collectAsState(initial = UserSettings())
    // Main.immediate: work that suspends on the database must resume on the main thread before it navigates or touches UI state.
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    SettingsContent(
        settings = settings,
        versionName = versionName,
        onBack = onBack,
        onTheme = { t -> scope.launch { data.settings.setTheme(t) } },
        onFont = { f -> scope.launch { data.settings.setFont(f) } },
        extraSections = extraSections,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsContent(
    settings: UserSettings,
    versionName: String,
    onBack: () -> Unit = {},
    onTheme: (ThemeChoice) -> Unit = {},
    onFont: (FontChoice) -> Unit = {},
    extraSections: @Composable () -> Unit = {},
) {
    val s = Rhy.spacing
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = s.gutter, vertical = s.md),
            verticalArrangement = Arrangement.spacedBy(s.xl),
        ) {
            Section("Theme", "Light is the default. The dark themes are drawn on their own, not inverted.") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                    ThemeChoice.entries.forEach { t ->
                        FilterChip(
                            selected = settings.theme == t,
                            onClick = { onTheme(t) },
                            label = { Text(t.label) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = selectedChipColors(),
                        )
                    }
                }
            }
            Section("Reading font", "Used for note text. Headings always use the serif.") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                    FontChoice.entries.forEach { f ->
                        FilterChip(
                            selected = settings.font == f,
                            onClick = { onFont(f) },
                            label = { Text(f.label, fontFamily = f.family()) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = selectedChipColors(),
                        )
                    }
                }
            }
            extraSections()
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                "Rhylotic $versionName\nYour notes stay on this phone. The only network use is checking for app updates.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun selectedChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
)

@Composable
fun Section(title: String, subtitle: String? = null, content: @Composable () -> Unit) {
    val s = Rhy.spacing
    Column(verticalArrangement = Arrangement.spacedBy(s.sm)) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        content()
    }
}
