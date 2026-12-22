package com.clipforge.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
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
fun OtBtn(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) Theme.accent else Theme.surface)
            .then(if (enabled) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(label, color = if (enabled) Color.White else Theme.sub, fontSize = 12.sp)
    }
}

@Composable
fun OverlayTracks(
    overlays: List<Overlay>,
    playMs: Long,
    totalMs: Long,
    selOv: String?,
    overlayDir: File?,
    onSelect: (String) -> Unit,
    onScrub: (Long) -> Unit,
    onChangeTime: (String, Long, Long) -> Unit = { _, _, _ -> },
    onReorder: (List<Overlay>) -> Unit = {},
    videoMax: Map<String, Long> = emptyMap(),
    onTrimLeft: ((String, Long, Long) -> Unit)? = null
) {
    val selIdx = overlays.indexOfFirst { it.id == selOv }
    Column(Modifier.fillMaxWidth()) {
        if (selIdx >= 0) {
            val canUp = selIdx < overlays.size - 1
            val canDown = selIdx > 0
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Theme.surface2)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OtBtn("▲ Up", canUp) {
                    val m = ArrayList<Overlay>(overlays)
                    java.util.Collections.swap(m, selIdx, selIdx + 1)
                    onReorder(m)
                }
                OtBtn("▼ Down", canDown) {
                    val m = ArrayList<Overlay>(overlays)
                    java.util.Collections.swap(m, selIdx, selIdx - 1)
                    onReorder(m)
                }
                Text(
                    "Layer " + (selIdx + 1) + " / " + overlays.size + "  (higher = on top)",
                    color = Theme.sub,
                    fontSize = 11.sp
                )
            }
        }
        OverlayTracksBody(
            overlays,
            playMs,
            totalMs,
            selOv,
            overlayDir,
            onSelect,
            onScrub,
            onChangeTime,
            videoMax,
            onTrimLeft
        )
    }
}

@Composable
fun OverlayTracksBody(
    overlays: List<Overlay>,
    playMs: Long,
    totalMs: Long,
    selOv: String?,
    overlayDir: File?,
    onSelect: (String) -> Unit,
    onScrub: (Long) -> Unit,
    onChangeTime: (String, Long, Long) -> Unit,
    videoMax: Map<String, Long>,
    onTrimLeft: ((String, Long, Long) -> Unit)?
) {
    val density = LocalDensity.current
    val pxPerMs = with(density) { TL_DP_PER_SEC.dp.toPx() } / 1000f
    var areaSize by remember { mutableStateOf(IntSize.Zero) }
    var liveStart by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var liveDur by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    val nowMs = rememberUpdatedState(playMs)
    val nowTotal = rememberUpdatedState(totalMs)
    val scrub = rememberUpdatedState(onScrub)
    val areaW = areaSize.width
    val shift = (areaW / 2f - playMs * pxPerMs).toInt()
    val rows = minOf(overlays.size, 3)
    val ordered = overlays.reversed()
    val handlePx = with(density) { 18.dp.roundToPx() }
    val totalF = totalMs.toFloat()

    fun finishDrag(id: String, left: Boolean) {
        val s = liveStart[id]
        val d = liveDur[id]
        liveStart = liveStart - id
        liveDur = liveDur - id
        val base = overlays.firstOrNull { it.id == id }
        if ((s != null || d != null) && base != null) {
            val ns = Math.round((s ?: base.startMs.toFloat()) / 100f) * 100L
            val d0 = d ?: base.durMs.toFloat()
            val nd = if (d0 > 0f) Math.round(d0 / 100f) * 100L else 0L
            if (left && onTrimLeft != null) {
                onTrimLeft(id, ns, nd)
            } else {
                onChangeTime(id, ns, nd)
            }
        }
    }

    fun cancelDrag(id: String) {
        liveStart = liveStart - id
        liveDur = liveDur - id
    }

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
                    val isSel = selOv == ov.id
                    val sNow = liveStart[ov.id] ?: ov.startMs.toFloat()
                    val dNow = liveDur[ov.id] ?: ov.durMs.toFloat()
                    val endF = if (dNow > 0f) sNow + dNow else maxOf(totalF, sNow + 500f)
                    val left = (sNow * pxPerMs).toInt() + shift
                    val right = (endF * pxPerMs).toInt() + shift
                    val visL = maxOf(left, 0)
                    val visR = minOf(right, areaW)
                    val isVid = ov.video.isNotEmpty()
                    val vidCap: Long? = if (isVid) videoMax[ov.id] else null
                    if (areaW > 0 && visR - visL >= 2) {
                        val rawDp = with(density) { (visR - visL).toDp() } - 2.dp
                        val wDp = if (rawDp < 2.dp) 2.dp else rawDp
                        val isImg = ov.image.isNotEmpty()
                        val barColor = if (isVid) {
                            Color(0xFFE67E22)
                        } else if (isImg) {
                            Color(0xFF00A38C)
                        } else {
                            Color(0xFF6C5CE7)
                        }
                        val borderMod = if (isSel) {
                            Modifier.border(2.dp, Color.White, RoundedCornerShape(6.dp))
                        } else {
                            Modifier
                        }
                        val moveMod = if (isSel) {
                            Modifier.pointerInput(ov.id, ov.startMs, ov.durMs, totalMs) {
                                detectHorizontalDragGestures(
                                    onDragEnd = { finishDrag(ov.id, false) },
                                    onDragCancel = { cancelDrag(ov.id) }
                                ) { change, dx ->
                                    change.consume()
                                    val s0 = liveStart[ov.id] ?: ov.startMs.toFloat()
                                    val d0 = liveDur[ov.id] ?: ov.durMs.toFloat()
                                    val span = if (d0 > 0f) d0 else 300f
                                    val maxS = maxOf(0f, totalF - span)
                                    val ns = (s0 + dx / pxPerMs).coerceIn(0f, maxS)
                                    liveStart = liveStart + (ov.id to ns)
                                    liveDur = liveDur + (ov.id to d0)
                                }
                            }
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
                                .then(moveMod)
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
                                if (isVid) " Video" else if (isImg) " Photo" else ov.text,
                                color = Color.White,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                    if (isSel && areaW > 0) {
                        if (left + handlePx > 0 && left < areaW) {
                            Box(
                                Modifier
                                    .offset { IntOffset(left, 2) }
                                    .width(18.dp)
                                    .height((OT_ROW_H - 4).dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White)
                                    .pointerInput(ov.id, ov.startMs, ov.durMs, ov.vOff, totalMs) {
                                        detectHorizontalDragGestures(
                                            onDragEnd = { finishDrag(ov.id, true) },
                                            onDragCancel = { cancelDrag(ov.id) }
                                        ) { change, dx ->
                                            change.consume()
                                            val s0 = liveStart[ov.id] ?: ov.startMs.toFloat()
                                            val d0 = liveDur[ov.id] ?: ov.durMs.toFloat()
                                            val minNs = if (ov.video.isNotEmpty()) {
                                                maxOf(0f, ov.startMs.toFloat() - ov.vOff.toFloat())
                                            } else {
                                                0f
                                            }
                                            if (d0 > 0f) {
                                                val e0 = s0 + d0
                                                val ns = (s0 + dx / pxPerMs)
                                                    .coerceIn(minNs, maxOf(minNs, e0 - 300f))
                                                liveStart = liveStart + (ov.id to ns)
                                                liveDur = liveDur + (ov.id to (e0 - ns))
                                            } else {
                                                val ns = (s0 + dx / pxPerMs)
                                                    .coerceIn(minNs, maxOf(minNs, totalF - 300f))
                                                liveStart = liveStart + (ov.id to ns)
                                                liveDur = liveDur + (ov.id to 0f)
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("‹", color = Color.Black, fontSize = 16.sp)
                            }
                        }
                        if (right > 0 && right - handlePx < areaW) {
                            Box(
                                Modifier
                                    .offset { IntOffset(right - handlePx, 2) }
                                    .width(18.dp)
                                    .height((OT_ROW_H - 4).dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White)
                                    .pointerInput(ov.id, ov.startMs, ov.durMs, ov.vOff, totalMs, vidCap) {
                                        detectHorizontalDragGestures(
                                            onDragEnd = { finishDrag(ov.id, false) },
                                            onDragCancel = { cancelDrag(ov.id) }
                                        ) { change, dx ->
                                            change.consume()
                                            val s0 = liveStart[ov.id] ?: ov.startMs.toFloat()
                                            val d0 = liveDur[ov.id] ?: ov.durMs.toFloat()
                                            val e0 = if (d0 > 0f) s0 + d0 else maxOf(totalF, s0 + 500f)
                                            val hiEnd = maxOf(totalF, s0 + 300f)
                                            val capped = if (vidCap != null) {
                                                minOf(hiEnd, s0 + maxOf(300f, (vidCap - ov.vOff).toFloat()))
                                            } else {
                                                hiEnd
                                            }
                                            val ne = (e0 + dx / pxPerMs).coerceIn(s0 + 300f, capped)
                                            liveStart = liveStart + (ov.id to s0)
                                            liveDur = liveDur + (ov.id to (ne - s0))
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("›", color = Color.Black, fontSize = 16.sp)
                            }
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
