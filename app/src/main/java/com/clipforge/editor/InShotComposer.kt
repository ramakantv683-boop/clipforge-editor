package com.clipforge.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class TextAnimCtx(
    val animTab: String,
    val animClock: Long,
    val onTextTab: (String) -> Unit,
    val onAnimTab: (String) -> Unit,
    val onAnimRestart: () -> Unit
)

val LocalTextAnim = compositionLocalOf<TextAnimCtx?> { null }

private val composerColors = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFF8E8E93, 0xFFFF3B30, 0xFFFF2D55, 0xFFFF9500,
    0xFFFFCC00, 0xFFFFEB3B, 0xFF34C759, 0xFF00C7BE, 0xFF32ADE6, 0xFF007AFF,
    0xFF5856D6, 0xFFAF52DE, 0xFFFF6FB5, 0xFFA2845E
).map { Color(it) }

@Composable
fun InShotComposer(
    settings: Settings,
    selOv: String?,
    editId: String?,
    onNewText: (String) -> Unit,
    onAddOverlay: (String, Float) -> Unit,
    onUpdateOverlay: (String, (Overlay) -> Overlay) -> Unit,
    onDeleteOverlay: (String) -> Unit,
    onClose: () -> Unit
) {
    val ctx = LocalTextAnim.current
    val start = remember { settings.overlays.firstOrNull { it.id == editId } }
    var text by remember { mutableStateOf(start?.text ?: "") }
    var color by remember { mutableStateOf(if (start != null) Color(start.color) else Color.White) }
    var mode by remember { mutableStateOf("key") }
    // jis text par kaam chal raha hai
    var boundId by remember { mutableStateOf(start?.id) }
    // naya text banne ka intezar: banne se pehle ki id
    var oldIds by remember { mutableStateOf<Set<String>?>(null) }

    val chosen = settings.overlays.firstOrNull { it.id == boundId }

    LaunchedEffect(Unit) { ctx?.onTextTab?.invoke("text") }

    // har akshar turant preview par
    fun type(t: String) {
        text = t
        val id = boundId
        if (id != null) {
            onUpdateOverlay(id) { it.copy(text = t) }
        } else if (oldIds == null && t.isNotBlank()) {
            oldIds = settings.overlays.map { it.id }.toSet()
            onAddOverlay(t, 0.09f)
        }
    }

    LaunchedEffect(settings.overlays) {
        val before = oldIds
        if (before != null) {
            val made = settings.overlays.lastOrNull { it.id !in before }
            if (made != null) {
                oldIds = null
                boundId = made.id
                val t = text
                val c = color.toArgb()
                if (made.text != t || made.color != c) onUpdateOverlay(made.id) { it.copy(text = t, color = c) }
            }
        } else if (boundId != null && settings.overlays.none { it.id == boundId }) {
            // preview ke cross se hata diya
            boundId = null
            text = ""
        }
    }

    fun change(f: (Overlay) -> Overlay) {
        val id = chosen?.id ?: return
        onUpdateOverlay(id, f)
    }

    fun pickColor(c: Color) {
        color = c
        change { it.copy(color = c.toArgb()) }
    }

    fun open(m: String) {
        if (m == "anim") {
            ctx?.onTextTab?.invoke("anim")
        } else {
            ctx?.onTextTab?.invoke("text")
        }
        mode = m
    }

    fun finish() {
        ctx?.onTextTab?.invoke("text")
        onNewText("")
        onClose()
    }

    // ✓ : jo dikh raha hai wahi pakka
    fun done() {
        val id = boundId
        if (id != null && text.isBlank()) onDeleteOverlay(id)
        finish()
    }

    // ✕ : naya text hatao, purane ka likha wapas
    fun cancel() {
        val id = boundId
        if (id != null) {
            if (start == null) {
                onDeleteOverlay(id)
            } else if (chosen != null && chosen.text != start.text) {
                onUpdateOverlay(id) { it.copy(text = start.text) }
            }
        }
        finish()
    }

    Column(Modifier.fillMaxWidth()) {
        if (mode == "key" || mode == "color") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF262626))
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = text,
                    onValueChange = { type(it) },
                    textStyle = TextStyle(color = color, fontSize = 15.sp),
                    cursorBrush = SolidColor(Color(0xFF2ECC71)),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (text.isEmpty()) {
                            Text("Text", color = Color(0xFF8E8E93), fontSize = 15.sp)
                        }
                        inner()
                    }
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF8E8E93))
                        .clickable { type("") },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✕", color = Color(0xFF141414), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF1A1A1A))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("✕", color = Color.White, fontSize = 18.sp, modifier = Modifier.clickable { cancel() })

            Box(
                Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (mode == "key") Color(0xFF3A3A3C) else Color.Transparent)
                    .clickable { open("key") }
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            ) {
                Text("⌨", color = Color.White, fontSize = 14.sp)
            }

            Text(
                "A",
                color = if (mode == "style") Color(0xFFFFEB3B) else Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { open("style") }.padding(horizontal = 6.dp)
            )

            Text(
                "✨",
                color = if (mode == "anim") Color(0xFFFFEB3B) else Color.White,
                fontSize = 16.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (mode == "anim") Color(0xFF3A3A3C) else Color.Transparent)
                    .clickable { open("anim") }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )

            Box(Modifier.size(22.dp).clip(CircleShape).clickable { open("color") }) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            center = Offset(size.width / 2f, size.height / 2f),
                            colors = listOf(
                                Color(0xFFFF2D55), Color(0xFFFFCC00), Color(0xFF34C759),
                                Color(0xFF007AFF), Color(0xFFAF52DE), Color(0xFFFF2D55)
                            )
                        )
                    )
                }
            }

            Text(
                "Aa",
                color = if (mode == "font") Color(0xFFFFEB3B) else Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { open("font") }
            )

            Canvas(Modifier.size(20.dp).clickable { open("align") }) {
                val w = size.width
                val h = size.height
                drawLine(Color.White, Offset(w * 0.2f, h * 0.28f), Offset(w * 0.8f, h * 0.28f), 2f, StrokeCap.Round)
                drawLine(Color.White, Offset(w * 0.2f, h * 0.5f), Offset(w * 0.6f, h * 0.5f), 2f, StrokeCap.Round)
                drawLine(Color.White, Offset(w * 0.2f, h * 0.72f), Offset(w * 0.72f, h * 0.72f), 2f, StrokeCap.Round)
            }

            Canvas(Modifier.size(20.dp).clickable { open("opacity") }) {
                drawCircle(Color.White, radius = size.minDimension * 0.36f, center = Offset(size.width * 0.42f, size.height * 0.55f))
                drawCircle(Color(0xFF8E8E93), radius = size.minDimension * 0.32f, center = Offset(size.width * 0.62f, size.height * 0.42f))
            }

            Text(
                "✓",
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { done() }
            )
        }

        if (mode == "color") {
            LazyRow(
                Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(composerColors) { c ->
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(c)
                            .border(if (c == color) 3.dp else 1.dp, Color(0xFF2ECC71), CircleShape)
                            .clickable { pickColor(c) }
                    )
                }
            }
            TextHueSlider { pickColor(it) }
        } else if (mode != "key") {
            if (chosen == null || (mode == "anim" && ctx == null)) {
                Text(
                    "Pehle ⌨ dabake text likho",
                    color = Color(0xFF8E8E93),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(16.dp)
                )
            } else if (mode == "style") {
                TextStylePanel(chosen) { change(it) }
            } else if (mode == "font") {
                TextFontPanel(chosen) { change(it) }
            } else if (mode == "align") {
                TextAlignPanel(chosen) { change(it) }
            } else if (mode == "opacity") {
                TextOpacityPanel(chosen) { change(it) }
            } else if (ctx != null) {
                ComposerAnimations(chosen, ctx, onUpdateOverlay)
            }
        }
    }
}

@Composable
private fun ComposerAnimations(
    chosen: Overlay,
    ctx: TextAnimCtx,
    onUpdateOverlay: (String, (Overlay) -> Overlay) -> Unit
) {
    val tab = ctx.animTab
    val presets = when (tab) {
        "in" -> inPresets
        "out" -> outPresets
        else -> loopPresets
    }
    val currentId = when (tab) {
        "in" -> chosen.animIn
        "out" -> chosen.animOut
        else -> chosen.animLoop
    }
    fun pick(id: String) {
        onUpdateOverlay(chosen.id) { o ->
            when (tab) {
                "in" -> o.copy(animIn = id)
                "out" -> o.copy(animOut = id)
                else -> o.copy(animLoop = id)
            }
        }
        ctx.onAnimRestart()
    }
    var speed by remember(chosen.id, chosen.animSpeed) { mutableStateOf(chosen.animSpeed.toFloat()) }
    val level = Math.round(speed)
    val groups = remember(tab) { presets.groupBy { it.category } }

    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("IN", tab == "in") { ctx.onAnimTab("in") }
            Chip("OUT", tab == "out") { ctx.onAnimTab("out") }
            Chip("LOOP", tab == "loop") { ctx.onAnimTab("loop") }
        }
        Text(
            "Speed " + level + " / 10  •  " + animTotalCount + " animations",
            color = Color(0xFF8E8E93),
            fontSize = 11.sp
        )
        Slider(
            value = speed,
            onValueChange = { speed = it },
            valueRange = 0f..10f,
            steps = 9,
            onValueChangeFinished = {
                onUpdateOverlay(chosen.id) { it.copy(animSpeed = Math.round(speed)) }
                ctx.onAnimRestart()
            },
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF2ECC71),
                activeTrackColor = Color(0xFF2ECC71)
            )
        )
        LazyColumn(
            Modifier.fillMaxWidth().height(220.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item(key = "none") {
                Chip("None", currentId.isEmpty()) { pick("") }
            }
            for ((category, list) in groups) {
                item(key = "h:" + category) {
                    Text(category.uppercase(), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                items(list.chunked(3), key = { r -> r[0].id }) { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (p in r) {
                            AnimCard(p, tab, p.id == currentId, ctx.animClock) { pick(p.id) }
                        }
                    }
                }
            }
        }
    }
}
