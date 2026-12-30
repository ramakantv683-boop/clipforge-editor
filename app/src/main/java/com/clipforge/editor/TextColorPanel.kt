package com.clipforge.editor

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

private val panelTeal = Color(0xFF4FD8C4)
private val panelGrey = Color(0xFF8E8E93)
private val panelBack = Color(0xFF262626)
private val panelBox = Color(0xFF515151)
private val panelChip = Color(0xFF3A3A3C)

private val panelColors = listOf(
    0xFFFFFFFF, 0xFFCCCCCC, 0xFF999999, 0xFF666666, 0xFF000000, 0xFFFFCDD2, 0xFFFF8A80,
    0xFFFF5252, 0xFFFF1744, 0xFFB71C1C, 0xFFFFE0B2, 0xFFFFD180, 0xFFFF8F3F, 0xFFFF6D00,
    0xFFFFEA00, 0xFFFFD600, 0xFFB9F6CA, 0xFF00E676, 0xFF00897B, 0xFF80D8FF, 0xFF2979FF,
    0xFF1A237E, 0xFFD1C4E9, 0xFF7C4DFF, 0xFFF48FB1, 0xFFF50057, 0xFF8D6E63, 0xFF4E342E
).map { it.toInt() }

private val panelTabs = listOf("TEXT", "BORDER", "SHADOW", "GLOW", "LABEL", "OPACITY")

private fun Overlay.withLook(f: (TextLook) -> TextLook): Overlay = copy(look = f(parseLook(look)).save())

// tab ke hisaab se rang lagana (0 = hata do)
private fun applyColor(o: Overlay, tab: String, c: Int): Overlay {
    if (tab == "TEXT") return if (c == 0) o else o.copy(color = c)
    return o.withLook { l ->
        when (tab) {
            "BORDER" -> l.copy(bc = c, bw = if (c == 0) 0 else if (l.bw == 0) 40 else l.bw)
            "GLOW" -> l.copy(gc = c, gw = if (c == 0) 0 else if (l.gw == 0) 40 else l.gw)
            "LABEL" -> l.copy(lc = c, la = if (c == 0) 0 else if (l.la == 0) 100 else l.la)
            "SHADOW" -> if (c != 0 && l.sx == 50 && l.sy == 50) l.copy(sc = c, sx = 62, sy = 62) else l.copy(sc = c)
            else -> l
        }
    }
}

private fun colorOf(o: Overlay, l: TextLook, tab: String): Int = when (tab) {
    "TEXT" -> o.color
    "BORDER" -> l.bc
    "SHADOW" -> l.sc
    "GLOW" -> l.gc
    "LABEL" -> l.lc
    else -> 0
}

// ---------- rang wala panel ----------

@Composable
fun TextColorPanel(chosen: Overlay, tab: String, onTab: (String) -> Unit, change: ((Overlay) -> Overlay) -> Unit) {
    val context = LocalContext.current
    val look = parseLook(chosen.look)
    var custom by remember(tab) { mutableStateOf(false) }
    var shot by remember { mutableStateOf<Bitmap?>(null) }

    Column(Modifier.fillMaxWidth().height(290.dp).background(panelBack).verticalScroll(rememberScrollState())) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            for (name in panelTabs) {
                Text(
                    name,
                    color = if (name == tab) Color.White else panelGrey,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clickable { onTab(name) }.padding(horizontal = 10.dp, vertical = 12.dp)
                )
            }
        }

        if (tab == "OPACITY") {
            Ruler((chosen.opacity * 100f).roundToInt()) { v -> change { it.copy(opacity = v / 100f) } }
        } else {
            val current = colorOf(chosen, look, tab)
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, bottom = 8.dp)) {
                if (tab != "TEXT") {
                    SquareButton("⊘", current == 0) { change { applyColor(it, tab, 0) } }
                }
                SquareButton("💧", shot != null) {
                    captureScreen(context) { bmp ->
                        if (bmp == null) Toast.makeText(context, "Screen se rang nahi le paaye", Toast.LENGTH_SHORT).show()
                        else shot = bmp
                    }
                }
                Box(
                    Modifier
                        .padding(end = 8.dp)
                        .size(36.dp, 44.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            Brush.sweepGradient(
                                listOf(Color.Yellow, Color.Green, Color.Blue, Color.Magenta, Color.Red, Color.Yellow)
                            )
                        )
                        .then(if (custom) Modifier.border(3.dp, panelTeal, RoundedCornerShape(6.dp)) else Modifier)
                        .clickable { custom = !custom }
                )
                LazyRow(Modifier.weight(1f)) {
                    items(panelColors) { c ->
                        Box(
                            Modifier
                                .size(30.dp, 44.dp)
                                .background(Color(c))
                                .then(if (c == current) Modifier.border(3.dp, panelTeal) else Modifier)
                                .clickable { change { applyColor(it, tab, c) } }
                        )
                    }
                }
            }
            if (custom) {
                ColorField { c -> change { applyColor(it, tab, c) } }
            }
            when (tab) {
                "BORDER" -> Ruler(look.bw) { v -> change { o -> o.withLook { it.copy(bw = v) } } }
                "GLOW" -> Ruler(look.gw) { v -> change { o -> o.withLook { it.copy(gw = v) } } }
                "LABEL" -> Ruler(look.la) { v -> change { o -> o.withLook { it.copy(la = v) } } }
                "SHADOW" -> {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        ShadowSlider("X", look.sx, false, Modifier.weight(1f)) { v -> change { o -> o.withLook { it.copy(sx = v) } } }
                        ShadowSlider("Y", look.sy, false, Modifier.weight(1f)) { v -> change { o -> o.withLook { it.copy(sy = v) } } }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        ShadowSlider("💧", look.sb, true, Modifier.weight(1f)) { v -> change { o -> o.withLook { it.copy(sb = v) } } }
                        ShadowSlider("▦", look.sa, true, Modifier.weight(1f)) { v -> change { o -> o.withLook { it.copy(sa = v) } } }
                    }
                }
                "TEXT" -> Presets(chosen, change)
            }
        }
    }

    val picture = shot
    if (picture != null) {
        PickFromScreen(picture, { shot = null }) { c ->
            shot = null
            change { applyColor(it, tab, c) }
        }
    }
}

@Composable
private fun SquareButton(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(end = 8.dp)
            .size(36.dp, 44.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(panelBox)
            .then(if (on) Modifier.border(3.dp, panelTeal, RoundedCornerShape(6.dp)) else Modifier)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontSize = 18.sp)
    }
}

// khinchne wali patti, 0 se 100
@Composable
private fun Ruler(value: Int, onChange: (Int) -> Unit) {
    val now by rememberUpdatedState(value)
    val send by rememberUpdatedState(onChange)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(value.toString() + "%", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(52.dp))
        Canvas(
            Modifier
                .weight(1f)
                .height(40.dp)
                .pointerInput(Unit) {
                    var from = 0
                    var moved = 0f
                    var last = 0
                    detectHorizontalDragGestures(
                        onDragStart = {
                            from = now
                            last = now
                            moved = 0f
                            TextDrag.start()
                        },
                        onDragEnd = { TextDrag.end() },
                        onDragCancel = { TextDrag.end() }
                    ) { touch, dx ->
                        touch.consume()
                        moved += dx
                        val v = (from - moved / (3.dp.toPx())).roundToInt().coerceIn(0, 100)
                        if (v != last) {
                            last = v
                            send(v)
                        }
                    }
                }
        ) {
            val gap = 8.dp.toPx()
            for (n in -30..30) {
                if (n == 0) continue
                val alpha = 1f - abs(n * gap) / (size.width / 2f)
                if (alpha <= 0f) continue
                drawRect(
                    Color.White.copy(alpha = alpha),
                    Offset(size.width / 2f + n * gap, 9.dp.toPx()),
                    Size(2.dp.toPx(), 22.dp.toPx())
                )
            }
            drawRect(panelTeal, Offset(size.width / 2f - 1.5.dp.toPx(), 2.dp.toPx()), Size(3.dp.toPx(), 36.dp.toPx()))
        }
    }
}

@Composable
private fun PanelSlider(value: Float, range: ClosedFloatingPointRange<Float>, modifier: Modifier, onChange: (Float) -> Unit) {
    Slider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = {
            TextDrag.start()
            onChange(it)
        },
        valueRange = range,
        onValueChangeFinished = { TextDrag.end() },
        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White),
        modifier = modifier
    )
}

@Composable
private fun ShadowSlider(icon: String, value: Int, show: Boolean, modifier: Modifier, onChange: (Int) -> Unit) {
    Row(modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)).background(panelBox),
            contentAlignment = Alignment.Center
        ) {
            Text(icon, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        }
        PanelSlider(value.toFloat(), 0f..100f, Modifier.weight(1f).padding(start = 6.dp)) {
            if (it.roundToInt() != value) onChange(it.roundToInt())
        }
        if (show) Text(value.toString() + "%", color = Color.White, fontSize = 11.sp, modifier = Modifier.width(32.dp))
    }
}

// apna rang: aade mein rang, upar safed, neeche kala
@Composable
private fun ColorField(onPick: (Int) -> Unit) {
    val send by rememberUpdatedState(onPick)
    val hues = remember {
        (0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf((it * 60 % 360).toFloat(), 1f, 1f))) }
    }
    Canvas(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .height(90.dp)
            .clip(RoundedCornerShape(6.dp))
            .pointerInput(Unit) {
                fun take(p: Offset) {
                    val fx = (p.x / size.width).coerceIn(0f, 1f)
                    val fy = (p.y / size.height).coerceIn(0f, 1f)
                    val base = android.graphics.Color.HSVToColor(floatArrayOf(fx * 359f, 1f, 1f))
                    val other = if (fy < 0.5f) -1 else 0xFF000000.toInt()
                    val part = abs(fy - 0.5f) * 2f
                    fun mix(shift: Int): Int {
                        val a = (base shr shift) and 255
                        val b = (other shr shift) and 255
                        return (a + (b - a) * part).roundToInt()
                    }
                    send(android.graphics.Color.rgb(mix(16), mix(8), mix(0)))
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    TextDrag.start()
                    take(down.position)
                    while (true) {
                        val event = awaitPointerEvent()
                        val touch = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!touch.pressed) break
                        touch.consume()
                        take(touch.position)
                    }
                    TextDrag.end()
                }
            }
    ) {
        drawRect(Brush.horizontalGradient(hues))
        drawRect(Brush.verticalGradient(0f to Color.White, 0.5f to Color.Transparent, 1f to Color.Transparent))
        drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.5f to Color.Transparent, 1f to Color.Black))
    }
}

// ---------- tayaar style ----------

private class Preset(val color: Int, val bc: Int, val bw: Int, val lc: Int, val la: Int)

private val presets = listOf(
    Preset(-1, 0, 0, 0, 0),
    Preset(0xFF000000.toInt(), 0, 0, -1, 100),
    Preset(-1, 0, 0, 0xFF000000.toInt(), 100),
    Preset(0xFFFFD600.toInt(), 0xFF000000.toInt(), 60, 0, 0),
    Preset(0xFF000000.toInt(), 0, 0, 0xFFFFEA00.toInt(), 100),
    Preset(-1, 0, 0, 0xFFFF1744.toInt(), 100),
    Preset(0xFF7C4DFF.toInt(), 0, 0, 0xFF999999.toInt(), 100)
)

private fun stylePrefs(context: Context) = context.getSharedPreferences("textlook", Context.MODE_PRIVATE)

private fun readSaved(context: Context): Preset? {
    val p = stylePrefs(context).getString("saved", null)?.split(",")?.mapNotNull { it.toIntOrNull() } ?: return null
    return if (p.size == 5) Preset(p[0], p[1], p[2], p[3], p[4]) else null
}

@Composable
private fun Presets(chosen: Overlay, change: ((Overlay) -> Overlay) -> Unit) {
    val context = LocalContext.current
    var saved by remember { mutableStateOf(readSaved(context)) }

    fun use(p: Preset) {
        change { o ->
            o.withLook { it.copy(bc = p.bc, bw = p.bw, lc = p.lc, la = p.la) }.copy(color = p.color, fx = 0)
        }
    }

    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "+",
            color = Color.White,
            fontSize = 22.sp,
            modifier = Modifier.clickable {
                val l = parseLook(chosen.look)
                val text = listOf(chosen.color, l.bc, l.bw, l.lc, l.la).joinToString(",")
                stylePrefs(context).edit().putString("saved", text).apply()
                saved = readSaved(context)
                Toast.makeText(context, "Style save ho gaya", Toast.LENGTH_SHORT).show()
            }.padding(horizontal = 8.dp)
        )
        for (p in presets) PresetChip(p) { use(p) }
        saved?.let { p -> PresetChip(p) { use(p) } }
    }
}

@Composable
private fun PresetChip(p: Preset, onClick: () -> Unit) {
    Box(
        Modifier
            .size(46.dp, 32.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (p.la > 0 && p.lc != 0) Color(p.lc) else Color(0xFF444444))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        val label = if (p.lc != 0 || p.bc != 0) "Aa" else "⊘"
        if (p.bc != 0) {
            Text(
                label,
                style = TextStyle(color = Color(p.bc), drawStyle = Stroke(width = 6f)),
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Text(label, color = Color(p.color), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
    }
}

// ---------- screen se rang uthana ----------

private fun findActivity(context: Context): Activity? {
    var c: Context? = context
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private fun captureScreen(context: Context, done: (Bitmap?) -> Unit) {
    val window = findActivity(context)?.window
    val view = window?.decorView
    if (window == null || view == null || view.width <= 0 || view.height <= 0) {
        done(null)
        return
    }
    try {
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        PixelCopy.request(
            window, bmp,
            { result -> done(if (result == PixelCopy.SUCCESS) bmp else null) },
            Handler(Looper.getMainLooper())
        )
    } catch (e: Exception) {
        done(null)
    }
}

@Composable
private fun PickFromScreen(picture: Bitmap, onClose: () -> Unit, onPick: (Int) -> Unit) {
    val image = remember(picture) { picture.asImageBitmap() }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Image(
                image,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().pointerInput(picture) {
                    detectTapGestures { p ->
                        val s = min(size.width.toFloat() / picture.width, size.height.toFloat() / picture.height)
                        val x = ((p.x - (size.width - picture.width * s) / 2f) / s).toInt()
                        val y = ((p.y - (size.height - picture.height * s) / 2f) / s).toInt()
                        if (x in 0 until picture.width && y in 0 until picture.height) {
                            onPick(picture.getPixel(x, y) or 0xFF000000.toInt())
                        }
                    }
                }
            )
            Text(
                "Jis rang par tap karoge wahi lagega",
                color = Color.White,
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
                    .background(Color(0xCC000000), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

// ---------- spacing wala panel ----------

@Composable
fun TextSpacePanel(chosen: Overlay, change: ((Overlay) -> Overlay) -> Unit) {
    val look = parseLook(chosen.look)
    var curveOpen by remember(chosen.id) { mutableStateOf(look.curve != 0) }

    Column(Modifier.fillMaxWidth().height(290.dp).background(panelBack).verticalScroll(rememberScrollState())) {
        SpaceRow("Tᴛ", (chosen.size * 200f).roundToInt(), 5f..80f) { v -> change { it.copy(size = v / 200f) } }
        SpaceRow("↕≡", look.line, 0f..100f) { v -> change { o -> o.withLook { it.copy(line = v) } } }
        SpaceRow("A↔", look.letter, 0f..100f) { v -> change { o -> o.withLook { it.copy(letter = v) } } }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StyleButton(listOf("⇤", "↔", "⇥").getOrElse(chosen.align) { "↔" }, false) {
                change { it.copy(align = (it.align + 1) % 3) }
            }
            StyleButton("B", chosen.bold) { change { it.copy(bold = !it.bold) } }
            StyleButton("I", chosen.italic, TextStyle(fontStyle = FontStyle.Italic)) { change { it.copy(italic = !it.italic) } }
            StyleButton("U", look.u, TextStyle(textDecoration = TextDecoration.Underline)) {
                change { o -> o.withLook { it.copy(u = !it.u) } }
            }
            StyleButton("AA", look.caps) { change { o -> o.withLook { it.copy(caps = !it.caps) } } }
            StyleButton("ABC ›", curveOpen) { curveOpen = !curveOpen }
        }
        if (curveOpen) {
            SpaceRow("⌒", look.curve, -100f..100f) { v -> change { o -> o.withLook { it.copy(curve = v) } } }
        }
    }
}

@Composable
private fun SpaceRow(icon: String, value: Int, range: ClosedFloatingPointRange<Float>, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(icon, color = Color.White, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(34.dp))
        PanelSlider(value.toFloat(), range, Modifier.weight(1f)) {
            if (it.roundToInt() != value) onChange(it.roundToInt())
        }
        Text(value.toString(), color = Color.White, fontSize = 13.sp, modifier = Modifier.width(38.dp).padding(start = 8.dp))
    }
}

@Composable
private fun StyleButton(text: String, on: Boolean, style: TextStyle = TextStyle.Default, onClick: () -> Unit) {
    Text(
        text,
        color = if (on) Color.White else Color(0xFFBBBBBB),
        fontSize = 19.sp,
        fontWeight = FontWeight.ExtraBold,
        style = style,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (on) panelChip else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 5.dp)
    )
}
