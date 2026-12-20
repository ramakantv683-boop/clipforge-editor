package com.clipforge.editor

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

@Composable
fun EditorScreen(files: List<File>, onBack: () -> Unit, onAdd: () -> Unit) {
    val context = LocalContext.current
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

    fun deleteOverlay(id: String) {
        commit(clips, settings.copy(overlays = settings.overlays.filter { it.id != id }))
        selOv = null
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

        PreviewArea(
            Modifier.weight(1f),
            cur,
            curFile,
            currentIsVideo,
