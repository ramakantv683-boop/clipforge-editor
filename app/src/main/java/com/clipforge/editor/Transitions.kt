package com.clipforge.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlaySettings
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// Clip.transition = "number:millisecond"  (is clip ke BAAD wala jod)
fun parseTransition(text: String): Pair<Int, Long>? {
    val p = text.split(":")
    if (p.size != 2) return null
    val index = p[0].toIntOrNull() ?: return null
    val ms = p[1].toLongOrNull() ?: return null
    if (index < 0 || index >= transitionList.size) return null
    return Pair(index, ms.coerceIn(300L, 3000L))
}

// timeline par transition kahan se kahan tak hai
data class TransWindow(
    val startMs: Long,
    val endMs: Long,
    val index: Int,
    val a: TlItem,
    val b: TlItem
)

fun transitionWindow(a: TlItem, b: TlItem, index: Int, ms: Long): TransWindow {
    val d = minOf(ms, a.lenMs, b.lenMs)
    val mid = a.endAtMs
    return TransWindow(mid - d / 2L, mid + d / 2L, index, a, b)
}

fun transitionWindows(items: List<TlItem>): List<TransWindow> {
    val out = ArrayList<TransWindow>()
    for (i in 0 until items.size - 1) {
        val t = parseTransition(items[i].clip.transition) ?: continue
        out.add(transitionWindow(items[i], items[i + 1], t.first, t.second))
    }
    return out
}

// ---------- dono taraf ki tasveer ----------

private fun turnByExif(file: File, bmp: Bitmap): Bitmap {
    return try {
        val o = ExifInterface(file.absolutePath)
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        val degrees = when (o) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) {
            bmp
        } else {
            val m = Matrix()
            m.postRotate(degrees)
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
    } catch (e: Throwable) {
        bmp
    }
}

private fun clipSource(media: File, clip: Clip, isVideo: Boolean, atMs: Long, longest: Int, exif: Boolean): Bitmap? {
    val file = File(media, clip.file)
    return try {
        if (isVideo) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(file.absolutePath)
                val b = r.getFrameAtTime(atMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                if (b == null) {
                    null
                } else {
                    val k = min(1f, longest.toFloat() / max(b.width, b.height))
                    Bitmap.createScaledBitmap(
                        b, max(1, (b.width * k).roundToInt()), max(1, (b.height * k).roundToInt()), true
                    )
                }
            } finally {
                r.release()
            }
        } else {
            val pic = loadMotionBitmap(file, longest)
            if (pic != null && exif) turnByExif(file, pic) else pic
        }
    } catch (e: Throwable) {
        null
    }
}

// ek clip canvas par jaisi dikhti hai (fit/fill, ghumana, ulta, zoom, crop, filter)
private fun clipFrame(
    media: File,
    item: TlItem,
    atMs: Long,
    outW: Int,
    outH: Int,
    exif: Boolean
): Bitmap {
    val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    canvas.drawColor(android.graphics.Color.BLACK)
    val c = item.clip
    val src = clipSource(media, c, item.isVideo, atMs, max(outW, outH), exif) ?: return out
    val cut = parseCut(c.crop)
    val left = (cut.l * src.width).toInt().coerceIn(0, src.width - 1)
    val top = (cut.t * src.height).toInt().coerceIn(0, src.height - 1)
    val w = (cut.w * src.width).roundToInt().coerceIn(1, src.width - left)
    val h = (cut.h * src.height).roundToInt().coerceIn(1, src.height - top)
    val turned = (((c.rotation % 360) + 360) % 360) % 180 != 0
    val fw = if (turned) h else w
    val fh = if (turned) w else h
    val rx = outW.toFloat() / fw
    val ry = outH.toFloat() / fh
    val scale = (if (c.fill) max(rx, ry) else min(rx, ry)) * c.zoom
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val matrix = filterMatrix(c.filter)
    if (matrix != null) paint.colorFilter = ColorMatrixColorFilter(ColorMatrix(matrix))
    canvas.translate(outW / 2f + c.panX * outW, outH / 2f + c.panY * outH)
    canvas.rotate(c.rotation.toFloat())
    canvas.scale(if (c.flipH) -1f else 1f, if (c.flipV) -1f else 1f)
    canvas.drawBitmap(
        src,
        Rect(left, top, left + w, top + h),
        RectF(-w * scale / 2f, -h * scale / 2f, w * scale / 2f, h * scale / 2f),
        paint
    )
    return out
}

// A = pehli clip ka wo frame jahan video ruk jata hai, B = agli clip ka wo frame jahan se chalu hota hai
fun transitionFrames(media: File, w: TransWindow, outW: Int, outH: Int, exif: Boolean): Pair<Bitmap, Bitmap> {
    val half = (w.endMs - w.startMs) / 2L
    val aSpeed = w.a.clip.speed.coerceIn(0.25f, 4f)
    val bSpeed = w.b.clip.speed.coerceIn(0.25f, 4f)
    val aAt = w.a.clip.startMs + (maxOf(0L, w.a.lenMs - half) * aSpeed).toLong()
    val bAt = w.b.clip.startMs + (half * bSpeed).toLong()
    return Pair(
        clipFrame(media, w.a, aAt, outW, outH, exif),
        clipFrame(media, w.b, bAt, outW, outH, exif)
    )
}

// ---------- export ----------

@androidx.annotation.OptIn(UnstableApi::class)
private class TransitionOverlay(
    private val media: File,
    private val windows: List<TransWindow>,
    private val w: Int,
    private val h: Int,
    private val scaleX: Float,
    private val scaleY: Float
) : BitmapOverlay() {
    private val nothing: Bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
    private val buffers = arrayOfNulls<Bitmap>(2)
    private var turn = 0
    private var loaded: TransWindow? = null
    private var pair: Pair<Bitmap, Bitmap>? = null

    private val shown: OverlaySettings = OverlaySettings.Builder()
        .setScale(scaleX, scaleY)
        .build()
    private val hidden: OverlaySettings = OverlaySettings.Builder()
        .setAlphaScale(0f)
        .build()
    private var visible = false

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val ms = presentationTimeUs / 1000L
        val now = windows.firstOrNull { ms >= it.startMs && ms < it.endMs }
        if (now == null) {
            visible = false
            return nothing
        }
        if (loaded !== now) {
            pair = transitionFrames(media, now, w, h, true)
            loaded = now
        }
        val frames = pair ?: return nothing
        turn = 1 - turn
        val out = buffers[turn]
            ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { buffers[turn] = it }
        val p = (ms - now.startMs).toFloat() / maxOf(1L, now.endMs - now.startMs)
        drawTransition(Canvas(out), now.index, frames.first, frames.second, p, w.toFloat(), h.toFloat())
        visible = true
        return out
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        return if (visible) shown else hidden
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
fun transitionOverlay(projectDir: File, outW: Int, outH: Int): BitmapOverlay? {
    val clips = loadClips(projectDir)
    if (clips.none { parseTransition(it.transition) != null }) return null
    val media = File(projectDir, "media")
    val windows = transitionWindows(tlBuild(clips, tlLoadDurations(media, clips)))
    if (windows.isEmpty()) return null
    // 1080 se badi export mein transition 1080 par banakar bada kiya jata hai
    val k = min(1f, 1080f / min(outW, outH))
    val w = max(2, (outW * k).roundToInt())
    val h = max(2, (outH * k).roundToInt())
    return TransitionOverlay(media, windows, w, h, outW.toFloat() / w, outH.toFloat() / h)
}

// ---------- 86 transitions (preview = export) ----------

private class Draw(
    val c: Canvas,
    val a: Bitmap,
    val b: Bitmap,
    val w: Float,
    val h: Float
) {
    val u = w / 540f
    val diag = hypot(w, h)

    // poori tasveer: khiskao, bada-chhota, ghumao (radian), halka
    fun at(
        img: Bitmap,
        dx: Float = 0f,
        dy: Float = 0f,
        s: Float = 1f,
        rot: Float = 0f,
        alpha: Float = 1f,
        sx: Float = 1f,
        sy: Float = 1f
    ) {
        if (alpha <= 0f || s * sx == 0f || s * sy == 0f) return
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        paint.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.save()
        c.translate(w / 2f + dx, h / 2f + dy)
        c.rotate(rot * 180f / PI.toFloat())
        c.scale(s * sx, s * sy)
        c.drawBitmap(img, null, RectF(-w / 2f, -h / 2f, w / 2f, h / 2f), paint)
        c.restore()
    }

    // tasveer sirf "path" ke andar
    fun inside(img: Bitmap, build: (Path) -> Unit) {
        val path = Path()
        build(path)
        c.save()
        c.clipPath(path)
        at(img)
        c.restore()
    }

    // tasveer ka ek tukda (0..1) canvas ke kisi hisse par
    fun piece(img: Bitmap, fx: Float, fy: Float, fw: Float, fh: Float, x: Float, y: Float, dw: Float, dh: Float) {
        if (dw <= 0f || dh <= 0f) return
        val left = (fx * img.width).toInt().coerceIn(0, img.width - 1)
        val top = (fy * img.height).toInt().coerceIn(0, img.height - 1)
        val right = ((fx + fw) * img.width).roundToInt().coerceIn(left + 1, img.width)
        val bottom = ((fy + fh) * img.height).roundToInt().coerceIn(top + 1, img.height)
        c.drawBitmap(img, Rect(left, top, right, bottom), RectF(x, y, x + dw, y + dh), Paint(Paint.FILTER_BITMAP_FLAG))
    }

    fun flash(color: Int, p: Float) {
        val paint = Paint()
        paint.color = color
        paint.alpha = (sin(p * PI.toFloat()).coerceIn(0f, 1f) * 255f).toInt()
        c.drawRect(0f, 0f, w, h, paint)
    }

    fun circle(path: Path, x: Float, y: Float, r: Float) {
        if (r > 0f) path.addCircle(x, y, r, Path.Direction.CW)
    }

    fun rect(path: Path, x: Float, y: Float, rw: Float, rh: Float) {
        if (rw > 0f && rh > 0f) path.addRect(x, y, x + rw, y + rh, Path.Direction.CW)
    }

    fun polygon(path: Path, points: List<Pair<Float, Float>>) {
        points.forEachIndexed { i, q ->
            if (i == 0) path.moveTo(q.first, q.second) else path.lineTo(q.first, q.second)
        }
        path.close()
    }

    // ghadi jaisa tukda
    fun sector(path: Path, startDeg: Float, sweepDeg: Float) {
        if (sweepDeg <= 0f) return
        if (sweepDeg >= 359.9f) {
            circle(path, w / 2f, h / 2f, diag)
            return
        }
        path.moveTo(w / 2f, h / 2f)
        path.arcTo(RectF(w / 2f - diag, h / 2f - diag, w / 2f + diag, h / 2f + diag), startDeg, sweepDeg, false)
        path.close()
    }

    // 9 x 16 tukde, "order" chhota ho to pehle khulta hai
    fun cells(p: Float, order: (Int, Int) -> Float) {
        inside(b) { path ->
            for (r in 0 until 16) {
                for (k in 0 until 9) {
                    if (order(k, r) < p) rect(path, k * w / 9f, r * h / 16f, w / 9f + 1f, h / 16f + 1f)
                }
            }
        }
    }

    // chhoti tasveer badi karke: pixel ya dhundhla
    fun rough(img: Bitmap, by: Float, smooth: Boolean) {
        val sw = max(1, (w / by).toInt())
        val sh = max(1, (h / by).toInt())
        val small = Bitmap.createScaledBitmap(img, sw, sh, true)
        val paint = Paint()
        paint.isFilterBitmap = smooth
        c.drawBitmap(small, null, RectF(0f, 0f, w, h), paint)
    }
}

private class Transition(val name: String, val draw: Draw.(Float) -> Unit)

private fun buildTransitions(): List<Transition> {
    val list = ArrayList<Transition>()
    val pi = PI.toFloat()
    val white = android.graphics.Color.WHITE
    val black = android.graphics.Color.BLACK
    fun add(name: String, draw: Draw.(Float) -> Unit) {
        list.add(Transition(name, draw))
    }
    val dirs = listOf(
        Triple("←", -1f, 0f), Triple("→", 1f, 0f), Triple("↑", 0f, -1f), Triple("↓", 0f, 1f),
        Triple("↖", -1f, -1f), Triple("↗", 1f, -1f), Triple("↙", -1f, 1f), Triple("↘", 1f, 1f)
    )

    add("Fade") { p -> at(a); at(b, alpha = p) }
    add("Kaale se") { p -> at(if (p < 0.5f) a else b); flash(black, p) }
    add("Safed chamak") { p -> at(if (p < 0.5f) a else b); flash(white, p) }
    add("Sunehri chamak") { p -> at(if (p < 0.5f) a else b); flash(0xFFFFD36A.toInt(), p) }
    add("Gulabi chamak") { p -> at(if (p < 0.5f) a else b); flash(0xFFFF9AC1.toInt(), p) }

    for ((arrow, dx, dy) in dirs) {
        add("Slide " + arrow) { p -> at(a); at(b, -dx * w * (1f - p), -dy * h * (1f - p)) }
        add("Dhakka " + arrow) { p ->
            at(a, dx * w * p, dy * h * p)
            at(b, dx * w * (p - 1f), dy * h * (p - 1f))
        }
        add("Parda hata " + arrow) { p -> at(b); at(a, dx * w * p, dy * h * p) }
    }
    for ((arrow, dx, dy) in dirs) {
        add("Wipe " + arrow) { p ->
            at(a)
            val big = w + h
            c.save()
            c.translate(w / 2f, h / 2f)
            val angle = atan2(dy, dx) * 180f / pi
            c.rotate(angle)
            c.clipRect(-big, -big, -big / 2f + p * big, big)
            c.rotate(-angle)
            c.translate(-w / 2f, -h / 2f)
            at(b)
            c.restore()
        }
    }

    add("Zoom andar") { p -> at(a, s = 1f + p * 1.5f); at(b, alpha = p) }
    add("Zoom bahar") { p -> at(b); at(a, s = 1f - p * 0.8f, alpha = 1f - p) }
    add("Zoom se aaye") { p -> at(a); at(b, s = p, alpha = p) }
    add("Zoom girke") { p -> at(a); at(b, s = 3f - 2f * p, alpha = p) }
    add("Zoom uchhal") { p ->
        at(a)
        at(b, s = if (p < 0.7f) p / 0.7f * 1.15f else 1.15f - (p - 0.7f) / 0.3f * 0.15f, alpha = p * 2f)
    }
    add("Ghoomke aaye") { p -> at(a); at(b, s = p, rot = (1f - p) * 2f * pi) }
    add("Ghoomke jaye") { p -> at(b); at(a, s = 1f - p, rot = p * 2f * pi) }
    add("Ghoom left") { p ->
        at(a, rot = -p * 1.6f, alpha = 1f - p)
        at(b, rot = (1f - p) * 1.6f, alpha = p)
    }
    add("Panna palto") { p -> if (p < 0.5f) at(a, sx = 1f - p * 2f) else at(b, sx = p * 2f - 1f) }
    add("Panna upar") { p -> if (p < 0.5f) at(a, sy = 1f - p * 2f) else at(b, sy = p * 2f - 1f) }
    add("Darwaza khule") { p ->
        at(b)
        val half = w / 2f * (1f - p)
        piece(a, 0f, 0f, 0.5f, 1f, 0f, 0f, half, h)
        piece(a, 0.5f, 0f, 0.5f, 1f, w - half, 0f, half, h)
    }
    add("Darwaza band") { p ->
        at(a)
        piece(b, 0f, 0f, 0.5f, 1f, -w / 2f * (1f - p), 0f, w / 2f, h)
        piece(b, 0.5f, 0f, 0.5f, 1f, w - w / 2f * p, 0f, w / 2f, h)
    }
    add("Gol khule") { p -> at(a); inside(b) { circle(it, w / 2f, h / 2f, p * diag / 2f * 1.02f) } }
    add("Gol band") { p -> at(b); inside(a) { circle(it, w / 2f, h / 2f, (1f - p) * diag / 2f * 1.02f) } }
    add("Chaukor") { p -> at(a); inside(b) { rect(it, w / 2f * (1f - p), h / 2f * (1f - p), w * p, h * p) } }
    add("Heera") { p ->
        at(a)
        val r = p * (w + h) * 0.75f
        inside(b) {
            polygon(it, listOf(w / 2f to h / 2f - r, w / 2f + r to h / 2f, w / 2f to h / 2f + r, w / 2f - r to h / 2f))
        }
    }
    add("Dil") { p ->
        at(a)
        val s = p * 55f * u * max(1f, h / w / 1.78f)
        inside(b) { path ->
            polygon(path, (0..60).map { i ->
                val t = i / 60f * 2f * pi
                val px = 16f * sin(t).pow(3)
                val py = 13f * cos(t) - 5f * cos(2f * t) - 2f * cos(3f * t) - cos(4f * t)
                (w / 2f + px * s) to (h / 2f - py * s)
            })
        }
    }
    add("Sitara") { p ->
        at(a)
        inside(b) { path ->
            polygon(path, (0 until 10).map { i ->
                val r = p * diag * (if (i % 2 == 1) 0.6f else 1.4f)
                val t = i * pi / 5f - pi / 2f
                (w / 2f + cos(t) * r) to (h / 2f + sin(t) * r)
            })
        }
    }
    add("Ghadi") { p -> at(a); inside(b) { sector(it, -90f, p * 360f) } }
    add("Pankha") { p -> at(a); inside(b) { for (i in 0 until 6) sector(it, i * 60f, p * 60.5f) } }
    add("Patti khadi") { p -> at(a); inside(b) { for (i in 0 until 8) rect(it, i * w / 8f, 0f, w / 8f * p + 0.5f, h) } }
    add("Patti aadi") { p -> at(a); inside(b) { for (i in 0 until 12) rect(it, 0f, i * h / 12f, w, h / 12f * p + 0.5f) } }
    add("Kanghi") { p ->
        at(a)
        for (i in 0 until 10) {
            val side = if (i % 2 == 1) -1f else 1f
            piece(b, 0f, i / 10f, 1f, 0.1f, side * w * (1f - p), i * h / 10f, w, h / 10f + 1f)
        }
    }
    add("Jhaalar") { p ->
        at(b)
        for (i in 0 until 9) {
            val q = (p * 1.8f - i * 0.1f).coerceIn(0f, 1f)
            piece(a, i / 9f, 0f, 1f / 9f, 1f, i * w / 9f, q * h, w / 9f + 1f, h)
        }
    }
    add("Chauras tukde") { p -> at(a); cells(p) { k, r -> ((k * 73 + r * 37) % 101) / 101f } }
    add("Shatranj") { p -> at(a); cells(p) { k, r -> ((k + r) % 2) * 0.5f + r / 34f } }
    add("Sidhi lehar") { p -> at(a); cells(p) { k, r -> (k + r) / 24f } }
    add("Beech se tukde") { p -> at(a); cells(p) { k, r -> hypot(k - 4f, r - 7.5f) / 9f } }
    add("Saanp chaal") { p -> at(a); cells(p) { k, r -> (r * 9 + (if (r % 2 == 1) 8 - k else k)) / 144f } }
    add("Boondein") { p ->
        at(a)
        inside(b) { path ->
            for (i in 0 until 30) {
                val x = (i * 97 % 540) * u
                val y = (i * 173 % 960) / 960f * h
                circle(path, x, y, max(0f, p * 1.6f - i * 0.015f) * 170f * u * max(1f, h / w / 1.78f))
            }
        }
        if (p > 0.97f) at(b)
    }
    add("Lehar paani") { p ->
        val img = if (p < 0.5f) a else b
        val k = sin(p * pi) * 40f * u
        at(img)
        val row = 12f * u
        var y = 0f
        var n = 0
        while (y < h) {
            piece(img, 0f, y / h, 1f, row / h, sin(n * 12f / 70f + p * 14f) * k, y, w, row + 1f)
            y += row
            n += 1
        }
    }
    add("Glitch") { p ->
        val img = if (p < 0.5f) a else b
        val k = sin(p * pi)
        at(img)
        for (i in 0 until 9) {
            val y = ((i * 211 + (p * 20f).toInt() * 97) % 960) / 960f
            piece(img, 0f, y, 1f, 50f / 960f, sin(i * 9f + p * 40f) * 90f * u * k, y * h, w, 50f / 960f * h)
        }
    }
    add("Pixel") { p -> rough(if (p < 0.5f) a else b, 1f + sin(p * pi).coerceIn(0f, 1f) * 40f * u, false) }
    add("Dhundhla") { p -> rough(if (p < 0.5f) a else b, 1f + sin(p * pi).coerceIn(0f, 1f) * 30f * u, true) }
    add("Jhatka") { p ->
        val k = sin(p * pi)
        at(if (p < 0.5f) a else b, sin(p * 60f) * 40f * u * k, cos(p * 47f) * 30f * u * k, 1f + 0.15f * abs(k))
    }
    add("Jhoola") { p ->
        at(b)
        c.save()
        c.rotate(p * p * 1.7f * 180f / pi)
        at(a)
        c.restore()
    }
    add("Girta panna") { p -> at(b); at(a, dy = p * p * h * 1.2f, rot = p * 0.6f) }

    for ((arrow, dx, dy) in dirs.take(4)) {
        add("Fade slide " + arrow) { p ->
            at(a, alpha = 1f - p)
            at(b, -dx * w * 0.35f * (1f - p), -dy * h * 0.35f * (1f - p), alpha = p)
        }
        add("Zoom slide " + arrow) { p ->
            at(a, dx * w * p, dy * h * p, 1f - p * 0.5f, alpha = 1f - p)
            at(b, s = 1.5f - p * 0.5f, alpha = p)
        }
        add("Ghan " + arrow) { p ->
            val across = dx != 0f
            val q = max(0.001f, p)
            val r = max(0.001f, 1f - p)
            at(
                a,
                if (across) dx * w * p / 2f else 0f,
                if (across) 0f else dy * h * p / 2f,
                sx = if (across) r else 1f,
                sy = if (across) 1f else r
            )
            at(
                b,
                if (across) -dx * w * (1f - p) / 2f else 0f,
                if (across) 0f else -dy * h * (1f - p) / 2f,
                sx = if (across) q else 1f,
                sy = if (across) 1f else q
            )
        }
    }
    return list
}

private val transitionList: List<Transition> by lazy { buildTransitions() }

val transitionNames: List<String> by lazy { transitionList.map { it.name } }

fun drawTransition(canvas: Canvas, index: Int, a: Bitmap, b: Bitmap, progress: Float, w: Float, h: Float) {
    val t = transitionList.getOrNull(index) ?: return
    val p = progress.coerceIn(0f, 1f)
    canvas.save()
    canvas.clipRect(0f, 0f, w, h)
    canvas.drawColor(android.graphics.Color.BLACK)
    t.draw.invoke(Draw(canvas, a, b, w, h), p)
    canvas.restore()
}
