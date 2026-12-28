package com.clipforge.editor

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val studioAccent = Color(0xFF1DE9B6)
private val studioGrey = Color(0xFF8E8E93)

@Composable
private fun SmallChip(text: String, on: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (on) Color.Black else Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (on) studioAccent else Color(0xFF2C2C2E))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

// ---------- A : style ----------

@Composable
fun TextStylePanel(chosen: Overlay, change: ((Overlay) -> Overlay) -> Unit) {
    var effect by remember(chosen.id) { mutableStateOf(chosen.fx) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SmallChip("B Bold", chosen.bold) { change { it.copy(bold = !it.bold) } }
            SmallChip("I Italic", chosen.italic) { change { it.copy(italic = !it.italic) } }
            Text("1600 style", color = studioGrey, fontSize = 11.sp)
        }
        LazyRow(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(textEffects.size) { i ->
                SmallChip(textEffects[i], i == effect) {
                    effect = i
                    change { it.copy(fx = i) }
                }
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth().height(210.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items((0 until textPalette.size).chunked(4)) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (n in row) {
                        val pair = textPalette[n]
                        val picked = chosen.fx == effect && chosen.color == pair.first && chosen.color2 == pair.second
                        Swatch(
                            effect, pair.first, pair.second,
                            Modifier
                                .weight(1f)
                                .height(52.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF3A3A3C))
                                .then(
                                    if (picked) Modifier.border(2.dp, studioAccent, RoundedCornerShape(8.dp))
                                    else Modifier
                                )
                                .clickable {
                                    change { it.copy(fx = effect, color = pair.first, color2 = pair.second) }
                                }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Swatch(effect: Int, a: Int, b: Int, modifier: Modifier) {
    val image = remember(effect, a, b) {
        val sample = Overlay(
            id = "swatch", text = "अ A", color = a, size = 0.1f, x = 0f, y = 0f, fx = effect, color2 = b
        )
        buildTextArt(sample, 60f, false).pieces[0].bitmap.asImageBitmap()
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Image(image, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
    }
}

// ---------- Aa : font ----------

private class FontRowItem(val key: String, val label: String, val sample: String)

// panel band karke kholne par wahi tab rahe
private var lastTab = "en"
private var lastFilter = "all"

private fun favPrefs(context: Context) = context.getSharedPreferences("textfonts", Context.MODE_PRIVATE)

private fun familyRows(list: List<FontInfo>, hindi: Boolean): List<FontRowItem> {
    fun row(f: FontInfo, face: String): FontRowItem {
        val label = if (face == f.faces[0] && face == "400") f.name else f.name + " · " + faceLabel(face)
        return FontRowItem(fontKey(f.name, face), label, if (hindi) "नमस्ते " + label else label)
    }
    val out = ArrayList<FontRowItem>()
    for (f in list) out.add(row(f, f.faces[0]))
    for (f in list) for (i in 1 until f.faces.size) out.add(row(f, f.faces[i]))
    return out
}

private fun keyRow(key: String, byName: Map<String, FontInfo>): FontRowItem {
    if (key.startsWith("m:")) {
        val name = key.removePrefix("m:my_")
        return FontRowItem(key, name, name)
    }
    val parts = key.split(":")
    val f = byName[parts.getOrElse(1) { "" }]
    val face = parts.getOrElse(2) { "400" }
    val name = parts.getOrElse(1) { "" }
    val label = if (face == "400") name else name + " · " + faceLabel(face)
    return FontRowItem(key, label, if (f?.hindi == true) "नमस्ते " + label else label)
}

@Composable
fun TextFontPanel(chosen: Overlay, change: ((Overlay) -> Overlay) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val all = remember { FontStore.all(context) }
    val byName = remember { all.associateBy { it.name } }
    var tab by remember { mutableStateOf(lastTab) }
    var filter by remember { mutableStateOf(lastFilter) }
    var query by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf("") }
    var favs by remember { mutableStateOf(favPrefs(context).getStringSet("fav", emptySet())!!.toSet()) }
    val version = FontStore.version

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val key = FontStore.addOwn(context, uri)
            if (key == null) {
                toast("Sirf .ttf ya .otf font file chuno")
            } else {
                tab = "my"
                lastTab = "my"
                change { it.copy(font = key) }
            }
        }
    }

    val englishCount = remember { all.filter { it.latin }.sumOf { it.faces.size } }
    val hindiCount = remember { all.count { it.hindi } }
    val own = remember(version) { FontStore.ownFonts(context) }

    val base = remember(tab, filter, favs, version) {
        when (tab) {
            "fav" -> favs.map { keyRow(it, byName) }.sortedBy { it.label }
            "my" -> own.map { keyRow(it, byName) }
            "hi" -> familyRows(all.filter { it.hindi }, true)
            else -> familyRows(
                all.filter {
                    it.latin && when (filter) {
                        "stylish" -> it.cat == "d" || it.cat == "h"
                        "hand" -> it.cat == "h"
                        "display" -> it.cat == "d"
                        "serif" -> it.cat == "s"
                        "simple" -> it.cat == "n"
                        else -> true
                    }
                },
                false
            )
        }
    }
    val rows = remember(base, query) {
        if (query.isBlank()) base else base.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }

    fun pick(key: String) {
        if (!key.startsWith("g:") || FontStore.fileFor(context, key).isFile) {
            change { it.copy(font = key) }
            return
        }
        if (busy.isNotEmpty()) return
        busy = key
        scope.launch {
            val ok = withContext(Dispatchers.IO) { FontStore.download(context, key) }
            busy = ""
            if (ok) {
                FontStore.version++
                change { it.copy(font = key) }
            } else {
                toast("Font download nahi hua, internet check karo")
            }
        }
    }

    fun star(key: String) {
        val next = if (key in favs) favs - key else favs + key
        favs = next
        favPrefs(context).edit().putStringSet("fav", next).apply()
    }

    fun openTab(t: String) {
        tab = t
        lastTab = t
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { SmallChip("★ Favorite (" + favs.size + ")", tab == "fav") { openTab("fav") } }
            item { SmallChip("English (" + englishCount + ")", tab == "en") { openTab("en") } }
            item { SmallChip("Hindi (" + hindiCount + ")", tab == "hi") { openTab("hi") } }
            item { SmallChip("Mere font (" + own.size + ")", tab == "my") { openTab("my") } }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF262626))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                if (query.isEmpty()) Text("Font search karo", color = studioGrey, fontSize = 13.sp)
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                    cursorBrush = SolidColor(studioAccent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            SmallChip("+ Add font", false) { picker.launch("*/*") }
        }
        if (tab == "en") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val names = listOf(
                    "all" to "Sab", "stylish" to "Stylish", "hand" to "Handwriting",
                    "display" to "Display", "serif" to "Serif", "simple" to "Simple"
                )
                items(names) { n ->
                    SmallChip(n.second, filter == n.first) {
                        filter = n.first
                        lastFilter = n.first
                    }
                }
            }
        }
        LazyColumn(Modifier.fillMaxWidth().height(210.dp)) {
            if (tab != "fav" && query.isBlank()) {
                item {
                    Text(
                        "Default",
                        color = if (chosen.font.isEmpty()) studioAccent else Color.White,
                        fontSize = 15.sp,
                        modifier = Modifier.fillMaxWidth().clickable { change { it.copy(font = "") } }.padding(12.dp)
                    )
                }
            }
            if (rows.isEmpty()) {
                item {
                    Text(
                        if (tab == "fav") "☆ dabao to font yahan aayega"
                        else if (tab == "my") "\"+ Add font\" se apna font jodo"
                        else "Koi font nahi mila",
                        color = studioGrey,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            items(rows, key = { it.key }) { item ->
                FontRow(
                    item,
                    selected = chosen.font == item.key,
                    fav = item.key in favs,
                    loading = busy == item.key,
                    onPick = { pick(item.key) },
                    onStar = { star(item.key) }
                )
            }
        }
    }
}

@Composable
private fun FontRow(
    item: FontRowItem,
    selected: Boolean,
    fav: Boolean,
    loading: Boolean,
    onPick: () -> Unit,
    onStar: () -> Unit
) {
    val context = LocalContext.current
    var face by remember(item.key, FontStore.version) { mutableStateOf(FontStore.preview(context, item.key)) }

    // dikhne wale font ka naam usi font mein
    LaunchedEffect(item.key) {
        if (face == null) {
            val ok = withContext(Dispatchers.IO) { FontStore.download(context, item.key, item.sample) }
            if (ok) face = FontStore.preview(context, item.key)
        }
    }

    Row(Modifier.fillMaxWidth().clickable { onPick() }, verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.Canvas(Modifier.weight(1f).height(40.dp)) {
            drawIntoCanvas { c ->
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                p.typeface = face ?: Typeface.DEFAULT
                p.textAlign = Paint.Align.CENTER
                p.color = (if (selected) studioAccent else Color.White).toArgb()
                p.textSize = 19.sp.toPx()
                val wide = p.measureText(item.sample)
                if (wide > size.width) p.textSize = p.textSize * size.width / wide
                c.nativeCanvas.drawText(item.sample, size.width / 2f, size.height / 2f - (p.descent() + p.ascent()) / 2f, p)
            }
        }
        Text(
            if (loading) "⏳" else if (fav) "★" else "☆",
            color = if (fav) Color(0xFFFFD600) else studioGrey,
            fontSize = 20.sp,
            modifier = Modifier.clickable { onStar() }.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

// ---------- align, halka/gehra, apna rang ----------

@Composable
fun TextAlignPanel(chosen: Overlay, change: ((Overlay) -> Overlay) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
    ) {
        SmallChip("Baayein", chosen.align == 0) { change { it.copy(align = 0) } }
        SmallChip("Beech", chosen.align == 1) { change { it.copy(align = 1) } }
        SmallChip("Daayein", chosen.align == 2) { change { it.copy(align = 2) } }
    }
}

@Composable
fun TextOpacityPanel(chosen: Overlay, change: ((Overlay) -> Overlay) -> Unit) {
    var value by remember(chosen.id, chosen.opacity) { mutableStateOf(chosen.opacity) }
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text("Halka / gehra  " + (value * 100f).toInt() + "%", color = Color.White, fontSize = 13.sp)
        Slider(
            value = value,
            onValueChange = { value = it },
            valueRange = 0.1f..1f,
            onValueChangeFinished = { change { it.copy(opacity = value) } },
            colors = SliderDefaults.colors(thumbColor = studioAccent, activeTrackColor = studioAccent)
        )
    }
}

// rang ki patti: jahan chhodo wahi rang
@Composable
fun TextHueSlider(onPick: (Color) -> Unit) {
    var hue by remember { mutableStateOf(0f) }
    fun make(h: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, 0.85f, 1f)))
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text("Apna rang chuno", color = studioGrey, fontSize = 12.sp)
        Slider(
            value = hue,
            onValueChange = { hue = it },
            valueRange = 0f..359f,
            onValueChangeFinished = { onPick(make(hue)) },
            colors = SliderDefaults.colors(thumbColor = make(hue), activeTrackColor = make(hue))
        )
    }
}
