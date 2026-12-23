package com.clipforge.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

const val TL_DP_PER_SEC = 44
const val TL_ROW_H = 56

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
    val density = LocalDensity.current
    val pxPerMs = with(density) { TL_DP_PER_SEC.dp.toPx() } / 1000f
    var areaSize by remember { mutableStateOf(IntSize.Zero) }
    var liveLen by remember { mutableStateOf(emptyMap<String, Float>()) }
    val nowMs = rememberUpdatedState(playMs)
    val nowTotal = rememberUpdatedState(totalMs)
    val scrub = rememberUpdatedState(onScrub)
    val resizeCb = rememberUpdatedState(onResizePhoto)
    val areaW = areaSize.width
    val leftPadPx = with(density) { 112.dp.roundToPx() }
    val halfPx = leftPadPx + maxOf(0, areaW - leftPadPx) / 2f
    val shift = (halfPx - playMs * pxPerMs).toInt()
    val rowTop = with(density) { 22.dp.roundToPx() }
    val tilePx = with(density) { TL_ROW_H.dp.roundToPx() }
    val handlePx = with(density) { 24.dp.roundToPx() }

    val views = ArrayList<TlItem>()
    var runAt = 0L
    for (x in items) {
        val l = liveLen[x.clip.id]?.toLong() ?: x.lenMs
        views.add(TlItem(x.clip, x.index, x.isVideo, x.fullMs, l, runAt))
        runAt += l
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.bg)
            .padding(vertical = 6.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clipToBounds()
                .background(Theme.bg)
                .onSizeChanged { areaSize = it }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dx ->
                        change.consume()
                        val t = (nowMs.value - dx / pxPerMs).toLong().coerceIn(0L, nowTotal.value)
                        scrub.value(t)
                    }
                }
        ) {
            val halfMs = if (pxPerMs > 0f) (halfPx / pxPerMs).toLong() else 0L
            val fromSec = maxOf(0L, (playMs - halfMs) / 1000L - 1L).toInt()
            val toSec = minOf(runAt / 1000L, (playMs + halfMs) / 1000L + 1L).toInt()
            for (s in fromSec..toSec) {
                val x = (s * 1000 * pxPerMs).toInt() + shift
                if (x < leftPadPx) continue
                Box(
                    Modifier
                        .offset { IntOffset(x, 0) }
                        .width(1.dp)
                        .height(5.dp)
                        .background(Theme.sub)
                )
                if (s % 2 == 0) {
                    Text(
                        String.format("%02d:%02d", s / 60, s % 60),
                        color = Theme.sub,
                        fontSize = 10.sp,
                        modifier = Modifier.offset { IntOffset(x + 3, 4) }
                    )
                }
            }
            for (item in views) {
                val left = (item.startAtMs * pxPerMs).toInt() + shift
                val wPx = (item.lenMs * pxPerMs).toInt()
                val right = left + wPx
                val visL = maxOf(left, leftPadPx)
                val visR = minOf(right, areaW)
                if (areaW <= leftPadPx || visR - visL < 2) continue
                val rawDp = with(density) { (visR - visL).toDp() } - 2.dp
                val sliceDp = if (rawDp < 2.dp) 2.dp else rawDp
                val borderMod = if (item.index == sel) {
                    Modifier.border(2.dp, Color.White, RoundedCornerShape(6.dp))
                } else {
                    Modifier
                }
                Box(
                    Modifier
                        .offset { IntOffset(visL, rowTop) }
                        .width(sliceDp)
                        .height(TL_ROW_H.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Theme.surface)
                        .then(borderMod)
                        .clickable { onSelectClip(item.index) }
                ) {
                    if (mediaFolder != null) {
                        val firstTile = (visL - left) / tilePx
                        val lastTile = (visR - left - 1) / tilePx
                        for (k in firstTile..lastTile) {
                            val tileX = left + k * tilePx - visL
                            Box(
                                Modifier
                                    .offset { IntOffset(tileX, 0) }
                                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                                    .size(TL_ROW_H.dp)
                            ) {
                                MediaThumb(
                                    File(mediaFolder, item.clip.file),
                                    200,
                                    Modifier.fillMaxSize(),
                                    ContentScale.Crop
                                )
                            }
                        }
                    }
                }
            }
            for (item in views) {
                if (item.index != sel || item.isVideo || areaW <= leftPadPx) continue
                val orig = items.getOrNull(item.index) ?: continue
                val cid = item.clip.id
                val hx = (item.startAtMs * pxPerMs).toInt() + shift +
                    (item.lenMs * pxPerMs).toInt() - handlePx
                if (hx < leftPadPx - handlePx || hx > areaW) continue
                Box(
                    Modifier
                        .offset { IntOffset(hx, rowTop) }
                        .width(24.dp)
                        .height(TL_ROW_H.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White)
                        .pointerInput(cid, orig.lenMs) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    val v = liveLen[cid]
                                    liveLen = liveLen - cid
                                    if (v != null) {
                                        val ms = Math.round(v / 100f) * 100L
                                        resizeCb.value(cid, ms)
                                    }
                                },
                                onDragCancel = {
                                    liveLen = liveLen - cid
                                }
                            ) { change, dx ->
                                change.consume()
                                val base = liveLen[cid] ?: orig.lenMs.toFloat()
                                val nv = (base + dx / pxPerMs).coerceIn(1000f, 60000f)
                                liveLen = liveLen + (cid to nv)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("‹ ›", color = Color.Black, fontSize = 13.sp)
                }
            }
            Box(
                Modifier
                    .offset { IntOffset(halfPx.toInt(), 0) }
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(Color.White)
            )
            Row(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF2D55))
                        .clickable { onAdd() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(8.dp))
                Column(
                    Modifier
                        .clickable { }
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawSpeakerIcon(Color(0xFFD6D6D6), muted = settings.muteOriginal)
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Mute Clip",
                        color = Color(0xFFD6D6D6),
                        fontSize = 10.sp,
                        fontStyle = FontStyle.Italic
                    )
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(fmtTime(playMs), color = Theme.sub, fontSize = 11.sp)
            Text(fmtTime(totalMs), color = Theme.sub, fontSize = 11.sp)
        }

        if (hasMusic) {
            Spacer(Modifier.height(4.dp))
            Text(
                "🎵 " + settings.musicName +
                    (if (settings.muteOriginal) "   (video sound off)" else ""),
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(Theme.surface2)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
    }
}
