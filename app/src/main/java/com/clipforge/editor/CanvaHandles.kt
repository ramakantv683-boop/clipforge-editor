package com.clipforge.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val edgeColor = Color(0xFF9AA0AB)

// kone ka chhota gol dot (chhoone ki jagah badi)
@Composable
fun CanvaCornerDot(modifier: Modifier) {
    Box(modifier.size(28.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, edgeColor, CircleShape)
        )
    }
}

// kinare ki chhoti patti
@Composable
fun CanvaSidePill(modifier: Modifier, upright: Boolean) {
    Box(modifier.size(28.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(if (upright) 5.dp else 16.dp, if (upright) 16.dp else 5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White)
                .border(1.dp, edgeColor, RoundedCornerShape(3.dp))
        )
    }
}

@Composable
private fun ToolButton(kind: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(38.dp, 34.dp)
            .clip(CircleShape)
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
            when (kind) {
                "edit" -> {
                    val p = Path()
                    p.moveTo(4f * u, 20f * u)
                    p.lineTo(5f * u, 16f * u)
                    p.lineTo(16.5f * u, 4.5f * u)
                    p.lineTo(19.5f * u, 7.5f * u)
                    p.lineTo(8f * u, 19f * u)
                    p.close()
                    drawPath(p, color, style = thin)
                }
                "flip" -> {
                    line(4f, 8f, 19f, 8f)
                    line(19f, 8f, 15f, 4f)
                    line(20f, 16f, 5f, 16f)
                    line(5f, 16f, 9f, 20f)
                }
                "copy" -> {
                    drawRoundRect(color, Offset(8f * u, 8f * u), Size(13f * u, 13f * u), CornerRadius(3f * u), style = thin)
                    line(4f, 15f, 4f, 6f)
                    line(6f, 4f, 15f, 4f)
                    line(14.5f, 11.5f, 14.5f, 17.5f)
                    line(11.5f, 14.5f, 17.5f, 14.5f)
                }
                "delete" -> {
                    line(4f, 6f, 20f, 6f)
                    line(9f, 3f, 15f, 3f)
                    line(6f, 6f, 7f, 21f)
                    line(7f, 21f, 17f, 21f)
                    line(17f, 21f, 18f, 6f)
                    line(10f, 10f, 10f, 17f)
                    line(14f, 10f, 14f, 17f)
                }
                else -> {
                    drawCircle(color, 2f * u, Offset(5f * u, 12f * u))
                    drawCircle(color, 2f * u, Offset(12f * u, 12f * u))
                    drawCircle(color, 2f * u, Offset(19f * u, 12f * u))
                }
            }
        }
    }
}

// element ke neeche wali chhoti safed patti
@Composable
fun CanvaLayerTools(layerId: String, isImage: Boolean, onAction: (String) -> Unit) {
    var more by remember(layerId) { mutableStateOf(false) }
    Row(
        Modifier
            .shadow(5.dp, CircleShape)
            .clip(CircleShape)
            .background(Color.White)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (more) {
            val list = ArrayList<Pair<String, String>>()
            if (isImage) list.add("replace" to "Replace")
            list.add("front" to "Aage")
            list.add("back" to "Peeche")
            list.add("full" to "Poori")
            for (item in list) {
                Text(
                    item.second,
                    color = CanvaUi.ink,
                    fontSize = 12.sp,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            more = false
                            onAction(item.first)
                        }
                        .padding(horizontal = 8.dp, vertical = 9.dp)
                )
            }
        } else {
            ToolButton("edit") { onAction("edit") }
            ToolButton("flip") { onAction("flip") }
            ToolButton("copy") { onAction("copy") }
            ToolButton("delete") { onAction("delete") }
            ToolButton("more") { more = true }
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
