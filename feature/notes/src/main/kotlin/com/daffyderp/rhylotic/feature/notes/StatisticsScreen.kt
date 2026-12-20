package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.data.DataContainer
import com.daffyderp.rhylotic.core.designsystem.LoadingState
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyScaffold
import com.daffyderp.rhylotic.core.designsystem.RhySectionLabel
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhyTopBar
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.model.Folder
import com.daffyderp.rhylotic.core.model.Markdown
import com.daffyderp.rhylotic.feature.notes.editor.WritingStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Words in a top-level folder and everything under it. [id] null: notes in no folder. */
data class FolderWords(val id: String?, val name: String, val notes: Int, val words: Int)
data class ManuscriptWords(val id: String, val name: String, val words: Int, val target: Int)

/** Everything the statistics screen shows. */
data class Statistics(
    val today: LocalDate,
    /** The last [CHART_DAYS] days, oldest first. */
    val days: List<Pair<LocalDate, Int>>,
    val todayWords: Int,
    val thisWeek: Int,
    val currentStreak: Int,
    val longestStreak: Int,
    val notes: Int,
    val words: Int,
    val folders: List<FolderWords>,
    val manuscripts: List<ManuscriptWords>,
    /** Writing sessions done, newest first. */
    val sessions: List<com.daffyderp.rhylotic.core.model.WritingSession.Record> = emptyList(),
) {
    companion object {
        const val CHART_DAYS = 30

        /**
         * Rolls notes' words up to their top-level folder (a folder takes its subfolders), biggest
         * first; notes in no folder are "No folder", last among equals.
         */
        fun folderTotals(notes: List<Pair<String?, Int>>, folders: List<Folder>): List<FolderWords> {
            val byId = folders.associateBy { it.id }
            fun top(id: String?): String? {
                var f = id?.let(byId::get) ?: return null
                var guard = 0
                while (f.parentId != null && guard++ < 64) f = byId[f.parentId] ?: break
                return f.id
            }
            return notes.groupBy { top(it.first) }.map { (id, list) ->
                FolderWords(id, id?.let { byId[it]?.name } ?: "No folder", list.size, list.sumOf { it.second })
            }.sortedWith(compareByDescending<FolderWords> { it.words }.thenBy { it.id == null }.thenBy { it.name.lowercase() })
        }

        fun from(stats: WritingStats, today: LocalDate, notes: List<Pair<String?, Int>>, folders: List<Folder>, manuscripts: List<ManuscriptWords>, sessions: List<com.daffyderp.rhylotic.core.model.WritingSession.Record> = emptyList()) = Statistics(
            today = today, days = stats.lastDays(CHART_DAYS, today), todayWords = stats.wordsOn(today), thisWeek = stats.thisWeek(today),
            currentStreak = stats.streak(today), longestStreak = stats.longestStreak(),
            notes = notes.size, words = notes.sumOf { it.second }, folders = folderTotals(notes, folders), manuscripts = manuscripts.sortedByDescending { it.words },
            sessions = sessions.sortedByDescending { it.endedAt },
        )

        /** Counted off the main thread: every note's words, each manuscript's draft. */
        suspend fun load(data: DataContainer, stats: WritingStats, today: LocalDate = LocalDate.now(), sessions: List<com.daffyderp.rhylotic.core.model.WritingSession.Record> = emptyList()): Statistics = withContext(Dispatchers.Default) {
            val notes = data.notes.activeNotes.first().map { it.folderId to Markdown.wordCount(it.body) }
            val folders = data.notes.folderList.first()
            val books = data.manuscripts.manuscripts.first().mapNotNull { f ->
                val st = data.manuscripts.state(f.id).first() ?: return@mapNotNull null
                ManuscriptWords(f.id, f.name, st.planned.words, st.plan.target)
            }
            from(stats, today, notes, folders, books, sessions)
        }
    }
}

/** The notes list's More → Statistics. */
@Composable
fun StatisticsScreen(onBack: () -> Unit) {
    val data = dataContainer()
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val stats by produceState<Statistics?>(null) {
        val sessions = withContext(Dispatchers.IO) { com.daffyderp.rhylotic.feature.notes.editor.WritingSessions.history(context) }
        value = Statistics.load(data, WritingStats.load(context), sessions = sessions)
    }
    StatisticsContent(stats, onBack)
}

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun StatisticsContent(stats: Statistics?, onBack: () -> Unit = {}, initialSelected: LocalDate? = null) {
    val s = Rhy.spacing
    val pal = Rhy.palette
    RhyScaffold(
        topBar = {
            RhyTopBar(
                title = { Text("Statistics") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(RhyIcons.Back, contentDescription = "Back") } },
            )
        },
    ) { padding ->
        if (stats == null) { LoadingState(Modifier.padding(padding)); return@RhyScaffold }
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).testTag("statistics")
                .padding(horizontal = s.gutter).padding(top = s.xs, bottom = s.xxl),
            verticalArrangement = Arrangement.spacedBy(s.lg),
        ) {
            // This week, large: the number that says how the writing is going.
            Column(Modifier.semantics(mergeDescendants = true) {}.testTag("stats-week")) {
                RhySectionLabel("This week")
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("%,d".format(stats.thisWeek), style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "lnum, tnum"), color = pal.ink)
                    Text(if (stats.thisWeek == 1) " word" else " words", style = Rhy.type.caption.copy(fontSize = 18.sp), color = pal.inkSoft, modifier = Modifier.padding(bottom = 8.dp))
                }
            }
            // Nothing written yet: say how the numbers come, so empty tiles teach instead of looking broken.
            if (stats.thisWeek == 0 && stats.todayWords == 0 && stats.longestStreak == 0) com.daffyderp.rhylotic.core.designsystem.RhyTip(
                "Words are counted as you write in any note, and today's count fills in each time you pause. Write a few lines and come back.",
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.sm), maxItemsInEachRow = 3) {
                val tile = Modifier.weight(1f).widthIn(min = 96.dp)
                StatTile("Today", "%,d".format(stats.todayWords), if (stats.todayWords == 1) "word" else "words", tile.testTag("stats-today"))
                StatTile("Streak", "${stats.currentStreak}", if (stats.currentStreak == 1) "day" else "days", tile.testTag("stats-streak"))
                StatTile("Longest", "${stats.longestStreak}", if (stats.longestStreak == 1) "day" else "days", tile.testTag("stats-longest"))
            }

            WordsPerDay(stats, initialSelected)

            Sessions(stats)

            Column(verticalArrangement = Arrangement.spacedBy(s.xs)) {
                RhySectionLabel("All notes")
                DotLine(listOf(plural(stats.notes, "note"), plural(stats.words, "word")), style = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, lnum, tnum"), color = pal.inkSoft, modifier = Modifier.testTag("stats-totals"))
            }

            if (stats.folders.isNotEmpty()) Column {
                RhySectionLabel("Folders")
                Text("Each with its subfolders.", style = Rhy.type.caption, color = pal.inkSoft, modifier = Modifier.padding(top = 2.dp, bottom = s.xs))
                val most = stats.folders.maxOf { it.words }.coerceAtLeast(1)
                stats.folders.forEach { f ->
                    TotalRow(f.name, plural(f.notes, "note"), f.words, f.words.toFloat() / most, Modifier.testTag("stats-folder-${f.id ?: "none"}"))
                }
            }

            if (stats.manuscripts.isNotEmpty()) Column {
                RhySectionLabel("Manuscripts")
                stats.manuscripts.forEach { m ->
                    val sub = if (m.target > 0) "${(m.words * 100L / m.target).coerceAtMost(999)}% of " + "%,d".format(m.target) else "No word target"
                    TotalRow(m.name, sub, m.words, if (m.target > 0) (m.words.toFloat() / m.target).coerceIn(0f, 1f) else null, Modifier.testTag("stats-manuscript-${m.id}"))
                }
            }
        }
    }
}

/** A small raised card: a small-caps label, a figure in Title 2, its unit in caption. */
@Composable
private fun StatTile(label: String, figure: String, unit: String, modifier: Modifier = Modifier) {
    val pal = Rhy.palette
    Column(
        modifier.raisedSurface(pal, RhyShapes.card).padding(horizontal = 14.dp, vertical = 12.dp).semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = Rhy.type.meta, color = pal.inkSoft, maxLines = 1)
        Text(figure, style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "lnum, tnum"), color = pal.ink, maxLines = 1)
        Text(unit, style = Rhy.type.caption, color = pal.inkSoft, maxLines = 1)
    }
}

/** A folder's or manuscript's total: name and a small-caps aside, the words at the end, and a forest hairline of its share. */
@Composable
private fun TotalRow(name: String, aside: String, words: Int, share: Float?, modifier: Modifier = Modifier) {
    val pal = Rhy.palette
    Column(modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.bodyLarge, color = pal.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(aside, style = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, lnum, tnum"), color = pal.inkSoft)
            }
            Text(plural(words, "word"), style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "lnum, tnum"), color = pal.ink, modifier = Modifier.padding(start = 12.dp))
        }
        if (share != null) {
            // Growth is forest (DESIGN.md §3), on a faint track: a hairline, not a progress widget.
            Canvas(Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp)) {
                drawRoundRect(pal.inkFaint.copy(alpha = 0.25f), cornerRadius = CornerRadius(size.height / 2))
                drawRoundRect(pal.forest, size = Size(size.width * share.coerceIn(0f, 1f), size.height), cornerRadius = CornerRadius(size.height / 2))
            }
        }
    }
}

/**
 * Words per day, the last 30 days: one thin forest bar a day on a hairline baseline (a day with
 * none keeps a short faint tick), the chosen day (today to begin with) in the accent with its date
 * and count above the chart. Tap a bar to choose its day; TalkBack reads the summary and steps
 * through the days with its actions.
 */
@Composable
private fun WordsPerDay(stats: Statistics, initialSelected: LocalDate?) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    val days = stats.days
    var selected by rememberSaveable { mutableStateOf((initialSelected ?: stats.today).toEpochDay()) }
    val chosen = days.firstOrNull { it.first.toEpochDay() == selected } ?: days.last()
    val most = days.maxOf { it.second }
    val dayName = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())
    val short = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    Column(verticalArrangement = Arrangement.spacedBy(s.xs)) {
        RhySectionLabel("Words per day")
        Text(
            if (most == 0) "Words you add while writing are counted here, day by day." else "The last ${days.size} days, words added while writing.",
            style = Rhy.type.caption, color = pal.inkSoft,
        )
        DotLine(
            listOf(if (chosen.first == stats.today) "Today" else chosen.first.format(dayName), plural(chosen.second, "word")),
            style = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, lnum, tnum"), color = pal.ink, modifier = Modifier.padding(top = s.xs).testTag("stats-chosen-day"),
        )
        val summary = "Words per day, the last ${days.size} days. " + (if (most == 0) "None yet." else "Most: %,d on %s. This week: %,d.".format(most, days.last { it.second == most }.first.format(short), stats.thisWeek))
        Canvas(
            Modifier.fillMaxWidth().height(140.dp).testTag("stats-chart")
                .pointerInput(days) {
                    detectTapGestures { o ->
                        val i = (o.x / size.width * days.size).toInt().coerceIn(0, days.size - 1)
                        selected = days[i].first.toEpochDay()
                    }
                }
                .semantics {
                    contentDescription = summary
                    customActions = listOf(
                        CustomAccessibilityAction("Previous day") { val i = days.indexOf(chosen); if (i > 0) selected = days[i - 1].first.toEpochDay(); true },
                        CustomAccessibilityAction("Next day") { val i = days.indexOf(chosen); if (i < days.size - 1) selected = days[i + 1].first.toEpochDay(); true },
                    )
                },
        ) {
            val n = days.size
            val gap = 2.dp.toPx()
            val bw = ((size.width - gap * (n - 1)) / n).coerceAtLeast(1f)
            val base = size.height - 1.dp.toPx()
            val top = 8.dp.toPx()
            val r = minOf(4.dp.toPx(), bw / 2)
            // A faint line at the best day's height, so the bars read against something.
            if (most > 0) drawLine(pal.inkFaint.copy(alpha = 0.35f), Offset(0f, top), Offset(size.width, top), strokeWidth = 1.dp.toPx())
            days.forEachIndexed { i, (d, w) ->
                val x = i * (bw + gap)
                val on = d.toEpochDay() == chosen.first.toEpochDay()
                if (w == 0) {
                    drawRect(if (on) pal.accent else pal.inkFaint.copy(alpha = 0.6f), Offset(x, base - 2.dp.toPx()), Size(bw, 2.dp.toPx()))
                } else {
                    val h = ((base - top) * w / most).coerceAtLeast(3.dp.toPx())
                    // Rounded at the top only: the square foot stands on the baseline.
                    drawRoundRect(if (on) pal.accent else pal.forest, Offset(x, base - h), Size(bw, h), CornerRadius(r))
                    drawRect(if (on) pal.accent else pal.forest, Offset(x, base - minOf(h, r)), Size(bw, minOf(h, r)))
                }
            }
            drawLine(pal.inkFaint, Offset(0f, base), Offset(size.width, base), strokeWidth = 1.dp.toPx())
        }
        Row(Modifier.fillMaxWidth()) {
            Text(days.first().first.format(short), style = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, lnum, tnum"), color = pal.inkSoft, modifier = Modifier.weight(1f))
            if (most > 0) Text("Most %,d".format(most), style = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, lnum, tnum"), color = pal.inkSoft, modifier = Modifier.padding(horizontal = 8.dp))
            Text("Today", style = Rhy.type.meta, color = pal.inkSoft)
        }
    }
}

private fun plural(n: Int, word: String) = "%,d %s".format(n, if (n == 1) word else word + "s")

/** How many recent sessions are listed. */
private const val SESSIONS_LISTED = 5

/**
 * WRITING SESSIONS: this week's in one line (how many, how long, how many words), the best pace,
 * then the last few sessions, each its note's title in the reading face over a dot line of when,
 * how long, how many words and the pace. Before any, a caption says where sessions start.
 */
@Composable
private fun Sessions(stats: Statistics) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    val meta = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, lnum, tnum")
    Column(Modifier.testTag("stats-sessions"), verticalArrangement = Arrangement.spacedBy(s.xs)) {
        RhySectionLabel("Writing sessions")
        if (stats.sessions.isEmpty()) {
            Text("Start one from a note's More options → Writing session…, with a timer, a word target or both.", style = Rhy.type.caption, color = pal.inkSoft)
            return@Column
        }
        val zone = java.time.ZoneId.systemDefault()
        val monday = stats.today.minusDays((stats.today.dayOfWeek.value - 1).toLong())
        val week = stats.sessions.filter { !java.time.Instant.ofEpochMilli(it.endedAt).atZone(zone).toLocalDate().isBefore(monday) }
        DotLine(
            listOf(
                if (week.size == 1) "1 this week" else "${week.size} this week",
                com.daffyderp.rhylotic.core.model.WritingSession.duration(week.sumOf { it.durationMs }),
                plural(week.sumOf { it.words }, "word"),
            ),
            style = meta, color = pal.ink, modifier = Modifier.testTag("stats-sessions-week"),
        )
        stats.sessions.maxByOrNull { it.pace }?.takeIf { it.pace > 0 }?.let { best ->
            Text("Best pace: ${best.pace} ${if (best.pace == 1) "word" else "words"} a minute", style = Rhy.type.caption, color = pal.inkSoft)
        }
        val time = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        val day = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
        stats.sessions.take(SESSIONS_LISTED).forEach { r ->
            val at = java.time.Instant.ofEpochMilli(r.endedAt).atZone(zone)
            val d = at.toLocalDate()
            val whenLabel = when (d) { stats.today -> "Today"; stats.today.minusDays(1) -> "Yesterday"; else -> d.format(day) } + " " + at.format(time)
            Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 6.dp).semantics(mergeDescendants = true) {}.testTag("stats-session")) {
                Text(r.noteTitle.ifBlank { "Untitled" }, style = MaterialTheme.typography.bodyLarge, color = pal.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                DotLine(
                    listOfNotNull(
                        whenLabel, com.daffyderp.rhylotic.core.model.WritingSession.duration(r.durationMs), plural(r.words, "word"),
                        if (r.pace > 0) "${r.pace} a minute" else null, if (r.reached) "Goal met" else null,
                    ),
                    style = meta, color = pal.inkSoft,
                )
            }
        }
    }
}
