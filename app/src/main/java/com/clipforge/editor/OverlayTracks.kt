package com.clipforge.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.roundToInt

private fun Modifier.otAtX(x: Float): Modifier =
    this.offset { IntOffset(x.roundToInt(), 0) }

@Composable
private fun OtHandle(x: Float, label: String, drag: Modifier) {
    Box(
        Modifier
            .otAtX(x)
            .width(22.dp)
            .height(36.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(Color.White)
            .then(drag),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.Black, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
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
    if (overlays.isEmpty()) return
    val density = LocalDensity.current
    val pxPerMs = with(density) { 56.dp.toPx() } / 1000f
    val handlePx = with(density) { 22.dp.toPx() }
    val total = maxOf(1000L, totalMs)
    val latestPlay by rememberUpdatedState(playMs)
    val latestTotal by rememberUpdatedState(total)
    val latestScrub by rememberUpdatedState(onScrub)
    val latestChange by rememberUpdatedState(onChangeTime)
    val latestTrim by rememberUpdatedState(onTrimLeft)
    val latestMax by rememberUpdatedState(videoMax)
    // id, mode (0 move, 1 left, 2 right), change in ms
    var drag by remember { mutableStateOf<Triple<String, Int, Long>?>(null) }

    fun times(o: Overlay, d: Triple<String, Int, Long>?): Pair<Long, Long> {
        val start = o.startMs
        val dur = if (o.durMs > 0) o.durMs else maxOf(500L, latestTotal - start)
        if (d == null || d.first != o.id) return start to dur
        return when (d.second) {
            0 -> (start + d.third).coerceIn(0L, maxOf(0L, latestTotal - 500L)) to dur
            1 -> {
                val end = start + dur
                val s = (start + d.third).coerceIn(0L, maxOf(0L, end - 500L))
                s to (end - s)
            }
            else -> {
                val most = latestMax[o.id] ?: (latestTotal - start)
                start to (dur + d.third).coerceIn(500L, maxOf(500L, most))
            }
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF0E0E11))
            .clipToBounds()
            .pointerInput(Unit) {
                var t = 0f
                detectHorizontalDragGestures(
                    onDragStart = { t = latestPlay.toFloat() },
                    onHorizontalDrag = { change, dx ->
                        change.consume()
                        t = (t - dx / pxPerMs).coerceIn(0f, latestTotal.toFloat())
                        latestScrub(t.toLong())
                    }
                )
            }
    ) {
        val widthPx = constraints.maxWidth.toFloat()
        val center = widthPx / 2f

        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 132.dp)
                .verticalScroll(rememberScrollState())
        ) {
            overlays.asReversed().forEach { ov ->
                key(ov.id) {
                    val latestOv by rememberUpdatedState(ov)
                    fun dragger(mode: Int): Modifier = Modifier.pointerInput(ov.id, mode) {
                        var moved = 0f
                        detectHorizontalDragGestures(
                            onDragStart = {
                                moved = 0f
                                onSelect(latestOv.id)
                            },
                            onDragCancel = { drag = null },
                            onDragEnd = {
                                val d = drag
                                if (d != null) {
                                    val (s, len) = times(latestOv, d)
                                    val trim = latestTrim
                                    if (mode == 1 && trim != null) trim(latestOv.id, s, len)
                                    else latestChange(latestOv.id, s, len)
                                }
                                drag = null
                            },
                            onHorizontalDrag = { change, dx ->
                                change.consume()
                                moved += dx
                                drag = Triple(latestOv.id, mode, (moved / pxPerMs).toLong())
                            }
                        )
                    }

                    val (start, dur) = times(ov, drag)
                    val x0 = center + (start - playMs) * pxPerMs
                    val x1 = x0 + dur * pxPerMs
                    val left = maxOf(0f, x0)
                    val right = minOf(widthPx, x1)
                    val isSel = ov.id == selOv
                    val color = when {
                        ov.video.isNotEmpty() -> Color(0xFFE08A3C)
                        ov.image.isNotEmpty() -> Color(0xFF7C4DFF)
                        else -> Color(0xFF82B578)
                    }

                    Box(Modifier.fillMaxWidth().height(44.dp)) {
                        if (right > left) {
                            Box(
                                Modifier
                                    .otAtX(left)
                                    .width(with(density) { (right - left).toDp() })
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(color)
                                    .border(
                                        if (isSel) 3.dp else 0.dp,
                                        if (isSel) Color.White else color,
                                        RoundedCornerShape(7.dp)
                                    )
                                    .clickable { onSelect(ov.id) }
                                    .then(dragger(0))
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = when {
                                        ov.video.isNotEmpty() -> "Video"
                                        ov.image.isNotEmpty() -> "Photo"
                                        else -> ov.text
                                    },
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (isSel) {
                            OtHandle(x0 - handlePx, "‹", dragger(1))
                            OtHandle(x1, "›", dragger(2))
                            Canvas(Modifier.otAtX(x0).padding(top = 36.dp).size(2.dp, 8.dp)) {
                                drawLine(
                                    Color.White,
                                    Offset(0f, 0f),
                                    Offset(0f, size.height),
                                    strokeWidth = size.width,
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
