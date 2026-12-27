package com.clipforge.editor

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// InShot jaisa audio: "Extract audio" kaatne wali screen aur timeline par gaane ki pattiyan

private val strip = Color(0xFF9B72B8)
private val stripWave = Color(0xFFC3A6D8)
private val panelBg = Color(0xFF242424)
private const val MIN_MS = 200L
private const val MAX_LANES = 4

fun audioTime(ms: Long): String {
    val t = max(0L, ms)
    val m = t / 60000L
    val s = (t / 1000L) % 60L
    val d = (t / 100L) % 10L
    return "$m:" + s.toString().padStart(2, '0') + ".$d"
}

// [fromX, toX] ke beech waveform ke dande; fromMs file ke andar ka samay hai
private fun DrawScope.wave(
    peaks: FloatArray?,
    fromX: Float,
    toX: Float,
    fromMs: Float,
    toMs: Float,
    midY: Float,
    high: Float,
    color: Color
) {
    if (peaks == null || peaks.isEmpty() || toX <= fromX || toMs <= fromMs) return
    val step = 4.dp.toPx()
    var x = max(fromX, 0f)
    x = fromX + ((x - fromX) / step).toInt() * step + step / 2f
    val end = min(toX, size.width)
    while (x < end) {
        val ms = fromMs + (x - fromX) / (toX - fromX) * (toMs - fromMs)
        val i = (ms * WAVE_BARS_PER_SEC / 1000f).toInt().coerceIn(0, peaks.size - 1)
        val h = max(2.dp.toPx(), peaks[i] * high)
        drawRect(color, Offset(x - step * 0.3f, midY - h / 2f), Size(step * 0.55f, h))
        x += step
    }
}

// ---------------- Extract audio / Edit screen ----------------

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun AudioTrimScreen(
    source: Uri,
    title: String,
    isVideo: Boolean,
    startIn: Long,
    startOut: Long,
    showSave: Boolean,
    onCancel: () -> Unit,
    onDone: (inMs: Long, outMs: Long, srcMs: Long, save: Boolean) -> Unit
) {
    val context = LocalContext.current
    var peaks by remember { mutableStateOf<FloatArray?>(null) }
    var srcMs by remember { mutableStateOf(0L) }
    var failed by remember { mutableStateOf(false) }
    var inMs by remember { mutableStateOf(startIn) }
    var outMs by remember { mutableStateOf(startOut) }
    var save by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableStateOf(startIn) }
    val player = remember { ExoPlayer.Builder(context).build() }

    LaunchedEffect(source) {
        player.setMediaItem(MediaItem.fromUri(source))
        player.prepare()
        player.seekTo(startIn)
        val result = withContext(Dispatchers.IO) {
            val pcm = File(context.cacheDir, "trim_" + UUID.randomUUID().toString() + ".pcm")
            val r = if (decodeToPcm(context, source, pcm)) Pair(audioPeaks(pcm), pcmDurationMs(pcm)) else null
            pcm.delete()
            r
        }
        if (result == null || result.second < MIN_MS) {
            failed = true
        } else {
            peaks = result.first
            srcMs = result.second
            if (outMs <= 0L || outMs > srcMs) outMs = srcMs
            if (inMs >= outMs) inMs = 0L
        }
    }
    DisposableEffect(Unit) {
        onDispose { player.release() }
    }
    LaunchedEffect(playing) {
        while (playing) {
            position = player.currentPosition
            if (position >= outMs || position >= srcMs - 30L) {
                player.pause()
                player.seekTo(inMs)
                position = inMs
                playing = false
            }
            delay(40)
        }
    }

    fun togglePlay() {
        if (srcMs <= 0L) return
        if (playing) {
            player.pause()
            playing = false
        } else {
            if (position < inMs || position >= outMs - 100L) player.seekTo(inMs)
            player.play()
            playing = true
        }
    }

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(panelBg)) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (isVideo) {
                    AndroidView(
                        factory = { ctx ->
                            val view = PlayerView(ctx)
                            view.useController = false
                            view.player = player
                            view
                        },
                        modifier = Modifier.fillMaxWidth().height(320.dp)
                    )
                } else {
                    Text("♪", color = strip, fontSize = 90.sp)
                }
                if (!playing) {
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(Color(0xD9FFFFFF)).clickable { togglePlay() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("▶", color = Color(0xFF222222), fontSize = 24.sp)
                    }
                } else {
                    Box(Modifier.fillMaxSize().clickable { togglePlay() })
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "✕", color = Color.White, fontSize = 22.sp,
                    modifier = Modifier.clickable { onCancel() }.padding(14.dp)
                )
                Text(
                    title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                )
                Text(
                    "✓", color = if (srcMs > 0L) Color.White else Color.Gray, fontSize = 26.sp,
                    modifier = Modifier.clickable {
                        if (srcMs > 0L) onDone(inMs, outMs, srcMs, save)
                    }.padding(14.dp)
                )
            }

            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                Spacer(Modifier.weight(1f))
                Text(audioTime(if (playing) position else inMs), color = strip, fontSize = 13.sp)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    Text(
                        "Total " + audioTime(if (srcMs > 0L) outMs - inMs else 0L),
                        color = strip, fontSize = 13.sp
                    )
                }
            }

            Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
                if (failed) {
                    Text("Is file mein awaaz nahi mili", color = Color.White, fontSize = 14.sp)
                } else if (srcMs <= 0L) {
                    CircularProgressIndicator(Modifier.size(26.dp), color = strip, strokeWidth = 2.dp)
                } else {
                    Canvas(
                        Modifier.fillMaxSize().padding(horizontal = 8.dp).pointerInput(srcMs) {
                            val handle = 22.dp.toPx()
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                val room = size.width - handle * 2f
                                val inX = handle + room * inMs / srcMs
                                val outX = handle + room * outMs / srcMs
                                val left = abs(down.position.x - (inX - handle / 2f)) <=
                                    abs(down.position.x - (outX + handle / 2f))
                                val grabbed = if (left) inMs else outMs
                                player.pause()
                                playing = false
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    val moved = ((change.position.x - down.position.x) / room * srcMs).toLong()
                                    if (left) {
                                        inMs = (grabbed + moved).coerceIn(0L, outMs - MIN_MS)
                                        player.seekTo(inMs)
                                        position = inMs
                                    } else {
                                        outMs = (grabbed + moved).coerceIn(inMs + MIN_MS, srcMs)
                                        player.seekTo(max(inMs, outMs - 1000L))
                                    }
                                    change.consume()
                                }
                                player.seekTo(inMs)
                                position = inMs
                            }
                        }
                    ) {
                        val handle = 22.dp.toPx()
                        val room = size.width - handle * 2f
                        val inX = handle + room * inMs / srcMs
                        val outX = handle + room * outMs / srcMs
                        drawRect(Color(0xFF3A3A3A), Offset(handle, 0f), Size(room, size.height))
                        drawRect(strip, Offset(inX, 0f), Size(outX - inX, size.height))
                        wave(peaks, handle, handle + room, 0f, srcMs.toFloat(), size.height / 2f, size.height * 0.8f, stripWave)
                        for (x in listOf(inX - handle, outX)) {
                            drawRoundRect(Color.White, Offset(x, 0f), Size(handle, size.height), CornerRadius(6.dp.toPx()))
                        }
                        drawLine(Color.Black, Offset(inX - handle * 0.4f, size.height * 0.38f), Offset(inX - handle * 0.65f, size.height * 0.5f), 3.dp.toPx())
                        drawLine(Color.Black, Offset(inX - handle * 0.65f, size.height * 0.5f), Offset(inX - handle * 0.4f, size.height * 0.62f), 3.dp.toPx())
                        drawLine(Color.Black, Offset(outX + handle * 0.4f, size.height * 0.38f), Offset(outX + handle * 0.65f, size.height * 0.5f), 3.dp.toPx())
                        drawLine(Color.Black, Offset(outX + handle * 0.65f, size.height * 0.5f), Offset(outX + handle * 0.4f, size.height * 0.62f), 3.dp.toPx())
                        if (playing) {
                            val px = handle + room * position / srcMs
                            drawLine(Color.White, Offset(px, 0f), Offset(px, size.height), 2.dp.toPx())
                        }
                    }
                }
            }

            if (showSave) {
                Row(
                    Modifier.fillMaxWidth().clickable { save = !save }.padding(vertical = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (save) "◉" else "○", color = strip, fontSize = 22.sp)
                    Spacer(Modifier.width(10.dp))
                    Text("Save extracted audio", color = strip, fontSize = 15.sp)
                }
            } else {
                Spacer(Modifier.height(36.dp))
            }
        }
    }
}

// ---------------- timeline par audio pattiyan ----------------

private fun lanesOf(clips: List<AudioClip>): Map<String, Int> {
    val ends = ArrayList<Long>()
    val result = HashMap<String, Int>()
    for (c in clips.sortedBy { it.startMs }) {
        var lane = ends.indexOfFirst { it <= c.startMs }
        if (lane < 0) {
            ends.add(0L)
            lane = ends.size - 1
        }
        ends[lane] = c.startMs + c.lenMs
        result[c.id] = min(lane, MAX_LANES - 1)
    }
    return result
}

@Composable
private fun AudioButton(icon: String, label: String, enabled: Boolean, color: Color = Color.White, onClick: () -> Unit) {
    val tint = if (enabled) color else Color(0xFF666666)
    Column(
        Modifier.width(66.dp).clickable { if (enabled) onClick() }.padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(icon, color = tint, fontSize = 21.sp, maxLines = 1)
        Text(label, color = tint, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
fun AudioEditor(
    projectDir: File,
    clips: List<AudioClip>,
    totalMs: Long,
    playMs: Long,
    playing: Boolean,
    selected: String?,
    videoMuted: Boolean,
    onSelect: (String?) -> Unit,
    onChange: (List<AudioClip>) -> Unit,
    onSeek: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleMute: () -> Unit,
    onAddMusic: () -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val waves = remember { mutableStateMapOf<String, FloatArray>() }
    var draft by remember { mutableStateOf<AudioClip?>(null) }
    var volumeOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }

    LaunchedEffect(clips.map { it.file }) {
        for (name in clips.map { it.file }.distinct()) {
            if (waves.containsKey(name)) continue
            val peaks = withContext(Dispatchers.IO) { pcmFor(context, projectDir, name)?.let { audioPeaks(it) } }
            if (peaks != null) waves[name] = peaks
        }
    }
    LaunchedEffect(clips) { draft = null }

    val chosen = clips.firstOrNull { it.id == selected }
    val shown = clips.map { c -> draft?.takeIf { it.id == c.id } ?: c }
    val lanes = lanesOf(clips)
    val laneCount = max(1, (lanes.values.maxOrNull() ?: 0) + 1)

    val nowShown by rememberUpdatedState(shown)
    val nowClips by rememberUpdatedState(clips)
    val nowLanes by rememberUpdatedState(lanes)
    val nowLaneCount by rememberUpdatedState(laneCount)
    val nowSelected by rememberUpdatedState(selected)
    val nowPlay by rememberUpdatedState(playMs)
    val nowTotal by rememberUpdatedState(totalMs)
    val select by rememberUpdatedState(onSelect)
    val change by rememberUpdatedState(onChange)
    val seek by rememberUpdatedState(onSeek)
    val mute by rememberUpdatedState(onToggleMute)

    fun replace(clip: AudioClip) = onChange(clips.map { if (it.id == clip.id) clip else it })

    val canSplit = chosen != null && playMs - chosen.startMs >= MIN_MS &&
        chosen.startMs + chosen.lenMs - playMs >= MIN_MS

    Column(
        Modifier.fillMaxWidth().background(panelBg).pointerInput(Unit) { detectTapGestures { } }
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("↶", color = Color.White, fontSize = 24.sp, modifier = Modifier.clickable { onUndo() }.padding(10.dp))
            Text("↷", color = Color.White, fontSize = 24.sp, modifier = Modifier.clickable { onRedo() }.padding(10.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    if (playing) "⏸" else "▶", color = Color.White, fontSize = 22.sp,
                    modifier = Modifier.clickable { onPlayPause() }.padding(horizontal = 24.dp, vertical = 8.dp)
                )
            }
            Text("✓", color = Color.White, fontSize = 26.sp, modifier = Modifier.clickable { onDone() }.padding(10.dp))
        }

        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
            AudioButton("♫+", "Music", true, Color(0xFFB98ADB)) { onAddMusic() }
            AudioButton("✎", "Edit", chosen != null) { editing = true }
            AudioButton("🔊", "Volume", chosen != null) { volumeOpen = !volumeOpen }
            AudioButton("◫", "Split", canSplit) {
                val c = chosen
                if (c != null) {
                    val cut = c.inMs + (playMs - c.startMs)
                    val second = c.copy(id = UUID.randomUUID().toString(), startMs = playMs, inMs = cut)
                    onChange(clips.flatMap { if (it.id == c.id) listOf(c.copy(outMs = cut), second) else listOf(it) })
                }
            }
            AudioButton("⧉", "Duplicate", chosen != null) {
                val c = chosen
                if (c != null) {
                    val copy = c.copy(id = UUID.randomUUID().toString(), startMs = c.startMs + c.lenMs)
                    onChange(clips + copy)
                    onSelect(copy.id)
                }
            }
            AudioButton("❐", "Copy", chosen != null) {
                val c = chosen
                if (c != null) {
                    val copy = c.copy(id = UUID.randomUUID().toString())
                    onChange(clips + copy)
                    onSelect(copy.id)
                }
            }
            AudioButton("🗑", "Delete", chosen != null) {
                val c = chosen
                if (c != null) {
                    onChange(clips.filter { it.id != c.id })
                    onSelect(null)
                }
            }
        }

        if (volumeOpen && chosen != null) {
            var volume by remember(chosen.id, chosen.volume) { mutableStateOf(chosen.volume) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = volume,
                    onValueChange = { volume = it },
                    onValueChangeFinished = { replace(chosen.copy(volume = volume)) },
                    valueRange = 0f..2f,
                    colors = SliderDefaults.colors(thumbColor = strip, activeTrackColor = strip),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    (volume * 100).toInt().toString() + "%", color = Color.White, fontSize = 13.sp,
                    textAlign = TextAlign.End, modifier = Modifier.width(48.dp)
                )
            }
        }

        val laneDp = 36
        Canvas(
            Modifier
                .fillMaxWidth()
                .height((laneCount * laneDp + 56).dp)
                .pointerInput(Unit) {
                    val pxPerMs = 48.dp.toPx() / 1000f
                    val laneH = laneDp.dp.toPx()
                    val handle = 18.dp.toPx()
                    val slop = 8.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        val x = down.position.x
                        val y = down.position.y
                        val mid = size.width / 2f
                        val playAtDown = nowPlay
                        fun left(c: AudioClip) = mid + (c.startMs - playAtDown) * pxPerMs
                        fun right(c: AudioClip) = left(c) + c.lenMs * pxPerMs
                        val lane = (y / laneH).toInt()
                        val sel = nowShown.firstOrNull { it.id == nowSelected }
                        val onSelLane = sel != null && lane == nowLanes[sel.id]
                        // 1 = bayan handle, 2 = dayan handle, 3 = patti, 0 = khali jagah
                        var mode = 0
                        var target: AudioClip? = null
                        if (sel != null && onSelLane && x >= left(sel) - handle && x <= left(sel) + slop) {
                            mode = 1
                            target = sel
                        } else if (sel != null && onSelLane && x >= right(sel) - slop && x <= right(sel) + handle) {
                            mode = 2
                            target = sel
                        } else {
                            val hit = nowShown.lastOrNull { nowLanes[it.id] == lane && x >= left(it) && x <= right(it) }
                            if (hit != null) {
                                mode = 3
                                target = hit
                            }
                        }
                        val videoTop = nowLaneCount * laneH
                        var moved = false
                        var result: AudioClip? = null
                        while (true) {
                            val event = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!event.pressed) break
                            val dx = event.position.x - x
                            if (abs(dx) > slop) moved = true
                            if (!moved) continue
                            event.consume()
                            val t = target
                            val delta = (dx / pxPerMs).toLong()
                            // bina chuni patti ko pakad kar kheenchne par timeline chalti hai
                            if (t == null || (mode == 3 && t.id != nowSelected)) {
                                seek((playAtDown - delta).coerceIn(0L, max(0L, nowTotal)))
                                continue
                            }
                            result = when (mode) {
                                1 -> {
                                    val d = delta.coerceIn(max(-t.inMs, -t.startMs), t.lenMs - MIN_MS)
                                    t.copy(startMs = t.startMs + d, inMs = t.inMs + d)
                                }
                                2 -> t.copy(outMs = (t.outMs + delta).coerceIn(t.inMs + MIN_MS, max(t.inMs + MIN_MS, t.srcMs)))
                                else -> t.copy(startMs = (t.startMs + delta).coerceIn(0L, max(0L, nowTotal - MIN_MS)))
                            }
                            draft = result
                        }
                        val done = result
                        if (done != null) {
                            change(nowClips.map { if (it.id == done.id) done else it })
                        } else if (!moved) {
                            val t = target
                            if (t != null) {
                                select(t.id)
                            } else if (y >= videoTop && y <= videoTop + 30.dp.toPx() && x >= mid - playAtDown * pxPerMs) {
                                mute()
                            } else {
                                select(null)
                            }
                        }
                    }
                }
        ) {
            val pxPerMs = 48.dp.toPx() / 1000f
            val laneH = laneDp.dp.toPx()
            val handle = 18.dp.toPx()
            val mid = size.width / 2f
            val names = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            names.color = 0xFF1A1020.toInt()
            names.textSize = 11.sp.toPx()

            for (c in shown) {
                val left = mid + (c.startMs - playMs) * pxPerMs
                val right = left + c.lenMs * pxPerMs
                if (right < -handle || left > size.width + handle) continue
                val top = (lanes[c.id] ?: 0) * laneH + 2.dp.toPx()
                val h = laneH - 4.dp.toPx()
                drawRoundRect(strip, Offset(left, top), Size(right - left, h), CornerRadius(4.dp.toPx()))
                wave(waves[c.file], left, right, c.inMs.toFloat(), c.outMs.toFloat(), top + h * 0.62f, h * 0.65f, stripWave)
                drawIntoCanvas { canvas ->
                    val n = canvas.nativeCanvas
                    n.save()
                    n.clipRect(left, top, right, top + h)
                    n.drawText(c.name, max(left, 0f) + 6.dp.toPx(), top + 12.dp.toPx(), names)
                    n.restore()
                }
                if (c.id == selected) {
                    drawRect(Color.White, Offset(left, top), Size(right - left, 2.dp.toPx()))
                    drawRect(Color.White, Offset(left, top + h - 2.dp.toPx()), Size(right - left, 2.dp.toPx()))
                    drawRoundRect(Color.White, Offset(left - handle, top), Size(handle, h), CornerRadius(4.dp.toPx()))
                    drawRoundRect(Color.White, Offset(right, top), Size(handle, h), CornerRadius(4.dp.toPx()))
                    for (hx in listOf(left - handle / 2f, right + handle / 2f)) {
                        drawLine(Color.Black, Offset(hx, top + h * 0.3f), Offset(hx, top + h * 0.7f), 3.dp.toPx())
                    }
                }
            }

            // video ki patti (dabane par video ki awaaz band / chalu)
            val videoTop = laneCount * laneH
            val videoLeft = mid - playMs * pxPerMs
            drawRoundRect(
                Color(0xFF4A4F7A), Offset(videoLeft, videoTop + 4.dp.toPx()),
                Size(totalMs * pxPerMs, 26.dp.toPx()), CornerRadius(4.dp.toPx())
            )
            drawIntoCanvas { canvas ->
                val n = canvas.nativeCanvas
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                p.color = 0xFFFFE94D.toInt()
                p.textSize = 11.sp.toPx()
                n.drawText(
                    if (videoMuted) "Video ki awaaz: BAND (chalu karne ko dabao)" else "Video ki awaaz: CHALU (band karne ko dabao)",
                    max(videoLeft, 0f) + 8.dp.toPx(), videoTop + 21.dp.toPx(), p
                )
                p.color = 0xFF9A9A9E.toInt()
                p.textAlign = android.graphics.Paint.Align.CENTER
                var sec = 0L
                while (sec * 1000L <= totalMs) {
                    val tx = videoLeft + sec * 1000f * pxPerMs
                    if (tx > -40f && tx < size.width + 40f) {
                        n.drawText(audioTime(sec * 1000L).substringBefore('.'), tx, videoTop + 46.dp.toPx(), p)
                    }
                    sec += 2L
                }
            }
            drawLine(Color.White, Offset(mid, 0f), Offset(mid, videoTop + 34.dp.toPx()), 2.dp.toPx())
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
            Spacer(Modifier.weight(1f))
            Text(audioTime(playMs), color = Color.White, fontSize = 12.sp)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text(audioTime(totalMs), color = Color(0xFF9A9A9E), fontSize = 12.sp)
            }
        }
    }

    if (editing && chosen != null) {
        AudioTrimScreen(
            source = Uri.fromFile(File(File(projectDir, "audio"), chosen.file)),
            title = "Edit audio",
            isVideo = false,
            startIn = chosen.inMs,
            startOut = chosen.outMs,
            showSave = false,
            onCancel = { editing = false },
            onDone = { inMs, outMs, srcMs, _ ->
                replace(chosen.copy(inMs = inMs, outMs = outMs, srcMs = srcMs))
                editing = false
            }
        )
    }
}
