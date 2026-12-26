package com.clipforge.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

var liveOpacity by mutableStateOf<Float?>(null)
private var liveMask by mutableStateOf<String?>(null)
private var maskEditing by mutableStateOf(false)
private var maskCommit: ((String) -> Unit)? = null

val maskNames = listOf(
    "", "top", "bottom", "band", "left", "right", "frame", "circle",
    "heart", "capsule", "round", "star", "diamond", "hexagon", "triangle"
)

private val lineMasks = listOf("top", "bottom", "band", "left", "right")

data class MaskSpec(
    val name: String,
    val cx: Float = 0f,
    val cy: Float = 0f,
    val w: Float = 0.8f,
    val h: Float = 0.8f,
    val rot: Float = 0f,
    val feather: Float = 0f,
    val border: Float = 0f,
    val color: Int = -1,
    val invert: Boolean = false
) {
    fun pack(): String =
        if (name.isEmpty()) ""
        else listOf(name, cx, cy, w, h, rot, feather, border, color, if (invert) 1 else 0)
            .joinToString(";")
}

fun parseMask(s: String): MaskSpec {
    val p = s.split(";")
    val name = p[0]
    val d = MaskSpec(name, h = if (name == "band") 0.45f else 0.8f)
    fun f(i: Int, def: Float) = p.getOrNull(i)?.toFloatOrNull() ?: def
    return MaskSpec(
        name, f(1, d.cx), f(2, d.cy), f(3, d.w), f(4, d.h), f(5, d.rot),
        f(6, d.feather), f(7, d.border),
        p.getOrNull(8)?.toIntOrNull() ?: -1,
        p.getOrNull(9) == "1"
    )
}

fun lookPath(mask: String, r: Rect): Path {
    val p = Path()
    val w = r.width
    val h = r.height
    val l = r.left
    val t = r.top
    val cx = r.center.x
    val cy = r.center.y
    val m = minOf(w, h)
    val sq = Rect(cx - m / 2f, cy - m / 2f, cx + m / 2f, cy + m / 2f)

    fun polygon(points: Int, start: Double, inner: Float) {
        val count = if (inner > 0f) points * 2 else points
        for (i in 0 until count) {
            val rad = if (inner > 0f && i % 2 == 1) m / 2f * inner else m / 2f
            val a = Math.toRadians(start + i * 360.0 / count)
            val x = cx + (rad * cos(a)).toFloat()
            val y = cy + (rad * sin(a)).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
    }

    when (mask) {
        "top" -> p.addRect(Rect(l, t, r.right, t + h * 0.65f))
        "bottom" -> p.addRect(Rect(l, t + h * 0.35f, r.right, r.bottom))
        "band" -> p.addRect(Rect(l, t + h * 0.22f, r.right, t + h * 0.78f))
        "left" -> p.addRect(Rect(l, t, l + w * 0.5f, r.bottom))
        "right" -> p.addRect(Rect(l + w * 0.5f, t, r.right, r.bottom))
        "frame" -> p.addRect(r)
        "circle" -> p.addOval(sq)
        "capsule" -> p.addRoundRect(
            RoundRect(
                Rect(l, cy - m * 0.3f, r.right, cy + m * 0.3f),
                CornerRadius(m * 0.3f, m * 0.3f)
            )
        )
        "round" -> p.addRoundRect(RoundRect(r, CornerRadius(m * 0.14f, m * 0.14f)))
        "heart" -> {
            val x = sq.left
            val y = sq.top
            p.moveTo(x + m * 0.5f, y + m * 0.92f)
            p.cubicTo(x - m * 0.18f, y + m * 0.52f, x + m * 0.08f, y - m * 0.02f, x + m * 0.5f, y + m * 0.26f)
            p.cubicTo(x + m * 0.92f, y - m * 0.02f, x + m * 1.18f, y + m * 0.52f, x + m * 0.5f, y + m * 0.92f)
            p.close()
        }
        "star" -> polygon(5, -90.0, 0.45f)
        "diamond" -> polygon(4, -90.0, 0f)
        "hexagon" -> polygon(6, 0.0, 0f)
        "triangle" -> polygon(3, -90.0, 0f)
        else -> p.addRect(r)
    }
    return p
}

private fun fitRect(box: Size, content: IntSize): Rect {
    var fw = box.width
    var fh = box.height
    if (content.width > 0 && content.height > 0) {
        val s = minOf(box.width / content.width, box.height / content.height)
        fw = content.width * s
        fh = content.height * s
    }
    val left = (box.width - fw) / 2f
    val top = (box.height - fh) / 2f
    return Rect(left, top, left + fw, top + fh)
}

private fun turn(x: Float, y: Float, deg: Float): Offset {
    val a = Math.toRadians(deg.toDouble())
    val c = cos(a).toFloat()
    val s = sin(a).toFloat()
    return Offset(x * c - y * s, x * s + y * c)
}

private fun maskCenter(m: MaskSpec, fit: Rect) =
    Offset(fit.center.x + m.cx * fit.width, fit.center.y + m.cy * fit.height)

private fun maskPath(m: MaskSpec, fit: Rect): android.graphics.Path {
    val c = maskCenter(m, fit)
    val big = maxOf(fit.width, fit.height) * 4f
    val hw = m.w * fit.width / 2f
    val hh = m.h * fit.height / 2f
    val path = when (m.name) {
        "top" -> Path().apply { addRect(Rect(c.x - big, c.y - big, c.x + big, c.y)) }
        "bottom" -> Path().apply { addRect(Rect(c.x - big, c.y, c.x + big, c.y + big)) }
        "left" -> Path().apply { addRect(Rect(c.x - big, c.y - big, c.x, c.y + big)) }
        "right" -> Path().apply { addRect(Rect(c.x, c.y - big, c.x + big, c.y + big)) }
        "band" -> Path().apply { addRect(Rect(c.x - big, c.y - hh, c.x + big, c.y + hh)) }
        else -> lookPath(m.name, Rect(c.x - hw, c.y - hh, c.x + hw, c.y + hh))
    }
    val out = android.graphics.Path(path.asAndroidPath())
    val matrix = android.graphics.Matrix()
    matrix.setRotate(m.rot, c.x, c.y)
    out.transform(matrix)
    return out
}

private fun handles(m: MaskSpec, fit: Rect, gap: Float): List<Offset> {
    val c = maskCenter(m, fit)
    val hw = if (m.name in lineMasks) 0f else m.w * fit.width / 2f
    val hh = when (m.name) {
        "band" -> m.h * fit.height / 2f
        in lineMasks -> 0f
        else -> m.h * fit.height / 2f
    }
    // 0 = width, 1 = height, 2 = shadow
    return listOf(
        c + turn(hw + gap, 0f, m.rot),
        c + turn(0f, -hh - gap, m.rot),
        c + turn(0f, hh + gap + m.feather * gap * 3f, m.rot)
    )
}

@Composable
fun Modifier.clipLook(clip: Clip?, content: IntSize): Modifier {
    val latest = rememberUpdatedState(clip?.mask ?: "")
    if (clip == null) return this
    val mine = lookTarget == clip.id
    val op = (if (mine) liveOpacity else null) ?: clip.opacity
    val spec = parseMask((if (mine) liveMask else null) ?: clip.mask)
    val editing = mine && maskEditing && spec.name.isNotEmpty()
    if (op >= 1f && spec.name.isEmpty()) return this

    val gesture = if (editing) {
        Modifier.pointerInput(clip.id, content) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                val fit = fitRect(Size(size.width.toFloat(), size.height.toFloat()), content)
                var m = parseMask(latest.value)
                val gap = 28.dp.toPx()
                val hs = handles(m, fit, gap)
                var mode = -1
                for (i in 0 until 3) {
                    val usable = i == 2 || m.name !in lineMasks || (i == 1 && m.name == "band")
                    if (usable && (down.position - hs[i]).getDistance() < 24.dp.toPx()) mode = i
                }
                var changed = false
                do {
                    val event = awaitPointerEvent()
                    val pan = event.calculatePan()
                    if (event.changes.count { it.pressed } >= 2) {
                        val z = event.calculateZoom()
                        m = m.copy(
                            w = (m.w * z).coerceIn(0.05f, 3f),
                            h = (m.h * z).coerceIn(0.05f, 3f),
                            rot = m.rot + event.calculateRotation()
                        )
                        mode = -1
                    }
                    val local = turn(pan.x, pan.y, -m.rot)
                    m = when (mode) {
                        0 -> m.copy(w = (m.w + 2f * local.x / fit.width).coerceIn(0.05f, 3f))
                        1 -> m.copy(h = (m.h - 2f * local.y / fit.height).coerceIn(0.05f, 3f))
                        2 -> m.copy(feather = (m.feather + local.y / (gap * 5f)).coerceIn(0f, 1f))
                        else -> m.copy(
                            cx = (m.cx + pan.x / fit.width).coerceIn(-1f, 1f),
                            cy = (m.cy + pan.y / fit.height).coerceIn(-1f, 1f)
                        )
                    }
                    if (event.changes.any { it.positionChanged() }) {
                        changed = true
                        liveMask = m.pack()
                    }
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
                if (changed) maskCommit?.invoke(m.pack())
                liveMask = null
            }
        }
    } else {
        Modifier
    }

    return this
        .then(gesture)
        .drawWithContent {
            drawContent()
            if (editing) {
                val fit = fitRect(size, content)
                val green = Color(0xFF1DE9B6)
                val c = maskCenter(spec, fit)
                if (spec.name in lineMasks) {
                    val vertical = spec.name == "left" || spec.name == "right"
                    val long = maxOf(size.width, size.height) * 2f
                    val offs = if (spec.name == "band") {
                        listOf(-spec.h * fit.height / 2f, spec.h * fit.height / 2f)
                    } else {
                        listOf(0f)
                    }
                    for (d in offs) {
                        val a = if (vertical) turn(d, -long, spec.rot) else turn(-long, d, spec.rot)
                        val b = if (vertical) turn(d, long, spec.rot) else turn(long, d, spec.rot)
                        drawLine(green, c + a, c + b, 2.dp.toPx())
                    }
                } else {
                    val outline = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                    outline.style = android.graphics.Paint.Style.STROKE
                    outline.strokeWidth = 2.dp.toPx()
                    outline.color = green.toArgb()
                    drawContext.canvas.nativeCanvas.drawPath(maskPath(spec, fit), outline)
                }
                drawCircle(green, 7.dp.toPx(), c, style = Stroke(2.dp.toPx()))
                val hs = handles(spec, fit, 28.dp.toPx())
                for (i in 0 until 3) {
                    val usable = i == 2 || spec.name !in lineMasks || (i == 1 && spec.name == "band")
                    if (!usable) continue
                    drawCircle(Color.White, 12.dp.toPx(), hs[i])
                    drawCircle(Color(0xFF222222), if (i == 2) 5.dp.toPx() else 3.dp.toPx(), hs[i])
                }
            }
        }
        .graphicsLayer {
            alpha = op.coerceIn(0f, 1f)
            compositingStrategy = CompositingStrategy.Offscreen
        }
        .drawWithContent {
            drawContent()
            if (spec.name.isNotEmpty()) {
                val fit = fitRect(size, content)
                val path = maskPath(spec, fit)
                val canvas = drawContext.canvas.nativeCanvas
                val mode = if (spec.invert) {
                    android.graphics.PorterDuff.Mode.DST_OUT
                } else {
                    android.graphics.PorterDuff.Mode.DST_IN
                }
                val layer = android.graphics.Paint()
                layer.xfermode = android.graphics.PorterDuffXfermode(mode)
                canvas.saveLayer(0f, 0f, size.width, size.height, layer)
                val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                fill.color = android.graphics.Color.WHITE
                val blur = spec.feather * 0.15f * minOf(fit.width, fit.height)
                if (blur > 0.5f) {
                    fill.maskFilter = android.graphics.BlurMaskFilter(
                        blur, android.graphics.BlurMaskFilter.Blur.NORMAL
                    )
                }
                canvas.drawPath(path, fill)
                canvas.restore()
                if (spec.border > 0f && spec.name !in lineMasks) {
                    val edge = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                    edge.style = android.graphics.Paint.Style.STROKE
                    edge.strokeWidth = spec.border * 0.15f * minOf(fit.width, fit.height)
                    edge.color = spec.color
                    canvas.drawPath(path, edge)
                }
            }
        }
}

@Composable
private fun LookHeader(title: String, onClose: () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        Text(title, color = Color.White, fontSize = 15.sp, modifier = Modifier.align(Alignment.Center))
        Text(
            "✓",
            color = Color.White,
            fontSize = 22.sp,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .clickable { onClose() }
                .padding(8.dp)
        )
    }
}

private val borderColors = listOf(
    0xFFFFFFFF, 0xFFCCCCCC, 0xFF999999, 0xFF666666, 0xFF000000, 0xFFFFCDD2,
    0xFFFF8A80, 0xFFFF5252, 0xFFFF1744, 0xFFB71C1C, 0xFFFFE0B2, 0xFFFFD180,
    0xFFFF8A3D, 0xFFFFEB3B, 0xFF34C759, 0xFF2196F3, 0xFF7C4DFF, 0xFFFF80AB
).map { Color(it) }

@Composable
fun LookMaskPanel(
    cur: Clip?,
    updateClip: (String, (Clip) -> Clip) -> Unit,
    onClose: () -> Unit
) {
    val latestCur = rememberUpdatedState(cur)
    val latestUpdate = rememberUpdatedState(updateClip)

    fun save(m: MaskSpec) {
        val c = latestCur.value ?: return
        latestUpdate.value(c.id) { it.copy(mask = m.pack()) }
    }

    DisposableEffect(Unit) {
        maskEditing = true
        maskCommit = { s -> save(parseMask(s)) }
        onDispose {
            maskEditing = false
            maskCommit = null
            liveMask = null
        }
    }

    val spec = parseMask(liveMask ?: cur?.mask ?: "")

    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF262626))
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Box(Modifier.fillMaxWidth()) {
            LookHeader("Mask", onClose)
            if (spec.name.isNotEmpty()) {
                Text(
                    "◖◗",
                    color = if (spec.invert) Color.White else Color(0xFF777777),
                    fontSize = 18.sp,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .clickable { save(spec.copy(invert = !spec.invert)) }
                        .padding(8.dp)
                )
            }
        }
        LazyRow(
            Modifier.padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            items(maskNames) { name ->
                Canvas(
                    Modifier
                        .size(34.dp)
                        .clickable {
                            if (cur != null && spec.name != name) {
                                val d = parseMask(name)
                                save(d.copy(feather = spec.feather, border = spec.border, color = spec.color))
                            }
                        }
                ) {
                    val tint = if (spec.name == name) Color.White else Color(0xFF777777)
                    if (name.isEmpty()) {
                        drawCircle(tint, radius = size.minDimension * 0.45f, style = Stroke(size.width * 0.08f))
                        drawLine(
                            tint,
                            Offset(size.width * 0.19f, size.height * 0.19f),
                            Offset(size.width * 0.81f, size.height * 0.81f),
                            size.width * 0.08f
                        )
                    } else {
                        drawRoundRect(tint, cornerRadius = CornerRadius(size.width * 0.08f))
                        val inner = Rect(
                            size.width * 0.12f, size.height * 0.12f,
                            size.width * 0.88f, size.height * 0.88f
                        )
                        drawPath(lookPath(name, inner), Color(0xFF262626))
                    }
                }
            }
        }
        if (spec.name.isNotEmpty() && spec.name !in lineMasks) {
            var width by remember(cur?.id, spec.border) { mutableStateOf(spec.border) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Border", color = Color.White, fontSize = 12.sp)
                Spacer(Modifier.width(10.dp))
                Slider(
                    value = width,
                    onValueChange = {
                        width = it
                        liveMask = spec.copy(border = it).pack()
                    },
                    valueRange = 0f..1f,
                    onValueChangeFinished = {
                        save(spec.copy(border = width))
                        liveMask = null
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color(0xFF555555)
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
            LazyRow(Modifier.padding(bottom = 6.dp)) {
                items(borderColors) { colr ->
                    Box(
                        Modifier
                            .width(24.dp)
                            .height(34.dp)
                            .background(colr)
                            .clickable {
                                save(
                                    spec.copy(
                                        color = colr.toArgb(),
                                        border = if (spec.border > 0f) spec.border else 0.3f
                                    )
                                )
                            }
                    )
                }
            }
        }
    }
}

@Composable
fun LookOpacityPanel(
    cur: Clip?,
    updateClip: (String, (Clip) -> Clip) -> Unit,
    onClose: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF262626))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        LookHeader("Opacity", onClose)
        if (cur != null) {
            var op by remember(cur.id, cur.opacity) { mutableStateOf(cur.opacity) }
            Row(
                Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Canvas(Modifier.size(20.dp)) {
                    val cell = size.width / 4f
                    for (row in 0 until 4) {
                        for (col in 0 until 4) {
                            if ((row + col) % 2 == 0) {
                                drawRect(
                                    Color.White.copy(alpha = 1f - (row + col) * 0.12f),
                                    topLeft = Offset(col * cell, row * cell),
                                    size = Size(cell, cell)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(16.dp))
                Slider(
                    value = op,
                    onValueChange = {
                        op = it
                        liveOpacity = it
                    },
                    valueRange = 0f..1f,
                    onValueChangeFinished = {
                        updateClip(cur.id) { it.copy(opacity = op) }
                        liveOpacity = null
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color(0xFF555555)
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Text("Pehle koi clip chuno.", color = Theme.sub, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
        }
    }
}
