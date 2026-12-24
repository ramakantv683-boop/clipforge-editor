package com.clipforge.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.roundToInt

@Composable
fun TimelineBar(
    items: List<TlItem>,
    playMs: Long,
    totalMs: Long,
    sel: Int,
    mediaFolder: File?,
    hasMusic: Boolean,
    settings: Settings,
    onScrub: (Long) -> Unit,
    onSelectClip: (Int) -> Unit,
    onAdd: () -> Unit,
    onResizePhoto: (String, Long) -> Unit = { _, _ -> }
) {
    val safeTotal = maxOf(1000L, totalMs)
    var barWidthPx by remember { mutableFloatStateOf(0f) }

    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF0E0E11))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = fmtTime(playMs),
                color = Color(0xFFD4D4D8),
                fontSize = 11.sp,
                modifier = Modifier.width(96.dp)
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(2.dp)
                    .background(Color(0xFF27272A))
            )
            Text(
                text = fmtTime(totalMs),
                color = Color(0xFFA1A1AA),
                fontSize = 11.sp,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier.width(96.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .height(34.dp)
                        .width(34.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .background(Color(0xFFFF1E56))
                        .clickable { onAdd() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "+",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "🔇 Mute",
                    color = Color(0xFFE4E4E7),
                    fontSize = 10.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1A1A20))
                    .border(1.dp, Color(0xFF2E2E38), RoundedCornerShape(8.dp))
                    .onGloballyPositioned { coords ->
                        barWidthPx = coords.size.width.toFloat()
                    }
                    .pointerInput(barWidthPx, safeTotal) {
                        detectHorizontalDragGestures { change, _ ->
                            if (barWidthPx > 0f) {
                                change.consume()
                                val frac = (change.position.x / barWidthPx).coerceIn(0f, 1f)
                                onScrub((frac * safeTotal).toLong())
                            }
                        }
                    }
                    .clickable {
                        if (items.isNotEmpty()) {
                            onSelectClip(sel.coerceIn(0, items.lastIndex))
                        }
                    }
            ) {
                if (items.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "Tap + to add clip",
                            color = Color(0xFF71717A),
                            fontSize = 11.sp
                        )
                    }
                } else {
                    Row(Modifier.fillMaxSize()) {
                        items.forEachIndexed { idx, item ->
                            val isSel = idx == sel
                            val weightVal = (item.lenMs.toFloat() / safeTotal.toFloat()).coerceAtLeast(0.15f)
                            Box(
                                Modifier
                                    .weight(weightVal)
                                    .height(48.dp)
                                    .padding(1.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSel) Color(0xFF2E2A3B) else Color(0xFF22222A))
                                    .border(
                                        width = if (isSel) 1.5.dp else 0.5.dp,
                                        color = if (isSel) Color.White else Color(0xFF3F3F46),
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .clickable { onSelectClip(idx) }
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                val title = mediaFolder?.let { File(it, item.clip.file).name } ?: "Clip ${idx + 1}"
                                Text(
                                    text = title,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                val needleFrac = (playMs.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
                if (barWidthPx > 0f) {
                    Box(
                        Modifier
                            .offset { IntOffset((needleFrac * barWidthPx).roundToInt(), 0) }
                            .width(2.dp)
                            .height(48.dp)
                            .background(Color.White)
                    )
                }
            }
        }
    }
}
