package com.daffyderp.rhylotic.crash

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyCardAction
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.SettingsCard
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The notice on the launch after a crash, at the top of the notes list (where the backup nudge
 * goes; it stands in for the nudge while it shows). Shown until the report is shared or dismissed.
 * @return whether it is showing, so the caller can hold back other notices.
 */
@Composable
fun CrashNotice(reports: CrashReports): Boolean {
    val pending by reports.pending.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(reports) { withContext(Dispatchers.IO) { reports.refresh() } }
    CrashNoticeContent(
        visible = pending,
        onShare = { reports.shareReport(context) },
        onDismiss = { reports.dismiss() },
    )
    return pending
}

/**
 * A gilt slip (a gentle notice, not an alarm): the info mark, "Something went wrong last time" as
 * its heading, one line saying what was kept and that it has no note text, then Share the report
 * and Dismiss in ink, under the words so the words get the whole width.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CrashNoticeContent(visible: Boolean, onShare: () -> Unit, onDismiss: () -> Unit) {
    AnimatedVisibility(visible) {
        val p = Rhy.palette
        Row(
            Modifier
                .padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.xs)
                .fillMaxWidth()
                .raisedSurface(p, RhyShapes.control)
                .clip(RhyShapes.control)
                .drawBehind {
                    drawRect(p.giltWash.copy(alpha = if (p.dark) 0.35f else 0.45f))
                    drawRect(p.gilt, size = Size(3.dp.toPx(), size.height))
                }
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 4.dp)
                .testTag("crash-notice"),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(RhyIcons.Info, contentDescription = null, tint = p.ink, modifier = Modifier.padding(top = 2.dp).size(20.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Something went wrong last time",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold, lineBreak = LineBreak.Heading),
                    color = p.ink,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    "Rhylotic closed unexpectedly. A report was saved on this phone, with no note text in it.",
                    style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Paragraph),
                    color = p.inkSoft,
                    modifier = Modifier.padding(top = 2.dp),
                )
                // Pulled left by the buttons' own padding, so their words line up under the message.
                FlowRow(Modifier.offset(x = (-14).dp)) {
                    RhyTextButton(onClick = onShare, contentColor = p.ink) { Text("Share the report", fontWeight = FontWeight.SemiBold) }
                    RhyTextButton(onClick = onDismiss, contentColor = p.ink) { Text("Dismiss") }
                }
            }
        }
    }
}

/** Settings → About: Send feedback (the file is made off the main thread, then the share sheet opens). */
@Composable
fun AboutSection(reports: CrashReports) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    AboutSectionContent(busy = busy, onSendFeedback = {
        if (!busy) scope.launch {
            busy = true
            val file = runCatching { withContext(Dispatchers.IO) { reports.writeFeedback() } }.getOrNull()
            busy = false
            if (file != null) reports.shareFeedback(context, file)
        }
    })
}

@Composable
fun AboutSectionContent(busy: Boolean = false, onSendFeedback: () -> Unit = {}) {
    SettingsCard("About") {
        Text(
            "One file for you to send: the app version, this phone and its Android version, the app's recent log and the last crash report. No note text.",
            style = Rhy.type.caption, color = Rhy.palette.inkSoft,
        )
        RhyCardAction(
            title = if (busy) "Preparing…" else "Send feedback",
            onClick = onSendFeedback,
            icon = RhyIcons.Quill,
            enabled = !busy,
            modifier = Modifier.testTag("send-feedback"),
        )
    }
}
