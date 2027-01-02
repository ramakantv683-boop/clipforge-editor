package com.clipforge.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import kotlin.math.abs
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun Modifier.cvAtX(x: Float): Modifier =
    this.offset { IntOffset(x.roundToInt(), 0) }

private fun cvThumb(file: File, isVideo: Boolean, atMs: Long): Bitmap? {
    return try {
        if (isVideo) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(file.absolutePath)
                val b = r.getFrameAtTime(atMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (b == null) null
                else Bitmap.createScaledBitmap(b, 160, maxOf(1, 160 * b.height / b.width), true)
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
    } catch (e: Throwable) {
        null
    }
}

// safed handle: clip aur layer dono ke liye
@Composable
private fun CvHandle(x: Float, label: String, high: Int, drag: Modifier) {
    Box(
        Modifier
            .cvAtX(x)
            .width(18.dp)
            .height(high.dp)
            .shadow(3.dp, RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White)
            .then(drag),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = CanvaUi.sub, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CvTrimHandle(
    x: Float,
    item: TlItem,
    front: Boolean,
    pxPerMs: Float,
    onMove: (Long) -> Unit,
    onDone: () -> Unit,
    onCancel: () -> Unit
) {
    val latestItem by rememberUpdatedState(item)
    val move by rememberUpdatedState(onMove)
    val done by rememberUpdatedState(onDone)
    val cancel by rememberUpdatedState(onCancel)
    CvHandle(
        x, if (front) "‹" else "›", 56,
        Modifier.pointerInput(pxPerMs) {
            var moved = 0f
            var least = 0L
            var most = 0L
            detectHorizontalDragGestures(
                onDragStart = {
                    moved = 0f
                    val t = latestItem
                    val c = t.clip
                    val speed = c.speed.coerceIn(0.25f, 4f)
                    val end = if (c.endMs > 0) c.endMs else t.fullMs
                    least = minOf(0L, 500L - t.lenMs)
                    most = if (!t.isVideo) {
                        600000L - t.lenMs
                    } else if (front) {
                        (c.startMs / speed).toLong()
                    } else {
                        ((t.fullMs - end) / speed).toLong()
                    }
                    most = maxOf(0L, most)
                },
                onDragCancel = { cancel() },
                onDragEnd = { done() },
                onHorizontalDrag = { change, dx ->
                    change.consume()
                    moved += dx
                    val grow = (if (front) -moved else moved) / pxPerMs
                    move(grow.toLong().coerceIn(least, most))
                }
            )
        }
    )
}

// tala: band ho to layer hilegi nahi
@Composable
fun CvLock(x: Float, locked: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .cvAtX(x)
            .size(26.dp)
            .shadow(2.dp, CircleShape)
            .clip(CircleShape)
            .background(if (locked) CanvaUi.purple else Color.White)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(15.dp)) {
            val u = size.width / 24f
            val color = if (locked) Color.White else CanvaUi.ink
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
                drawLine(color, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), 2.4f * u, StrokeCap.Round)
            }
            drawRoundRect(
                color,
                topLeft = Offset(5f * u, 11f * u),
                size = Size(14f * u, 11f * u),
                cornerRadius = CornerRadius(2.5f * u, 2.5f * u)
            )
            line(8f, 11f, 8f, 6f)
            line(8f, 6f, 11f, 3f)
            line(11f, 3f, 14f, 3f)
            if (locked) {
                line(14f, 3f, 16f, 6f)
                line(16f, 6f, 16f, 11f)
            } else {
                line(14f, 3f, 17f, 5f)
            }
        }
    }
}

@Composable
private fun CvRound(size: Int, text: String, textSize: Int, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size.dp)
            .shadow(3.dp, CircleShape)
            .clip(CircleShape)
            .background(Color.White)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = CanvaUi.ink, fontSize = textSize.sp)
    }
}

// Canva jaisi timeline: sabse neeche main clips, upar har layer ki apni patti
@Composable
fun CanvaTimeline(
    height: Int,
    collapsed: Boolean,
    items: List<TlItem>,
    playMs: Long,
    totalMs: Long,
    isPlaying: Boolean,
    selClip: Int,
    selOv: String?,
    mediaFolder: File?,
    overlayDir: File?,
    settings: Settings,
    videoMax: Map<String, Long>,
    onScrub: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleMute: () -> Unit,
    onAdd: () -> Unit,
    onSelectClip: (Int, Long) -> Unit,
    onToggleLock: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
    onTrim: (String, Boolean, Long) -> Unit,
    onTransition: (Int) -> Unit,
    onSelectLayer: (String) -> Unit,
    onChangeTime: (String, Long, Long) -> Unit,
    onTrimLeft: (String, Long, Long) -> Unit,
    onSelectAudio: (String?) -> Unit
) {
    val density = LocalDensity.current
    val secPx = with(density) { 56.dp.toPx() }
    val pxPerMs = secPx / 1000f
    val total = maxOf(1000L, totalMs)
    val latestPlay by rememberUpdatedState(playMs)
    val latestTotal by rememberUpdatedState(total)
    val latestScrub by rememberUpdatedState(onScrub)
    val latestTrim by rememberUpdatedState(onTrim)
    val latestSelect by rememberUpdatedState(onSelectLayer)
    val latestChange by rememberUpdatedState(onChangeTime)
    val latestTrimLeft by rememberUpdatedState(onTrimLeft)
    val latestMax by rememberUpdatedState(videoMax)
    val latestClip by rememberUpdatedState(onSelectClip)
    val latestLock by rememberUpdatedState(onToggleLock)
    val latestOrder by rememberUpdatedState(onReorder)
    val haptic = LocalHapticFeedback.current
    // layer ko upar-neeche khiskana: kaun si patti, kitni
    var laneDrag by remember { mutableStateOf<String?>(null) }
    var laneY by remember { mutableFloatStateOf(0f) }
    val thumbs = remember { mutableStateMapOf<String, ImageBitmap>() }
    // main clip: kaun si, aage wali taraf?, kitni lambi hui
    var resize by remember { mutableStateOf<Triple<Int, Boolean, Long>?>(null) }
    // layer: id, mode (0 khiskana, 1 baayan, 2 daayan), kitna badla
    var drag by remember { mutableStateOf<Triple<String, Int, Long>?>(null) }

    // split ke tukde ek hi patti mein (id mein "~" se pehle wala hissa same)
    fun rowOf(o: Overlay): String = o.id.substringBefore('~')

    fun times(o: Overlay, d: Triple<String, Int, Long>?): Pair<Long, Long> {
        val start = o.startMs
        val dur = if (o.durMs > 0) o.durMs else maxOf(500L, latestTotal - start)
        if (d == null || d.first != o.id) return start to dur
        // usi patti ke padosi tukde par na chadhe
        var prevEnd = 0L
        var nextStart = Long.MAX_VALUE
        for (x in settings.overlays) {
            if (x.id == o.id || rowOf(x) != rowOf(o)) continue
            if (x.startMs < start) prevEnd = maxOf(prevEnd, x.startMs + x.durMs)
            else nextStart = minOf(nextStart, x.startMs)
        }
        val least = minOf(200L, dur)
        return when (d.second) {
            0 -> {
                val high = minOf(latestTotal - 500L, nextStart - dur)
                (start + d.third).coerceIn(prevEnd, maxOf(prevEnd, high)) to dur
            }
            1 -> {
                val end = start + dur
                val s = (start + d.third).coerceIn(prevEnd, maxOf(prevEnd, end - least))
                s to (end - s)
            }
            else -> {
                var most = latestMax[o.id]?.let { it - o.vOff } ?: (latestTotal - start)
                if (nextStart != Long.MAX_VALUE) most = minOf(most, nextStart - start)
                start to (dur + d.third).coerceIn(least, maxOf(least, most))
            }
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(height.dp)
            .background(CanvaUi.bg)
            .clipToBounds()
            .pointerInput(pxPerMs) {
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
        fun xOf(ms: Long): Float = center + (ms - playMs) * pxPerMs
        fun wide(px: Float) = with(density) { px.toDp() }

        Column(Modifier.fillMaxSize()) {
            // samay wali line
            Box(Modifier.fillMaxWidth().height(18.dp)) {
                val half = (center / pxPerMs).toLong()
                val firstSec = maxOf(0L, (playMs - half) / 1000L - 1L)
                val lastSec = (playMs + half) / 1000L + 1L
                for (s in firstSec..lastSec) {
                    Text(
                        text = if (s % 2L == 0L) "" + s + "s" else "·",
                        color = CanvaUi.sub,
                        fontSize = 10.sp,
                        modifier = Modifier.cvAtX(xOf(s * 1000L))
                    )
                }
            }

            // upar ki layers (neeche se upar)
            Box(
                Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                contentAlignment = Alignment.BottomStart
            ) {
                if (!collapsed) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState(), reverseScrolling = true)
                    ) {
                        // khali pattiyan, taaki layers ki jagah dikhe
                        val lanes = settings.overlays.asReversed().groupBy { rowOf(it) }
                        val used = lanes.size + settings.audio.size
                        for (i in used until 3) {
                            Box(Modifier.fillMaxWidth().padding(bottom = 4.dp).height(28.dp)) {
                                val a = maxOf(0f, xOf(0L))
                                val b = minOf(widthPx, xOf(totalMs))
                                if (b > a) {
                                    Box(
                                        Modifier
                                            .cvAtX(a)
                                            .width(wide(b - a))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(CanvaUi.lane)
                                    )
                                }
                            }
                        }

                        val rows = lanes.keys.toList()
                        val laneStep = with(density) { 32.dp.toPx() }
                        val laneStart = rows.indexOf(laneDrag)
                        val laneTarget by remember(laneStart, rows.size) {
                            derivedStateOf {
                                if (laneStart < 0) -1
                                else (laneStart + (laneY / laneStep).roundToInt()).coerceIn(0, rows.size - 1)
                            }
                        }
                        // kram badalte hi khiskav wapas zero se shuru ho
                        key(rows.joinToString(",")) {
                        lanes.forEach { (row, group) ->
                          key(row) {
                          val laneAt = rows.indexOf(row)
                          val lifted = laneDrag == row
                          val shift = if (laneTarget < 0 || lifted) {
                              0f
                          } else if (laneStart < laneTarget && laneAt > laneStart && laneAt <= laneTarget) {
                              -laneStep
                          } else if (laneTarget < laneStart && laneAt >= laneTarget && laneAt < laneStart) {
                              laneStep
                          } else {
                              0f
                          }
                          val moveAnim = animateFloatAsState(
                              targetValue = shift,
                              animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                              label = "lane"
                          )
                          Box(
                              Modifier
                                  .zIndex(if (lifted) 1f else 0f)
                                  .graphicsLayer {
                                      translationY = if (laneDrag == row) laneY else moveAnim.value
                                  }
                                  .fillMaxWidth()
                                  .padding(bottom = 4.dp)
                                  .height(28.dp)
                          ) {
                          // chuna hua tukda sabse upar, taaki uske handle dikhein
                          group.sortedBy { it.id == selOv }.forEach { ov ->
                            key(ov.id) {
                                val latestOv by rememberUpdatedState(ov)
                                // mode 0 (poori layer khiskana): der tak dabakar; 1, 2: handle
                                fun dragger(mode: Int): Modifier = if (ov.locked && mode != 0) Modifier else Modifier.pointerInput(ov.id, mode) {
                                    var moved = 0f
                                    val begin: () -> Unit = {
                                        moved = 0f
                                        latestSelect(latestOv.id)
                                    }
                                    val slide: (Float) -> Unit = { dx ->
                                        moved += dx
                                        drag = Triple(latestOv.id, mode, (moved / pxPerMs).toLong())
                                    }
                                    val finish: () -> Unit = {
                                            val d = drag
                                            if (d != null) {
                                                val o = latestOv
                                                val (s, len) = times(o, d)
                                                val still = o.video.isEmpty()
                                                if (mode == 1) {
                                                    // poore aakhir tak wali layer main ke saath judi rahe
                                                    if (still && o.durMs <= 0L) latestChange(o.id, s, 0L)
                                                    else latestTrimLeft(o.id, s, len)
                                                } else if (mode == 2 && still && s + len >= latestTotal - 200L) {
                                                    latestChange(o.id, s, 0L)
                                                } else {
                                                    latestChange(o.id, s, len)
                                                }
                                            }
                                            drag = null
                                    }
                                    if (mode == 0) {
                                        // 0 tay nahi, 1 aage-peeche (samay), 2 upar-neeche (kram)
                                        var axis = 0
                                        var sumX = 0f
                                        var sumY = 0f
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                axis = 0
                                                sumX = 0f
                                                sumY = 0f
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                begin()
                                            },
                                            onDragCancel = {
                                                drag = null
                                                laneDrag = null
                                                laneY = 0f
                                            },
                                            onDragEnd = {
                                                if (axis == 1) {
                                                    finish()
                                                } else if (axis == 2) {
                                                    val from = rows.indexOf(row)
                                                    if (from >= 0) {
                                                        val to = (from + (laneY / laneStep).roundToInt())
                                                            .coerceIn(0, rows.size - 1)
                                                        if (to != from) {
                                                            val next = rows.toMutableList()
                                                            next.add(to, next.removeAt(from))
                                                            latestOrder(next)
                                                        }
                                                    }
                                                }
                                                drag = null
                                                laneDrag = null
                                                laneY = 0f
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                val at = rows.indexOf(row)
                                                val low = -at * laneStep
                                                val high = (rows.size - 1 - at) * laneStep
                                                if (axis == 0) {
                                                    sumX += amount.x
                                                    sumY += amount.y
                                                    if (maxOf(abs(sumX), abs(sumY)) > viewConfiguration.touchSlop) {
                                                        if (abs(sumY) > abs(sumX)) {
                                                            axis = 2
                                                            laneY = sumY.coerceIn(low, high)
                                                            laneDrag = row
                                                        } else if (!latestOv.locked) {
                                                            axis = 1
                                                            slide(sumX)
                                                        }
                                                    }
                                                } else if (axis == 1) {
                                                    slide(amount.x)
                                                } else {
                                                    laneY = (laneY + amount.y).coerceIn(low, high)
                                                }
                                            }
                                        )
                                    } else {
                                        detectHorizontalDragGestures(
                                            onDragStart = { begin() },
                                            onDragCancel = { drag = null },
                                            onDragEnd = { finish() },
                                            onHorizontalDrag = { change, dx ->
                                                change.consume()
                                                slide(dx)
                                            }
                                        )
                                    }
                                }

                                val isVideo = ov.video.isNotEmpty()
                                val isImage = !isVideo && ov.image.isNotEmpty()
                                val name = if (isVideo) ov.video else ov.image
                                if (overlayDir != null && (isVideo || isImage)) {
                                    LaunchedEffect(name) {
                                        if (!thumbs.containsKey("o:" + name)) {
                                            val b = withContext(Dispatchers.IO) {
                                                cvThumb(File(overlayDir, name), isVideo, 0L)
                                            }
                                            if (b != null) thumbs["o:" + name] = b.asImageBitmap()
                                        }
                                    }
                                }

                                val (start, dur) = times(ov, drag)
                                val x0 = xOf(start)
                                val x1 = x0 + dur * pxPerMs
                                val left = maxOf(0f, x0)
                                val right = minOf(widthPx, x1)
                                val isSel = ov.id == selOv
                                val color = when {
                                    isVideo -> Color(0xFFF6C39B)
                                    isImage -> Color(0xFFB9BFD8)
                                    else -> Color(0xFFBFE3C0)
                                }

                                Box(Modifier.fillMaxSize()) {
                                    if (right > left) {
                                        Box(
                                            Modifier
                                                .cvAtX(left)
                                                .width(wide(right - left))
                                                .fillMaxHeight()
                                                .padding(horizontal = 1.5.dp)
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(color)
                                                .border(
                                                    if (isSel) 2.dp else 0.dp,
                                                    if (isSel) CanvaUi.purple else color,
                                                    RoundedCornerShape(7.dp)
                                                )
                                                .clickable { latestSelect(ov.id) }
                                                .then(dragger(0)),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            val img = thumbs["o:" + name]
                                            if (img != null) {
                                                // tasveer baar-baar, Canva ki tarah
                                                val step = with(density) { 64.dp.toPx() }
                                                val from = ((left - x0) / step).toInt()
                                                val to = ((right - x0) / step).toInt()
                                                for (k in from..to) {
                                                    Image(
                                                        bitmap = img,
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier
                                                            .cvAtX(x0 + k * step - left)
                                                            .size(28.dp)
                                                    )
                                                }
                                            } else {
                                                Text(
                                                    text = if (isVideo) "Video" else if (isImage) "Photo" else ov.text,
                                                    color = CanvaUi.ink,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 8.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (isSel && !ov.locked) {
                                        val handle = with(density) { 18.dp.toPx() }
                                        CvHandle(x0 - handle, "‹", 28, dragger(1))
                                        CvHandle(x1, "›", 28, dragger(2))
                                    }
                                }
                            }
                          }
                          // har layer ke theek saamne tala
                          val locked = group.any { it.locked }
                          val begin = xOf(group.minOf { it.startMs })
                          val gap = if (!locked && group.any { it.id == selOv }) 46.dp else 28.dp
                          val lockX = maxOf(
                              with(density) { 74.dp.toPx() },
                              begin - with(density) { gap.toPx() }
                          )
                          CvLock(lockX, locked) { latestLock(row) }
                          }
                          }
                        }
                        }

                        // awaaz ki pattiyan
                        settings.audio.forEach { au ->
                            Box(Modifier.fillMaxWidth().padding(bottom = 4.dp).height(28.dp)) {
                                val a = maxOf(0f, xOf(au.startMs))
                                val b = minOf(widthPx, xOf(au.startMs + au.lenMs))
                                if (b > a) {
                                    Box(
                                        Modifier
                                            .cvAtX(a)
                                            .width(wide(b - a))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(Color(0xFF2E9E7A))
                                            .clickable { onSelectAudio(au.id) },
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            "♪ " + au.name,
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 8.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (settings.musicFile.isNotEmpty() && settings.audio.isEmpty() && totalMs > 0L) {
                            Box(Modifier.fillMaxWidth().padding(bottom = 4.dp).height(10.dp)) {
                                val a = maxOf(0f, xOf(0L))
                                val b = minOf(widthPx, xOf(totalMs))
                                if (b > a) {
                                    Box(
                                        Modifier
                                            .cvAtX(a)
                                            .width(wide(b - a))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(0xFF2E9E7A))
                                            .clickable { onSelectAudio(null) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // main patti
            Box(Modifier.fillMaxWidth().height(56.dp)) {
                var startMs = 0L
                items.forEachIndexed { idx, item ->
                    val r = resize
                    val front = if (r != null && r.first == idx && r.second) r.third else 0L
                    val back = if (r != null && r.first == idx && !r.second) r.third else 0L
                    val len = maxOf(500L, item.lenMs + back)
                    val x0 = xOf(startMs - front)
                    val x1 = xOf(startMs + len)
                    startMs += len
                    val left = maxOf(0f, x0)
                    val right = minOf(widthPx, x1)

                    if (right > left) {
                        val isSel = idx == selClip
                        val clipLeft by rememberUpdatedState(left)
                        Box(
                            Modifier
                                .cvAtX(left)
                                .width(wide(right - left))
                                .height(56.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFFD5D7DD))
                                .border(
                                    if (isSel) 2.dp else 1.dp,
                                    if (isSel) CanvaUi.purple else Color.White,
                                    RoundedCornerShape(7.dp)
                                )
                                .pointerInput(idx, center, pxPerMs) {
                                    detectTapGestures { p ->
                                        // jahan ungli lagi, wahi samay
                                        latestClip(idx, latestPlay + ((clipLeft + p.x - center) / pxPerMs).toLong())
                                    }
                                }
                        ) {
                            val first = ((left - x0) / secPx).toInt()
                            val last = ((right - x0) / secPx).toInt()
                            for (k in first..last) {
                                val atMs = item.clip.startMs + k * 1000L
                                val key = if (item.isVideo) "${item.clip.file}@$atMs" else item.clip.file
                                LaunchedEffect(key) {
                                    if (mediaFolder != null && !thumbs.containsKey(key)) {
                                        val b = withContext(Dispatchers.IO) {
                                            cvThumb(File(mediaFolder, item.clip.file), item.isVideo, atMs)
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
                                            .cvAtX(x0 + k * secPx - left)
                                            .size(56.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (idx == selClip) {
                        val handle = with(density) { 9.dp.toPx() }
                        for (isFront in listOf(true, false)) {
                            val hx = if (isFront) x0 else x1
                            if (hx >= 0f && hx <= widthPx) {
                                key(item.clip.id, isFront) {
                                    CvTrimHandle(
                                        x = hx - handle,
                                        item = item,
                                        front = isFront,
                                        pxPerMs = pxPerMs,
                                        onMove = { grow -> resize = Triple(idx, isFront, grow) },
                                        onDone = {
                                            val d = resize
                                            resize = null
                                            if (d != null && d.third != 0L) {
                                                latestTrim(item.clip.id, isFront, d.third)
                                            }
                                        },
                                        onCancel = { resize = null }
                                    )
                                }
                            }
                        }
                    }
                }

                // do clip ke beech "+" : transition
                for (i in 1 until items.size) {
                    if (selClip == i || selClip == i - 1) continue
                    val x = xOf(items[i].startAtMs)
                    if (x < 0f || x > widthPx) continue
                    val has = parseTransition(items[i - 1].clip.transition) != null
                    val half = with(density) { 12.dp.toPx() }
                    Box(
                        Modifier
                            .padding(top = 16.dp)
                            .cvAtX(x - half)
                            .size(24.dp)
                            .shadow(3.dp, RoundedCornerShape(7.dp))
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (has) CanvaUi.purple else Color.White)
                            .clickable { onTransition(i - 1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (has) "⋈" else "+",
                            color = if (has) Color.White else CanvaUi.ink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        // beech ki seedhi line
        Box(
            Modifier
                .padding(top = 14.dp, bottom = 2.dp)
                .cvAtX(center - with(density) { 1.dp.toPx() })
                .width(2.dp)
                .fillMaxHeight()
                .background(CanvaUi.ink)
        )

        // baayin taraf: undo, redo, mute, play, samay
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row {
                CvRound(28, "↶", 15) { onUndo() }
                Spacer(Modifier.width(6.dp))
                CvRound(28, "↷", 15) { onRedo() }
            }
            Spacer(Modifier.height(4.dp))
            CvRound(28, if (settings.muteOriginal) "🔇" else "🔊", 13) { onToggleMute() }
            Spacer(Modifier.height(4.dp))
            CvRound(42, if (isPlaying) "⏸" else "▶", 17) { onPlayPause() }
            Text(
                fmtTime(playMs) + " / " + fmtTime(totalMs),
                color = CanvaUi.sub,
                fontSize = 10.sp,
                modifier = Modifier
                    .background(CanvaUi.bg)
                    .clickable { latestScrub(0L) }
            )
        }

        // daayin taraf: nayi clip
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 14.dp)
        ) {
            CvRound(40, "+", 24) { onAdd() }
        }
    }
}
