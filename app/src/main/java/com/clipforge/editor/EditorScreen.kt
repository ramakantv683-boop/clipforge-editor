package com.clipforge.editor

import android.app.Activity
import android.media.MediaMetadataRetriever
import android.view.View
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private fun songLengthMs(file: File): Long {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(file.path)
        r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    } catch (e: Exception) {
        0L
    } finally {
        r.release()
    }
}

private fun srcPos(item: TlItem, t: Long): Long {
    val speed = item.clip.speed.coerceIn(0.25f, 4f)
    return item.clip.startMs + ((t - item.startAtMs) * speed).toLong()
}

@Composable
fun EditorScreen(files: List<File>, onBack: () -> Unit, onAdd: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val projectDir: File? = files.firstOrNull()?.parentFile?.parentFile
    val key = (projectDir?.path ?: "none") + "#" + files.size

    var clips by remember(key) {
        mutableStateOf(if (projectDir != null) loadClips(projectDir) else emptyList())
    }
    var settings by remember(key) {
        mutableStateOf(if (projectDir != null) loadSettings(projectDir) else Settings())
    }
    var undoStack by remember(key) { mutableStateOf(emptyList<Snap>()) }
    var redoStack by remember(key) { mutableStateOf(emptyList<Snap>()) }
    var selected by remember { mutableStateOf(0) }
    var clipPicked by remember { mutableStateOf(false) }
    var activeTool by remember { mutableStateOf<String?>(null) }
    var musicScreenOpen by remember { mutableStateOf(false) }
    var cropClipId by remember { mutableStateOf<String?>(null) }
    var cropPipId by remember { mutableStateOf<String?>(null) }
    var fullScreen by remember { mutableStateOf(false) }
    var textTyping by remember { mutableStateOf(false) }
    var exportOpen by remember { mutableStateOf(false) }
    // kis clip ke baad wala transition panel khula hai
    var transitionAt by remember { mutableStateOf<String?>(null) }
    // timeline chhoti (sirf main patti) ya poori
    var tlSmall by remember { mutableStateOf(false) }
    var previewFrom by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var stopAt by remember { mutableStateOf<Long?>(null) }
    var selOv by remember { mutableStateOf<String?>(null) }
    var newText by remember { mutableStateOf("") }
    var textTab by remember { mutableStateOf("text") }
    var animTab by remember { mutableStateOf("in") }
    var animClock by remember { mutableStateOf(0L) }
    var animBase by remember { mutableStateOf(0L) }
    var totalMs by remember { mutableStateOf(0L) }
    var durations by remember(key) { mutableStateOf(emptyMap<String, Long>()) }
    var pipLen by remember(key) { mutableStateOf(emptyMap<String, Long>()) }
    var playMs by remember(key) { mutableStateOf(0L) }
    var playingAll by remember { mutableStateOf(false) }
    val pendingSeek = remember { longArrayOf(-1L) }
    val loadedId = remember { arrayOfNulls<String>(1) }

    val canvas = settings.canvas
    val sel = if (selected < clips.size) selected else maxOf(0, clips.size - 1)
    val cur: Clip? = clips.getOrNull(sel)
    val mediaFolder: File? = if (projectDir != null) File(projectDir, "media") else null
    val overlayDir: File? = if (projectDir != null) File(projectDir, "overlays") else null
    val curFile: File? = if (cur != null && mediaFolder != null) File(mediaFolder, cur.file) else null
    val currentIsVideo = curFile != null && isVideoFile(curFile)
    val items = remember(clips, durations) { tlBuild(clips, durations) }
    val tlTotal = tlTotalMs(items)
    SideEffect { imgAnimTotalMs = tlTotal }

    // audio ki sab pattiyan milakar ek file banti hai, wahi preview aur export mein bajti hai
    val useStrips = settings.audio.isNotEmpty()
    val mixKey = if (useStrips) mixFileName(settings.audio, tlTotal) else ""
    var mixed by remember(key) { mutableStateOf<Pair<String, File?>>(Pair("", null)) }
    val mixLock = remember { Mutex() }
    var audioSel by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(mixKey) {
        if (mixKey.isNotEmpty() && projectDir != null) {
            delay(150)
            val list = settings.audio
            val file = mixLock.withLock {
                withContext(Dispatchers.IO) { buildMix(context, projectDir, list, tlTotal) }
            }
            mixed = Pair(mixKey, file)
        }
    }

    val mixPending = useStrips && mixed.first != mixKey
    val musicFile: File? = if (useStrips) {
        mixed.second
    } else if (projectDir != null && settings.musicFile.isNotEmpty()) {
        File(File(projectDir, "audio"), settings.musicFile)
    } else {
        null
    }
    // pattiyon ki awaaz mix ke andar hi set ho chuki hai
    val soundSettings = if (useStrips) settings.copy(musicVolume = 1f) else settings
    val hasMusic = musicFile != null && musicFile.exists()
    val animPreviewOn = activeTool == "Text" && textTab == "anim" && selOv != null
    val animTabOpen = activeTool == "Text" && textTab == "anim"

    LaunchedEffect(activeTool) {
        if (activeTool != "Text") textTyping = false
    }

    val exo = remember { ExoPlayer.Builder(context).build() }
    val musicPlayer = remember { ExoPlayer.Builder(context).build() }
    val pips = remember { PipPlayers(context) }
    val pvRef = remember { arrayOfNulls<PlayerView>(1) }
    var dur by remember { mutableStateOf(0L) }
    var vidSize by remember { mutableStateOf(IntSize.Zero) }
    val photoSize = remember(curFile?.path) { photoDims(curFile) }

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
                withFrameMillis { AnimClock.ms = it }
            }
        }
    }

    LaunchedEffect(clips) {
        totalMs = withContext(Dispatchers.IO) { computeTotalMs(mediaFolder, clips) }
        durations = withContext(Dispatchers.IO) { tlLoadDurations(mediaFolder, clips) }
    }

    LaunchedEffect(settings.overlays) {
        val need = settings.overlays.filter { it.video.isNotEmpty() && !pipLen.containsKey(it.id) }
        if (need.isNotEmpty() && overlayDir != null) {
            val add = withContext(Dispatchers.IO) {
                val m = HashMap<String, Long>()
                for (o in need) {
                    val len = tlVideoFullMs(File(overlayDir, o.video))
                    if (len > 0L) m[o.id] = len
                }
                m
            }
            pipLen = pipLen + add
        }
    }

    LaunchedEffect(items) {
        val item = items.getOrNull(sel)
        if (item != null && (playMs < item.startAtMs || playMs > item.endAtMs)) {
            playMs = item.startAtMs
        }
    }

    DisposableEffect(exo) {
        val listener = object : Player.Listener {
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
            pips.releaseAll()
        }
    }

    LaunchedEffect(cur?.id, curFile?.path) {
        if (cur != null && curFile != null && isVideoFile(curFile)) {
            exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(curFile)))
            exo.prepare()
            exo.seekTo(if (pendingSeek[0] >= 0L) pendingSeek[0] else cur.startMs)
            pendingSeek[0] = -1L
            exo.playWhenReady = playingAll
            loadedId[0] = cur.id
        } else {
            exo.stop()
            exo.clearMediaItems()
            pendingSeek[0] = -1L
            loadedId[0] = cur?.id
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

    PlaybackDriver(
        exo = exo,
        musicPlayer = musicPlayer,
        playingAll = playingAll,
        items = items,
        cur = cur,
        playMs = playMs,
        loadedId = loadedId,
        pendingSeek = pendingSeek,
        hasMusic = hasMusic,
        settings = soundSettings,
        onDur = { d -> dur = d },
        onPlayMs = { t -> playMs = t },
        onGoTo = { i -> selected = i },
        onStop = { playingAll = false }
    )

    LaunchedEffect(settings.muteOriginal, cur?.id, cur?.volume, playingAll) {
        exo.volume = if (settings.muteOriginal) 0f else (cur?.volume ?: 1f)
    }

    PipSync(
        pips = pips,
        overlays = settings.overlays,
        playMs = playMs,
        playingAll = playingAll
    )

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    // jis text par abhi typing chal rahi hai
    val typingId = remember { arrayOf("") }

    fun commit(newClips: List<Clip>, newSettings: Settings = settings) {
        typingId[0] = ""
        undoStack = undoStack + listOf(Snap(clips, settings))
        redoStack = emptyList()
        clips = newClips
        settings = newSettings
        if (projectDir != null) saveSettings(projectDir, newClips, newSettings)
    }

    fun doUndo() {
        typingId[0] = ""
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
        typingId[0] = ""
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
        typingId[0] = ov.id
        selOv = ov.id
    }

    fun updateOverlay(id: String, change: (Overlay) -> Overlay) {
        val old = settings.overlays.firstOrNull { it.id == id } ?: return
        val new = change(old)
        val list = settings.overlays.map { if (it.id == id) new else it }
        val typing = new.text != old.text && new == old.copy(text = new.text)
        // rang/spacing ki patti khinchte waqt undo mein ek hi kadam bane
        if ((typing && typingId[0] == id) || (TextDrag.on && TextDrag.saved)) {
            val s = settings.copy(overlays = list)
            redoStack = emptyList()
            settings = s
            if (projectDir != null) saveSettings(projectDir, clips, s)
        } else {
            commit(clips, settings.copy(overlays = list))
            if (typing) typingId[0] = id
            if (TextDrag.on) TextDrag.saved = true
        }
    }

    fun toggleLock(row: String) {
        val group = settings.overlays.filter { layerRow(it) == row }
        val lockIt = group.none { it.locked }
        commit(
            clips,
            settings.copy(
                overlays = settings.overlays.map {
                    if (layerRow(it) == row) it.copy(locked = lockIt) else it
                }
            )
        )
        toast(if (lockIt) "Tala lag gaya" else "Tala khul gaya")
    }

    // layers ka naya kram (upar se neeche); undo mein ek hi kadam
    fun reorderLayers(topFirst: List<String>) {
        val list = orderLayers(settings.overlays, topFirst)
        if (list.size == settings.overlays.size && list != settings.overlays) {
            commit(clips, settings.copy(overlays = list))
        }
    }

    fun deleteOverlay(id: String) {
        commit(clips, settings.copy(overlays = settings.overlays.filter { it.id != id }))
        selOv = null
    }

    fun editOverlay(id: String) {
        val o = settings.overlays.firstOrNull { it.id == id }
        if (o != null) {
            selOv = id
            if (o.image.isNotEmpty()) {
                activeTool = "Overlay"
            } else {
                activeTool = "Text"
                textTab = "text"
            }
        }
    }

    fun trimOverlayLeft(id: String, ns: Long, nd: Long) {
        val o = settings.overlays.firstOrNull { it.id == id }
        if (o != null) {
            val delta = ns - o.startMs
            val newOff = if (o.video.isNotEmpty()) maxOf(0L, o.vOff + delta) else o.vOff
            updateOverlay(id) { it.copy(startMs = ns, durMs = nd, vOff = newOff) }
        }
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

    fun duplicateSelected() {
        val pip = settings.overlays.firstOrNull { it.id == selOv }
        if (pip != null) {
            val result = duplicateBehind(settings.overlays, pip.id, tlTotal)
            if (result == null) {
                toast("Ye layer bahut chhoti hai")
            } else {
                commit(clips, settings.copy(overlays = result.first))
                selOv = result.second
                toast("Peeche duplicate ho gaya")
            }
        } else if (cur != null) {
            commit(duplicateClip(clips, sel))
            toast("Clip duplicate ho gayi")
        } else {
            toast("Pehle koi clip chuno")
        }
    }

    fun copySelected() {
        val pip = settings.overlays.firstOrNull { it.id == selOv }
        if (pip != null) {
            val copy = copyLayer(pip).copy(locked = false)
            commit(clips, settings.copy(overlays = settings.overlays + copy))
            selOv = copy.id
            toast("Upar copy ho gaya")
            return
        }
        val item = items.getOrNull(sel)
        if (item == null || projectDir == null) {
            toast("Pehle koi clip chuno")
            return
        }
        scope.launch {
            val ov = withContext(Dispatchers.IO) {
                clipToLayer(projectDir, item.clip, item.startAtMs, item.lenMs)
            }
            if (ov == null) {
                toast("Copy nahi ho paya")
            } else {
                commit(clips, settings.copy(overlays = settings.overlays + ov))
                playMs = item.startAtMs
                selOv = ov.id
                activeTool = "Overlay"
                toast("Upar ki layer me copy ho gaya")
            }
        }
    }

    SideEffect {
        textLayerAction = { name ->
            if (name == "Copy") copySelected() else duplicateSelected()
        }
    }

    fun scrubTo(t: Long) {
        if (items.isEmpty()) return
        val tt = t.coerceIn(0L, tlTotalMs(items))
        playMs = tt
        playingAll = false
        exo.pause()
        val idx = tlIndexAt(items, tt)
        val item = items[idx]
        if (idx != sel) {
            pendingSeek[0] = if (item.isVideo) srcPos(item, tt) else -1L
            selected = idx
        } else if (item.isVideo) {
            exo.seekTo(srcPos(item, tt))
        }
    }

    // timeline ke aage/piche wale handle se clip chhoti-badi karna
    fun trimClip(id: String, front: Boolean, grow: Long) {
        val item = items.firstOrNull { it.clip.id == id } ?: return
        val c = item.clip
        val speed = c.speed.coerceIn(0.25f, 4f)
        var startNew = c.startMs
        var endNew = c.endMs
        var photoNew = c.photoMs
        var newLen = (item.lenMs + grow).coerceIn(500L, 600000L)
        var seek = -1L
        if (item.isVideo) {
            val end = if (c.endMs > 0) c.endMs else item.fullMs
            val least = (500f * speed).toLong()
            if (front) {
                startNew = (c.startMs - (grow * speed).toLong()).coerceIn(0L, maxOf(0L, end - least))
                seek = startNew
                newLen = ((end - startNew) / speed).toLong()
            } else {
                val e = minOf(item.fullMs, maxOf(c.startMs + least, end + (grow * speed).toLong()))
                endNew = if (e >= item.fullMs) 0L else e
                seek = maxOf(c.startMs, e - 50L)
                newLen = ((e - c.startMs) / speed).toLong()
            }
        } else {
            photoNew = newLen
        }
        playingAll = false
        exo.pause()
        updateClip(id) { it.copy(startMs = startNew, endMs = endNew, photoMs = photoNew) }
        // naya kinara turant preview mein dikhe
        playMs = if (front) item.startAtMs else item.startAtMs + maxOf(0L, newLen - 1L)
        if (item.isVideo && item.index == sel) exo.seekTo(seek)
    }

    fun selectClip(i: Int, at: Long) {
        val item = items.getOrNull(i) ?: return
        playingAll = false
        exo.pause()
        val last = item.startAtMs + maxOf(0L, item.lenMs - 1L)
        // safed line pehle se isi clip par ho to wahin rahe, warna jahan dabaya wahan
        val t = if (playMs >= item.startAtMs && playMs <= last) playMs
        else at.coerceIn(item.startAtMs, last)
        playMs = t
        if (i != sel) {
            pendingSeek[0] = if (item.isVideo) srcPos(item, t) else -1L
            selected = i
        } else if (item.isVideo) {
            exo.seekTo(srcPos(item, t))
        }
    }

    fun togglePlay() {
        if (items.isEmpty()) {
            toast("Add a clip first")
        } else if (playingAll) {
            playingAll = false
            exo.pause()
        } else {
            var t = playMs
            if (t >= tlTotalMs(items) - 50L) t = 0L
            val idx = tlIndexAt(items, t)
            val item = items[idx]
            playMs = t
            playingAll = true
            if (idx != sel) {
                pendingSeek[0] = if (item.isVideo) srcPos(item, t) else -1L
                selected = idx
            } else {
                loadedId[0] = item.clip.id
                if (item.isVideo) {
                    exo.seekTo(srcPos(item, t))
                    exo.play()
                }
            }
        }
    }

    // transition chunte hi preview: thoda pehle se chalao, thoda baad roko
    val playToggle = rememberUpdatedState<() -> Unit>({ togglePlay() })
    val scrubNow = rememberUpdatedState<(Long) -> Unit>({ t -> scrubTo(t) })
    LaunchedEffect(previewFrom) {
        val range = previewFrom
        if (range != null) {
            stopAt = null
            scrubNow.value(range.first)
            kotlinx.coroutines.delay(350)
            if (!playingAll) playToggle.value()
            stopAt = range.second
        }
    }
    LaunchedEffect(playMs, stopAt) {
        val end = stopAt
        if (end != null && playMs >= end) {
            stopAt = null
            playingAll = false
            exo.pause()
        }
    }
    BackHandler(enabled = transitionAt != null) { transitionAt = null }
    BackHandler(enabled = activeTool == "Layers") { activeTool = null }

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

    // PIP ka Replace: kaun si layer badalni hai
    var replaceId by remember { mutableStateOf<String?>(null) }

    // jagah, naap aur samay wahi; sirf andar ki file nayi
    fun replaceOverlay(target: String, name: String, videoLen: Long) {
        val old = settings.overlays.firstOrNull { it.id == target } ?: return
        val video = videoLen > 0L
        var dur = old.durMs
        if (video) {
            val room = if (dur > 0L) dur else maxOf(500L, tlTotalMs(items) - old.startMs)
            dur = minOf(videoLen, room)
        }
        val fresh = old.copy(
            id = UUID.randomUUID().toString(),
            image = name,
            video = if (video) name else "",
            vOff = 0L,
            durMs = dur,
            crop = "",
            orig = "",
            motion = ""
        )
        commit(clips, settings.copy(overlays = settings.overlays.map { if (it.id == target) fresh else it }))
        selOv = fresh.id
    }

    val overlayPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val target = replaceId
        replaceId = null
        if (uri != null && projectDir != null) {
            scope.launch {
                val name = withContext(Dispatchers.IO) { copyOverlayImage(context, projectDir, uri) }
                if (name == null) {
                    toast("Could not add this photo")
                } else if (target != null) {
                    replaceOverlay(target, name, 0L)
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

    fun addElement(e: Element) {
        if (projectDir == null) return
        scope.launch {
            val name = withContext(Dispatchers.IO) { saveElement(projectDir, e) }
            if (name == null) {
                toast("Could not add this element")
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

    val myElementPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val n = withContext(Dispatchers.IO) { importMyElements(context, uris) }
                if (n == 0) {
                    toast("Could not add these files")
                } else {
                    myElementsVersion++
                    elementsCategory = "My"
                    activeTool = "Elements"
                    selOv = null
                    toast(n.toString() + " element(s) added")
                }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val target = replaceId
        replaceId = null
        if (uri != null && projectDir != null) {
            scope.launch {
                val name = withContext(Dispatchers.IO) { copyOverlayImage(context, projectDir, uri) }
                if (name == null) {
                    toast("Could not add this video")
                } else {
                    val vf = File(File(projectDir, "overlays"), name)
                    val len = withContext(Dispatchers.IO) { tlVideoFullMs(vf) }
                    if (len <= 0L) {
                        vf.delete()
                        toast("This file is not a playable video")
                    } else if (target != null) {
                        replaceOverlay(target, name, len)
                    } else {
                        val st = playMs.coerceAtMost(maxOf(0L, tlTotal - 500L))
                        val d = minOf(len, maxOf(500L, tlTotal - st))
                        val ov = Overlay(
                            id = UUID.randomUUID().toString(),
                            text = "",
                            color = Color.White.toArgb(),
                            size = 0.4f,
                            x = 0.3f,
                            y = 0.3f,
                            image = name,
                            startMs = st,
                            durMs = d,
                            video = name,
                            vol = 1f,
                            vOff = 0L
                        )
                        commit(clips, settings.copy(overlays = settings.overlays + ov))
                        selOv = ov.id
                    }
                }
            }
        }
    }

    fun onTool(name: String) {
        if (name == "Layers") {
            if (activeTool == "Layers") {
                activeTool = null
            } else {
                playingAll = false
                exo.pause()
                exportOpen = false
                clipPicked = false
                activeTool = "Layers"
            }
        } else if (name == "Size") {
            if (activeTool == "Size") {
                activeTool = null
            } else {
                // chuni layer, warna jo abhi screen par sabse upar hai
                val target = settings.overlays.firstOrNull { it.id == selOv }
                    ?: settings.overlays.lastOrNull {
                        playMs >= it.startMs && (it.durMs <= 0L || playMs < it.startMs + it.durMs)
                    }
                if (target == null) {
                    toast("Pehle koi PNG ya text lagao")
                } else {
                    playingAll = false
                    exo.pause()
                    exportOpen = false
                    clipPicked = false
                    selOv = target.id
                    activeTool = "Size"
                }
            }
        } else if (name == "Crop") {
            val pip = settings.overlays.firstOrNull { it.id == selOv && it.image.isNotEmpty() }
            val c = cur
            if (pip == null && c == null) {
                toast("Pehle koi clip chuno")
            } else {
                playingAll = false
                exo.pause()
                if (pip != null) cropPipId = pip.id else cropClipId = c?.id
            }
        } else if (name == "Trim" || name == "Delete" || name == "Canvas" ||
            name == "Music" || name == "Text" || name == "Sticker" ||
            name == "Filter" || name == "Overlay" || name == "Effects" ||
            name == "Move" || name == "Time" || name == "Volume" || name == "Speed" ||
            name == "Elements" || name == "Background" || name == "Opacity" ||
            name == "Mask" || name == "Replace" || name == "Animation"
        ) {
            activeTool = if (activeTool == name) null else name
            if (name != "Opacity" && name != "Mask" && name != "Animation") selOv = null
            if (name == "Music" && activeTool == "Music" &&
                settings.audio.isEmpty() && settings.musicFile.isEmpty()
            ) {
                musicScreenOpen = true
            }
        } else if (name == "Animation2") {
            val photos = settings.overlays.filter { it.image.isNotEmpty() && it.video.isEmpty() }
            val main = cur?.takeIf { curFile != null && !currentIsVideo }?.let { clipAsOverlay(it) }
            val target = photos.firstOrNull { it.id == selOv }
                ?: (if (clipPicked) main else null)
                ?: photos.lastOrNull()
                ?: main
            if (target == null) {
                toast("Pehle koi photo ya PNG lagao")
            } else {
                playingAll = false
                exo.pause()
                exportOpen = false
                MotionEdit.start(target)
                selOv = target.id
                activeTool = "Animation2"
            }
        } else if (name == "Duplicate") {
            duplicateSelected()
        } else if (name == "Copy") {
            copySelected()
        } else if (name == "Add Element") {
            myElementPicker.launch("image/png")
        } else if (name == "Rotate") {
            val c = cur
            if (c == null) {
                toast("Select a clip first")
            } else {
                val newRot = (c.rotation + 90) % 360
                updateClip(c.id) { it.copy(rotation = newRot) }
                toast("Rotated to " + newRot + " degrees")
            }
        } else if (name == "Split" && settings.overlays.any { it.id == selOv }) {
            // sirf chuni hui layer kate; kaali line wahin rahe
            val layer = settings.overlays.first { it.id == selOv }
            val full = if (layer.durMs > 0L) layer.durMs else maxOf(500L, tlTotal - layer.startMs)
            val off = playMs - layer.startMs
            if (off < 200L || off > full - 200L) {
                toast("Kaali line ko layer ke beech mein laayein, phir Split dabayein")
            } else {
                playingAll = false
                exo.pause()
                // "~" se pehle wala hissa same = timeline par ek hi patti
                val newId = layer.id.substringBefore('~') + "~" + UUID.randomUUID().toString()
                val isVideo = layer.video.isNotEmpty()
                val first = layer.copy(durMs = off, animOut = "")
                val second = layer.copy(
                    id = newId,
                    startMs = playMs,
                    durMs = if (layer.durMs <= 0L && !isVideo) 0L else full - off,
                    animIn = "",
                    vOff = if (isVideo) layer.vOff + off else layer.vOff
                )
                val list = ArrayList<Overlay>(settings.overlays)
                val at = list.indexOfFirst { it.id == layer.id }
                list[at] = first
                list.add(at + 1, second)
                commit(clips, settings.copy(overlays = list))
                selOv = newId
                clipPicked = false
                toast("Layer kat gayi")
            }
        } else if (name == "Split") {
            val item = items.getOrNull(tlIndexAt(items, playMs))
            if (item == null) {
                toast("Add a clip first")
            } else {
                val off = playMs - item.startAtMs
                if (off < 500L || off > item.lenMs - 500L) {
                    toast("Move the white line inside a clip (not at its ends), then tap Split")
                } else {
                    val c = item.clip
                    val list = ArrayList<Clip>(clips)
                    val idx = list.indexOfFirst { it.id == c.id }
                    if (idx >= 0) {
                        playingAll = false
                        exo.pause()
                        val newId = UUID.randomUUID().toString()
                        var firstLen = off
                        var seek = -1L
                        if (item.isVideo) {
                            val at = srcPos(item, playMs)
                            seek = at
                            firstLen = ((at - c.startMs) / c.speed.coerceIn(0.25f, 4f)).toLong()
                            list[idx] = c.copy(endMs = at, transition = "")
                            list.add(idx + 1, c.copy(id = newId, startMs = at))
                        } else {
                            val a = off
                            val b = maxOf(500L, item.lenMs - a)
                            list[idx] = c.copy(photoMs = a, transition = "")
                            list.add(idx + 1, c.copy(id = newId, photoMs = b))
                        }
                        commit(list)
                        // kaali line cut par hi ruki rahe, agla tukda chuna rahe
                        playMs = item.startAtMs + firstLen
                        pendingSeek[0] = seek
                        selected = idx + 1
                        toast("Split at " + fmtTime(playMs))
                    }
                }
            }
        } else {
            toast(name + ": coming in a later step")
        }
    }

    // pehle se laga gaana (purana tarika) ko bhi patti bana do, taki use kaat sakein
    LaunchedEffect(activeTool, tlTotal) {
        if (activeTool == "Music" && projectDir != null && tlTotal > 0L && settings.musicFile.isNotEmpty()) {
            val name = settings.musicFile
            val len = withContext(Dispatchers.IO) { songLengthMs(File(File(projectDir, "audio"), name)) }
            if (len > 0L && settings.musicFile == name) {
                val add = ArrayList<AudioClip>()
                var at = 0L
                // video se chhota gaana pehle dohraya jata tha, isliye utni pattiyan
                while (at < tlTotal && add.size < 20) {
                    val part = minOf(len, tlTotal - at)
                    add.add(
                        AudioClip(
                            id = UUID.randomUUID().toString(),
                            file = name,
                            name = settings.musicName.ifEmpty { "Music" },
                            startMs = at,
                            inMs = 0L,
                            outMs = part,
                            srcMs = len,
                            volume = settings.musicVolume
                        )
                    )
                    at += part
                }
                settings = settings.copy(musicFile = "", musicName = "", audio = settings.audio + add)
                saveSettings(projectDir, clips, settings)
            }
        }
    }

    fun addAudio(clip: AudioClip) {
        val total = tlTotalMs(tlBuild(clips, durations))
        val start = if (playMs >= total - 1000L) 0L else playMs
        val placed = clip.copy(startMs = start)
        commit(clips, settings.copy(audio = settings.audio + placed))
        audioSel = placed.id
        musicScreenOpen = false
        activeTool = "Music"
    }

    val exportItems: List<Pair<File, ClipEdit?>> = if (mediaFolder == null) {
        emptyList()
    } else {
        clips.map { c ->
            val changed = c.startMs > 0 || c.endMs > 0 || c.rotation != 0 || c.fill ||
                c.filter.isNotEmpty() || c.flipH || c.flipV || c.photoMs != 3000L || c.crop.isNotEmpty() ||
                c.zoom != 1f || c.panX != 0f || c.panY != 0f
            Pair(
                File(mediaFolder, c.file),
                if (changed) {
                    ClipEdit(c.startMs, c.endMs, c.rotation, c.fill, c.filter, c.flipH, c.flipV, c.photoMs, c.crop,
                        c.zoom, c.panX, c.panY)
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

    if (musicScreenOpen && projectDir != null) {
        MusicScreen(
            projectDir = projectDir,
            onUse = { file, name ->
                commit(clips, settings.copy(musicFile = file, musicName = name))
                musicScreenOpen = false
                activeTool = "Music"
            },
            onClose = { musicScreenOpen = false },
            onClip = { c -> addAudio(c) }
        )
    }

    fun openFull() {
        if (items.isEmpty()) {
            toast("Add a clip first")
            return
        }
        activeTool = null
        textTab = "text"
        selOv = null
        clipPicked = false
        exportOpen = false
        fullScreen = true
        // ruki ho to puri video shuru se chalao
        if (!playingAll) {
            scrubTo(0L)
            togglePlay()
        }
    }

    fun closeFull() {
        fullScreen = false
        playingAll = false
        exo.pause()
    }

    BackHandler(enabled = fullScreen) { closeFull() }

    // full screen mein phone ki upar-neeche wali pattiyan chhup jati hain
    @Suppress("DEPRECATION")
    DisposableEffect(fullScreen) {
        val window = (context as? Activity)?.window
        val on = fullScreen
        if (on) {
            window?.decorView?.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
        onDispose {
            if (on) window?.decorView?.systemUiVisibility = 0
        }
    }

    val cropClip = clips.firstOrNull { it.id == cropClipId }
    if (cropClip != null && mediaFolder != null) {
        val file = File(mediaFolder, cropClip.file)
        CropScreen(
            file = file,
            isVideo = isVideoFile(file),
            startMs = cropClip.startMs,
            endMs = cropClip.endMs,
            crop = cropClip.crop,
            onCancel = { cropClipId = null },
            onDone = { value, _, _ ->
                cropClipId = null
                if (value != cropClip.crop) updateClip(cropClip.id) { it.copy(crop = value) }
            }
        )
    }

    val cropPip = settings.overlays.firstOrNull { it.id == cropPipId }
    if (cropPip != null && overlayDir != null) {
        val isVideo = cropPip.video.isNotEmpty()
        // photo ki asli (bina kati) file, taki crop dobara badla ja sake
        val hasOrig = !isVideo && cropPip.orig.isNotEmpty() && File(overlayDir, cropPip.orig).exists()
        val source = if (hasOrig) cropPip.orig else cropPip.image
        val old = if (isVideo || hasOrig) cropPip.crop else ""
        CropScreen(
            file = File(overlayDir, if (isVideo) cropPip.video else source),
            isVideo = isVideo,
            startMs = cropPip.vOff,
            endMs = if (cropPip.durMs > 0L) cropPip.vOff + cropPip.durMs else 0L,
            crop = old,
            onCancel = { cropPipId = null },
            onDone = { value, srcW, srcH ->
                cropPipId = null
                if (value != old) {
                    val a = parseCut(old)
                    val b = parseCut(value)
                    // bacha hua hissa screen par usi jagah aur usi naap mein rahe
                    fun moved(o: Overlay): Overlay {
                        val wide = o.size / a.w
                        val high = wide * canvasRatio(canvas) * srcH / srcW
                        return o.copy(
                            size = (wide * b.w).coerceAtLeast(0.02f),
                            x = o.x + (b.l - a.l) * wide * o.sx,
                            y = o.y + (b.t - a.t) * high * o.sy,
                            crop = value
                        )
                    }
                    if (isVideo) {
                        updateOverlay(cropPip.id) { moved(it) }
                    } else {
                        scope.launch {
                            val name = withContext(Dispatchers.IO) {
                                if (value.isEmpty()) source else bakeCrop(overlayDir, source, value)
                            }
                            if (name == null) {
                                toast("Crop nahi ho paya")
                            } else {
                                updateOverlay(cropPip.id) {
                                    moved(it).copy(image = name, orig = if (value.isEmpty()) "" else source)
                                }
                            }
                        }
                    }
                }
            }
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(if (fullScreen || textTyping) Theme.bg else CanvaUi.bg)
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    // bahar dabane par khula panel band
                    if (!textTyping) {
                        activeTool = null
                        textTab = "text"
                        selOv = null
                        clipPicked = false
                    }
                })
            }
            .imePadding()
    ) {
        if (fullScreen) {
            FullTopBar { closeFull() }
        }

        if (!textTyping && !fullScreen) {
            val chosenLayer = settings.overlays.firstOrNull { it.id == selOv }
            CanvaHeader(
                onBack = { onBack() },
                onExport = { exportOpen = !exportOpen },
                locked = chosenLayer?.let { sel ->
                    settings.overlays.any { layerRow(it) == layerRow(sel) && it.locked }
                },
                onLock = { chosenLayer?.let { toggleLock(layerRow(it)) } }
            )
        }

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
            onSelOv = { id -> if (!fullScreen) selOv = id },
            animPreviewOn = animPreviewOn,
            animClock = animClock,
            animBase = animBase,
            onMoveOverlay = { id, nx, ny -> updateOverlay(id) { it.copy(x = nx, y = ny) } },
            playMs = playMs,
            playing = playingAll,
            onDeleteOverlay = { id -> deleteOverlay(id) },
            onPatchOverlay = { id, ch -> updateOverlay(id, ch) },
            onEditOverlay = { id -> editOverlay(id) },
            pips = pips,
            totalMs = totalMs,
            zoomOn = !fullScreen,
            clipZoomOn = activeTool == "Canvas",
            clipStartMs = items.getOrNull(sel)?.startAtMs ?: 0L,
            transitionLayer = {
                TransitionPreview(Modifier.fillMaxSize(), items, mediaFolder, canvas, playMs)
            },
            onZoomClip = { id, z, x, y ->
                updateClip(id) { it.copy(zoom = z, panX = x, panY = y) }
            },
            light = !fullScreen && !textTyping,
            onFull = if (!fullScreen && !textTyping) ({ openFull() }) else null,
            toolsOn = !fullScreen && !textTyping && activeTool != "Animation2",
            onLayerAction = { id, action ->
                val o = settings.overlays.firstOrNull { it.id == id }
                if (o != null) {
                    val others = settings.overlays.filter { it.id != id }
                    when (action) {
                        "delete" -> deleteOverlay(id)
                        "flip" -> updateOverlay(id) { it.copy(flip = !it.flip) }
                        "copy" -> {
                            selOv = id
                            copySelected()
                        }
                        "front" -> commit(clips, settings.copy(overlays = others + o))
                        "back" -> commit(clips, settings.copy(overlays = listOf(o) + others))
                        "full" -> updateOverlay(id) {
                            it.copy(startMs = 0L, durMs = if (it.video.isEmpty()) 0L else it.durMs)
                        }
                        "replace" -> {
                            replaceId = id
                            if (o.video.isNotEmpty()) videoPicker.launch("video/*")
                            else overlayPicker.launch("image/*")
                        }
                    }
                }
            }
        )

        if (fullScreen) {
            FullPlayBar(
                pos = playMs,
                dur = tlTotal,
                isPlaying = playingAll,
                onSeek = { f -> scrubTo((f * tlTotal).toLong()) },
                onPlayPause = { togglePlay() },
                onExit = { closeFull() }
            )
        }

        val transitionIndex = items.indexOfFirst { it.clip.id == transitionAt }
        val bigElements = activeTool == "Elements" && elementsExpanded
        val showTimeline = !fullScreen && transitionIndex < 0 && !animTabOpen && !textTyping &&
            !bigElements && activeTool != "Music" && activeTool != "Animation2" && activeTool != "Layers"

        if (showTimeline) {
            if (activeTool == null) {
                CanvaArrow(tlSmall) { tlSmall = !tlSmall }
            }
            CanvaTimeline(
                height = if (tlSmall) 138 else 200,
                collapsed = tlSmall,
                items = items,
                playMs = playMs,
                totalMs = tlTotal,
                isPlaying = playingAll,
                selClip = if (clipPicked && selOv == null) sel else -1,
                selOv = selOv,
                mediaFolder = mediaFolder,
                overlayDir = overlayDir,
                settings = settings,
                videoMax = pipLen,
                onScrub = { t -> scrubTo(t) },
                onPlayPause = { togglePlay() },
                onUndo = { doUndo() },
                onRedo = { doRedo() },
                onToggleMute = {
                    commit(clips, settings.copy(muteOriginal = !settings.muteOriginal))
                },
                onAdd = { onAdd() },
                onToggleLock = { row -> toggleLock(row) },
                onReorder = { topFirst -> reorderLayers(topFirst) },
                onSelectClip = { i, at ->
                    if (clipPicked && selOv == null && i == sel) {
                        clipPicked = false
                    } else {
                        selectClip(i, at)
                        selOv = null
                        clipPicked = true
                    }
                },
                onTrim = { id, front, grow -> trimClip(id, front, grow) },
                onTransition = { i ->
                    playingAll = false
                    exo.pause()
                    activeTool = null
                    selOv = null
                    exportOpen = false
                    clipPicked = false
                    transitionAt = items.getOrNull(i)?.clip?.id
                },
                onSelectLayer = { id ->
                    val o = settings.overlays.firstOrNull { it.id == id }
                    if (o != null) {
                        // dusri kism ki layer chuni to purana pannel band
                        if ((activeTool == "Text" && o.image.isNotEmpty()) ||
                            ((activeTool == "Overlay" || activeTool == "Elements") && o.image.isEmpty())
                        ) {
                            activeTool = null
                        }
                        selOv = id
                        clipPicked = false
                    }
                },
                onChangeTime = { id, s, d -> updateOverlay(id) { it.copy(startMs = s, durMs = d) } },
                onTrimLeft = { id, s, d -> trimOverlayLeft(id, s, d) },
                onSelectAudio = { id ->
                    selOv = null
                    clipPicked = false
                    audioSel = id
                    activeTool = "Music"
                }
            )
        } else if (!textTyping && !fullScreen && activeTool != "Music" && activeTool != "Animation2" &&
            activeTool != "Layers"
        ) {
            // jahan timeline chhupi hai wahan play wali patti rehti hai
            Column(Modifier.background(Theme.bg)) {
                PlayBar(
                    pos = playMs,
                    dur = tlTotal,
                    isPlaying = playingAll,
                    onSeek = { f -> scrubTo((f * tlTotal).toLong()) },
                    onPlayPause = { togglePlay() },
                    onUndo = { doUndo() },
                    onRedo = { doRedo() },
                    onFull = { openFull() }
                )
            }
        }

        if (transitionIndex >= 0 && !fullScreen) {
            Column(Modifier.pointerInput(Unit) { detectTapGestures { } }) {
                TransitionPanel(
                    list = items,
                    index = transitionIndex,
                    mediaFolder = mediaFolder,
                    canvas = canvas,
                    onPick = { value, ms ->
                        val id = items[transitionIndex].clip.id
                        commit(clips.map { if (it.id == id) it.copy(transition = value) else it })
                        if (value.isNotEmpty()) {
                            val mid = items[transitionIndex].endAtMs
                            previewFrom = Pair(
                                maxOf(0L, mid - ms / 2L - 500L),
                                minOf(tlTotal - 100L, mid + ms / 2L + 500L)
                            )
                        }
                    },
                    onAll = {
                        val value = items[transitionIndex].clip.transition
                        commit(clips.mapIndexed { i, c ->
                            if (i < clips.size - 1) c.copy(transition = value) else c
                        })
                        toast("Sabhi jodon par lag gaya")
                    },
                    onClose = {
                        transitionAt = null
                        stopAt = null
                    }
                )
            }
        }

        if (!fullScreen && transitionIndex < 0 && activeTool != "Text" && activeTool != "Elements" && activeTool != "Overlay" && activeTool != "Animation" && activeTool != "Music" && activeTool != "Animation2" && activeTool != "Layers" && !textTyping) {
            CanvaToolBar(
                activeTool = activeTool,
                kind = if (selOv != null) "layer" else if (clipPicked) "clip" else "",
                showDone = selOv != null || clipPicked || activeTool != null,
                onTool = { name -> onTool(name) },
                onDone = {
                    activeTool = null
                    textTab = "text"
                    selOv = null
                    clipPicked = false
                    audioSel = null
                    exportOpen = false
                }
            )
        }

        if (exportOpen && !textTyping) {
            Column(Modifier.background(Theme.bg).pointerInput(Unit) { detectTapGestures { } }) {
                if (mixPending) {
                    Text(
                        "Audio taiyar ho raha hai, thoda ruko...",
                        color = Color.White,
                        modifier = Modifier.padding(16.dp)
                    )
                } else {
                    ExportPanel2(
                        exportItems,
                        soundSettings,
                        if (hasMusic) musicFile else null,
                        overlayDir,
                        photoForExport,
                        totalMs
                    )
                }
            }
        }

        // panel ke andar dabane par panel band na ho
        Column(Modifier.background(Theme.bg).pointerInput(Unit) { detectTapGestures { } }) {
            if (activeTool == "Overlay" && !textTyping) {
                PipBar(
                    settings = settings,
                    selOv = selOv,
                    onAddVideo = { videoPicker.launch("video/*") },
                    onAddPhoto = { overlayPicker.launch("image/*") },
                    onDelete = { id -> deleteOverlay(id) },
                    updateOverlay = { id, ch -> updateOverlay(id, ch) },
                    onTool = { name -> onTool(name) },
                    onClose = {
                        activeTool = null
                        selOv = null
                    },
                    onReplace = { id, video ->
                        replaceId = id
                        if (video) videoPicker.launch("video/*") else overlayPicker.launch("image/*")
                    }
                )
            }

            if (activeTool == "Music" && projectDir != null && !textTyping) {
                AudioEditor(
                    projectDir = projectDir,
                    clips = settings.audio,
                    totalMs = tlTotal,
                    playMs = playMs,
                    playing = playingAll,
                    selected = audioSel,
                    videoMuted = settings.muteOriginal,
                    onSelect = { id -> audioSel = id },
                    onChange = { list ->
                        playingAll = false
                        exo.pause()
                        commit(clips, settings.copy(audio = list))
                    },
                    onSeek = { t -> scrubTo(t) },
                    onPlayPause = { togglePlay() },
                    onUndo = { doUndo() },
                    onRedo = { doRedo() },
                    onToggleMute = {
                        commit(clips, settings.copy(muteOriginal = !settings.muteOriginal))
                    },
                    onAddMusic = {
                        playingAll = false
                        exo.pause()
                        musicScreenOpen = true
                    },
                    onDone = {
                        activeTool = null
                        audioSel = null
                    }
                )
            }

            if (activeTool == "Layers" && !textTyping) {
                CanvaLayersSheet(
                    overlays = settings.overlays,
                    selOv = selOv,
                    overlayDir = overlayDir,
                    onSelect = { id ->
                        selOv = id
                        clipPicked = false
                        transitionAt = null
                    },
                    onToggleLock = { row -> toggleLock(row) },
                    onReorder = { topFirst -> reorderLayers(topFirst) },
                    onClose = { activeTool = null }
                )
            }

            if (activeTool == "Size" && !textTyping) {
                val layer = settings.overlays.firstOrNull { it.id == selOv }
                CanvaSizePanel(
                    layer = layer,
                    onChange = { change -> if (layer != null) updateOverlay(layer.id, change) },
                    onFlip = { if (layer != null) updateOverlay(layer.id) { it.copy(flip = !it.flip) } },
                    onFront = {
                        if (layer != null) {
                            val others = settings.overlays.filter { it.id != layer.id }
                            commit(clips, settings.copy(overlays = others + layer))
                        }
                    },
                    onBack = {
                        if (layer != null) {
                            val others = settings.overlays.filter { it.id != layer.id }
                            commit(clips, settings.copy(overlays = listOf(layer) + others))
                        }
                    }
                )
            }

            if (activeTool == "Animation2") {
                val mainPhoto = cur?.takeIf { curFile != null && !currentIsVideo }
                MotionPanel(
                    settings = if (mainPhoto == null) settings
                    else settings.copy(overlays = listOf(clipAsOverlay(mainPhoto)) + settings.overlays),
                    onSelect = { id -> selOv = id },
                    onApply = { id, motion ->
                        if (id.startsWith("clip:")) {
                            updateClip(id.removePrefix("clip:")) { it.copy(motion = motion) }
                        } else {
                            updateOverlay(id) { it.copy(motion = motion) }
                        }
                    },
                    onClose = {
                        activeTool = null
                        selOv = null
                    }
                )
            }

            ToolRouter(
                activeTool = if (activeTool == "Overlay" || activeTool == "Music" || activeTool == "Animation2" ||
                    activeTool == "Size" || activeTool == "Layers"
                ) null else activeTool,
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
                onAnimRestart = { animBase = AnimClock.ms },
                onNewText = { t -> newText = t },
                onTypingChange = { typing -> textTyping = typing },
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
                onCloseTool = {
                    activeTool = null
                    selOv = null
                },
                onPickMusic = { musicScreenOpen = true },
                onPickPhoto = { overlayPicker.launch("image/*") },
                onAddElement = { e -> addElement(e) }
            )
        }
    }
}
