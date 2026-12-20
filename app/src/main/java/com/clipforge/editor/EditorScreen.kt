package com.clipforge.editor

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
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
    var durations by remember(key) { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var playMs by remember(key) { mutableStateOf(0L) }
    val pendingSeek = remember { longArrayOf(-1L) }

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

    val items = remember(clips, durations) { tlBuild(clips, durations) }
    val tlTotal = tlTotalMs(items)
    val itemsState = rememberUpdatedState(items)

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
        durations = withContext(Dispatchers.IO) { tlLoadDurations(mediaFolder, clips) }
    }

    LaunchedEffect(items) {
        val item = items.getOrNull(sel)
        if (item != null && (playMs < item.startAtMs || playMs > item.endAtMs)) {
            playMs = item.startAtMs
        }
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
            exo.seekTo(if (pendingSeek[0] >= 0L) pendingSeek[0] else cur.startMs)
            pendingSeek[0] = -1L
        } else {
            exo.stop()
            exo.clearMediaItems()
            pendingSeek[0] = -1L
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
                val item = itemsState.value.firstOrNull { x -> x.clip.id == c.id }
                if (item != null) {
                    playMs = (item.startAtMs + (pos - c.startMs)).coerceIn(item.startAtMs, item.endAtMs)
                }
            }
            delay(80)
        }
    }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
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
        val to = sel + dir
        if (to < 0 || to >= clips.size) {
            toast(if (dir < 0) "This clip is already first" else "This clip is already last")
        } else {
            val list = ArrayList<Clip>(clips)
            java.util.Collections.swap(list, sel, to)
            commit(list)
            selected = to
        }
    }

    fun scrubTo(t: Long) {
        if (items.isEmpty()) return
        val tt = t.coerceIn(0L, tlTotalMs(items))
        playMs = tt
        val idx = tlIndexAt(items, tt)
        val item = items[idx]
        if (isPlaying) exo.pause()
        if (idx != sel) {
            pendingSeek[0] = if (item.isVideo) item.clip.startMs + (tt - item.startAtMs) else -1L
            selected = idx
        } else if (item.isVideo) {
            exo.seekTo(item.clip.startMs + (tt - item.startAtMs))
        }
    }

    fun selectClip(i: Int) {
        val item = items.getOrNull(i) ?: return
        playMs = item.startAtMs
        if (isPlaying) exo.pause()
        if (i == sel) {
            if (item.isVideo) exo.seekTo(item.clip.startMs)
        } else {
            pendingSeek[0] = -1L
            selected = i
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
                        list.add(idx + 1, c.copy(id = UUID.randomUUID().toString(), startMs = at))
                        commit(list)
                        toast("Split at " + fmtTime(at))
                    }
                }
            }
        } else {
            toast(name + ": coming in a later step")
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
        EditorTopBar(
            onBack = { onBack() },
            onUndo = { doUndo() },
            onRedo = { doRedo() },
            onExport = { exportOpen = !exportOpen }
        )

        PreviewArea(
            modifier = Modifier.weight(1f),
            cur = cur,
            curFile = curFile,
            currentIsVideo = currentIsVideo,
            vidSize = vidSize,
            photoSize = photoSize,
            canvas = canvas,
            filterName = filterName,
            exo = exo,
            pvRef = pvRef,
            settings = settings,
            overlayDir = overlayDir,
            selOv = selOv,
            onSelOv = { id -> selOv = id },
            animPreviewOn = animPreviewOn,
            animClock = animClock,
            animBase = animBase,
            onMoveOverlay = { id, nx, ny -> updateOverlay(id) { it.copy(x = nx, y = ny) } }
        )

        PlayBar(
            pos = pos,
            dur = dur,
            isPlaying = isPlaying,
            onSeek = { f -> if (dur > 0) exo.seekTo((f * dur).toLong()) },
            onPlayPause = {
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
            }
        )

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

        ToolPanelHost(
            activeTool = activeTool,
            cur = cur,
            sel = sel,
            clipCount = clips.size,
            currentIsVideo = currentIsVideo,
            dur = dur,
            exo = exo,
            musicPlayer = musicPlayer,
            hasMusic = hasMusic,
            settings = settings,
            selOv = selOv,
            textTab = textTab,
            animTab = animTab,
            animClock = animClock,
            totalMs = totalMs,
            newText = newText,
            onTextTab = { t -> textTab = t },
            onAnimTab = { t -> animTab = t },
            onAnimRestart = { animBase = animClock },
            onNewText = { t -> newText = t },
            onAddOverlay = { t, s -> addOverlay(t, s) },
            onUpdateOverlay = { id, ch -> updateOverlay(id, ch) },
            onDeleteOverlay = { id -> deleteOverlay(id) },
            onUpdateClip = { id, ch -> updateClip(id, ch) },
            onMoveClip = { d -> moveClip(d) },
            onApplyFilterAll = { f ->
                commit(clips.map { it.copy(filter = f) })
                toast("Filter applied to all clips")
            },
            onSettings = { s -> commit(clips, s) },
            onRemoveClip = {
                val c = cur
                if (c != null) {
                    commit(clips.filter { it.id != c.id })
                    activeTool = null
                    toast("Clip removed")
                }
            },
            onCloseTool = { activeTool = null },
            onPickMusic = { musicPicker.launch("audio/*") },
            onPickPhoto = { overlayPicker.launch("image/*") }
        )

        if (!animTabOpen) {
            TimelineBar(
                items = items,
                playMs = playMs,
                totalMs = tlTotal,
                sel = sel,
                mediaFolder = mediaFolder,
                hasMusic = hasMusic,
                settings = settings,
                onScrub = { t -> scrubTo(t) },
                onSelectClip = { i -> selectClip(i) },
                onAdd = { onAdd() }
            )
        }

        ToolStrip(activeTool) { name -> onTool(name) }
    }
}
