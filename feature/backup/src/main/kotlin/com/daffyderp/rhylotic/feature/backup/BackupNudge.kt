package com.daffyderp.rhylotic.feature.backup

import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import com.daffyderp.rhylotic.core.designsystem.RhyPalette
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import kotlinx.coroutines.launch

/** When the notes list reminds about backups: gently, rarely, and never on an empty notebook. */
object BackupNudgeRule {
    const val DAY = 86_400_000L
    /** Two weeks without a backup is when losing the phone starts to cost real work. */
    const val STALE_DAYS = 14
    /** A dismissal quiets it for as long again. */
    const val QUIET_DAYS = 14

    enum class Kind { NEVER, STALE, FAILING }

    fun kind(s: BackupSettings, now: Long, quietUntil: Long, notes: Int): Kind? = when {
        notes == 0 || now < quietUntil -> null
        s.lastError != null && s.autoDaily -> Kind.FAILING
        s.lastBackupAt == null -> Kind.NEVER
        now - s.lastBackupAt > STALE_DAYS * DAY -> Kind.STALE
        else -> null
    }

    fun message(kind: Kind, s: BackupSettings, now: Long): String = when (kind) {
        Kind.NEVER -> "Your notes live only on this phone. A backup keeps them safe."
        Kind.FAILING -> "The daily backup didn't work: ${s.lastError}"
        // Short enough for one line on a phone, so no lone word ("ago.") is left on a second.
        Kind.STALE -> "Last backup ${ago(now - (s.lastBackupAt ?: now))}"
    }

    fun ago(ms: Long): String {
        val days = (ms / DAY).toInt()
        return when { days < 21 -> "$days days ago"; days < 60 -> "${days / 7} weeks ago"; days < 730 -> "${days / 30} months ago"; else -> "${days / 365} years ago" }
    }
}

/**
 * The reminder line at the top of the notes list. "Back up now" backs up at once when a folder
 * is set, otherwise opens Settings where backups are set up.
 */
@Composable
fun BackupNudge(manager: BackupManager, notes: Int, onOpenSettings: () -> Unit) {
    val settings by manager.prefs.settings.collectAsState(initial = null)
    val quiet by manager.prefs.nudgeQuietUntil.collectAsState(initial = Long.MAX_VALUE)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<String?>(null) }
    val s = settings ?: return
    val now = System.currentTimeMillis()
    val kind = BackupNudgeRule.kind(s, now, quiet, notes)
    BackupNudgeContent(
        message = done ?: kind?.let { BackupNudgeRule.message(it, s, now) },
        action = if (done != null) null else if (busy) "Backing up…" else "Back up now",
        onAction = {
            if (s.folderUri == null) onOpenSettings()
            else if (!busy) scope.launch {
                busy = true
                done = runCatching { manager.backupToFolder(); "Backed up to ${s.folderName ?: "your folder"}." }.getOrElse { "Backup failed: ${it.message ?: "unknown error"}" }
                busy = false
            }
        },
        onDismiss = { done = null; scope.launch { manager.prefs.quietNudge(now + BackupNudgeRule.QUIET_DAYS * BackupNudgeRule.DAY) } },
    )
}

/**
 * The nudge itself: a gilt-edged slip of paper with the archive mark, the words, and the action
 * under the words (so the words get the whole width and never strand their last one), and a
 * close mark. The words break balanced; the action is a deep gilt that reads at 4.5:1 or better
 * on the slip in every theme ([nudgeActionColor]).
 */
@Composable
fun BackupNudgeContent(message: String?, action: String?, onAction: () -> Unit, onDismiss: () -> Unit) {
    AnimatedVisibility(message != null) {
        val p = Rhy.palette
        val ink = nudgeActionColor(p)
        Row(
            Modifier
                .padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.xs)
                .fillMaxWidth()
                .raisedSurface(p, RhyShapes.control, color = nudgeSurface(p))
                .clip(RhyShapes.control)
                .drawBehind { drawRect(p.gilt, size = Size(3.dp.toPx(), size.height)) }
                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                .testTag("backup-nudge"),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(RhyIcons.Archive, contentDescription = null, tint = ink, modifier = Modifier.padding(top = 12.dp).size(20.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(top = 10.dp, bottom = if (action == null) 10.dp else 0.dp)) {
                Text(
                    message.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
                    color = p.ink,
                    modifier = Modifier.testTag("backup-nudge-text"),
                )
                if (action != null) {
                    // Pulled left by the button's own padding, so its words line up under the message.
                    RhyTextButton(onClick = onAction, contentColor = ink, modifier = Modifier.offset(x = (-14).dp)) {
                        Text(action, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(RhyIcons.Close, contentDescription = "Dismiss backup reminder", tint = p.inkSoft, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** The nudge's paper: the raised card washed with gilt (as the gilt notices are), as one colour. */
internal fun nudgeSurface(p: RhyPalette): Color = lerp(p.raised, p.giltWash, if (p.dark) 0.35f else 0.45f)

/**
 * The action's ink: the theme's gilt where it already reads at 4.5:1 on the nudge (the dark
 * themes), otherwise the gilt deepened toward the ink, step by step, until it does (Paper's gilt
 * alone is about 3:1 on cream).
 */
internal fun nudgeActionColor(p: RhyPalette): Color {
    val bg = nudgeSurface(p)
    for (i in 0..20) {
        val c = lerp(p.gilt, p.ink, i / 20f)
        if (contrastRatio(c, bg) >= 4.6) return c
    }
    return p.ink
}

/** WCAG 2 contrast ratio between two opaque colours, 1 to 21. */
internal fun contrastRatio(a: Color, b: Color): Double {
    val la = a.luminance().toDouble(); val lb = b.luminance().toDouble()
    return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
}
