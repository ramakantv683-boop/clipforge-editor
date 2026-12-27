package com.clipforge.editor

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// InShot jaisi Music screen: video se audio nikaalna, phone se gaana laana, apni library

private val musicBg = Color(0xFF282828)
private val musicCard = Color(0xFF333333)
private val musicDim = Color(0xFF8E8E93)

private fun libraryDir(context: Context): File = File(context.filesDir, "mymusic").also { it.mkdirs() }

private fun libraryFiles(context: Context): List<File> =
    libraryDir(context).listFiles()?.filter { it.isFile && it.length() > 0 && !it.name.startsWith(".") }
        ?.sortedByDescending { it.lastModified() } ?: emptyList()

private fun displayName(context: Context, uri: Uri): String {
    var name = "Audio"
    try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) name = c.getString(0) ?: name
        }
    } catch (e: Exception) {
    }
    return name
}

private fun freeFile(context: Context, rawName: String, ext: String): File {
    val base = rawName.substringBeforeLast('.').replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().take(60)
        .ifEmpty { "Audio" }
    var file = File(libraryDir(context), "$base.$ext")
    var n = 2
    while (file.exists()) {
        file = File(libraryDir(context), "$base $n.$ext")
        n++
    }
    return file
}

private fun importAudio(context: Context, uri: Uri): File? = try {
    val name = displayName(context, uri)
    val ext = name.substringAfterLast('.', "m4a").lowercase().take(5)
    val out = freeFile(context, name, ext)
    context.contentResolver.openInputStream(uri)?.use { input ->
        out.outputStream().use { output -> input.copyTo(output) }
    }
    if (out.exists() && out.length() > 0) out else null
} catch (e: Exception) {
    null
}

private fun hasAudio(context: Context, uri: Uri): Boolean {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(context, uri)
        r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
    } catch (e: Exception) {
        false
    } finally {
        r.release()
    }
}

private fun durationMs(file: File): Long {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(file.absolutePath)
        r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    } catch (e: Exception) {
        0L
    } finally {
        r.release()
    }
}

private fun lengthText(file: File): String {
    val s = (durationMs(file) + 500L) / 1000L
    return (s / 60L).toString() + ":" + (s % 60L).toString().padStart(2, '0')
}

// video ka sirf audio nikaal kar m4a file banata hai (main thread se chalana)
@androidx.annotation.OptIn(UnstableApi::class)
private fun startExtract(context: Context, uri: Uri, out: File, done: (Boolean) -> Unit): Transformer {
    val transformer = Transformer.Builder(context)
        .setAudioMimeType(MimeTypes.AUDIO_AAC)
        .addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                done(true)
            }

            override fun onError(
                composition: Composition,
                exportResult: ExportResult,
                exportException: ExportException
            ) {
                done(false)
            }
        })
        .build()
    val item = EditedMediaItem.Builder(MediaItem.fromUri(uri)).setRemoveVideo(true).build()
    transformer.start(item, out.absolutePath)
    return transformer
}

// library ka gaana project ke andar copy karta hai: (file naam, dikhne wala naam)
private fun addToProject(projectDir: File, source: File): Pair<String, String>? = try {
    val dir = File(projectDir, "audio")
    dir.mkdirs()
    val out = File(dir, UUID.randomUUID().toString() + "." + source.extension)
    source.copyTo(out)
    Pair(out.name, source.nameWithoutExtension)
} catch (e: Exception) {
    null
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun MusicScreen(
    projectDir: File,
    onUse: (String, String) -> Unit,
    onClose: () -> Unit,
    onClip: ((AudioClip) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("Featured") }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var files by remember { mutableStateOf(libraryFiles(context)) }
    var busy by remember { mutableStateOf(false) }
    var playingPath by remember { mutableStateOf("") }
    val player = remember { ExoPlayer.Builder(context).build() }
    val running = remember { arrayOfNulls<Transformer>(1) }
    val partFile = remember { arrayOfNulls<File>(1) }
    // chuna hua video jiska "Extract audio" screen khula hai
    var trimming by remember { mutableStateOf<Pair<Uri, String>?>(null) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) playingPath = ""
            }
        }
        player.addListener(listener)
        onDispose {
            if (partFile[0] != null) {
                running[0]?.cancel()
                partFile[0]?.delete()
            }
            player.release()
        }
    }

    // audio ko m4a banata hai, phir then(file)
    fun extract(uri: Uri, target: File, then: (File) -> Unit) {
        val part = File(libraryDir(context), ".part.m4a")
        part.delete()
        partFile[0] = part
        busy = true
        fun failed() {
            partFile[0] = null
            busy = false
            part.delete()
            toast("Audio nahi nikal paya")
        }
        try {
            running[0] = startExtract(context, uri, part) { ok ->
                if (ok && part.renameTo(target)) {
                    partFile[0] = null
                    busy = false
                    then(target)
                } else {
                    failed()
                }
            }
        } catch (e: Exception) {
            failed()
        }
    }

    // file ko project mein copy karke timeline ki patti banata hai
    fun sendClip(file: File, name: String, inMs: Long, outMs: Long, srcMs: Long, deleteAfter: Boolean) {
        val send = onClip ?: return
        busy = true
        scope.launch {
            val clip = withContext(Dispatchers.IO) {
                val res = addToProject(projectDir, file)
                if (deleteAfter) file.delete()
                if (res == null) {
                    null
                } else {
                    val source = File(File(projectDir, "audio"), res.first)
                    val full = if (srcMs > 0L) srcMs else durationMs(source)
                    if (full <= 0L) null
                    else AudioClip(
                        id = UUID.randomUUID().toString(),
                        file = res.first,
                        name = name,
                        startMs = 0L,
                        inMs = inMs,
                        outMs = if (outMs > 0L) outMs else full,
                        srcMs = full
                    )
                }
            }
            busy = false
            if (clip == null) toast("Gaana add nahi ho paya") else send(clip)
        }
    }

    val videoPick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && !busy) {
            busy = true
            scope.launch {
                val name = withContext(Dispatchers.IO) {
                    if (hasAudio(context, uri)) displayName(context, uri) else null
                }
                busy = false
                if (name == null) {
                    toast("Is video mein audio nahi hai")
                } else if (onClip != null) {
                    player.stop()
                    playingPath = ""
                    trimming = Pair(uri, name)
                } else {
                    extract(uri, freeFile(context, name, "m4a")) { file ->
                        files = libraryFiles(context)
                        tab = "My Music"
                        toast("Audio nikal gaya: " + file.nameWithoutExtension)
                    }
                }
            }
        }
    }

    val audioPick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val file = withContext(Dispatchers.IO) { importAudio(context, uri) }
                if (file == null) {
                    toast("Ye audio file add nahi ho payi")
                } else {
                    files = libraryFiles(context)
                    tab = "My Music"
                }
            }
        }
    }

    fun preview(file: File) {
        if (playingPath == file.absolutePath) {
            player.stop()
            playingPath = ""
        } else {
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            player.prepare()
            player.play()
            playingPath = file.absolutePath
        }
    }

    fun use(file: File) {
        player.stop()
        if (onClip != null) {
            sendClip(file, file.nameWithoutExtension, 0L, 0L, 0L, false)
            return
        }
        scope.launch {
            val res = withContext(Dispatchers.IO) { addToProject(projectDir, file) }
            if (res == null) {
                toast("Gaana add nahi ho paya")
            } else {
                onUse(res.first, res.second)
            }
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(musicBg).padding(top = 12.dp)) {
            // upar: back, tabs, search
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "←", color = Color.White, fontSize = 26.sp,
                    modifier = Modifier.clickable { onClose() }.padding(horizontal = 10.dp, vertical = 6.dp)
                )
                for (name in listOf("Featured", "My Music", "Effects")) {
                    Column(
                        Modifier.weight(1f).clickable { tab = name }.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Spacer(Modifier.height(10.dp))
                        Box(
                            Modifier.fillMaxWidth(0.9f).height(2.dp)
                                .background(if (tab == name) Color.White else Color.Transparent)
                        )
                    }
                }
                Canvas(
                    Modifier.clickable {
                        searching = !searching
                        if (!searching) query = "" else tab = "My Music"
                    }.padding(horizontal = 10.dp, vertical = 6.dp).size(20.dp)
                ) {
                    val w = size.width
                    drawCircle(Color.White, w * 0.32f, Offset(w * 0.4f, w * 0.4f), style = Stroke(w * 0.12f))
                    drawLine(Color.White, Offset(w * 0.64f, w * 0.64f), Offset(w * 0.93f, w * 0.93f), w * 0.14f, StrokeCap.Round)
                }
            }

            if (searching) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                    cursorBrush = SolidColor(Theme.accent),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(8.dp)).background(musicCard).padding(12.dp),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text("Gaane ka naam likho…", color = musicDim, fontSize = 14.sp)
                        inner()
                    }
                )
            }

            if (tab != "Effects") {
                // Extract audio from video + phone se import
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(8.dp)).background(musicCard)
                            .clickable { if (!busy) videoPick.launch("video/*") }.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (busy) "Audio nikal raha hai…" else "Extract audio from video",
                            color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (busy) {
                            CircularProgressIndicator(Modifier.size(22.dp), color = Theme.accent, strokeWidth = 2.dp)
                        } else {
                            Canvas(Modifier.size(24.dp, 18.dp)) {
                                val w = size.width
                                val h = size.height
                                drawRoundRect(Color.White, size = size, cornerRadius = CornerRadius(w * 0.14f), style = Stroke(w * 0.08f))
                                val p = Path()
                                p.moveTo(w * 0.4f, h * 0.28f)
                                p.lineTo(w * 0.68f, h * 0.5f)
                                p.lineTo(w * 0.4f, h * 0.72f)
                                p.close()
                                drawPath(p, Color.White)
                            }
                        }
                    }
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(musicCard)
                            .clickable { audioPick.launch("audio/*") },
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(Modifier.size(20.dp)) {
                            val w = size.width
                            val t = w * 0.1f
                            val box = Path()
                            box.moveTo(w * 0.45f, w * 0.05f)
                            box.lineTo(w * 0.05f, w * 0.05f)
                            box.lineTo(w * 0.05f, w * 0.95f)
                            box.lineTo(w * 0.95f, w * 0.95f)
                            box.lineTo(w * 0.95f, w * 0.55f)
                            drawPath(box, Color.White, style = Stroke(t, cap = StrokeCap.Round))
                            drawLine(Color.White, Offset(w * 0.92f, w * 0.08f), Offset(w * 0.42f, w * 0.58f), t, StrokeCap.Round)
                            drawRect(Color.White, Offset(w * 0.38f, w * 0.28f), Size(t, w * 0.34f))
                            drawRect(Color.White, Offset(w * 0.38f, w * 0.52f), Size(w * 0.34f, t))
                        }
                    }
                }

                val words = query.trim().lowercase()
                val shown = if (tab == "Featured") files.take(5)
                else files.filter { it.name.lowercase().contains(words) }

                Text(
                    if (tab == "Featured") "Recent" else "My Music (" + shown.size + ")",
                    color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )

                if (shown.isEmpty()) {
                    Text(
                        "Abhi koi gaana nahi hai. Kisi video se audio nikaalo ya phone se gaana laao.",
                        color = musicDim, fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }

                LazyColumn(Modifier.weight(1f)) {
                    items(shown, key = { it.absolutePath }) { file ->
                        val playing = playingPath == file.absolutePath
                        val length = remember(file.absolutePath) { lengthText(file) }
                        val hue = (file.name.hashCode() and 0x7fffffff) % 360
                        Row(
                            Modifier.fillMaxWidth().clickable { preview(file) }.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)).background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color.hsv(hue.toFloat(), 0.65f, 0.9f),
                                            Color.hsv((hue + 70) % 360f, 0.7f, 0.45f)
                                        )
                                    )
                                ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(if (playing) "⏸" else "♪", color = Color.White, fontSize = 22.sp)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    file.nameWithoutExtension, color = if (playing) Theme.accent else Color.White,
                                    fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(length, color = musicDim, fontSize = 12.sp)
                            }
                            if (tab == "My Music") {
                                Text(
                                    "🗑", fontSize = 16.sp,
                                    modifier = Modifier.clickable {
                                        if (playing) {
                                            player.stop()
                                            playingPath = ""
                                        }
                                        file.delete()
                                        files = libraryFiles(context)
                                    }.padding(horizontal = 8.dp, vertical = 8.dp)
                                )
                            }
                            Text(
                                "Use", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(Theme.accent)
                                    .clickable { use(file) }.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            } else {
                Text(
                    "Sound effects agle step mein aayenge.",
                    color = musicDim, fontSize = 14.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(40.dp)
                )
            }
        }
    }

    val pick = trimming
    if (pick != null) {
        AudioTrimScreen(
            source = pick.first,
            title = "Extract audio",
            isVideo = true,
            startIn = 0L,
            startOut = 0L,
            showSave = true,
            onCancel = { trimming = null },
            onDone = { inMs, outMs, srcMs, save ->
                trimming = null
                val name = pick.second.substringBeforeLast('.')
                // save na karna ho to library mein chhupi file, patti bante hi mit jaati hai
                val target = if (save) freeFile(context, pick.second, "m4a")
                else File(libraryDir(context), ".once.m4a").also { it.delete() }
                extract(pick.first, target) { file ->
                    sendClip(file, name, inMs, outMs, srcMs, !save)
                }
            }
        )
    }
}
