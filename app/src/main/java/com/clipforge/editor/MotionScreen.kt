package com.clipforge.editor

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val motionGreen = Color(0xFF2ECC71)

private fun motionActivity(context: Context): ComponentActivity? {
    var c: Context? = context
    while (c is ContextWrapper) {
        if (c is ComponentActivity) return c
        c = c.baseContext
    }
    return null
}

// ---------- demo scene (720 x 720) ----------

private class MotionScene {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val sky = Paint().apply {
        shader = LinearGradient(0f, 0f, 0f, 720f, 0xFF7EC8F5.toInt(), 0xFFE8F6FF.toInt(), Shader.TileMode.CLAMP)
    }
    private val grass = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 600f, 0f, 720f, 0xFF6CC04A.toInt(), 0xFF3F8F2E.toInt(), Shader.TileMode.CLAMP)
    }
    private val ground = Path().apply {
        moveTo(0f, 625f)
        quadTo(360f, 585f, 720f, 625f)
        lineTo(720f, 720f)
        lineTo(0f, 720f)
        close()
    }
    private val trunk = Path().apply {
        moveTo(370f, 640f)
        lineTo(375f, 420f)
    }
    private val branches = Path().apply {
        moveTo(372f, 500f)
        quadTo(300f, 450f, 250f, 370f)
        moveTo(374f, 460f)
        quadTo(440f, 420f, 505f, 345f)
    }
    private val top = Path().apply {
        moveTo(375f, 425f)
        lineTo(375f, 320f)
    }
    private val thread = Path().apply {
        moveTo(40f, 80f)
        quadTo(360f, 330f, 680f, 80f)
    }
    private val leaves = listOf(
        200f to 330f, 235f to 300f, 280f to 285f, 215f to 370f, 262f to 340f, 305f to 320f,
        470f to 300f, 515f to 275f, 560f to 295f, 455f to 345f, 500f to 335f, 548f to 345f, 375f to 270f
    )
    private val oval = RectF()

    private fun leaf(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, turn: Float, color: Int) {
        fill.color = color
        c.save()
        c.rotate(turn, x, y)
        oval.set(x - rx, y - ry, x + rx, y + ry)
        c.drawOval(oval, fill)
        c.restore()
    }

    private fun flower(c: Canvas, yellow: Boolean) {
        fill.color = if (yellow) 0xFFF2B705.toInt() else 0xFFE86A00.toInt()
        for (n in 0 until 12) {
            val a = n * Math.PI / 6.0
            c.drawCircle((Math.cos(a) * 19.0).toFloat(), (Math.sin(a) * 19.0).toFloat(), 12f, fill)
        }
        fill.color = if (yellow) 0xFFFFD21F.toInt() else 0xFFFF8A1F.toInt()
        for (n in 0 until 9) {
            val a = n * Math.PI * 2.0 / 9.0 + 0.3
            c.drawCircle((Math.cos(a) * 11.0).toFloat(), (Math.sin(a) * 11.0).toFloat(), 11f, fill)
        }
        c.drawCircle(0f, 0f, 13f, fill)
        fill.color = 0xFFFF4F9A.toInt()
        c.drawCircle(0f, 0f, 6f, fill)
    }

    fun draw(c: Canvas, clock: MotionClock) {
        val p = clock.phase
        val r = clock.range * 720f / 360f
        val a = clock.angle
        c.drawRect(0f, 0f, 720f, 720f, sky)
        c.drawPath(ground, grass)

        // ped
        c.save()
        c.rotate(clock.wave(p * 0.75f) * a * 0.45f, 370f, 640f)
        line.color = 0xFF8A5A33.toInt()
        line.strokeWidth = 40f
        c.drawPath(trunk, line)
        line.strokeWidth = 18f
        c.drawPath(branches, line)
        line.strokeWidth = 12f
        c.drawPath(top, line)
        leaves.forEachIndexed { i, at ->
            c.save()
            c.translate(at.first, at.second + 22f)
            c.rotate(clock.wave(p * 1.25f - i * 0.7f) * a * 1.8f)
            line.color = 0xFF6B7A2A.toInt()
            line.strokeWidth = 4f
            c.drawLine(0f, 0f, 0f, -14f, line)
            leaf(c, -18f, -24f, 27f, 13f, 29f, 0xFF2E8B3D.toInt())
            leaf(c, 18f, -24f, 27f, 13f, -29f, 0xFF3AA64A.toInt())
            leaf(c, 0f, -40f, 13f, 28f, 0f, 0xFF4CBB55.toInt())
            c.restore()
        }
        c.restore()

        // genda mala
        c.save()
        c.translate(0f, clock.wave(p) * r)
        line.color = 0xFF2C7A34.toInt()
        line.strokeWidth = 5f
        c.drawPath(thread, line)
        for (i in 0 until 9) {
            val t = (i + 1) / 10f
            val u = 1f - t
            val x = u * u * 40f + 2f * u * t * 360f + t * t * 680f
            val y = u * u * 80f + 2f * u * t * 330f + t * t * 80f
            c.save()
            c.translate(x, y + clock.wave(p - i * 0.45f) * r * 0.25f)
            c.rotate(clock.wave(p * 0.8f - i * 0.45f) * a * 1.5f)
            flower(c, i % 2 == 1)
            c.restore()
        }
        c.restore()
    }
}

// ---------- meri PNG ----------

private class MotionPicture(val image: Bitmap) {
    // brush ka nishan, chuna hua hissa, aur uske bina photo: ek hi baar bante hain
    val mask: Bitmap = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
    val selected: Bitmap = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
    val cut: Bitmap = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
    val box = Rect()

    private val maskCanvas = Canvas(mask)
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        color = 0xFF000000.toInt()
    }

    fun paintLine(x0: Float, y0: Float, x1: Float, y1: Float, width: Float) {
        brush.style = Paint.Style.FILL
        maskCanvas.drawCircle(x1, y1, width / 2f, brush)
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = width
        maskCanvas.drawLine(x0, y0, x1, y1, brush)
    }

    fun clear() {
        mask.eraseColor(0)
        box.setEmpty()
    }

    // false = kuch chuna hi nahi
    fun build(): Boolean {
        val keep = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        val remove = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
        selected.eraseColor(0)
        Canvas(selected).apply {
            drawBitmap(image, 0f, 0f, null)
            drawBitmap(mask, 0f, 0f, keep)
        }
        cut.eraseColor(0)
        Canvas(cut).apply {
            drawBitmap(image, 0f, 0f, null)
            drawBitmap(mask, 0f, 0f, remove)
        }
        val w = image.width
        val row = IntArray(w)
        var left = w
        var top = image.height
        var right = -1
        var bottom = -1
        for (y in 0 until image.height) {
            selected.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                if (row[x] ushr 24 > 10) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    bottom = y
                }
            }
        }
        if (right < 0) return false
        box.set(left, top, right + 1, bottom + 1)
        return true
    }
}

// badi photo ko lambi side 720 tak chhota karo
private fun loadMotionImage(context: Context, uri: Uri): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options()
        bounds.inJustDecodeBounds = true
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null
        val options = BitmapFactory.Options()
        options.inSampleSize = 1
        while (longest / (options.inSampleSize * 2) >= 720) options.inSampleSize *= 2
        val raw = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null
        val k = min(1f, 720f / max(raw.width, raw.height))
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

// ---------- screen ----------

@Composable
private fun MotionChip(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (on) motionGreen else Color(0xFF38383A))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (on) Color.Black else Color.White,
            fontSize = 13.sp,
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
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 13.sp, modifier = Modifier.width(100.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = motionGreen, activeTrackColor = motionGreen)
        )
        Spacer(Modifier.width(8.dp))
        Text(text, color = Color.White, fontSize = 13.sp, modifier = Modifier.width(34.dp))
    }
}

@Composable
fun MotionScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val activity = remember { motionActivity(context) }
    var active by remember { mutableStateOf(true) }

    // app peeche jaye to animation poori tarah band
    DisposableEffect(activity) {
        val watch = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) active = false
            if (event == Lifecycle.Event.ON_RESUME) active = true
        }
        activity?.lifecycle?.addObserver(watch)
        onDispose { activity?.lifecycle?.removeObserver(watch) }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        MotionBody(active, onClose)
    }
}

@Composable
private fun MotionBody(active: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clock = remember { MotionClock() }
    val scene = remember { MotionScene() }
    val painter = remember { MotionPainter() }
    val maskPaint = remember {
        Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = PorterDuffColorFilter(0xFFFF4F9A.toInt(), PorterDuff.Mode.SRC_IN)
            alpha = 115
        }
    }
    val imagePaint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }

    var tab by remember { mutableStateOf(0) }
    var running by remember { mutableStateOf(true) }
    var frame by remember { mutableStateOf(0) }
    var picture by remember { mutableStateOf<MotionPicture?>(null) }
    var playing by remember { mutableStateOf(false) }
    var maskVersion by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf("") }
    var brush by remember { mutableStateOf(30f) }
    var keepBack by remember { mutableStateOf(true) }
    var anim by remember { mutableStateOf(0) }
    var speed by remember { mutableStateOf(0.7f) }
    var range by remember { mutableStateOf(10f) }
    var angle by remember { mutableStateOf(3.5f) }
    var ease by remember { mutableStateOf(1) }

    LaunchedEffect(running, active) {
        if (running && active) {
            var last = 0L
            while (true) {
                withFrameNanos { now ->
                    val dt = if (last == 0L) 0f else (now - last) / 1_000_000_000f
                    last = now
                    clock.step(dt)
                    frame++
                }
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            message = "Photo khul rahi hai..."
            scope.launch {
                val bitmap = withContext(Dispatchers.IO) { loadMotionImage(context, uri) }
                if (bitmap == null) {
                    message = "Yeh image khul nahi payi. Doosri PNG chuno."
                } else {
                    playing = false
                    picture = MotionPicture(bitmap)
                    message = "Ab jo hissa hilana hai us par ungli ghumao"
                }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF141414))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Animation2",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            MotionChip("✕", false) { onClose() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MotionChip("Demo", tab == 0) { tab = 0 }
            MotionChip("Meri PNG", tab == 1) { tab = 1 }
        }

        val pic = picture
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 200.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF242424)),
            contentAlignment = Alignment.Center
        ) {
            if (tab == 0) {
                androidx.compose.foundation.Canvas(
                    Modifier.heightIn(max = 420.dp).aspectRatio(1f).clipToBounds()
                ) {
                    frame.let { }
                    drawIntoCanvas {
                        val c = it.nativeCanvas
                        c.save()
                        c.scale(size.width / 720f, size.height / 720f)
                        scene.draw(c, clock)
                        c.restore()
                    }
                }
            } else if (pic == null) {
                Text("Pehle koi PNG chuno", color = Color(0xFF9A9A9F), fontSize = 13.sp)
            } else {
                // brush sirf selection ke waqt; animation ke waqt screen scroll hoti hai
                val touch = if (playing) {
                    Modifier
                } else {
                    Modifier.pointerInput(pic) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            val k = pic.image.width.toFloat() / size.width
                            var x = down.position.x * k
                            var y = down.position.y * k
                            pic.paintLine(x, y, x, y, brush.dp.toPx() * k)
                            maskVersion++
                            message = ""
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                change.consume()
                                val nx = change.position.x * k
                                val ny = change.position.y * k
                                pic.paintLine(x, y, nx, ny, brush.dp.toPx() * k)
                                x = nx
                                y = ny
                                maskVersion++
                            }
                        }
                    }
                }
                androidx.compose.foundation.Canvas(
                    Modifier
                        .heightIn(max = 420.dp)
                        .aspectRatio(pic.image.width.toFloat() / pic.image.height)
                        .clipToBounds()
                        .then(touch)
                ) {
                    // transparency dikhane ke liye chaukhane
                    val cell = 10.dp.toPx()
                    drawRect(Color(0xFF555555))
                    var row = 0
                    while (row * cell < size.height) {
                        var col = row % 2
                        while (col * cell < size.width) {
                            drawRect(Color(0xFF777777), Offset(col * cell, row * cell), Size(cell, cell))
                            col += 2
                        }
                        row++
                    }
                    val show = playing && !pic.box.isEmpty
                    if (show) frame.let { } else maskVersion.let { }
                    drawIntoCanvas {
                        val c = it.nativeCanvas
                        c.save()
                        c.scale(size.width / pic.image.width, size.height / pic.image.height)
                        if (show) {
                            val back = if (keepBack && anim != MOTION_SOFT_GLOW) pic.image else pic.cut
                            c.drawBitmap(back, 0f, 0f, imagePaint)
                            painter.draw(c, pic.selected, pic.box, anim, clock, clock.range * pic.image.width / 360f)
                        } else {
                            c.drawBitmap(pic.image, 0f, 0f, imagePaint)
                            c.drawBitmap(pic.mask, 0f, 0f, maskPaint)
                        }
                        c.restore()
                    }
                }
            }
        }

        if (message.isNotEmpty() && tab == 1) {
            Text(message, color = Color(0xFFFFD166), fontSize = 13.sp)
        }

        if (tab == 1) {
            MotionChip("PNG chuno", false) { picker.launch("image/png") }
            MotionSlider("Brush size", brush, brush.roundToInt().toString(), 8f..80f) { brush = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MotionChip(if (playing) "Selection badlo" else "Animation dekho", playing) {
                    val p = picture
                    if (playing) {
                        playing = false
                    } else if (p == null) {
                        message = "Pehle koi PNG chuno"
                    } else if (!p.build()) {
                        message = "Pehle brush se hissa select karo"
                    } else {
                        message = ""
                        playing = true
                    }
                }
                MotionChip("Selection mitao", false) {
                    val p = picture
                    if (p == null) {
                        message = "Pehle koi PNG chuno"
                    } else {
                        p.clear()
                        playing = false
                        maskVersion++
                        message = "Selection mit gaya"
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = keepBack, onCheckedChange = { keepBack = it })
                Text("Peeche asli photo rakho", color = Color.White, fontSize = 13.sp)
            }
            Text("ANIMATION", color = Color(0xFF9A9A9F), fontSize = 12.sp)
            motionAnims.indices.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in row) {
                        MotionChip(motionAnims[i].name, anim == i, Modifier.weight(1f)) { anim = i }
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Text("CONTROLS", color = Color(0xFF9A9A9F), fontSize = 12.sp)
        MotionSlider("Speed", speed, ((speed * 10f).roundToInt() / 10f).toString(), 0.2f..2f) {
            speed = it
            clock.targetSpeed = it
        }
        MotionSlider("Range (px)", range, range.roundToInt().toString(), 0f..30f) {
            range = it
            clock.targetRange = it
        }
        MotionSlider("Angle (degree)", angle, ((angle * 10f).roundToInt() / 10f).toString(), 0f..12f) {
            angle = it
            clock.targetAngle = it
        }
        Text("EASING", color = Color(0xFF9A9A9F), fontSize = 12.sp)
        motionEaseNames.indices.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in row) {
                    MotionChip(motionEaseNames[i], ease == i, Modifier.weight(1f)) {
                        ease = i
                        clock.targetEase = i
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MotionChip(if (running) "Roko" else "Chalao", false) { running = !running }
            MotionChip("Default par lao", false) {
                speed = 0.7f
                range = 10f
                angle = 3.5f
                ease = 1
                clock.targetSpeed = 0.7f
                clock.targetRange = 10f
                clock.targetAngle = 3.5f
                clock.targetEase = 1
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}
