package com.clipforge.editor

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
    onRedo: () -> Unit = {}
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
            Text("⤢", color = Color.White, fontSize = 15.sp)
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
                    onTool(action)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}
