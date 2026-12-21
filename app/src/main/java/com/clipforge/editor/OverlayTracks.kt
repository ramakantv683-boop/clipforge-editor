package com.clipforge.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

const val OT_ROW_H = 30

@Composable
fun OverlayTracks(
    overlays: List<Overlay>,
    playMs: Long,
    totalMs: Long,
    selOv: String?,
    overlayDir: File?,
    onSelect: (String) -> Unit,
    onScrub: (Long) -> Unit
) {
    val density = LocalDensity.current
    val pxPerMs = with(density) { TL_DP_PER_SEC.dp.toPx() } / 1000f
    var areaSize by remember { mutableStateOf(IntSize.Zero) }
    val nowMs = rememberUpdatedState(playMs)
    val nowTotal = rememberUpdatedState(totalMs)
    val scrub = rememberUpdatedState(onScrub)
    val areaW = areaSize.width
    val shift = (areaW / 2f - playMs * pxPerMs).toInt()
    val rows = minOf(overlays.size, 3)
    val ordered = overlays.reversed()

    Box(
        Modifier
            .fillMaxWidth()
            .height((rows * OT_ROW_H + 6).dp)
            .clipToBounds()
            .background(Theme.surface)
            .onSizeChanged { areaSize = it }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dx ->
                    change.consume()
                    val t = (nowMs.value - dx / pxPerMs).toLong().coerceIn(0L, nowTotal.value)
                    scrub.value(t)
                }
            }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 3.dp)
        ) {
            for (ov in ordered) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(OT_ROW_H.dp)
                ) {
                    val startMs = ov.startMs
                    val endMs = if (ov.durMs > 0L) {
                        startMs + ov.durMs
                    } else {
                        maxOf(totalMs, startMs + 500L)
                    }
                    val left = (startMs * pxPerMs).toInt() + shift
                    val right = (endMs * pxPerMs).toInt() + shift
                    val visL = maxOf(left, 0)
                    val visR = minOf(right, areaW)
                    if (areaW > 0 && visR - visL >= 2) {
                        val rawDp = with(density) { (visR - visL).toDp() } - 2.dp
                        val wDp = if (rawDp < 2.dp) 2.dp else rawDp
                        val isImg = ov.image.isNotEmpty()
                        val barColor = if (isImg) Color(0xFF00A38C) else Color(0xFF6C5CE7)
                        val borderMod = if (selOv == ov.id) {
                            Modifier.border(2.dp, Color.White, RoundedCornerShape(6.dp))
                        } else {
                            Modifier
                        }
                        Row(
                            Modifier
                                .offset { IntOffset(visL, 2) }
                                .width(wDp)
                                .height((OT_ROW_H - 4).dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(barColor)
                                .then(borderMod)
                                .clickable { onSelect(ov.id) }
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isImg && overlayDir != null) {
                                MediaThumb(
                                    File(overlayDir, ov.image),
                                    100,
                                    Modifier
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    ContentScale.Crop
                                )
                            }
                            Text(
                                if (isImg) " Photo" else ov.text,
                                color = Color.White,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
        Box(
            Modifier
                .align(Alignment.Center)
                .width(2.dp)
                .fillMaxHeight()
                .background(Color.White)
        )
    }
}
