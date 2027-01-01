package com.clipforge.editor

import android.view.LayoutInflater
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import kotlin.math.abs
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val PAD = 18.dp

private fun normRot(r: Float): Float {
    return ((r % 360f) + 360f) % 360f
}

private fun edgeStretch(
    g: Overlay,
    side: Int,
    d: Float,
    w: Float,
    h: Float,
    bw: Float,
    bh: Float
): Overlay {
    val horiz = side < 2
    val cur = if (horiz) w else h
    if (cur < 1f) return g
    val minus = side == 0 || side == 2
    val grow0 = if (minus) -d else d
    val nl = (cur + grow0).coerceIn(4f, maxOf(8f, (if (horiz) bw else bh) * 20f))
    val grow = nl - cur
    val factor = nl / cur
    val shift = if (minus) -grow / 2f else grow / 2f
    val rad = Math.toRadians(g.rot.toDouble())
    val cosR = cos(rad).toFloat()
    val sinR = sin(rad).toFloat()
    val lx = if (horiz) shift else 0f
    val ly = if (horiz) 0f else shift
    val sxs = lx * cosR - ly * sinR
    val sys = lx * sinR + ly * cosR
    val nW = if (horiz) nl else w
    val nH = if (horiz) h else nl
    val cx = g.x * bw + w / 2f + sxs
    val cy = g.y * bh + h / 2f + sys
    return g.copy(
        x = (cx - nW / 2f) / bw,
        y = (cy - nH / 2f) / bh,
        sx = if (horiz) g.sx * factor else g.sx,
        sy = if (horiz) g.sy else g.sy * factor
    )
}

@Composable
private fun FrameBtn(modifier: Modifier, bg: Color, fg: Color, symbol: String) {
    Box(
        modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Text(symbol, color = fg, fontSize = 15.sp)
    }
}

@Composable
private fun EdgeDot(modifier: Modifier) {
    Box(
        modifier.size(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(11.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, Color(0xFF444444), CircleShape)
        )
    }
}

// PIP kitni badi ho sakti hai (screen ki chaudai ka guna)
private const val PIP_MAX = 15f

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
    onDeleteOverlay: (String) -> Unit = {},
    onPatchOverlay: (String, (Overlay) -> Overlay) -> Unit = { _, _ -> },
    onEditOverlay: (String) -> Unit = {},
    pips: PipPlayers? = null,
    totalMs: Long = 0L,
    zoomOn: Boolean = true,
    onZoomClip: (String, Float, Float, Float) -> Unit = { _, _, _, _ -> },
    clipStartMs: Long = 0L,
    clipZoomOn: Boolean = false,
    transitionLayer: @Composable () -> Unit = {},
    light: Boolean = false,
    onFull: (() -> Unit)? = null,
    toolsOn: Boolean = false,
    onLayerAction: (String, String) -> Unit = { _, _ -> }
) {
    val density = LocalDensity.current
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var live by remember { mutableStateOf<Map<String, Overlay>>(emptyMap()) }
    val frameSz = remember { HashMap<String, IntSize>() }
    val frameCo = remember { HashMap<String, LayoutCoordinates>() }
    val handleCo = remember { HashMap<String, LayoutCoordinates>() }
    val padPx = with(density) { PAD.roundToPx() }

    // canvas zoom: ungli uthne tak yahin, uske baad clip mein save
    var view by remember { mutableStateOf<Triple<String, Float, Offset>?>(null) }
    val clipNow = rememberUpdatedState(cur)
    val zoomAllowed = rememberUpdatedState(zoomOn)
    val zoomDone = rememberUpdatedState(onZoomClip)
    val overlaysNow = rememberUpdatedState(settings.overlays)
    val selNow = rememberUpdatedState(selOv)
    val playingNow = rememberUpdatedState(playing)
    val patchNow = rememberUpdatedState(onPatchOverlay)
    // main bar ki photo/video sirf Canvas tool khula ho tab zoom hoti hai
    val clipZoom = rememberUpdatedState(clipZoomOn)

    Box(
        modifier
            .fillMaxWidth()
            .padding(12.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (light) Color.Transparent else Color.Black),
        contentAlignment = Alignment.Center) {
      MaskGuideOverlay(Modifier.matchParentSize())
        if (curFile == null) {
            Text("No media yet", color = Theme.sub, textAlign = TextAlign.Center)
        } else {
            val rot = cur?.rotation ?: 0
            val fillMode = cur?.fill == true
            val fx = if (cur?.flipH == true) -1f else 1f
            val fy = if (cur?.flipV == true) -1f else 1f
            val rawSize = if (currentIsVideo) vidSize else photoSize
            val cut = if (rawSize.width > 0 && rawSize.height > 0) parseCut(cur?.crop ?: "") else Cut()
            val contentSize = cut.sizeOf(rawSize)
            val rel = previewScale(boxSize, contentSize, rot, fillMode)
            val photoMatrix: FloatArray? = if (currentIsVideo) null else filterMatrix(filterName)
            Box(
                Modifier
                    .aspectRatio(canvasRatio(canvas))
                    .then(if (MotionEdit.targetId != null) Modifier.motionZoomGesture() else Modifier)
                    .then(if (MotionEdit.targetId != null) Modifier.motionZoomLayer() else Modifier)
                    .clipToBounds()
                    .background(bgBrush(settings.bg))
                    .onSizeChanged { boxSize = it }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var id: String? = null
                            var scale = 1f
                            var off = Offset.Zero
                            // PIP photo/video chuni ho to do ungli kahin bhi rakho, wahi badi-chhoti hogi
                            var pip: Overlay? = null
                            var start: Overlay? = null
                            var grabbed = false
                            // zoom shuru hote waqt PIP ka naap (beech mein dobara nahi padhte)
                            var w0 = 0f
                            var h0 = 0f
                            do {
                                // PIP wala zoom sabse pehle yahin pakadte hain, taaki PIP ka apna
                                // gesture ruk jaye aur dono ek doosre ka naap na mitayein
                                val first = awaitPointerEvent(PointerEventPass.Initial)
                                val chosen = overlaysNow.value.firstOrNull {
                                    it.id == selNow.value && it.image.isNotEmpty()
                                }
                                val two = first.changes.count { it.pressed } >= 2
                                if (!grabbed && two && zoomAllowed.value && chosen != null && id == null &&
                                    !playingNow.value && MotionEdit.targetId == null
                                ) {
                                    // pehli baar sirf rokte hain; naap agli harkat se badlega
                                    grabbed = true
                                    first.changes.forEach { it.consume() }
                                } else if (grabbed) {
                                    if (two && chosen != null && size.width > 0 && size.height > 0) {
                                        if (start == null) {
                                            start = chosen
                                            w0 = (frameSz[chosen.id]?.width ?: 0).toFloat()
                                            h0 = (frameSz[chosen.id]?.height ?: 0).toFloat()
                                        }
                                        val from = start ?: chosen
                                        var g = pip ?: from
                                        val w = size.width.toFloat()
                                        val h = size.height.toFloat()
                                        val mid = first.calculateCentroid(useCurrent = false)
                                        if (mid != Offset.Unspecified) {
                                            val newSize = (g.size * first.calculateZoom()).coerceIn(0.005f, PIP_MAX)
                                            val f = if (g.size > 0f) newSize / g.size else 1f
                                            val ratio = if (from.size > 0f) g.size / from.size else 1f
                                            val wPrev = w0 * ratio
                                            val hPrev = h0 * ratio
                                            val pan = first.calculatePan()
                                            // main bar ki tarah: zoom do ungliyon ke beech wali jagah se
                                            val cx = g.x * w + wPrev / 2f
                                            val cy = g.y * h + hPrev / 2f
                                            val nx = mid.x + (cx - mid.x) * f + pan.x
                                            val ny = mid.y + (cy - mid.y) * f + pan.y
                                            g = g.copy(
                                                x = ((nx - wPrev * f / 2f) / w).coerceIn(-50f, 50f),
                                                y = ((ny - hPrev * f / 2f) / h).coerceIn(-50f, 50f),
                                                size = newSize,
                                                rot = g.rot + first.calculateRotation()
                                            )
                                        }
                                        pip = g
                                        live = live + (g.id to g)
                                    }
                                    first.changes.forEach { it.consume() }
                                }
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val clip = clipNow.value
                                if (zoomAllowed.value && clipZoom.value && !grabbed && chosen == null && clip != null &&
                                    MotionEdit.targetId == null &&
                                    event.changes.count { it.pressed } >= 2 &&
                                    event.changes.none { it.isConsumed }
                                ) {
                                    if (id == null) {
                                        id = clip.id
                                        scale = clip.zoom
                                        off = Offset(clip.panX, clip.panY)
                                    }
                                    val w = size.width.toFloat()
                                    val h = size.height.toFloat()
                                    val point = event.calculateCentroid()
                                    if (point != Offset.Unspecified && w > 0f && h > 0f) {
                                        val mid = point - Offset(w / 2f, h / 2f)
                                        val next = (scale * event.calculateZoom()).coerceIn(0.1f, 10f)
                                        val old = Offset(off.x * w, off.y * h)
                                        val moved = mid - (mid - old) * (next / scale) + event.calculatePan()
                                        off = Offset((moved.x / w).coerceIn(-5f, 5f), (moved.y / h).coerceIn(-5f, 5f))
                                        scale = next
                                        view = Triple(clip.id, scale, off)
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                            val moved = pip
                            if (moved != null) {
                                live = live - moved.id
                                patchNow.value(moved.id) {
                                    it.copy(x = moved.x, y = moved.y, size = moved.size, rot = normRot(moved.rot))
                                }
                            }
                            val done = id
                            if (done != null) {
                                // beech ke paas chhoda to seedha beech mein
                                if (abs(scale - 1f) < 0.04f) scale = 1f
                                val px = if (abs(off.x) < 0.02f) 0f else off.x
                                val py = if (abs(off.y) < 0.02f) 0f else off.y
                                zoomDone.value(done, scale, px, py)
                                view = null
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val v = view?.takeIf { it.first == cur?.id }
                            val z = v?.second ?: cur?.zoom ?: 1f
                            scaleX = z
                            scaleY = z
                            translationX = (v?.third?.x ?: cur?.panX ?: 0f) * size.width
                            translationY = (v?.third?.y ?: cur?.panY ?: 0f) * size.height
                        }
                        .graphicsLayer(rotationZ = rot.toFloat(), scaleX = rel * fx, scaleY = rel * fy)
                        .photoColorFilter(photoMatrix)
                        .clipLook(cur, contentSize),
                    contentAlignment = Alignment.Center
                ) {
                    val cutBox = if (cut.full) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.aspectRatio(contentSize.width.toFloat() / contentSize.height)
                    }
                    CropBox(cut, cutBox) {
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
                        } else if (cur != null && (cur.motion.isNotEmpty() || MotionEdit.targetId == clipMotionId(cur))) {
                            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                val ratio = if (photoSize.width > 0 && photoSize.height > 0) {
                                    photoSize.width.toFloat() / photoSize.height
                                } else {
                                    1f
                                }
                                val wide = with(density) {
                                    minOf(constraints.maxWidth.toFloat(), constraints.maxHeight * ratio).toDp()
                                }
                                MotionImage(
                                    curFile,
                                    clipAsOverlay(cur, clipStartMs, maxOf(0.05f, cur.zoom * rel)).copy(durMs = cur.photoMs),
                                    wide,
                                    Modifier,
                                    playing,
                                    playMs,
                                    true
                                )
                            }
                        } else {
                            MediaThumb(curFile, 1080, Modifier.fillMaxSize(), ContentScale.Fit)
                        }
                    }
                }
                transitionLayer()
                Layout(
                    modifier = Modifier.fillMaxSize(),
                    content = {
                        for (ov in settings.overlays) {
                            val inWindow = playMs >= ov.startMs &&
                                (ov.durMs <= 0L || playMs < ov.startMs + ov.durMs)
                            val keepForEdit = (selOv == ov.id && !playing) || MotionEdit.targetId == ov.id
                            if (!inWindow && !keepForEdit) continue
                            val o = live[ov.id] ?: ov
                            val isSel = selOv == ov.id
                            val editing = isSel && !playing && !maskEditing && MotionEdit.targetId == null
                            val isImg = ov.image.isNotEmpty()
                            val lo = 0.005f
                            val hi = if (isImg) PIP_MAX else 1.5f
                            val bw = boxSize.width.toFloat()
                            val bh = boxSize.height.toFloat()

                            val finish: (Overlay) -> Unit = { fin ->
                                live = live - ov.id
                                onPatchOverlay(ov.id) {
                                    it.copy(
                                        x = fin.x,
                                        y = fin.y,
                                        size = fin.size,
                                        rot = normRot(fin.rot),
                                        sx = fin.sx,
                                        sy = fin.sy
                                    )
                                }
                            }

                            val bodyGesture: Modifier = if (editing) {
                                Modifier.pointerInput(ov.id, boxSize, ov.x, ov.y, ov.size, ov.rot, ov.sx, ov.sy) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        var g = ov
                                        val fw0 = (frameSz[ov.id]?.width ?: 0).toFloat()
                                        val fh0 = (frameSz[ov.id]?.height ?: 0).toFloat()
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
                                                    val dist = hypot(accX, accY)
                                                    if (event.changes.size >= 2 || dist > viewConfiguration.touchSlop) {
                                                        active = true
                                                    }
                                                }
                                                if (active && bw > 0f && bh > 0f) {
                                                    val newS = (g.size * zoom).coerceIn(lo, hi)
                                                    val f = if (g.size > 0f) newS / g.size else 1f
                                                    val ratio = if (ov.size > 0f) g.size / ov.size else 1f
                                                    val wPrev = fw0 * ratio
                                                    val hPrev = fh0 * ratio
                                                    g = g.copy(
                                                        x = (g.x + pan.x / bw - wPrev * (f - 1f) / (2f * bw))
                                                            .coerceIn(-50f, 50f),
                                                        y = (g.y + pan.y / bh - hPrev * (f - 1f) / (2f * bh))
                                                            .coerceIn(-50f, 50f),
                                                        size = newS,
                                                        rot = g.rot + rotation
                                                    )
                                                    live = live + (ov.id to g)
                                                    event.changes.forEach {
                                                        if (it.positionChanged()) it.consume()
                                                    }
                                                }
                                            }
                                        } while (!cancelled && event.changes.any { it.pressed })
                                        if (active) {
                                            finish(g)
                                        }
                                    }
                                }
                            } else {
                                Modifier
                            }

                            val cornerGesture: (Int) -> Modifier = { corner ->
                                Modifier
                                    .onGloballyPositioned { handleCo[ov.id + ":" + corner] = it }
                                    .pointerInput(
                                        ov.id, boxSize, ov.x, ov.y, ov.size, ov.rot, ov.sx, ov.sy, corner
                                    ) {
                                        var g = ov
                                        var cx = 0f
                                        var cy = 0f
                                        var d0 = 1f
                                        var fw0 = 0f
                                        var fh0 = 0f
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                g = ov
                                                val hc = handleCo[ov.id + ":" + corner]
                                                val fc = frameCo[ov.id]
                                                if (hc != null && fc != null && hc.isAttached && fc.isAttached) {
                                                    val p = hc.localToRoot(start)
                                                    val c = fc.localToRoot(
                                                        Offset(fc.size.width / 2f, fc.size.height / 2f)
                                                    )
                                                    cx = c.x
                                                    cy = c.y
                                                    d0 = maxOf(1f, hypot(p.x - cx, p.y - cy))
                                                }
                                                fw0 = (frameSz[ov.id]?.width ?: 0) * ov.sx
                                                fh0 = (frameSz[ov.id]?.height ?: 0) * ov.sy
                                            },
                                            onDragEnd = { finish(g) },
                                            onDragCancel = { live = live - ov.id }
                                        ) { change, _ ->
                                            change.consume()
                                            val hc = handleCo[ov.id + ":" + corner]
                                            if (hc != null && hc.isAttached && bw > 0f && bh > 0f) {
                                                val p = hc.localToRoot(change.position)
                                                val d = hypot(p.x - cx, p.y - cy)
                                                val newS = (ov.size * d / d0).coerceIn(lo, hi)
                                                val r = if (ov.size > 0f) newS / ov.size else 1f
                                                g = ov.copy(
                                                    x = ov.x - (r - 1f) * fw0 / (2f * bw),
                                                    y = ov.y - (r - 1f) * fh0 / (2f * bh),
                                                    size = newS
                                                )
                                                live = live + (ov.id to g)
                                            }
                                        }
                                    }
                            }

                            val edgeGesture: (Int) -> Modifier = { side ->
                                Modifier.pointerInput(
                                    ov.id, boxSize, ov.x, ov.y, ov.size, ov.rot, ov.sx, ov.sy, side
                                ) {
                                    var g = ov
                                    var w0 = 0f
                                    var h0 = 0f
                                    detectDragGestures(
                                        onDragStart = {
                                            g = ov
                                            w0 = (frameSz[ov.id]?.width ?: 0).toFloat()
                                            h0 = (frameSz[ov.id]?.height ?: 0).toFloat()
                                        },
                                        onDragEnd = { finish(g) },
                                        onDragCancel = { live = live - ov.id }
                                    ) { change, drag ->
                                        change.consume()
                                        if (bw > 0f && bh > 0f) {
                                            val w = w0 * (g.sx / ov.sx)
                                            val h = h0 * (g.sy / ov.sy)
                                            val d = if (side < 2) drag.x else drag.y
                                            g = edgeStretch(g, side, d, w, h, bw, bh)
                                            live = live + (ov.id to g)
                                        }
                                    }
                                }
                            }

                            Box(
                                Modifier
                                    .offset {
                                        IntOffset(
                                            (o.x * boxSize.width).toInt() - padPx,
                                            (o.y * boxSize.height).toInt() - padPx
                                        )
                                    }
                                    .then(bodyGesture)
                                    .graphicsLayer(rotationZ = o.rot)
                            ) {
                                Box(
                                    Modifier
                                        .padding(PAD)
                                        .layout { measurable, constraints ->
                                            val big = if (isImg && o.size > 2f) o.size / 2f else 1f
                                            val p = measurable.measure(
                                                constraints.copy(minWidth = 0, minHeight = 0)
                                            )
                                            val w = (p.width * o.sx * big).toInt().coerceAtLeast(1)
                                            val h = (p.height * o.sy * big).toInt().coerceAtLeast(1)
                                            layout(w, h) {
                                                p.placeWithLayer(0, 0) {
                                                    scaleX = o.sx * big
                                                    scaleY = o.sy * big
                                                    transformOrigin = TransformOrigin(0f, 0f)
                                                }
                                            }
                                        }
                                        .onSizeChanged { frameSz[ov.id] = it }
                                        .onGloballyPositioned { frameCo[ov.id] = it }
                                        .then(if (editing) Modifier.border(1.dp, CanvaUi.purple) else Modifier)
                                        .then(
                                            if (MotionEdit.targetId != null) {
                                                // brush karte waqt tap se kuch aur na chune
                                                Modifier
                                            } else {
                                                Modifier.clickable {
                                                    // chune hue text par dobara tap = keyboard kholo
                                                    val edit = !isImg && !playing && (selOv == ov.id || textComposerOpen)
                                                    onSelOv(ov.id)
                                                    if (edit) {
                                                        onEditOverlay(ov.id)
                                                        textEditRequest = ov.id
                                                    }
                                                }
                                            }
                                        )
                                ) {
                                    val flipMod = Modifier.graphicsLayer(scaleX = if (o.flip) -1f else 1f)
                                    if (!isImg) {
                                        val sizePx = o.size * boxSize.height
                                        val fontSp = with(density) { sizePx.toSp() }
                                        val isAnimSel = animPreviewOn && selOv == ov.id && !playing
                                        // play karte waqt har animation wala text hilta hai, export jaisa
                                        // InShot jaisa: ruke hue par bhi wahi dikhe jo video mein is time par hoga;
                                        // chuna hua text poora dikhta hai taaki khiska sakein
                                        val playAnim = !isAnimSel && (playing || selOv != ov.id) &&
                                            (ov.animIn.isNotEmpty() || ov.animOut.isNotEmpty() ||
                                                ov.animLoop.isNotEmpty())
                                        if (isAnimSel || playAnim) {
                                            val inMs = animById[ov.animIn]?.let { effMs(it, ov.animSpeed) } ?: 0f
                                            val outMs = animById[ov.animOut]?.let { effMs(it, ov.animSpeed) } ?: 0f
                                            val life = if (playAnim) {
                                                animLifeMs(ov, if (totalMs > 0L) totalMs else 60000L)
                                            } else {
                                                (inMs + outMs + 1400f).toLong()
                                            }
                                            val cyc = life + 500L
                                            // ghadi yahan nahi, draw ke waqt padhte hain: poori screen dobara nahi banti
                                            val tt: () -> Long = {
                                                if (playAnim) {
                                                    (playMs - ov.startMs).coerceIn(0L, life)
                                                } else {
                                                    val relT = AnimClock.ms - animBase
                                                    if (relT < 0L) 0L else minOf(relT % cyc, life)
                                                }
                                            }
                                            // shuru mein (play se pehle) animation wala text chhupa rahe
                                            val xfAt: (Int, Int) -> AnimXf = { i, n ->
                                                if (playAnim && !playing && playMs <= ov.startMs) {
                                                    AnimXf(alpha = 0f)
                                                } else {
                                                    evalAnim(ov, tt(), life, i, n)
                                                }
                                            }
                                            if (isFancy(o)) {
                                                FancyText(
                                                    o,
                                                    sizePx,
                                                    boxSize.width.toFloat(),
                                                    boxSize.height.toFloat(),
                                                    isLetterMode(ov),
                                                    xfAt,
                                                    flipMod
                                                )
                                            } else {
                                                AnimLetters(
                                                    ov.text,
                                                    Color(ov.color),
                                                    fontSp,
                                                    boxSize.width.toFloat(),
                                                    boxSize.height.toFloat(),
                                                    isLetterMode(ov),
                                                    xfAt,
                                                    flipMod
                                                )
                                            }
                                        } else if (isFancy(o)) {
                                            FancyText(
                                                o,
                                                sizePx,
                                                boxSize.width.toFloat(),
                                                boxSize.height.toFloat(),
                                                false,
                                                null,
                                                flipMod
                                            )
                                        } else {
                                            Text(
                                                ov.text,
                                                color = Color(ov.color),
                                                fontSize = fontSp,
                                                modifier = flipMod
                                            )
                                        }
                                    } else if (overlayDir != null) {
                                        val wDp = with(density) { (minOf(o.size, 2f) * boxSize.width).toDp() }
                                        if (ov.video.isNotEmpty() && pips != null) {
                                            val part = parseCut(ov.crop)
                                            val vr = pips.ratioOf(overlayDir, ov.video) * part.w / part.h
                                            CropBox(
                                                part,
                                                Modifier
                                                    .width(wDp)
                                                    .aspectRatio(vr)
                                                    .then(flipMod)
                                                    .clipLook(lookClip(ov), IntSize.Zero)
                                            ) {
                                                AndroidView(
                                                    factory = { ctx ->
                                                        val v = LayoutInflater.from(ctx)
                                                            .inflate(R.layout.player_texture, null, false) as PlayerView
                                                        v.player = pips.get(ov, overlayDir)
                                                        v
                                                    },
                                                    update = { v -> v.player = pips.get(ov, overlayDir) },
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        } else if (ov.motion.isNotEmpty() || MotionEdit.targetId == ov.id) {
                                            MotionImage(
                                                File(overlayDir, ov.image),
                                                if (o.size > 2f) ov.copy(sx = ov.sx * o.size / 2f) else ov,
                                                wDp,
                                                flipMod.clipLook(lookClip(ov).copy(opacity = 1f), IntSize.Zero),
                                                playing,
                                                playMs
                                            )
                                        } else if (hasImageAnim(ov) || (selOv == ov.id && imgAnimPanelOpen)) {
                                            AnimatedImage(
                                                File(overlayDir, ov.image),
                                                ov,
                                                Modifier
                                                    .width(wDp)
                                                    .then(flipMod)
                                                    .clipLook(lookClip(ov).copy(opacity = 1f), IntSize.Zero),
                                                playing,
                                                playMs,
                                                selOv == ov.id
                                            )
                                        } else {
                                            MediaThumb(
                                                File(overlayDir, ov.image),
                                                if (o.size > 1f) 2000 else 800,
                                                Modifier
                                                    .width(wDp)
                                                    .then(flipMod)
                                                    .clipLook(lookClip(ov), IntSize.Zero),
                                                ContentScale.FillWidth
                                            )
                                        }
                                    }
                                }
                                if (editing) {
                                    val einset: Dp = PAD - 14.dp
                                    val corners = listOf(
                                        Alignment.TopStart, Alignment.TopEnd,
                                        Alignment.BottomStart, Alignment.BottomEnd
                                    )
                                    corners.forEachIndexed { n, place ->
                                        val left = n % 2 == 0
                                        val top = n < 2
                                        CanvaCornerDot(
                                            Modifier
                                                .align(place)
                                                .offset(
                                                    x = if (left) einset else -einset,
                                                    y = if (top) einset else -einset
                                                )
                                                .then(cornerGesture(n))
                                        )
                                    }
                                    CanvaSidePill(
                                        Modifier.align(Alignment.CenterStart).offset(x = einset)
                                            .then(edgeGesture(0)),
                                        true
                                    )
                                    CanvaSidePill(
                                        Modifier.align(Alignment.CenterEnd).offset(x = -einset)
                                            .then(edgeGesture(1)),
                                        true
                                    )
                                    CanvaSidePill(
                                        Modifier.align(Alignment.TopCenter).offset(y = einset)
                                            .then(edgeGesture(2)),
                                        false
                                    )
                                    CanvaSidePill(
                                        Modifier.align(Alignment.BottomCenter).offset(y = -einset)
                                            .then(edgeGesture(3)),
                                        false
                                    )
                                }
                            }
                        }
                    }
                ) { measurables, constraints ->
                    val placeables = measurables.map { it.measure(Constraints()) }
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        for (pl in placeables) {
                            pl.place(0, 0)
                        }
                    }
                }
                val picked = settings.overlays.firstOrNull { it.id == selOv }
                if (toolsOn && picked != null && !playing && !maskEditing && MotionEdit.targetId == null) {
                    val o = live[picked.id] ?: picked
                    Box(
                        Modifier
                            .align(Alignment.TopStart)
                            .layout { measurable, constraints ->
                                val p = measurable.measure(
                                    constraints.copy(minWidth = 0, minHeight = 0)
                                )
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    val big = if (o.image.isNotEmpty() && o.size > 2f) o.size / 2f else 1f
                                    val w = (frameSz[o.id]?.width ?: 0) * o.sx * big
                                    val h = (frameSz[o.id]?.height ?: 0) * o.sy * big
                                    val turn = Math.toRadians(o.rot.toDouble())
                                    val half = (kotlin.math.abs(w * sin(turn).toFloat()) +
                                        kotlin.math.abs(h * cos(turn).toFloat())) / 2f
                                    val midX = o.x * constraints.maxWidth + w / 2f
                                    val midY = o.y * constraints.maxHeight + h / 2f
                                    val gap = 16.dp.toPx()
                                    var top = midY + half + gap
                                    if (top + p.height > constraints.maxHeight) {
                                        top = midY - half - gap - p.height
                                    }
                                    val x = (midX - p.width / 2f).toInt()
                                        .coerceIn(0, maxOf(0, constraints.maxWidth - p.width))
                                    val y = top.toInt()
                                        .coerceIn(0, maxOf(0, constraints.maxHeight - p.height))
                                    p.place(x, y)
                                }
                            }
                    ) {
                        CanvaLayerTools(picked.id, picked.image.isNotEmpty()) { action ->
                            if (action == "edit") {
                                if (picked.image.isEmpty()) textEditRequest = picked.id
                                onEditOverlay(picked.id)
                            } else {
                                onLayerAction(picked.id, action)
                            }
                        }
                    }
                }
            }
        }
        val held = settings.overlays.firstOrNull { it.id == selOv }
        if (toolsOn && held != null && !playing && !maskEditing && MotionEdit.targetId == null) {
            fun dragger(turning: Boolean): Modifier =
                Modifier.pointerInput(held.id, held.x, held.y, held.rot, boxSize, turning) {
                    var g: Overlay = held
                    detectDragGestures(
                        onDragStart = { g = held },
                        onDragEnd = {
                            val done = g
                            live = live - held.id
                            onPatchOverlay(held.id) {
                                it.copy(x = done.x, y = done.y, rot = normRot(done.rot))
                            }
                        },
                        onDragCancel = { live = live - held.id }
                    ) { change, amount ->
                        change.consume()
                        if (boxSize.width > 0 && boxSize.height > 0) {
                            g = if (turning) {
                                g.copy(rot = g.rot + amount.x / 3f)
                            } else {
                                g.copy(
                                    x = g.x + amount.x / boxSize.width,
                                    y = g.y + amount.y / boxSize.height
                                )
                            }
                            live = live + (held.id to g)
                        }
                    }
                }
            Column(
                Modifier.align(Alignment.TopEnd).padding(2.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CanvaDragButton("⟳", dragger(true))
                CanvaDragButton("✥", dragger(false))
            }
        }
        if (onFull != null) {
            CanvaFullButton(Modifier.align(Alignment.BottomEnd).padding(2.dp)) { onFull.invoke() }
        }
    }
}
