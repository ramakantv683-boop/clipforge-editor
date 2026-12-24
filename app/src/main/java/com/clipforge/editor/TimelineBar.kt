package com.clipforge.editor

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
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
                    text = if (settings.muteClip) "🔇 Mute" else "🔊 Clip",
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

@Composable
fun OverlayTracks(
    overlays: List<Overlay>,
    playMs: Long,
    totalMs: Long,
    selOv: String?,
    overlayDir: File?,
    onSelect: (String?) -> Unit,
    onScrub: (Long) -> Unit,
    onChangeTime: (String, Long, Long) -> Unit,
    onReorder: (List<Overlay>) -> Unit = {},
    videoMax: Map<String, Long> = emptyMap(),
    onTrimLeft: ((String, Long, Long) -> Unit)? = null
) {
    val safeTotal = maxOf(1000L, totalMs)
    val density = LocalDensity.current
    val handleWidthDp = 22.dp
    val handleWidthPx = with(density) { handleWidthDp.toPx() }
    val trackHeightDp = 36.dp

    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF0E0E11))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        overlays.forEach { ov ->
            val isSelected = ov.id == selOv
            val isText = ov.image.isEmpty()
            val barColor = if (isText) Color(0xFF47B86C) else Color(0xFF7C4DFF)

            var trackWidthPx by remember(ov.id) { mutableFloatStateOf(0f) }
            var leftDragPx by remember(ov.id, ov.startMs, ov.durMs) { mutableFloatStateOf(0f) }
            var rightDragPx by remember(ov.id, ov.startMs, ov.durMs) { mutableFloatStateOf(0f) }

            val startFraction = (ov.startMs.toFloat() / safeTotal.toFloat()).coerceIn(0f, 0.92f)
            val durMsSafe = maxOf(500L, ov.durMs)
            val durFraction = (durMsSafe.toFloat() / safeTotal.toFloat()).coerceIn(0.18f, 1f - startFraction)

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .pointerInput(trackWidthPx, safeTotal) {
                        detectHorizontalDragGestures { change, _ ->
                            if (trackWidthPx > 0f) {
                                change.consume()
                                val frac = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                                onScrub((frac * safeTotal).toLong())
                            }
                        }
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.width(96.dp))

                Box(
                    Modifier
                        .weight(1f)
                        .height(trackHeightDp + 10.dp)
                        .onGloballyPositioned { coords ->
                            trackWidthPx = coords.size.width.toFloat()
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { _, _ -> }
                        }
                ) {
                    Box(Modifier.fillMaxSize()) {
                        Row(
                            Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxWidth(durFraction)
                                .offset {
                                    val xOffset = if (trackWidthPx > 0f) {
                                        (startFraction * trackWidthPx + leftDragPx)
                                            .coerceIn(0f, maxOf(0f, trackWidthPx - handleWidthPx * 2.5f))
                                    } else {
                                        0f
                                    }
                                    IntOffset(xOffset.roundToInt(), 0)
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isSelected) {
                                Box(
                                    Modifier
                                        .width(handleWidthDp)
                                        .height(trackHeightDp)
                                        .clip(RoundedCornerShape(topStart = 7.dp, bottomStart = 7.dp))
                                        .background(Color.White)
                                        .pointerInput(ov.id, ov.startMs, ov.durMs, safeTotal, trackWidthPx) {
                                            detectHorizontalDragGestures(
                                                onDragEnd = {
                                                    if (trackWidthPx > 0f) {
                                                        val deltaMs = ((leftDragPx / trackWidthPx) * safeTotal).toLong()
                                                        val maxStart = ov.startMs + ov.durMs - 500L
                                                        val newStart = (ov.startMs + deltaMs).coerceIn(0L, maxStart)
                                                        val newDur = maxOf(500L, (ov.startMs + ov.durMs) - newStart)
                                                        if (onTrimLeft != null) {
                                                            onTrimLeft(ov.id, newStart, newDur)
                                                        } else {
                                                            onChangeTime(ov.id, newStart, newDur)
                                                        }
                                                    }
                                                    leftDragPx = 0f
                                                },
                                                onDragCancel = { leftDragPx = 0f },
                                                onHorizontalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    leftDragPx += dragAmount
                                                }
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "‹",
                                        color = Color(0xFF141414),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }

                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(trackHeightDp)
                                    .clip(
                                        if (isSelected) {
                                            RoundedCornerShape(0.dp)
                                        } else {
                                            RoundedCornerShape(7.dp)
                                        }
                                    )
                                    .background(barColor)
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(
                                                width = 2.dp,
                                                color = Color.White,
                                                shape = RoundedCornerShape(0.dp)
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable { onSelect(ov.id) }
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                val label = if (ov.text.isNotEmpty()) {
                                    ov.text
                                } else if (ov.image.isNotEmpty()) {
                                    overlayDir?.let { File(it, ov.image).name } ?: "Overlay"
                                } else {
                                    "Text"
                                }
                                Text(
                                    text = label,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (isSelected) {
                                Box(
                                    Modifier
                                        .width(handleWidthDp)
                                        .height(trackHeightDp)
                                        .clip(RoundedCornerShape(topEnd = 7.dp, bottomEnd = 7.dp))
                                        .background(Color.White)
                                        .pointerInput(ov.id, ov.startMs, ov.durMs, safeTotal, trackWidthPx) {
                                            detectHorizontalDragGestures(
                                                onDragEnd = {
                                                    if (trackWidthPx > 0f) {
                                                        val deltaMs = ((rightDragPx / trackWidthPx) * safeTotal).toLong()
                                                        val maxAllowedDur = videoMax[ov.id] ?: maxOf(500L, safeTotal - ov.startMs)
                                                        val newDur = (ov.durMs + deltaMs).coerceIn(500L, maxAllowedDur)
                                                        onChangeTime(ov.id, ov.startMs, newDur)
                                                    }
                                                    rightDragPx = 0f
                                                },
                                                onDragCancel = { rightDragPx = 0f },
                                                onHorizontalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    rightDragPx += dragAmount
                                                }
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "›",
                                        color = Color(0xFF141414),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }

                        if (isSelected) {
                            Canvas(Modifier.fillMaxSize()) {
                                val xPos = (startFraction * size.width + leftDragPx + handleWidthPx)
                                    .coerceIn(0f, size.width)
                                drawLine(
                                    color = Color.White,
                                    start = Offset(xPos, trackHeightDp.toPx()),
                                    end = Offset(xPos, size.height),
                                    strokeWidth = 2f,
                                    cap = StrokeCap.Round,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
