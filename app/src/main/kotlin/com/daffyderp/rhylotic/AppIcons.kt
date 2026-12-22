package com.daffyderp.rhylotic

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.model.AppIconChoice
import com.daffyderp.rhylotic.core.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The launcher icon's looks. Each is an activity-alias (`.Launcher<Name>`) in the manifest pointing
 * at MainActivity; exactly one is enabled. Switching enables the new one before disabling the old,
 * so there is never a moment with no way into the app.
 *
 * Android closes a task whose launcher entry is switched off, whatever DONT_KILL_APP says: changed
 * on the spot, choosing an icon threw the person out onto the home screen (seen on the emulator,
 * journey 13, 2026-12-22). So the choice is only kept while Rhylotic is open, and [onLeave] makes the
 * change once they have gone.
 */
object AppIcons {
    /** The look chosen in Settings, which the launcher shows after the next [onLeave]. */
    @Volatile var wanted: AppIconChoice? = null

    /**
     * Rhylotic has stopped. Changes the launcher's icon if another was chosen, unless the person is
     * coming straight back: a turned screen, the phone going to sleep, or a file or photo picker
     * open on top (closing the task then would lose what they were picking for).
     */
    fun onLeave(activity: android.app.Activity) {
        val choice = wanted ?: return
        if (activity.isChangingConfigurations || choice == current(activity)) return
        if (activity.getSystemService(android.os.PowerManager::class.java)?.isInteractive == false) return
        val top = runCatching {
            activity.getSystemService(android.app.ActivityManager::class.java).appTasks.firstOrNull { it.taskInfo?.taskId == activity.taskId }?.taskInfo?.topActivity
        }.getOrNull()
        if (top != null && top.packageName != activity.packageName) return
        apply(activity.applicationContext, choice)
    }

    fun alias(choice: AppIconChoice) = "com.daffyderp.rhylotic.Launcher" + choice.label
    private fun component(ctx: Context, choice: AppIconChoice) = ComponentName(ctx.packageName, alias(choice))

    fun apply(ctx: Context, choice: AppIconChoice) {
        val pm = ctx.packageManager
        pm.setComponentEnabledSetting(component(ctx, choice), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        for (other in AppIconChoice.entries) if (other != choice) {
            // The manifest's default (Paper) is enabled by default, the others disabled: say so outright either way.
            pm.setComponentEnabledSetting(component(ctx, other), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }

    /** The look the launcher shows now, from the package manager itself. */
    fun current(ctx: Context): AppIconChoice {
        val pm = ctx.packageManager
        return AppIconChoice.entries.firstOrNull { c ->
            when (pm.getComponentEnabledSetting(component(ctx, c))) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> c == AppIconChoice.PAPER
                else -> false
            }
        } ?: AppIconChoice.PAPER
    }

    fun foreground(choice: AppIconChoice): Int = when (choice) {
        AppIconChoice.PAPER -> R.drawable.ic_launcher_foreground
        AppIconChoice.INK -> R.drawable.ic_launcher_foreground_ink
        AppIconChoice.LAMPLIGHT -> R.drawable.ic_launcher_foreground_lamplight
        AppIconChoice.FOREST -> R.drawable.ic_launcher_foreground_forest
        AppIconChoice.OXBLOOD -> R.drawable.ic_launcher_foreground_oxblood
    }

    fun background(choice: AppIconChoice): Int = when (choice) {
        AppIconChoice.PAPER -> R.color.icon_bg
        AppIconChoice.INK -> R.color.icon_bg_ink
        AppIconChoice.LAMPLIGHT -> R.color.icon_bg_lamplight
        AppIconChoice.FOREST -> R.color.icon_bg_forest
        AppIconChoice.OXBLOOD -> R.color.icon_bg_oxblood
    }
}

/** Settings → Appearance → App icon, wired to the stored choice and the launcher. */
@Composable
fun AppIconSection() {
    val app = LocalContext.current.applicationContext as RhyloticApplication
    val settings by app.data.settings.settings.collectAsState(initial = UserSettings())
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    AppIconPicker(chosen = settings.custom.appIcon) { c ->
        AppIcons.wanted = c
        scope.launch { app.data.settings.setAppIcon(c) }
    }
}

/** Each look as the launcher will draw it (a round mask on its ground), its name under it; the chosen one ringed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppIconPicker(chosen: AppIconChoice, onChoose: (AppIconChoice) -> Unit) {
    val ui = Rhy.palette
    val ctx = LocalContext.current
    val haptics = com.daffyderp.rhylotic.core.designsystem.rememberHaptics()
    androidx.compose.foundation.layout.Spacer(Modifier.size(Rhy.spacing.sm))
    Text("App icon", style = MaterialTheme.typography.titleSmall)
    Text("How Rhylotic looks on your home screen. It changes when you leave Rhylotic.", style = Rhy.type.caption, color = ui.inkSoft)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.md), verticalArrangement = Arrangement.spacedBy(Rhy.spacing.sm), modifier = Modifier.testTag("app-icons")) {
        AppIconChoice.entries.forEach { c ->
            val on = c == chosen
            Column(
                Modifier.widthIn(min = 64.dp).clip(RoundedCornerShape(12.dp))
                    .selectable(on, role = Role.RadioButton) { haptics.tick(); onChoose(c) }
                    .padding(vertical = 6.dp, horizontal = 4.dp)
                    .testTag("app-icon-${c.name}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                    val ground = Color(ctx.getColor(AppIcons.background(c)))
                    Canvas(Modifier.size(56.dp)) {
                        if (on) drawCircle(ui.ink, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
                        else drawCircle(ui.inkFaint.copy(alpha = 0.5f), size.minDimension / 2 - 4.dp.toPx(), style = Stroke(1.dp.toPx())) // faint-ok: the ring around an unchosen icon, a mark
                    }
                    // The 108-unit adaptive foreground: the middle 72 units are what a launcher's mask shows.
                    Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).background(ground), contentAlignment = Alignment.Center) {
                        Image(painterResource(AppIcons.foreground(c)), contentDescription = null, modifier = Modifier.requiredSize(72.dp))
                    }
                }
                Text(c.label, style = MaterialTheme.typography.labelMedium, color = if (on) ui.ink else ui.inkSoft, textAlign = TextAlign.Center)
            }
        }
    }
}
