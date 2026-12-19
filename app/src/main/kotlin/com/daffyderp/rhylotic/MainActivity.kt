package com.daffyderp.rhylotic

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import android.graphics.Color as AndroidColor
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.designsystem.isDark
import com.daffyderp.rhylotic.core.model.UserSettings
import com.daffyderp.rhylotic.feature.notes.EditorScreen
import com.daffyderp.rhylotic.feature.notes.PendingRenameCheck
import com.daffyderp.rhylotic.feature.notes.NotesListScreen
import com.daffyderp.rhylotic.feature.notes.TrashScreen
import com.daffyderp.rhylotic.feature.web.WebScreen
import com.daffyderp.rhylotic.feature.settings.SettingsScreen
import com.daffyderp.rhylotic.feature.update.UpdateSection
import com.daffyderp.rhylotic.feature.backup.BackupSection
import com.daffyderp.rhylotic.feature.backup.ImportSection
import com.daffyderp.rhylotic.feature.backup.rememberLibraries2Import
import kotlinx.coroutines.launch
import com.daffyderp.rhylotic.feature.update.Updater

class MainActivity : ComponentActivity() {
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        // Recreate the content's view of the intent so a reminder tap while open still navigates.
        setIntent(intent)
        recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val data = (application as RhyloticApplication).data
        setContent {
            // Null until settings are read, so the first-run screen never flashes for existing users.
            val loaded by data.settings.settings.collectAsStateWithLifecycle(initialValue = null)
            val settings = loaded ?: UserSettings()
            val dark = settings.theme.isDark(isSystemInDarkTheme())
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            RhyloticTheme(theme = settings.theme, font = settings.font) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    FirstRunGate(loaded) {
                        RhyloticNavHost()
                        PendingRenameCheck(shouldCheck = (application as RhyloticApplication)::claimPendingRenameCheck)
                    }
                }
            }
        }
    }
}

/**
 * Shows the welcome screen on first run only. Anyone who already has notes
 * (an existing install) skips it silently.
 */
@Composable
private fun FirstRunGate(settings: UserSettings?, content: @Composable () -> Unit) {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as RhyloticApplication
    val scope = androidx.compose.runtime.rememberCoroutineScope { kotlinx.coroutines.Dispatchers.Main.immediate }
    val noteCount by app.data.notes.activeCount.collectAsStateWithLifecycle(initialValue = -1)
    when {
        settings == null || noteCount < 0 -> Unit // still loading: draw nothing rather than the wrong screen
        settings.onboarded -> content()
        noteCount > 0 -> {
            androidx.compose.runtime.LaunchedEffect(Unit) { app.data.settings.setOnboarded(true) }
            content()
        }
        else -> {
            val finish: () -> Unit = { scope.launch { app.data.settings.setOnboarded(true) } }
            val import = rememberLibraries2Import(app.data.libraries2) { report ->
                if (report.added > 0 || report.updated > 0) app.data.settings.setOnboarded(true)
            }
            WelcomeContent(onImport = import, onStartFresh = finish)
        }
    }
}

private object Routes {
    const val NOTES = "notes"
    const val EDITOR = "note/{id}?new={new}&cursor={cursor}"
    const val SETTINGS = "settings"
    const val TRASH = "trash"
    const val TASKS = "tasks"
    const val COLLECTION = "collection/{folder}"
    fun collection(folder: String) = "collection/$folder"
    const val WEB = "web?focus={focus}"
    fun web(focus: String? = null) = if (focus == null) "web" else "web?focus=$focus"
    fun editor(id: String, isNew: Boolean = false, cursor: Int? = null) = "note/$id?new=$isNew" + (cursor?.let { "&cursor=$it" } ?: "")
}

/** 220 ms with a short slide: gentle motion that never makes the user wait. */
private const val NAV_MS = 220

@Composable
private fun RhyloticNavHost() {
    val nav = rememberNavController()
    // A tapped task reminder opens the Tasks screen.
    val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    androidx.compose.runtime.LaunchedEffect(activity?.intent) {
        val intent = activity?.intent ?: return@LaunchedEffect
        if (intent.getStringExtra(com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler.EXTRA_OPEN) == com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler.OPEN_TASKS) {
            intent.removeExtra(com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler.EXTRA_OPEN)
            nav.navigate(Routes.TASKS)
        }
    }
    NavHost(
        navController = nav,
        startDestination = Routes.NOTES,
        enterTransition = { fadeIn(tween(NAV_MS)) + slideInHorizontally(tween(NAV_MS)) { it / 12 } },
        exitTransition = { fadeOut(tween(NAV_MS)) },
        popEnterTransition = { fadeIn(tween(NAV_MS)) },
        popExitTransition = { fadeOut(tween(NAV_MS)) + slideOutHorizontally(tween(NAV_MS)) { it / 12 } },
    ) {
        composable(Routes.NOTES) {
            NotesListScreen(
                onOpenNote = { nav.navigate(Routes.editor(it)) },
                onCreateNote = { nav.navigate(Routes.editor(it, isNew = true)) },
                onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                onOpenTrash = { nav.navigate(Routes.TRASH) },
                onOpenWeb = { nav.navigate(Routes.web()) },
                onOpenNewNoteAt = { id, cursor -> nav.navigate(Routes.editor(id, isNew = true, cursor = cursor)) },
                onOpenCollection = { nav.navigate(Routes.collection(it)) },
                onOpenTasks = { nav.navigate(Routes.TASKS) },
            )
        }
        composable(Routes.TRASH) { TrashScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.TASKS) {
            com.daffyderp.rhylotic.feature.notes.TasksScreen(onBack = { nav.popBackStack() }, onOpenNote = { nav.navigate(Routes.editor(it)) })
        }
        composable(Routes.COLLECTION, arguments = listOf(navArgument("folder") { type = NavType.StringType })) { entry ->
            com.daffyderp.rhylotic.feature.notes.CollectionScreen(
                folderId = entry.arguments?.getString("folder").orEmpty(),
                onBack = { nav.popBackStack() },
                onOpenNote = { nav.navigate(Routes.editor(it)) },
                onOpenNewNote = { nav.navigate(Routes.editor(it, isNew = true)) },
            )
        }
        composable(Routes.WEB, arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
            WebScreen(
                focusId = entry.arguments?.getString("focus"),
                onOpenNote = { nav.navigate(Routes.editor(it)) },
                onBack = { nav.popBackStack() },
            )
        }
        composable(Routes.EDITOR, arguments = listOf(
                navArgument("id") { type = NavType.StringType },
                navArgument("new") { type = NavType.BoolType; defaultValue = false },
                navArgument("cursor") { type = NavType.IntType; defaultValue = -1 },
            ),
        ) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            EditorScreen(
                noteId = id,
                isNew = entry.arguments?.getBoolean("new") ?: false,
                startCursor = entry.arguments?.getInt("cursor")?.takeIf { it >= 0 },
                onBack = { nav.popBackStack() },
                onOpenNote = { nav.navigate(Routes.editor(it)) },
                onShowInWeb = { nav.navigate(Routes.web(id)) },
            )
        }
        composable(Routes.SETTINGS) {
            val context = androidx.compose.ui.platform.LocalContext.current
            val updater = remember {
                Updater(context.applicationContext, BuildConfig.UPDATE_REPO, BuildConfig.VERSION_CODE)
            }
            SettingsScreen(
                versionName = BuildConfig.VERSION_NAME,
                onBack = { nav.popBackStack() },
                extraSections = {
                    BackupSection((context.applicationContext as RhyloticApplication).backupManager)
                    ImportSection((context.applicationContext as RhyloticApplication).data.libraries2)
                    UpdateSection(updater)
                },
            )
        }
    }
}
