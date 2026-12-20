package com.daffyderp.rhylotic.feature.notes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.FirstTimeHint
import com.daffyderp.rhylotic.core.designsystem.HintIds
import com.daffyderp.rhylotic.core.designsystem.MessageState
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyScaffold
import com.daffyderp.rhylotic.core.designsystem.RhySecondaryButton
import com.daffyderp.rhylotic.core.designsystem.RhySectionLabel
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.designsystem.RhyTopBar
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Settings → Help: every guide, searchable, each with a way to try it. [guide] opens one guide at once. */
@Composable
fun HelpScreen(onBack: () -> Unit, onTry: (HelpTry) -> Unit, guide: String? = null) {
    val data = dataContainer()
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    var tipsBack by remember { mutableStateOf(false) }
    HelpContent(
        onBack = onBack, onTry = onTry, initialOpen = guide,
        tipsReset = tipsBack,
        onShowTipsAgain = { scope.launch { data.settings.resetHints(); tipsBack = true } },
    )
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun HelpContent(
    onBack: () -> Unit = {},
    onTry: (HelpTry) -> Unit = {},
    initialQuery: String = "",
    initialOpen: String? = null,
    /** True once Show tips again has been pressed: it says so instead of offering it again. */
    tipsReset: Boolean = false,
    onShowTipsAgain: () -> Unit = {},
    guides: List<HelpGuide> = HelpGuides.all,
) {
    val s = Rhy.spacing
    val p = Rhy.palette
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var open by rememberSaveable { mutableStateOf(initialOpen) }
    val results = remember(query, guides) { if (guides === HelpGuides.all) HelpGuides.search(query) else guides }
    RhyScaffold(
        topBar = {
            RhyTopBar(
                title = { Text("Help") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(RhyIcons.Back, contentDescription = "Back") } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize().testTag("help"),
            contentPadding = PaddingValues(start = s.gutter, end = s.gutter, top = s.xs, bottom = s.xxl),
            verticalArrangement = Arrangement.spacedBy(s.cardGap),
        ) {
            item(key = "help-search-field") {
                Column(verticalArrangement = Arrangement.spacedBy(s.sm)) {
                    RhyTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        placeholder = { Text("Search the guides") },
                        leadingIcon = { Icon(RhyIcons.Search, contentDescription = null) },
                        trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { query = "" }) { Icon(RhyIcons.Close, contentDescription = "Clear search") } }) else null,
                        modifier = Modifier.fillMaxWidth().testTag("help-search"),
                    )
                    FirstTimeHint(HintIds.HELP_SEARCH, "Search for what you want to do, like “swipe”, “backup” or “link”. Try it opens the place where it happens.")
                    // The count and Show tips again share a line; at large text they stack, so neither breaks a word.
                    val count: @Composable (Modifier) -> Unit = { m ->
                        Text(
                            if (query.isBlank()) "${guides.size} guides" else if (results.size == 1) "1 guide" else "${results.size} guides",
                            style = Rhy.type.meta, color = p.inkSoft, modifier = m,
                        )
                    }
                    val tips: @Composable () -> Unit = {
                        if (tipsReset) Text("Tips will show again", style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.testTag("tips-reset"))
                        else RhyTextButton(onClick = onShowTipsAgain, contentColor = p.ink, modifier = Modifier.testTag("show-tips-again")) {
                            Icon(RhyIcons.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Show tips again")
                        }
                    }
                    if (com.daffyderp.rhylotic.core.designsystem.largeText()) Column { count(Modifier); tips() }
                    else Row(verticalAlignment = Alignment.CenterVertically) { count(Modifier.weight(1f)); tips() }
                }
            }
            if (results.isEmpty()) item(key = "none") {
                MessageState(
                    RhyIcons.SearchOff, "No guide for “${query.trim()}”",
                    "Try a shorter word, or the name of a button you can see, like “swipe”, “backup” or “template”.",
                    Modifier.heightIn(min = 320.dp, max = 520.dp).testTag("help-none"),
                    actionLabel = "Show every guide", onAction = { query = "" },
                )
            }
            val grouped = query.isBlank()
            var lastArea: String? = null
            for (g in results) {
                if (grouped && g.area != lastArea) {
                    val area = g.area
                    item(key = "area-$area") {
                        RhySectionLabel(area, Modifier.padding(start = 6.dp, top = s.md, bottom = 2.dp).semantics { heading() })
                    }
                    lastArea = area
                }
                item(key = "guide-${g.id}") {
                    GuideCard(g, expanded = open == g.id, onToggle = { open = if (open == g.id) null else g.id }, onTry = onTry, showArea = !grouped)
                }
            }
        }
    }
}

/** One guide: its title and summary; tapped, its steps and Try it. */
@Composable
private fun GuideCard(g: HelpGuide, expanded: Boolean, onToggle: () -> Unit, onTry: (HelpTry) -> Unit, showArea: Boolean) {
    val s = Rhy.spacing
    val p = Rhy.palette
    Column(
        Modifier.fillMaxWidth().raisedSurface(p, RhyShapes.card).clip(RhyShapes.card).testTag("guide-${g.id}"),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .clickable(onClickLabel = if (expanded) "Hide steps" else "Show steps", onClick = onToggle)
                .semantics { stateDescription = if (expanded) "Open" else "Closed" }
                .padding(start = 18.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (showArea) Text(g.area, style = Rhy.type.meta, color = p.inkSoft)
                Text(g.title, style = MaterialTheme.typography.titleMedium, color = p.ink)
                Text(g.summary, style = MaterialTheme.typography.bodyMedium, color = p.inkSoft)
            }
            Icon(if (expanded) RhyIcons.ChevronUp else RhyIcons.ChevronDown, contentDescription = null, tint = p.inkSoft, modifier = Modifier.padding(top = 2.dp, start = 8.dp).size(20.dp))
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(s.sm)) {
                g.steps.forEachIndexed { i, step ->
                    Row {
                        // Old-style figures, as numbered steps in a book.
                        Text("${i + 1}.", style = MaterialTheme.typography.bodyMedium, color = p.inkSoft, modifier = Modifier.widthIn(min = 22.dp))
                        Text(step, style = MaterialTheme.typography.bodyMedium, color = p.ink, modifier = Modifier.weight(1f))
                    }
                }
                g.tryIt?.let { t ->
                    Box(Modifier.padding(top = 4.dp)) {
                        RhySecondaryButton(onClick = { onTry(t) }, modifier = Modifier.testTag("try-${g.id}")) { Text(t.label) }
                    }
                }
            }
        }
    }
}
