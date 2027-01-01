package com.clipforge.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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

// ghumane / khiskane wale gol button (drag modifier bahar se aata hai)
@Composable
fun CanvaDragButton(symbol: String, drag: Modifier) {
    Box(
        Modifier
            .size(34.dp)
            .shadow(3.dp, CircleShape)
            .clip(CircleShape)
            .background(Color.White)
            .then(drag),
        contentAlignment = Alignment.Center
    ) {
        Text(symbol, color = CanvaUi.ink, fontSize = 18.sp)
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
                value = percent.coerceIn(5f, most),
                enabled = !layer.locked,
                onValueChange = { v ->
                    TextDrag.start()
                    onChange { resized(it, v / 100f * base) }
                },
                onValueChangeFinished = { TextDrag.end() },
                valueRange = 5f..most,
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
