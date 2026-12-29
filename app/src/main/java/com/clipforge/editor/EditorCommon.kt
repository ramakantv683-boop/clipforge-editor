package com.clipforge.editor

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

val toolList = listOf(
    "canvas" to "Canvas",
    "audio" to "Audio",
    "sticker" to "Sticker",
    "text" to "Text",
    "effect" to "Effect",
    "filter" to "Filter",
    "pip" to "PIP",
    "precut" to "Precut",
    "crop" to "Crop",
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
    "add_element" to "Add Element",
    "animation2" to "Animation2"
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
