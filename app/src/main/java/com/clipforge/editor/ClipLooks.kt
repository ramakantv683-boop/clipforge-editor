package com.clipforge.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

var liveOpacity by mutableStateOf<Float?>(null)

val maskNames = listOf(
    "", "top", "bottom", "band", "left", "right", "frame", "circle",
    "heart", "capsule", "round", "star", "diamond", "hexagon", "triangle"
)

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
        "frame" -> p.addRect(Rect(l + w * 0.1f, t + h * 0.1f, r.right - w * 0.1f, r.bottom - h * 0.1f))
        "circle" -> p.addOval(sq)
        "capsule" -> p.addRoundRect(
            RoundRect(
                Rect(l + w * 0.05f, cy - m * 0.3f, r.right - w * 0.05f, cy + m * 0.3f),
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

private class FittedMask(val mask: String, val content: IntSize) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        var fw = size.width
        var fh = size.height
        if (content.width > 0 && content.height > 0) {
            val s = minOf(size.width / content.width, size.height / content.height)
            fw = content.width * s
            fh = content.height * s
        }
        val left = (size.width - fw) / 2f
        val top = (size.height - fh) / 2f
        return Outline.Generic(lookPath(mask, Rect(left, top, left + fw, top + fh)))
    }
}

fun Modifier.clipLook(clip: Clip?, content: IntSize): Modifier {
    if (clip == null) return this
    val op = liveOpacity ?: clip.opacity
    if (op >= 1f && clip.mask.isEmpty()) return this
    return this.graphicsLayer(
        alpha = op.coerceIn(0f, 1f),
        shape = FittedMask(clip.mask, content),
        clip = clip.mask.isNotEmpty()
    )
}

@Composable
private fun LookHeader(title: String, onClose: () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        Text(
            title,
            color = Color.White,
            fontSize = 15.sp,
            modifier = Modifier.align(Alignment.Center)
        )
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

@Composable
fun LookMaskPanel(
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
        LookHeader("Mask", onClose)
        LazyRow(
            Modifier.padding(vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            items(maskNames) { name ->
                val chosen = cur != null && cur.mask == name
                Canvas(
                    Modifier
                        .size(34.dp)
                        .clickable {
                            if (cur != null) updateClip(cur.id) { it.copy(mask = name) }
                        }
                ) {
                    val tint = if (chosen) Color.White else Color(0xFF777777)
                    if (name.isEmpty()) {
                        val rad = size.minDimension * 0.45f
                        drawCircle(tint, radius = rad, style = Stroke(size.width * 0.08f))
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
