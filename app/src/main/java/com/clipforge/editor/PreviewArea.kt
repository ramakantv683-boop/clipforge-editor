package com.clipforge.editor

import android.view.LayoutInflater
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.File

@Composable
fun PreviewArea(
    modifier: Modifier,
    cur: Clip?,
    curFile: File?,
    currentIsVideo: Boolean,
    vidSize: IntSize,
    photoSize: IntSize,
    canvas: String,
    filterName: String,
    exo: ExoPlayer,
    pvRef: Array<PlayerView?>,
    settings: Settings,
    overlayDir: File?,
    selOv: String?,
    onSelOv: (String?) -> Unit,
    animPreviewOn: Boolean,
    animClock: Long,
    animBase: Long,
    onMoveOverlay: (String, Float, Float) -> Unit,
    playMs: Long = 0L,
    playing: Boolean = false,
    onTransformOverlay: (String, Float, Float, Float, Float) -> Unit = { _, _, _, _, _ -> },
    onDeleteOverlay: (String) -> Unit = {}
) {
    val density = LocalDensity.current
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var liveOv by remember { mutableStateOf<Map<String, Pair<Float, Float>>>(emptyMap()) }
    var liveSz by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var liveRot by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    val itemSizes = remember { HashMap<String, IntSize>() }

    Box(
        modifier
            .fillMaxWidth()
            .padding(12.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (curFile == null) {
            Text("No media yet", color = Theme.sub, textAlign = TextAlign.Center)
        } else {
            val rot = cur?.rotation ?: 0
            val fillMode = cur?.fill == true
            val fx = if (cur?.flipH == true) -1f else 1f
            val fy = if (cur?.flipV == true) -1f else 1f
            val contentSize = if (currentIsVideo) vidSize else photoSize
            val rel = previewScale(boxSize, contentSize, rot, fillMode)
            val photoMatrix: FloatArray? = if (currentIsVideo) null else filterMatrix(filterName)
            Box(
                Modifier
                    .aspectRatio(canvasRatio(canvas))
                    .clipToBounds()
                    .background(Color(0xFF1A1A1A))
                    .onSizeChanged { boxSize = it },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer(rotationZ = rot.toFloat(), scaleX = rel * fx, scaleY = rel * fy)
                        .photoColorFilter(photoMatrix),
                    contentAlignment = Alignment.Center
                ) {
                    if (currentIsVideo) {
                        AndroidView(
                            factory = { ctx ->
                                val v = LayoutInflater.from(ctx)
                                    .inflate(R.layout.player_texture, null, false) as PlayerView
                                v.player = exo
                                pvRef[0] = v
                                v
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        MediaThumb(curFile, 1080, Modifier.fillMaxSize(), ContentScale.Fit)
                    }
                }
                for (ov in settings.overlays) {
                    val inWindow = playMs >= ov.startMs &&
                        (ov.durMs <= 0L || playMs < ov.startMs + ov.durMs)
                    val keepForEdit = selOv == ov.id && !playing
                    if (!inWindow && !keepForEdit) continue
                    val live = liveOv[ov.id]
                    val ox = live?.first ?: ov.x
                    val oy = live?.second ?: ov.y
                    val szNow = liveSz[ov.id] ?: ov.size
                    val rotNow = liveRot[ov.id] ?: ov.rot
                    val isSel = selOv == ov.id
                    val editing = isSel && !playing
                    val isImg = ov.image.isNotEmpty()

                    val gestureMod: Modifier = if (editing) {
                        Modifier.pointerInput(ov.id, boxSize, ov.x, ov.y, ov.size, ov.rot) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var gx = ov.x
                                var gy = ov.y
                                var gs = ov.size
                                var gr = ov.rot
                                var accX = 0f
                                var accY = 0f
                                var active = false
                                do {
                                    val event = awaitPointerEvent()
                                    val cancelled = event.changes.any { it.isConsumed }
                                    if (!cancelled) {
                                        val zoom = event.calculateZoom()
                                        val rotation = event.calculateRotation()
                                        val pan = event.calculatePan()
                                        accX += pan.x
                                        accY += pan.y
                                        if (!active) {
                                            val dist = Math.hypot(accX.toDouble(), accY.toDouble()).toFloat()
                                            if (event.changes.size >= 2 || dist > viewConfiguration.touchSlop) {
                                                active = true
                                            }
                                        }
                                        if (active && boxSize.width > 0 && boxSize.height > 0) {
                                            val bw = boxSize.width.toFloat()
                                            val bh = boxSize.height.toFloat()
                                            val lo = if (isImg) 0.1f else 0.03f
                                            val hi = if (isImg) 1.0f else 0.6f
                                            val newS = (gs * zoom).coerceIn(lo, hi)
                                            val f = if (gs > 0f) newS / gs else 1f
                                            val sz0 = itemSizes[ov.id]
                                            val w0 = (sz0?.width ?: 0).toFloat()
                                            val h0 = (sz0?.height ?: 0).toFloat()
                                            gx = (gx + pan.x / bw - w0 * (f - 1f) / (2f * bw)).coerceIn(-0.2f, 1.0f)
                                            gy = (gy + pan.y / bh - h0 * (f - 1f) / (2f * bh)).coerceIn(-0.2f, 1.0f)
                                            gs = newS
                                            gr = gr + rotation
                                            liveOv = liveOv + (ov.id to Pair(gx, gy))
                                            liveSz = liveSz + (ov.id to gs)
                                            liveRot = liveRot + (ov.id to gr)
                                            event.changes.forEach {
                                                if (it.positionChanged()) it.consume()
                                            }
                                        }
                                    }
                                } while (!cancelled && event.changes.any { it.pressed })
                                if (active) {
                                    val fr = ((gr % 360f) + 360f) % 360f
                                    liveOv = liveOv - ov.id
                                    liveSz = liveSz - ov.id
                                    liveRot = liveRot - ov.id
                                    onTransformOverlay(ov.id, gx, gy, gs, fr)
                                }
                            }
                        }
                    } else {
                        Modifier
                    }

                    val borderMod: Modifier = if (isSel) {
                        Modifier.border(1.dp, Color.White)
                    } else {
                        Modifier
                    }

                    Box(
                        Modifier
                            .align(Alignment.TopStart)
                            .offset {
                                IntOffset(
                                    (ox * boxSize.width).toInt(),
                                    (oy * boxSize.height).toInt()
                                )
                            }
                            .onSizeChanged { itemSizes[ov.id] = it }
                            .then(gestureMod)
                            .graphicsLayer(rotationZ = rotNow)
                            .then(borderMod)
                            .clickable { onSelOv(ov.id) }
                    ) {
                        if (!isImg) {
                            val sizePx = szNow * boxSize.height
                            val fontSp = with(density) { sizePx.toSp() }
                            val isAnimSel = animPreviewOn && selOv == ov.id
                            if (isAnimSel) {
                                val inMs = animById[ov.animIn]?.let { effMs(it, ov.animSpeed) } ?: 0f
                                val outMs = animById[ov.animOut]?.let { effMs(it, ov.animSpeed) } ?: 0f
                                val life = (inMs + outMs + 1400f).toLong()
                                val cyc = life + 500L
                                val relT = animClock - animBase
                                val tt = if (relT < 0L) 0L else minOf(relT % cyc, life)
                                AnimLetters(
                                    ov.text,
                                    Color(ov.color),
                                    fontSp,
                                    boxSize.width.toFloat(),
                                    boxSize.height.toFloat(),
                                    isLetterMode(ov),
                                    { i, n -> evalAnim(ov, tt, life, i, n) },
                                    Modifier
                                )
                            } else {
                                Text(
                                    ov.text,
                                    color = Color(ov.color),
                                    fontSize = fontSp
                                )
                            }
                        } else if (overlayDir != null) {
                            val wDp = with(density) { (szNow * boxSize.width).toDp() }
                            MediaThumb(
                                File(overlayDir, ov.image),
                                800,
                                Modifier.width(wDp),
                                ContentScale.Fit
                            )
                        }
                        if (editing) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFE8484F))
                                    .clickable { onDeleteOverlay(ov.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("✕", color = Color.White, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
