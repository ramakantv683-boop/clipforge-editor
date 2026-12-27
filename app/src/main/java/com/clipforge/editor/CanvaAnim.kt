package com.clipforge.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import java.util.WeakHashMap
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

// 216 Canva style animations. v = how much of the element has arrived (0..1).

private const val CV_PI = PI.toFloat()
private const val CV_TAU = CV_PI * 2f

class CanvaFx(val fam: String, val kind: String, val dx: Float, val dy: Float, val i: Int)

class CanvaDef(val no: Int, val name: String, val cat: String, val fx: CanvaFx)

private fun cvl(v: Float) = if (v < 0f) 0f else if (v > 1f) 1f else v
private fun cvEase(t: Float) = t * t * (3f - 2f * t)

// the v that makes the movement on screen go at a steady speed
fun canvaUnease(e: Float): Float = 0.5f - sin(asin(1f - 2f * cvl(e)) / 3f)

private fun cvRnd(i: Int): Float {
    val x = sin(i * 127.1 + 311.7) * 43758.5453
    return (x - floor(x)).toFloat()
}

private class CvFamily(val name: String, val kind: String, val variants: List<Triple<String, Float, Float>>, val styled: Boolean)

private val cvDirs = listOf(
    Triple("Right", 1f, 0f), Triple("Left", -1f, 0f), Triple("Upar", 0f, -1f), Triple("Neeche", 0f, 1f),
    Triple("Kona 1", 0.71f, -0.71f), Triple("Kona 2", -0.71f, -0.71f),
    Triple("Kona 3", 0.71f, 0.71f), Triple("Kona 4", -0.71f, 0.71f)
)

private fun cvStyles(vararg names: String) = names.map { Triple(it, 0f, 0f) }

private fun cvFamilies(): List<CvFamily> {
    fun d(name: String, kind: String, n: Int) = CvFamily(name, kind, cvDirs.take(n), false)
    fun s(name: String, kind: String, vararg v: String) = CvFamily(name, kind, cvStyles(*v), true)
    return listOf(
        d("Gradient Pixel", "pixel", 8),
        d("Gradient Soft", "soft", 8),
        d("Brush", "brush", 8),
        s("Ink", "ink", "Boondein", "Kinare Se", "Beech Se", "Neeche Se", "Upar Se", "Chheente"),
        s("Digital", "digital", "Slice", "Patli Slice", "Moti Slice", "Khadi Slice", "Khadi Patli", "RGB", "Block", "Scan"),
        d("Rise Trail", "trail", 8),
        d("Baseline", "base", 4),
        d("Drift Frame", "drift", 8),
        d("Tectonic", "tect", 8),
        s("Blur", "blur", "Saaf", "Paas Se", "Door Se", "Ghoom Ke", "Choda", "Lamba"),
        s("Succession", "succ", "Bahar Se", "Andar Se", "Teen Kadam", "Paanch Kadam", "Ghoomta", "Jhatka"),
        s("Breathe", "breathe", "Andar Parat", "Bahar Parat", "Gol Parat", "Ghoomti Parat", "Chaukor Parat", "Heera Parat"),
        d("Fade Patti", "strip", 8)
    )
}

val canvaFamilyNames: List<String> by lazy { cvFamilies().map { it.name } }

val canvaDefs: List<CanvaDef> by lazy {
    val list = ArrayList<CanvaDef>(220)
    val fams = cvFamilies()
    fun add(name: String, cat: String, f: CvFamily, k: Int) {
        val v = f.variants[k]
        list.add(CanvaDef(2001 + list.size, name, cat, CanvaFx(f.name, f.kind, v.second, v.third, k)))
    }
    for ((cat, suffix) in listOf("Entry" to " In", "Exit" to " Out")) {
        for (f in fams) for (k in f.variants.indices) add(f.name + " " + f.variants[k].first + suffix, cat, f, k)
    }
    val loops = listOf(
        Triple("Drift", "drift", 8), Triple("Breathe", "breathe", 6), Triple("Digital", "digital", 8),
        Triple("Blur", "blur", 6), Triple("Tectonic", "tect", 4)
    )
    for ((name, kind, n) in loops) {
        val f = fams.first { it.kind == kind }
        for (k in 0 until n) add(name + " " + f.variants[k].first + " Loop", "Loop", f, k)
    }
    list
}

// how far a loop goes from the resting picture
fun canvaLoopDepth(fx: CanvaFx): Float = when (fx.kind) {
    "drift" -> 0.7f
    "breathe" -> 0.55f
    "digital" -> 0.45f
    "blur" -> 0.55f
    else -> 0.6f
}

// ---------------- blur and colour helpers ----------------

private val cvBlurCache = WeakHashMap<Bitmap, Array<Bitmap>>()

// copies of the picture, each softer than the one before, with a 15% clear border
private fun cvBlurLevels(img: Bitmap): Array<Bitmap> = synchronized(cvBlurCache) {
    cvBlurCache.getOrPut(img) {
        val big = max(img.width, img.height).toFloat()
        val w = max(2, (img.width * 160 / big).toInt())
        val h = max(2, (img.height * 160 / big).toInt())
        val pad = Bitmap.createBitmap((w * 1.3f).toInt(), (h * 1.3f).toInt(), Bitmap.Config.ARGB_8888)
        Canvas(pad).drawBitmap(
            img, null, RectF(w * 0.15f, h * 0.15f, w * 1.15f, h * 1.15f), Paint(Paint.FILTER_BITMAP_FLAG)
        )
        fun half(b: Bitmap) = Bitmap.createScaledBitmap(b, max(2, b.width / 2), max(2, b.height / 2), true)
        val l1 = half(pad)
        val l2 = half(l1)
        val l3 = half(l2)
        val l4 = half(l3)
        arrayOf(pad, l1, l2, l3, l4)
    }
}

// amount 0..1
private fun cvDrawBlur(c: Canvas, img: Bitmap, w: Float, h: Float, amount: Float, alpha: Float, paint: Paint) {
    val dst = RectF(-w / 2f, -h / 2f, w / 2f, h / 2f)
    if (amount <= 0.02f) {
        paint.alpha = (cvl(alpha) * 255f).toInt()
        c.drawBitmap(img, null, dst, paint)
        return
    }
    val levels = cvBlurLevels(img)
    val pos = cvl(amount) * (levels.size - 1)
    val low = pos.toInt().coerceIn(0, levels.size - 2)
    val mix = pos - low
    val outer = RectF(-w * 0.65f, -h * 0.65f, w * 0.65f, h * 0.65f)
    paint.alpha = (cvl(alpha * (1f - mix * mix)) * 255f).toInt()
    c.drawBitmap(levels[low], null, outer, paint)
    paint.alpha = (cvl(alpha * mix) * 255f).toInt()
    c.drawBitmap(levels[low + 1], null, outer, paint)
}

private fun cvSwap(green: Boolean) = ColorMatrixColorFilter(
    ColorMatrix(
        if (green) floatArrayOf(
            0f, 0f, 1f, 0f, 0f,
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        ) else floatArrayOf(
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            1f, 0f, 0f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

// ---------------- drawing ----------------

// draws the element (w x h, centred on 0,0) when v of it has arrived
fun drawCanva(c: Canvas, img: Bitmap, w: Float, h: Float, fx: CanvaFx, v: Float, alpha: Float, loop: Boolean, paint: Paint) {
    val full = RectF(-w / 2f, -h / 2f, w / 2f, h / 2f)
    val size = max(w, h)

    fun put(dx: Float = 0f, dy: Float = 0f, sx: Float = 1f, sy: Float = sx, al: Float = 1f, turn: Float = 0f) {
        if (al <= 0f) return
        c.save()
        c.translate(dx * w, dy * h)
        c.rotate(turn * 180f / CV_PI)
        c.scale(sx, sy)
        paint.alpha = (alpha * cvl(al) * 255f).toInt()
        c.drawBitmap(img, null, full, paint)
        c.restore()
    }

    if (v >= 0.999f) {
        put()
        return
    }
    if (v <= 0.001f && !loop) return
    val e = cvEase(v)
    val q = 1f - e

    when (fx.kind) {
        "trail" -> for (k in 3 downTo 0) {
            val p = cvEase(cvl(v * 1.5f - k * 0.16f))
            val al = if (k > 0) (1f - 0.25f * k) * cvl(v * 3f) * (1f - cvl(v * 4f - 3f)) else cvl(v * 2.5f)
            put(-fx.dx * (1f - p) * 0.55f, -fx.dy * (1f - p) * 0.55f, al = al)
        }

        "base" -> {
            c.save()
            if (fx.dx != 0f) {
                if (fx.dx > 0f) c.clipRect(-w / 2f, -h, w * 1.5f, h) else c.clipRect(-w * 1.5f, -h, w / 2f, h)
            } else {
                if (fx.dy < 0f) c.clipRect(-w, -h * 1.5f, w, h / 2f) else c.clipRect(-w, -h / 2f, w, h * 1.5f)
            }
            for (k in 3 downTo 0) {
                val p = cvEase(cvl(v * 1.45f - k * 0.15f))
                val al = if (k > 0) (1f - 0.25f * k) * (1f - cvl(v * 4f - 3f)) else 1f
                put(-fx.dx * (1f - p), -fx.dy * (1f - p), al = al)
            }
            c.restore()
            val line = Paint()
            line.color = 0xFF22D3EE.toInt()
            line.alpha = (alpha * (1f - cvl(v * 4f - 3f)) * 255f).toInt()
            val t = size * 0.02f
            if (fx.dx != 0f) {
                val x = if (fx.dx > 0f) -w / 2f - t else w / 2f
                c.drawRect(x, -h / 2f, x + t, h / 2f, line)
            } else {
                val y = if (fx.dy < 0f) h / 2f else -h / 2f - t
                c.drawRect(-w / 2f, y, w / 2f, y + t, line)
            }
        }

        "drift" -> {
            put(fx.dx * q * 0.18f, fx.dy * q * 0.18f, al = cvl(v * 2f) * (0.35f + 0.65f * e))
            put(-fx.dx * q * 0.35f, -fx.dy * q * 0.35f, al = cvl(v * 2f) * 0.4f * q * 3f)
        }

        "tect" -> for (k in 3 downTo 0) {
            val lag = q * (0.3f + k * 0.22f)
            put(-fx.dx * lag, -fx.dy * lag, al = if (k > 0) 0.5f - k * 0.1f else cvl(v * 2f))
        }

        "blur", "succ" -> {
            val i = fx.i
            var sx = 1f
            var sy = 1f
            var turn = 0f
            val al: Float
            val amount: Float
            if (fx.kind == "blur") {
                sx = when (i) { 1 -> 1f + q * 0.8f; 2 -> 1f - q * 0.6f; 4 -> 1f + q; else -> 1f }
                sy = when (i) { 1 -> 1f + q * 0.8f; 2 -> 1f - q * 0.6f; 5 -> 1f + q; else -> 1f }
                if (i == 3) turn = q * 2.2f
                al = cvl(v * 1.8f)
                amount = q
            } else {
                val steps = if (i == 2) 3 else if (i == 3) 5 else 0
                val s = if (steps > 0) cvEase(ceil(v * steps) / steps) else e
                val j = 1f - s
                val size2 = when (i) {
                    0 -> 1f + j * 1.4f
                    1 -> 1f - j * 0.85f
                    2, 3 -> 0.35f + s * 0.65f
                    4 -> 0.3f + s * 0.7f
                    else -> 1f + sin(v * CV_PI * 5f) * j * 0.45f
                }
                sx = size2
                sy = size2
                if (i == 4) turn = j * 4f
                al = cvl(v * 1.6f)
                amount = q * 0.65f
            }
            c.save()
            c.rotate(turn * 180f / CV_PI)
            c.scale(sx, sy)
            cvDrawBlur(c, img, w, h, amount, alpha * al, paint)
            c.restore()
        }

        "breathe" -> {
            val i = fx.i
            for (k in 0 until 4) {
                val p = cvEase(cvl(v * 1.6f - k * 0.2f))
                if (p <= 0f) continue
                val s = if (k == 0) 0.4f + 0.6f * p
                else if (i == 1) 1f + (1f - p) * 0.3f * k
                else p * (1f - k * 0.2f) + (1f - p) * 0.1f
                c.save()
                if (i == 2 || i == 4 || i == 5) {
                    val r = size / 2f * (1.45f - k * 0.28f) * (if (k > 0) 1f else 1.1f)
                    val path = Path()
                    when (i) {
                        2 -> path.addCircle(0f, 0f, if (k > 0) r else size, Path.Direction.CW)
                        4 -> path.addRect(-r, -r, r, r, Path.Direction.CW)
                        else -> {
                            path.moveTo(0f, -r * 1.4f)
                            path.lineTo(r * 1.4f, 0f)
                            path.lineTo(0f, r * 1.4f)
                            path.lineTo(-r * 1.4f, 0f)
                            path.close()
                        }
                    }
                    c.clipPath(path)
                }
                val sc = if (i >= 2) p * 0.4f + 0.6f else s
                val al = if (k == 0) cvl(v * 2f) * 0.6f + 0.4f * cvl(v * 4f - 3f) else 0.6f * (1f - cvl(v * 3f - 2f))
                put(sx = sc, al = al, turn = if (i == 3) (1f - p) * (k + 1) * 0.6f else 0f)
                c.restore()
            }
            if (v > 0.8f) put(al = cvl(v * 5f - 4f))
        }

        "digital" -> cvDigital(c, img, w, h, fx.i, v, q, alpha, paint)

        else -> cvMasked(c, img, w, h, fx, v, alpha, paint)
    }
}

private fun cvDigital(c: Canvas, img: Bitmap, w: Float, h: Float, i: Int, v: Float, q: Float, alpha: Float, paint: Paint) {
    val full = RectF(-w / 2f, -h / 2f, w / 2f, h / 2f)
    fun shifted(dx: Float, al: Float) {
        paint.alpha = (alpha * cvl(al) * 255f).toInt()
        c.save()
        c.translate(dx * w, 0f)
        c.drawBitmap(img, null, full, paint)
        c.restore()
    }
    if (i == 5) {
        for ((k, green) in listOf(-1f to true, 1f to false)) {
            paint.colorFilter = cvSwap(green)
            shifted(k * q * 0.2f * (sin(v * 40f) + 0.3f), v * 0.6f)
        }
        paint.colorFilter = null
        shifted(sin(v * 55f) * q * 0.04f, v * 1.5f)
        return
    }
    val vertical = i == 3 || i == 4
    val n = when (i) { 0, 3 -> 9; 1, 4 -> 18; 2 -> 5; 6 -> 9; else -> 24 }
    val across = if (i == 6) n else 1
    val flick = floor(v * 14f).toInt()
    for (j in 0 until n) {
        for (m in 0 until across) {
            val show = cvl(v * 2.2f - cvRnd(j * 13 + m * 7 + i) * 1.1f)
            if (show <= 0f) continue
            val jit = (cvRnd(j * 31 + m + flick) - 0.5f) * q * (if (i == 6) 0.3f else 0.9f)
            paint.alpha = (alpha * cvl(show * 2f) * 255f).toInt()
            if (i == 6) {
                val dw = w / n
                val dh = h / n
                val src = Rect(m * img.width / n, j * img.height / n, (m + 1) * img.width / n, (j + 1) * img.height / n)
                val x = -w / 2f + m * dw + jit * w
                val y = -h / 2f + j * dh
                c.drawBitmap(img, src, RectF(x, y, x + dw + 0.6f, y + dh + 0.6f), paint)
            } else if (vertical) {
                val dw = w / n
                val src = Rect(j * img.width / n, 0, (j + 1) * img.width / n, img.height)
                val x = -w / 2f + j * dw
                val y = -h / 2f + jit * h
                c.drawBitmap(img, src, RectF(x, y, x + dw + 0.6f, y + h), paint)
            } else {
                val dh = h / n
                val src = Rect(0, j * img.height / n, img.width, (j + 1) * img.height / n)
                val move = if (i == 7) (1f - show) * (if (j % 2 == 1) 1f else -1f) * 0.12f else jit
                val x = -w / 2f + move * w
                val y = -h / 2f + j * dh
                c.drawBitmap(img, src, RectF(x, y, x + w, y + dh + 0.6f), paint)
            }
        }
    }
}

// the element shows only where the growing mask is
private fun cvMasked(c: Canvas, img: Bitmap, w: Float, h: Float, fx: CanvaFx, v: Float, alpha: Float, paint: Paint) {
    val full = RectF(-w / 2f, -h / 2f, w / 2f, h / 2f)
    val layer = Paint()
    layer.alpha = (cvl(alpha) * 255f).toInt()
    val saved = c.saveLayer(full, layer)
    c.clipRect(full)
    val m = Paint(Paint.ANTI_ALIAS_FLAG)
    m.color = 0xFF000000.toInt()
    fun fade(a: Float) {
        m.alpha = (cvl(a) * 255f).toInt()
    }
    val angle = atan2(fx.dy, fx.dx) * 180f / CV_PI
    val cover = hypot(w, h)

    when (fx.kind) {
        "pixel" -> {
            val g = 14
            val dw = w / g
            val dh = h / g
            for (x in 0 until g) {
                for (y in 0 until g) {
                    val u = ((x + 0.5f) / g - 0.5f) * fx.dx + ((y + 0.5f) / g - 0.5f) * fx.dy + 0.5f
                    val k = cvl((v * 1.7f - u - ((x + y) % 2) * 0.22f - cvRnd(x * 17 + y) * 0.12f) * 4f)
                    if (k <= 0f) continue
                    fade(k)
                    val left = -w / 2f + x * dw
                    val top = -h / 2f + y * dh
                    c.drawRect(left, top, left + dw + 0.6f, top + dh + 0.6f, m)
                }
            }
        }

        "soft" -> {
            val x = sign(fx.dx) * w / 2f
            val y = sign(fx.dy) * h / 2f
            val p = v * 1.6f - 0.3f
            if (p + 0.3f > 0f) {
                val from = cvl(p - 0.3f)
                val to = max(from + 0.001f, cvl(p + 0.3f))
                m.shader = LinearGradient(
                    -x, -y, x, y,
                    intArrayOf(0xFF000000.toInt(), 0xFF000000.toInt(), 0, 0),
                    floatArrayOf(0f, from, to, 1f),
                    Shader.TileMode.CLAMP
                )
                c.drawRect(full, m)
                m.shader = null
            }
        }

        "strip" -> {
            c.rotate(angle)
            val strip = cover / 7f
            for (j in 0 until 7) {
                val k = cvl(v * 2.4f - j * 0.22f)
                if (k <= 0f) continue
                fade(k)
                c.drawRect(-cover / 2f + j * strip, -cover / 2f, -cover / 2f + (j + 1) * strip + 0.6f, cover / 2f, m)
            }
            c.rotate(-angle)
        }

        "brush" -> {
            c.rotate(angle)
            val rows = 26
            val row = cover / rows
            val left = -cover / 2f
            for (j in 0 until rows) {
                val len = cvl(v * 1.5f - cvRnd(j * 3) * 0.45f) * cover * (1f + cvRnd(j) * 0.04f + 0.09f)
                if (len <= 0f) continue
                val y = -cover / 2f + j * row
                val path = Path()
                path.moveTo(left, y)
                path.lineTo(left + len, y + row * 0.3f)
                path.lineTo(left + len - cover * 0.09f, y + row * 0.6f)
                path.lineTo(left + len * 0.96f, y + row + 0.6f)
                path.lineTo(left, y + row + 0.6f)
                path.close()
                c.drawPath(path, m)
            }
            c.rotate(-angle)
        }

        else -> {
            val i = fx.i
            val count = if (i == 5) 60 else 16
            val grow = floatArrayOf(0.3f, 0.55f, 0.75f, 0.8f, 0.8f, 0.2f)[i]
            val size = max(w, h)
            for (j in 0 until count) {
                var x = cvRnd(j * 5 + i)
                var y = cvRnd(j * 9 + i + 3)
                when (i) {
                    1 -> {
                        val t = j * CV_TAU / count
                        x = 0.5f + cos(t) * 0.55f
                        y = 0.5f + sin(t) * 0.55f
                    }
                    2 -> {
                        x = 0.5f + (x - 0.5f) * 0.35f
                        y = 0.5f + (y - 0.5f) * 0.35f
                    }
                    3 -> {
                        x = j.toFloat() / count
                        y = 1f - y * 0.2f
                    }
                    4 -> {
                        x = j.toFloat() / count
                        y *= 0.2f
                    }
                }
                val r = size * cvl(v * 1.35f - cvRnd(j + 40) * 0.35f) * grow
                if (r <= 0f) continue
                val bx = (x - 0.5f) * w
                val by = (y - 0.5f) * h
                val path = Path()
                for (s in 0..12) {
                    val t = s * CV_TAU / 12f
                    val rr = r * (0.8f + cvRnd(j * 13 + s % 12) * 0.4f)
                    if (s == 0) path.moveTo(bx + cos(t) * rr, by + sin(t) * rr)
                    else path.lineTo(bx + cos(t) * rr, by + sin(t) * rr)
                }
                path.close()
                c.drawPath(path, m)
            }
            if (v > 0.85f) {
                fade((v - 0.85f) * 7f)
                c.drawRect(full, m)
            }
        }
    }

    val cut = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    cut.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
    c.drawBitmap(img, null, full, cut)
    c.restoreToCount(saved)
}
