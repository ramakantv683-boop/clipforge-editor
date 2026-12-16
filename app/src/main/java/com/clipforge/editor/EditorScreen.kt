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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
fun ToolItem(emoji: String, name: String, onClick: () -> Unit) {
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
                .background(Theme.surface2),
            contentAlignment = Alignment.Center
        ) {
            Text(emoji, fontSize = 22.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(name, color = Color.White, fontSize = 11.sp)
    }
}

@Composable
fun EditorScreen(files: List<File>, onBack: () -> Unit, onAdd: () -> Unit) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(0) }
    val sel = if (selected < files.size) selected else 0
    val current: File? = if (files.isNotEmpty()) files[sel] else null
    val currentIsVideo = current != null && isVideoFile(current)

    val exo = remember { ExoPlayer.Builder(context).build() }
    var isPlaying by remember { mutableStateOf(false) }
    var pos by remember { mutableStateOf(0L) }
    var dur by remember { mutableStateOf(0L) }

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
        } else {
            exo.stop()
            exo.clearMediaItems()
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            pos = exo.currentPosition
            dur = if (exo.duration > 0) exo.duration else 0L
            delay(200)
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
                    .clickable { soon("Export") }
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
                            exo.play()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(if (isPlaying) "⏸" else "▶", color = Color.White, fontSize = 18.sp)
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
                ToolItem(t.first, t.second) { soon(t.second) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
