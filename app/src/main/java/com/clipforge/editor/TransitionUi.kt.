package com.clipforge.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun rememberFrames(
    media: File?,
    window: TransWindow?,
    canvas: String,
    shortSide: Int
): State<Pair<Bitmap, Bitmap>?> {
    // transition badalne par tasveer dobara na bane
    val key = window?.let {
        listOf(
            it.a.clip.copy(transition = ""), it.b.clip.copy(transition = ""),
            it.a.lenMs, it.endMs - it.startMs
        )
    }
    return produceState<Pair<Bitmap, Bitmap>?>(initialValue = null, media, key, canvas) {
        value = null
        val w = window
        if (media != null && w != null) {
            val size = canvasSize(canvas, shortSide)
            value = withContext(Dispatchers.IO) { transitionFrames(media, w, size.first, size.second, false) }
        }
    }
}

// preview ke upar: samay transition ke andar ho to wahi dikhao jo export mein aayega
@Composable
fun TransitionPreview(
    modifier: Modifier,
    items: List<TlItem>,
    mediaFolder: File?,
    canvas: String,
    playMs: Long
) {
    val windows = remember(items) { transitionWindows(items) }
    // aane wale transition ki tasveer thoda pehle se taiyar
    val near = windows.firstOrNull { playMs >= it.startMs - 1500L && playMs < it.endMs }
    val frames by rememberFrames(mediaFolder, near, canvas, 480)
    val pair = frames
    if (near != null && pair != null && playMs >= near.startMs) {
        Canvas(modifier) {
            val p = (playMs - near.startMs).toFloat() / maxOf(1L, near.endMs - near.startMs)
            drawIntoCanvas { target ->
                val c = target.nativeCanvas
                c.save()
                c.scale(size.width / pair.first.width, size.height / pair.first.height)
                drawTransition(
                    c, near.index, pair.first, pair.second, p,
                    pair.first.width.toFloat(), pair.first.height.toFloat()
                )
                c.restore()
            }
        }
    }
}

// do clip ke beech "+" dabane par khulne wala panel
@Composable
fun TransitionPanel(
    list: List<TlItem>,
    index: Int,
    mediaFolder: File?,
    canvas: String,
    onPick: (String, Long) -> Unit,
    onAll: () -> Unit,
    onClose: () -> Unit
) {
    val a = list.getOrNull(index) ?: return
    val b = list.getOrNull(index + 1) ?: return
    val now = parseTransition(a.clip.transition)
    val chosen = now?.first ?: -1
    var ms by remember(a.clip.id) { mutableStateOf(now?.second ?: 1000L) }
    val window = transitionWindow(a, b, maxOf(0, chosen), 1000L)
    val frames by rememberFrames(mediaFolder, window, canvas, 108)
    val phase by produceState(initialValue = 0f) {
        var first = -1L
        while (true) {
            withFrameMillis { time ->
                if (first < 0L) first = time
                value = (((time - first) % 1800L) / 1300f).coerceAtMost(1f)
            }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Transitions (" + transitionNames.size + ")",
                color = Color.White,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f)
            )
            Chip("Sab par lagao", false) { onAll() }
            Text(
                "✓",
                color = Color.White,
                fontSize = 22.sp,
                modifier = Modifier.clickable { onClose() }.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
        Text(
            "Samay: " + String.format("%.1f", ms / 1000f) + " s",
            color = Color.White,
            fontSize = 12.sp
        )
        Slider(
            value = ms.toFloat(),
            onValueChange = { ms = (it / 100f).roundToInt() * 100L },
            valueRange = 300f..3000f,
            onValueChangeFinished = {
                if (chosen >= 0) onPick(chosen.toString() + ":" + ms, ms)
            },
            colors = SliderDefaults.colors(thumbColor = Theme.accent, activeTrackColor = Theme.accent)
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxWidth().height(250.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(transitionNames.size + 1) { cell ->
                // 0 = NONE
                val t = cell - 1
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable {
                        if (t < 0) onPick("", 0L) else onPick(t.toString() + ":" + ms, ms)
                    }
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .background(Color.Black)
                            .border(2.dp, if (chosen == t) Theme.accent else Color.Transparent)
                            .padding(3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val pair = frames
                        if (t < 0) {
                            Text("⊘", color = Color.White, fontSize = 30.sp)
                        } else if (pair != null) {
                            Canvas(Modifier.fillMaxSize()) {
                                val step = phase
                                drawIntoCanvas { target ->
                                    val c = target.nativeCanvas
                                    val w = pair.first.width.toFloat()
                                    val h = pair.first.height.toFloat()
                                    val k = minOf(size.width / w, size.height / h)
                                    c.save()
                                    c.translate((size.width - w * k) / 2f, (size.height - h * k) / 2f)
                                    c.scale(k, k)
                                    drawTransition(c, t, pair.first, pair.second, step, w, h)
                                    c.restore()
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (t < 0) "NONE" else transitionNames[t],
                        color = Color.White,
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
