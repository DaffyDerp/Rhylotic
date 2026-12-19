@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.daffyderp.rhylotic.feature.notes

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.daffyderp.rhylotic.core.designsystem.rhyFilterChipColors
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
    val takeScan = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (!ok || scanFile.length() == 0L) return@rememberLauncherForActivityResult
        val uri = Uri.fromFile(scanFile)
        scanning = if (scanKind == "text") "Reading the text…" else "Looking for codes…"
        scope.launch {
            val found = runCatching {
                if (scanKind == "text") Scanner.text(context, uri) else Scanner.codes(context, uri).joinToString("\n")
            }.getOrElse { "" }
            scanning = null
            scanFile.delete()
            if (found.isBlank()) message = if (scanKind == "text") "No text found in that photo. Try closer, with more light." else "No barcode or QR code found. Fill the frame with it and hold steady."
            else { message = null; text = if (text.isBlank()) found else text.trimEnd() + "\n\n" + found }
        }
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
fun CaptureContent(text: String, asTask: Boolean, items: List<CaptureItemUi>, recordingMs: Long?, message: String?, actions: CaptureActions, busy: String? = null) {
    val s = Rhy.spacing
    val canSave = text.isNotBlank() || (!asTask && (items.isNotEmpty() || recordingMs != null))
    Scaffold(
        topBar = {
            TopAppBar(
                expandedHeight = com.daffyderp.rhylotic.core.designsystem.rhyBarHeight(),
                title = { Text("Capture") },
                navigationIcon = { IconButton(onClick = actions.onCancel) { Icon(Icons.Outlined.Close, contentDescription = "Discard and close") } },
                actions = { Button(onClick = actions.onSave, enabled = canSave, modifier = Modifier.padding(end = s.sm).heightIn(min = 48.dp)) { Text(if (asTask) "Add task" else "Save") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding().padding(horizontal = s.gutter), verticalArrangement = Arrangement.spacedBy(s.md)) {
            Row(horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                FilterChip(!asTask, { actions.onAsTask(false) }, label = { Text("New note") }, colors = rhyFilterChipColors(), modifier = Modifier.heightIn(min = 48.dp))
                FilterChip(asTask, { actions.onAsTask(true) }, label = { Text("Task for today") }, colors = rhyFilterChipColors(), modifier = Modifier.heightIn(min = 48.dp))
            }
            OutlinedTextField(
                text, actions.onText,
                placeholder = { Text(if (asTask) "What needs doing?" else "First line is the title") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                minLines = if (asTask) 1 else 6,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!asTask) {
                if (recordingMs != null) {
                    // While recording, one big obvious way to stop.
                    Button(
                        onClick = actions.onRecord,
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    ) {
                        Icon(Icons.Outlined.Stop, null, Modifier.size(20.dp)); Spacer(Modifier.size(s.sm))
                        Text("Stop recording  ${CaptureRepository.duration(recordingMs)}")
                    }
                    Text(
                        "Recording. Stop keeps it; Save also keeps it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                } else androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
                    // A flow row: equal widths when they fit, wrapping at large text sizes instead of clipping.
                    for ((icon, label, action) in listOf(
                        Triple(Icons.Outlined.PhotoCamera, "Camera", actions.onTakePhoto),
                        Triple(Icons.Outlined.Image, "Photos", actions.onPickPhoto),
                        Triple(Icons.Outlined.Mic, "Voice", actions.onRecord),
                    )) OutlinedButton(onClick = action, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.size(s.xs)); Text(label, maxLines = 1)
                    }
                }
                if (recordingMs == null) androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                    for ((icon, label, action) in listOf(
                        Triple(Icons.Outlined.DocumentScanner, "Scan text", actions.onScanText),
                        Triple(Icons.Outlined.QrCodeScanner, "Scan code", actions.onScanCode),
                    )) androidx.compose.material3.TextButton(onClick = action, enabled = busy == null, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.size(s.xs)); Text(label, maxLines = 1)
                    }
                }
                busy?.let { Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.size(s.sm))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
                if (items.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                    items.forEachIndexed { i, it ->
                        val label = when {
                            it.mime.startsWith("audio/") -> "Voice note " + (it.durationMs?.let(CaptureRepository::duration) ?: "")
                            else -> it.name
                        }
                        InputChip(
                            selected = false, onClick = { actions.onRemove(i) },
                            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(when { it.mime.startsWith("image/") -> Icons.Outlined.Image; it.mime.startsWith("audio/") -> Icons.Outlined.Mic; else -> Icons.Outlined.AttachFile }, null, Modifier.size(18.dp)) },
                            trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = "Remove $label", modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            } else if (items.isNotEmpty()) {
                Text("Attachments stay out of tasks. Switch to New note to keep them.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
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
private class VoiceRecorder(private val context: Context, private val file: File) {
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
