package com.clipforge.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun Modifier.atX(x: Float): Modifier =
    this.offset { IntOffset(x.roundToInt(), 0) }

private fun tlThumbBitmap(file: File, isVideo: Boolean, atMs: Long): Bitmap? {
    return try {
        if (isVideo) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(file.absolutePath)
                val b = r.getFrameAtTime(
                    atMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
                if (b == null) null
                else Bitmap.createScaledBitmap(
                    b, 160, maxOf(1, 160 * b.height / b.width), true
                )
            } finally {
                r.release()
            }
        } else {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            BitmapFactory.decodeFile(file.absolutePath, o)
            var s = 1
            while (o.outWidth / (s * 2) >= 160) s *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = s
            BitmapFactory.decodeFile(file.absolutePath, o2)
        }
    } catch (e: Exception) {
        null
    }
}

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
    onResizePhoto: (String, Long) -> Unit = { _, _ -> },
    onToggleMute: () -> Unit = {}
) {
    val density = LocalDensity.current
    val secPx = with(density) { 56.dp.toPx() }
    val pxPerMs = secPx / 1000f
    val latestPlay by rememberUpdatedState(playMs)
    val latestTotal by rememberUpdatedState(totalMs)
    val latestScrub by rememberUpdatedState(onScrub)
    val latestResize by rememberUpdatedState(onResizePhoto)
    val thumbs = remember { mutableStateMapOf<String, ImageBitmap>() }
    var resize by remember { mutableStateOf<Pair<Int, Long>?>(null) }

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(112.dp)
            .background(Color(0xFF0E0E11))
            .clipToBounds()
            .pointerInput(pxPerMs) {
                var t = 0f
                detectHorizontalDragGestures(
                    onDragStart = { t = latestPlay.toFloat() },
                    onHorizontalDrag = { change, dx ->
                        change.consume()
                        t = (t - dx / pxPerMs)
                            .coerceIn(0f, latestTotal.toFloat())
                        latestScrub(t.toLong())
                    }
                )
            }
    ) {
        val widthPx = constraints.maxWidth.toFloat()
        val center = widthPx / 2f
        fun xOf(ms: Long): Float = center + (ms - playMs) * pxPerMs

        var startMs = 0L
        items.forEachIndexed { idx, item ->
            val r = resize
            val extra = if (r != null && r.first == idx) r.second else 0L
            val len = maxOf(500L, item.lenMs + extra)
            val x0 = xOf(startMs)
            val x1 = xOf(startMs + len)
            startMs += len
            val left = maxOf(0f, x0)
            val right = minOf(widthPx, x1)

            if (right > left) {
                val isSel = idx == sel
                Box(
                    Modifier
                        .padding(top = 6.dp)
                        .atX(left)
                        .width(with(density) { (right - left).toDp() })
                        .height(56.dp)
                        .clipToBounds()
                        .background(Color(0xFF22222A))
                        .border(
                            if (isSel) 2.dp else 0.5.dp,
                            if (isSel) Color.White else Color(0xFF3F3F46)
                        )
                        .clickable { onSelectClip(idx) }
                ) {
                    val first = ((left - x0) / secPx).toInt()
                    val last = ((right - x0) / secPx).toInt()
                    for (k in first..last) {
                        val atMs = item.clip.startMs + k * 1000L
                        val key = if (item.isVideo) "${item.clip.file}@$atMs"
                        else item.clip.file
                        LaunchedEffect(key) {
                            if (mediaFolder != null && !thumbs.containsKey(key)) {
                                val b = withContext(Dispatchers.IO) {
                                    tlThumbBitmap(
                                        File(mediaFolder, item.clip.file),
                                        item.isVideo,
                                        atMs
                                    )
                                }
                                if (b != null) thumbs[key] = b.asImageBitmap()
                            }
                        }
                        val img = thumbs[key]
                        if (img != null) {
                            Image(
                                bitmap = img,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .atX(x0 + k * secPx - left)
                                    .size(56.dp)
                            )
                        }
                    }
                }
            }

            if (idx == sel && !item.isVideo && x1 >= 0f && x1 <= widthPx) {
                val latestItem by rememberUpdatedState(item)
                Box(
                    Modifier
                        .padding(top = 6.dp)
                        .atX(x1 - with(density) { 11.dp.toPx() })
                        .width(22.dp)
                        .height(56.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White)
                        .pointerInput(idx) {
                            var moved = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { moved = 0f },
                                onDragCancel = { resize = null },
                                onDragEnd = {
                                    val d = resize
                                    if (d != null) {
                                        latestResize(
                                            latestItem.clip.id.toString(),
                                            maxOf(500L, latestItem.lenMs + d.second)
                                        )
                                    }
                                    resize = null
                                },
                                onHorizontalDrag = { change, dx ->
                                    change.consume()
                                    moved += dx
                                    resize = idx to (moved / pxPerMs).toLong()
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("›", color = Color.Black, fontSize = 18.sp)
                }
            }
        }

        if (hasMusic && totalMs > 0) {
            val a = maxOf(0f, xOf(0L))
            val b = minOf(widthPx, xOf(totalMs))
            if (b > a) {
                Box(
                    Modifier
                        .padding(top = 68.dp)
                        .atX(a)
                        .width(with(density) { (b - a).toDp() })
                        .height(3.dp)
                        .background(Color(0xFF22B8E6))
                )
            }
        }

        val half = (center / pxPerMs).toLong()
        val firstSec = maxOf(0L, (playMs - half) / 1000L)
        val lastSec = minOf(totalMs / 1000L, (playMs + half) / 1000L + 1L)
        for (s in firstSec..lastSec) {
            Text(
                text = if (s % 2L == 0L) fmtTime(s * 1000L) else "•",
                color = Color(0xFF8A8A93),
                fontSize = 10.sp,
                modifier = Modifier
                    .padding(top = 76.dp)
                    .atX(
                        xOf(s * 1000L) - with(density) {
                            if (s % 2L == 0L) 14.dp.toPx() else 2.dp.toPx()
                        }
                    )
            )
        }

        Box(
            Modifier
                .atX(center - with(density) { 1.5.dp.toPx() })
                .width(3.dp)
                .height(76.dp)
                .background(Color.White)
        )

        Text(
            text = fmtTime(playMs),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 2.dp)
        )
        Text(
            text = fmtTime(totalMs),
            color = Color(0xFFA1A1AA),
            fontSize = 12.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 2.dp)
        )

        Box(
            Modifier
                .padding(start = 12.dp, top = 13.dp)
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFFF1E56))
                .clickable { onAdd() },
            contentAlignment = Alignment.Center
        ) {
            Text("+", color = Color.White, fontSize = 24.sp)
        }

        Column(
            Modifier
                .padding(start = 62.dp, top = 10.dp)
                .size(52.dp, 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xE60E0E11))
                .clickable { onToggleMute() },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(if (settings.muteOriginal) "🔇" else "🔊", fontSize = 18.sp)
            Text(
                if (settings.muteOriginal) "Unmute" else "Mute",
                color = Color(0xFFE4E4E7),
                fontSize = 9.sp
            )
        }
    }
}
