package com.clipforge.editor

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.File
import kotlinx.coroutines.delay

val toolList = listOf(
    "✂️" to "Trim",
    "🔪" to "Split",
    "🔲" to "Crop",
    "🔄" to "Rotate",
    "🎵" to "Music",
    "🔤" to "Text",
    "😀" to "Sticker",
    "🖼️" to "Overlay",
    "🎨" to "Filter",
    "✨" to "Effects",
    "🔀" to "Transition",
    "📐" to "Canvas",
    "🌄" to "Background"
)

fun fmtTime(ms: Long): String {
    val s = ms / 1000
    return String.format("%02d:%02d", s / 60, s % 60)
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
    var selected by remember { mutableStateOf(0) }
    val sel = if (selected < files.size) selected else 0
    val current: File? = if (files.isNotEmpty()) files[sel] else null
    val currentIsVideo = current != null && isVideoFile(current)
    val projectDir: File? = files.firstOrNull()?.parentFile?.parentFile

    var edits by remember(projectDir) {
        mutableStateOf(if (projectDir != null) loadEdits(projectDir) else emptyMap())
    }
    var activeTool by remember { mutableStateOf<String?>(null) }
    var exportOpen by remember { mutableStateOf(false) }

    val exo = remember { ExoPlayer.Builder(context).build() }
    var isPlaying by remember { mutableStateOf(false) }
    var pos by remember { mutableStateOf(0L) }
    var dur by remember { mutableStateOf(0L) }

    val currentState = rememberUpdatedState(current)
    val editsState = rememberUpdatedState(edits)

    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exo.addListener(listener)
        onDispose {
            exo.removeListener(listener)
            exo.release()
        }
    }

    LaunchedEffect(current) {
        if (current != null && isVideoFile(current)) {
            exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(current)))
            exo.prepare()
            exo.playWhenReady = false
            val t = editsState.value[current.name]
            if (t != null) exo.seekTo(t.startMs)
        } else {
            exo.stop()
            exo.clearMediaItems()
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            pos = exo.currentPosition
            dur = if (exo.duration > 0) exo.duration else 0L
            val cur = currentState.value
            if (cur != null && exo.isPlaying) {
                val t = editsState.value[cur.name]
                if (t != null) {
                    val endMs = if (t.endMs > 0) t.endMs else dur
                    if (endMs > 0 && pos >= endMs) {
                        exo.pause()
                        exo.seekTo(t.startMs)
                    }
                }
            }
            delay(80)
        }
    }

    val soon = { name: String ->
        Toast.makeText(context, name + ": coming in a later step", Toast.LENGTH_SHORT).show()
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
            IconBtn("↶") { soon("Undo") }
            IconBtn("↷") { soon("Redo") }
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
            if (current == null) {
                Text("No media yet", color = Theme.sub, textAlign = TextAlign.Center)
            } else if (currentIsVideo) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = exo
                            useController = false
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                MediaThumb(current, 1080, Modifier.fillMaxSize(), ContentScale.Fit)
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
                            Toast
                                .makeText(context, "Select a video clip to play", Toast.LENGTH_SHORT)
                                .show()
                        } else if (isPlaying) {
                            exo.pause()
                        } else {
                            if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(0)
                            val t = if (current != null) edits[current.name] else null
                            if (t != null) {
                                val endMs = if (t.endMs > 0) t.endMs else dur
                                val p = exo.currentPosition
                                if (p < t.startMs || (endMs > 0 && p >= endMs - 50)) {
                                    exo.seekTo(t.startMs)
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
            ExportPanel(files, edits)
        }

        if (activeTool == "Trim") {
            val t = if (current != null) edits[current.name] else null
            val startMs0 = t?.startMs ?: 0L
            val endMs0 = if (t != null && t.endMs > 0) t.endMs else dur
            var range by remember(current, dur, startMs0, endMs0) {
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
                if (current != null && currentIsVideo && dur > 0) {
                    val sMs = (range.start * dur).toLong()
                    val eMs = (range.endInclusive * dur).toLong()
                    Text(
                        "Trim: " + fmtTime(sMs) + " - " + fmtTime(eMs) +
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
                            val newMap = if (full) {
                                edits - current.name
                            } else {
                                edits + (current.name to ClipEdit(s, e))
                            }
                            edits = newMap
                            if (projectDir != null) saveEdits(projectDir, newMap)
                            exo.seekTo(s)
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Theme.accent,
                            activeTrackColor = Theme.accent
                        )
                    )
                    GradientButton("Reset") {
                        val newMap = edits - current.name
                        edits = newMap
                        if (projectDir != null) saveEdits(projectDir, newMap)
                        range = 0f..1f
                        exo.seekTo(0)
                    }
                } else {
                    Text("Select a video clip to trim it.", color = Theme.sub, fontSize = 13.sp)
                }
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .background(Theme.surface)
                .padding(vertical = 10.dp)
        ) {
            Text(
                "Timeline  •  " + files.size + " file(s)",
                color = Theme.sub,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 12.dp, bottom = 6.dp)
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(files) { i, f ->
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
                        MediaThumb(f, 200, Modifier.fillMaxSize(), ContentScale.Crop)
                        if (edits[f.name] != null) {
                            Text(
                                "✂️",
                                fontSize = 12.sp,
                                modifier = Modifier.align(Alignment.BottomEnd)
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
                    if (t.second == "Trim") {
                        activeTool = if (activeTool == "Trim") null else "Trim"
                    } else {
                        soon(t.second)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
