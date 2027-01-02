package com.clipforge.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import kotlin.math.roundToInt
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.abs
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Slider
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// copy / delete wala gol button
@Composable
fun CanvaRoundTool(kind: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .shadow(3.dp, CircleShape)
            .clip(CircleShape)
            .background(Color.White)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(19.dp)) {
            val u = size.width / 24f
            val color = CanvaUi.ink
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
                drawLine(color, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), 2f * u, StrokeCap.Round)
            }
            val thin = Stroke(width = 2f * u, cap = StrokeCap.Round)
            if (kind == "copy") {
                drawRoundRect(color, Offset(8f * u, 8f * u), Size(13f * u, 13f * u), CornerRadius(3f * u), style = thin)
                line(4f, 15f, 4f, 6f)
                line(6f, 4f, 15f, 4f)
                line(14.5f, 11.5f, 14.5f, 17.5f)
                line(11.5f, 14.5f, 17.5f, 14.5f)
            } else {
                line(4f, 6f, 20f, 6f)
                line(9f, 3f, 15f, 3f)
                line(6f, 6f, 7f, 21f)
                line(7f, 21f, 17f, 21f)
                line(17f, 21f, 18f, 6f)
                line(10f, 10f, 10f, 17f)
                line(14f, 10f, 14f, 17f)
            }
        }
    }
}

// Canva jaisi chuni hui layer: blue line, kone ke dot, beech ki patti, aur saath mein ⟳ ✥.
// center, w, h preview ke pixel mein; bw, bh canvas ka naap
@Composable
fun CanvaSelectFrame(
    layer: Overlay,
    center: Offset,
    w: Float,
    h: Float,
    bw: Float,
    bh: Float,
    onLive: (Overlay) -> Unit,
    onDone: (Overlay) -> Unit,
    onCancel: () -> Unit
) {
    val density = LocalDensity.current
    val unit = with(density) { 1.dp.toPx() }
    val long = maxOf(w, h)
    // chhoti cheez = patli line, chhote dot
    val k = (long / (60f * unit)).coerceIn(0.6f, 1f)
    val kIcon = (long / (95f * unit)).coerceIn(0.45f, 1f)
    val tiny = long < 40f * unit
    val rad = Math.toRadians(layer.rot.toDouble())
    val c = cos(rad).toFloat()
    val s = sin(rad).toFloat()

    val now by rememberUpdatedState(layer)
    val mid by rememberUpdatedState(center)
    val wide by rememberUpdatedState(w)
    val tall by rememberUpdatedState(h)
    val canvasW by rememberUpdatedState(bw)
    val canvasH by rememberUpdatedState(bh)
    val live by rememberUpdatedState(onLive)
    val done by rememberUpdatedState(onDone)
    val cancel by rememberUpdatedState(onCancel)

    var room by remember { mutableStateOf(IntSize.Zero) }

    Box(Modifier.fillMaxSize().onSizeChanged { room = it }) {
        Canvas(Modifier.fillMaxSize()) {
            rotate(layer.rot, center) {
                drawRect(
                    CanvaUi.purple,
                    topLeft = Offset(center.x - w / 2f, center.y - h / 2f),
                    size = Size(w, h),
                    style = Stroke(width = maxOf(0.7f * unit, 1.4f * unit * k))
                )
            }
        }

        if (!layer.locked) {
            // ⟳ aur ✥ line ke saath chalte hain
            val reach = abs(w * c) / 2f + abs(h * s) / 2f
            val gap = maxOf(36f * unit, 40f * unit * kIcon)
            var bx = center.x + reach + gap
            if (bx > room.width - 22f * unit) bx = center.x - reach - gap
            bx = bx.coerceIn(22f * unit, maxOf(22f * unit, room.width - 22f * unit))
            val dy = 26f * unit * maxOf(kIcon, 0.75f)
            listOf(true, false).forEach { turning ->
                val by = center.y + if (turning) -dy else dy
                Box(
                    Modifier
                        .offset {
                            IntOffset((bx - 18f * unit).roundToInt(), (by - 18f * unit).roundToInt())
                        }
                        .size(36.dp)
                        .pointerInput(layer.id, turning) { detectTapGestures { } }
                        .pointerInput(layer.id, turning) {
                            var g: Overlay? = null
                            detectDragGestures(
                                onDragStart = { g = now },
                                onDragEnd = {
                                    g?.let { done(it) }
                                    g = null
                                },
                                onDragCancel = {
                                    g = null
                                    cancel()
                                }
                            ) { change, amount ->
                                change.consume()
                                val from = g
                                if (from != null && canvasW > 0f && canvasH > 0f) {
                                    val next = if (turning) {
                                        from.copy(rot = from.rot + amount.x / 3f)
                                    } else {
                                        from.copy(
                                            x = from.x + amount.x / canvasW,
                                            y = from.y + amount.y / canvasH
                                        )
                                    }
                                    g = next
                                    live(next)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .size((36f * kIcon).dp)
                            .shadow(3.dp, CircleShape)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (turning) "⟳" else "✥", color = CanvaUi.ink, fontSize = (19f * kIcon).sp)
                    }
                }
            }

            // 4 kone + 4 beech ki patti
            val spots = listOf(
                -1 to -1, 1 to -1, -1 to 1, -1 to 0, 1 to 0, 0 to -1, 0 to 1, 1 to 1
            )
            spots.forEach { (hx, hy) ->
                val corner = hx != 0 && hy != 0
                val only = tiny && hx == 1 && hy == 1
                val show = if (tiny) {
                    only
                } else if (corner) {
                    true
                } else if (hy == 0) {
                    h >= 60f * unit
                } else {
                    w >= 60f * unit
                }
                if (show) {
                    key(hx, hy) {
                        // bahut chhoti cheez par akela dot thoda bahar
                        val out = if (only) 12f * unit else 0f
                        val lx = hx * w / 2f + out
                        val ly = hy * h / 2f + out
                        val px = center.x + lx * c - ly * s
                        val py = center.y + lx * s + ly * c
                        val arm by rememberUpdatedState(Offset(px, py))
                        Box(
                            Modifier
                                .offset {
                                    IntOffset((px - 15f * unit).roundToInt(), (py - 15f * unit).roundToInt())
                                }
                                .size(30.dp)
                                .pointerInput(layer.id) { detectTapGestures { } }
                                .pointerInput(layer.id) {
                                    var start: Overlay? = null
                                    var result: Overlay? = null
                                    var fx = 0f
                                    var fy = 0f
                                    var tx = 0f
                                    var ty = 0f
                                    var w0 = 0f
                                    var h0 = 0f
                                    var cosR = 1f
                                    var sinR = 0f
                                    detectDragGestures(
                                        onDragStart = {
                                            start = now
                                            result = null
                                            fx = arm.x - mid.x
                                            fy = arm.y - mid.y
                                            tx = fx
                                            ty = fy
                                            w0 = wide
                                            h0 = tall
                                            val r = Math.toRadians(now.rot.toDouble())
                                            cosR = cos(r).toFloat()
                                            sinR = sin(r).toFloat()
                                        },
                                        onDragEnd = {
                                            result?.let { done(it) }
                                            start = null
                                        },
                                        onDragCancel = {
                                            start = null
                                            cancel()
                                        }
                                    ) { change, amount ->
                                        change.consume()
                                        tx += amount.x
                                        ty += amount.y
                                        val from = start
                                        if (from != null && canvasW > 0f && canvasH > 0f) {
                                            val next = if (corner) {
                                                // center se chhota-bada
                                                val half = maxOf(3f * unit, hypot(w0, h0) / 2f)
                                                val factor = (half + hypot(tx, ty) - hypot(fx, fy)) / half
                                                val most = if (from.image.isNotEmpty()) 15f else 3f
                                                val size = (from.size * factor).coerceIn(0.005f, most)
                                                val f = if (from.size > 0f) size / from.size else 1f
                                                from.copy(
                                                    size = size,
                                                    x = from.x - w0 * (f - 1f) / (2f * canvasW),
                                                    y = from.y - h0 * (f - 1f) / (2f * canvasH)
                                                )
                                            } else if (hy == 0) {
                                                // chaudai, dono taraf barabar
                                                val a = abs(fx * cosR + fy * sinR)
                                                val b = abs(tx * cosR + ty * sinR)
                                                val sx = (from.sx * b / maxOf(1f, a)).coerceIn(0.05f, 20f)
                                                val f = if (from.sx > 0f) sx / from.sx else 1f
                                                from.copy(sx = sx, x = from.x - w0 * (f - 1f) / (2f * canvasW))
                                            } else {
                                                val a = abs(-fx * sinR + fy * cosR)
                                                val b = abs(-tx * sinR + ty * cosR)
                                                val sy = (from.sy * b / maxOf(1f, a)).coerceIn(0.05f, 20f)
                                                val f = if (from.sy > 0f) sy / from.sy else 1f
                                                from.copy(sy = sy, y = from.y - h0 * (f - 1f) / (2f * canvasH))
                                            }
                                            result = next
                                            live(next)
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val dw = if (corner) 10f else if (hy == 0) 4f else 16f
                            val dh = if (corner) 10f else if (hy == 0) 16f else 4f
                            Box(
                                Modifier
                                    .graphicsLayer(rotationZ = now.rot)
                                    .size((dw * k).dp, (dh * k).dp)
                                    .shadow(1.dp, CircleShape)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .border(0.5.dp, Color(0xFF9AA0AA), CircleShape)
                            )
                        }
                    }
                }
            }
        }
    }
}

// preview se har layer ka naap: size ke 1 hisse par chaudai aur unchai (canvas ka hissa)
val layerUnit = HashMap<String, Pair<Float, Float>>()

// beech ki jagah wahi rahe, sirf chhota-bada ho
private fun resized(o: Overlay, size: Float): Overlay {
    val unit = layerUnit[o.id] ?: return o.copy(size = size)
    val change = size - o.size
    return o.copy(
        size = size,
        x = o.x - change * unit.first * o.sx / 2f,
        y = o.y - change * unit.second * o.sy / 2f
    )
}

// "Size" pannel: line khincho, percentage ke hisaab se chhota-bada
@Composable
fun CanvaSizePanel(
    layer: Overlay?,
    onChange: ((Overlay) -> Overlay) -> Unit,
    onFlip: () -> Unit,
    onFront: () -> Unit,
    onBack: () -> Unit
) {
    DisposableEffect(Unit) {
        onDispose { TextDrag.end() }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.bg)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        if (layer == null) {
            Text("Pehle koi PNG ya text chuno", color = Color.White, fontSize = 13.sp)
        } else {
            val image = layer.image.isNotEmpty()
            // 100% = photo ke liye screen ki chaudai, text ke liye shuru wala naap
            val base = if (image) 1f else 0.09f
            val most = if (image) 400f else 600f
            val percent = layer.size / base * 100f
            Text(
                "Size: " + Math.round(percent) + "%" + if (layer.locked) "  (tala laga hai)" else "",
                color = Color.White,
                fontSize = 13.sp
            )
            Slider(
                value = percent.coerceIn(1f, most),
                enabled = !layer.locked,
                onValueChange = { v ->
                    TextDrag.start()
                    onChange { resized(it, v / 100f * base) }
                },
                onValueChangeFinished = { TextDrag.end() },
                valueRange = 1f..most,
                colors = SliderDefaults.colors(thumbColor = Theme.accent, activeTrackColor = Theme.accent)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Ulta", false) { onFlip() }
                Chip("Aage", false) { onFront() }
                Chip("Peeche", false) { onBack() }
            }
        }
    }
}
