@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.RhyInkDots
import com.daffyderp.rhylotic.core.designsystem.RhyButton
import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhyScaffold
import com.daffyderp.rhylotic.core.designsystem.RhySecondaryButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.designsystem.RhyTopBar
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.daffyderp.rhylotic.core.data.CaptureRepository
import com.daffyderp.rhylotic.core.data.Captured
import com.daffyderp.rhylotic.core.designsystem.Rhy
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.model.TaskLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/** Something shared into Rhylotic from another app, waiting for the capture screen. */
data class SharedContent(val text: String = "", val subject: String? = null, val uris: List<Uri> = emptyList())

/** Holds a share until the capture screen picks it up (the activity hands it over). */
object ShareInbox {
    @Volatile var pending: SharedContent? = null
    fun take(): SharedContent? = pending.also { pending = null }
}

/** One item shown under the capture box. */
data class CaptureItemUi(val name: String, val mime: String, val durationMs: Long? = null)

class CaptureActions(
    val onCancel: () -> Unit = {},
    val onText: (String) -> Unit = {},
    val onAsTask: (Boolean) -> Unit = {},
    val onTakePhoto: () -> Unit = {},
    val onPickPhoto: () -> Unit = {},
    val onRecord: () -> Unit = {},
    val onScanText: () -> Unit = {},
    val onScanCode: () -> Unit = {},
    val onRemove: (Int) -> Unit = {},
    val onSave: () -> Unit = {},
)

/** How the capture screen opens: plain, or straight into the camera or a recording (from the widget). */
enum class CaptureStart { TYPE, PHOTO, VOICE }

@Composable
fun CaptureScreen(start: CaptureStart, onDone: (noteId: String?) -> Unit, onCancel: () -> Unit) {
    val data = dataContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    var text by rememberSaveable { mutableStateOf("") }
    var subject by rememberSaveable { mutableStateOf<String?>(null) }
    var asTask by rememberSaveable { mutableStateOf(false) }
    val items = remember { mutableStateListOf<Captured>() }
    var recorder by remember { mutableStateOf<VoiceRecorder?>(null) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var message by remember { mutableStateOf<String?>(null) }
    var scanning by remember { mutableStateOf<String?>(null) }

    // A share from another app fills the box once.
    LaunchedEffect(Unit) {
        ShareInbox.take()?.let { s ->
            text = s.text; subject = s.subject
            for (u in s.uris) withContext(Dispatchers.IO) { readUri(context, u) }?.let { items += it } ?: run { message = "One shared item couldn't be read." }
        }
    }
    val photoFile = remember { File(context.cacheDir, "exports/capture-photo.jpg") }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok && photoFile.length() > 0) items += Captured("Photo ${items.count { it.mime.startsWith("image/") } + 1}.jpg", "image/jpeg", photoFile.readBytes())
    }
    // Scans take their own photo; the picture itself isn't kept, only what was read from it.
    val scanFile = remember { File(context.cacheDir, "exports/capture-scan.jpg") }
    var scanKind by rememberSaveable { mutableStateOf("text") }
    /** A photo taken while the reader wasn't ready, waiting for "Try again". */
    var scanPending by rememberSaveable { mutableStateOf(false) }
    // Installed from GitHub, Play services won't have fetched the readers at install: ask now, quietly.
    LaunchedEffect(Unit) { Scanner.prepare(context) }
    fun readScan() {
        val uri = Uri.fromFile(scanFile)
        scanning = if (scanKind == "text") "Reading the text…" else "Looking for codes…"
        scope.launch {
            val found = runCatching {
                if (scanKind == "text") Scanner.text(context, uri) else Scanner.codes(context, uri).joinToString("\n")
            }.getOrElse { e ->
                // The reader lives in Google Play services: say plainly when it is missing or still downloading.
                // The photo is kept, so "Try again" reads it once the reader is ready; no retaking it.
                if (e is Scanner.Unavailable) { scanning = null; scanPending = true; message = e.message; return@launch }
                ""
            }
            scanning = null
            scanFile.delete()
            scanPending = false
            if (found.isBlank()) message = if (scanKind == "text") "No text found in that photo. Try closer, with more light." else "No barcode or QR code found. Fill the frame with it and hold steady."
            else { message = null; text = if (text.isBlank()) found else text.trimEnd() + "\n\n" + found }
        }
    }
    val takeScan = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (!ok || scanFile.length() == 0L) return@rememberLauncherForActivityResult
        readScan()
    }
    fun scan(kind: String) {
        scanKind = kind
        scanFile.parentFile?.mkdirs()
        takeScan.launch(FileProvider.getUriForFile(context, context.packageName + ".files", scanFile))
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        scope.launch { for (u in uris) withContext(Dispatchers.IO) { readUri(context, u) }?.let { items += it } }
    }
    fun startRecording() {
        val r = VoiceRecorder(context, File(context.cacheDir, "exports/voice-${System.currentTimeMillis()}.m4a"))
        if (r.start()) { recorder = r; elapsed = 0 } else message = "Recording couldn't start. Is another app using the microphone?"
    }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else message = "Voice notes need the microphone. You can allow it in the phone's settings."
    }
    fun toggleRecording() {
        val r = recorder
        if (r != null) {
            recorder = null
            r.stop()?.let { (bytes, ms) -> items += Captured("Voice note.m4a", "audio/mp4", bytes, ms) } ?: run { message = "That recording was too short to keep." }
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRecording()
        else askMic.launch(Manifest.permission.RECORD_AUDIO)
    }
    fun launchCamera() {
        photoFile.parentFile?.mkdirs()
        takePhoto.launch(FileProvider.getUriForFile(context, context.packageName + ".files", photoFile))
    }
    LaunchedEffect(start) {
        when (start) { CaptureStart.PHOTO -> launchCamera(); CaptureStart.VOICE -> toggleRecording(); CaptureStart.TYPE -> Unit }
    }
    LaunchedEffect(recorder) { while (recorder != null) { delay(250); elapsed = recorder?.elapsedMs() ?: elapsed } }
    DisposableEffect(Unit) { onDispose { recorder?.stop() } }

    CaptureContent(
        text = text, asTask = asTask,
        items = items.map { CaptureItemUi(it.name, it.mime, it.durationMs) },
        recordingMs = if (recorder != null) elapsed else null,
        message = message,
        busy = scanning,
        onRetryScan = if (scanPending && scanning == null && scanFile.length() > 0L) ({ message = null; readScan() }) else null,
        actions = CaptureActions(
            onCancel = onCancel, onText = { text = it }, onAsTask = { asTask = it },
            onTakePhoto = ::launchCamera,
            onPickPhoto = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onRecord = ::toggleRecording,
            onScanText = { scan("text") },
            onScanCode = { scan("code") },
            onRemove = { i -> if (i in items.indices) items.removeAt(i) },
            onSave = {
                recorder?.let { r -> recorder = null; r.stop()?.let { (b, ms) -> items += Captured("Voice note.m4a", "audio/mp4", b, ms) } }
                scope.launch {
                    if (asTask) { data.capture.saveTask(text, TaskLine.When(LocalDate.now(), null)); onDone(null) }
                    else onDone(data.capture.saveNote(text, subject, items.toList()))
                }
            },
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaptureContent(text: String, asTask: Boolean, items: List<CaptureItemUi>, recordingMs: Long?, message: String?, actions: CaptureActions, busy: String? = null, onRetryScan: (() -> Unit)? = null) {
    val s = Rhy.spacing
    val canSave = text.isNotBlank() || (!asTask && (items.isNotEmpty() || recordingMs != null))
    RhyScaffold(
        topBar = {
            RhyTopBar(
                title = { Text("Capture") },
                navigationIcon = { IconButton(onClick = actions.onCancel) { Icon(RhyIcons.Close, contentDescription = "Discard and close") } },
                actions = { com.daffyderp.rhylotic.core.designsystem.RhyBarAction(if (asTask) "Add task" else "Save", onClick = actions.onSave, enabled = canSave, filled = true, modifier = Modifier.padding(end = s.sm)) },
)
        },
) { padding ->
        // Scrolls: at large text the sheet, the stop button and its note can outgrow a small phone,
        // and a column that can't scroll squeezes the last of them (the timer was cut off at 2.0x).
        Column(Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = s.gutter, vertical = s.xs), verticalArrangement = Arrangement.spacedBy(s.md)) {
            // A flow row: at large text the two chips stack rather than wrap inside their pills.
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
                RhyChip(!asTask, { actions.onAsTask(false) }, label = { Text("New note", maxLines = 1, softWrap = false) }, modifier = Modifier.heightIn(min = 48.dp))
                RhyChip(asTask, { actions.onAsTask(true) }, label = { Text("Task for today", maxLines = 1, softWrap = false) }, modifier = Modifier.heightIn(min = 48.dp))
            }
            RuledSheet(
                text, actions.onText,
                placeholder = if (asTask) "What needs doing?" else "First line is the title",
                // About the same height on screen at any text size: fewer, larger lines as the text grows.
                lines = sheetLines(if (asTask) 2 else 7, androidx.compose.ui.platform.LocalDensity.current.fontScale),
            )
            if (!asTask) {
                if (recordingMs != null) {
                    // While recording, one big obvious way to stop.
                    // On Paper a red button; on the dark themes the danger wash with danger text, so it is
                    // still the one red thing without a pastel slab outshouting the page.
                    val pal = Rhy.palette
                    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.5f
                    RhyButton(
                        onClick = actions.onRecord,
                        color = if (pal.dark) pal.dangerWash else MaterialTheme.colorScheme.error,
                        contentColor = if (pal.dark) pal.danger else MaterialTheme.colorScheme.onError,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("capture-stop"),
) {
                        Icon(RhyIcons.Stop, null, Modifier.size(20.dp)); Spacer(Modifier.size(s.sm))
                        // The label on one side, the timer in its own slot at the other, in tabular
                        // figures so it doesn't jitter; at large text the label is just "Stop".
                        Text(if (large) "Stop" else "Stop recording", maxLines = 1, softWrap = false, modifier = Modifier.weight(1f).testTag("capture-stop-label"))
                        Text(
                            CaptureRepository.duration(recordingMs),
                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum, lnum"),
                            maxLines = 1, softWrap = false,
                            modifier = Modifier.padding(start = s.sm).testTag("capture-stop-timer").semantics { contentDescription = "Recording for ${CaptureRepository.duration(recordingMs)}" },
                        )
                    }
                    Text(
                        "Recording. Stop keeps it; Save also keeps it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                } else androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
                    // A flow row: equal widths when they fit, wrapping at large text sizes instead of clipping.
                    for ((icon, label, action) in listOf(
                        Triple(RhyIcons.Camera, "Camera", actions.onTakePhoto),
                        Triple(RhyIcons.Image, "Photos", actions.onPickPhoto),
                        Triple(RhyIcons.Mic, "Voice", actions.onRecord),
                    )) RhySecondaryButton(onClick = action, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.size(s.xs)); Text(label, maxLines = 1)
                    }
                }
                if (recordingMs == null) androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                    for ((icon, label, action) in listOf(
                        Triple(RhyIcons.Scan, "Scan\u00A0text", actions.onScanText), // no-break: whole words, so the row wraps instead of cutting
                        Triple(RhyIcons.QrScan, "Scan\u00A0code", actions.onScanCode),
                    )) RhyTextButton(onClick = action, enabled = busy == null, modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentColor = Rhy.palette.ink) {
                        Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.size(s.xs)); Text(label, maxLines = 1)
                    }
                }
                busy?.let { Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    RhyInkDots(); Spacer(Modifier.size(s.sm))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
                if (items.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                    items.forEachIndexed { i, it ->
                        val label = when {
                            it.mime.startsWith("audio/") -> "Voice note " + (it.durationMs?.let(CaptureRepository::duration) ?: "")
                            else -> it.name
                        }
                        RhyChip(
                            selected = false, onClick = { actions.onRemove(i) },
                            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(when { it.mime.startsWith("image/") -> RhyIcons.Image; it.mime.startsWith("audio/") -> RhyIcons.Mic; else -> RhyIcons.Attach }, null, Modifier.size(18.dp)) },
                            trailingIcon = { Icon(RhyIcons.Close, contentDescription = "Remove $label", modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.heightIn(min = 48.dp),
)
                    }
                }
            } else if (items.isNotEmpty()) {
                Text("Attachments stay out of tasks. Switch to New note to keep them.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            if (onRetryScan != null) com.daffyderp.rhylotic.core.designsystem.RhySecondaryButton(onClick = onRetryScan, modifier = Modifier.heightIn(min = 48.dp)) { Text("Try again with the same photo") }
        }
    }
}

/** Reads a shared or picked item into memory, with its display name and type. */
private fun readUri(context: Context, uri: Uri): Captured? = runCatching {
    val cr = context.contentResolver
    val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: uri.lastPathSegment ?: "Shared file"
    val mime = cr.getType(uri) ?: "application/octet-stream"
    val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: return null
    Captured(name, mime, bytes)
}.getOrNull()

/** AAC voice notes through MediaRecorder, kept small (mono, 64 kbit/s). */
internal class VoiceRecorder(private val context: Context, private val file: File) {
    private var rec: MediaRecorder? = null
    private var startedAt = 0L
    fun start(): Boolean = runCatching {
        file.parentFile?.mkdirs()
        @Suppress("DEPRECATION")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioChannels(1); r.setAudioEncodingBitRate(64_000); r.setAudioSamplingRate(44_100)
        r.setOutputFile(file.path)
        r.prepare(); r.start()
        rec = r; startedAt = System.currentTimeMillis()
        true
    }.getOrDefault(false)
    fun elapsedMs() = System.currentTimeMillis() - startedAt
    /** Stops and returns the bytes and length, or null if it was under a second or failed. */
    fun stop(): Pair<ByteArray, Long>? {
        val r = rec ?: return null
        rec = null
        val ms = elapsedMs()
        val ok = runCatching { r.stop() }.isSuccess
        r.release()
        return if (ok && ms >= 1000 && file.length() > 0) (file.readBytes() to ms).also { file.delete() } else null.also { file.delete() }
    }
}


/**
 * A sheet of ruled paper to write on: a raised page, faint rules at the reading line height and
 * a margin rule in the accent, like a good notebook. The first line, the title, sits a little larger.
 */
/** The capture sheet's least lines at [fontScale]: [lines] at normal text, fewer (never under 2) as the text grows, so the sheet keeps its height on screen. */
internal fun sheetLines(lines: Int, fontScale: Float): Int = if (fontScale <= 1f) lines else maxOf(2, kotlin.math.round(lines / fontScale).toInt())

@Composable
private fun RuledSheet(text: String, onText: (String) -> Unit, placeholder: String, lines: Int) {
    val p = Rhy.palette
    val style = Rhy.type.reading.copy(color = p.ink)
    val lineH = with(androidx.compose.ui.platform.LocalDensity.current) { style.lineHeight.toPx() }
    androidx.compose.foundation.text.BasicTextField(
        value = text, onValueChange = onText,
        textStyle = style,
        cursorBrush = androidx.compose.ui.graphics.SolidColor(p.accent),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        minLines = lines,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = placeholder },
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth()
                    .raisedSurface(p, com.daffyderp.rhylotic.core.designsystem.RhyShapes.card)
                    .clip(com.daffyderp.rhylotic.core.designsystem.RhyShapes.card)
                    .drawBehind {
                        val top = 18.dp.toPx()
                        var y = top + lineH
                        while (y < size.height - 8.dp.toPx()) {
                            drawLine(p.inkFaint.copy(alpha = 0.22f), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), strokeWidth = 1f)
                            y += lineH
                        }
                        drawLine(p.accent.copy(alpha = 0.35f), androidx.compose.ui.geometry.Offset(36.dp.toPx(), 0f), androidx.compose.ui.geometry.Offset(36.dp.toPx(), size.height), strokeWidth = 1.2f)
                    }
                    .padding(start = 48.dp, end = 18.dp, top = 18.dp + 4.dp, bottom = 14.dp),
            ) {
                if (text.isEmpty()) Text(placeholder, style = Rhy.type.caption.copy(fontSize = style.fontSize, lineHeight = style.lineHeight), color = p.inkSoft) // the field's only label: inkSoft, 4.5:1
                inner()
            }
        },
    )
}
