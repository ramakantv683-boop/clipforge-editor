package com.clipforge.editor

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
            Spacer(Modifier.weight(1f))
            IconBtn("↶") { onUndo() }
            IconBtn("↷") { onRedo() }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Theme.gradient)
                    .clickable { onExport() }
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Text("Export", color = Color.White, fontWeight = FontWeight.Bold)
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
    onPlayPause: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(fmtTime(pos), color = Theme.sub, fontSize = 12.sp)
        Slider(
            value = if (dur > 0) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f,
            onValueChange = { f -> onSeek(f) },
            colors = SliderDefaults.colors(
                thumbColor = Theme.accent,
                activeTrackColor = Theme.accent
            ),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
        )
        Text(fmtTime(dur), color = Theme.sub, fontSize = 12.sp)
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Theme.gradient)
                .clickable { onPlayPause() },
            contentAlignment = Alignment.Center
        ) {
            Text(if (isPlaying) "⏸" else "▶", color = Color.White, fontSize = 18.sp)
        }
    }
}

@Composable
fun ToolStrip(activeTool: String?, onTool: (String) -> Unit) {
    Column {
        LazyRow(
            Modifier
                .fillMaxWidth()
                .background(Theme.bg)
                .padding(vertical = 4.dp),
            contentPadding = PaddingValues(horizontal = 8.dp)
        ) {
            items(toolList) { t ->
                ToolItem(t.first, t.second, activeTool == t.second) {
                    onTool(t.second)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
