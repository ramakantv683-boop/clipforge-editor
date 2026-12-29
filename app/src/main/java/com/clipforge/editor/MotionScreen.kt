package com.clipforge.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlaySettings
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val motionGreen = Color(0xFF2ECC71)

// ---------- project mein save hone wali setting ----------

class MotionSpec(
    val anim: Int,
    val speed: Float,
    val range: Float,
    val angle: Float,
    val ease: Int,
    val strokes: List<MotionStroke>
) {
    fun text(): String {
        val o = JSONObject()
        // naam se save: list badle to bhi sahi animation mile
        o.put("name", motionAnims.getOrNull(anim)?.name ?: "")
        o.put("speed", speed.toDouble())
        o.put("range", range.toDouble())
        o.put("angle", angle.toDouble())
        o.put("ease", ease)
        val all = JSONArray()
        for (s in strokes) {
            val one = JSONArray()
            one.put(s.width.toDouble())
            for (v in s.points) one.put((v * 10000f).roundToInt() / 10000.0)
            all.put(one)
        }
        o.put("strokes", all)
        return o.toString()
    }
}

fun parseMotion(text: String): MotionSpec? {
    if (text.isEmpty()) return null
    return try {
        val o = JSONObject(text)
        val name = o.optString("name", "")
        val all = o.optJSONArray("strokes") ?: JSONArray()
        val strokes = ArrayList<MotionStroke>()
        for (i in 0 until all.length()) {
            val one = all.getJSONArray(i)
            val pts = ArrayList<Float>()
            for (j in 1 until one.length()) pts.add(one.getDouble(j).toFloat())
            strokes.add(MotionStroke(one.getDouble(0).toFloat(), pts))
        }
        MotionSpec(
            motionAnims.indexOfFirst { it.name == name },
            o.optDouble("speed", 0.7).toFloat(),
            o.optDouble("range", 10.0).toFloat(),
            o.optDouble("angle", 3.5).toFloat(),
            o.optInt("ease", 1),
            strokes
        )
    } catch (e: Exception) {
        null
    }
}

// photo ko lambi side "longest" tak chhota karke kholo
fun loadMotionBitmap(file: File, longest: Int): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options()
        bounds.inJustDecodeBounds = true
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val side = max(bounds.outWidth, bounds.outHeight)
        if (side <= 0) return null
        val options = BitmapFactory.Options()
        options.inSampleSize = 1
        while (side / (options.inSampleSize * 2) >= longest) options.inSampleSize *= 2
        val raw = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
        val k = min(1f, longest.toFloat() / max(raw.width, raw.height))
        val w = max(1, (raw.width * k).roundToInt())
        val h = max(1, (raw.height * k).roundToInt())
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(raw, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        raw.recycle()
        out
    } catch (e: Throwable) {
        null
    }
}

// ---------- abhi jo photo edit ho rahi hai ----------

object MotionEdit {
    var targetId by mutableStateOf<String?>(null)
    var anim by mutableStateOf(-1)
    var previewing by mutableStateOf(false)
    var speed by mutableStateOf(0.7f)
    var range by mutableStateOf(10f)
    var angle by mutableStateOf(3.5f)
    var ease by mutableStateOf(1)
    var brush by mutableStateOf(30f)
    var zoom by mutableStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)
    var strokeVersion by mutableStateOf(0)
    val strokes = mutableStateListOf<MotionStroke>()
    var zooming = false

    fun start(ov: Overlay) {
        val spec = parseMotion(ov.motion)
        anim = spec?.anim ?: -1
        previewing = anim >= 0
        speed = spec?.speed ?: 0.7f
        range = spec?.range ?: 10f
        angle = spec?.angle ?: 3.5f
        ease = spec?.ease ?: 1
        strokes.clear()
        if (spec != null) strokes.addAll(spec.strokes)
        resetZoom()
        zooming = false
        targetId = ov.id
    }

    fun resetZoom() {
        zoom = 1f
        pan = Offset.Zero
    }

    fun stop() {
        targetId = null
        resetZoom()
    }

    // "" = koi animation nahi
    fun result(): String =
        if (anim < 0) "" else MotionSpec(anim, speed, range, angle, ease, strokes.toList()).text()
}

// preview par do ungli se zoom aur sarkana
fun Modifier.motionZoomGesture(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        MotionEdit.zooming = false
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.count { it.pressed } >= 2) {
                MotionEdit.zooming = true
                val center = Offset(size.width / 2f, size.height / 2f)
                val point = event.calculateCentroid()
                if (point != Offset.Unspecified) {
                    val mid = point - center
                    val old = MotionEdit.zoom
                    val new = (old * event.calculateZoom()).coerceIn(1f, 6f)
                    MotionEdit.pan = if (new <= 1f) Offset.Zero
                    else mid - (mid - MotionEdit.pan) * (new / old) + event.calculatePan()
                    MotionEdit.zoom = new
                }
            }
            if (MotionEdit.zooming) event.changes.forEach { it.consume() }
        } while (event.changes.any { it.pressed })
    }
}

fun Modifier.motionZoomLayer(): Modifier = graphicsLayer {
    scaleX = MotionEdit.zoom
    scaleY = MotionEdit.zoom
    translationX = MotionEdit.pan.x
    translationY = MotionEdit.pan.y
}

// ---------- preview mein PIP photo ----------

@Composable
fun MotionImage(file: File, ov: Overlay, widthDp: Dp, modifier: Modifier) {
    val density = LocalDensity.current
    val editing = MotionEdit.targetId == ov.id
    val saved = remember(ov.motion) { parseMotion(ov.motion) }
    val image by produceState<Bitmap?>(null, file.path) {
        value = withContext(Dispatchers.IO) { loadMotionBitmap(file, 720) }
    }
    val bmp = image ?: return

    val playing = if (editing) MotionEdit.previewing else true
    val anim = if (editing) MotionEdit.anim else saved?.anim ?: -1
    val clock = remember(ov.id) { MotionClock() }
    val painter = remember(clock) { MotionPainter(clock) }
    var frame by remember { mutableStateOf(0) }

    // nayi setting par dheere dheere jao
    clock.targetSpeed = if (editing) MotionEdit.speed else saved?.speed ?: 0.7f
    clock.targetRange = if (editing) MotionEdit.range else saved?.range ?: 10f
    clock.targetAngle = if (editing) MotionEdit.angle else saved?.angle ?: 3.5f
    clock.targetEase = if (editing) MotionEdit.ease else saved?.ease ?: 1

    val layer = remember(bmp, playing, editing, saved) {
        if (!playing) null
        else MotionLayer(bmp, if (editing) MotionEdit.strokes.toList() else saved?.strokes ?: emptyList())
    }

    // app peeche jaye to Compose ka frame apne aap ruk jata hai
    LaunchedEffect(playing) {
        var last = 0L
        while (playing) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else (now - last) / 1_000_000_000f
                last = now
                clock.step(dt)
                frame++
            }
        }
    }

    val heightDp = widthDp * (bmp.height.toFloat() / bmp.width)
    val scaleNow = max(0.05f, ov.sx)
    val touch = if (!editing) {
        Modifier
    } else {
        Modifier.pointerInput(ov.id, scaleNow) {
            awaitEachGesture {
                val down = awaitFirstDown()
                if (MotionEdit.zooming) return@awaitEachGesture
                down.consume()
                val w = size.width.toFloat()
                val h = size.height.toFloat()
                val wide = with(density) { MotionEdit.brush.dp.toPx() } / (MotionEdit.zoom * scaleNow) / w
                val stroke = MotionStroke(wide, mutableListOf(down.position.x / w, down.position.y / h))
                var added = false
                while (true) {
                    val event = awaitPointerEvent()
                    // do ungli aa gayi to yeh nishan mat rakho
                    if (MotionEdit.zooming) {
                        if (added) MotionEdit.strokes.remove(stroke)
                        break
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        if (!added) {
                            MotionEdit.strokes.add(stroke)
                            MotionEdit.previewing = false
                        }
                        break
                    }
                    change.consume()
                    val x = change.position.x / w
                    val y = change.position.y / h
                    stroke.points.add(x)
                    stroke.points.add(y)
                    if (!added) {
                        added = true
                        MotionEdit.strokes.add(stroke)
                        MotionEdit.previewing = false
                    }
                    MotionEdit.strokeVersion++
                }
                MotionEdit.strokeVersion++
            }
        }
    }

    val plain = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    androidx.compose.foundation.Canvas(modifier.size(widthDp, heightDp).then(touch)) {
        // inke badalne par dobara banao
        if (frame < 0 || MotionEdit.strokeVersion < 0) return@Canvas
        drawIntoCanvas {
            val c = it.nativeCanvas
            c.save()
            c.scale(size.width / bmp.width, size.height / bmp.height)
            val alpha = ov.opacity.coerceIn(0f, 1f)
            if (layer != null && anim >= 0) {
                painter.draw(c, layer, anim, alpha)
            } else {
                plain.alpha = (alpha * 255f).toInt()
                c.drawBitmap(bmp, 0f, 0f, plain)
                if (editing && MotionEdit.strokes.isNotEmpty()) {
                    val save = c.saveLayerAlpha(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat(), 115)
                    drawStrokes(c, MotionEdit.strokes, bmp.width.toFloat(), bmp.height.toFloat(), 0xFFFF4F9A.toInt())
                    c.restoreToCount(save)
                }
            }
            c.restore()
        }
    }
}

// ---------- neeche ka panel ----------

@Composable
private fun MotionChip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (on) motionGreen else Color(0xFF343438))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (on) Color.Black else Color.White,
            fontSize = 12.sp,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun MotionSlider(
    label: String,
    value: Float,
    text: String,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 12.sp, modifier = Modifier.width(52.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = motionGreen, activeTrackColor = motionGreen)
        )
        Spacer(Modifier.width(8.dp))
        Text(text, color = Color.White, fontSize = 12.sp, modifier = Modifier.width(30.dp))
    }
}

@Composable
fun MotionPanel(
    settings: Settings,
    onSelect: (String) -> Unit,
    onApply: (String, String) -> Unit,
    onClose: () -> Unit
) {
    val photos = settings.overlays.filter { it.image.isNotEmpty() && it.video.isEmpty() }
    val target = photos.firstOrNull { it.id == MotionEdit.targetId }
    var cat by remember { mutableStateOf("Sab") }

    BackHandler { onClose() }
    DisposableEffect(Unit) {
        onDispose { MotionEdit.stop() }
    }
    // photo hata di gayi (undo) to panel band
    LaunchedEffect(target == null) {
        if (target == null) onClose()
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .background(Color(0xFF1D1D20))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MotionChip("✕", false) { onClose() }
            MotionChip("↶ Pichla brush", false) {
                if (MotionEdit.strokes.isNotEmpty()) {
                    MotionEdit.strokes.removeAt(MotionEdit.strokes.lastIndex)
                    MotionEdit.previewing = false
                    MotionEdit.strokeVersion++
                }
            }
            if (photos.size > 1) {
                MotionChip("Photo badlo", false) {
                    val i = photos.indexOfFirst { it.id == MotionEdit.targetId }
                    val next = photos[(i + 1) % photos.size]
                    MotionEdit.start(next)
                    onSelect(next.id)
                }
            }
            if (MotionEdit.zoom > 1f) MotionChip("1×", false) { MotionEdit.resetZoom() }
            MotionChip("  ✓  ", true) {
                val id = MotionEdit.targetId
                if (id != null) onApply(id, MotionEdit.result())
                onClose()
            }
        }

        MotionSlider("Brush", MotionEdit.brush, MotionEdit.brush.roundToInt().toString(), 8f..80f) {
            MotionEdit.brush = it
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(motionCats) { name ->
                val label = if (name == "Sab") "Sab (" + motionAnims.size + ")" else name
                MotionChip(label, cat == name) { cat = name }
            }
        }
        // do line mein animations, side mein khiskao
        val shown = remember(cat) {
            motionAnims.indices.filter { cat == "Sab" || motionAnims[it].cat == cat }.chunked(2)
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MotionChip("✎ Brush", !MotionEdit.previewing) { MotionEdit.previewing = false }
                    MotionChip("Koi nahi", MotionEdit.anim < 0) {
                        MotionEdit.anim = -1
                        MotionEdit.previewing = false
                    }
                }
            }
            items(shown) { pair ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in pair) {
                        MotionChip(motionAnims[i].name, MotionEdit.previewing && MotionEdit.anim == i) {
                            MotionEdit.anim = i
                            MotionEdit.previewing = true
                        }
                    }
                }
            }
        }

        MotionSlider("Speed", MotionEdit.speed, ((MotionEdit.speed * 10f).roundToInt() / 10f).toString(), 0.2f..2f) {
            MotionEdit.speed = it
        }
        MotionSlider("Range", MotionEdit.range, MotionEdit.range.roundToInt().toString(), 0f..30f) {
            MotionEdit.range = it
        }
        MotionSlider("Angle", MotionEdit.angle, ((MotionEdit.angle * 10f).roundToInt() / 10f).toString(), 0f..12f) {
            MotionEdit.angle = it
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(motionEaseNames.indices.toList()) { i ->
                MotionChip(motionEaseNames[i], MotionEdit.ease == i) { MotionEdit.ease = i }
            }
        }
    }
}

// ---------- video export ----------

@androidx.annotation.OptIn(UnstableApi::class)
class MotionOverlay(
    image: Bitmap,
    private val spec: MotionSpec,
    private val ov: Overlay,
    private val outW: Int,
    private val outH: Int
) : BitmapOverlay() {
    private val layer = MotionLayer(image, spec.strokes)
    private val clock = MotionClock()
    private val painter = MotionPainter(clock)
    private val startUs = ov.startMs * 1000L
    private val endUs = if (ov.durMs > 0L) (ov.startMs + ov.durMs) * 1000L else Long.MAX_VALUE
    private val w = ov.size * outW
    private val h = w * image.height / image.width
    private val sx = max(0.001f, ov.sx)
    private val sy = max(0.001f, ov.sy)
    private val cx = ov.x * outW + w * sx / 2f
    private val cy = ov.y * outH + h * sy / 2f
    private val shown = OverlaySettings.Builder().build()
    private val frames = arrayOfNulls<Bitmap>(2)
    private var index = 0

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        index = 1 - index
        val frame = frames[index]
            ?: Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).also { frames[index] = it }
        frame.eraseColor(0)
        if (presentationTimeUs >= startUs && presentationTimeUs < endUs) {
            clock.fixed(spec.speed, spec.range, spec.angle, spec.ease, (presentationTimeUs - startUs) / 1_000_000f)
            val c = Canvas(frame)
            c.translate(cx, cy)
            c.rotate(ov.rot)
            c.scale(if (ov.flip) -sx else sx, sy)
            c.translate(-w / 2f, -h / 2f)
            c.scale(w / layer.width, h / layer.height)
            painter.draw(c, layer, spec.anim, ov.opacity)
        }
        return frame
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings = shown
}
