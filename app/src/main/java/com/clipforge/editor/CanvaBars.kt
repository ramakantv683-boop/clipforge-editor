package com.clipforge.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// project ke andar wali halki (Canva jaisi) screen ke rang
object CanvaUi {
    val bg = Color(0xFFF2F3F6)
    val lane = Color(0xFFE7E8EC)
    val ink = Color(0xFF14151A)
    val sub = Color(0xFF5B6069)
    val purple = Color(0xFF8B3DFF)
    val header = Brush.horizontalGradient(
        listOf(Color(0xFF00C4CC), Color(0xFF4484D6), Color(0xFF7D2AE8))
    )
}

// upar neeli patti: wapas aur Export
@Composable
fun CanvaHeader(
    onBack: () -> Unit,
    onExport: () -> Unit,
    // null = koi layer chuni nahi, tala mat dikhao
    locked: Boolean? = null,
    onLock: () -> Unit = {}
) {
    Column(Modifier.fillMaxWidth().background(CanvaUi.header)) {
        Spacer(Modifier.height(36.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Text("←", color = Color.White, fontSize = 22.sp)
            }
            Spacer(Modifier.weight(1f))
            if (locked != null) {
                CanvaLockButton(locked, onLock)
                Spacer(Modifier.width(14.dp))
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
                    .clickable { onExport() }
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Text("Export", color = CanvaUi.ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}

// chuni hui layer ka tala: jamuni = laga hua
@Composable
private fun CanvaLockButton(locked: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (locked) CanvaUi.purple else Color.White)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(19.dp)) {
            val u = size.width / 24f
            val color = if (locked) Color.White else CanvaUi.ink
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
                drawLine(color, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), 2.4f * u, StrokeCap.Round)
            }
            // tale ka dhaancha
            line(5f, 11f, 19f, 11f)
            line(19f, 11f, 19f, 21f)
            line(19f, 21f, 5f, 21f)
            line(5f, 21f, 5f, 11f)
            line(12f, 15f, 12f, 17f)
            line(8f, 11f, 8f, 6f)
            line(8f, 6f, 11f, 3f)
            line(11f, 3f, 14f, 3f)
            if (locked) {
                line(14f, 3f, 16f, 6f)
                line(16f, 6f, 16f, 11f)
            } else {
                line(14f, 3f, 17f, 5f)
            }
        }
    }
}

// timeline ko chhota / bada karne wala teer
@Composable
fun CanvaArrow(collapsed: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(24.dp)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(38.dp, 10.dp)) {
            val tip = if (collapsed) 0f else size.height
            val ends = size.height - tip
            val thick = 2.5.dp.toPx()
            val color = Color(0xFFC3C6CF)
            drawLine(color, Offset(0f, ends), Offset(size.width / 2f, tip), thick, StrokeCap.Round)
            drawLine(color, Offset(size.width / 2f, tip), Offset(size.width, ends), thick, StrokeCap.Round)
        }
    }
}

private fun barAction(label: String): String = when (label) {
    "Audio" -> "Music"
    "Effect" -> "Effects"
    "PIP" -> "Overlay"
    "Precut" -> "Trim"
    else -> label
}

private val layerFirst = listOf(
    "Split", "Replace", "Crop", "Duplicate", "Copy", "Delete", "Volume", "Mask", "Opacity", "Rotate",
    "Animation", "Animation2"
)

private val clipFirst = listOf(
    "Split", "Delete", "Crop", "Replace", "Speed", "Volume", "Animation", "Animation2", "Canvas",
    "Duplicate", "Copy", "Rotate"
)

// neeche wali patti. kind: "layer", "clip" ya "" (kuch chuna nahi)
@Composable
fun CanvaToolBar(
    activeTool: String?,
    kind: String,
    showDone: Boolean,
    onTool: (String) -> Unit,
    onDone: () -> Unit
) {
    val first = if (kind == "layer") layerFirst else if (kind == "clip") clipFirst else emptyList()
    val list = first.mapNotNull { name -> toolList.firstOrNull { it.second == name } } +
        toolList.filter { it.second !in first }
    val state = rememberLazyListState()
    LaunchedEffect(kind) { state.scrollToItem(0) }

    Row(
        Modifier
            .fillMaxWidth()
            .background(Color.White)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LazyRow(
            state = state,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            item(key = "layers") {
                LayersItem(activeTool == "Layers") { onTool("Layers") }
            }
            if (kind != "clip") {
                item(key = "size") {
                    SizeItem(activeTool == "Size") { onTool("Size") }
                }
            }
            items(list) { t ->
                val action = barAction(t.second)
                ToolItem(t.first, t.second, activeTool == action, light = true) {
                    onTool(action)
                }
            }
        }
        if (showDone) {
            Box(
                Modifier
                    .padding(horizontal = 8.dp)
                    .size(44.dp)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable { onDone() },
                contentAlignment = Alignment.Center
            ) {
                Text("✓", color = CanvaUi.ink, fontSize = 22.sp)
            }
        }
    }
}

// "Layers" ka icon: ek ke upar ek teen patti
@Composable
private fun LayersItem(active: Boolean, onClick: () -> Unit) {
    val color = if (active) CanvaUi.purple else CanvaUi.sub
    Column(
        Modifier
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(24.dp)) {
                val u = size.width / 24f
                fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
                    drawLine(color, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), 2f * u, StrokeCap.Round)
                }
                line(12f, 3f, 21f, 8f)
                line(21f, 8f, 12f, 13f)
                line(12f, 13f, 3f, 8f)
                line(3f, 8f, 12f, 3f)
                line(3f, 13f, 12f, 18f)
                line(12f, 18f, 21f, 13f)
                line(3f, 17f, 12f, 22f)
                line(12f, 22f, 21f, 17f)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("Layers", color = color, fontSize = 11.sp, fontStyle = FontStyle.Italic)
    }
}

// "Size" ka icon: tircha do-taraf teer
@Composable
private fun SizeItem(active: Boolean, onClick: () -> Unit) {
    val color = if (active) CanvaUi.purple else CanvaUi.sub
    Column(
        Modifier
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(24.dp)) {
                val u = size.width / 24f
                fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
                    drawLine(color, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), 2f * u, StrokeCap.Round)
                }
                line(4f, 20f, 20f, 4f)
                line(12f, 4f, 20f, 4f)
                line(20f, 4f, 20f, 12f)
                line(4f, 12f, 4f, 20f)
                line(4f, 20f, 12f, 20f)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("Size", color = color, fontSize = 11.sp, fontStyle = FontStyle.Italic)
    }
}

// preview ke daayin taraf full screen wala gol button
@Composable
fun CanvaFullButton(modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .size(36.dp)
            .shadow(3.dp, CircleShape)
            .clip(CircleShape)
            .background(Color.White)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(16.dp)) {
            val s = size.width
            val arm = s * 0.33f
            val thick = 2.dp.toPx()
            for (right in listOf(false, true)) {
                for (bottom in listOf(false, true)) {
                    val x = if (right) s else 0f
                    val y = if (bottom) s else 0f
                    val dx = if (right) -arm else arm
                    val dy = if (bottom) -arm else arm
                    drawLine(CanvaUi.ink, Offset(x, y), Offset(x + dx, y), thick, StrokeCap.Round)
                    drawLine(CanvaUi.ink, Offset(x, y), Offset(x, y + dy), thick, StrokeCap.Round)
                }
            }
        }
    }
}
