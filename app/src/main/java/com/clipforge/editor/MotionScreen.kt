package com.clipforge.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlaySettings
import java.io.File
import kotlin.math.abs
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
    val strokes: List<MotionStroke>,
    val keys: FloatArray = FloatArray(0),
    // box par tick: ek baar chalao; khali: baar-baar
    val once: Boolean = false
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
        val points = JSONArray()
        for (v in keys) points.put((v * 10000f).roundToInt() / 10000.0)
        o.put("keys", points)
        o.put("once", once)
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
        val points = o.optJSONArray("keys") ?: JSONArray()
        val keys = FloatArray(points.length() / 2 * 2) { points.getDouble(it).toFloat() }
        MotionSpec(
            motionAnims.indexOfFirst { it.name == name },
            o.optDouble("speed", 0.7).toFloat(),
            o.optDouble("range", 10.0).toFloat(),
            o.optDouble("angle", 3.5).toFloat(),
            o.optInt("ease", 1),
            strokes,
            keys,
            o.optBoolean("once", false)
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
    var speed by mutableStateOf(0.5f)
    var range by mutableStateOf(10f)
    var angle by mutableStateOf(3.5f)
    var ease by mutableStateOf(1)
    var brush by mutableStateOf(30f)
    var zoom by mutableStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)
    var strokeVersion by mutableStateOf(0)
    val strokes = mutableStateListOf<MotionStroke>()
    var zooming = false
    val keys = mutableStateListOf<Float>()
    var keyMode by mutableStateOf(false)
    var once by mutableStateOf(false)
    var restart by mutableStateOf(0)
    // Key lagane ke liye preview aur photo ki jagah
    var boxPlace: LayoutCoordinates? = null
    var imagePlace: LayoutCoordinates? = null
    var partX = 0.5f
    var partY = 0.5f

    fun addKey(point: Offset) {
        val image = imagePlace ?: return
        val box = boxPlace ?: return
        if (!image.isAttached || !box.isAttached || image.size.width <= 0 || image.size.height <= 0) return
        val local = image.localPositionOf(box, point)
        keys.add(local.x / image.size.width - partX)
        keys.add(local.y / image.size.height - partY)
    }

    fun removeKey() {
        if (keys.size >= 2) {
            keys.removeAt(keys.lastIndex)
            keys.removeAt(keys.lastIndex)
            restart++
        }
    }

    fun start(ov: Overlay) {
        val spec = parseMotion(ov.motion)
        anim = spec?.anim ?: -1
        previewing = anim >= 0
        speed = spec?.speed ?: 0.5f
        range = spec?.range ?: 10f
        angle = spec?.angle ?: 3.5f
        ease = spec?.ease ?: 1
        strokes.clear()
        if (spec != null) strokes.addAll(spec.strokes)
        keys.clear()
        spec?.keys?.forEach { keys.add(it) }
        once = spec?.once ?: false
        keyMode = false
        restart++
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
        keyMode = false
        resetZoom()
    }

    // "" = koi animation nahi
    fun result(): String =
        if (anim < 0) ""
        else MotionSpec(anim, speed, range, angle, ease, strokes.toList(), keys.toFloatArray(), once).text()
}

// preview par do ungli se zoom aur sarkana; Key mode mein tap se bindu
fun Modifier.motionZoomGesture(): Modifier = onGloballyPositioned { MotionEdit.boxPlace = it }.pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        MotionEdit.zooming = false
        val keyTap = MotionEdit.keyMode
        if (keyTap) down.consume()
        var moved = false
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
            } else if (keyTap) {
                val now = event.changes.firstOrNull { it.id == down.id }
                if (now != null && (now.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    moved = true
                }
            }
            if (MotionEdit.zooming || keyTap) event.changes.forEach { it.consume() }
        } while (event.changes.any { it.pressed })
        if (keyTap && !moved && !MotionEdit.zooming) MotionEdit.addKey(down.position)
    }
}

fun Modifier.motionZoomLayer(): Modifier = graphicsLayer {
    scaleX = MotionEdit.zoom
    scaleY = MotionEdit.zoom
    translationX = MotionEdit.pan.x
    translationY = MotionEdit.pan.y
}

// ---------- main bar ki photo par bhi brush animation ----------

fun clipMotionId(clip: Clip): String = "clip:" + clip.id

// main photo ko brush wale panel ke liye photo-layer jaisa dikhate hain
fun clipAsOverlay(clip: Clip, startMs: Long = 0L, scale: Float = 1f): Overlay = Overlay(
    id = clipMotionId(clip), text = "", color = -1, size = 1f, x = 0f, y = 0f,
    image = clip.file, motion = clip.motion, startMs = startMs, sx = scale
)

// udne / gate wale animation mein cheez apni jagah chhod deti hai
private fun leavesHole(kind: Int): Boolean = kind == KIND_FLY || kind == KIND_BIRD || kind == KIND_GATE

@androidx.annotation.OptIn(UnstableApi::class)
class ClipMotionOverlay(image: Bitmap, private val spec: MotionSpec) : BitmapOverlay() {
    private val layer = MotionLayer(image, spec.strokes)
    private val clock = MotionClock()
    private val painter = MotionPainter(clock)
    private val frames = arrayOfNulls<Bitmap>(2)
    private var index = 0
    private var first = -1L

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        if (first < 0L || presentationTimeUs < first) first = presentationTimeUs
        index = 1 - index
        val frame = frames[index]
            ?: Bitmap.createBitmap(layer.width, layer.height, Bitmap.Config.ARGB_8888).also { frames[index] = it }
        val info = motionAnims.getOrNull(spec.anim)
        frame.eraseColor(if (info != null && leavesHole(info.kind)) android.graphics.Color.BLACK else 0)
        motionFrame(
            Canvas(frame), painter, clock, layer, spec.anim, 1f, (presentationTimeUs - first) / 1_000_000f,
            spec.speed, spec.range, spec.angle, spec.ease, spec.once, spec.keys
        )
        return frame
    }
}

// ---------- ek waqt par animation ka ek frame (preview = export) ----------

fun motionFrame(
    canvas: Canvas,
    painter: MotionPainter,
    clock: MotionClock,
    layer: MotionLayer,
    index: Int,
    opacity: Float,
    seconds: Float,
    speed: Float,
    range: Float,
    angle: Float,
    ease: Int,
    once: Boolean,
    keys: FloatArray
) {
    val info = motionAnims.getOrNull(index) ?: return
    // udna, gate jaise apne aap ek raaste par chalkar ruk jate hain
    val toEnd = info.once || (info.kind == KIND_BIRD && keys.size >= 2)
    var fade = 1f
    if (once && !toEnd) {
        // hilne wale: ek chakkar, aakhir mein dheere se ruk jao
        val length = if (info.kind == KIND_BEAT) 2f * (info.beat?.per ?: 1f) else 6.2831855f
        val u = seconds * speed * 2f / length
        if (u >= 1f) {
            val still = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            still.alpha = (opacity.coerceIn(0f, 1f) * 255f).toInt()
            canvas.drawBitmap(layer.image, 0f, 0f, still)
            return
        }
        if (u > 0.75f) {
            val x = (1f - u) / 0.25f
            fade = x * x * (3f - 2f * x)
        }
    }
    clock.fixed(speed, range * fade, angle * fade, ease, seconds)
    painter.draw(canvas, layer, index, opacity, clock.phase, !once, keys)
}

// ---------- preview mein PIP photo ----------

@Composable
fun MotionImage(
    file: File,
    ov: Overlay,
    widthDp: Dp,
    modifier: Modifier,
    videoPlaying: Boolean,
    playMs: Long,
    base: Boolean = false
) {
    val density = LocalDensity.current
    val editing = MotionEdit.targetId == ov.id
    val saved = remember(ov.motion) { parseMotion(ov.motion) }
    val image by produceState<Bitmap?>(null, file.path) {
        value = withContext(Dispatchers.IO) { loadMotionBitmap(file, if (base) 1080 else 720) }
    }
    val bmp = image ?: return

    val show = if (editing) MotionEdit.previewing else true
    val anim = if (editing) MotionEdit.anim else saved?.anim ?: -1
    val info = motionAnims.getOrNull(anim)
    val clock = remember(ov.id) { MotionClock() }
    val painter = remember(clock) { MotionPainter(clock) }
    var frame by remember { mutableStateOf(0) }
    // kitne second ka frame dikhana hai
    val clockAt = remember(ov.id) { floatArrayOf(0f) }
    // bahar: hamesha video ke waqt se; video ruka to animation bhi ruka (export jaisa)
    val syncVideo = !editing && videoPlaying
    val videoSeconds = rememberUpdatedState((playMs - ov.startMs).coerceAtLeast(0L) / 1000f)

    val keyMode = editing && MotionEdit.keyMode
    val need = show || keyMode
    val layer = remember(bmp, need, editing, saved, if (editing && need) MotionEdit.strokeVersion else 0) {
        if (!need) null
        else MotionLayer(bmp, if (editing) MotionEdit.strokes.toList() else saved?.strokes ?: emptyList())
    }
    if (editing && layer != null) {
        SideEffect {
            MotionEdit.partX = layer.box.exactCenterX() / layer.width
            MotionEdit.partY = layer.box.exactCenterY() / layer.height
        }
    }

    // brush panel mein animation chunte hi shuru se ek baar layer jitni der chalta hai
    val endSeconds = if (ov.durMs > 0L) ov.durMs / 1000f else 3600f
    LaunchedEffect(show, editing, syncVideo, anim, if (editing) MotionEdit.restart else 0) {
        if (!show) return@LaunchedEffect
        if (editing) {
            var first = 0L
            clockAt[0] = 0f
            while (clockAt[0] < endSeconds) {
                withFrameNanos { now ->
                    if (first == 0L) first = now
                    clockAt[0] = min(endSeconds, (now - first) / 1_000_000_000f)
                    frame++
                }
            }
        } else if (syncVideo) {
            var last = 0L
            var seconds = -1f
            while (true) {
                withFrameNanos { now ->
                    val dt = if (last == 0L) 0f else (now - last) / 1_000_000_000f
                    last = now
                    val target = videoSeconds.value
                    seconds = if (seconds < 0f || abs(seconds - target) > 0.25f) target else seconds + dt
                    clockAt[0] = seconds
                    frame++
                }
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
                if (MotionEdit.zooming || MotionEdit.keyMode) return@awaitEachGesture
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
    val place = if (editing) {
        Modifier.onGloballyPositioned { MotionEdit.imagePlace = it }
    } else {
        Modifier
    }
    androidx.compose.foundation.Canvas(modifier.size(widthDp, heightDp).then(place).then(touch)) {
        // inke badalne par dobara banao
        if (frame < 0 || MotionEdit.strokeVersion < 0) return@Canvas
        drawIntoCanvas {
            val c = it.nativeCanvas
            c.save()
            c.scale(size.width / bmp.width, size.height / bmp.height)
            val alpha = ov.opacity.coerceIn(0f, 1f)
            if (show && layer != null && anim >= 0) {
                val keys = if (editing) MotionEdit.keys.toFloatArray() else saved?.keys ?: FloatArray(0)
                val once = if (editing) MotionEdit.once else saved?.once == true
                val seconds = if (editing || syncVideo) clockAt[0] else videoSeconds.value
                // main photo: hilne wale hisse ke neeche asli photo rahe (kaala chhed na dikhe)
                if (base && info != null && !leavesHole(info.kind)) {
                    plain.alpha = (alpha * 255f).toInt()
                    c.drawBitmap(bmp, 0f, 0f, plain)
                }
                motionFrame(
                    c, painter, clock, layer, anim, alpha, seconds,
                    if (editing) MotionEdit.speed else saved?.speed ?: 0.5f,
                    if (editing) MotionEdit.range else saved?.range ?: 10f,
                    if (editing) MotionEdit.angle else saved?.angle ?: 3.5f,
                    if (editing) MotionEdit.ease else saved?.ease ?: 1,
                    once, keys
                )
            } else {
                plain.alpha = (alpha * 255f).toInt()
                c.drawBitmap(bmp, 0f, 0f, plain)
                if (editing && MotionEdit.strokes.isNotEmpty()) {
                    val save = c.saveLayerAlpha(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat(), 115)
                    drawStrokes(c, MotionEdit.strokes, bmp.width.toFloat(), bmp.height.toFloat(), 0xFFFF4F9A.toInt())
                    c.restoreToCount(save)
                }
                if (keyMode && layer != null && info?.usesKeys == true) {
                    drawKeys(c, layer, MotionEdit.keys.toFloatArray())
                }
            }
            c.restore()
        }
    }
}

// Key wale bindu: 1 = photo jahan abhi hai
private fun drawKeys(canvas: Canvas, layer: MotionLayer, keys: FloatArray) {
    val radius = layer.width * 0.04f
    val line = Paint(Paint.ANTI_ALIAS_FLAG)
    line.color = android.graphics.Color.WHITE
    line.strokeWidth = radius * 0.2f
    val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    val text = Paint(Paint.ANTI_ALIAS_FLAG)
    text.color = android.graphics.Color.BLACK
    text.textSize = radius * 1.2f
    text.textAlign = Paint.Align.CENTER
    var lastX = layer.box.exactCenterX()
    var lastY = layer.box.exactCenterY()
    val points = ArrayList<Offset>()
    points.add(Offset(lastX, lastY))
    for (i in 0 until keys.size / 2) {
        val x = layer.box.exactCenterX() + keys[i * 2] * layer.width
        val y = layer.box.exactCenterY() + keys[i * 2 + 1] * layer.height
        canvas.drawLine(lastX, lastY, x, y, line)
        points.add(Offset(x, y))
        lastX = x
        lastY = y
    }
    dot.color = 0xFF2ECC71.toInt()
    points.forEachIndexed { i, p ->
        canvas.drawCircle(p.x, p.y, radius, dot)
        canvas.drawText((i + 1).toString(), p.x, p.y + radius * 0.4f, text)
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
    Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 12.sp, modifier = Modifier.width(44.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = motionGreen, activeTrackColor = motionGreen)
        )
        Spacer(Modifier.width(8.dp))
        Text(text, color = Color.White, fontSize = 11.sp, maxLines = 1, modifier = Modifier.width(78.dp))
    }
}

// ek animation ka chalta hua card
@Composable
private fun MotionNoneCard(selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.clickable { onClick() }, horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.foundation.Canvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF141414))
                .border(2.dp, if (selected) motionGreen else Color.Transparent, RoundedCornerShape(8.dp))
        ) {
            // gol ke andar tirchi lakeer
            drawIntoCanvas {
                val c = it.nativeCanvas
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                p.style = Paint.Style.STROKE
                p.strokeWidth = size.width * 0.06f
                p.color = 0xFFD0D0D0.toInt()
                val mx = size.width / 2f
                val my = size.height / 2f
                val r = size.width * 0.22f
                val d = r * 0.707f
                c.drawCircle(mx, my, r, p)
                c.drawLine(mx - d, my - d, mx + d, my + d, p)
            }
        }
        Text(
            "NONE",
            color = if (selected) Color.White else Color(0xFFA5A5AB),
            fontSize = 9.sp,
            lineHeight = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.height(24.dp)
        )
    }
}

@Composable
private fun MotionCard(
    cards: MotionCards,
    index: Int,
    selected: Boolean,
    time: State<Float>,
    onClick: () -> Unit
) {
    Column(Modifier.clickable { onClick() }, horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.foundation.Canvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF262628))
                .border(2.dp, if (selected) motionGreen else Color.Transparent, RoundedCornerShape(8.dp))
        ) {
            val seconds = time.value
            drawIntoCanvas {
                val c = it.nativeCanvas
                c.save()
                c.scale(size.width / 200f, size.height / 200f)
                cards.draw(c, index, seconds)
                c.restore()
            }
        }
        Text(
            motionAnims[index].name,
            color = if (selected) Color.White else Color(0xFFA5A5AB),
            fontSize = 9.sp,
            lineHeight = 11.sp,
            maxLines = 2,
            textAlign = TextAlign.Center,
            modifier = Modifier.height(24.dp)
        )
    }
}

private fun speedText(speed: Float): String {
    val word = if (speed <= 0.25f) "bahut dheere" else if (speed <= 0.6f) "dheere"
    else if (speed <= 1.1f) "halki tez" else "tez"
    return word
}

@Composable
fun MotionPanel(
    settings: Settings,
    onSelect: (String) -> Unit,
    onApply: (String, String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val photos = settings.overlays.filter { it.image.isNotEmpty() && it.video.isEmpty() }
    val target = photos.firstOrNull { it.id == MotionEdit.targetId }
    var cat by remember { mutableStateOf("Sab") }
    var more by remember { mutableStateOf(false) }
    val cards = remember { MotionCards(context) }
    val time = remember { mutableStateOf(0f) }

    BackHandler { onClose() }
    DisposableEffect(Unit) {
        onDispose { MotionEdit.stop() }
    }
    // photo hata di gayi (undo) to panel band
    LaunchedEffect(target == null) {
        if (target == null) onClose()
    }
    // cards ke liye 25 frame har second
    LaunchedEffect(Unit) {
        var first = 0L
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (first == 0L) first = now
                if (now - last >= 40_000_000L) {
                    last = now
                    time.value = (now - first) / 1_000_000_000f
                }
            }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .background(Color(0xFF1D1D20))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MotionChip("✕", false) { onClose() }
            MotionChip("↶ Brush", false) {
                if (MotionEdit.strokes.isNotEmpty()) {
                    MotionEdit.strokes.removeAt(MotionEdit.strokes.lastIndex)
                    MotionEdit.previewing = false
                    MotionEdit.keyMode = false
                    MotionEdit.strokeVersion++
                }
            }
            MotionChip("↻", false) {
                MotionEdit.keyMode = false
                MotionEdit.previewing = MotionEdit.anim >= 0
                MotionEdit.restart++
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
                val label = if (name == "Sab") "Sab (" + motionAnims.size + ")"
                else if (name == "Udaan") "Udaan (Key)" else name
                MotionChip(label, cat == name) { cat = name }
            }
        }

        val info = motionAnims.getOrNull(MotionEdit.anim)
        if (info != null && info.usesKeys) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MotionChip(if (MotionEdit.keyMode) "✓ Key ho gayi" else "＋ Key lagao", MotionEdit.keyMode) {
                    MotionEdit.keyMode = !MotionEdit.keyMode
                    MotionEdit.previewing = !MotionEdit.keyMode
                    MotionEdit.restart++
                }
                MotionChip("Pichli key hatao", false) { MotionEdit.removeKey() }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clickable {
                    MotionEdit.once = !MotionEdit.once
                    MotionEdit.keyMode = false
                    MotionEdit.previewing = MotionEdit.anim >= 0
                    MotionEdit.restart++
                }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.material3.Checkbox(
                checked = MotionEdit.once,
                onCheckedChange = null,
                colors = androidx.compose.material3.CheckboxDefaults.colors(
                    checkedColor = motionGreen,
                    uncheckedColor = Color(0xFFA5A5AB)
                )
            )
            Text(
                "Ek baar chalao, phir ruk jaye (gate khul kar hat jaye)",
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
        if (MotionEdit.keyMode) {
            Text("Preview par tap karo: jahan udaake le jaana hai", color = Color(0xFFFFD166), fontSize = 11.sp)
        }

        if (cards.missing) {
            Text("assets/motion_art.png nahi mili", color = Color(0xFFFF6B6B), fontSize = 12.sp)
        }
        // ek line mein 4 cards
        val shown = remember(cat) {
            motionAnims.indices.filter { cat == "Sab" || motionAnims[it].cat == cat }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxWidth().height(if (more) 120.dp else 210.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                MotionNoneCard(MotionEdit.anim < 0 && MotionEdit.strokes.isEmpty()) {
                    // animation aur brush dono nishan hata do; ✓ dabane par pakka hoga
                    MotionEdit.anim = -1
                    MotionEdit.previewing = false
                    MotionEdit.keyMode = false
                    MotionEdit.strokes.clear()
                    MotionEdit.keys.clear()
                    MotionEdit.strokeVersion++
                    MotionEdit.restart++
                }
            }
            items(shown.size) { n ->
                val i = shown[n]
                MotionCard(cards, i, MotionEdit.previewing && MotionEdit.anim == i, time) {
                    MotionEdit.anim = i
                    MotionEdit.previewing = true
                    MotionEdit.keyMode = false
                    MotionEdit.restart++
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                MotionSlider("Speed", MotionEdit.speed, speedText(MotionEdit.speed), 0.05f..2f) {
                    MotionEdit.speed = it
                }
            }
            MotionChip("⚙", more) { more = !more }
        }
        if (more) {
            MotionSlider("Range", MotionEdit.range, MotionEdit.range.roundToInt().toString(), 0f..30f) {
                MotionEdit.range = it
            }
            MotionSlider("Angle", MotionEdit.angle, ((MotionEdit.angle * 10f).roundToInt() / 10f).toString(), 0f..12f) {
                MotionEdit.angle = it
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    MotionChip("Koi nahi", MotionEdit.anim < 0) {
                        MotionEdit.anim = -1
                        MotionEdit.previewing = false
                        MotionEdit.keyMode = false
                    }
                }
                items(motionEaseNames.indices.toList()) { i ->
                    MotionChip(motionEaseNames[i], MotionEdit.ease == i) { MotionEdit.ease = i }
                }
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
            val c = Canvas(frame)
            c.translate(cx, cy)
            c.rotate(ov.rot)
            c.scale(if (ov.flip) -sx else sx, sy)
            c.translate(-w / 2f, -h / 2f)
            c.scale(w / layer.width, h / layer.height)
            motionFrame(
                c, painter, clock, layer, spec.anim, ov.opacity, (presentationTimeUs - startUs) / 1_000_000f,
                spec.speed, spec.range, spec.angle, spec.ease, spec.once, spec.keys
            )
        }
        return frame
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings = shown
}
