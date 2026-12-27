package com.clipforge.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.LayoutInflater
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// InShot jaisa Crop

private const val MIN_CUT = 0.1f

// picture ka bacha hua hissa: left, top, right, bottom (0 se 1)
data class Cut(val l: Float = 0f, val t: Float = 0f, val r: Float = 1f, val b: Float = 1f) {
    val w: Float
        get() = r - l
    val h: Float
        get() = b - t
    val full: Boolean
        get() = l <= 0.002f && t <= 0.002f && r >= 0.998f && b >= 0.998f

    fun text(): String = if (full) "" else "$l,$t,$r,$b"

    fun sizeOf(src: IntSize): IntSize =
        if (full || src.width <= 0 || src.height <= 0) src
        else IntSize(max(1, (src.width * w).roundToInt()), max(1, (src.height * h).roundToInt()))
}

fun parseCut(text: String): Cut {
    if (text.isEmpty()) return Cut()
    val p = text.split(",").mapNotNull { it.toFloatOrNull() }
    if (p.size != 4) return Cut()
    val l = p[0].coerceIn(0f, 1f - MIN_CUT)
    val t = p[1].coerceIn(0f, 1f - MIN_CUT)
    return Cut(l, t, p[2].coerceIn(min(1f, l + MIN_CUT), 1f), p[3].coerceIn(min(1f, t + MIN_CUT), 1f))
}

// andar ki cheez ka sirf kata hua hissa dikhata hai
@Composable
fun CropBox(cut: Cut, modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier.clipToBounds()) { measurables, constraints ->
        val w = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
        val h = if (constraints.hasBoundedHeight) constraints.maxHeight else constraints.minHeight
        val fw = if (cut.full) w else (w / cut.w).roundToInt()
        val fh = if (cut.full) h else (h / cut.h).roundToInt()
        val placed = measurables.map { it.measure(Constraints.fixed(max(1, fw), max(1, fh))) }
        layout(w, h) {
            val x = if (cut.full) 0 else -(cut.l * fw).roundToInt()
            val y = if (cut.full) 0 else -(cut.t * fh).roundToInt()
            placed.forEach { it.place(x, y) }
        }
    }
}

// photo PIP ke liye kati hui nayi file banata hai. Background thread par chalana.
fun bakeCrop(folder: File, source: String, crop: String): String? {
    return try {
        val file = File(folder, source)
        val bounds = BitmapFactory.Options()
        bounds.inJustDecodeBounds = true
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > 3000) sample *= 2
        val options = BitmapFactory.Options()
        options.inSampleSize = sample
        val src = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
        val cut = parseCut(crop)
        val x = (cut.l * src.width).toInt().coerceIn(0, src.width - 1)
        val y = (cut.t * src.height).toInt().coerceIn(0, src.height - 1)
        val w = (cut.w * src.width).roundToInt().coerceIn(1, src.width - x)
        val h = (cut.h * src.height).roundToInt().coerceIn(1, src.height - y)
        val part = Bitmap.createBitmap(src, x, y, w, h)
        val name = "crop_" + UUID.randomUUID().toString() + ".png"
        FileOutputStream(File(folder, name)).use { part.compress(Bitmap.CompressFormat.PNG, 100, it) }
        name
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }
}

private fun mediaSize(file: File, isVideo: Boolean): IntSize {
    return try {
        if (isVideo) {
            val m = MediaMetadataRetriever()
            try {
                m.setDataSource(file.absolutePath)
                val w = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val h = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val rot = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                if (rot == 90 || rot == 270) IntSize(h, w) else IntSize(w, h)
            } finally {
                m.release()
            }
        } else {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            BitmapFactory.decodeFile(file.absolutePath, o)
            IntSize(o.outWidth, o.outHeight)
        }
    } catch (e: Exception) {
        IntSize.Zero
    }
}

// k = chaudai/unchai (fraction mein); beech mein sabse bada hissa
private fun centered(k: Float): Cut {
    val w = min(1f, k)
    val h = min(1f, 1f / k)
    val fw = w.coerceIn(MIN_CUT, 1f)
    val fh = h.coerceIn(MIN_CUT, 1f)
    return Cut((1f - fw) / 2f, (1f - fh) / 2f, (1f + fw) / 2f, (1f + fh) / 2f)
}

// sx: -1 baya, 1 daya, 0 koi nahi; sy: -1 upar, 1 neeche. dx/dy fraction mein. k <= 0 matlab Free
private fun dragged(s: Cut, sx: Int, sy: Int, dx: Float, dy: Float, k: Float): Cut {
    if (sx == 0 && sy == 0) {
        val nl = (s.l + dx).coerceIn(0f, max(0f, 1f - s.w))
        val nt = (s.t + dy).coerceIn(0f, max(0f, 1f - s.h))
        return Cut(nl, nt, nl + s.w, nt + s.h)
    }
    if (k <= 0f) {
        var l = s.l
        var t = s.t
        var r = s.r
        var b = s.b
        if (sx < 0) l = (s.l + dx).coerceIn(0f, max(0f, s.r - MIN_CUT))
        if (sx > 0) r = (s.r + dx).coerceIn(min(1f, s.l + MIN_CUT), 1f)
        if (sy < 0) t = (s.t + dy).coerceIn(0f, max(0f, s.b - MIN_CUT))
        if (sy > 0) b = (s.b + dy).coerceIn(min(1f, s.t + MIN_CUT), 1f)
        return Cut(l, t, r, b)
    }
    val want = if (sx != 0) s.w + sx * dx else (s.h + sy * dy) * k
    val ax = if (sx > 0) s.l else if (sx < 0) s.r else (s.l + s.r) / 2f
    val ay = if (sy > 0) s.t else if (sy < 0) s.b else (s.t + s.b) / 2f
    val roomW = if (sx > 0) 1f - ax else if (sx < 0) ax else 2f * min(ax, 1f - ax)
    val roomH = if (sy > 0) 1f - ay else if (sy < 0) ay else 2f * min(ay, 1f - ay)
    val most = min(roomW, roomH * k)
    val least = max(MIN_CUT, MIN_CUT * k)
    val w = want.coerceIn(min(least, most), most)
    val h = w / k
    val l = if (sx > 0) ax else if (sx < 0) ax - w else ax - w / 2f
    val t = if (sy > 0) ay else if (sy < 0) ay - h else ay - h / 2f
    return Cut(max(0f, l), max(0f, t), min(1f, l + w), min(1f, t + h))
}

private val ratioList = listOf(
    "Free" to 0f,
    "Original" to -1f,
    "1:1" to 1f,
    "4:5" to 0.8f,
    "9:16" to 9f / 16f,
    "16:9" to 16f / 9f,
    "4:3" to 4f / 3f,
    "3:4" to 0.75f
)

@Composable
fun CropScreen(
    file: File,
    isVideo: Boolean,
    startMs: Long,
    endMs: Long,
    crop: String,
    onCancel: () -> Unit,
    onDone: (crop: String, srcW: Int, srcH: Int) -> Unit
) {
    val context = LocalContext.current
    var src by remember { mutableStateOf(IntSize.Zero) }
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    var cut by remember { mutableStateOf(parseCut(crop)) }
    var ratio by remember { mutableStateOf("Free") }
    var playing by remember { mutableStateOf(false) }
    val player = remember { if (isVideo) ExoPlayer.Builder(context).build() else null }

    LaunchedEffect(file) {
        src = withContext(Dispatchers.IO) { mediaSize(file, isVideo) }
        if (isVideo) {
            player?.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            player?.prepare()
            player?.seekTo(startMs)
        } else {
            picture = withContext(Dispatchers.IO) { loadThumb(file, 1080) }
        }
    }
    DisposableEffect(Unit) {
        onDispose { player?.release() }
    }
    LaunchedEffect(playing) {
        while (playing && player != null) {
            val over = endMs > startMs && player.currentPosition >= endMs
            if (over || player.playbackState == androidx.media3.common.Player.STATE_ENDED) {
                player.pause()
                player.seekTo(startMs)
                playing = false
            }
            delay(40)
        }
    }

    // chune hue ratio ka k (chaudai/unchai fraction mein)
    fun lockK(): Float {
        val value = ratioList.firstOrNull { it.first == ratio }?.second ?: 0f
        if (value == 0f || src.width <= 0 || src.height <= 0) return 0f
        if (value < 0f) return 1f
        return value * src.height / src.width
    }

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF242424))) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp, bottom = 8.dp)) {
                val density = LocalDensity.current
                val areaW = constraints.maxWidth.toFloat()
                val areaH = constraints.maxHeight.toFloat()
                val margin = with(density) { 40.dp.toPx() }
                if (src.width > 0 && src.height > 0) {
                    val scale = min((areaW - margin * 2f) / src.width, (areaH - margin * 0.6f) / src.height)
                    val fw = max(1f, src.width * scale)
                    val fh = max(1f, src.height * scale)
                    val ox = (areaW - fw) / 2f
                    val oy = (areaH - fh) / 2f

                    Box(
                        Modifier
                            .offset(with(density) { ox.toDp() }, with(density) { oy.toDp() })
                            .size(with(density) { fw.toDp() }, with(density) { fh.toDp() })
                    ) {
                        if (player != null) {
                            AndroidView(
                                factory = { ctx ->
                                    val v = LayoutInflater.from(ctx)
                                        .inflate(R.layout.player_texture, null, false) as PlayerView
                                    v.player = player
                                    v
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            val b = picture
                            if (b != null) {
                                Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                            }
                        }
                    }

                    Canvas(
                        Modifier.fillMaxSize().pointerInput(fw, fh, ox, oy) {
                            val slop = 30.dp.toPx()
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                val start = cut
                                val x = down.position.x
                                val y = down.position.y
                                val l = ox + start.l * fw
                                val r = ox + start.r * fw
                                val t = oy + start.t * fh
                                val b = oy + start.b * fh
                                val inX = x > l - slop && x < r + slop
                                val inY = y > t - slop && y < b + slop
                                var hx = 0
                                var hy = 0
                                if (inX && inY) {
                                    if (abs(x - l) < slop && abs(x - l) <= abs(x - r)) hx = -1
                                    else if (abs(x - r) < slop) hx = 1
                                    if (abs(y - t) < slop && abs(y - t) <= abs(y - b)) hy = -1
                                    else if (abs(y - b) < slop) hy = 1
                                    val k = lockK()
                                    while (true) {
                                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        cut = dragged(start, hx, hy, (change.position.x - x) / fw, (change.position.y - y) / fh, k)
                                        change.consume()
                                    }
                                }
                            }
                        }
                    ) {
                        val l = ox + cut.l * fw
                        val r = ox + cut.r * fw
                        val t = oy + cut.t * fh
                        val b = oy + cut.b * fh
                        val dim = Color(0x99000000)
                        drawRect(dim, Offset(ox, oy), Size(fw, t - oy))
                        drawRect(dim, Offset(ox, b), Size(fw, oy + fh - b))
                        drawRect(dim, Offset(ox, t), Size(l - ox, b - t))
                        drawRect(dim, Offset(r, t), Size(ox + fw - r, b - t))
                        drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(2.dp.toPx()))
                        for (i in 1..2) {
                            val gx = l + (r - l) * i / 3f
                            val gy = t + (b - t) * i / 3f
                            drawLine(Color(0xCCFFFFFF), Offset(gx, t), Offset(gx, b), 1.dp.toPx())
                            drawLine(Color(0xCCFFFFFF), Offset(l, gy), Offset(r, gy), 1.dp.toPx())
                        }
                        val len = min(20.dp.toPx(), min(r - l, b - t) / 3f)
                        val thick = 6.dp.toPx()
                        for ((cx, dirX) in listOf(l to 1f, r to -1f)) {
                            for ((cy, dirY) in listOf(t to 1f, b to -1f)) {
                                drawLine(Color.White, Offset(cx - dirX * thick / 2f, cy), Offset(cx + dirX * len, cy), thick)
                                drawLine(Color.White, Offset(cx, cy - dirY * thick / 2f), Offset(cx, cy + dirY * len), thick)
                            }
                        }
                        val mx = (l + r) / 2f
                        val my = (t + b) / 2f
                        drawLine(Color.White, Offset(mx - len * 0.7f, t), Offset(mx + len * 0.7f, t), thick)
                        drawLine(Color.White, Offset(mx - len * 0.7f, b), Offset(mx + len * 0.7f, b), thick)
                        drawLine(Color.White, Offset(l, my - len * 0.7f), Offset(l, my + len * 0.7f), thick)
                        drawLine(Color.White, Offset(r, my - len * 0.7f), Offset(r, my + len * 0.7f), thick)
                    }

                    // beech mein size (pixel)
                    val label = "" + (src.width * cut.w).roundToInt() + "x" + (src.height * cut.h).roundToInt()
                    Box(
                        Modifier
                            .offset(
                                with(density) { (ox + cut.l * fw).toDp() },
                                with(density) { (oy + cut.t * fh).toDp() }
                            )
                            .size(
                                with(density) { (cut.w * fw).toDp() },
                                with(density) { (cut.h * fh).toDp() }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "⟲", color = Color.White, fontSize = 28.sp,
                    modifier = Modifier.clickable {
                        cut = Cut()
                        ratio = "Free"
                    }.padding(12.dp)
                )
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
                    if (player != null) {
                        Text(
                            "⏮", color = Color.White, fontSize = 22.sp,
                            modifier = Modifier.clickable { player.seekTo(startMs) }.padding(horizontal = 22.dp, vertical = 12.dp)
                        )
                        Text(
                            if (playing) "⏸" else "▶", color = Color.White, fontSize = 22.sp,
                            modifier = Modifier.clickable {
                                if (playing) player.pause() else player.play()
                                playing = !playing
                            }.padding(horizontal = 22.dp, vertical = 12.dp)
                        )
                    }
                }
                Text(
                    "✓", color = Color.White, fontSize = 28.sp,
                    modifier = Modifier.clickable {
                        if (src.width > 0 && src.height > 0) onDone(cut.text(), src.width, src.height) else onCancel()
                    }.padding(12.dp)
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for ((name, value) in ratioList) {
                    val on = ratio == name
                    Column(
                        Modifier
                            .width(68.dp)
                            .height(72.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (on) Color.White else Color(0xFF3D3D3D))
                            .clickable {
                                ratio = name
                                if (value != 0f && src.width > 0 && src.height > 0) {
                                    cut = centered(lockK())
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        val tint = if (on) Color.Black else Color(0xFFB0B0B0)
                        val shape = if (value > 0f) value else 1f
                        Canvas(Modifier.size(26.dp)) {
                            val w = if (shape >= 1f) size.width else size.width * shape
                            val h = if (shape >= 1f) size.height / shape else size.height
                            drawRect(
                                tint,
                                Offset((size.width - w) / 2f, (size.height - h) / 2f),
                                Size(w, h),
                                style = Stroke(2.dp.toPx())
                            )
                        }
                        Text(name, color = tint, fontSize = 12.sp, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
