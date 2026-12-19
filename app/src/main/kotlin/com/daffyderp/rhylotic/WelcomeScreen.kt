package com.daffyderp.rhylotic

import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Link
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy

/** First run only: bring notes over from Libraries 2, or start fresh. */
@Composable
fun WelcomeContent(onImport: () -> Unit, onStartFresh: () -> Unit) {
    val s = Rhy.spacing
    // Scrolls, so at the largest text sizes the buttons are never out of reach.
    Box(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(s.xxl), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(s.lg)) {
            Icon(Icons.Outlined.AutoStories, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
            Text("Welcome to Rhylotic", style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
            Text(
                "A quiet place for notes, linked thoughts and lists.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(s.sm)) {
                for ((icon, line) in listOf(
                    Icons.Outlined.Link to "Markdown notes that link to each other, with tags, folders and search.",
                    Icons.Outlined.TaskAlt to "Tasks with reminders, collections for books and recipes, quick capture.",
                    Icons.Outlined.Lock to "Private: everything stays on this phone, with locks and your own backups.",
                )) androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.Top) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 2.dp).size(20.dp))
                    Text(line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = s.md))
                }
            }
            Text(
                "Coming from Libraries 2? Choose its backup (.zip, with or without a password) or its Markdown export, and your notes, folders, tags, links and pictures come across.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onImport, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Import from Libraries 2") }
            OutlinedButton(onClick = onStartFresh, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Start with a blank page") }
        }
    }
}
