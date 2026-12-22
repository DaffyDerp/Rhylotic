package com.daffyderp.rhylotic

import androidx.lifecycle.lifecycleScope
import com.daffyderp.rhylotic.feature.notes.Place
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.consumeWindowInsets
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.fillMaxSize
import android.graphics.Color as AndroidColor
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.semantics.semantics
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.designsystem.isDark
import com.daffyderp.rhylotic.core.model.UserSettings
import com.daffyderp.rhylotic.feature.notes.EditorScreen
import com.daffyderp.rhylotic.feature.notes.swipeActions
import com.daffyderp.rhylotic.feature.notes.toolbarLayout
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

/** A FragmentActivity (still a ComponentActivity) so the fingerprint prompt can attach to it. */
class MainActivity : androidx.fragment.app.FragmentActivity() {
    private val relock = android.os.Handler(android.os.Looper.getMainLooper())
    private val relockNow = Runnable {
        val locks = (application as RhyloticApplication).data.locks
        locks.close()
        locks.appLocked.value = true // shown only if "Lock Rhylotic" is on
    }

    /** Locked notes lock again 30 s after Rhylotic leaves the screen (long enough for the save on stop). */
    override fun onStop() {
        super.onStop()
        AppIcons.onLeave(this)
        if (!isChangingConfigurations) relock.postDelayed(relockNow, RELOCK_MS)
    }

    override fun onStart() {
        super.onStart()
        relock.removeCallbacks(relockNow)
    }

    private companion object { const val RELOCK_MS = 30_000L }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        logIntent("new intent", intent)
        // Recreate the content's view of the intent so a reminder tap while open still navigates.
        setIntent(intent)
        recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) logIntent("opened by", intent)
        val data = (application as RhyloticApplication).data
        // Benchmark builds only: seed sample notes so the list and the Web can be measured at size.
        // Seeded once per install (a flag in plain prefs), so later launches measure the app, not the seeding.
        if (BuildConfig.BENCHMARK) intent.getIntExtra("seedNotes", 0).takeIf { it > 0 }?.let { count ->
            val prefs = getSharedPreferences("benchmark", MODE_PRIVATE)
            if (prefs.getInt("seeded", 0) != count) kotlinx.coroutines.runBlocking {
                data.notes.seedForBenchmark(count, intent.getIntExtra("seedLinked", 0))
                data.settings.setOnboarded(true)
                prefs.edit().putInt("seeded", count).commit()
            }
        }
        // A benchmark that opens a screen directly (the 100k-word note) may run on a fresh install with
        // no notes, where the first-run welcome would stand in front of every route: skip it.
        if (BuildConfig.BENCHMARK && intent.getStringExtra("benchRoute") != null) kotlinx.coroutines.runBlocking { data.settings.setOnboarded(true) }
        // The long manuscript is made here, before anything is drawn, and opened the way the Notes widget
        // opens a note (a path the app already uses), with timings in logcat for the benchmark's report.
        if (BuildConfig.BENCHMARK && intent.getStringExtra("benchRoute") == "longnote") {
            val t0 = android.os.SystemClock.elapsedRealtime()
            val id = kotlinx.coroutines.runBlocking { data.notes.seedLongNoteForBenchmark(intent.getIntExtra("longNoteWords", 100_000)) }
            android.util.Log.i("RhyBench", "long note $id ready in ${android.os.SystemClock.elapsedRealtime() - t0} ms")
            intent.removeExtra("benchRoute")
            intent.putExtra(NotesWidget.EXTRA_OPEN_NOTE, id)
        }
        // The stored icon choice (one made in an earlier run, or restored from a backup, too).
        lifecycleScope.launch { data.settings.settings.collect { AppIcons.wanted = it.custom.appIcon } }
        setContent {
            // Null until settings are read, so the first-run screen never flashes for existing users.
            val loaded by data.settings.settings.collectAsStateWithLifecycle(initialValue = null)
            val settings = loaded ?: UserSettings()
            val dark = settings.theme.isDark(isSystemInDarkTheme())
            // With "Lock Rhylotic" on, the recent-apps view shows a blank card instead of a note.
            androidx.compose.runtime.LaunchedEffect(settings.appLock) {
                if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!settings.appLock)
            }
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            RhyloticTheme(theme = settings.theme, font = settings.font, accents = settings.custom.accents) {
              // The person's arrangement (Settings → Customise), read by the note cards, the dock and the editor's toolbar;
              // and the first-time hints, each shown until it's dismissed (only once settings are read, so none flashes).
              val hintScope = androidx.compose.runtime.rememberCoroutineScope()
              val seen = settings.custom.hintsSeen
              val hints = remember(seen, loaded != null) {
                  com.daffyderp.rhylotic.core.designsystem.Hints(seen, enabled = loaded != null) { id -> hintScope.launch { data.settings.markHintSeen(id) } }
              }
              androidx.compose.runtime.CompositionLocalProvider(
                com.daffyderp.rhylotic.core.designsystem.LocalHints provides hints,
                com.daffyderp.rhylotic.feature.notes.LocalSwipeActions provides settings.custom.swipeActions(),
                com.daffyderp.rhylotic.feature.notes.LocalDockOrder provides com.daffyderp.rhylotic.feature.notes.dockOrder(settings.custom.dockOrder),
                com.daffyderp.rhylotic.feature.notes.LocalToolbarLayout provides settings.custom.toolbarLayout(),
              ) {
                // Test tags double as resource ids, so UI Automator (benchmarks) can find the list and the Web.
                @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
                Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }, color = MaterialTheme.colorScheme.background) {
                    AppLock(loaded) {
                        FirstRunGate(loaded) {
                            RhyloticNavHost()
                            PendingRenameCheck(shouldCheck = (application as RhyloticApplication)::claimPendingRenameCheck)
                        }
                    }
                    com.daffyderp.rhylotic.feature.notes.RecoveryKeyPrompt()
                }
              }
            }
        }
    }
}

/** For the recent log: how the app was opened (the action and the extras' names, never their values). */
private fun logIntent(what: String, intent: android.content.Intent?) {
    val keys = runCatching { intent?.extras?.keySet()?.sorted()?.joinToString() }.getOrNull().orEmpty()
    com.daffyderp.rhylotic.core.model.RhyLog.i("Intent", "$what ${intent?.action ?: "no action"}${if (keys.isNotEmpty()) " with $keys" else ""}")
}

/**
 * "Lock Rhylotic": nothing of the app is drawn until the lock password or fingerprint is given.
 * Opening the app doesn't open locked notes; they still ask for themselves.
 */
@Composable
private fun AppLock(settings: UserSettings?, content: @Composable () -> Unit) {
    val activity = androidx.compose.ui.platform.LocalContext.current as? androidx.fragment.app.FragmentActivity
    val locks = (activity?.application as? RhyloticApplication)?.data?.locks
    val locked by (locks?.appLocked ?: kotlinx.coroutines.flow.MutableStateFlow(false)).collectAsStateWithLifecycle()
    if (settings == null) return // unknown yet: draw nothing rather than the notes
    if (!settings.appLock || locks == null || !locks.isSetUp || !locked) { content(); return }
    var error by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var forgot by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val fingerprint = androidx.compose.runtime.remember { com.daffyderp.rhylotic.feature.notes.BiometricLock.enabled(locks) && activity != null && com.daffyderp.rhylotic.feature.notes.BiometricLock.available(activity) }
    val byFingerprint = {
        val wasOpen = locks.isOpen
        activity?.let { act ->
            com.daffyderp.rhylotic.feature.notes.BiometricLock.unlock(act, locks) { err ->
                if (err == null) { if (!wasOpen) locks.close(); locks.appLocked.value = false } else error = err
            }
        }
        Unit
    }
    // Offer the fingerprint straight away when it's on.
    androidx.compose.runtime.LaunchedEffect(Unit) { if (fingerprint) byFingerprint() }
    com.daffyderp.rhylotic.feature.notes.AppLockGate(
        error = error, fingerprint = fingerprint,
        onUnlock = { pw -> if (locks.checkPassword(pw)) { error = null; locks.appLocked.value = false } else error = "That isn't the lock password."; pw.fill(' ') },
        onFingerprint = byFingerprint,
        onForgot = { forgot = true },
    )
    if (forgot) com.daffyderp.rhylotic.feature.notes.ResetWithRecoveryKeyDialog(
        onReset = { key, pw ->
            val wasOpen = locks.isOpen
            if (locks.resetWithRecoveryKey(key, pw)) { if (!wasOpen) locks.close(); locks.appLocked.value = false; null } else "That recovery key doesn't fit this lock."
        },
        onDismiss = { forgot = false },
    )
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
    // The import belongs to the first run, not to the welcome page: bringing notes across ends the
    // welcome, and its report (what came, what couldn't, Unlock with PIN) must outlive the page.
    var welcomed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (settings != null && noteCount == 0 && !settings.onboarded) welcomed = true
    val import = if (welcomed) rememberLibraries2Import(app.data.libraries2) { report ->
        if (report.added > 0 || report.updated > 0) app.data.settings.setOnboarded(true)
    } else ({})
    when {
        settings == null || noteCount < 0 -> Unit // still loading: draw nothing rather than the wrong screen
        settings.onboarded -> content()
        noteCount > 0 -> {
            androidx.compose.runtime.LaunchedEffect(Unit) { app.data.settings.setOnboarded(true) }
            content()
        }
        else -> {
            val finish: () -> Unit = { scope.launch { app.data.settings.setOnboarded(true) } }
            WelcomeContent(onImport = import, onStartFresh = finish)
        }
    }
}

/** The places in the dock are tabs: each keeps its state, and Notes is always the root. */
private fun androidx.navigation.NavController.goPlace(place: Place) {
    // Saving state on the way back to Notes too, so Tasks → Notes → Tasks finds Tasks as it was left.
    if (place == Place.Notes) { popBackStack(Routes.NOTES, inclusive = false, saveState = true); return }
    navigate(when (place) { Place.Tasks -> Routes.TASKS; Place.Web -> Routes.web(); else -> Routes.SETTINGS }) {
        popUpTo(Routes.NOTES) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * A place screen with the dock under it; the screen's own bottom inset is the dock's. Every place
 * offers New note in the dock's centre, so the places never shift sideways between tabs.
 */
@androidx.compose.runtime.Composable
private fun PlaceFrame(place: Place, nav: androidx.navigation.NavController, onTemplate: () -> Unit, content: @androidx.compose.runtime.Composable () -> Unit) {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as RhyloticApplication
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val primary = rememberNewNotePrimary(
        nav,
        onNew = {
            scope.launch {
                val id = app.data.notes.createNote()
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { nav.navigate(Routes.editor(id, isNew = true)) }
            }
        },
        onTemplate = onTemplate,
    )
    com.daffyderp.rhylotic.feature.notes.PlaceLayout(place, onPlace = { nav.goPlace(it) }, primary = primary, content = content)
}

/**
 * The dock's New note ([com.daffyderp.rhylotic.feature.notes.newNoteDockPrimary]), the same on every
 * place and screen size, wired to this app's navigation. Remembered per NavController; the latest
 * [onNew] and [onTemplate] are always the ones called.
 */
@androidx.compose.runtime.Composable
private fun rememberNewNotePrimary(nav: androidx.navigation.NavController, onNew: () -> Unit, onTemplate: () -> Unit): com.daffyderp.rhylotic.feature.notes.DockPrimary {
    val latestNew = androidx.compose.runtime.rememberUpdatedState(onNew)
    val latestTemplate = androidx.compose.runtime.rememberUpdatedState(onTemplate)
    return androidx.compose.runtime.remember(nav) {
        com.daffyderp.rhylotic.feature.notes.newNoteDockPrimary(
            onNew = { latestNew.value() },
            onVoice = { nav.navigate(Routes.capture("VOICE")) },
            onPhoto = { nav.navigate(Routes.capture("PHOTO")) },
            onTemplate = { latestTemplate.value() },
            onCapture = { nav.navigate(Routes.capture("TYPE")) },
        )
    }
}

private object Routes {
    const val NOTES = "notes"
    const val EDITOR = "note/{id}?new={new}&cursor={cursor}&find={find}"
    const val SETTINGS = "settings"
    const val TRASH = "trash"
    const val TASKS = "tasks"
    const val ACTIVITY = "activity"
    const val STATISTICS = "statistics"
    const val CUSTOMISE = "customise"
    const val HELP = "help?guide={guide}"
    fun help(guide: String? = null) = if (guide == null) "help" else "help?guide=$guide"
    const val ATTACHMENTS = "attachments?note={note}"
    fun attachments(note: String? = null) = if (note == null) "attachments" else "attachments?note=" + android.net.Uri.encode(note)
    const val CAPTURE = "capture?start={start}"
    fun capture(start: String) = "capture?start=$start"
    const val COLLECTION = "collection/{folder}"
    fun collection(folder: String) = "collection/$folder"
    const val SPLIT = "split/{a}/{b}"
    fun split(a: String, b: String) = "split/$a/$b"
    const val MANUSCRIPT = "manuscript/{folder}"
    fun manuscript(folder: String) = "manuscript/$folder"
    const val PLACE = "place/{kind}?id={id}"
    fun place(kind: com.daffyderp.rhylotic.feature.notes.PlaceKind, id: String? = null) = "place/${kind.key}" + (id?.let { "?id=" + android.net.Uri.encode(it) } ?: "")
    const val SMART_EDIT = "smart-folder?id={id}"
    fun smartEdit(id: String? = null) = "smart-folder" + (id?.let { "?id=" + android.net.Uri.encode(it) } ?: "")
    const val WEB = "web?focus={focus}"
    fun web(focus: String? = null) = if (focus == null) "web" else "web?focus=$focus"
    fun editor(id: String, isNew: Boolean = false, cursor: Int? = null, find: String? = null) = "note/$id?new=$isNew" + (cursor?.let { "&cursor=$it" } ?: "") +
        (find?.let { "&find=" + android.net.Uri.encode(it) } ?: "")
}

/** 220 ms with a short slide: gentle motion that never makes the user wait. */
private const val NAV_MS = 220

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
private fun RhyloticNavHost() {
    val nav = rememberNavController()
    // The recent log names each screen as it opens, by its route pattern ("note/{id}…"): never a note's id or words.
    DisposableEffect(nav) {
        val listener = androidx.navigation.NavController.OnDestinationChangedListener { _, destination, _ ->
            com.daffyderp.rhylotic.core.model.RhyLog.i("Nav", destination.route?.substringBefore('?') ?: "unknown")
        }
        nav.addOnDestinationChangedListener(listener)
        onDispose { nav.removeOnDestinationChangedListener(listener) }
    }
    // A tapped task reminder opens the Tasks screen.
    val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    androidx.compose.runtime.LaunchedEffect(activity?.intent) {
        val intent = activity?.intent ?: return@LaunchedEffect
        val key = com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler.EXTRA_OPEN
        when (intent.getStringExtra(key)) {
            com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler.OPEN_TASKS -> nav.navigate(Routes.TASKS)
            // A note's reminder opens that note.
            com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler.OPEN_NOTE ->
                intent.getStringExtra(com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler.EXTRA_NOTE)?.let { nav.navigate(Routes.editor(it)) }
            CaptureWidget.OPEN_CAPTURE -> nav.navigate(Routes.capture("TYPE"))
            CaptureWidget.OPEN_CAPTURE_VOICE -> nav.navigate(Routes.capture("VOICE"))
            CaptureWidget.OPEN_CAPTURE_PHOTO -> nav.navigate(Routes.capture("PHOTO"))
        }
        intent.removeExtra(key)
        intent.removeExtra(com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler.EXTRA_NOTE)
        // Benchmark builds only: open a screen directly for measuring.
        if (BuildConfig.BENCHMARK) when (intent.getStringExtra("benchRoute")) {
            "web" -> nav.navigate(Routes.web())
        }
        // A note tapped in the Notes widget.
        intent.getStringExtra(NotesWidget.EXTRA_OPEN_NOTE)?.let { id ->
            intent.removeExtra(NotesWidget.EXTRA_OPEN_NOTE)
            if (BuildConfig.BENCHMARK) android.util.Log.i("RhyBench", "opening note $id")
            nav.navigate(Routes.editor(id))
        }
        sharedContent(intent)?.let { shared ->
            com.daffyderp.rhylotic.feature.notes.ShareInbox.pending = shared
            intent.action = null // handled: rotation or return doesn't share it twice
            nav.navigate(Routes.capture("TYPE"))
        }
    }
    // Shared elements (a note card growing into its page) and predictive back (the screen shrinks
    // and rounds as the back gesture is drawn) both ride on these transitions. DESIGN.md §7.
    androidx.compose.animation.SharedTransitionLayout {
    androidx.compose.runtime.CompositionLocalProvider(com.daffyderp.rhylotic.core.designsystem.LocalSharedTransitionScope provides this) {
    // From template on another place opens the picker on Notes.
    var templateRequest by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val openTemplates: () -> Unit = { templateRequest++; nav.goPlace(Place.Notes) }
    // Ctrl+Shift+F in a note opens search in the list (beside it on wide screens, back to it on phones).
    var searchRequest by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var searchPreset by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    // Ctrl+P anywhere: the quick switcher, drawn over the page in this window.
    var switcherOpen by androidx.compose.runtime.remember { mutableStateOf(false) }
    var switcherNotes by androidx.compose.runtime.remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    val switcherApp = androidx.compose.ui.platform.LocalContext.current.applicationContext as RhyloticApplication
    val savedSearches by switcherApp.data.settings.savedSearches.collectAsState(initial = emptyList())
    val smartFolders by switcherApp.data.smartFolders.folders.collectAsState()
    androidx.compose.runtime.LaunchedEffect(switcherOpen) { if (switcherOpen) switcherNotes = switcherApp.data.notes.titlesByRecent() }
    /** A note to open beside the list on wide screens (the Notes destination opens it). */
    var openRequest by androidx.compose.runtime.remember { mutableStateOf<String?>(null) }
    val wideNow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 840
    fun openFromSwitcher(id: String) {
        if (wideNow) { nav.goPlace(Place.Notes); openRequest = id } else nav.navigate(Routes.editor(id))
    }
    val switcherScope = androidx.compose.runtime.rememberCoroutineScope()
    // More → Open beside…: the note to open another beside (split view), while its note is picked.
    var besideFor by androidx.compose.runtime.remember { mutableStateOf<String?>(null) }
    var besideNotes by androidx.compose.runtime.remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    androidx.compose.runtime.LaunchedEffect(besideFor) { besideFor?.let { from -> besideNotes = switcherApp.data.notes.titlesByRecent().filter { it.first != from } } }
    fun openBeside(from: String, other: String) {
        besideFor = null
        nav.navigate(Routes.split(from, other)) { launchSingleTop = true }
    }
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    NavHost(
        navController = nav,
        startDestination = Routes.NOTES,
        enterTransition = { fadeIn(tween(NAV_MS)) + slideInHorizontally(androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 380f)) { it / 14 } },
        exitTransition = { fadeOut(tween(NAV_MS)) + androidx.compose.animation.scaleOut(androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 380f), targetScale = 0.97f) },
        popEnterTransition = { fadeIn(tween(NAV_MS)) + androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 380f), initialScale = 0.97f) },
        popExitTransition = { fadeOut(tween(NAV_MS)) + androidx.compose.animation.scaleOut(androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 380f), targetScale = 0.92f) },
    ) {
        rhyComposable(Routes.NOTES) {
            // On wide screens the note opens beside the list instead of over it.
            val wide = twoPane()
            var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
            var openNew by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
            var openCursor by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<Int?>(null) }
            var openFind by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
            fun show(id: String, isNew: Boolean = false, cursor: Int? = null, find: String? = null) {
                if (wide) { open = id; openNew = isNew; openCursor = cursor; openFind = find }
                else nav.navigate(Routes.editor(id, isNew = isNew, cursor = cursor, find = find))
            }
            androidx.compose.runtime.LaunchedEffect(openRequest) { openRequest?.let { show(it); openRequest = null } }
            androidx.activity.compose.BackHandler(enabled = wide && open != null) { open = null }
            val panes: PaneStores = androidx.lifecycle.viewmodel.compose.viewModel()
            // After a pane closes or switches note (and that editor has saved on leaving), let its state go.
            androidx.compose.runtime.LaunchedEffect(open, wide) { panes.release(keep = if (wide) open else null) }
            // Narrowing (rotating, folding) with a note open carries it over to the full-screen editor.
            androidx.compose.runtime.LaunchedEffect(wide) {
                val id = open
                if (!wide && id != null) { open = null; nav.navigate(Routes.editor(id, find = openFind)) }
            }
            val list: @Composable (onSelectingChanged: (Boolean) -> Unit) -> Unit = { onSelectingChanged ->
                NotesListScreen(
                    onOpenNote = { show(it) },
                    onCreateNote = { show(it, isNew = true) },
                    onOpenSettings = { nav.goPlace(Place.Settings) },
                    onOpenTrash = { nav.navigate(Routes.TRASH) },
                    onOpenWeb = { nav.goPlace(Place.Web) },
                    onOpenNewNoteAt = { id, cursor -> show(id, isNew = true, cursor = cursor) },
                    onOpenCollection = { nav.navigate(Routes.collection(it)) },
                    onOpenManuscript = { nav.navigate(Routes.manuscript(it)) },
                    onOpenTasks = { nav.goPlace(Place.Tasks) },
                    onQuickCapture = { nav.navigate(Routes.capture("TYPE")) },
                    onVoiceNote = { nav.navigate(Routes.capture("VOICE")) },
                    onPhotoNote = { nav.navigate(Routes.capture("PHOTO")) },
                    onOpenSearchResult = { id, word -> show(id, find = word) },
                    searchRequest = searchRequest,
                    searchPreset = searchPreset,
                    onQuickSwitch = { switcherOpen = true },
                    showDock = !wide,
                    onSelectingChanged = onSelectingChanged,
                    templateRequest = templateRequest,
                    onOpenStatistics = { nav.navigate(Routes.STATISTICS) },
                    onOpenPlace = { kind, id -> nav.navigate(Routes.place(kind, id)) },
                    onNewSmartFolder = { nav.navigate(Routes.smartEdit()) },
                    home = { actions ->
                        com.daffyderp.rhylotic.feature.notes.HomeDashboard(
                            actions, onOpenPlace = { kind, id -> nav.navigate(Routes.place(kind, id)) }, onNewSmartFolder = { nav.navigate(Routes.smartEdit()) },
                        )
                    },
                    banner = { n ->
                        val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as RhyloticApplication
                        // After a crash its notice stands in for the backup nudge: one notice at a time.
                        androidx.compose.foundation.layout.Column {
                            val crashShown = com.daffyderp.rhylotic.crash.CrashNotice(app.crashReports)
                            if (!crashShown) com.daffyderp.rhylotic.feature.backup.BackupNudge(app.backupManager, n, onOpenSettings = { nav.goPlace(Place.Settings) })
                        }
                    },
                )
            }
            val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as RhyloticApplication
            val newScope = androidx.compose.runtime.rememberCoroutineScope()
            // On wide screens the dock runs under both panes, like every other place's.
            val widePrimary = rememberNewNotePrimary(
                nav,
                onNew = { newScope.launch { val id = app.data.notes.createNote(); kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { show(id, isNew = true) } } },
                onTemplate = { templateRequest++ },
            )
            if (!wide) list {}
            else NotesWideLayout(onPlace = { nav.goPlace(it) }, primary = widePrimary, list = list, detail = open?.let { id ->
                {
                    // Keyed by note, so each note gets its own editor state.
                    androidx.compose.runtime.key(id) {
                      androidx.compose.runtime.CompositionLocalProvider(androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner provides panes.owner(id)) {
                        EditorScreen(
                            noteId = id, isNew = openNew, startCursor = openCursor, find = openFind,
                            onBack = { open = null },
                            onOpenNote = { show(it) },
                            onSearchAll = { searchPreset = null; searchRequest++ },
                            onSearchFor = { q -> searchPreset = q; searchRequest++ },
                            onOpenNoteAt = { nid, f -> show(nid, find = f) },
                            onQuickSwitch = { switcherOpen = true },
                            onShowInWeb = { nav.navigate(Routes.web(id)) },
                            onOpenAttachments = { nav.navigate(Routes.attachments(id)) },
                            onCreateNote = { show(it, isNew = true) },
                            onOpenBeside = { besideFor = id },
                        )
                      }
                    }
                }
            })
        }
        rhyComposable(Routes.TRASH) { TrashScreen(onBack = { nav.popBackStack() }, onOpenNote = { nav.navigate(Routes.editor(it)) }) }
        rhyComposable(Routes.CAPTURE, arguments = listOf(navArgument("start") { type = NavType.StringType; defaultValue = "TYPE" })) { entry ->
            com.daffyderp.rhylotic.feature.notes.CaptureScreen(
                start = runCatching { com.daffyderp.rhylotic.feature.notes.CaptureStart.valueOf(entry.arguments?.getString("start") ?: "TYPE") }.getOrDefault(com.daffyderp.rhylotic.feature.notes.CaptureStart.TYPE),
                onDone = { id ->
                    nav.popBackStack()
                    if (id != null) nav.navigate(Routes.editor(id))
                },
                onCancel = { nav.popBackStack() },
            )
        }
        rhyComposable(Routes.ATTACHMENTS, arguments = listOf(navArgument("note") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
            com.daffyderp.rhylotic.feature.notes.AttachmentsScreen(
                onBack = { nav.popBackStack() }, onOpenNote = { nav.navigate(Routes.editor(it)) }, noteId = entry.arguments?.getString("note"),
            )
        }
        rhyComposable(Routes.HELP, arguments = listOf(navArgument("guide") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
            val helpScope = androidx.compose.runtime.rememberCoroutineScope { kotlinx.coroutines.Dispatchers.Main.immediate }
            com.daffyderp.rhylotic.feature.notes.HelpScreen(
                onBack = { nav.popBackStack() },
                guide = entry.arguments?.getString("guide"),
                onTry = { t ->
                    // Each guide's Try it goes where the feature is, as a person would get there.
                    when (t) {
                        com.daffyderp.rhylotic.feature.notes.HelpTry.NEW_NOTE -> helpScope.launch { val id = switcherApp.data.notes.createNote(); nav.navigate(Routes.editor(id, isNew = true)) }
                        com.daffyderp.rhylotic.feature.notes.HelpTry.SEARCH -> { searchPreset = null; nav.goPlace(Place.Notes); searchRequest++ }
                        com.daffyderp.rhylotic.feature.notes.HelpTry.QUICK_SWITCHER -> switcherOpen = true
                        com.daffyderp.rhylotic.feature.notes.HelpTry.TODAY -> helpScope.launch { val id = switcherApp.data.notes.dailyNote(java.time.LocalDate.now()); nav.navigate(Routes.editor(id)) }
                        com.daffyderp.rhylotic.feature.notes.HelpTry.TEMPLATES -> openTemplates()
                        com.daffyderp.rhylotic.feature.notes.HelpTry.TASKS -> nav.goPlace(Place.Tasks)
                        com.daffyderp.rhylotic.feature.notes.HelpTry.WEB -> nav.goPlace(Place.Web)
                        com.daffyderp.rhylotic.feature.notes.HelpTry.CAPTURE -> nav.navigate(Routes.capture("TYPE"))
                        com.daffyderp.rhylotic.feature.notes.HelpTry.VOICE -> nav.navigate(Routes.capture("VOICE"))
                        com.daffyderp.rhylotic.feature.notes.HelpTry.TRASH -> nav.navigate(Routes.TRASH)
                        com.daffyderp.rhylotic.feature.notes.HelpTry.STATISTICS -> nav.navigate(Routes.STATISTICS)
                        com.daffyderp.rhylotic.feature.notes.HelpTry.ATTACHMENTS -> nav.navigate(Routes.attachments())
                        com.daffyderp.rhylotic.feature.notes.HelpTry.ACTIVITY -> nav.navigate(Routes.ACTIVITY)
                        com.daffyderp.rhylotic.feature.notes.HelpTry.SETTINGS -> nav.goPlace(Place.Settings)
                        com.daffyderp.rhylotic.feature.notes.HelpTry.CUSTOMISE -> nav.navigate(Routes.CUSTOMISE)
                    }
                },
            )
        }
        rhyComposable(Routes.CUSTOMISE) { com.daffyderp.rhylotic.feature.notes.CustomiseScreen(onBack = { nav.popBackStack() }) }
        rhyComposable(Routes.PLACE, arguments = listOf(navArgument("kind") { type = NavType.StringType }, navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
            com.daffyderp.rhylotic.feature.notes.PlaceListScreen(
                kind = com.daffyderp.rhylotic.feature.notes.PlaceKind.of(entry.arguments?.getString("kind")), smartId = entry.arguments?.getString("id"),
                onBack = { nav.popBackStack() }, onOpenNote = { nav.navigate(Routes.editor(it)) }, onEditSmart = { nav.navigate(Routes.smartEdit(it)) },
            )
        }
        rhyComposable(Routes.SMART_EDIT, arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
            val editing = entry.arguments?.getString("id")
            com.daffyderp.rhylotic.feature.notes.SmartFolderEditorScreen(
                id = editing, onBack = { nav.popBackStack() },
                // A new one opens as its place; an edited one goes back to it.
                onSaved = { id -> nav.popBackStack(); if (editing == null) nav.navigate(Routes.place(com.daffyderp.rhylotic.feature.notes.PlaceKind.SMART, id)) },
            )
        }
        rhyComposable(Routes.STATISTICS) { com.daffyderp.rhylotic.feature.notes.StatisticsScreen(onBack = { nav.popBackStack() }) }
        rhyComposable(Routes.ACTIVITY) {
            com.daffyderp.rhylotic.feature.notes.ActivityScreen(onBack = { nav.popBackStack() }, onOpenNote = { nav.navigate(Routes.editor(it)) })
        }
        rhyComposable(Routes.TASKS) {
            PlaceFrame(Place.Tasks, nav, openTemplates) {
                com.daffyderp.rhylotic.feature.notes.TasksScreen(onBack = null, onOpenNote = { nav.navigate(Routes.editor(it)) })
            }
        }
        rhyComposable(Routes.COLLECTION, arguments = listOf(navArgument("folder") { type = NavType.StringType })) { entry ->
            com.daffyderp.rhylotic.feature.notes.CollectionScreen(
                folderId = entry.arguments?.getString("folder").orEmpty(),
                onBack = { nav.popBackStack() },
                onOpenNote = { nav.navigate(Routes.editor(it)) },
                onOpenNewNote = { nav.navigate(Routes.editor(it, isNew = true)) },
            )
        }
        rhyComposable(Routes.MANUSCRIPT, arguments = listOf(navArgument("folder") { type = NavType.StringType })) { entry ->
            com.daffyderp.rhylotic.feature.notes.ManuscriptScreen(
                folderId = entry.arguments?.getString("folder").orEmpty(),
                onBack = { nav.popBackStack() },
                onOpenNote = { nav.navigate(Routes.editor(it)) },
                onOpenNewNote = { nav.navigate(Routes.editor(it, isNew = true)) },
            )
        }
        rhyComposable(Routes.WEB, arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
            val focus = entry.arguments?.getString("focus")
            // From a note ("Show in Web") it is a detour with a back arrow; as a place it gets the dock.
            if (focus != null) WebScreen(focusId = focus, onOpenNote = { nav.navigate(Routes.editor(it)) }, onBack = { nav.popBackStack() })
            else PlaceFrame(Place.Web, nav, openTemplates) {
                WebScreen(focusId = null, onOpenNote = { nav.navigate(Routes.editor(it)) }, onBack = null, onNotes = { nav.goPlace(Place.Notes) })
            }
        }
        rhyComposable(Routes.EDITOR, arguments = listOf(
                navArgument("id") { type = NavType.StringType },
                navArgument("new") { type = NavType.BoolType; defaultValue = false },
                navArgument("cursor") { type = NavType.IntType; defaultValue = -1 },
                navArgument("find") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            EditorScreen(
                noteId = id,
                isNew = entry.arguments?.getBoolean("new") ?: false,
                startCursor = entry.arguments?.getInt("cursor")?.takeIf { it >= 0 },
                find = entry.arguments?.getString("find"),
                onBack = { nav.popBackStack() },
                onSearchAll = { searchPreset = null; searchRequest++; nav.popBackStack(Routes.NOTES, inclusive = false) },
                onSearchFor = { q -> searchPreset = q; searchRequest++; nav.popBackStack(Routes.NOTES, inclusive = false) },
                onOpenNoteAt = { nid, f -> nav.navigate(Routes.editor(nid, find = f)) },
                onQuickSwitch = { switcherOpen = true },
                onOpenNote = { nav.navigate(Routes.editor(it)) },
                onShowInWeb = { nav.navigate(Routes.web(id)) },
                onOpenAttachments = { nav.navigate(Routes.attachments(id)) },
                onCreateNote = { nav.navigate(Routes.editor(it, isNew = true)) },
                onOpenBeside = { besideFor = id },
            )
        }
        rhyComposable(Routes.SPLIT, arguments = listOf(navArgument("a") { type = NavType.StringType }, navArgument("b") { type = NavType.StringType })) { entry ->
            com.daffyderp.rhylotic.feature.notes.SplitNotesScreen(
                first = entry.arguments?.getString("a").orEmpty(),
                second = entry.arguments?.getString("b").orEmpty(),
                // Closing a half leaves the other note open on its own, where the split was.
                onClose = { stays ->
                    nav.popBackStack()
                    // Back where the split was opened from; unless that is already this note, it opens.
                    val top = nav.currentBackStackEntry
                    val showing = top?.destination?.route == Routes.EDITOR && top.arguments?.getString("id") == stays
                    if (!showing) nav.navigate(Routes.editor(stays))
                },
                onShowInWeb = { nav.navigate(Routes.web(it)) },
                onOpenAttachments = { nav.navigate(Routes.attachments(it)) },
                onQuickSwitch = { switcherOpen = true },
            )
        }
        rhyComposable(Routes.SETTINGS) {
            val context = androidx.compose.ui.platform.LocalContext.current
            val updater = remember {
                Updater(context.applicationContext, BuildConfig.UPDATE_REPO, BuildConfig.VERSION_CODE)
            }
            PlaceFrame(Place.Settings, nav, openTemplates) {
                SettingsScreen(
                    versionName = BuildConfig.VERSION_NAME,
                    onBack = null,
                    leadingSections = {
                        com.daffyderp.rhylotic.feature.notes.HelpAndCustomiseSection(onHelp = { nav.navigate(Routes.help()) }, onCustomise = { nav.navigate(Routes.CUSTOMISE) })
                    },
                    appearanceExtra = { AppIconSection() },
                    extraSections = {
                        BackupSection((context.applicationContext as RhyloticApplication).backupManager)
                        ImportSection((context.applicationContext as RhyloticApplication).data.libraries2)
                        com.daffyderp.rhylotic.feature.backup.MarkdownImportSection((context.applicationContext as RhyloticApplication).data.markdownImport)
                        UpdateSection(updater)
                        com.daffyderp.rhylotic.feature.notes.LockedNotesSection()
                        com.daffyderp.rhylotic.feature.notes.StorageSection(onOpenAttachments = { nav.navigate(Routes.attachments()) })
                        com.daffyderp.rhylotic.feature.notes.ActivityLink { nav.navigate(Routes.ACTIVITY) }
                        com.daffyderp.rhylotic.crash.AboutSection((context.applicationContext as RhyloticApplication).crashReports)
                    },
                )
            }
        }
    }
    besideFor?.let { from ->
        androidx.activity.compose.BackHandler { besideFor = null }
        com.daffyderp.rhylotic.feature.notes.QuickSwitcher(
            notes = besideNotes, commands = emptyList(),
            onOpenNote = { other -> openBeside(from, other) },
            onCreateNote = { title -> switcherScope.launch { val id = switcherApp.data.notes.createNote(title = title); kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { openBeside(from, id) } } },
            onDismiss = { besideFor = null },
            prompt = "Open beside: a note’s title", fieldLabel = "Note to open beside",
        )
    }
    if (switcherOpen) {
        val commands = listOf(
            com.daffyderp.rhylotic.feature.notes.PaletteCommand("New note", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Quill, "Ctrl N") {
                switcherScope.launch { val id = switcherApp.data.notes.createNote(); kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { openFromSwitcher(id) } }
            },
            com.daffyderp.rhylotic.feature.notes.PaletteCommand("Search every note", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Search, "Ctrl Shift F") { searchPreset = null; nav.goPlace(Place.Notes); searchRequest++ },
            com.daffyderp.rhylotic.feature.notes.PaletteCommand("Today’s note", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Calendar, "Ctrl D") {
                switcherScope.launch { val id = switcherApp.data.notes.dailyNote(java.time.LocalDate.now()); kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { openFromSwitcher(id) } }
            },
            com.daffyderp.rhylotic.feature.notes.PaletteCommand("Quick capture", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Scan) { nav.navigate(Routes.capture("TYPE")) },
            com.daffyderp.rhylotic.feature.notes.PaletteCommand("Tasks", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Tasks) { nav.goPlace(Place.Tasks) },
            com.daffyderp.rhylotic.feature.notes.PaletteCommand("Web", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Web) { nav.goPlace(Place.Web) },
            com.daffyderp.rhylotic.feature.notes.PaletteCommand("Settings", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Settings) { nav.goPlace(Place.Settings) },
            com.daffyderp.rhylotic.feature.notes.PaletteCommand("Trash", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Delete) { nav.navigate(Routes.TRASH) },
        ) + listOf(
            // The places beyond folders, reachable from anywhere (and with the home hidden).
            com.daffyderp.rhylotic.feature.notes.PaletteCommand("Favourites", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Star) { nav.navigate(Routes.place(com.daffyderp.rhylotic.feature.notes.PlaceKind.FAVOURITES)) },
            com.daffyderp.rhylotic.feature.notes.PaletteCommand("Archive", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Archive) { nav.navigate(Routes.place(com.daffyderp.rhylotic.feature.notes.PlaceKind.ARCHIVE)) },
        ) + smartFolders.map { f ->
            com.daffyderp.rhylotic.feature.notes.PaletteCommand("Smart folder: ${f.name}", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.SmartFolder) { nav.navigate(Routes.place(com.daffyderp.rhylotic.feature.notes.PlaceKind.SMART, f.id)) }
        } + listOf(
            com.daffyderp.rhylotic.feature.notes.PaletteCommand("New smart folder", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Add) { nav.navigate(Routes.smartEdit()) },
        ) + savedSearches.map { q ->
            // Each saved search is a command: "Saved search: #chapter-3 has:task" runs it in Notes.
            com.daffyderp.rhylotic.feature.notes.PaletteCommand("Saved search: $q", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Star) { searchPreset = q; nav.goPlace(Place.Notes); searchRequest++ }
        }
        androidx.activity.compose.BackHandler { switcherOpen = false }
        com.daffyderp.rhylotic.feature.notes.QuickSwitcher(
            notes = switcherNotes, commands = commands,
            onOpenNote = ::openFromSwitcher,
            onCreateNote = { title -> switcherScope.launch { val id = switcherApp.data.notes.createNote(title = title); kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { openFromSwitcher(id) } } },
            onDismiss = { switcherOpen = false },
        )
    }
    }
    }
    }
}

/** What another app shared with us, if this is a share. */
private fun sharedContent(intent: android.content.Intent): com.daffyderp.rhylotic.feature.notes.SharedContent? {
    val action = intent.action
    if (action != android.content.Intent.ACTION_SEND && action != android.content.Intent.ACTION_SEND_MULTIPLE) return null
    val text = intent.getStringExtra(android.content.Intent.EXTRA_TEXT).orEmpty()
    val subject = intent.getStringExtra(android.content.Intent.EXTRA_SUBJECT)
    @Suppress("DEPRECATION")
    val uris: List<android.net.Uri> = if (action == android.content.Intent.ACTION_SEND_MULTIPLE) intent.getParcelableArrayListExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM).orEmpty()
    else listOfNotNull(intent.getParcelableExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM))
    if (text.isBlank() && uris.isEmpty()) return null
    return com.daffyderp.rhylotic.feature.notes.SharedContent(text, subject, uris)
}


/** A destination that hands its animation scope to shared elements inside it. */
private fun androidx.navigation.NavGraphBuilder.rhyComposable(
    route: String,
    arguments: List<androidx.navigation.NamedNavArgument> = emptyList(),
    content: @Composable androidx.compose.animation.AnimatedContentScope.(androidx.navigation.NavBackStackEntry) -> Unit,
) = composable(route, arguments) { entry ->
    androidx.compose.runtime.CompositionLocalProvider(com.daffyderp.rhylotic.core.designsystem.LocalNavAnimatedScope provides this) { content(entry) }
}
