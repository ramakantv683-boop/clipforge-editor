package com.clipforge.editor

import android.view.LayoutInflater
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
    playing: Boolean = false
) {
    val density = LocalDensity.current
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var liveOv by remember { mutableStateOf<Map<String, Pair<Float, Float>>>(emptyMap()) }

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
                    val isSel = selOv == ov.id
                    val common: Modifier = Modifier
                        .offset {
                            IntOffset(
                                (ox * boxSize.width).toInt(),
                                (oy * boxSize.height).toInt()
                            )
                        }
                        .then(
                            if (isSel) {
                                Modifier.border(1.dp, Color.White)
                            } else {
                                Modifier
                            }
                        )
                        .clickable { onSelOv(ov.id) }
                        .pointerInput(ov.id, boxSize) {
                            detectDragGestures(
                                onDragEnd = {
                                    val l = liveOv[ov.id]
                                    if (l != null) {
                                        liveOv = liveOv - ov.id
                                        onMoveOverlay(ov.id, l.first, l.second)
                                        onSelOv(ov.id)
                                    }
                                }
                            ) { change, drag ->
                                change.consume()
                                if (boxSize.width > 0 && boxSize.height > 0) {
                                    val base = liveOv[ov.id] ?: Pair(ov.x, ov.y)
                                    val nx = (base.first + drag.x / boxSize.width).coerceIn(0f, 0.95f)
                                    val ny = (base.second + drag.y / boxSize.height).coerceIn(0f, 0.95f)
                                    liveOv = liveOv + (ov.id to Pair(nx, ny))
                                }
                            }
                        }
                    if (ov.image.isEmpty()) {
                        val sizePx = ov.size * boxSize.height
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
                                    .align(Alignment.TopStart)
                                    .then(common)
                            )
                        } else {
                            Text(
                                ov.text,
                                color = Color(ov.color),
                                fontSize = fontSp,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .then(common)
                            )
                        }
                    } else if (overlayDir != null) {
                        val wDp = with(density) { (ov.size * boxSize.width).toDp() }
                        MediaThumb(
                            File(overlayDir, ov.image),
                            800,
                            Modifier
                                .align(Alignment.TopStart)
                                .width(wDp)
                                .then(common),
                            ContentScale.Fit
                        )
                    }
                }
            }
        }
    }
}
