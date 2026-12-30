package com.clipforge.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

private const val COLS = 20
private const val ROWS = 28
private const val TAU = 6.2831855f
private const val DEG = 57.29578f

// ek alag tukda (panchi ya shabd) aur uski jagah
class MotionPiece(val bitmap: Bitmap, val x: Int, val y: Int) {
    val w: Float get() = bitmap.width.toFloat()
    val h: Float get() = bitmap.height.toFloat()
}

// jude hue pixel ka har jhund ek panchi
fun motionBirds(layer: MotionLayer): List<MotionPiece> {
    val part = layer.part
    val w = part.width
    val h = part.height
    val pixels = IntArray(w * h)
    part.getPixels(pixels, 0, w, 0, 0, w, h)
    val seen = BooleanArray(w * h)
    var stack = IntArray(w * h)
    val found = IntArray(w * h)
    val out = ArrayList<MotionPiece>()
    for (start in pixels.indices) {
        if (seen[start] || pixels[start] ushr 24 <= 20) continue
        var top = 0
        var count = 0
        var x0 = w
        var y0 = h
        var x1 = 0
        var y1 = 0
        seen[start] = true
        stack[top++] = start
        while (top > 0) {
            val k = stack[--top]
            val x = k % w
            val y = k / w
            found[count++] = k
            if (x < x0) x0 = x
            if (x > x1) x1 = x
            if (y < y0) y0 = y
            if (y > y1) y1 = y
            for (side in 0 until 4) {
                val m = when (side) {
                    0 -> if (x > 0) k - 1 else -1
                    1 -> if (x < w - 1) k + 1 else -1
                    2 -> k - w
                    else -> k + w
                }
                if (m >= 0 && m < w * h && !seen[m] && pixels[m] ushr 24 > 20) {
                    seen[m] = true
                    stack[top++] = m
                }
            }
        }
        // bahut chhote chheente chhod do
        if (count > layer.width * layer.height * 0.002f && out.size < 24) {
            val bw = x1 - x0 + 1
            val bh = y1 - y0 + 1
            val cut = IntArray(bw * bh)
            for (i in 0 until count) {
                val k = found[i]
                cut[(k / w - y0) * bw + (k % w - x0)] = pixels[k]
            }
            val bitmap = Bitmap.createBitmap(cut, bw, bh, Bitmap.Config.ARGB_8888)
            out.add(MotionPiece(bitmap, layer.box.left + x0, layer.box.top + y0))
        }
    }
    return out
}

// khali jagah se shabd alag karo
fun motionWords(layer: MotionLayer): List<MotionPiece> {
    val part = layer.part
    val w = part.width
    val h = part.height
    val pixels = IntArray(w * h)
    part.getPixels(pixels, 0, w, 0, 0, w, h)
    val gap = layer.width * 0.045f
    fun runs(n: Int, filled: (Int) -> Boolean): List<IntArray> {
        val list = ArrayList<IntArray>()
        var start = -1
        for (i in 0..n) {
            val on = i < n && filled(i)
            if (on && start < 0) start = i
            if (!on && start >= 0) {
                val last = list.lastOrNull()
                if (last != null && start - last[1] < gap) last[1] = i else list.add(intArrayOf(start, i))
                start = -1
            }
        }
        return list
    }
    fun solid(x: Int, y: Int): Boolean = pixels[y * w + x] ushr 24 > 20
    val out = ArrayList<MotionPiece>()
    for (row in runs(h) { y -> (0 until w).any { solid(it, y) } }) {
        for (col in runs(w) { x -> (row[0] until row[1]).any { solid(x, it) } }) {
            val bitmap = Bitmap.createBitmap(part, col[0], row[0], col[1] - col[0], row[1] - row[0])
            out.add(MotionPiece(bitmap, layer.box.left + col[0], layer.box.top + row[0]))
        }
    }
    if (out.size in 2..40) return out
    // ek hi tukda ho to 8 pattiyan
    val n = min(8, w)
    return (0 until n).map { i ->
        val a = i * w / n
        val b = (i + 1) * w / n
        MotionPiece(Bitmap.createBitmap(part, a, 0, max(1, b - a), h), layer.box.left + a, layer.box.top)
    }
}

private fun unit(v: Float): Float = v.coerceIn(0f, 1f)
private fun soft(v: Float): Float {
    val x = unit(v)
    return x * x * (3f - 2f * x)
}

// raaste ke bindu (x, y, x, y ...) par gol-mol chalna
private fun alongPath(path: FloatArray, u: Float, out: FloatArray) {
    val n = path.size / 2 - 1
    if (n <= 0) {
        out[0] = path[0]
        out[1] = path[1]
        return
    }
    val i = min(n - 1, floor(u * n).toInt())
    val f = u * n - i
    for (k in 0..1) {
        val a = path[max(0, min(n, i - 1)) * 2 + k]
        val b = path[i * 2 + k]
        val c = path[(i + 1) * 2 + k]
        val d = path[max(0, min(n, i + 2)) * 2 + k]
        out[k] = 0.5f * (2f * b + (c - a) * f + (2f * a - 5f * b + 4f * c - d) * f * f +
            (3f * b - a - 3f * c + d) * f * f * f)
    }
}

// preview, card aur export teeno isi se banate hain
class MotionPainter(private val clock: MotionClock) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val extra = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val pose = MotionPose()
    private val input = MotionIn(clock)
    private val verts = FloatArray((COLS + 1) * (ROWS + 1) * 2)
    private val off = FloatArray(2)
    private val at = FloatArray(2)
    private val dst = RectF()

    // once = ek baar wale animation ka waqt, keys = (dx, dy) photo ke hisaab se
    fun draw(
        canvas: Canvas,
        layer: MotionLayer,
        index: Int,
        opacity: Float,
        once: Float,
        loop: Boolean,
        keys: FloatArray
    ) {
        val anim = motionAnims.getOrNull(index) ?: return
        input.r = clock.range * layer.width / 360f
        paint.alpha = 255
        paint.colorFilter = null
        val save = if (opacity < 1f) {
            val w = layer.width.toFloat()
            val h = layer.height.toFloat()
            dst.set(-w * 4f, -h * 4f, w * 5f, h * 5f)
            canvas.saveLayerAlpha(dst, (opacity.coerceIn(0f, 1f) * 255f).toInt())
        } else {
            canvas.save()
        }
        if (anim.kind == KIND_FLOW) {
            flow(canvas, layer, anim)
        } else {
            layer.rest?.let { canvas.drawBitmap(it, 0f, 0f, paint) }
            when (anim.kind) {
                KIND_FLY -> fly(canvas, layer, anim, once, loop, keys)
                KIND_GATE -> gate(canvas, layer, anim, once, loop)
                KIND_BEAT -> beat(canvas, layer, anim)
                KIND_FX -> effect(canvas, layer, anim, once, loop)
                KIND_BIRD -> birds(canvas, layer, anim, once, loop, keys)
                else -> shape(canvas, layer, anim)
            }
        }
        canvas.restoreToCount(save)
    }

    private fun progress(once: Float, loop: Boolean, length: Float): Float =
        if (loop) unit((once % (length + 1.2f)) / length) else unit(once / length)

    // photo ke (sx, sy, sw, sh) hisse ko (dx, dy, dw, dh) par banao
    private fun piece(
        canvas: Canvas, layer: MotionLayer,
        sx: Float, sy: Float, sw: Float, sh: Float,
        dx: Float, dy: Float, dw: Float, dh: Float
    ) {
        if (sw <= 0f || sh <= 0f || dw <= 0f || dh <= 0f) return
        canvas.save()
        canvas.translate(dx, dy)
        canvas.scale(dw / sw, dh / sh)
        canvas.clipRect(0f, 0f, sw, sh)
        canvas.drawBitmap(layer.part, -(sx - layer.box.left), -(sy - layer.box.top), paint)
        canvas.restore()
    }

    private fun whole(canvas: Canvas, layer: MotionLayer) {
        canvas.drawBitmap(layer.part, layer.box.left.toFloat(), layer.box.top.toFloat(), paint)
    }

    // beech se bada, chhota, ghuma kar
    private fun placed(canvas: Canvas, layer: MotionLayer, scale: Float, alpha: Float, degrees: Float) {
        val cx = layer.box.exactCenterX()
        val cy = layer.box.exactCenterY()
        canvas.save()
        canvas.rotate(degrees, cx, cy)
        canvas.scale(scale, scale, cx, cy)
        val old = paint.alpha
        paint.alpha = (old * unit(alpha)).toInt()
        whole(canvas, layer)
        paint.alpha = old
        canvas.restore()
    }

    // rang wali roshni: thoda-thoda khiska kar halki parchhaiyan
    private fun glow(canvas: Canvas, layer: MotionLayer, color: Int, radius: Float, strength: Float) {
        extra.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        extra.alpha = (unit(strength) * 45f).toInt()
        for (ring in 1..2) {
            for (i in 0 until 8) {
                val a = i * TAU / 8f
                val r = radius * ring / 2f
                canvas.drawBitmap(
                    layer.part,
                    layer.box.left + cos(a) * r,
                    layer.box.top + sin(a) * r,
                    extra
                )
            }
        }
        extra.colorFilter = null
        extra.alpha = 255
    }

    private fun shape(canvas: Canvas, layer: MotionLayer, anim: MotionAnim) {
        pose.reset()
        anim.pose?.invoke(pose, input)
        val box = layer.box
        val px = if (anim.pivot == 3) box.left.toFloat() else if (anim.pivot == 4) box.right.toFloat() else box.exactCenterX()
        val py = if (anim.pivot == 1) box.bottom.toFloat() else if (anim.pivot == 2) box.top.toFloat() else box.exactCenterY()
        paint.alpha = (pose.alpha.coerceIn(0f, 1f) * 255f).toInt()
        canvas.translate(px + pose.x, py + pose.y)
        canvas.rotate(pose.rot)
        if (pose.skew != 0f) canvas.skew(-pose.skew, 0f)
        canvas.scale(pose.sx, pose.sy)
        canvas.translate(-px, -py)
        val warp = anim.warp
        if (warp == null) {
            whole(canvas, layer)
            return
        }
        val w = layer.part.width.toFloat()
        val h = layer.part.height.toFloat()
        var n = 0
        for (j in 0..ROWS) {
            val v = j.toFloat() / ROWS
            for (i in 0..COLS) {
                val u = i.toFloat() / COLS
                off[0] = 0f
                off[1] = 0f
                input.warp(u, v, off)
                verts[n++] = box.left + u * w + off[0]
                verts[n++] = box.top + v * h + off[1]
            }
        }
        canvas.drawBitmapMesh(layer.part, COLS, ROWS, verts, 0, null, 0, paint)
    }

    // paani: brush wala hissa apni jagah rehta hai, andar ka paani behta hai
    private fun flow(canvas: Canvas, layer: MotionLayer, anim: MotionAnim) {
        val f = anim.flow ?: return
        canvas.drawBitmap(layer.image, 0f, 0f, paint)
        val width = layer.width.toFloat()
        val height = layer.height.toFloat()
        val box = layer.box
        val p = clock.phase
        val r = input.r
        val length = width * 0.09f * f.amp * (0.5f + clock.range / 20f)
        val moving = f.x != 0f || f.y != 0f
        val step = max(3, layer.height / 90)
        val speed = max(abs(f.x), abs(f.y))
        dst.set(0f, 0f, width, height)
        val outer = canvas.saveLayer(dst, null)
        canvas.clipRect(dst)
        val turns = if (moving) 2 else 1
        for (turn in 0 until turns) {
            val phase = if (moving) (p * 0.22f * speed + turn * 0.5f) % 1f else 0f
            val add = Paint()
            add.alpha = if (moving) ((1f - abs(2f * phase - 1f)) * 255f).toInt() else 255
            add.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
            dst.set(0f, 0f, width, height)
            val inner = canvas.saveLayer(dst, add)
            val ox = f.x * (phase - 0.5f) * length * 2f
            val oy = f.y * (phase - 0.5f) * length * 2f
            var y = box.top
            while (y < box.bottom) {
                val h = min(step, box.bottom - y).toFloat()
                val dx = sin(y / width * 38f - p * 2.2f) * r * 0.3f * f.ripple
                val dy = sin(y / width * 55f - p * 3f) * r * 0.12f * f.ripple
                piece(
                    canvas, layer,
                    box.left.toFloat(), y.toFloat(), box.width().toFloat(), h,
                    box.left + ox + dx, y + oy + dy, box.width().toFloat(), h + 0.8f
                )
                y += step
            }
            canvas.restoreToCount(inner)
        }
        // brush ke bahar kuch na dikhe
        extra.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        canvas.drawBitmap(layer.mask, 0f, 0f, extra)
        extra.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        extra.color = Color.WHITE
        if (f.spark) {
            for (i in 0 until 26) {
                val v = sin(p * 3f + i * 2.3f)
                if (v > 0.4f) {
                    extra.alpha = (unit(v - 0.4f) * 255f).toInt()
                    val x = box.left + (i * 97.3f) % box.width()
                    val y = box.top + (i * 53.7f) % box.height()
                    dst.set(x - width * 0.014f * v, y - width * 0.003f, x + width * 0.014f * v, y + width * 0.003f)
                    canvas.drawOval(dst, extra)
                }
            }
        }
        if (f.drop) {
            extra.style = Paint.Style.STROKE
            extra.strokeWidth = width * 0.006f
            for (i in 0 until 3) {
                val t = (p * 0.18f + i / 3f) % 1f
                extra.alpha = ((1f - t) * 150f).toInt()
                for (j in 0 until 3) {
                    val radius = max(0f, t * box.width() * 0.34f - j * width * 0.025f)
                    val x = box.left + box.width() * (0.25f + 0.25f * i)
                    val y = box.top + box.height() * (0.4f + 0.2f * (i % 2))
                    dst.set(x - radius, y - radius * 0.38f, x + radius, y + radius * 0.38f)
                    canvas.drawOval(dst, extra)
                }
            }
            extra.style = Paint.Style.FILL
        }
        extra.xfermode = null
        extra.alpha = 255
        canvas.restoreToCount(outer)
    }

    private fun fly(
        canvas: Canvas, layer: MotionLayer, anim: MotionAnim,
        once: Float, loop: Boolean, keys: FloatArray
    ) {
        val width = layer.width.toFloat()
        val height = layer.height.toFloat()
        val u = progress(once, loop, 5f)
        val used = if (keys.size >= 2) keys else floatArrayOf(0.45f, -0.35f)
        val path = FloatArray(used.size / 2 * 2 + 2)
        for (i in 0 until used.size / 2) {
            path[i * 2 + 2] = used[i * 2] * width
            path[i * 2 + 3] = used[i * 2 + 1] * height
        }
        val r = input.r
        val p = clock.phase
        val box = layer.box
        val cy = box.exactCenterY()
        if (anim.mode == 8) {
            val bits = layer.words
            val n = bits.size
            bits.forEachIndexed { i, q ->
                val each = unit(u * 1.7f - i * 0.7f / n)
                alongPath(path, soft(each), at)
                val live = sin(Math.PI.toFloat() * each)
                canvas.save()
                canvas.translate(q.x + q.w / 2f + at[0], q.y + q.h / 2f + at[1] - live * r * 3f)
                canvas.rotate(sin(each * TAU + i) * 0.25f * live * DEG)
                canvas.drawBitmap(q.bitmap, -q.w / 2f, -q.h / 2f, paint)
                canvas.restore()
            }
            return
        }
        val e = soft(u)
        alongPath(path, e, at)
        var x = at[0]
        var y = at[1]
        var turn = 0f
        var s = 1f
        var fx = 1f
        var alpha = 1f
        val live = sin(Math.PI.toFloat() * u)
        when (anim.mode) {
            1 -> y += sin(e * 14f) * r * 1.6f * live
            2 -> {
                if (u < 1f) fx = 1f - 0.55f * abs(sin(p * 6f))
                y += sin(p * 5f) * r * 0.5f * live
            }
            3 -> turn = e * 720f
            4 -> s = 1f + e * 0.9f
            5 -> alpha = 1f - soft((u - 0.55f) / 0.45f)
            6 -> y -= abs(sin(e * 12.566f)) * r * 4f
            7 -> {
                x += sin(e * 11f) * r * 2.5f * live
                turn = sin(e * 11f) * 0.5f * live * DEG
            }
        }
        paint.alpha = (unit(alpha) * 255f).toInt()
        canvas.translate(box.exactCenterX() + x, cy + y)
        canvas.rotate(turn)
        canvas.scale(s * fx, s)
        canvas.drawBitmap(layer.part, -box.width() / 2f, -box.height() / 2f, paint)
    }

    private fun gate(canvas: Canvas, layer: MotionLayer, anim: MotionAnim, once: Float, loop: Boolean) {
        val e = soft(progress(once, loop, 4f))
        val alpha = 1f - soft((e - 0.82f) / 0.18f)
        if (alpha <= 0f) return
        paint.alpha = (alpha * 255f).toInt()
        val bx = layer.box.left.toFloat()
        val by = layer.box.top.toFloat()
        val bw = layer.box.width().toFloat()
        val bh = layer.box.height().toFloat()
        val cx = layer.box.exactCenterX()
        val cy = layer.box.exactCenterY()
        val half = bw / 2f

        // darwaza: kinare par tika, andar wala sira chhota hota jata hai
        fun door(side: Int, sw: Float, dir: Float) {
            val n = 24
            val th = e * 1.45f
            val c = cos(th)
            val s = sin(th)
            val vy = by + bh * 0.68f
            for (i in 0 until n) {
                val f = (i + 0.5f) / n
                val h = 1f - dir * 0.34f * f * s
                val w = sw / n * c
                val x = if (side < 0) bx + i * w else bx + bw - (i + 1) * w
                val src = if (side < 0) bx + i * sw / n else bx + bw - (i + 1) * sw / n
                piece(canvas, layer, src, by, sw / n, bh, x, vy - (vy - by) * h, w + 0.8f, bh * h)
            }
        }
        when (anim.mode) {
            0 -> {
                door(-1, half, 1f)
                door(1, half, 1f)
            }
            1 -> {
                door(-1, half, -1f)
                door(1, half, -1f)
            }
            2 -> {
                val w = half * (1f - e)
                piece(canvas, layer, bx + e * half, by, w, bh, bx, by, w, bh)
                piece(canvas, layer, bx + half, by, w, bh, bx + half + e * half, by, w, bh)
            }
            3 -> piece(canvas, layer, bx, by + bh * e, bw, bh * (1f - e), bx, by, bw, bh * (1f - e))
            4 -> piece(canvas, layer, bx, by, bw, bh * (1f - e), bx, by + bh * e, bw, bh * (1f - e))
            5 -> {
                val n = 14
                val squeeze = 1f - e * 0.85f
                for (side in 0..1) {
                    for (i in 0 until n) {
                        val src = bx + side * half + i * half / n
                        val f = if (side == 1) half - (n - i) * half / n * squeeze else i * half / n * squeeze
                        val w = half / n * squeeze * (1f + 0.25f * e * sin(i * 2f))
                        piece(canvas, layer, src, by, half / n, bh, bx + side * half + f, by, w + 0.6f, bh)
                    }
                }
            }
            6 -> door(-1, bw, 1f)
            7 -> door(1, bw, 1f)
            8 -> {
                val hh = bh / 2f
                piece(canvas, layer, bx, by, bw, hh, bx, by - e * hh * 1.1f, bw, hh)
                piece(canvas, layer, bx, by + hh, bw, hh, bx, by + hh + e * hh * 1.1f, bw, hh)
            }
            9 -> {
                val hole = Path()
                hole.addCircle(cx, cy, e * hypot(half, bh / 2f), Path.Direction.CW)
                canvas.clipOutPath(hole)
                whole(canvas, layer)
            }
            10 -> {
                paint.alpha = (alpha * (1f - e) * 255f).toInt()
                canvas.scale(1f + e * 0.35f, 1f + e * 0.35f, cx, cy)
                whole(canvas, layer)
            }
            else -> {
                canvas.rotate(-e * 1.7f * DEG, bx, by)
                whole(canvas, layer)
            }
        }
    }

    private fun beat(canvas: Canvas, layer: MotionLayer, anim: MotionAnim) {
        val b = anim.beat ?: return
        val p = clock.phase
        val f = (p * 0.5f / b.per) % 1f
        var k = 0f
        for (x in b.beats) k = max(k, exp(-((f - x) * (f - x)) / 0.004f))
        val s = 1f + k * input.r / layer.width * 2.4f * b.power
        if (b.echo) {
            val q = unit((f - b.beats[0]) * 1.6f)
            if (q > 0f && q < 1f) placed(canvas, layer, 1f + q * 0.3f, (1f - q) * 0.45f, 0f)
        }
        if (b.glow) glow(canvas, layer, Color.rgb(255, 120, 150), layer.width * 0.04f, k)
        placed(canvas, layer, s, 1f, b.sway * sin(p * 1.1f) * 0.006f * DEG)
    }

    private fun effect(canvas: Canvas, layer: MotionLayer, anim: MotionAnim, once: Float, loop: Boolean) {
        val width = layer.width.toFloat()
        val height = layer.height.toFloat()
        val p = clock.phase
        val r = input.r
        val box = layer.box
        val bx = box.left.toFloat()
        val by = box.top.toFloat()
        val bw = box.width().toFloat()
        val bh = box.height().toFloat()
        val cx = box.exactCenterX()
        val cy = box.exactCenterY()
        when (val m = anim.mode) {
            0, 1 -> {
                dst.set(0f, 0f, width, height)
                val save = canvas.saveLayer(dst, null)
                whole(canvas, layer)
                val x = bx - bw * 0.6f + ((p * 0.3f) % 1f) * bw * 2.2f
                val middle = if (m == 1) Color.argb(217, 255, 200, 60) else Color.argb(217, 255, 255, 255)
                extra.shader = LinearGradient(
                    x, by, x + bw * 0.3f, by + bh * 0.15f,
                    intArrayOf(Color.TRANSPARENT, middle, Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP
                )
                extra.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
                canvas.drawRect(dst, extra)
                extra.shader = null
                extra.xfermode = null
                canvas.restoreToCount(save)
            }
            2 -> {
                paint.colorFilter = ColorMatrixColorFilter(hue((p * 40f) % 360f))
                whole(canvas, layer)
                paint.colorFilter = null
            }
            3 -> {
                whole(canvas, layer)
                extra.color = Color.rgb(255, 246, 176)
                extra.strokeWidth = width * 0.006f
                for (i in 0 until 14) {
                    val v = sin(p * 2.5f + i * 1.9f)
                    if (v > 0f) {
                        val x = bx + (i * 83.1f) % bw
                        val y = by + (i * 47.9f) % bh
                        val s = width * 0.028f * v
                        canvas.drawLine(x - s, y, x + s, y, extra)
                        canvas.drawLine(x, y - s, x, y + s, extra)
                    }
                }
            }
            4 -> {
                val e = progress(once, loop, 4f)
                piece(canvas, layer, bx, by, bw * e, bh, bx, by, bw * e, bh)
            }
            5 -> {
                val e = progress(once, loop, 3f)
                piece(canvas, layer, bx, by, bw, bh * e, bx, by, bw, bh * e)
            }
            6 -> {
                val e = soft(progress(once, loop, 3f))
                piece(canvas, layer, cx - bw * e / 2f, by, bw * e, bh, cx - bw * e / 2f, by, bw * e, bh)
            }
            7 -> {
                val e = soft(progress(once, loop, 3f))
                paint.alpha = (e * 255f).toInt()
                canvas.translate(0f, (1f - e) * r * 3f)
                whole(canvas, layer)
            }
            8, 9 -> {
                val dir = if (m == 8) 1f else -1f
                whole(canvas, layer)
                for (i in 0 until 7) {
                    val f = (p * 0.13f + i * 0.143f) % 1f
                    val s = 0.18f + (i % 3) * 0.05f
                    canvas.save()
                    canvas.translate(
                        bx + ((i * 0.37f) % 1f) * bw + sin(p + i * 2f) * r * 2f,
                        by + (if (dir > 0f) f else 1f - f) * bh * 1.5f
                    )
                    canvas.rotate((if (dir > 0f) p + i else sin(p + i) * 0.2f) * DEG)
                    canvas.scale(s, s)
                    canvas.translate(-cx, -cy)
                    paint.alpha = (unit(sin(Math.PI.toFloat() * f)) * 255f).toInt()
                    whole(canvas, layer)
                    canvas.restore()
                }
                paint.alpha = 255
            }
            10 -> {
                for (i in 3 downTo 1) {
                    canvas.save()
                    canvas.translate(sin(p - i * 0.45f) * r * 3f, 0f)
                    paint.alpha = (0.16f * (4 - i) * 255f).toInt()
                    whole(canvas, layer)
                    canvas.restore()
                }
                paint.alpha = 255
                canvas.translate(sin(p) * r * 3f, 0f)
                whole(canvas, layer)
            }
            11 -> {
                glow(canvas, layer, Color.rgb(255, 220, 120), width * (0.03f + 0.05f * abs(sin(p))), 1f)
                whole(canvas, layer)
            }
            else -> {
                val n = 10
                for (i in 0 until n) {
                    val y = if (m == 12) {
                        sin(p * 1.6f - i * 0.7f) * r
                    } else {
                        -(max(0f, sin(p * 1.8f - i * 0.55f)).pow(3)) * r * 2.5f
                    }
                    val x = bx + i * bw / n
                    piece(canvas, layer, x, by, bw / n + 0.5f, bh, x, by + y, bw / n + 0.5f, bh)
                }
            }
        }
    }

    // rang ghumane wala matrix
    private fun hue(degrees: Float): ColorMatrix {
        val a = degrees / DEG
        val c = cos(a)
        val s = sin(a)
        return ColorMatrix(
            floatArrayOf(
                0.213f + c * 0.787f - s * 0.213f, 0.715f - c * 0.715f - s * 0.715f, 0.072f - c * 0.072f + s * 0.928f, 0f, 0f,
                0.213f - c * 0.213f + s * 0.143f, 0.715f + c * 0.285f + s * 0.140f, 0.072f - c * 0.072f - s * 0.283f, 0f, 0f,
                0.213f - c * 0.213f - s * 0.787f, 0.715f - c * 0.715f + s * 0.715f, 0.072f + c * 0.928f + s * 0.072f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    // panchi: pankh phadphadate hain, har ek alag
    private fun birds(
        canvas: Canvas, layer: MotionLayer, anim: MotionAnim,
        once: Float, loop: Boolean, keys: FloatArray
    ) {
        val width = layer.width.toFloat()
        val height = layer.height.toFloat()
        val p = clock.phase
        val r = input.r
        val m = anim.mode
        var path: FloatArray? = null
        var u = 0f
        if (keys.size >= 2) {
            val points = FloatArray(keys.size / 2 * 2 + 2)
            for (i in 0 until keys.size / 2) {
                points[i * 2 + 2] = keys[i * 2] * width
                points[i * 2 + 3] = keys[i * 2 + 1] * height
            }
            path = points
            u = if (loop) (once * 0.16f) % 1f else unit(once * 0.16f)
        }
        layer.birds.forEachIndexed { i, q ->
            val beat = sin(p * 5.2f * anim.rate + i * 1.9f) * (if (m == 1) 0.45f else 1f)
            var x = 0f
            var y = 0f
            var s = 1f
            var alpha = 1f
            var turn = 0f
            val route = path
            if (route != null) {
                alongPath(route, soft(u), at)
                x = at[0]
                y = at[1] + sin(p * 2f + i) * r
            } else {
                val t = p * 0.5f + i * 0.7f
                x = sin(t * 0.55f) * r * 4f
                y = sin(t * 1.1f) * r * 1.6f
                when (m) {
                    2 -> {
                        x = cos(t) * width * 0.16f
                        y = sin(t) * height * 0.11f
                        turn = cos(t) * 0.2f * DEG
                    }
                    3 -> {
                        x = sin(t) * r
                        y = sin(t * 2.3f) * r * 2f
                    }
                    4 -> {
                        x = sin(t * 0.5f) * width * 0.22f
                        y = sin(t * 2f) * height * 0.09f
                    }
                    5, 6 -> {
                        var f = (p * 0.11f + i * 0.03f) % 1f
                        if (m == 6) f = 1f - f
                        s = 1.15f - f * 0.9f
                        x = f * width * 0.3f
                        y = -f * height * 0.3f
                        alpha = min(1f, (1f - f) * 5f)
                    }
                    7 -> {
                        val e = soft((p * 0.14f + i * 0.05f) % 1.5f)
                        y = -(1f - e) * height * 0.45f
                        x = -(1f - e) * width * 0.3f
                    }
                    8 -> {
                        x = 0f
                        y = beat * r * 0.5f
                    }
                    9 -> {
                        x = cos(t + i * 3.1416f) * r * 5f
                        y = sin(t * 2f + i * 3.1416f) * r * 2f
                    }
                }
            }
            val calm = if (m == 7) unit(1f - (((p * 0.14f + i * 0.05f) % 1.5f) - 0.85f) * 6f) else 1f
            val n = 18
            val sw = q.w / n
            // beech se door wala hissa zyada upar-neeche
            fun wing(v: Float): Float {
                val e = max(0f, abs(v) - 0.14f) / 0.86f
                return -beat * calm * e.pow(1.3f) * q.h * 0.42f
            }
            paint.alpha = (unit(alpha) * 255f).toInt()
            canvas.save()
            canvas.translate(q.x + q.w / 2f + x, q.y + q.h / 2f + y - beat * q.h * 0.05f * calm)
            canvas.rotate(turn)
            canvas.scale(s, s)
            for (k in 0 until n) {
                val f = (k + 0.5f) / n * 2f - 1f
                val e = max(0f, abs(f) - 0.14f) / 0.86f
                val tall = q.h * (1f - 0.12f * abs(beat) * e * calm)
                val y0 = wing(k.toFloat() / n * 2f - 1f)
                val y1 = wing((k + 1f) / n * 2f - 1f)
                canvas.save()
                canvas.translate(-q.w / 2f + k * sw, y0)
                canvas.skew(0f, (y1 - y0) / sw)
                canvas.scale(1f, tall / q.h)
                canvas.translate(0f, -q.h / 2f)
                canvas.clipRect(0f, 0f, sw + 0.7f, q.h)
                canvas.drawBitmap(q.bitmap, -k * sw, 0f, paint)
                canvas.restore()
            }
            canvas.restore()
        }
        paint.alpha = 255
    }
}
