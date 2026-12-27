package com.clipforge.editor

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

val toolList = listOf(
    "canvas" to "Canvas",
    "audio" to "Audio",
    "sticker" to "Sticker",
    "text" to "Text",
    "effect" to "Effect",
    "filter" to "Filter",
    "pip" to "PIP",
    "precut" to "Precut",
    "split" to "Split",
    "delete" to "Delete",
    "volume" to "Volume",
    "background" to "Background",
    "speed" to "Speed",
    "animation" to "Animation",
    "cutout" to "Cutout",
    "mask" to "Mask",
    "opacity" to "Opacity",
    "replace" to "Replace",
    "voice_effect" to "Voice Effect",
    "duplicate" to "Duplicate",
    "copy" to "Copy",
    "rotate" to "Rotate",
    "elements" to "Elements",
    "add_element" to "Add Element"
)

val canvasOptions = listOf("16:9", "9:16", "1:1", "4:5", "4:3")

val filterOptions = listOf(
    "None" to "",
    "B&W" to "bw",
    "Sepia" to "sepia",
    "Warm" to "warm",
    "Cool" to "cool",
    "Vivid" to "vivid",
    "Fade" to "fade",
    "Drama" to "drama"
)

val emojiList = listOf(
    "😀", "😂", "😍", "😎", "🔥", "❤️", "⭐", "🎉",
    "👍", "💯", "🌈", "🎵", "✨", "👑", "🌸", "🚀"
)

val textColors = listOf(
    Color.White,
    Color(0xFFFFEB3B),
    Color(0xFFFF2D55),
    Color(0xFF4CAF50),
    Color(0xFF2196F3),
    Color.Black
)

class Snap(val clips: List<Clip>, val settings: Settings)

fun filterMatrix(name: String): FloatArray? {
    return when (name) {
        "bw" -> floatArrayOf(
            0.2126f, 0.7152f, 0.0722f, 0f, 0f,
            0.2126f, 0.7152f, 0.0722f, 0f, 0f,
            0.2126f, 0.7152f, 0.0722f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        "sepia" -> floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        "warm" -> floatArrayOf(
            1.12f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 0.88f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        "cool" -> floatArrayOf(
            0.88f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1.12f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        "vivid" -> floatArrayOf(
            1.3148f, -0.286f, -0.0288f, 0f, 0f,
            -0.0852f, 1.114f, -0.0288f, 0f, 0f,
            -0.0852f, -0.286f, 1.3712f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        "fade" -> floatArrayOf(
            0.85f, 0f, 0f, 0f, 25f,
            0f, 0.85f, 0f, 0f, 25f,
            0f, 0f, 0.85f, 0f, 25f,
            0f, 0f, 0f, 1f, 0f
        )
        "drama" -> floatArrayOf(
            1.3f, 0f, 0f, 0f, -38f,
            0f, 1.3f, 0f, 0f, -38f,
            0f, 0f, 1.3f, 0f, -38f,
            0f, 0f, 0f, 1f, 0f
        )
        else -> null
    }
}

fun fmtTime(ms: Long): String {
    val s = ms / 1000
    return String.format("%02d:%02d", s / 60, s % 60)
}

fun photoDims(f: File?): IntSize {
    if (f == null || isVideoFile(f)) return IntSize.Zero
    return try {
        val o = BitmapFactory.Options()
        o.inJustDecodeBounds = true
        BitmapFactory.decodeFile(f.absolutePath, o)
        IntSize(o.outWidth, o.outHeight)
    } catch (e: Exception) {
        IntSize.Zero
    }
}

fun previewScale(box: IntSize, c: IntSize, rot: Int, fill: Boolean): Float {
    if (box.width == 0 || box.height == 0 || c.width == 0 || c.height == 0) return 1f
    val bw = box.width.toFloat()
    val bh = box.height.toFloat()
    val cw = c.width.toFloat()
    val ch = c.height.toFloat()
    val swapped = rot % 180 == 90
    val rw = if (swapped) ch else cw
    val rh = if (swapped) cw else ch
    val normal = minOf(bw / cw, bh / ch)
    val target = if (fill) maxOf(bw / rw, bh / rh) else minOf(bw / rw, bh / rh)
    return target / normal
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
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) Theme.accent else Theme.surface)
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Text(text, color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun TabIcon(symbol: String, selected: Boolean, gradient: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Theme.surface else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        if (gradient) {
            Text(
                symbol,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(brush = Theme.gradient)
            )
        } else {
            Text(symbol, fontSize = 20.sp, color = Color.White)
        }
    }
}

fun DrawScope.drawSpeakerIcon(color: Color, muted: Boolean = false) {
    val w = size.width
    val h = size.height
    val thin = Stroke(width = w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val sp = Path().apply {
        moveTo(w * 0.22f, h * 0.38f)
        lineTo(w * 0.38f, h * 0.38f)
        lineTo(w * 0.56f, h * 0.22f)
        lineTo(w * 0.56f, h * 0.78f)
        lineTo(w * 0.38f, h * 0.62f)
        lineTo(w * 0.22f, h * 0.62f)
        close()
    }
    drawPath(sp, color = color)
    if (muted) {
        drawLine(color, Offset(w * 0.66f, h * 0.36f), Offset(w * 0.86f, h * 0.64f), thin.width, StrokeCap.Round)
        drawLine(color, Offset(w * 0.86f, h * 0.36f), Offset(w * 0.66f, h * 0.64f), thin.width, StrokeCap.Round)
    } else {
        drawArc(
            color = color,
            startAngle = -45f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(w * 0.52f, h * 0.28f),
            size = Size(w * 0.28f, h * 0.44f),
            style = thin
        )
    }
}

private fun DrawScope.drawInShotIcon(id: String, color: Color) {
    val w = size.width
    val h = size.height
    val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val thin = Stroke(width = w * 0.065f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    when (id) {
        "elements" -> {
            drawCircle(color, radius = w * 0.15f, center = Offset(w * 0.32f, h * 0.32f), style = thin)
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.55f, h * 0.18f),
                size = Size(w * 0.28f, h * 0.28f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                style = thin
            )
            val tri = Path().apply {
                moveTo(w * 0.32f, h * 0.55f)
                lineTo(w * 0.48f, h * 0.83f)
                lineTo(w * 0.16f, h * 0.83f)
                close()
            }
            drawPath(tri, color = color, style = thin)
            drawLine(color, Offset(w * 0.69f, h * 0.55f), Offset(w * 0.69f, h * 0.83f), thin.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.55f, h * 0.69f), Offset(w * 0.83f, h * 0.69f), thin.width, StrokeCap.Round)
        }
        "add_element" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.18f, h * 0.18f),
                size = Size(w * 0.64f, h * 0.64f),
                cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
                style = thin
            )
            drawLine(color, Offset(w * 0.5f, h * 0.33f), Offset(w * 0.5f, h * 0.67f), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.33f, h * 0.5f), Offset(w * 0.67f, h * 0.5f), stroke.width, StrokeCap.Round)
        }
        "canvas" -> {
            val m = w * 0.16f
            val len = w * 0.22f
            drawLine(color, Offset(m, m + len), Offset(m, m), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(m, m), Offset(m + len, m), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(w - m - len, m), Offset(w - m, m), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(w - m, m), Offset(w - m, m + len), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(m, h - m - len), Offset(m, h - m), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(m, h - m), Offset(m + len, h - m), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(w - m - len, h - m), Offset(w - m, h - m), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(w - m, h - m - len), Offset(w - m, h - m), stroke.width, StrokeCap.Round)
        }
        "audio" -> {
            val stemX = w * 0.64f
            val topY = h * 0.22f
            val botY = h * 0.68f
            drawLine(color, Offset(stemX, topY), Offset(stemX, botY), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(stemX, topY), Offset(w * 0.84f, topY + h * 0.08f), stroke.width, StrokeCap.Round)
            drawOval(
                color = color,
                topLeft = Offset(w * 0.30f, botY - h * 0.12f),
                size = Size(w * 0.36f, h * 0.26f)
            )
        }
        "sticker" -> {
            val r = w * 0.34f
            drawCircle(color, radius = r, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
            drawCircle(color, radius = w * 0.045f, center = Offset(w * 0.38f, h * 0.43f))
            drawCircle(color, radius = w * 0.045f, center = Offset(w * 0.62f, h * 0.43f))
            val smile = Path().apply {
                moveTo(w * 0.35f, h * 0.56f)
                quadraticTo(w * 0.5f, h * 0.70f, w * 0.65f, h * 0.56f)
            }
            drawPath(smile, color = color, style = thin)
        }
        "text" -> {
            drawLine(color, Offset(w * 0.24f, h * 0.24f), Offset(w * 0.76f, h * 0.24f), stroke.width * 1.15f, StrokeCap.Round)
            drawLine(color, Offset(w * 0.5f, h * 0.24f), Offset(w * 0.5f, h * 0.78f), stroke.width * 1.15f, StrokeCap.Round)
        }
        "effect" -> {
            val outerR = w * 0.36f
            val innerR = w * 0.15f
            val c = Offset(w * 0.5f, h * 0.5f)
            val star = Path()
            for (i in 0 until 10) {
                val rad = if (i % 2 == 0) outerR else innerR
                val angle = Math.toRadians((-90.0 + i * 36.0))
                val px = c.x + (rad * cos(angle)).toFloat()
                val py = c.y + (rad * sin(angle)).toFloat()
                if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
            }
            star.close()
            drawPath(star, color = color)
        }
        "filter" -> {
            val r = w * 0.22f
            drawCircle(color.copy(alpha = 0.95f), radius = r, center = Offset(w * 0.5f, h * 0.36f))
            drawCircle(color.copy(alpha = 0.75f), radius = r, center = Offset(w * 0.38f, h * 0.60f))
            drawCircle(color.copy(alpha = 0.55f), radius = r, center = Offset(w * 0.62f, h * 0.60f))
        }
        "pip" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.20f, h * 0.24f),
                size = Size(w * 0.60f, h * 0.52f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                style = stroke
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.46f, h * 0.46f),
                size = Size(w * 0.24f, h * 0.20f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
            )
        }
        "precut" -> {
            drawLine(color, Offset(w * 0.26f, h * 0.26f), Offset(w * 0.74f, h * 0.74f), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.74f, h * 0.26f), Offset(w * 0.26f, h * 0.74f), stroke.width, StrokeCap.Round)
            drawCircle(color, radius = w * 0.09f, center = Offset(w * 0.30f, h * 0.72f), style = thin)
            drawCircle(color, radius = w * 0.09f, center = Offset(w * 0.70f, h * 0.72f), style = thin)
        }
        "split" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.20f, h * 0.28f),
                size = Size(w * 0.22f, h * 0.44f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
            )
            drawLine(color, Offset(w * 0.50f, h * 0.18f), Offset(w * 0.50f, h * 0.82f), stroke.width, StrokeCap.Round)
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.58f, h * 0.28f),
                size = Size(w * 0.22f, h * 0.44f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
            )
        }
        "delete" -> {
            drawLine(color, Offset(w * 0.26f, h * 0.28f), Offset(w * 0.74f, h * 0.28f), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.40f, h * 0.20f), Offset(w * 0.60f, h * 0.20f), stroke.width, StrokeCap.Round)
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.31f, h * 0.34f),
                size = Size(w * 0.38f, h * 0.44f),
                cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
            )
        }
        "volume" -> {
            drawSpeakerIcon(color = color, muted = false)
        }
        "background" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.22f, h * 0.24f),
                size = Size(w * 0.56f, h * 0.52f),
                cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                style = stroke
            )
            for (i in 1..3) {
                val p = i * 0.14f
                drawLine(
                    color,
                    Offset(w * (0.24f + p), h * 0.74f),
                    Offset(w * (0.52f + p), h * 0.26f),
                    thin.width,
                    StrokeCap.Round
                )
            }
        }
        "speed" -> {
            drawArc(
                color = color,
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = Offset(w * 0.20f, h * 0.22f),
                size = Size(w * 0.60f, h * 0.60f),
                style = stroke
            )
            drawLine(color, Offset(w * 0.50f, h * 0.52f), Offset(w * 0.70f, h * 0.32f), stroke.width, StrokeCap.Round)
        }
        "animation" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.24f, h * 0.26f),
                size = Size(w * 0.46f, h * 0.42f),
                cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                style = stroke
            )
            drawLine(color, Offset(w * 0.32f, h * 0.76f), Offset(w * 0.78f, h * 0.76f), thin.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.72f, h * 0.70f), Offset(w * 0.78f, h * 0.76f), thin.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.72f, h * 0.82f), Offset(w * 0.78f, h * 0.76f), thin.width, StrokeCap.Round)
        }
        "cutout" -> {
            drawCircle(color, radius = w * 0.13f, center = Offset(w * 0.54f, h * 0.34f))
            val body = Path().apply {
                moveTo(w * 0.30f, h * 0.76f)
                quadraticTo(w * 0.30f, h * 0.52f, w * 0.54f, h * 0.52f)
                quadraticTo(w * 0.78f, h * 0.52f, w * 0.78f, h * 0.76f)
                close()
            }
            drawPath(body, color = color)
            drawCircle(color.copy(alpha = 0.75f), radius = w * 0.045f, center = Offset(w * 0.28f, h * 0.32f))
            drawCircle(color.copy(alpha = 0.55f), radius = w * 0.04f, center = Offset(w * 0.22f, h * 0.44f))
        }
        "mask" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.22f, h * 0.24f),
                size = Size(w * 0.56f, h * 0.52f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                style = stroke
            )
            drawCircle(color, radius = w * 0.14f, center = Offset(w * 0.50f, h * 0.50f))
        }
        "opacity" -> {
            val cells = 4
            val cw = (w * 0.56f) / cells
            val ch = (h * 0.52f) / cells
            val sx = w * 0.22f
            val sy = h * 0.24f
            for (r in 0 until cells) {
                for (c in 0 until cells) {
                    if ((r + c) % 2 == 0) {
                        val alpha = 1f - ((r + c) * 0.1f).coerceAtMost(0.7f)
                        drawRect(
                            color = color.copy(alpha = alpha),
                            topLeft = Offset(sx + c * cw, sy + r * ch),
                            size = Size(cw, ch)
                        )
                    }
                }
            }
        }
        "replace" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.22f, h * 0.24f),
                size = Size(w * 0.34f, h * 0.30f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.44f, h * 0.46f),
                size = Size(w * 0.34f, h * 0.30f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                style = thin
            )
            drawLine(color, Offset(w * 0.62f, h * 0.28f), Offset(w * 0.74f, h * 0.28f), thin.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.74f, h * 0.28f), Offset(w * 0.74f, h * 0.40f), thin.width, StrokeCap.Round)
        }
        "voice_effect" -> {
            drawCircle(color, radius = w * 0.11f, center = Offset(w * 0.44f, h * 0.32f), style = thin)
            val arc = Path().apply {
                moveTo(w * 0.26f, h * 0.72f)
                quadraticTo(w * 0.26f, h * 0.50f, w * 0.44f, h * 0.50f)
                quadraticTo(w * 0.62f, h * 0.50f, w * 0.62f, h * 0.72f)
            }
            drawPath(arc, color = 
          "mask" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.22f, h * 0.24f),
                size = Size(w * 0.56f, h * 0.52f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                style = stroke
            )
            drawCircle(color, radius = w * 0.14f, center = Offset(w * 0.50f, h * 0.50f))
        }
        "opacity" -> {
            val cells = 4
            val cw = (w * 0.56f) / cells
            val ch = (h * 0.52f) / cells
            val sx = w * 0.22f
            val sy = h * 0.24f
            for (r in 0 until cells) {
                for (c in 0 until cells) {
                    if ((r + c) % 2 == 0) {
                        val alpha = 1f - ((r + c) * 0.1f).coerceAtMost(0.7f)
                        drawRect(
                            color = color.copy(alpha = alpha),
                            topLeft = Offset(sx + c * cw, sy + r * ch),
                            size = Size(cw, ch)
                        )
                    }
                }
            }
        }
        "replace" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.22f, h * 0.24f),
                size = Size(w * 0.34f, h * 0.30f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.44f, h * 0.46f),
                size = Size(w * 0.34f, h * 0.30f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                style = thin
            )
            drawLine(color, Offset(w * 0.62f, h * 0.28f), Offset(w * 0.74f, h * 0.28f), thin.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.74f, h * 0.28f), Offset(w * 0.74f, h * 0.40f), thin.width, StrokeCap.Round)
        }
        "voice_effect" -> {
            drawCircle(color, radius = w * 0.11f, center = Offset(w * 0.44f, h * 0.32f), style = thin)
            val arc = Path().apply {
                moveTo(w * 0.26f, h * 0.72f)
                quadraticTo(w * 0.26f, h * 0.50f, w * 0.44f, h * 0.50f)
                quadraticTo(w * 0.62f, h * 0.50f, w * 0.62f, h * 0.72f)
            }
            drawPath(arc, color = color, style = thin)
            drawLine(color, Offset(w * 0.66f, h * 0.56f), Offset(w * 0.66f, h * 0.72f), thin.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.75f, h * 0.48f), Offset(w * 0.75f, h * 0.76f), thin.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.84f, h * 0.58f), Offset(w * 0.84f, h * 0.70f), thin.width, StrokeCap.Round)
        }
        "duplicate" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.24f, h * 0.26f),
                size = Size(w * 0.24f, h * 0.48f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                style = stroke
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.54f, h * 0.26f),
                size = Size(w * 0.24f, h * 0.48f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                style = stroke
            )
        }
        "copy" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.38f, h * 0.20f),
                size = Size(w * 0.40f, h * 0.44f),
                cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                style = thin
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.22f, h * 0.38f),
                size = Size(w * 0.40f, h * 0.44f),
                cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                style = stroke
            )
        }
        "rotate" -> {
            drawArc(
                color = color,
                startAngle = 30f,
                sweepAngle = 290f,
                useCenter = false,
                topLeft = Offset(w * 0.22f, h * 0.22f),
                size = Size(w * 0.56f, h * 0.56f),
                style = stroke
            )
            drawLine(color, Offset(w * 0.72f, h * 0.24f), Offset(w * 0.78f, h * 0.36f), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.64f, h * 0.38f), Offset(w * 0.78f, h * 0.36f), stroke.width, StrokeCap.Round)
        }
    }
}

@Composable
fun ToolItem(emoji: String, name: String, active: Boolean, onClick: () -> Unit) {
    val tint = if (active) Theme.accent else Color.White
    Column(
        Modifier
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(34.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawInShotIcon(emoji, tint)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            name,
            color = if (active) Theme.accent else Color(0xFFD6D6D6),
            fontSize = 11.sp,
            fontStyle = FontStyle.Italic
        )
    }
}
                    
