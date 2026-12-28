package com.clipforge.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.BreakIterator
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ---------- font ----------

class FontInfo(val name: String, val cat: String, val latin: Boolean, val hindi: Boolean, val faces: List<String>)

private val weightNames = mapOf(
    100 to "Thin", 200 to "ExtraLight", 300 to "Light", 400 to "Regular", 500 to "Medium",
    600 to "SemiBold", 700 to "Bold", 800 to "ExtraBold", 900 to "Black"
)

// face: "400" ya "700i"
fun fontKey(name: String, face: String): String = "g:" + name + ":" + face

fun faceLabel(face: String): String {
    val w = face.removeSuffix("i").toIntOrNull() ?: 400
    return (weightNames[w] ?: w.toString()) + if (face.endsWith("i")) " Italic" else ""
}

object FontStore {
    // naya font aate hi preview dobara banane ke liye
    var version by mutableStateOf(0)

    private var list: List<FontInfo>? = null
    private val faces = HashMap<String, Typeface>()

    // assets/fonts.txt se list
    fun all(context: Context): List<FontInfo> {
        list?.let { return it }
        val out = ArrayList<FontInfo>()
        try {
            context.assets.open("fonts.txt").bufferedReader().forEachLine { line ->
                val p = line.split("|")
                if (p.size == 4) {
                    out.add(FontInfo(p[0], p[1], p[2].contains("L"), p[2].contains("D"), p[3].split(",")))
                }
            }
        } catch (e: Exception) {
        }
        list = out
        return out
    }

    private var dir: File? = null

    fun folder(context: Context): File {
        val f = File(context.filesDir, "fonts")
        f.mkdirs()
        dir = f
        return f
    }

    private fun safe(key: String): String = key.replace(Regex("[^A-Za-z0-9]"), "_") + ".ttf"

    private fun nameOf(key: String): String = if (key.startsWith("m:")) key.removePrefix("m:") else safe(key)

    fun fileFor(context: Context, key: String): File = File(folder(context), nameOf(key))

    private fun previewFile(context: Context, key: String): File =
        File(File(context.cacheDir, "fontprev").also { it.mkdirs() }, safe(key))

    private fun read(file: File): Typeface? {
        faces[file.path]?.let { return it }
        if (!file.isFile || file.length() == 0L) return null
        return try {
            val t = Typeface.createFromFile(file)
            faces[file.path] = t
            t
        } catch (e: Exception) {
            null
        }
    }

    // phone mein pada hua font; nahi hai to null
    fun typeface(key: String): Typeface? {
        val d = dir ?: return null
        return if (key.isEmpty()) null else read(File(d, nameOf(key)))
    }

    // list mein naam dikhane wala chhota font
    fun preview(context: Context, key: String): Typeface? =
        read(fileFor(context, key)) ?: read(previewFile(context, key))

    // Google Fonts se download. sample diya ho to sirf utne akshar (chhoti file). IO thread par chalao.
    fun download(context: Context, key: String, sample: String? = null): Boolean {
        if (!key.startsWith("g:")) return false
        val target = if (sample == null) fileFor(context, key) else previewFile(context, key)
        if (target.isFile && target.length() > 0L) return true
        return try {
            val parts = key.split(":")
            val name = parts[1].replace(" ", "+")
            val face = parts[2]
            val weight = face.removeSuffix("i")
            val spec = if (face.endsWith("i")) ":ital,wght@1," + weight else ":wght@" + weight
            var url = "https://fonts.googleapis.com/css2?family=" + name + spec
            if (sample != null) url += "&text=" + URLEncoder.encode(sample, "UTF-8")
            val css = String(fetch(url), Charsets.UTF_8)
            val link = Regex("url\\((https://[^)]+)\\)").find(css)?.groupValues?.get(1) ?: return false
            val temp = File(target.path + ".part" + Thread.currentThread().id)
            temp.writeBytes(fetch(link))
            temp.renameTo(target)
        } catch (e: Exception) {
            false
        }
    }

    private fun fetch(url: String): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", "ClipForge")
        c.connectTimeout = 20000
        c.readTimeout = 60000
        try {
            if (c.responseCode !in 200..299) throw Exception("HTTP " + c.responseCode)
            return c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }

    // phone se apna .ttf / .otf jodna
    fun addOwn(context: Context, uri: Uri): String? {
        return try {
            var name = "font.ttf"
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) name = c.getString(i)
            }
            val lower = name.lowercase()
            if (!lower.endsWith(".ttf") && !lower.endsWith(".otf")) return null
            val clean = "my_" + name.replace(Regex("[^A-Za-z0-9._ -]"), "_")
            val file = File(folder(context), clean)
            context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { input.copyTo(it) }
            } ?: return null
            Typeface.createFromFile(file)
            faces.remove(file.path)
            version++
            "m:" + clean
        } catch (e: Exception) {
            null
        }
    }

    fun ownFonts(context: Context): List<String> =
        folder(context).listFiles()?.filter { it.name.startsWith("my_") }?.map { "m:" + it.name }?.sorted() ?: emptyList()
}

// ---------- style: 20 effect x 80 rang = 1600 ----------

val textEffects = listOf(
    "Simple", "Bold", "Outline", "Patli line", "Khokhla", "Parchhai", "Narm parchhai", "3D", "Neon", "Glow",
    "Dabba", "Gol dabba", "Halka dabba", "Frame", "Neeche line", "Highlight", "Gradient", "Khada gradient",
    "Double", "Retro"
)

val textPalette: List<Pair<Int, Int>> = run {
    val out = ArrayList<Pair<Int, Int>>()
    val first = listOf(
        0xFFFFFFFFL to 0xFFFF1744L, 0xFF000000L to 0xFFFFD600L, 0xFFEEEEEEL to 0xFF2979FFL,
        0xFFBDBDBDL to 0xFF000000L, 0xFF9E9E9EL to 0xFFFFFFFFL, 0xFF616161L to 0xFF00E676L,
        0xFFFFF8E1L to 0xFF6D4C41L, 0xFF3E2723L to 0xFFFFCC80L
    )
    for (p in first) out.add(p.first.toInt() to p.second.toInt())
    for (i in 0 until 72) {
        val hue = (i % 24) * 15f
        val light = listOf(0.60f, 0.42f, 0.76f)[i / 24]
        val a = artHsl(hue, 0.95f, light)
        val b = if (i % 2 == 1) -1 else artHsl((hue + 160f) % 360f, 0.9f, 0.28f)
        out.add(a to b)
    }
    out
}

private fun artHsl(h: Float, s: Float, l: Float): Int {
    val v = l + s * min(l, 1f - l)
    val sv = if (v == 0f) 0f else 2f * (1f - l / v)
    return android.graphics.Color.HSVToColor(floatArrayOf(h, sv, v))
}

// naye style wala text bitmap se banta hai; purana saada text pehle jaisa hi rehta hai
fun isFancy(ov: Overlay): Boolean =
    ov.image.isEmpty() && (ov.font.isNotEmpty() || ov.fx > 0 || ov.bold || ov.italic ||
        ov.align != 1 || ov.opacity < 1f || ov.text.contains('\n'))

class ArtPiece(
    val bitmap: Bitmap,
    val cx: Float,
    val cy: Float,
    val index: Int,
    val count: Int
)

// width/height = text ka asli naap; bitmap ko k guna karke lagana hai
class TextArt(val width: Float, val height: Float, val k: Float, val pieces: List<ArtPiece>)

fun buildTextArt(ov: Overlay, size: Float, letters: Boolean): TextArt {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    paint.typeface = FontStore.typeface(ov.font) ?: Typeface.DEFAULT
    paint.isFakeBoldText = ov.bold
    paint.textSkewX = if (ov.italic) -0.22f else 0f
    val lines = ov.text.split("\n")
    var px = max(8f, min(size, 400f))
    paint.textSize = px
    var wide = lines.maxOf { paint.measureText(it) }
    if (wide > 3000f) {
        px *= 3000f / wide
        paint.textSize = px
        wide = lines.maxOf { paint.measureText(it) }
    }
    val fm = paint.fontMetrics
    val lineH = fm.descent - fm.ascent
    val height = lineH * lines.size
    val k = max(8f, size) / px
    val pad = px * 0.5f
    val pieces = ArrayList<ArtPiece>()

    fun lineX(line: String): Float {
        val free = wide - paint.measureText(line)
        return if (ov.align == 0) 0f else if (ov.align == 2) free else free / 2f
    }

    // block = jis hisse ka bitmap banana hai; parts = usme likhe jane wale tukde (text, x, baseline)
    fun piece(block: RectF, parts: List<Triple<String, Float, Float>>, index: Int, count: Int) {
        val bw = max(1, (block.width() + pad * 2f).roundToInt())
        val bh = max(1, min(4000, (block.height() + pad * 2f).roundToInt()))
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (ov.flip) c.scale(-1f, 1f, bw / 2f, bh / 2f)
        c.translate(pad - block.left, pad - block.top)
        drawStyled(c, ov, paint, block, parts, px)
        val mid = block.centerX()
        val x = if (ov.flip) wide - mid else mid
        pieces.add(ArtPiece(bmp, x * k, block.centerY() * k, index, count))
    }

    if (!letters) {
        val parts = lines.mapIndexed { i, line -> Triple(line, lineX(line), i * lineH - fm.ascent) }
        piece(RectF(0f, 0f, max(1f, wide), height), parts, -1, 1)
    } else {
        // Hindi ki matra akshar ke saath hi rahe
        val cuts = ArrayList<Pair<Int, IntRange>>()
        lines.forEachIndexed { i, line ->
            val it = BreakIterator.getCharacterInstance()
            it.setText(line)
            var from = it.first()
            var to = it.next()
            while (to != BreakIterator.DONE) {
                if (line.substring(from, to).isNotBlank()) cuts.add(i to (from until to))
                from = to
                to = it.next()
            }
        }
        cuts.forEachIndexed { n, cut ->
            val line = lines[cut.first]
            val text = line.substring(cut.second.first, cut.second.last + 1)
            val x = lineX(line) + paint.measureText(line.substring(0, cut.second.first))
            val top = cut.first * lineH
            val w = max(1f, paint.measureText(text))
            piece(RectF(x, top, x + w, top + lineH), listOf(Triple(text, x, top - fm.ascent)), n, cuts.size)
        }
    }
    return TextArt(wide * k, height * k, k, pieces)
}

private fun drawStyled(
    c: Canvas,
    ov: Overlay,
    paint: Paint,
    block: RectF,
    parts: List<Triple<String, Float, Float>>,
    px: Float
) {
    val a = ov.color
    val b = ov.color2
    val name = textEffects.getOrElse(ov.fx) { "Simple" }

    fun text(color: Int, dx: Float = 0f, dy: Float = 0f) {
        paint.style = Paint.Style.FILL
        paint.color = color
        for (p in parts) c.drawText(p.first, p.second + dx, p.third + dy, paint)
    }

    fun stroke(color: Int, width: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = width
        paint.color = color
        for (p in parts) c.drawText(p.first, p.second, p.third, paint)
    }

    fun box(color: Int, round: Float, line: Float = 0f) {
        val r = RectF(block.left - px * 0.2f, block.top - px * 0.06f, block.right + px * 0.2f, block.bottom + px * 0.06f)
        val bp = Paint(Paint.ANTI_ALIAS_FLAG)
        bp.color = color
        if (line > 0f) {
            bp.style = Paint.Style.STROKE
            bp.strokeWidth = line
        }
        c.drawRoundRect(r, round, round, bp)
    }

    fun band(color: Int, fromTop: Float, toBottom: Float) {
        val bp = Paint()
        bp.color = color
        c.drawRect(block.left, block.top + block.height() * fromTop, block.right, block.top + block.height() * toBottom, bp)
    }

    when (name) {
        "Bold" -> {
            stroke(a, px * 0.05f)
            text(a)
        }
        "Outline" -> {
            stroke(b, px * 0.2f)
            text(a)
        }
        "Patli line" -> {
            stroke(b, px * 0.08f)
            text(a)
        }
        "Khokhla" -> stroke(a, px * 0.045f)
        "Parchhai" -> {
            text(b, px * 0.09f, px * 0.09f)
            text(a)
        }
        "Narm parchhai" -> {
            paint.setShadowLayer(px * 0.18f, 0f, px * 0.1f, 0xFF000000.toInt())
            text(a)
        }
        "3D" -> {
            for (i in 6 downTo 1) text(b, px * 0.025f * i, px * 0.025f * i)
            text(a)
        }
        "Neon" -> {
            for (r in listOf(0.45f, 0.28f, 0.14f)) {
                paint.setShadowLayer(px * r, 0f, 0f, a)
                text(-1)
            }
        }
        "Glow" -> {
            paint.setShadowLayer(px * 0.3f, 0f, 0f, b)
            text(a)
            text(a)
        }
        "Dabba" -> {
            box(b, 0f)
            text(a)
        }
        "Gol dabba" -> {
            box(b, px * 0.6f)
            text(a)
        }
        "Halka dabba" -> {
            box(0x99000000.toInt(), px * 0.2f)
            text(a)
        }
        "Frame" -> {
            box(b, px * 0.14f, px * 0.08f)
            text(a)
        }
        "Neeche line" -> {
            text(a)
            band(b, 0.94f, 1.06f)
        }
        "Highlight" -> {
            band(b, 0.55f, 0.95f)
            text(a)
        }
        "Gradient" -> {
            paint.shader = LinearGradient(block.left, 0f, block.right, 0f, a, b, Shader.TileMode.CLAMP)
            text(-1)
        }
        "Khada gradient" -> {
            paint.shader = LinearGradient(
                0f, block.top + block.height() * 0.3f, 0f, block.bottom, a, b, Shader.TileMode.CLAMP
            )
            text(-1)
        }
        "Double" -> {
            text(0x88000000.toInt(), px * 0.08f, px * 0.08f)
            text(b, -px * 0.08f, -px * 0.08f)
            text(a)
        }
        "Retro" -> {
            text(0xFF000000.toInt(), px * 0.13f, px * 0.13f)
            text(b, px * 0.06f, px * 0.06f)
            text(a)
        }
        else -> text(a)
    }
    paint.shader = null
    paint.clearShadowLayer()
}

// ek hi frame par naye style wala text (video export aur photo save dono)
fun drawArt(canvas: Canvas, ov: Overlay, width: Int, height: Int) {
    val px = max(8, (ov.size * height).toInt())
    val art = buildTextArt(ov, px.toFloat(), false)
    val sx = max(0.001f, ov.sx)
    val sy = max(0.001f, ov.sy)
    val wS = art.width * sx
    val hS = art.height * sy
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    paint.alpha = (ov.opacity.coerceIn(0f, 1f) * 255f).toInt()
    canvas.save()
    canvas.translate(ov.x * width + wS / 2f, ov.y * height + hS / 2f)
    canvas.rotate(ov.rot)
    canvas.translate(-wS / 2f, -hS / 2f)
    canvas.scale(sx, sy)
    for (p in art.pieces) {
        val w = p.bitmap.width * art.k
        val h = p.bitmap.height * art.k
        canvas.drawBitmap(p.bitmap, null, RectF(p.cx - w / 2f, p.cy - h / 2f, p.cx + w / 2f, p.cy + h / 2f), paint)
    }
    canvas.restore()
}

// preview mein naye style wala text; export se bilkul same
@Composable
fun FancyText(
    ov: Overlay,
    sizePx: Float,
    unitW: Float,
    unitH: Float,
    letters: Boolean,
    xfOf: ((Int, Int) -> AnimXf)?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    FontStore.folder(context)
    val density = LocalDensity.current
    val version = FontStore.version

    // font phone mein na ho (jaise restore ke baad) to le aao
    LaunchedEffect(ov.font) {
        FontStore.folder(context)
        if (ov.font.startsWith("g:") && FontStore.typeface(ov.font) == null) {
            val ok = withContext(Dispatchers.IO) { FontStore.download(context, ov.font) }
            if (ok) FontStore.version++
        }
    }

    // flip bitmap mein yahan nahi karte, preview ki layer karti hai
    val plain = ov.copy(flip = false, x = 0f, y = 0f, rot = 0f, sx = 1f, sy = 1f)
    val art = remember(plain.text, plain.font, plain.fx, plain.color, plain.color2, plain.bold, plain.italic, plain.align, sizePx.roundToInt(), letters, version) {
        buildTextArt(plain, sizePx, letters)
    }
    val images = remember(art) { art.pieces.map { it.bitmap.asImageBitmap() } }
    val w = with(density) { art.width.toDp() }
    val h = with(density) { art.height.toDp() }

    androidx.compose.foundation.Canvas(modifier.size(w, h)) {
        art.pieces.forEachIndexed { i, p ->
            val xf = xfOf?.invoke(p.index, p.count)
            val dw = (p.bitmap.width * art.k).roundToInt()
            val dh = (p.bitmap.height * art.k).roundToInt()
            val alpha = ((xf?.alpha ?: 1f) * ov.opacity).coerceIn(0f, 1f)
            withTransform({
                translate(p.cx + (xf?.dx ?: 0f) * unitW, p.cy + (xf?.dy ?: 0f) * unitH)
                rotate(xf?.rot ?: 0f, Offset.Zero)
                scale(xf?.sx ?: 1f, xf?.sy ?: 1f, Offset.Zero)
            }) {
                drawImage(
                    images[i],
                    dstOffset = IntOffset(-dw / 2, -dh / 2),
                    dstSize = IntSize(dw, dh),
                    alpha = alpha
                )
            }
        }
    }
}
