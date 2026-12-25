package com.clipforge.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

// Every element is drawn by code on a 100 x 100 area, then saved as a transparent PNG.
class Element(
    val id: String,
    val name: String,
    val category: String,
    val keywords: String,
    val draw: (Canvas) -> Unit
)

private const val GOLD = 0xFFE8B84B.toInt()
private const val DARK_GOLD = 0xFFB8860B.toInt()
private const val RED = 0xFFD62839.toInt()
private const val PINK = 0xFFFF6F91.toInt()
private const val ORANGE = 0xFFFF9F1C.toInt()
private const val YELLOW = 0xFFFFD23F.toInt()
private const val GREEN = 0xFF2E8B57.toInt()
private const val BLUE = 0xFF3A86FF.toInt()
private const val PURPLE = 0xFF8338EC.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()

private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }

private fun line(c: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = c
    style = Paint.Style.STROKE
    strokeWidth = width
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
}

private fun Canvas.dot(x: Float, y: Float, r: Float, c: Int) = drawCircle(x, y, r, fill(c))

private fun polar(cx: Float, cy: Float, r: Float, deg: Float): Pair<Float, Float> {
    val a = Math.toRadians(deg.toDouble())
    return Pair(cx + r * cos(a).toFloat(), cy + r * sin(a).toFloat())
}

private fun Canvas.petals(cx: Float, cy: Float, n: Int, len: Float, wide: Float, c: Int) {
    for (i in 0 until n) {
        save()
        rotate(360f * i / n, cx, cy)
        drawOval(RectF(cx - wide / 2, cy - len, cx + wide / 2, cy), fill(c))
        restore()
    }
}

private fun Canvas.marigold(cx: Float, cy: Float, r: Float, c: Int) {
    petals(cx, cy, 14, r, r * 0.5f, c)
    petals(cx, cy, 10, r * 0.7f, r * 0.45f, YELLOW)
    dot(cx, cy, r * 0.3f, c)
}

private fun Canvas.leaf(cx: Float, cy: Float, deg: Float, len: Float) {
    save()
    rotate(deg, cx, cy)
    val p = Path()
    p.moveTo(cx, cy)
    p.quadTo(cx + len * 0.4f, cy + len * 0.4f, cx, cy + len)
    p.quadTo(cx - len * 0.4f, cy + len * 0.4f, cx, cy)
    drawPath(p, fill(GREEN))
    restore()
}

private fun heartPath(cx: Float, cy: Float, s: Float): Path {
    val p = Path()
    p.moveTo(cx, cy + s * 0.45f)
    p.cubicTo(cx - s * 0.75f, cy - s * 0.05f, cx - s * 0.4f, cy - s * 0.65f, cx, cy - s * 0.2f)
    p.cubicTo(cx + s * 0.4f, cy - s * 0.65f, cx + s * 0.75f, cy - s * 0.05f, cx, cy + s * 0.45f)
    p.close()
    return p
}

private fun starPath(cx: Float, cy: Float, outer: Float, inner: Float, points: Int): Path {
    val p = Path()
    for (i in 0 until points * 2) {
        val (x, y) = polar(cx, cy, if (i % 2 == 0) outer else inner, -90f + 180f * i / points)
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    return p
}

private fun Canvas.balloon(cx: Float, cy: Float, r: Float, c: Int) {
    drawLine(cx, cy + r * 1.25f, 50f, 96f, line(WHITE, 0.8f))
    drawOval(RectF(cx - r, cy - r * 1.2f, cx + r, cy + r * 1.2f), fill(c))
    dot(cx - r * 0.35f, cy - r * 0.5f, r * 0.2f, 0x99FFFFFF.toInt())
}

private fun Canvas.words(first: String, second: String, c1: Int, c2: Int) {
    fun row(text: String, y: Float, size: Float, color: Int) {
        val p = fill(color).apply {
            textSize = size
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
            setShadowLayer(1.5f, 0.5f, 0.8f, 0xAA000000.toInt())
        }
        val wide = p.measureText(text)
        if (wide > 94f) p.textSize = size * 94f / wide
        drawText(text, 50f, y, p)
    }
    row(first, 45f, 26f, c1)
    row(second, 72f, 26f, c2)
}

val elementList: List<Element> = listOf(
    // Wedding
    Element("rings", "Rings", "Wedding", "ring anguthi engagement sagai shaadi") { c ->
        c.drawCircle(36f, 58f, 24f, line(GOLD, 6f))
        c.drawCircle(64f, 58f, 24f, line(DARK_GOLD, 6f))
        c.drawPath(starPath(36f, 28f, 10f, 4f, 4), fill(WHITE))
    },
    Element("heart", "Heart", "Wedding", "dil love pyar") { c ->
        c.drawPath(heartPath(50f, 52f, 70f), fill(RED))
    },
    Element("two_hearts", "Two Hearts", "Wedding", "dil love couple jodi") { c ->
        c.drawPath(heartPath(38f, 46f, 52f), fill(RED))
        c.drawPath(heartPath(65f, 62f, 40f), fill(PINK))
    },
    Element("kalash", "Kalash", "Wedding", "pooja puja mangal shubh") { c ->
        for (d in listOf(-70f, -35f, 0f, 35f, 70f)) c.leaf(50f, 42f, 180f + d, 24f)
        c.dot(50f, 27f, 12f, DARK_GOLD)
        c.drawOval(RectF(22f, 45f, 78f, 90f), fill(GOLD))
        c.drawRoundRect(RectF(34f, 38f, 66f, 50f), 4f, 4f, fill(DARK_GOLD))
        c.drawLine(24f, 66f, 76f, 66f, line(RED, 5f))
        c.drawRoundRect(RectF(36f, 86f, 64f, 95f), 3f, 3f, fill(DARK_GOLD))
    },
    Element("mandap", "Mandap", "Wedding", "shaadi vivah stage") { c ->
        val roof = Path().apply {
            moveTo(6f, 36f)
            quadTo(30f, 34f, 50f, 8f)
            quadTo(70f, 34f, 94f, 36f)
            close()
        }
        c.drawPath(roof, fill(RED))
        c.dot(50f, 8f, 4f, GOLD)
        for (x in listOf(14f, 32f, 68f, 86f)) c.drawLine(x, 38f, x, 88f, line(GOLD, 4f))
        for (i in 0..8) c.dot(10f + i * 10f, 40f + (i % 2) * 4f, 3.5f, ORANGE)
        c.drawRect(6f, 88f, 94f, 95f, fill(DARK_GOLD))
    },
    Element("shubh_vivah", "Shubh Vivah", "Wedding", "शुभ विवाह shaadi text") { c ->
        c.words("शुभ", "विवाह", GOLD, GOLD)
    },
    Element("save_date", "Save The Date", "Wedding", "invitation nimantran text") { c ->
        c.words("Save The", "Date", WHITE, GOLD)
    },
    Element("invited", "Invitation", "Wedding", "invite nimantran amantran text") { c ->
        c.words("You are", "Invited", WHITE, GOLD)
    },
    // Birthday
    Element("happy_birthday", "Happy Birthday", "Birthday", "janamdin text wish") { c ->
        c.words("Happy", "Birthday", YELLOW, PINK)
    },
    Element("balloons", "Balloons", "Birthday", "balloon gubbare party") { c ->
        c.balloon(28f, 40f, 17f, BLUE)
        c.balloon(72f, 40f, 17f, PURPLE)
        c.balloon(50f, 27f, 19f, RED)
    },
    Element("balloon", "Balloon", "Birthday", "gubbara party") { c ->
        c.balloon(50f, 40f, 28f, PINK)
    },
    Element("cake", "Cake", "Birthday", "kek candle party") { c ->
        c.drawRoundRect(RectF(14f, 62f, 86f, 90f), 6f, 6f, fill(PINK))
        c.drawRoundRect(RectF(26f, 40f, 74f, 62f), 5f, 5f, fill(0xFFFFC2D1.toInt()))
        for (i in 0..5) c.dot(20f + i * 12f, 63f, 5f, WHITE)
        for (x in listOf(38f, 50f, 62f)) {
            c.drawLine(x, 26f, x, 40f, line(BLUE, 4f))
            c.drawOval(RectF(x - 3f, 14f, x + 3f, 25f), fill(ORANGE))
        }
        c.drawRect(8f, 90f, 92f, 95f, fill(GOLD))
    },
    Element("gift", "Gift", "Birthday", "tohfa present box") { c ->
        c.drawRect(20f, 46f, 80f, 92f, fill(PURPLE))
        c.drawRect(15f, 34f, 85f, 48f, fill(0xFF9D5CFF.toInt()))
        c.drawRect(44f, 34f, 56f, 92f, fill(YELLOW))
        c.drawOval(RectF(28f, 16f, 50f, 34f), line(YELLOW, 6f))
        c.drawOval(RectF(50f, 16f, 72f, 34f), line(YELLOW, 6f))
    },
    Element("party_hat", "Party Hat", "Birthday", "cap topi") { c ->
        val p = Path().apply {
            moveTo(50f, 14f)
            lineTo(82f, 86f)
            lineTo(18f, 86f)
            close()
        }
        c.drawPath(p, fill(BLUE))
        c.drawLine(38f, 41f, 62f, 41f, line(YELLOW, 6f))
        c.drawLine(28f, 64f, 72f, 64f, line(PINK, 7f))
        c.dot(50f, 13f, 9f, RED)
        for (i in 0..6) c.dot(20f + i * 10f, 88f, 5f, YELLOW)
    },
    Element("confetti", "Confetti", "Birthday", "party celebration") { c ->
        val colors = listOf(RED, YELLOW, BLUE, PINK, GREEN, PURPLE, ORANGE)
        for (i in 0 until 45) {
            val x = 5f + (i * 37 % 90)
            val y = 5f + (i * 53 % 90)
            c.save()
            c.rotate(i * 47f, x, y)
            c.drawRect(x - 3f, y - 1.3f, x + 3f, y + 1.3f, fill(colors[i % colors.size]))
            c.restore()
        }
    },
    Element("candle", "Candle", "Birthday", "mombatti light") { c ->
        c.drawRoundRect(RectF(40f, 40f, 60f, 92f), 4f, 4f, fill(PINK))
        for (y in listOf(52f, 66f, 80f)) c.drawLine(41f, y + 6f, 59f, y - 4f, line(WHITE, 4f))
        c.drawOval(RectF(40f, 8f, 60f, 38f), fill(ORANGE))
        c.drawOval(RectF(45f, 20f, 55f, 36f), fill(YELLOW))
    },
    // Decoration
    Element("toran", "Toran", "Decoration", "bandhanwar door flower mala wedding") { c ->
        c.drawLine(2f, 22f, 98f, 22f, line(DARK_GOLD, 2.5f))
        for (i in 0..5) {
            val x = 10f + i * 16f
            c.leaf(x + 8f, 23f, 0f, 30f)
            c.marigold(x, 24f, 9f, ORANGE)
            c.dot(x, 40f, 4f, YELLOW)
            c.dot(x, 49f, 4f, ORANGE)
        }
    },
    Element("garland", "Garland", "Decoration", "mala jaimala varmala flower wedding") { c ->
        for (i in 0..16) {
            val (x, y) = polar(50f, 30f, 42f, i * 180f / 16f)
            c.marigold(x, y + 8f, 8f, if (i % 2 == 0) ORANGE else RED)
        }
    },
    Element("marigold", "Marigold", "Decoration", "genda phool flower") { c ->
        c.marigold(50f, 50f, 44f, ORANGE)
    },
    Element("rose", "Rose", "Decoration", "gulab phool flower") { c ->
        c.leaf(36f, 62f, 50f, 34f)
        c.leaf(64f, 62f, -50f, 34f)
        c.petals(50f, 45f, 6, 34f, 34f, RED)
        c.dot(50f, 45f, 18f, 0xFFB3122A.toInt())
        c.drawArc(RectF(40f, 35f, 60f, 55f), 20f, 250f, false, line(PINK, 3f))
        c.drawArc(RectF(45f, 40f, 55f, 50f), 180f, 240f, false, line(PINK, 2.5f))
    },
    Element("lotus", "Lotus", "Decoration", "kamal phool flower pooja") { c ->
        for (d in listOf(-75f, 75f, -50f, 50f, -25f, 25f, 0f)) {
            c.save()
            c.rotate(d, 50f, 75f)
            c.drawOval(RectF(40f, 25f, 60f, 75f), fill(PINK))
            c.drawOval(RectF(40f, 25f, 60f, 75f), line(WHITE, 1.2f))
            c.restore()
        }
        c.drawArc(RectF(20f, 62f, 80f, 90f), 0f, 180f, true, fill(GREEN))
    },
    Element("diya", "Diya", "Decoration", "deepak lamp diwali light wedding") { c ->
        c.drawOval(RectF(40f, 14f, 60f, 56f), fill(ORANGE))
        c.drawOval(RectF(45f, 32f, 55f, 54f), fill(YELLOW))
        c.drawArc(RectF(12f, 30f, 88f, 88f), 0f, 180f, true, fill(RED))
        c.drawLine(12f, 59f, 88f, 59f, line(GOLD, 5f))
        for (i in 0..4) c.dot(30f + i * 10f, 72f, 3f, GOLD)
    },
    Element("mandala", "Mandala", "Decoration", "rangoli design round") { c ->
        c.petals(50f, 50f, 16, 46f, 12f, PINK)
        c.petals(50f, 50f, 12, 34f, 14f, ORANGE)
        c.petals(50f, 50f, 8, 23f, 13f, YELLOW)
        c.dot(50f, 50f, 8f, RED)
        c.drawCircle(50f, 50f, 47f, line(GOLD, 1.5f))
    },
    Element("gold_frame", "Gold Frame", "Decoration", "border frame photo wedding") { c ->
        c.drawRect(5f, 5f, 95f, 95f, line(GOLD, 3f))
        c.drawRect(10f, 10f, 90f, 90f, line(DARK_GOLD, 1f))
        for (x in listOf(5f, 95f)) for (y in listOf(5f, 95f)) c.dot(x, y, 4.5f, GOLD)
    },
    Element("flower_frame", "Flower Frame", "Decoration", "round circle border photo wedding") { c ->
        c.drawCircle(50f, 50f, 40f, line(GOLD, 2f))
        for (d in listOf(200f, 225f, 250f, 20f, 45f, 70f)) {
            val (x, y) = polar(50f, 50f, 40f, d)
            c.leaf(x, y, d, 14f)
            c.marigold(x, y, 9f, if (d > 100f) PINK else ORANGE)
        }
    },
    Element("divider", "Divider", "Decoration", "line border design") { c ->
        c.drawLine(4f, 50f, 38f, 50f, line(GOLD, 2f))
        c.drawLine(62f, 50f, 96f, 50f, line(GOLD, 2f))
        c.drawPath(starPath(50f, 50f, 11f, 5f, 8), fill(GOLD))
        for (x in listOf(34f, 66f)) c.dot(x, 50f, 3f, GOLD)
    },
    Element("star", "Star", "Decoration", "sitara tara") { c ->
        val p = fill(GOLD)
        p.shader = LinearGradient(0f, 0f, 100f, 100f, YELLOW, DARK_GOLD, Shader.TileMode.CLAMP)
        c.drawPath(starPath(50f, 53f, 46f, 20f, 5), p)
    },
    Element("sparkle", "Sparkle", "Decoration", "shine glitter chamak") { c ->
        c.drawPath(starPath(40f, 55f, 36f, 7f, 4), fill(WHITE))
        c.drawPath(starPath(74f, 26f, 20f, 4f, 4), fill(YELLOW))
        c.drawPath(starPath(76f, 76f, 13f, 3f, 4), fill(GOLD))
    },
    Element("firework", "Firework", "Decoration", "patakha aatishbazi party") { c ->
        val colors = listOf(RED, YELLOW, PINK, BLUE)
        for (i in 0 until 16) {
            val (x1, y1) = polar(50f, 50f, 16f, i * 22.5f)
            val (x2, y2) = polar(50f, 50f, if (i % 2 == 0) 44f else 32f, i * 22.5f)
            c.drawLine(x1, y1, x2, y2, line(colors[i % 4], 3f))
            c.dot(x2, y2, 3f, colors[i % 4])
        }
    },
    Element("lights", "Fairy Lights", "Decoration", "jhalar bulb light wedding party") { c ->
        val wire = Path().apply {
            moveTo(2f, 25f)
            quadTo(50f, 75f, 98f, 25f)
        }
        c.drawPath(wire, line(DARK_GOLD, 1.5f))
        val colors = listOf(YELLOW, PINK, BLUE, ORANGE)
        for (i in 1..7) {
            val t = i / 8f
            val x = 2f + 96f * t
            val y = 25f + 100f * t * (1 - t)
            c.drawOval(RectF(x - 4f, y, x + 4f, y + 13f), fill(colors[i % 4]))
        }
    },
    Element("bunting", "Bunting", "Decoration", "flags jhandi party birthday") { c ->
        val colors = listOf(RED, YELLOW, BLUE, PINK, GREEN)
        c.drawLine(2f, 30f, 98f, 30f, line(WHITE, 1.5f))
        for (i in 0..4) {
            val x = 4f + i * 19f
            val p = Path().apply {
                moveTo(x, 31f)
                lineTo(x + 16f, 31f)
                lineTo(x + 8f, 62f)
                close()
            }
            c.drawPath(p, fill(colors[i]))
        }
    },
    Element("ribbon", "Ribbon", "Decoration", "banner name title") { c ->
        for (side in listOf(1f, -1f)) {
            val p = Path().apply {
                moveTo(50f - side * 34f, 45f)
                lineTo(50f - side * 48f, 45f)
                lineTo(50f - side * 40f, 57f)
                lineTo(50f - side * 48f, 69f)
                lineTo(50f - side * 28f, 69f)
                close()
            }
            c.drawPath(p, fill(0xFF9B1B2A.toInt()))
        }
        c.drawRect(14f, 36f, 86f, 62f, fill(RED))
        c.drawRect(17f, 39f, 83f, 59f, line(GOLD, 1.2f))
    },
    Element("crown", "Crown", "Decoration", "mukut taj king queen birthday") { c ->
        val p = Path().apply {
            moveTo(12f, 76f)
            lineTo(8f, 28f)
            lineTo(30f, 52f)
            lineTo(50f, 18f)
            lineTo(70f, 52f)
            lineTo(92f, 28f)
            lineTo(88f, 76f)
            close()
        }
        c.drawPath(p, fill(GOLD))
        c.drawRect(12f, 76f, 88f, 86f, fill(DARK_GOLD))
        c.dot(8f, 26f, 5f, RED)
        c.dot(50f, 16f, 6f, RED)
        c.dot(92f, 26f, 5f, RED)
    }
)

private val categories = listOf("All", "Wedding", "Birthday", "Decoration")

private fun renderElement(e: Element, px: Int): Bitmap {
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.scale(px / 100f, px / 100f)
    e.draw(c)
    return bmp
}

// Saves the element into the project's overlays folder and returns the file name.
fun saveElement(projectDir: File, e: Element): String? {
    return try {
        val dir = File(projectDir, "overlays")
        dir.mkdirs()
        val out = File(dir, "el_" + UUID.randomUUID().toString() + ".png")
        out.outputStream().use { renderElement(e, 800).compress(Bitmap.CompressFormat.PNG, 100, it) }
        out.name
    } catch (ex: Exception) {
        null
    }
}

@Composable
fun ElementsPanel(
    onTypingChange: (Boolean) -> Unit,
    onAddElement: (Element) -> Unit,
    onClose: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }
    val focus = LocalFocusManager.current
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    // hide the bottom bars while the keyboard is open, so there is room
    LaunchedEffect(keyboardOpen) { onTypingChange(keyboardOpen) }
    DisposableEffect(Unit) { onDispose { onTypingChange(false) } }

    val q = query.trim().lowercase()
    val shown = elementList.filter { e ->
        if (q.isEmpty()) {
            category == "All" || e.category == category
        } else {
            (e.name + " " + e.category + " " + e.keywords).lowercase().contains(q)
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF262626))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                    cursorBrush = SolidColor(Color(0xFF2ECC71)),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text("Search: cake, heart, phool…", color = Color(0xFF8E8E93), fontSize = 14.sp)
                        }
                        inner()
                    }
                )
                if (query.isNotEmpty()) {
                    Text(
                        "✕",
                        color = Color(0xFF8E8E93),
                        fontSize = 14.sp,
                        modifier = Modifier.clickable { query = "" }.padding(horizontal = 4.dp)
                    )
                }
            }
            Text(
                "✓",
                color = Color.White,
                fontSize = 20.sp,
                modifier = Modifier
                    .clickable {
                        focus.clearFocus()
                        onClose()
                    }
                    .padding(start = 14.dp, end = 4.dp)
            )
        }

        LazyRow(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(categories) { name ->
                Chip(name, q.isEmpty() && category == name) {
                    query = ""
                    category = name
                }
            }
        }

        if (shown.isEmpty()) {
            Text(
                "Kuch nahi mila",
                color = Color(0xFF8E8E93),
                fontSize = 13.sp,
                modifier = Modifier.height(88.dp).padding(top = 24.dp)
            )
        } else {
            LazyRow(
                Modifier.fillMaxWidth().height(88.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(shown, key = { it.id }) { e ->
                    val thumb = remember(e.id) { renderElement(e, 160).asImageBitmap() }
                    Column(
                        Modifier.clickable {
                            focus.clearFocus()
                            onAddElement(e)
                        },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            bitmap = thumb,
                            contentDescription = e.name,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF3A3A3C))
                                .padding(6.dp)
                        )
                        Text(e.name, color = Color.White, fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
