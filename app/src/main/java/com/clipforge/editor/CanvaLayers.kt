package com.clipforge.editor

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// split ke tukde ek hi layer gine jaate hain
fun layerRow(o: Overlay): String = o.id.substringBefore('~')

// upar se neeche: pehli wali screen par sabse aage
fun layerRows(overlays: List<Overlay>): List<String> =
    overlays.asReversed().map { layerRow(it) }.distinct()

// naya kram (upar se neeche) ke hisaab se layers ki list
fun orderLayers(overlays: List<Overlay>, topFirst: List<String>): List<Overlay> {
    val groups = overlays.groupBy { layerRow(it) }
    return topFirst.asReversed().flatMap { groups[it].orEmpty() }
}

@Composable
fun CanvaLayersSheet(
    overlays: List<Overlay>,
    selOv: String?,
    overlayDir: File?,
    onSelect: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
    onClose: () -> Unit
) {
    val rows = layerRows(overlays)
    val groups = overlays.groupBy { layerRow(it) }
    val density = LocalDensity.current
    val step = with(density) { 63.dp.toPx() }
    val edge = with(density) { 7.dp.toPx() }
    val scroll = rememberScrollState()
    val thumbs = remember { mutableStateMapOf<String, ImageBitmap>() }
    var dragRow by remember { mutableStateOf<String?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var viewH by remember { mutableIntStateOf(0) }
    val latestRows by rememberUpdatedState(rows)
    val select by rememberUpdatedState(onSelect)
    val reorder by rememberUpdatedState(onReorder)

    val start = rows.indexOf(dragRow)
    val target by remember(start, rows.size) {
        derivedStateOf {
            if (start < 0) -1 else (start + (dragY / step).roundToInt()).coerceIn(0, rows.size - 1)
        }
    }

    // kinare par pahunche to list apne aap khiske
    LaunchedEffect(dragRow) {
        val row = dragRow ?: return@LaunchedEffect
        val from = latestRows.indexOf(row)
        while (from >= 0) {
            withFrameNanos { }
            val top = from * step + dragY - scroll.value
            val move = if (top < 0f) {
                -edge
            } else if (viewH > 0 && top + step > viewH) {
                edge
            } else {
                0f
            }
            if (move != 0f) {
                val used = scroll.scrollBy(move)
                dragY = (dragY + used).coerceIn(-from * step, (latestRows.size - 1 - from) * step)
            }
        }
    }

    fun drop() {
        val list = latestRows
        val from = list.indexOf(dragRow)
        if (from >= 0) {
            val to = (from + (dragY / step).roundToInt()).coerceIn(0, list.size - 1)
            if (to != from) {
                val next = list.toMutableList()
                next.add(to, next.removeAt(from))
                reorder(next)
            }
        }
        dragRow = null
        dragY = 0f
    }

    Column(
        Modifier
            .fillMaxWidth()
            .height(340.dp)
            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .background(Color.White)
            .padding(horizontal = 14.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(46.dp)) {
            Text(
                "Layers",
                color = CanvaUi.ink,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center)
            )
            Text(
                "✕",
                color = CanvaUi.ink,
                fontSize = 20.sp,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .clickable { onClose() }
                    .padding(10.dp)
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .onSizeChanged { viewH = it.height }
        ) {
            Column(Modifier.fillMaxWidth().verticalScroll(scroll)) {
                if (rows.isEmpty()) {
                    Text("Abhi koi layer nahi hai", color = CanvaUi.sub, fontSize = 13.sp)
                }
                // kram badalte hi khiskav wapas zero se shuru ho
                key(rows.joinToString(",")) {
                    rows.forEachIndexed { i, row ->
                        key(row) {
                            val group = groups[row].orEmpty()
                            val first = group.firstOrNull()
                            if (first != null) {
                                val dragged = dragRow == row
                                val shift = if (target < 0 || dragged) {
                                    0f
                                } else if (start < target && i > start && i <= target) {
                                    -step
                                } else if (target < start && i >= target && i < start) {
                                    step
                                } else {
                                    0f
                                }
                                val slide = animateFloatAsState(
                                    targetValue = shift,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "layer"
                                )
                                val chosen = group.any { it.id == selOv }
                                val locked = group.any { it.locked }
                                val name = if (first.video.isNotEmpty()) first.video else first.image

                                if (overlayDir != null && name.isNotEmpty()) {
                                    LaunchedEffect(name) {
                                        if (!thumbs.containsKey(name)) {
                                            val b = withContext(Dispatchers.IO) {
                                                loadThumb(File(overlayDir, name), 160)
                                            }
                                            if (b != null) thumbs[name] = b.asImageBitmap()
                                        }
                                    }
                                }

                                Row(
                                    Modifier
                                        .zIndex(if (dragged) 1f else 0f)
                                        .graphicsLayer {
                                            translationY = if (dragRow == row) dragY else slide.value
                                        }
                                        .padding(bottom = 7.dp)
                                        .fillMaxWidth()
                                        .height(56.dp)
                                        .shadow(if (dragged) 8.dp else 0.dp, RoundedCornerShape(10.dp))
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (dragged) Color(0xFFE9DDFF) else CanvaUi.lane)
                                        .border(
                                            2.dp,
                                            if (chosen) CanvaUi.purple else Color.Transparent,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { select(first.id) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // yahan se pakad kar upar-neeche
                                    Box(
                                        Modifier
                                            .width(48.dp)
                                            .fillMaxHeight()
                                            .pointerInput(Unit) {
                                                detectVerticalDragGestures(
                                                    onDragStart = {
                                                        dragY = 0f
                                                        dragRow = row
                                                        select(first.id)
                                                    },
                                                    onDragEnd = { drop() },
                                                    onDragCancel = {
                                                        dragRow = null
                                                        dragY = 0f
                                                    }
                                                ) { change, dy ->
                                                    change.consume()
                                                    dragY = (dragY + dy)
                                                        .coerceIn(-i * step, (rows.size - 1 - i) * step)
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("⠿", color = CanvaUi.sub, fontSize = 22.sp)
                                    }
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                        val img = thumbs[name]
                                        if (img != null) {
                                            Image(img, null, Modifier.size(44.dp), contentScale = ContentScale.Fit)
                                        } else {
                                            Text(
                                                if (name.isEmpty()) first.text else "...",
                                                color = CanvaUi.ink,
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    CvLock(0f, locked) { onToggleLock(row) }
                                    Box(Modifier.width(10.dp))
                                }
                            }
                        }
                    }
                }
                Box(
                    Modifier
                        .padding(bottom = 10.dp)
                        .fillMaxWidth()
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CanvaUi.bg),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Main video (hamesha sabse neeche)", color = CanvaUi.sub, fontSize = 12.sp)
                }
            }
        }
    }
}
