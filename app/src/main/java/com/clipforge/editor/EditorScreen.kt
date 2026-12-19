package com.clipforge.editor

import android.graphics.BitmapFactory
import android.net.Uri
import android.view.LayoutInflater
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val toolList = listOf(
    "✂️" to "Trim",
    "🔪" to "Split",
    "🗑️" to "Delete",
    "↔️" to "Move",
    "⏱️" to "Time",
    "🔄" to "Rotate",
    "✨" to "Effects",
    "📐" to "Canvas",
    "🔲" to "Crop",
    "🎨" to "Filter",
    "🎵" to "Music",
    "🔤" to "Text",
    "😀" to "Sticker",
    "🖼️" to "Overlay",
    "🔀" to "Transition",
    "🌄" to "Background"
)

val canvasOptions = listOf("16:9", "9:16", "1:1", "4:5", "4:3")

val filterOptions = listOf(
    "None" to "",
    "B&W" to "bw",
    "Sepia" to "sepia",
    "Warm" to "warm",
    "Cool" to "cool",
    "Vivid" to "vivid",
    "Fade" to "fade",
    "Drama" to "drama"
)

val emojiList = listOf(
    "😀", "😂", "😍", "😎", "🔥", "❤️", "⭐", "🎉",
    "👍", "💯", "🌈", "🎵", "✨", "👑", "🌸", "🚀"
)

val textColors = listOf(
    Color.White,
    Color(0xFFFFEB3B),
    Color(0xFFFF2D55),
    Color(0xFF4CAF50),
    Color(0xFF2196F3),
    Color.Black
)

class Snap(val clips: List<Clip>, val settings: Settings)

fun filterMatrix(name: String): FloatArray? {
    return when (name) {
        "bw" -> floatArrayOf(
            0.2126f, 0.7152f, 0.0722f, 0f, 0f,
            0.2126f, 0.7152f, 0.0722f, 0f, 0f,
            0.2126f, 0.7152f, 0.0722f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        "sepia" -> floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        "warm" -> floatArrayOf(
            1.12f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 0.88f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        "cool" -> floatArrayOf(
            0.88f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1.12f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        "vivid" -> floatArrayOf(
            1.3148f, -0.286f, -0.0288f, 0f, 0f,
            -0.0852f, 1.114f, -0.0288f, 0f, 0f,
            -0.0852f, -0.286f, 1.3712f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        "fade" -> floatArrayOf(
            0.85f, 0f, 0f, 0f, 25f,
            0f, 0.85f, 0f, 0f, 25f,
            0f, 0f, 0.85f, 0f, 25f,
            0f, 0f, 0f, 1f, 0f
        )
        "drama" -> floatArrayOf(
            1.3f, 0f, 0f, 0f, -38f,
            0f, 1.3f, 0f, 0f, -38f,
            0f, 0f, 1.3f, 0f, -38f,
            0f, 0f, 0f, 1f, 0f
        )
        else -> null
    }
}

fun fmtTime(ms: Long): String {
    val s = ms / 1000
    return String.format("%02d:%02d", s / 60, s % 60)
}

fun photoDims(f: File?): IntSize {
    if (f == null || isVideoFile(f)) return IntSize.Zero
    return try {
        val o = BitmapFactory.Options()
        o.inJustDecodeBounds = true
        BitmapFactory.decodeFile(f.absolutePath, o)
        IntSize(o.outWidth, o.outHeight)
    } catch (e: Exception) {
        IntSize.Zero
    }
}

fun previewScale(box: IntSize, c: IntSize, rot: Int, fill: Boolean): Float {
    if (box.width == 0 || box.height == 0 || c.width == 0 || c.height == 0) return 1f
    val bw = box.width.toFloat()
    val bh = box.height.toFloat()
    val cw = c.width.toFloat()
    val ch = c.height.toFloat()
    val swapped = rot % 180 == 90
    val rw = if (swapped) ch else cw
    val rh = if (swapped) cw else ch
    val normal = minOf(bw / cw, bh / ch)
    val target = if (fill) maxOf(bw / rw, bh / rh) else minOf(bw / rw, bh / rh)
    return target / normal
}

@Composable
fun IconBtn(symbol: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(symbol, color = Color.White, fontSize = 20.sp)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) Theme.accent else Theme.surface)
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Text(text, color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun TabIcon(symbol: String, selected: Boolean, gradient: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Theme.surface else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        if (gradient) {
            Text(
                symbol,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(brush = Theme.gradient)
            )
        } else {
            Text(symbol, fontSize = 20.sp, color = Color.White)
        }
    }
}

@Composable
fun ToolItem(emoji: String, name: String, active: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (active) Theme.accent else Theme.surface2),
            contentAlignment = Alignment.Center
        ) {
            Text(emoji, fontSize = 22.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(name, color = Color.White, fontSize = 11.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(files: List<File>, onBack: () -> Unit, onAdd: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val projectDir: File? = files.firstOrNull()?.parentFile?.parentFile
    val key = (projectDir?.path ?: "none") + "#" + files.size

    var clips by remember(key) {
        mutableStateOf(if (projectDir != null) loadClips(projectDir) else emptyList<Clip>())
    }
    var settings by remember(key) {
        mutableStateOf(if (projectDir != null) loadSettings(projectDir) else Settings())
    }
    var undoStack by remember(key) { mutableStateOf<List<Snap>>(emptyList()) }
    var redoStack by remember(key) { mutableStateOf<List<Snap>>(emptyList()) }
    var selected by remember { mutableStateOf(0) }
    var activeTool by remember { mutableStateOf<String?>(null) }
    var exportOpen by remember { mutableStateOf(false) }
    var selOv by remember { mutableStateOf<String?>(null) }
    var liveOv by remember { mutableStateOf<Map<String, Pair<Float, Float>>>(emptyMap()) }
    var newText by remember { mutableStateOf("") }
    var textTab by remember { mutableStateOf("text") }
    var animTab by remember { mutableStateOf("in") }
    var animClock by remember { mutableStateOf(0L) }
    var animBase by remember { mutableStateOf(0L) }
    var totalMs by remember { mutableStateOf(0L) }

    val canvas = settings.canvas
    val sel = if (selected < clips.size) selected else maxOf(0, clips.size - 1)
    val cur: Clip? = clips.getOrNull(sel)
    val mediaFolder: File? = if (projectDir != null) File(projectDir, "media") else null
    val overlayDir: File? = if (projectDir != null) File(projectDir, "overlays") else null
    val curFile: File? = if (cur != null && mediaFolder != null) File(mediaFolder, cur.file) else null
    val currentIsVideo = curFile != null && isVideoFile(curFile)
    val musicFile: File? = if (projectDir != null && settings.musicFile.isNotEmpty()) {
        File(File(projectDir, "audio"), settings.musicFile)
    } else {
        null
    }
    val hasMusic = musicFile != null && musicFile.exists()
    val animPreviewOn = activeTool == "Text" && textTab == "anim" && selOv != null
    val animTabOpen = activeTool == "Text" && textTab == "anim"

    val exo = remember { ExoPlayer.Builder(context).build() }
    val musicPlayer = remember { ExoPlayer.Builder(context).build() }
    val pvRef = remember { arrayOfNulls<PlayerView>(1) }
    var isPlaying by remember { mutableStateOf(false) }
    var pos by remember { mutableStateOf(0L) }
    var dur by remember { mutableStateOf(0L) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var vidSize by remember { mutableStateOf(IntSize.Zero) }
    val photoSize = remember(curFile?.path) { photoDims(curFile) }

    val curState = rememberUpdatedState(cur)
    val filterName = cur?.filter ?: ""

    SideEffect {
        val tv = pvRef[0]?.videoSurfaceView as? android.view.TextureView
        if (tv != null) {
            val m = filterMatrix(filterName)
            if (m == null) {
                tv.setLayerPaint(null)
            } else {
                val p = android.graphics.Paint()
                p.colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(m))
                tv.setLayerPaint(p)
            }
        }
    }

    LaunchedEffect(animTabOpen) {
        if (animTabOpen) {
            while (true) {
                withFrameMillis { animClock = it }
            }
        }
    }

    LaunchedEffect(clips) {
        totalMs = withContext(Dispatchers.IO) { computeTotalMs(mediaFolder, clips) }
    }

    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                val swap = videoSize.unappliedRotationDegrees % 180 == 90
                vidSize = if (swap) {
                    IntSize(videoSize.height, videoSize.width)
                } else {
                    IntSize(videoSize.width, videoSize.height)
                }
            }
        }
        exo.addListener(listener)
        onDispose {
            exo.removeListener(listener)
            exo.release()
            musicPlayer.release()
        }
    }

    LaunchedEffect(cur?.id, curFile?.path) {
        if (cur != null && curFile != null && isVideoFile(curFile)) {
            exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(curFile)))
            exo.prepare()
            exo.playWhenReady = false
            exo.seekTo(cur.startMs)
        } else {
            exo.stop()
            exo.clearMediaItems()
        }
    }

    LaunchedEffect(musicFile?.path, hasMusic) {
        if (hasMusic && musicFile != null) {
            musicPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(musicFile)))
            musicPlayer.repeatMode = Player.REPEAT_MODE_ALL
            musicPlayer.prepare()
            musicPlayer.playWhenReady = false
        } else {
            musicPlayer.stop()
            musicPlayer.clearMediaItems()
        }
    }

    LaunchedEffect(settings.musicVolume, settings.muteOriginal) {
        musicPlayer.volume = settings.musicVolume
        exo.volume = if (settings.muteOriginal) 0f else 1f
    }

    LaunchedEffect(isPlaying, hasMusic) {
        if (isPlaying && hasMusic) {
            musicPlayer.play()
        } else {
            musicPlayer.pause()
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            pos = exo.currentPosition
            dur = if (exo.duration > 0) exo.duration else 0L
            val c = curState.value
            if (c != null && exo.isPlaying) {
                val endMs = if (c.endMs > 0) c.endMs else dur
                if (endMs > 0 && pos >= endMs) {
                    exo.pause()
                    exo.seekTo(c.startMs)
                }
            }
            delay(80)
        }
    }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun soon(name: String) {
        toast(name + ": coming in a later step")
    }

    fun commit(newClips: List<Clip>, newSettings: Settings = settings) {
        undoStack = undoStack + listOf(Snap(clips, settings))
        redoStack = emptyList()
        clips = newClips
        settings = newSettings
        if (projectDir != null) saveSettings(projectDir, newClips, newSettings)
    }

    fun doUndo() {
        if (undoStack.isEmpty()) {
            toast("Nothing to undo")
        } else {
            val prev = undoStack.last()
            redoStack = redoStack + listOf(Snap(clips, settings))
            undoStack = undoStack.dropLast(1)
            clips = prev.clips
            settings = prev.settings
            if (projectDir != null) saveSettings(projectDir, prev.clips, prev.settings)
        }
    }

    fun doRedo() {
        if (redoStack.isEmpty()) {
            toast("Nothing to redo")
        } else {
            val next = redoStack.last()
            undoStack = undoStack + listOf(Snap(clips, settings))
            redoStack = redoStack.dropLast(1)
            clips = next.clips
            settings = next.settings
            if (projectDir != null) saveSettings(projectDir, next.clips, next.settings)
        }
    }

    fun addOverlay(text: String, size: Float) {
        val ov = Overlay(
            id = UUID.randomUUID().toString(),
            text = text,
            color = Color.White.toArgb(),
            size = size,
            x = 0.3f,
            y = 0.4f
        )
        commit(clips, settings.copy(overlays = settings.overlays + ov))
        selOv = ov.id
    }

    fun updateOverlay(id: String, change: (Overlay) -> Overlay) {
        val list = settings.overlays.map { if (it.id == id) change(it) else it }
        commit(clips, settings.copy(overlays = list))
    }

    fun updateClip(id: String, change: (Clip) -> Clip) {
        commit(clips.map { if (it.id == id) change(it) else it })
    }

    fun moveClip(dir: Int) {
        val from = sel
        val to = sel + dir
        if (to < 0 || to >= clips.size) {
            toast(if (dir < 0) "This clip is already first" else "This clip is already last")
        } else {
            val list = ArrayList<Clip>(clips)
            java.util.Collections.swap(list, from, to)
            commit(list)
            selected = to
        }
    }

    val musicPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null && projectDir != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) { copyAudio(context, projectDir, uri) }
                if (res == null) {
                    toast("Could not add this audio file")
                } else {
                    commit(clips, settings.copy(musicFile = res.first, musicName = res.second))
                }
            }
        }
    }

    val overlayPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null && projectDir != null) {
            scope.launch {
                val name = withContext(Dispatchers.IO) { copyOverlayImage(context, projectDir, uri) }
                if (name == null) {
                    toast("Could not add this photo")
                } else {
                    val ov = Overlay(
                        id = UUID.randomUUID().toString(),
                        text = "",
                        color = Color.White.toArgb(),
                        size = 0.35f,
                        x = 0.3f,
                        y = 0.3f,
                        image = name
                    )
                    commit(clips, settings.copy(overlays = settings.overlays + ov))
                    selOv = ov.id
                }
            }
        }
    }

    fun onTool(name: String) {
        if (name == "Trim" || name == "Delete" || name == "Canvas" || name == "Crop" ||
            name == "Music" || name == "Text" || name == "Sticker" ||
            name == "Filter" || name == "Overlay" || name == "Effects" ||
            name == "Move" || name == "Time"
        ) {
            activeTool = if (activeTool == name) null else name
        } else if (name == "Rotate") {
            val c = cur
            if (c == null) {
                toast("Select a clip first")
            } else {
                val newRot = (c.rotation + 90) % 360
                updateClip(c.id) { it.copy(rotation = newRot) }
                toast("Rotated to " + newRot + " degrees")
            }
        } else if (name == "Split") {
            val c = cur
            if (c == null || !currentIsVideo) {
                toast("Select a video clip first")
            } else {
                val sMs = c.startMs
                val eMs = if (c.endMs > 0) c.endMs else dur
                val at = exo.currentPosition
                if (dur <= 0 || at < sMs + 300 || at > eMs - 300) {
                    toast("Move the playhead inside the clip (not at its ends), then tap Split")
                } else {
                    val list = ArrayList<Clip>(clips)
                    val idx = list.indexOfFirst { it.id == c.id }
                    if (idx >= 0) {
                        list[idx] = c.copy(endMs = at)
                        list.add(
                            idx + 1,
                            c.copy(id = UUID.randomUUID().toString(), startMs = at)
                        )
                        commit(list)
                        toast("Split at " + fmtTime(at))
                    }
                }
            }
        } else {
            soon(name)
        }
    }

    val exportItems: List<Pair<File, ClipEdit?>> = if (mediaFolder == null) {
        emptyList()
    } else {
        clips.map { c ->
            val changed = c.startMs > 0 || c.endMs > 0 || c.rotation != 0 || c.fill ||
                c.filter.isNotEmpty() || c.flipH || c.flipV || c.photoMs != 3000L
            Pair(
                File(mediaFolder, c.file),
                if (changed) {
                    ClipEdit(c.startMs, c.endMs, c.rotation, c.fill, c.filter, c.flipH, c.flipV, c.photoMs)
                } else {
                    null
                }
            )
        }
    }
    val photoForExport: Pair<File, ClipEdit?>? = if (cur != null && curFile != null && !currentIsVideo) {
        exportItems.getOrNull(sel)
    } else {
        null
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Theme.bg)
    ) {
        Spacer(Modifier.height(40.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBtn("←") { onBack() }
            Spacer(Modifier.weight(1f))
            IconBtn("↶") { doUndo() }
            IconBtn("↷") { doRedo() }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Theme.gradient)
                    .clickable { exportOpen = !exportOpen }
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Text("Export", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(12.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (curFile == null) {
                Text("No media yet", color = Theme.sub, textAlign = TextAlign.Center)
            } else {
                val rot = cur?.rotation ?: 0
                val fillMode = cur?.fill == true
                val fx = if (cur?.flipH == true) -1f else 1f
                val fy = if (cur?.flipV == true) -1f else 1f
                val contentSize = if (currentIsVideo) vidSize else photoSize
                val rel = previewScale(boxSize, contentSize, rot, fillMode)
                val photoMatrix: FloatArray? = if (currentIsVideo) null else filterMatrix(filterName)
                Box(
                    Modifier
                        .aspectRatio(canvasRatio(canvas))
                        .clipToBounds()
                        .background(Color(0xFF1A1A1A))
                        .onSizeChanged { boxSize = it },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer(rotationZ = rot.toFloat(), scaleX = rel * fx, scaleY = rel * fy)
                            .photoColorFilter(photoMatrix),
                        contentAlignment = Alignment.Center
                    ) {
                        if (currentIsVideo) {
                            AndroidView(
                                factory = { ctx ->
                                    val v = LayoutInflater.from(ctx)
                                        .inflate(R.layout.player_texture, null, false) as PlayerView
                                    v.player = exo
                                    pvRef[0] = v
                                    v
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            MediaThumb(curFile, 1080, Modifier.fillMaxSize(), ContentScale.Fit)
                        }
                    }
                    for (ov in settings.overlays) {
                        val live = liveOv[ov.id]
                        val ox = live?.first ?: ov.x
                        val oy = live?.second ?: ov.y
                        val isSel = selOv == ov.id
                        val common: Modifier = Modifier
                            .offset {
                                IntOffset(
                                    (ox * boxSize.width).toInt(),
                                    (oy * boxSize.height).toInt()
                                )
                            }
                            .then(
                                if (isSel) {
                                    Modifier.border(1.dp, Color.White)
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { selOv = ov.id }
                            .pointerInput(ov.id, boxSize) {
                                detectDragGestures(
                                    onDragEnd = {
                                        val l = liveOv[ov.id]
                                        if (l != null) {
                                            val moved = settings.overlays.map {
                                                if (it.id == ov.id) it.copy(x = l.first, y = l.second) else it
                                            }
                                            liveOv = liveOv - ov.id
                                            commit(clips, settings.copy(overlays = moved))
                                            selOv = ov.id
                                        }
                                    }
                                ) { change, drag ->
                                    change.consume()
                                    if (boxSize.width > 0 && boxSize.height > 0) {
                                        val base = liveOv[ov.id] ?: Pair(ov.x, ov.y)
                                        val nx = (base.first + drag.x / boxSize.width).coerceIn(0f, 0.95f)
                                        val ny = (base.second + drag.y / boxSize.height).coerceIn(0f, 0.95f)
                                        liveOv = liveOv + (ov.id to Pair(nx, ny))
                                    }
                                }
                            }
                        if (ov.image.isEmpty()) {
                            val sizePx = ov.size * boxSize.height
                            val fontSp = with(density) { sizePx.toSp() }
                            val isAnimSel = animPreviewOn && selOv == ov.id
                            if (isAnimSel) {
                                val inMs = animById[ov.animIn]?.let { effMs(it, ov.animSpeed) } ?: 0f
                                val outMs = animById[ov.animOut]?.let { effMs(it, ov.animSpeed) } ?: 0f
                                val life = (inMs + outMs + 1400f).toLong()
                                val cyc = life + 500L
                                val relT = animClock - animBase
                                val tt = if (relT < 0L) 0L else minOf(relT % cyc, life)
                                AnimLetters(
                                    ov.text,
                                    Color(ov.color),
                                    fontSp,
                                    boxSize.width.toFloat(),
                                    boxSize.height.toFloat(),
                                    isLetterMode(ov),
                                    { i, n -> evalAnim(ov, tt, life, i, n) },
                                    Modifier
                                        .align(Alignment.TopStart)
                                        .then(common)
                                )
                            } else {
                                Text(
                                    ov.text,
                                    color = Color(ov.color),
                                    fontSize = fontSp,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .then(common)
                                )
                            }
                        } else if (overlayDir != null) {
                            val wDp = with(density) { (ov.size * boxSize.width).toDp() }
                            MediaThumb(
                                File(overlayDir, ov.image),
                                800,
                                Modifier
                                    .align(Alignment.TopStart)
                                    .width(wDp)
                                    .then(common),
                                ContentScale.Fit
                            )
                        }
                    }
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(fmtTime(pos), color = Theme.sub, fontSize = 12.sp)
            Slider(
                value = if (dur > 0) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f,
                onValueChange = { f ->
                    if (dur > 0) exo.seekTo((f * dur).toLong())
                },
                colors = SliderDefaults.colors(
                    thumbColor = Theme.accent,
                    activeTrackColor = Theme.accent
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
            )
            Text(fmtTime(dur), color = Theme.sub, fontSize = 12.sp)
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Theme.gradient)
                    .clickable {
                        if (!currentIsVideo) {
                            toast("Select a video clip to play")
                        } else if (isPlaying) {
                            exo.pause()
                        } else {
                            if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(0)
                            val c = cur
                            if (c != null) {
                                val endMs = if (c.endMs > 0) c.endMs else dur
                                val p = exo.currentPosition
                                if (p < c.startMs || (endMs > 0 && p >= endMs - 50)) {
                                    exo.seekTo(c.startMs)
                                }
                            }
                            exo.play()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(if (isPlaying) "⏸" else "▶", color = Color.White, fontSize = 18.sp)
            }
        }

        if (exportOpen) {
            ExportPanel(
                exportItems,
                settings,
                if (hasMusic) musicFile else null,
                overlayDir,
                photoForExport,
                totalMs
            )
        }

        if (activeTool == "Text") {
            val chosen = settings.overlays.firstOrNull { it.id == selOv && it.image.isEmpty() }
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Theme.surface2)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TabIcon("⌨️", textTab == "text", false) { textTab = "text" }
                    TabIcon("A", textTab == "anim", true) { textTab = "anim" }
                    TabIcon("⏱️", textTab == "time", false) { textTab = "time" }
                }
                Spacer(Modifier.height(6.dp))

                if (textTab == "text") {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 250.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newText,
                                onValueChange = { newText = it },
                                label = { Text("Type a new text") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            GradientButton("Add") {
                                if (newText.isNotBlank()) {
                                    addOverlay(newText.trim(), 0.08f)
                                    newText = ""
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        if (chosen != null) {
                            var editTxt by remember(chosen.id) { mutableStateOf(chosen.text) }
                            var sz by remember(chosen.id, chosen.size) { mutableStateOf(chosen.size) }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = editTxt,
                                    onValueChange = { editTxt = it },
                                    label = { Text("Edit the selected text") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                GradientButton("Update") {
                                    if (editTxt.isNotBlank()) {
                                        updateOverlay(chosen.id) { it.copy(text = editTxt.trim()) }
                                    }
                                }
                            }
                            Text(
                                "Size   (drag the text on the preview to move it)",
                                color = Theme.sub,
                                fontSize = 12.sp
                            )
                            Slider(
                                value = sz,
                                onValueChange = { sz = it },
                                valueRange = 0.03f..0.3f,
                                onValueChangeFinished = {
                                    updateOverlay(chosen.id) { it.copy(size = sz) }
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Theme.accent,
                                    activeTrackColor = Theme.accent
                                )
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                for (col in textColors) {
                                    val argb = col.toArgb()
                                    Box(
                                        Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(col)
                                            .border(
                                                if (chosen.color == argb) 3.dp else 1.dp,
                                                if (chosen.color == argb) Theme.accent else Theme.sub,
                                                CircleShape
                                            )
                                            .clickable {
                                                updateOverlay(chosen.id) { it.copy(color = argb) }
                                            }
                                    )
                                }
                                Chip("Delete", false) {
                                    commit(
                                        clips,
                                        settings.copy(overlays = settings.overlays.filter { it.id != chosen.id })
                                    )
                                    selOv = null
                                }
                            }
                        } else {
                            Text(
                                "Add a text, or tap a text on the preview to edit it. Then open the A tab for animations.",
                                color = Theme.sub,
                                fontSize = 12.sp
                            )
                        }
                    }
                } else if (textTab == "anim") {
                    if (chosen == null) {
                        Text(
                            "First add a text in the keyboard tab (or tap a text on the preview). Then pick an animation here.",
                            color = Theme.sub,
                            fontSize = 12.sp
                        )
                    } else {
                        val presets = when (animTab) {
                            "in" -> inPresets
                            "out" -> outPresets
                            else -> loopPresets
                        }
                        val currentId = when (animTab) {
                            "in" -> chosen.animIn
                            "out" -> chosen.animOut
                            else -> chosen.animLoop
                        }
                        val picked: (String) -> Unit = { id ->
                            updateOverlay(chosen.id) { o ->
                                when (animTab) {
                                    "in" -> o.copy(animIn = id)
                                    "out" -> o.copy(animOut = id)
                                    else -> o.copy(animLoop = id)
                                }
                            }
                            animBase = animClock
                        }
                        var spd by remember(chosen.id, chosen.animSpeed) {
                            mutableStateOf(chosen.animSpeed.toFloat())
                        }
                        val level = Math.round(spd)
                        val cats = remember(animTab) { presets.groupBy { it.category } }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Chip("IN", animTab == "in") { animTab = "in" }
                            Chip("OUT", animTab == "out") { animTab = "out" }
                            Chip("LOOP", animTab == "loop") { animTab = "loop" }
                        }
                        Text(
                            "Speed  " + level + " / 10   (" + speedWord(level) + ")   •   0 normal, 5 medium, 10 fastest",
                            color = Color.White,
                            fontSize = 12.sp
                        )
                        Slider(
                            value = spd,
                            onValueChange = { spd = it },
                            valueRange = 0f..10f,
                            steps = 9,
                            onValueChangeFinished = {
                                updateOverlay(chosen.id) { it.copy(animSpeed = Math.round(spd)) }
                                animBase = animClock
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = Theme.accent,
                                activeTrackColor = Theme.accent
                            )
                        )
                        Text(
                            "Selected: " + (animById[currentId]?.name ?: "None") +
                                "     (" + animTotalCount + " animations in total)",
                            color = Theme.sub,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        LazyColumn(
                            Modifier
                                .fillMaxWidth()
                                .height(230.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item(key = "none") {
                                Chip("None (no animation)", currentId.isEmpty()) { picked("") }
                            }
                            for ((cat, list) in cats) {
                                item(key = "h:" + cat) {
                                    Text(
                                        cat.uppercase(),
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(top = 8.dp)
                                    )
                                }
                                val rows = list.chunked(3)
                                items(rows, key = { r -> r[0].id }) { r ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        for (p in r) {
                                            AnimCard(p, animTab, p.id == currentId, animClock) {
                                                picked(p.id)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 250.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        if (chosen == null) {
                            Text("Select a text first (tap it on the preview).", color = Theme.sub, fontSize = 12.sp)
                        } else {
                            val maxSec = maxOf(1f, totalMs / 1000f)
                            var st by remember(chosen.id, chosen.startMs) { mutableStateOf(chosen.startMs / 1000f) }
                            var du by remember(chosen.id, chosen.durMs) { mutableStateOf(chosen.durMs / 1000f) }
                            Text(
                                "Shows from " + String.format("%.1f", st) + " s",
                                color = Color.White,
                                fontSize = 13.sp
                            )
                            Slider(
                                value = st.coerceIn(0f, maxSec),
                                onValueChange = { st = it },
                                valueRange = 0f..maxSec,
                                onValueChangeFinished = {
                                    val ms = Math.round(st * 10f) * 100L
                                    updateOverlay(chosen.id) { it.copy(startMs = ms) }
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Theme.accent,
                                    activeTrackColor = Theme.accent
                                )
                            )
                            Text(
                                if (du < 0.1f) {
                                    "Stays until the end of the video"
                                } else {
                                    "Stays for " + String.format("%.1f", du) + " s"
                                },
                                color = Color.White,
                                fontSize = 13.sp
                            )
                            Slider(
                                value = du.coerceIn(0f, maxSec),
                                onValueChange = { du = it },
                                valueRange = 0f..maxSec,
                                onValueChangeFinished = {
                                    val ms = Math.round(du * 10f) * 100L
                                    updateOverlay(chosen.id) { it.copy(durMs = ms) }
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Theme.accent,
                                    activeTrackColor = Theme.accent
                                )
                            )
                            Text(
                                "Total video length: " + String.format("%.1f", maxSec) + " s",
                                color = Theme.sub,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        if (activeTool == "Effects") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Theme.surface2)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                if (cur != null) {
                    Text("Effects for clip " + (sel + 1), color = Color.White, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Chip("Flip left-right", cur.flipH) {
                            updateClip(cur.id) { it.copy(flipH = !it.flipH) }
                        }
                        Chip("Flip up-down", cur.flipV) {
                            updateClip(cur.id) { it.copy(flipV = !it.flipV) }
                        }
                    }
                } else {
                    Text("Select a clip first.", color = Theme.sub, fontSize = 13.sp)
                }
            }
        }

        if (activeTool == "Move") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Theme.surface2)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                if (cur != null && clips.size > 1) {
                    Text(
                        "Move clip " + (sel + 1) + " of " + clips.size + " in the timeline",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Chip("◀ Left", false) { moveClip(-1) }
                        Chip("Right ▶", false) { moveClip(1) }
                    }
                } else {
                    Text("Add at least two clips to move them.", color = Theme.sub, fontSize = 13.sp)
                }
            }
        }

        if (activeTool == "Time") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Theme.surface2)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                if (cur != null && !currentIsVideo) {
                    var secs by remember(cur.id, cur.photoMs) { mutableStateOf(cur.photoMs / 1000f) }
                    Text(
                        "Photo " + (sel + 1) + " is shown for " + String.format("%.1f", secs) + " seconds",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Slider(
                        value = secs,
                        onValueChange = { secs = it },
                        valueRange = 1f..10f,
                        onValueChangeFinished = {
                            val ms = Math.round(secs * 10f) * 100L
                            updateClip(cur.id) { it.copy(photoMs = ms) }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Theme.accent,
                            activeTrackColor = Theme.accent
                        )
                    )
                } else {
                    Text(
                        "Select a photo clip to set how long it is shown. (A video's length is set with Trim.)",
                        color = Theme.sub,
                        fontSize = 13.sp
                    )
                }
            }
        }

        if (activeTool == "Filter") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Theme.surface2)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                if (cur != null) {
                    Text("Filter for clip " + (sel + 1), color = Color.White, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filterOptions) { f ->
                            Chip(f.first, cur.filter == f.second) {
                                if (cur.filter != f.second) {
                                    updateClip(cur.id) { it.copy(filter = f.second) }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Chip("Apply this filter to all clips", false) {
                        commit(clips.map { it.copy(filter = cur.filter) })
                        toast("Filter applied to all clips")
                    }
                } else {
                    Text("Select a clip first.", color = Theme.sub, fontSize = 13.sp)
                }
            }
        }

        if (activeTool == "Overlay") {
            val chosenImg = settings.overlays.firstOrNull { it.id == selOv && it.image.isNotEmpty() }
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Theme.surface2)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(
                    "Add a photo on top of the video (logo, picture-in-picture). Drag it on the preview to move it.",
                    color = Color.White,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(8.dp))
                GradientButton("Add photo from phone") { overlayPicker.launch("image/*") }
                if (chosenImg != null) {
                    var osz by remember(chosenImg.id, chosenImg.size) { mutableStateOf(chosenImg.size) }
                    Spacer(Modifier.height(8.dp))
                    Text("Size " + (osz * 100).toInt() + "%", color = Theme.sub, fontSize = 12.sp)
                    Slider(
                        value = osz,
                        onValueChange = { osz = it },
                        valueRange = 0.1f..0.95f,
                        onValueChangeFinished = {
                            updateOverlay(chosenImg.id) { it.copy(size = osz) }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Theme.accent,
                            activeTrackColor = Theme.accent
                        )
                    )
                    Chip("Delete this photo", false) {
                        commit(
                            clips,
                            settings.copy(overlays = settings.overlays.filter { it.id != chosenImg.id })
                        )
                        selOv = null
                    }
                } else {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Tap a photo on the preview to change its size or delete it.",
                        color = Theme.sub,
                        fontSize = 12.sp
                    )
                }
            }
        }

        if (activeTool == "Sticker") {
            val chosen = settings.overlays.firstOrNull { it.id == selOv && it.image.isEmpty() }
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Theme.surface2)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text("Tap an emoji to add it to the video.", color = Color.White, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(emojiList) { e ->
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Theme.surface)
                                .clickable { addOverlay(e, 0.14f) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(e, fontSize = 26.sp)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (chosen != null) {
                    var sz by remember(chosen.id, chosen.size) { mutableStateOf(chosen.size) }
                    Text(
                        "Selected: " + chosen.text + "   (drag it on the preview to move)",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Slider(
                        value = sz,
                        onValueChange = { sz = it },
                        valueRange = 0.03f..0.3f,
                        onValueChangeFinished = {
                            updateOverlay(chosen.id) { it.copy(size = sz) }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Theme.accent,
                            activeTrackColor = Theme.accent
                        )
                    )
                    Chip("Delete", false) {
                        commit(
                            clips,
                            settings.copy(overlays = settings.overlays.filter { it.id != chosen.id })
                        )
                        selOv = null
                    }
                } else {
                    Text(
                        "Tap an item on the preview to edit it, or drag it to move it.",
                        color = Theme.sub,
                        fontSize = 12.sp
                    )
                }
            }
        }

        if (activeTool == "Music") {
            var vol by remember(settings.musicVolume) { mutableStateOf(settings.musicVolume) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Theme.surface2)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                if (!hasMusic) {
                    Text(
                        "Add one background song for the whole video. It repeats if it is shorter than the video.",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    GradientButton("Add music from phone") { musicPicker.launch("audio/*") }
                } else {
                    Text("Music: " + settings.musicName, color = Color.White, fontSize = 13.sp)
                    Text("Volume " + (vol * 100).toInt() + "%", color = Theme.sub, fontSize = 12.sp)
                    Slider(
                        value = vol,
                        onValueChange = {
                            vol = it
                            musicPlayer.volume = it
                        },
                        onValueChangeFinished = {
                            commit(clips, settings.copy(musicVolume = vol))
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Theme.accent,
                            activeTrackColor = Theme.accent
                        )
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Chip(
                            if (settings.muteOriginal) "Video sound: OFF" else "Video sound: ON",
                            settings.muteOriginal
                        ) {
                            commit(clips, settings.copy(muteOriginal = !settings.muteOriginal))
                        }
                        Chip("Remove music", false) {
                            commit(clips, settings.copy(musicFile = "", musicName = ""))
                        }
                    }
                }
            }
        }

        if (activeTool == "Crop") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Theme.surface2)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                if (cur != null) {
                    Text(
                        "Clip " + (sel + 1) + ": Fit shows the whole picture (black bars may appear). " +
                            "Fill zooms in to cover the canvas and cuts the edges.",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Chip("Fit", !cur.fill) {
                            if (cur.fill) updateClip(cur.id) { it.copy(fill = false) }
                        }
                        Chip("Fill", cur.fill) {
                            if (!cur.fill) updateClip(cur.id) { it.copy(fill = true) }
                        }
                    }
                } else {
                    Text("Select a clip first.", color = Theme.sub, fontSize = 13.sp)
                }
            }
        }

        if (activeTool == "Canvas") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Theme.surface2)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(
                    "Canvas (shape of the final video). Empty space is shown as black bars.",
                    color = Color.White,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(canvasOptions) { opt ->
                        Chip(opt, opt == canvas) {
                            if (opt != canvas) commit(clips, settings.copy(canvas = opt))
                        }
                    }
                }
            }
        }

        if (activeTool == "Delete") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Theme.surface2)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                if (cur != null) {
                    Text(
                        "Remove clip " + (sel + 1) + " from the timeline? (The original file stays in the project folder.)",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GradientButton("Remove") {
                            commit(clips.filter { it.id != cur.id })
                            activeTool = null
                            toast("Clip removed")
                        }
                        Chip("Cancel", false) { activeTool = null }
                    }
                } else {
                    Text("There is no clip to remove.", color = Theme.sub, fontSize = 13.sp)
                }
            }
        }

        if (activeTool == "Trim") {
            val startMs0 = cur?.startMs ?: 0L
            val endMs0 = if (cur != null && cur.endMs > 0) cur.endMs else dur
            var range by remember(cur?.id, dur, startMs0, endMs0) {
                val a = if (dur > 0) (startMs0.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
                val b = if (dur > 0) (endMs0.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 1f
                mutableStateOf(a..b)
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Theme.surface2)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                if (cur != null && currentIsVideo && dur > 0) {
                    val sMs = (range.start * dur).toLong()
                    val eMs = (range.endInclusive * dur).toLong()
                    Text(
                        "Trim clip " + (sel + 1) + ": " + fmtTime(sMs) + " - " + fmtTime(eMs) +
                            "   (length " + fmtTime(eMs - sMs) + ")",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    RangeSlider(
                        value = range,
                        onValueChange = { range = it },
                        onValueChangeFinished = {
                            var s = (range.start * dur).toLong()
                            var e = (range.endInclusive * dur).toLong()
                            if (e - s < 500) {
                                e = minOf(dur, s + 500)
                                if (e - s < 500) s = maxOf(0L, e - 500)
                            }
                            val full = s <= 0L && e >= dur
                            updateClip(cur.id) {
                                it.copy(
                                    startMs = if (full) 0L else s,
                                    endMs = if (full) 0L else e
                                )
                            }
                            exo.seekTo(s)
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Theme.accent,
                            activeTrackColor = Theme.accent
                        )
                    )
                    GradientButton("Reset") {
                        updateClip(cur.id) { it.copy(startMs = 0L, endMs = 0L) }
                        range = 0f..1f
                        exo.seekTo(0)
                    }
                } else {
                    Text("Select a video clip to trim it.", color = Theme.sub, fontSize = 13.sp)
                }
            }
        }

        if (!animTabOpen) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Theme.surface)
                    .padding(vertical = 10.dp)
            ) {
                Text(
                    "Timeline  •  " + clips.size + " clip(s)  •  canvas " + canvas,
                    color = Theme.sub,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 12.dp, bottom = 6.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(clips, key = { _, c -> c.id }) { i, c ->
                        val border = if (i == sel) {
                            Modifier.border(2.dp, Theme.accent, RoundedCornerShape(8.dp))
                        } else {
                            Modifier
                        }
                        Box(
                            Modifier
                                .size(width = 72.dp, height = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .then(border)
                                .clickable { selected = i }
                        ) {
                            if (mediaFolder != null) {
                                MediaThumb(File(mediaFolder, c.file), 200, Modifier.fillMaxSize(), ContentScale.Crop)
                            }
                            Text(
                                (i + 1).toString(),
                                color = Color.White,
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .background(Color(0x99000000))
                                    .padding(horizontal = 4.dp)
                            )
                            if (c.startMs > 0 || c.endMs > 0) {
                                Text(
                                    "✂️",
                                    fontSize = 12.sp,
                                    modifier = Modifier.align(Alignment.BottomEnd)
                                )
                            }
                            if (c.filter.isNotEmpty()) {
                                Text(
                                    "🎨",
                                    fontSize = 11.sp,
                                    modifier = Modifier.align(Alignment.CenterEnd)
                                )
                            }
                            if (c.flipH || c.flipV) {
                                Text(
                                    "✨",
                                    fontSize = 11.sp,
                                    modifier = Modifier.align(Alignment.CenterStart)
                                )
                            }
                            if (!isVideoFile(File(c.file))) {
                                Text(
                                    "⏱" + String.format("%.1f", c.photoMs / 1000f) + "s",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .background(Color(0x99000000))
                                        .padding(horizontal = 3.dp)
                                )
                            }
                            if (c.rotation != 0) {
                                Text(
                                    "↻" + c.rotation,
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .background(Color(0x99000000))
                                        .padding(horizontal = 3.dp)
                                )
                            }
                            if (c.fill) {
                                Text(
                                    "FILL",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .background(Color(0x99000000))
                                        .padding(horizontal = 3.dp)
                                )
                            }
                        }
                    }
                    item {
                        Box(
                            Modifier
                                .size(width = 48.dp, height = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Theme.gradient)
                                .clickable { onAdd() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+", color = Color.White, fontSize = 24.sp)
                        }
                    }
                }
                if (hasMusic) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "🎵 " + settings.musicName +
                            (if (settings.muteOriginal) "   (video sound off)" else ""),
                        color = Color.White,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Theme.surface2)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
                if (settings.overlays.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "🔤 " + settings.overlays.size + " text / sticker / photo item(s) on the video",
                        color = Color.White,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Theme.surface2)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }

        LazyRow(
            Modifier
                .fillMaxWidth()
                .background(Theme.bg)
                .padding(vertical = 4.dp),
            contentPadding = PaddingValues(horizontal = 8.dp)
        ) {
            items(toolList) { t ->
                ToolItem(t.first, t.second, activeTool == t.second) {
                    onTool(t.second)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
