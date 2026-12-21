package com.daffyderp.rhylotic.feature.notes

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.contentDescription
import com.daffyderp.rhylotic.core.data.DataContainer
import com.daffyderp.rhylotic.core.data.SmartFolder
import kotlinx.coroutines.launch
import com.daffyderp.rhylotic.core.designsystem.LookMark
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyDropdownMenu
import com.daffyderp.rhylotic.core.designsystem.RhyMenuItem
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.model.DailyNotes
import com.daffyderp.rhylotic.core.model.Folder
import com.daffyderp.rhylotic.core.model.Markdown
import com.daffyderp.rhylotic.core.model.NoteSummary
import com.daffyderp.rhylotic.core.model.TaskBucket
import com.daffyderp.rhylotic.core.model.TaskItem
import com.daffyderp.rhylotic.feature.notes.editor.WritingStats
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** The home's sections, in the order they start in (the person can move them). */
enum class HomeSection(val key: String, val label: String) {
    TODAY("today", "Today"), PINNED("pinned", "Pinned"), RECENT("recent", "Recently edited"), PLACES("places", "Places");

    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } }
}

/** Today's daily note on the home: its id (null when there isn't one yet) and its first words. */
data class HomeDaily(val id: String?, val preview: String, val locked: Boolean = false)

/** Everything the home shows, read from the database (or made up for screenshots). */
data class HomeData(
    val today: LocalDate,
    val daily: HomeDaily,
    /** Open tasks due today or overdue, the most pressing first. */
    val tasksDue: List<TaskItem>,
    val wordsToday: Int,
    val streak: Int,
    val thisWeek: Int,
    /** Pinned notes from folders (unfiled pinned notes lead the list just below, so they aren't shown twice). */
    val pinned: List<NoteSummary>,
    val recent: List<NoteSummary>,
    val favourites: Int,
    val archived: Int,
    val smart: List<SmartFolder>,
    val folders: List<Folder> = emptyList(),
    /** Pinned notes not in a folder: they lead the list under the home. */
    val pinnedUnfiled: Int = 0,
)

/** What the home can ask for. */
data class HomeActions(
    val onToday: () -> Unit = {},
    val onOpenNote: (String) -> Unit = {},
    val onOpenTasks: () -> Unit = {},
    val onStatistics: () -> Unit = {},
    val onOpenPlace: (PlaceKind, String?) -> Unit = { _, _ -> },
    val onNewSmartFolder: () -> Unit = {},
    val onFavorite: (NoteSummary, Boolean) -> Unit = { _, _ -> },
    val onArchive: (NoteSummary) -> Unit = {},
    val onPin: (NoteSummary) -> Unit = {},
    val onMove: (NoteSummary, String?) -> Unit = { _, _ -> },
    val onTrash: (NoteSummary) -> Unit = {},
    /** Ticks a task due today off, with Undo. */
    val onTick: (TaskItem) -> Unit = {},
)

/**
 * Which sections are folded, their order, and whether the home shows at all, kept on this phone.
 * One per app ([of]), so Notes → More → Hide the home and the home itself agree.
 */
class HomeLayout private constructor(context: Context) {
    private val store = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    var order by mutableStateOf(read(store.getString(ORDER, null)))
        private set
    // Recently edited and Places start folded, so the notes themselves are on the first screen;
    // once the person folds or opens any section, their choice is what's kept.
    var collapsed by mutableStateOf(store.getStringSet(COLLAPSED, null)?.mapNotNull(HomeSection::of)?.toSet() ?: DEFAULT_COLLAPSED)
        private set
    var hidden by mutableStateOf(store.getBoolean(HIDDEN, false))
        private set

    fun toggle(s: HomeSection) {
        collapsed = if (s in collapsed) collapsed - s else collapsed + s
        store.edit().putStringSet(COLLAPSED, collapsed.map { it.key }.toSet()).apply()
    }

    fun hide(on: Boolean) { hidden = on; store.edit().putBoolean(HIDDEN, on).apply() }

    /** Moves [s] one place up ([by] -1) or down (+1). */
    fun move(s: HomeSection, by: Int) {
        val i = order.indexOf(s); val j = i + by
        if (i < 0 || j !in order.indices) return
        order = order.toMutableList().also { it[i] = it[j]; it[j] = s }
        store.edit().putString(ORDER, order.joinToString(",") { it.key }).apply()
    }

    companion object {
        const val PREFS = "home"
        private const val ORDER = "order"
        private const val COLLAPSED = "collapsed"
        const val HIDDEN = "hidden"
        /** Folded until the person opens them: the home stays short enough for the notes to show. */
        val DEFAULT_COLLAPSED = setOf(HomeSection.RECENT, HomeSection.PLACES)
        private var shared: Pair<Context, HomeLayout>? = null

        /** The app's one layout (made again for a new Application, as in tests). */
        fun of(context: Context): HomeLayout {
            val app = context.applicationContext
            shared?.let { (c, l) -> if (c === app) return l }
            return HomeLayout(app).also { shared = app to it }
        }

        /** A saved order, with any section it doesn't name (one added later) at the end. */
        fun read(saved: String?): List<HomeSection> {
            val named = saved?.split(',')?.mapNotNull(HomeSection::of)?.distinct().orEmpty()
            return named + HomeSection.entries.filter { it !in named }
        }
    }
}

/**
 * The home at the library's top, with the real database: today's daily note, the writing so far
 * today, tasks due, pinned and recent notes, and the places (Favourites, Archive, smart folders).
 */
@Composable
fun HomeDashboard(list: NotesListActions, onOpenPlace: (PlaceKind, String?) -> Unit, onNewSmartFolder: () -> Unit) {
    val data = dataContainer()
    val context = LocalContext.current.applicationContext
    val layout = remember(context) { HomeLayout.of(context) }
    val scope = androidx.compose.runtime.rememberCoroutineScope { kotlinx.coroutines.Dispatchers.Main.immediate }
    if (layout.hidden) return
    val today = remember { LocalDate.now() }
    val dailyDays by data.notes.dailyNotes.collectAsState(initial = emptyMap())
    val dailyId = dailyDays[today]
    val dailyNote by remember(dailyId) { dailyId?.let { data.notes.note(it) } ?: kotlinx.coroutines.flow.flowOf(null) }.collectAsState(initial = null)
    val tasks by remember { data.tasks.tasks.map { all -> dueToday(all, today) } }.collectAsState(initial = emptyList())
    // Enough rows that the folders' pinned notes still fill the section when some pinned notes are unfiled.
    val allPinned by remember { data.notes.pinnedRows(PINNED_MAX * 4) }.collectAsState(initial = emptyList())
    val recent by remember { data.notes.recentRows(RECENT_MAX + PINNED_MAX) }.collectAsState(initial = emptyList())
    val favourites by data.notes.favoriteCount.collectAsState(initial = 0)
    val archived by data.notes.archivedCount.collectAsState(initial = 0)
    val smart by data.smartFolders.folders.collectAsState()
    val folders by data.notes.folderList.collectAsState(initial = emptyList())
    // Written words are counted as typing pauses in the editor; read again each time the home shows.
    val stats = remember(recent) { WritingStats.load(context) }
    val home = HomeData(
        today = today,
        daily = HomeDaily(dailyId, dailyNote?.let { n -> if (n.locked) "" else Markdown.preview(n.body, 120).lineSequence().firstOrNull().orEmpty() }.orEmpty(), dailyNote?.locked == true),
        tasksDue = tasks,
        wordsToday = stats.wordsOn(today), streak = stats.streak(today), thisWeek = stats.thisWeek(today),
        // An unfiled pinned note leads the list right under the home: shown there only, never twice on one scroll.
        pinned = allPinned.filter { it.folderId != null }.take(PINNED_MAX),
        pinnedUnfiled = allPinned.count { it.folderId == null },
        recent = recent.filter { !it.pinned }.take(RECENT_MAX),
        favourites = favourites, archived = archived, smart = smart, folders = folders,
    )
    HomeContent(
        home, layout.order, layout.collapsed, onToggle = layout::toggle, onMove = layout::move,
        actions = HomeActions(
            onToday = list.onToday, onOpenNote = list.onOpenNote, onOpenTasks = list.onOpenTasks, onStatistics = list.onOpenStatistics,
            onOpenPlace = onOpenPlace, onNewSmartFolder = onNewSmartFolder, onFavorite = list.onFavorite, onArchive = list.onArchive,
            onPin = list.onPin, onMove = list.onMove, onTrash = list.onTrash,
            onTick = { t -> scope.launch { tickWithUndo(data, t) } },
        ),
    )
}

/**
 * Ticks [t] off through the tasks repository (a repeating task moves on to its next date, as in
 * Tasks), then offers Undo on the list: the note's text goes back as it was, if it hasn't changed since.
 */
internal suspend fun tickWithUndo(data: DataContainer, t: TaskItem) {
    val before = data.notes.getNote(t.noteId) ?: return
    if (!data.tasks.toggle(t)) return
    val after = data.notes.getNote(t.noteId)?.body ?: return
    DepthUndo.post("Ticked off “${t.text.take(60)}”", listOnly = true) {
        val now = data.notes.getNote(t.noteId) ?: return@post
        if (now.body == after) data.notes.saveEdit(now.copy(body = before.body))
    }
}

/** Open tasks due today or overdue, overdue first, then by time. */
internal fun dueToday(all: List<TaskItem>, today: LocalDate): List<TaskItem> =
    all.filter { !it.done && it.bucket(today).let { b -> b == TaskBucket.TODAY || b == TaskBucket.OVERDUE } }
        .sortedWith(compareBy<TaskItem>({ it.bucket(today) != TaskBucket.OVERDUE }, { it.due?.date }, { it.due?.time }))

private const val PINNED_MAX = 4
private const val RECENT_MAX = 3
private const val TASKS_SHOWN = 4

@Composable
fun HomeContent(
    home: HomeData,
    order: List<HomeSection> = HomeSection.entries,
    collapsed: Set<HomeSection> = emptySet(),
    onToggle: (HomeSection) -> Unit = {},
    onMove: (HomeSection, Int) -> Unit = { _, _ -> },
    actions: HomeActions = HomeActions(),
) {
    val s = Rhy.spacing
    Column(Modifier.fillMaxWidth().padding(bottom = s.sm).testTag("home")) {
        // Folded sections side by side share one shelf row ("RECENTLY EDITED ⌄   PLACES ⌄"), so a
        // folded section costs no more than a word: the notes stay near the top.
        var i = 0
        while (i < order.size) {
            if (order[i] in collapsed) {
                val run = order.drop(i).takeWhile { it in collapsed }
                val start = i
                FoldedShelf(run, firstIndex = start, last = order.lastIndex, onToggle = onToggle, onMove = onMove)
                i += run.size
                continue
            }
            val section = order[i]
            val index = i
            i++
            val open = true
            SectionHeader(
                section, open, hint = when (section) {
                    HomeSection.TODAY -> DailyNotes.heading(home.today)
                    HomeSection.PINNED -> home.pinned.size.takeIf { it > 0 }?.toString()
                    HomeSection.RECENT -> null
                    HomeSection.PLACES -> null
                },
                first = index == 0, last = index == order.lastIndex, onToggle = { onToggle(section) }, onMove = { onMove(section, it) },
            )
            AnimatedVisibility(open) {
                Column {
                    when (section) {
                        HomeSection.TODAY -> TodaySection(home, actions)
                        HomeSection.PINNED -> if (home.pinned.isEmpty()) Tip(
                            if (home.pinnedUnfiled > 0) "Your pinned notes that aren't in a folder lead the list below; pinned notes from folders gather here."
                            else "A pin keeps a note at the top of its folder and here. Hold a note in the list to choose it, then tap Pin; a star (Add to favourites) gathers it in Favourites instead.",
                        ) else home.pinned.forEach { n -> HomeCard(n, home, actions) }
                        HomeSection.RECENT -> if (home.recent.isEmpty()) Tip("Notes you edit show here, from every folder, newest first.")
                            else home.recent.forEach { n -> HomeCard(n, home, actions) }
                        HomeSection.PLACES -> PlacesSection(home, actions)
                    }
                }
            }
        }
    }
}

/**
 * Folded sections next to each other: each its name in small capitals and a chevron, a 48 dp
 * target, side by side (wrapping at large text). Tapping one opens it; holding offers Move up and
 * Move down, as an open section's head does.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun FoldedShelf(sections: List<HomeSection>, firstIndex: Int, last: Int, onToggle: (HomeSection) -> Unit, onMove: (HomeSection, Int) -> Unit) {
    val s = Rhy.spacing
    val p = Rhy.palette
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = s.gutter - 10.dp), horizontalArrangement = Arrangement.spacedBy(s.sm)) {
        sections.forEachIndexed { k, section ->
            val at = firstIndex + k
            var menu by remember { mutableStateOf(false) }
            Box {
                Row(
                    Modifier.heightIn(min = 48.dp).clip(RhyShapes.control)
                        .combinedClickable(onClick = { onToggle(section) }, onClickLabel = "Open", onLongClick = { menu = true }, onLongClickLabel = "Move section")
                        .semantics {
                            heading()
                            stateDescription = "Folded"
                            customActions = listOfNotNull(
                                if (at > 0) CustomAccessibilityAction("Move up") { onMove(section, -1); true } else null,
                                if (at < last) CustomAccessibilityAction("Move down") { onMove(section, 1); true } else null,
                            )
                        }
                        .padding(horizontal = 10.dp)
                        .testTag("home-${section.key}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(section.label.uppercase(), style = Rhy.type.overline, color = p.inkSoft)
                    Icon(RhyIcons.ChevronDown, contentDescription = null, tint = p.inkFaint, modifier = Modifier.padding(start = 6.dp).size(18.dp))
                }
                RhyDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (at > 0) RhyMenuItem("Move up", onClick = { menu = false; onMove(section, -1) })
                    if (at < last) RhyMenuItem("Move down", onClick = { menu = false; onMove(section, 1) })
                    RhyMenuItem("Open", onClick = { menu = false; onToggle(section) })
                }
            }
        }
    }
}

/**
 * A section's head: its name in small capitals and a quiet hint, a chevron to fold it; tapping
 * folds or opens it, holding offers Move up and Move down (TalkBack has them as actions).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SectionHeader(section: HomeSection, open: Boolean, hint: String?, first: Boolean, last: Boolean, onToggle: () -> Unit, onMove: (Int) -> Unit) {
    val s = Rhy.spacing
    val p = Rhy.palette
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .combinedClickable(onClick = onToggle, onClickLabel = if (open) "Fold" else "Open", onLongClick = { menu = true }, onLongClickLabel = "Move section")
                .semantics {
                    heading()
                    stateDescription = if (open) "Open" else "Folded"
                    customActions = listOfNotNull(
                        if (!first) CustomAccessibilityAction("Move up") { onMove(-1); true } else null,
                        if (!last) CustomAccessibilityAction("Move down") { onMove(1); true } else null,
                    )
                }
                .padding(horizontal = s.gutter)
                .testTag("home-${section.key}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(section.label.uppercase(), style = Rhy.type.overline, color = p.inkSoft)
            // The hint takes the rest of the row (wrapping at large text, never cut mid-word).
            Text(hint.orEmpty(), style = Rhy.type.meta, color = p.inkSoft, maxLines = 2, modifier = Modifier.padding(start = s.sm, end = s.sm).weight(1f))
            Icon(if (open) RhyIcons.ChevronUp else RhyIcons.ChevronDown, contentDescription = null, tint = p.inkFaint, modifier = Modifier.size(18.dp))
        }
        RhyDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (!first) RhyMenuItem("Move up", onClick = { menu = false; onMove(-1) })
            if (!last) RhyMenuItem("Move down", onClick = { menu = false; onMove(1) })
            RhyMenuItem(if (open) "Fold" else "Open", onClick = { menu = false; onToggle() })
        }
    }
}

/** A note's card on the home, holding for the same actions the list's selection offers. */
@Composable
private fun HomeCard(n: NoteSummary, home: HomeData, actions: HomeActions) = DepthNoteCard(
    n, home.folders, onOpen = { actions.onOpenNote(n.id) },
    onFavorite = { actions.onFavorite(n, !n.favorite) }, onArchive = { actions.onArchive(n) },
    onPin = { actions.onPin(n) }, onMove = { f -> actions.onMove(n, f) }, onTrash = { actions.onTrash(n) },
    compact = true,
)

/** A line that teaches, where a section has nothing yet. */
@Composable
private fun Tip(text: String) {
    Text(text, style = Rhy.type.caption, color = Rhy.palette.inkSoft, modifier = Modifier.padding(horizontal = Rhy.spacing.gutter).padding(bottom = Rhy.spacing.sm).testTag("home-tip"))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodaySection(home: HomeData, actions: HomeActions) {
    val s = Rhy.spacing
    val p = Rhy.palette
    Column(Modifier.padding(horizontal = s.gutter), verticalArrangement = Arrangement.spacedBy(s.sm)) {
        // Today's note: its first words, or a start.
        Row(
            Modifier.fillMaxWidth().raisedSurface(p, RhyShapes.card).clip(RhyShapes.card)
                .clickable(onClickLabel = if (home.daily.id == null) "Start today's note" else "Open today's note", onClick = actions.onToday)
                .padding(horizontal = 18.dp, vertical = 14.dp).testTag("home-daily"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(RhyIcons.Calendar, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(22.dp))
            Column(Modifier.padding(start = s.md).weight(1f)) {
                Text("Today’s note", style = MaterialTheme.typography.titleMedium, color = p.ink)
                Text(
                    when {
                        home.daily.locked -> "🔒 Locked"
                        home.daily.id == null -> "Not started. Tap to begin the day’s page."
                        home.daily.preview.isBlank() -> "Nothing written yet."
                        else -> home.daily.preview
                    },
                    // The day's first words end with an ellipsis after two lines; what the card says otherwise is whole.
                    style = MaterialTheme.typography.bodyMedium, color = p.inkSoft,
                    maxLines = if (home.daily.id != null && home.daily.preview.isNotBlank() && !home.daily.locked) 2 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(RhyIcons.ChevronRight, contentDescription = null, tint = p.inkFaint)
        }
        // The writing so far in one line (taps through to Statistics).
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RhyShapes.control)
                .clickable(onClickLabel = "Statistics", onClick = actions.onStatistics)
                .semantics(mergeDescendants = true) {}.testTag("home-words"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(RhyIcons.Chart, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp))
            Text(
                writingLine(home.wordsToday, home.streak, home.thisWeek),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "lnum, tnum"), color = p.ink,
                modifier = Modifier.padding(start = s.md).weight(1f),
            )
            Icon(RhyIcons.ChevronRight, contentDescription = null, tint = p.inkFaint)
        }
        // Tasks due today (and overdue ones), the most pressing first.
        Column(Modifier.fillMaxWidth().raisedSurface(p, RhyShapes.card).clip(RhyShapes.card).padding(vertical = 4.dp).testTag("home-tasks")) {
            // Nothing due: one row that teaches and opens Tasks, instead of a note and a second row.
            if (home.tasksDue.isEmpty()) Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Open Tasks", onClick = actions.onOpenTasks).padding(start = 18.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Nothing due today. Add a task in Tasks, or write - [ ] with a due date in any note.", style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.weight(1f))
                Icon(RhyIcons.ChevronRight, contentDescription = null, tint = p.inkFaint)
            } else home.tasksDue.take(TASKS_SHOWN).forEach { t ->
                val overdue = t.bucket(home.today) == TaskBucket.OVERDUE
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    // A real tick, its own 48 dp target: ticks the task off (Undo on the list), as in Tasks.
                    Box(
                        Modifier.padding(start = 6.dp).size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .toggleable(value = false, role = androidx.compose.ui.semantics.Role.Checkbox, onValueChange = { actions.onTick(t) })
                            .semantics { contentDescription = "Tick off ${t.text}" }
                            .testTag("home-tick-${t.line}-${t.noteId}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(RhyIcons.Checkbox, contentDescription = null, tint = if (overdue) p.danger else p.inkSoft, modifier = Modifier.size(22.dp))
                    }
                    Column(
                        Modifier.weight(1f).heightIn(min = 48.dp).clickable(onClickLabel = "Open ${t.noteTitle.ifBlank { "the note" }}") { actions.onOpenNote(t.noteId) }
                            .padding(start = 6.dp, end = 18.dp, top = 6.dp, bottom = 6.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(t.text, style = Rhy.type.reading.copy(fontSize = 16.sp, lineHeight = 22.sp), color = p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text((if (overdue) "Overdue · " else "") + t.noteTitle.ifBlank { "Untitled" }, style = Rhy.type.meta, color = if (overdue) p.danger else p.inkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            // Tasks is always in the dock; here a row to it only when more are due than fit.
            if (home.tasksDue.size > TASKS_SHOWN) Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Open Tasks", onClick = actions.onOpenTasks).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("All tasks · ${home.tasksDue.size - TASKS_SHOWN} more due", style = MaterialTheme.typography.labelLarge, color = p.ink, modifier = Modifier.weight(1f))
                Icon(RhyIcons.ChevronRight, contentDescription = null, tint = p.inkFaint)
            }
        }
    }
}

/**
 * The writing so far, said once: "412 words today · 6-day streak · 2,318 this week". With nothing
 * written yet it teaches how a streak starts instead of reading out three zeros.
 */
internal fun writingLine(today: Int, streak: Int, week: Int): String {
    if (today == 0 && streak == 0 && week == 0) return "No words yet this week. Write ${WritingStats.STREAK_MIN} words on a day to start a streak."
    // Each figure keeps its words (no-break spaces), so a narrow line breaks only between them.
    val words = if (today == 1) "1\u00A0word\u00A0today" else "%,d\u00A0words\u00A0today".format(today)
    val run = if (streak > 0) "$streak-day\u00A0streak" else "no\u00A0streak\u00A0yet"
    return "$words · $run · " + "%,d".format(week) + "\u00A0this\u00A0week"
}

/** The places beyond folders, as the home's Places and Notes → More → Places… both list them. */
data class PlacesSummary(val favourites: Int = 0, val archived: Int = 0, val smart: List<SmartFolder> = emptyList())

@Composable
private fun PlacesSection(home: HomeData, actions: HomeActions) =
    PlacesCard(PlacesSummary(home.favourites, home.archived, home.smart), actions.onOpenPlace, actions.onNewSmartFolder, Modifier.padding(horizontal = Rhy.spacing.gutter).testTag("home-places-card"))

/** Favourites, Archive, each smart folder (with its mark), and New smart folder: 48 dp rows on one raised card. */
@Composable
internal fun PlacesCard(places: PlacesSummary, onOpenPlace: (PlaceKind, String?) -> Unit, onNewSmartFolder: () -> Unit, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    Column(modifier.fillMaxWidth().raisedSurface(p, RhyShapes.card).clip(RhyShapes.card).padding(vertical = 4.dp)) {
        PlaceRow(RhyIcons.Star, "Favourites", places.favourites.takeIf { it > 0 }?.toString(), "place-favourites") { onOpenPlace(PlaceKind.FAVOURITES, null) }
        PlaceRow(RhyIcons.Archive, "Archive", places.archived.takeIf { it > 0 }?.toString(), "place-archive") { onOpenPlace(PlaceKind.ARCHIVE, null) }
        for (f in places.smart) PlaceRow(null, f.name, null, "place-smart-${f.id}", mark = { LookMark(f.icon, f.color, size = 20.dp, fallback = RhyIcons.SmartFolder) }) { onOpenPlace(PlaceKind.SMART, f.id) }
        PlaceRow(RhyIcons.Add, "New smart folder", null, "place-new-smart", quiet = true, onClick = onNewSmartFolder)
        if (places.smart.isEmpty()) Text(
            "A smart folder keeps a search as a place: say, drafts edited this week, or every note tagged #garden.",
            style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp),
        )
    }
}

@Composable
private fun PlaceRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector?, label: String, count: String?, tag: String,
    quiet: Boolean = false, mark: (@Composable () -> Unit)? = null, onClick: () -> Unit,
) {
    val p = Rhy.palette
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClickLabel = "Open", onClick = onClick).padding(horizontal = 18.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (mark != null) mark() else if (icon != null) Icon(icon, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp))
        Text(label, style = Rhy.type.reading.copy(fontSize = 17.sp, lineHeight = 22.sp), color = if (quiet) p.inkSoft else p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 14.dp).weight(1f))
        if (count != null) Text(count, style = Rhy.type.figures, color = p.inkSoft, modifier = Modifier.padding(start = 8.dp))
        if (!quiet) Icon(RhyIcons.ChevronRight, contentDescription = null, tint = p.inkFaint, modifier = Modifier.padding(start = 4.dp))
    }
}
