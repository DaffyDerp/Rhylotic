package com.daffyderp.rhylotic

import com.daffyderp.rhylotic.core.designsystem.RhyButton
import com.daffyderp.rhylotic.core.designsystem.RhySecondaryButton
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.largeText
import com.daffyderp.rhylotic.core.designsystem.RhyWordmark
import com.daffyderp.rhylotic.core.designsystem.Engraving
import com.daffyderp.rhylotic.core.designsystem.EngravingArt
import com.daffyderp.rhylotic.core.designsystem.paperGrain
import androidx.compose.foundation.background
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
    val p = Rhy.palette
    // A title page: the wordmark, an engraving, three promises, and two ways to begin.
    // Scrolls, so at the largest text sizes the buttons are never out of reach.
    Box(
        Modifier.fillMaxSize().background(p.canvas).paperGrain(p).safeDrawingPadding()
            .verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = s.xxl, vertical = s.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.widthIn(max = 420.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(s.lg)) {
            EngravingArt(Engraving.Inkwell, Modifier.size(if (largeText()) 110.dp else 150.dp))
            // One heading for TalkBack: "Welcome to Rhylotic".
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clearAndSetSemantics { text = androidx.compose.ui.text.AnnotatedString("Welcome to Rhylotic"); heading() },
            ) {
                Text("Welcome to", style = Rhy.type.caption.copy(fontSize = 17.sp, lineHeight = 22.sp), color = p.inkSoft)
                RhyWordmark(style = Rhy.type.display.copy(fontSize = 52.sp, lineHeight = 56.sp), modifier = Modifier.offset(y = (-6).dp))
            }
            Text(
                "A quiet place for notes, linked thoughts and lists.",
                style = Rhy.type.reading, color = p.inkSoft, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Text("\u2042", style = Rhy.type.display.copy(fontSize = 20.sp, lineHeight = 24.sp), color = p.inkFaint) // faint-ok: ornament
            Column(verticalArrangement = Arrangement.spacedBy(s.md), modifier = Modifier.fillMaxWidth()) {
                for ((icon, line) in listOf(
                    RhyIcons.Link to "Markdown notes that link to each other, with tags, folders and search.",
                    RhyIcons.Tasks to "Tasks with reminders, collections for books and recipes, quick capture.",
                    RhyIcons.Lock to "Private: everything stays on this phone, with locks and your own backups.",
                )) androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.Top) {
                    Icon(icon, contentDescription = null, tint = p.accent, modifier = Modifier.padding(top = 2.dp).size(20.dp))
                    Text(line, style = MaterialTheme.typography.bodyMedium, color = p.ink, modifier = Modifier.padding(start = s.md))
                }
            }
            Text(
                "Coming from Libraries 2? Choose its backup (.zip, with or without a password) or its Markdown export, and your notes, folders, tags, links and pictures come across.",
                style = Rhy.type.caption, color = p.inkSoft,
            )
            RhyButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) { Text("Import from Libraries 2") }
            RhySecondaryButton(onClick = onStartFresh, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Start with a blank page") }
        }
    }
}
