package com.clipforge.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun EditorTopBar(
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onExport: () -> Unit
) {
    Column {
        Spacer(Modifier.height(40.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBtn("←") { onBack() }
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Theme.surface)
                    .clickable { onUndo() },
                contentAlignment = Alignment.Center
            ) {
                Text("?", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Theme.gradient)
                    .clickable { onExport() }
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Text("Export", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
fun PlayBar(
    pos: Long,
    dur: Long,
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,
    onPlayPause: () -> Unit,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onFull: () -> Unit = {}
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { onUndo() },
                contentAlignment = Alignment.Center
            ) {
                Text("↶", color = Color.White, fontSize = 18.sp)
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { onRedo() },
                contentAlignment = Alignment.Center
            ) {
                Text("↷", color = Theme.sub, fontSize = 18.sp)
            }
        }

        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Theme.surface)
                .clickable { onPlayPause() },
            contentAlignment = Alignment.Center
        ) {
            Text(if (isPlaying) "⏸" else "▶", color = Color.White, fontSize = 17.sp)
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                fmtTime(pos),
                color = Theme.sub,
                fontSize = 11.sp,
                modifier = Modifier.clickable { onSeek(0f) }
            )
            Spacer(Modifier.width(8.dp))
            Text("◊+", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(34.dp)
                    .clickable { onFull() },
                contentAlignment = Alignment.Center
            ) {
                CornerIcon(inward = false)
            }
        }
    }
}

private fun toolAction(label: String): String = when (label) {
    "Audio" -> "Music"
    "Effect" -> "Effects"
    "PIP" -> "Overlay"
    "Precut" -> "Trim"
    else -> label
}

@Composable
fun ToolStrip(activeTool: String?, onTool: (String) -> Unit) {
    var motionOpen by remember { mutableStateOf(false) }
    if (motionOpen) MotionScreen { motionOpen = false }
    Column {
        LazyRow(
            Modifier
                .fillMaxWidth()
                .background(Theme.bg)
                .padding(vertical = 4.dp),
            contentPadding = PaddingValues(horizontal = 8.dp)
        ) {
            items(toolList) { t ->
                val action = toolAction(t.second)
                ToolItem(t.first, t.second, activeTool == action) {
                    if (action == "Animation2") motionOpen = true else onTool(action)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

// chaukor full screen icon: chaar kone. inward = bahar nikalne wala
@Composable
private fun CornerIcon(inward: Boolean) {
    Canvas(Modifier.size(19.dp)) {
        val s = size.width
        val arm = s * 0.33f
        val thick = 2.2.dp.toPx()
        for (right in listOf(false, true)) {
            for (bottom in listOf(false, true)) {
                val dx = if (right) -1f else 1f
                val dy = if (bottom) -1f else 1f
                val ex = if (right) s else 0f
                val ey = if (bottom) s else 0f
                val x = if (inward) ex + dx * arm else ex
                val y = if (inward) ey + dy * arm else ey
                val ax = if (inward) -dx * arm else dx * arm
                val ay = if (inward) -dy * arm else dy * arm
                drawLine(Color.White, Offset(x, y), Offset(x + ax, y), thick, StrokeCap.Round)
                drawLine(Color.White, Offset(x, y), Offset(x, y + ay), thick, StrokeCap.Round)
            }
        }
    }
}

// full screen mein upar wala back
@Composable
fun FullTopBar(onExit: () -> Unit) {
    Column {
        Spacer(Modifier.height(24.dp))
        Text(
            "←",
            color = Color.White,
            fontSize = 26.sp,
            modifier = Modifier
                .clickable { onExit() }
                .padding(horizontal = 18.dp, vertical = 10.dp)
        )
    }
}

// full screen mein neeche: play, samay, seek line, bahar
@Composable
fun FullPlayBar(
    pos: Long,
    dur: Long,
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,
    onPlayPause: () -> Unit,
    onExit: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 28.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clickable { onPlayPause() },
            contentAlignment = Alignment.Center
        ) {
            Text(if (isPlaying) "⏸" else "▶", color = Color.White, fontSize = 20.sp)
        }
        Text(audioTime(pos), color = Color.White, fontSize = 12.sp)
        Slider(
            value = if (dur > 0L) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f,
            onValueChange = onSeek,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color(0xFF666666)
            ),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp)
        )
        Text(audioTime(dur), color = Color.White, fontSize = 12.sp)
        Box(
            Modifier
                .size(44.dp)
                .clickable { onExit() },
            contentAlignment = Alignment.Center
        ) {
            CornerIcon(inward = true)
        }
    }
}
