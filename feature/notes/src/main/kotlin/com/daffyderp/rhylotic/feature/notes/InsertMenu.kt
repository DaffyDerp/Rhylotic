package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons

/** What the Insert menu puts in a note. [keywords] help "/" find it by another name. */
enum class InsertItem(val label: String, val icon: ImageVector, val keywords: String, val group: Int) {
    IMAGE("Image", RhyIcons.Image, "picture photo gallery img", 0),
    CAMERA("Camera", RhyIcons.Camera, "photo take picture snap", 0),
    FILE("File", RhyIcons.File, "attachment attach pdf document", 0),
    AUDIO("Audio recording", RhyIcons.Mic, "voice record sound microphone", 0),
    SKETCH("Sketch", RhyIcons.Sketch, "drawing draw pen handwriting", 0),
    TABLE("Table", RhyIcons.Table, "grid rows columns", 1),
    CALLOUT("Callout", RhyIcons.Callout, "note tip warning box admonition", 1),
    TOGGLE("Toggle section", RhyIcons.Toggle, "collapsible fold details hide", 1),
    DIVIDER("Divider", RhyIcons.Divider, "rule line separator break hr", 1),
    MATH("Math", RhyIcons.Math, "latex equation formula tex", 1),
    LINK_CARD("Link card", RhyIcons.LinkCard, "bookmark url web page preview", 2),
    EMBED("Embed a note", RhyIcons.Embed, "transclude include note", 2),
    TEMPLATE("Template snippet", RhyIcons.Template, "template snippet boilerplate", 2),
    DATE("Today's date", RhyIcons.Calendar, "today date day", 2),
    ;

    companion object {
        /** The items whose name or other names have a word starting with each word of [query]; all for an empty query. */
        fun matching(query: String): List<InsertItem> {
            val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) return entries
            return entries.filter { item ->
                val names = (item.label.lowercase().replace("'", "") + " " + item.keywords).split(Regex("[\\s-]+"))
                words.all { w -> names.any { it.startsWith(w) } }
            }
        }
    }
}

/**
 * The Insert menu, in the dock above the format bar (in the window, never a dialog over the text):
 * opened by the + button or by typing "/" at the start of a line, when it filters as you type
 * ("/tab" leaves Table). A small-caps INSERT over the choices, each an icon and its name, two to a
 * row on a phone (one at large text); a close button; Esc, Back or deleting the "/" puts it away.
 */
@Composable
internal fun InsertMenu(
    items: List<InsertItem>,
    /** What was typed after "/", or null when opened with +. */
    query: String?,
    onPick: (InsertItem) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = Rhy.palette
    Column(modifier.readingColumn().testTag("insert-menu")) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (query.isNullOrEmpty()) "INSERT" else "INSERT · “$query”",
                style = Rhy.type.overline, color = p.inkSoft,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            IconButton(onClick = onClose) { Icon(RhyIcons.Close, contentDescription = "Close the Insert menu", tint = p.ink) }
        }
        if (items.isEmpty()) {
            Text(
                "Nothing to insert called “$query”. Keep typing, or delete the slash.",
                style = Rhy.type.caption, color = p.inkSoft,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            )
            return@Column
        }
        // Two to a row while each name holds its line; one at large text.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
            val cols = if (maxWidth / scale >= 300.dp) 2 else 1
            val scroll = rememberScrollState()
            Column(Modifier.fillMaxWidth().heightIn(max = 236.dp).verticalScroll(scroll).padding(horizontal = 6.dp, vertical = 2.dp)) {
                for (row in items.chunked(cols)) {
                    Row(Modifier.fillMaxWidth()) {
                        for (item in row) InsertRow(item, Modifier.weight(1f)) { onPick(item) }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            // More below: the foot fades into the dock's paper (as a scrolling row's end does).
            if (scroll.canScrollForward) Box(Modifier.matchParentSize(), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().height(28.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, p.page))).testTag("insert-menu-more"))
            }
        }
    }
}

@Composable
private fun InsertRow(item: InsertItem, modifier: Modifier, onClick: () -> Unit) {
    val p = Rhy.palette
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier.heightIn(min = 48.dp)
            .background(if (pressed) p.ink.copy(alpha = 0.08f) else Color.Transparent, com.daffyderp.rhylotic.core.designsystem.RhyShapes.small)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("insert-${item.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(item.icon, contentDescription = null, tint = p.ink, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(item.label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, lineHeight = 20.sp), color = p.ink)
    }
}

/** A title over a page of the Insert menu (a link card's address, the templates, a recording), with a way back. */
@Composable
internal fun InsertPageHeader(title: String, onBack: () -> Unit) {
    val p = Rhy.palette
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(RhyIcons.Back, contentDescription = "Back to the Insert menu", tint = p.ink) }
        Text(title.uppercase(), style = Rhy.type.overline, color = p.inkSoft, modifier = Modifier.weight(1f).semantics { heading() })
    }
}

/** Where `/` was typed at the start of a line: the line's start, and what follows the slash up to the cursor. */
data class SlashCommand(val lineStart: Int, val query: String)

/**
 * The slash command the cursor is typing, or null: the line holds only `/` and up to 24 letters
 * or spaces before the cursor. Reads back from the cursor to the line's start only, so it costs
 * the same on every keystroke however long the note is.
 */
fun slashCommand(e: Edit): SlashCommand? {
    if (e.start != e.end) return null
    val c = e.start.coerceIn(0, e.text.length)
    var i = c - 1
    val stop = maxOf(-1, c - 27)
    while (i > stop) {
        val ch = e.text[i]
        if (ch == '/') {
            val atLineStart = i == 0 || e.text[i - 1] == '\n'
            return if (atLineStart) SlashCommand(i, e.text.substring(i + 1, c)) else null
        }
        if (ch == '\n' || !(ch.isLetter() || ch == ' ' || ch == '\'')) return null
        i--
    }
    return null
}

/** Which page of the Insert menu shows. */
enum class InsertPage { MENU, LINK, TEMPLATES, RECORD }

/** What the system picker is asked for. */
enum class PickKind { IMAGE, CAMERA, FILE }

/** A sketch being drawn: its strokes (null for a new one) and the picture it was opened from. */
data class SketchTarget(val sketch: com.daffyderp.rhylotic.core.model.Sketch?, val pictureId: String?)

/** Read's sketch pictures open their sheet through this (the note's editor provides it). */
val LocalSketchOpener = androidx.compose.runtime.staticCompositionLocalOf<((String) -> Unit)?> { null }

/** The Markdown each kind of attachment is written as (as Capture writes them). */
object InsertMarkdown {
    /** A picture on its own line (`![](att:id)`), any other file as a link to open it. */
    fun attachment(kind: PickKind, name: String, mime: String, id: String): String =
        if (kind != PickKind.FILE || mime.startsWith("image/")) picture(id) else "[📎 ${name.replace("[", "(").replace("]", ")")}](att:$id)"

    fun picture(id: String): String = "![](att:$id)"

    fun recording(id: String, ms: Long): String {
        val sec = (ms / 1000).toInt()
        return "[🎙 Voice recording, ${sec / 60}:${(sec % 60).toString().padStart(2, '0')}](att:$id)"
    }
}

/** The link card's page: the address, then Add card (the page's title and description are fetched once). */
@Composable
internal fun LinkCardSlip(onBack: () -> Unit, onAdd: (url: String, done: () -> Unit) -> Unit) {
    val p = Rhy.palette
    var typed by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
    var busy by remember { androidx.compose.runtime.mutableStateOf(false) }
    val url = LinkPreview.normalise(typed)
    Column(Modifier.readingColumn().testTag("link-card-slip")) {
        InsertPageHeader("Link card", onBack)
        com.daffyderp.rhylotic.core.designsystem.RhyTextField(
            value = typed, onValueChange = { typed = it },
            singleLine = true,
            label = { Text("WEB ADDRESS") },
            placeholder = { Text("example.com/page", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (url != null && !busy) { busy = true; onAdd(url) { busy = false } } }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (busy) "Reading the page…" else "The page's title and description go on the card; offline, its address does.",
                style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.weight(1f).padding(start = 4.dp, end = 8.dp),
            )
            com.daffyderp.rhylotic.core.designsystem.RhyButton(
                onClick = { if (url != null && !busy) { busy = true; onAdd(url) { busy = false } } },
                enabled = url != null && !busy, compact = true,
            ) { Text("Add card", maxLines = 1, softWrap = false) }
        }
    }
}

/** The templates a snippet can come from, each by name; tapping one puts its text in at the cursor. */
@Composable
internal fun TemplateSnippets(
    load: suspend () -> List<com.daffyderp.rhylotic.core.model.NoteTemplate>,
    onBack: () -> Unit,
    onPick: (com.daffyderp.rhylotic.core.model.NoteTemplate) -> Unit,
) {
    val p = Rhy.palette
    val templates by androidx.compose.runtime.produceState<List<com.daffyderp.rhylotic.core.model.NoteTemplate>?>(null) { value = load() }
    Column(Modifier.readingColumn().testTag("template-snippets")) {
        InsertPageHeader("Template snippet", onBack)
        val list = templates
        when {
            list == null -> Text("Finding templates…", style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(16.dp))
            list.isEmpty() -> Text("No templates yet. Save a note as a template from its menu.", style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(16.dp))
            else -> Column(Modifier.fillMaxWidth().heightIn(max = 236.dp).verticalScroll(rememberScrollState())) {
                for (t in list) com.daffyderp.rhylotic.core.designsystem.RhyMenuItem(
                    t.name, onClick = { onPick(t) },
                    leading = { Icon(RhyIcons.Template, contentDescription = null, modifier = Modifier.size(20.dp)) },
                    trailing = t.category.takeIf { it.isNotBlank() }?.uppercase(),
                )
            }
        }
    }
}

/**
 * Recording a voice note into the text: asks for the microphone the first time, then records
 * (the time running in tabular figures) until Stop, which puts it in as a playable link; Cancel
 * throws it away. A recording under a second is not kept.
 */
@Composable
internal fun RecordingSlip(onCancel: () -> Unit, onDone: (ByteArray, Long) -> Unit) {
    val p = Rhy.palette
    val context = androidx.compose.ui.platform.LocalContext.current
    var recorder by remember { androidx.compose.runtime.mutableStateOf<VoiceRecorder?>(null) }
    var elapsed by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var message by remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    fun start() {
        val r = VoiceRecorder(context, java.io.File(context.cacheDir, "exports/insert-voice-${System.currentTimeMillis()}.m4a"))
        if (r.start()) { recorder = r; elapsed = 0; message = null } else message = "Recording couldn't start. Is another app using the microphone?"
    }
    val askMic = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else message = "Recording needs the microphone. You can allow it in the phone's settings."
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) start()
        else runCatching { askMic.launch(android.Manifest.permission.RECORD_AUDIO) }
    }
    androidx.compose.runtime.LaunchedEffect(recorder) { while (recorder != null) { kotlinx.coroutines.delay(250); elapsed = recorder?.elapsedMs() ?: elapsed } }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { recorder?.stop() } }
    Column(Modifier.readingColumn().testTag("recording-slip")) {
        InsertPageHeader("Audio recording", onCancel)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val sec = (elapsed / 1000).toInt()
            Text(
                message ?: if (recorder != null) "Recording  ${sec / 60}:${(sec % 60).toString().padStart(2, '0')}" else "Waiting for the microphone…",
                style = if (message != null) Rhy.type.caption else Rhy.type.figures, color = if (message != null) p.inkSoft else p.ink,
                modifier = Modifier.weight(1f).padding(end = 8.dp).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
            )
            com.daffyderp.rhylotic.core.designsystem.RhyTextButton(onClick = { recorder?.stop(); recorder = null; onCancel() }, contentColor = p.ink) { Text("Cancel") }
            com.daffyderp.rhylotic.core.designsystem.RhyButton(
                onClick = {
                    val r = recorder ?: return@RhyButton
                    recorder = null
                    val got = r.stop()
                    if (got == null) message = "That recording was too short to keep." else onDone(got.first, got.second)
                },
                enabled = recorder != null, compact = true,
            ) { Icon(RhyIcons.Stop, contentDescription = null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Stop", maxLines = 1) }
        }
    }
}
