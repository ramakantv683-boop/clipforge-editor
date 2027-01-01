package com.clipforge.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

private fun DrawScope.drawInShotIcon(id: String, color: Color) {
    val w = size.width
    val h = size.height
    val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val thin = Stroke(width = w * 0.065f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    // line: mota ya patla, x/y 0 se 1 tak
    fun ln(x1: Float, y1: Float, x2: Float, y2: Float, width: Float = stroke.width) {
        drawLine(color, Offset(w * x1, h * y1), Offset(w * x2, h * y2), width, StrokeCap.Round)
    }
    fun box(x: Float, y: Float, bw: Float, bh: Float, r: Float, style: Stroke?) {
        if (style == null) {
            drawRoundRect(color, Offset(w * x, h * y), Size(w * bw, h * bh), CornerRadius(w * r, w * r))
        } else {
            drawRoundRect(color, Offset(w * x, h * y), Size(w * bw, h * bh), CornerRadius(w * r, w * r), style = style)
        }
    }
    fun dot(x: Float, y: Float, r: Float, alpha: Float = 1f) {
        drawCircle(color.copy(alpha = alpha), radius = w * r, center = Offset(w * x, h * y))
    }
    fun ring(x: Float, y: Float, r: Float, style: Stroke) {
        drawCircle(color, radius = w * r, center = Offset(w * x, h * y), style = style)
    }

    when (id) {
        "crop" -> {
            ln(0.32f, 0.16f, 0.32f, 0.68f, thin.width)
            ln(0.32f, 0.68f, 0.84f, 0.68f, thin.width)
            ln(0.16f, 0.32f, 0.68f, 0.32f, thin.width)
            ln(0.68f, 0.32f, 0.68f, 0.84f, thin.width)
        }
        "elements" -> {
            ring(0.32f, 0.32f, 0.15f, thin)
            box(0.55f, 0.18f, 0.28f, 0.28f, 0.05f, thin)
            val tri = Path().apply {
                moveTo(w * 0.32f, h * 0.55f)
                lineTo(w * 0.48f, h * 0.83f)
                lineTo(w * 0.16f, h * 0.83f)
                close()
            }
            drawPath(tri, color = color, style = thin)
            ln(0.69f, 0.55f, 0.69f, 0.83f, thin.width)
            ln(0.55f, 0.69f, 0.83f, 0.69f, thin.width)
        }
        "animation2" -> {
            ring(0.5f, 0.3f, 0.15f, thin)
            dot(0.5f, 0.3f, 0.055f)
            val air = Path().apply {
                moveTo(w * 0.14f, h * 0.64f)
                quadraticTo(w * 0.32f, h * 0.50f, w * 0.5f, h * 0.64f)
                quadraticTo(w * 0.68f, h * 0.78f, w * 0.86f, h * 0.64f)
            }
            drawPath(air, color = color, style = thin)
            ln(0.3f, 0.84f, 0.7f, 0.84f, thin.width)
        }
        "add_element" -> {
            box(0.18f, 0.18f, 0.64f, 0.64f, 0.14f, thin)
            ln(0.5f, 0.33f, 0.5f, 0.67f)
            ln(0.33f, 0.5f, 0.67f, 0.5f)
        }
        "canvas" -> {
            ln(0.16f, 0.38f, 0.16f, 0.16f)
            ln(0.16f, 0.16f, 0.38f, 0.16f)
            ln(0.62f, 0.16f, 0.84f, 0.16f)
            ln(0.84f, 0.16f, 0.84f, 0.38f)
            ln(0.16f, 0.62f, 0.16f, 0.84f)
            ln(0.16f, 0.84f, 0.38f, 0.84f)
            ln(0.62f, 0.84f, 0.84f, 0.84f)
            ln(0.84f, 0.62f, 0.84f, 0.84f)
        }
        "audio" -> {
            ln(0.64f, 0.22f, 0.64f, 0.68f)
            ln(0.64f, 0.22f, 0.84f, 0.30f)
            drawOval(color, Offset(w * 0.30f, h * 0.56f), Size(w * 0.36f, h * 0.26f))
        }
        "sticker" -> {
            ring(0.5f, 0.5f, 0.34f, stroke)
            dot(0.38f, 0.43f, 0.045f)
            dot(0.62f, 0.43f, 0.045f)
            val smile = Path().apply {
                moveTo(w * 0.35f, h * 0.56f)
                quadraticTo(w * 0.5f, h * 0.70f, w * 0.65f, h * 0.56f)
            }
            drawPath(smile, color = color, style = thin)
        }
        "text" -> {
            ln(0.24f, 0.24f, 0.76f, 0.24f, stroke.width * 1.15f)
            ln(0.5f, 0.24f, 0.5f, 0.78f, stroke.width * 1.15f)
        }
        "effect" -> {
            val star = Path()
            for (i in 0 until 10) {
                val rad = if (i % 2 == 0) w * 0.36f else w * 0.15f
                val angle = Math.toRadians(-90.0 + i * 36.0)
                val px = w * 0.5f + (rad * cos(angle)).toFloat()
                val py = h * 0.5f + (rad * sin(angle)).toFloat()
                if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
            }
            star.close()
            drawPath(star, color = color)
        }
        "filter" -> {
            dot(0.5f, 0.36f, 0.22f, 0.95f)
            dot(0.38f, 0.60f, 0.22f, 0.75f)
            dot(0.62f, 0.60f, 0.22f, 0.55f)
        }
        "pip" -> {
            box(0.20f, 0.24f, 0.60f, 0.52f, 0.08f, stroke)
            box(0.46f, 0.46f, 0.24f, 0.20f, 0.04f, null)
        }
        "precut" -> {
            ln(0.26f, 0.26f, 0.74f, 0.74f)
            ln(0.74f, 0.26f, 0.26f, 0.74f)
            ring(0.30f, 0.72f, 0.09f, thin)
            ring(0.70f, 0.72f, 0.09f, thin)
        }
        "split" -> {
            box(0.20f, 0.28f, 0.22f, 0.44f, 0.04f, null)
            ln(0.50f, 0.18f, 0.50f, 0.82f)
            box(0.58f, 0.28f, 0.22f, 0.44f, 0.04f, null)
        }
        "delete" -> {
            ln(0.26f, 0.28f, 0.74f, 0.28f)
            ln(0.40f, 0.20f, 0.60f, 0.20f)
            box(0.31f, 0.34f, 0.38f, 0.44f, 0.06f, null)
        }
        "volume" -> drawSpeakerIcon(color = color, muted = false)
        "background" -> {
            box(0.22f, 0.24f, 0.56f, 0.52f, 0.06f, stroke)
            for (i in 1..3) {
                val p = i * 0.14f
                ln(0.24f + p, 0.74f, 0.52f + p, 0.26f, thin.width)
            }
        }
        "speed" -> {
            drawArc(
                color = color, startAngle = 150f, sweepAngle = 240f, useCenter = false,
                topLeft = Offset(w * 0.20f, h * 0.22f), size = Size(w * 0.60f, h * 0.60f), style = stroke
            )
            ln(0.50f, 0.52f, 0.70f, 0.32f)
        }
        "animation" -> {
            box(0.24f, 0.26f, 0.46f, 0.42f, 0.06f, stroke)
            ln(0.32f, 0.76f, 0.78f, 0.76f, thin.width)
            ln(0.72f, 0.70f, 0.78f, 0.76f, thin.width)
            ln(0.72f, 0.82f, 0.78f, 0.76f, thin.width)
        }
        "cutout" -> {
            dot(0.54f, 0.34f, 0.13f)
            val body = Path().apply {
                moveTo(w * 0.30f, h * 0.76f)
                quadraticTo(w * 0.30f, h * 0.52f, w * 0.54f, h * 0.52f)
                quadraticTo(w * 0.78f, h * 0.52f, w * 0.78f, h * 0.76f)
                close()
            }
            drawPath(body, color = color)
            dot(0.28f, 0.32f, 0.045f, 0.75f)
            dot(0.22f, 0.44f, 0.04f, 0.55f)
        }
        "mask" -> {
            box(0.22f, 0.24f, 0.56f, 0.52f, 0.08f, stroke)
            dot(0.50f, 0.50f, 0.14f)
        }
        "opacity" -> {
            val cw = w * 0.14f
            val ch = h * 0.13f
            for (r in 0 until 4) {
                for (c in 0 until 4) {
                    if ((r + c) % 2 == 0) {
                        val alpha = 1f - ((r + c) * 0.1f).coerceAtMost(0.7f)
                        drawRect(
                            color = color.copy(alpha = alpha),
                            topLeft = Offset(w * 0.22f + c * cw, h * 0.24f + r * ch),
                            size = Size(cw, ch)
                        )
                    }
                }
            }
        }
        "replace" -> {
            box(0.22f, 0.24f, 0.34f, 0.30f, 0.05f, null)
            box(0.44f, 0.46f, 0.34f, 0.30f, 0.05f, thin)
            ln(0.62f, 0.28f, 0.74f, 0.28f, thin.width)
            ln(0.74f, 0.28f, 0.74f, 0.40f, thin.width)
        }
        "voice_effect" -> {
            ring(0.44f, 0.32f, 0.11f, thin)
            val arc = Path().apply {
                moveTo(w * 0.26f, h * 0.72f)
                quadraticTo(w * 0.26f, h * 0.50f, w * 0.44f, h * 0.50f)
                quadraticTo(w * 0.62f, h * 0.50f, w * 0.62f, h * 0.72f)
            }
            drawPath(arc, color = color, style = thin)
            ln(0.66f, 0.56f, 0.66f, 0.72f, thin.width)
            ln(0.75f, 0.48f, 0.75f, 0.76f, thin.width)
            ln(0.84f, 0.58f, 0.84f, 0.70f, thin.width)
        }
        "duplicate" -> {
            box(0.24f, 0.26f, 0.24f, 0.48f, 0.05f, stroke)
            box(0.54f, 0.26f, 0.24f, 0.48f, 0.05f, stroke)
        }
        "copy" -> {
            box(0.38f, 0.20f, 0.40f, 0.44f, 0.06f, thin)
            box(0.22f, 0.38f, 0.40f, 0.44f, 0.06f, stroke)
        }
        "rotate" -> {
            drawArc(
                color = color, startAngle = 30f, sweepAngle = 290f, useCenter = false,
                topLeft = Offset(w * 0.22f, h * 0.22f), size = Size(w * 0.56f, h * 0.56f), style = stroke
            )
            ln(0.72f, 0.24f, 0.78f, 0.36f)
            ln(0.64f, 0.38f, 0.78f, 0.36f)
        }
    }
}

@Composable
fun ToolItem(
    emoji: String,
    name: String,
    active: Boolean,
    light: Boolean = false,
    onClick: () -> Unit
) {
    val on = if (light) CanvaUi.purple else Theme.accent
    val tint = if (active) on else if (light) CanvaUi.sub else Color.White
    Column(
        Modifier
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawInShotIcon(emoji, tint)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            name,
            color = if (active) on else if (light) CanvaUi.sub else Color(0xFFD6D6D6),
            fontSize = 11.sp,
            fontStyle = FontStyle.Italic
        )
    }
}
