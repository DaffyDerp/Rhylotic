package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyActionChip
import com.daffyderp.rhylotic.core.designsystem.RhySectionLabel
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.feature.notes.dictionary.Dictionary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What a look-up found, or that it found nothing (with nearby words). */
sealed interface LookUpResult {
    data class Found(val entry: Dictionary.Entry) : LookUpResult
    data class NotFound(val asked: String, val nearby: List<String>, val reason: String? = null) : LookUpResult
}

/** Looks [word] up in the app's dictionary, off the main thread. */
suspend fun lookUpWord(context: android.content.Context, word: String): LookUpResult = withContext(Dispatchers.IO) {
    val tidy = word.trim()
    if (tidy.split(Regex("\\s+")).size > 4 || tidy.length > 60) return@withContext LookUpResult.NotFound(tidy.take(40), emptyList(), "Select a single word, or a phrase of up to four, to look it up.")
    val d = Dictionary.get(context)
    d.lookup(tidy)?.let { LookUpResult.Found(it) } ?: LookUpResult.NotFound(tidy, d.nearby(tidy))
}

/**
 * [synonym] in the place of [selected]: capitalised as the words it replaces were ("Glad" for
 * "Happy", "GLAD" for "HAPPY"), as written otherwise ("DNA" stays).
 */
fun matchCase(selected: String, synonym: String): String {
    val letters = selected.filter { it.isLetter() }
    return when {
        letters.length > 1 && letters.all { it.isUpperCase() } -> synonym.uppercase()
        letters.firstOrNull()?.isUpperCase() == true -> synonym.replaceFirstChar { it.uppercaseChar() }
        else -> synonym
    }
}

/** How many senses of one part of speech show before "Show all". */
private const val SENSES_SHOWN = 5

/**
 * The look-up sheet (the selection menu's Look up): the word in the display cut, then its senses by
 * part of speech, each numbered, its definition in the reading face, an example in caption italics,
 * its synonyms as chips (a tap puts the synonym in place of the selected word, one Undo step) and
 * its opposites; WordNet's credit at the foot. "See also" and a nearby word look that word up here.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LookUpPanel(
    word: String,
    onReplace: (String) -> Unit,
    /** For previews and screenshots: the result, in place of a look-up. */
    preset: LookUpResult? = null,
) {
    val p = Rhy.palette
    val s = Rhy.spacing
    val context = LocalContext.current
    // Words looked up from here (See also, a nearby word): Back on the sheet's own arrow walks them back.
    val trail = remember { mutableStateListOf(word) }
    val shown = trail.last()
    val result by produceState(preset, shown) { if (preset == null || shown != word) value = lookUpWord(context, shown) }
    val replacing = trail.size == 1
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = s.gutter).padding(bottom = s.xxl).testTag("look-up")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (trail.size > 1) IconButton(onClick = { trail.removeAt(trail.lastIndex) }) { Icon(RhyIcons.Back, contentDescription = "Back to “${trail[trail.lastIndex - 1]}”") }
            Text("Look up", style = Rhy.type.meta, color = p.inkSoft, modifier = Modifier.semantics { heading() })
        }
        when (val r = result) {
            null -> Box(Modifier.fillMaxWidth().height(160.dp)) {
                Text("Looking up “$shown”…", style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(top = s.md))
            }
            is LookUpResult.NotFound -> {
                Text(r.asked, style = MaterialTheme.typography.displaySmall, color = p.ink, modifier = Modifier.padding(top = s.xs).testTag("look-up-word"))
                Text(
                    r.reason ?: "Not in the dictionary. It holds about 127,000 English words and phrases, without names of people or places.",
                    style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(top = s.xs, bottom = s.md),
                )
                if (r.nearby.isNotEmpty()) {
                    RhySectionLabel("Nearby", Modifier.padding(bottom = 4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(s.xs)) {
                        r.nearby.forEach { w -> RhyActionChip(onClick = { trail += w }, label = { Text(w) }, onClickLabel = "Look up $w") }
                    }
                }
            }
            is LookUpResult.Found -> {
                val e = r.entry
                Text(e.word, style = MaterialTheme.typography.displaySmall, color = p.ink, modifier = Modifier.padding(top = s.xs).testTag("look-up-word"))
                val note = listOfNotNull(
                    e.asked?.let { "From “$it”." },
                    if (replacing) "Tap a synonym to put it in place of “${word.trim()}”." else null,
                ).joinToString(" ")
                if (note.isNotEmpty()) Text(note, style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(top = 2.dp))
                if (e.seeAlso.isNotEmpty()) FlowRow(Modifier.padding(top = s.xs), horizontalArrangement = Arrangement.spacedBy(s.xs), verticalArrangement = Arrangement.Center) {
                    Text("See also", style = Rhy.type.meta, color = p.inkSoft, modifier = Modifier.align(Alignment.CenterVertically).padding(end = 4.dp))
                    e.seeAlso.forEach { w -> RhyActionChip(onClick = { trail += w }, label = { Text(w) }, onClickLabel = "Look up $w") }
                }
                for (part in e.parts) PartOfSpeech(part, onSynonym = if (replacing) ({ syn -> onReplace(matchCase(word.trim(), syn)) }) else null, onLookUp = { trail += it })
            }
        }
        Text(Dictionary.CREDIT, style = Rhy.type.caption.copy(fontSize = 13.sp, lineHeight = 18.sp), color = p.inkSoft, modifier = Modifier.padding(top = s.xl))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartOfSpeech(part: Dictionary.Part, onSynonym: ((String) -> Unit)?, onLookUp: (String) -> Unit) {
    val p = Rhy.palette
    val s = Rhy.spacing
    var all by remember(part) { mutableStateOf(false) }
    val senses = if (all) part.senses else part.senses.take(SENSES_SHOWN)
    RhySectionLabel(part.pos.label + if (part.senses.size > 1) " · ${part.senses.size} senses" else "", Modifier.padding(top = s.lg, bottom = 2.dp))
    senses.forEachIndexed { i, sense ->
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text("${i + 1}", style = Rhy.type.meta.copy(fontFeatureSettings = "lnum, tnum"), color = p.inkSoft, modifier = Modifier.widthIn(min = 22.dp).padding(top = 3.dp))
            Column(Modifier.weight(1f)) {
                if (sense.definition.isNotEmpty()) Text(sense.definition.replaceFirstChar { it.uppercaseChar() } + ".", style = Rhy.type.reading.copy(fontSize = 16.sp, lineHeight = 24.sp), color = p.ink)
                sense.example?.let { Text("“$it”", style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(top = 2.dp)) }
                if (sense.synonyms.isNotEmpty()) FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(s.xs)) {
                    sense.synonyms.forEach { w -> WordChip(w, onSynonym, onLookUp) }
                }
                if (sense.antonyms.isNotEmpty()) FlowRow(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(s.xs)) {
                    Text("Opposite", style = Rhy.type.meta, color = p.inkSoft, modifier = Modifier.align(Alignment.CenterVertically).padding(end = 4.dp))
                    sense.antonyms.forEach { w -> WordChip(w, onSynonym, onLookUp) }
                }
            }
        }
    }
    if (part.senses.size > SENSES_SHOWN) RhyTextButton(onClick = { all = !all }, contentColor = p.ink, modifier = Modifier.padding(start = 10.dp)) {
        Text(if (all) "Show fewer" else "Show all ${part.senses.size}")
    }
}

/**
 * A word in the thesaurus: a tap puts it in place of the selection (when there is one to replace),
 * else looks it up; "Look up" is offered to TalkBack (and as the tap's meaning without a selection).
 */
@Composable
private fun WordChip(w: String, onSynonym: ((String) -> Unit)?, onLookUp: (String) -> Unit) {
    RhyActionChip(
        onClick = { if (onSynonym != null) onSynonym(w) else onLookUp(w) },
        label = { Text(w) },
        onClickLabel = if (onSynonym != null) "Use “$w”" else "Look up $w",
        actions = if (onSynonym != null) listOf(CustomAccessibilityAction("Look up $w") { onLookUp(w); true }) else emptyList(),
    )
}

/**
 * The words to look up in a selection from [start] to [end] (end exclusive): without the spaces
 * and punctuation around them, or a possessive's 's, so a synonym takes the word's place and leaves
 * the rest ("harbour's," keeps its "'s,"). Null when nothing is left. A selection inside a word grows
 * to the whole word.
 */
fun lookUpRange(text: String, start: Int, end: Int): IntRange? {
    var a = start.coerceIn(0, text.length); var b = end.coerceIn(a, text.length)
    // Only an edge inside a word grows (to that word's end).
    if (a < b && text[a].isLetterOrDigit()) while (a > 0 && text[a - 1].isLetterOrDigit()) a--
    if (a < b && text[b - 1].isLetterOrDigit()) while (b < text.length && text[b].isLetterOrDigit()) b++
    while (a < b && !text[a].isLetterOrDigit()) a++
    while (b > a && !text[b - 1].isLetterOrDigit()) b--
    if (b - a >= 3 && text[b - 1].lowercaseChar() == 's' && (text[b - 2] == '\'' || text[b - 2] == '’')) b -= 2
    return if (a < b) a until b else null
}
