package com.clipforge.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// Animation2: brush wale hisse (ya poori photo) ke 80+ animations

val motionEaseNames = listOf("Smooth", "Natural hawa", "Ruk-ruk ke", "Linear")

private const val PI_F = PI.toFloat()

private fun motionWave(kind: Int, p: Float): Float = when (kind) {
    0 -> sin(p)
    1 -> (sin(p) + 0.3f * sin(p * 0.53f + 1.3f) + 0.12f * sin(p * 1.71f)) / 1.3f
    2 -> sin(sin(p) * PI_F / 2f)
    else -> 2f / PI_F * asin(sin(p).coerceIn(-1f, 1f))
}

// speed, range, angle aur easing: sab dheere dheere target tak jate hain
class MotionClock {
    var speed = 0.7f
    var range = 10f
    var angle = 3.5f
    var targetSpeed = 0.7f
    var targetRange = 10f
    var targetAngle = 3.5f
    var targetEase = 1
    var phase = 0f
        private set
    private val mix = floatArrayOf(0f, 1f, 0f, 0f)

    fun step(seconds: Float) {
        val dt = seconds.coerceIn(0f, 0.05f)
        val k = 1f - exp(-dt * 5f)
        speed += (targetSpeed - speed) * k
        range += (targetRange - range) * k
        angle += (targetAngle - angle) * k
        for (i in mix.indices) mix[i] += ((if (i == targetEase) 1f else 0f) - mix[i]) * k
        phase += dt * speed * 2f
    }

    // export ke liye: seedha values aur waqt
    fun fixed(newSpeed: Float, newRange: Float, newAngle: Float, ease: Int, seconds: Float) {
        speed = newSpeed
        range = newRange
        angle = newAngle
        for (i in mix.indices) mix[i] = if (i == ease) 1f else 0f
        phase = seconds * newSpeed * 2f
    }

    fun wave(p: Float): Float {
        var out = 0f
        for (i in mix.indices) if (mix[i] > 0.0005f) out += mix[i] * motionWave(i, p)
        return out
    }
}

// ek frame ki halat
class MotionPose {
    var x = 0f
    var y = 0f
    var rot = 0f
    var sx = 1f
    var sy = 1f
    var skew = 0f
    var alpha = 1f
    fun reset() {
        x = 0f
        y = 0f
        rot = 0f
        sx = 1f
        sy = 1f
        skew = 0f
        alpha = 1f
    }
}

// r = range (pixel), a = angle (degree), p = waqt
class MotionIn(val clock: MotionClock) {
    var r = 0f
    val a: Float get() = clock.angle
    val p: Float get() = clock.phase
    fun w(x: Float): Float = clock.wave(x)
}

// pivot: 0 beech, 1 neeche, 2 upar, 3 baayein, 4 daayein
// warp: hisse ke andar (u,v = 0..1) har bindu ko khiskao, o[0]=x, o[1]=y
class MotionAnim(
    val name: String,
    val cat: String,
    val pivot: Int,
    val pose: (MotionPose.(MotionIn) -> Unit)? = null,
    val warp: (MotionIn.(Float, Float, FloatArray) -> Unit)? = null
)

val motionCats = listOf("Sab", "Hawa", "Lehar", "Jhoola", "Float", "Saans", "Ghoomna", "Chamak")

val motionAnims: List<MotionAnim> = buildList {
    fun move(name: String, cat: String, pivot: Int = 0, pose: MotionPose.(MotionIn) -> Unit) {
        add(MotionAnim(name, cat, pivot, pose = pose))
    }
    fun bend(name: String, cat: String, warp: MotionIn.(Float, Float, FloatArray) -> Unit) {
        add(MotionAnim(name, cat, 0, warp = warp))
    }

    // ----- Hawa: ek sira pakda hua, baaki hile -----
    fun wind(name: String, power: Float, rate: Float, lag: Float) = bend(name, "Hawa") { _, v, o ->
        val h = 1f - v
        o[0] = w(p * rate - h * lag) * r * power * h * h
    }
    wind("Halki hawa", 0.8f, 0.7f, 0.8f)
    wind("Tez hawa", 1.6f, 1.5f, 1.4f)
    wind("Aandhi", 2.6f, 2.4f, 2.2f)
    wind("Phool jhoomna", 1.4f, 0.9f, 0.3f)
    wind("Ghaas lehar", 1.2f, 1.2f, 3.5f)
    bend("Kamal jhoomna", "Hawa") { u, v, o ->
        val h = 1f - v
        o[0] = w(p * 0.8f + u * 1.5f) * r * 1.3f * h
        o[1] = w(p * 1.1f + u * 3f) * r * 0.3f * h
    }
    bend("Hawa ke jhonke", "Hawa") { _, v, o ->
        val h = 1f - v
        val gust = max(0f, w(p * 0.35f))
        o[0] = (w(p * 1.8f - h * 2f) * 0.5f + 1.2f) * gust * r * h * h
    }
    bend("Upar se latki", "Hawa") { _, v, o -> o[0] = w(p * 0.9f - v * 1.6f) * r * 1.4f * v * v }
    bend("Ladi jhoole", "Hawa") { u, v, o -> o[0] = w(p * 0.9f - v * 2.5f + u * 4f) * r * v }
    bend("Bel lehrana", "Hawa") { _, v, o -> o[0] = w(p - v * 7f) * r * 0.8f * v }
    bend("Baayein se daali", "Hawa") { u, _, o -> o[1] = w(p * 0.8f - u * 1.2f) * r * 1.4f * u * u }
    bend("Daayein se daali", "Hawa") { u, _, o ->
        val k = 1f - u
        o[1] = w(p * 0.8f - k * 1.2f) * r * 1.4f * k * k
    }
    bend("Patte phadfad", "Hawa") { u, v, o ->
        o[0] = w(p * 3f + u * 9f + v * 5f) * r * 0.25f
        o[1] = w(p * 3.4f + u * 5f + v * 9f) * r * 0.25f
    }
    bend("Dono taraf", "Hawa") { u, v, o -> o[0] = (u - 0.5f) * w(p * 0.9f) * r * 2.4f * (1f - v) }
    bend("Dheemi hawa", "Hawa") { u, v, o ->
        o[0] = w(p * 0.45f + v * 2f) * r * 0.6f * (1f - v)
        o[1] = w(p * 0.35f + u * 2f) * r * 0.3f
    }

    // ----- Lehar -----
    bend("Lehrana", "Lehar") { _, v, o -> o[0] = sin(p * 1.2f - v * 5f) * r * 0.6f * v }
    fun flag(name: String, fromLeft: Boolean, waves: Float, rate: Float) = bend(name, "Lehar") { u, _, o ->
        val k = if (fromLeft) u else 1f - u
        o[1] = sin(p * rate - k * waves) * r * k
    }
    flag("Jhanda", true, 6f, 1.6f)
    flag("Jhanda ulta", false, 6f, 1.6f)
    flag("Chunni udna", true, 9f, 2.2f)
    flag("Dheema jhanda", true, 3.5f, 0.8f)
    fun water(name: String, waves: Float, rate: Float, power: Float) = bend(name, "Lehar") { _, v, o ->
        o[0] = w(p * rate + v * waves) * r * power
    }
    water("Paani lehar", 9f, 1.2f, 0.45f)
    water("Paani tez", 14f, 2.6f, 0.45f)
    water("Halki ripple", 20f, 1.4f, 0.18f)
    water("Saap chaal", 6f, 1.6f, 1.1f)
    bend("Aadi lehar", "Lehar") { u, _, o -> o[1] = w(p * 1.2f - u * 8f) * r * 0.6f }
    bend("Parda", "Lehar") { u, v, o -> o[0] = w(p * 0.8f + u * 9f) * r * 0.7f * v }
    bend("Gol lehar", "Lehar") { u, v, o ->
        val dx = u - 0.5f
        val dy = v - 0.5f
        val d = sqrt(dx * dx + dy * dy) + 0.001f
        val s = sin(d * 22f - p * 2f) * r * 0.45f
        o[0] = dx / d * s
        o[1] = dy / d * s
    }
    bend("Jharna", "Lehar") { u, v, o ->
        o[1] = sin(v * 16f - p * 3f + u * 3f) * r * 0.5f
        o[0] = sin(v * 9f - p * 2f) * r * 0.15f
    }
    bend("Dhuan uthna", "Lehar") { u, v, o ->
        val h = 1f - v
        o[0] = sin(p * 1.3f - h * 7f + u * 2f) * r * 1.2f * h
        o[1] = sin(p - h * 5f) * r * 0.4f * h
    }
    bend("Jelly lehar", "Lehar") { u, v, o ->
        o[0] = sin(p * 2f + v * 6f) * r * 0.4f
        o[1] = sin(p * 2f + u * 6f) * r * 0.4f
    }
    bend("Zigzag", "Lehar") { _, v, o -> o[0] = 2f / PI_F * asin(sin(v * 18f - p * 2f).coerceIn(-1f, 1f)) * r * 0.5f }

    // ----- Jhoola -----
    move("Latakta jhoola", "Jhoola", 2) { m -> rot = m.w(m.p * 0.8f) * m.a }
    move("Ghanti", "Jhoola", 2) { m -> rot = m.w(m.p * 1.8f) * m.a * 1.6f }
    move("Diya latakna", "Jhoola", 2) { m ->
        rot = m.w(m.p * 0.55f) * m.a * 0.8f
        y = m.w(m.p * 1.1f) * m.r * 0.2f
    }
    move("Toran", "Jhoola", 2) { m ->
        rot = m.w(m.p) * m.a * 0.5f
        sy = 1f + m.w(m.p * 1.6f) * m.r * 0.002f
    }
    move("Jhoomar", "Jhoola", 2) { m ->
        rot = m.w(m.p * 0.7f) * m.a * 0.7f
        sx = 1f - abs(m.w(m.p * 0.5f)) * 0.08f
    }
    move("Ooncha jhoola", "Jhoola", 2) { m -> rot = m.w(m.p * 0.6f) * m.a * 3f }
    move("Wind sway", "Jhoola", 1) { m -> rot = m.w(m.p * 0.75f) * m.a }
    move("Jhoom ke jhukna", "Jhoola", 1) { m ->
        rot = m.w(m.p * 0.6f) * m.a * 1.8f
        skew = m.w(m.p * 0.6f - 0.6f) * 0.06f
    }
    move("Tircha jhukna", "Jhoola", 1) { m -> skew = m.w(m.p * 0.8f) * m.a * 0.022f }
    move("Baayein kabza", "Jhoola", 3) { m -> rot = m.w(m.p * 0.8f) * m.a }
    move("Daayein kabza", "Jhoola", 4) { m -> rot = m.w(m.p * 0.8f) * m.a }
    move("Gentle tilt", "Jhoola") { m -> rot = m.w(m.p * 0.5f) * m.a * 0.6f }
    move("Sar hilana", "Jhoola", 1) { m ->
        rot = m.w(m.p * 1.4f) * m.a * 0.7f
        x = m.w(m.p * 1.4f) * m.r * 0.4f
    }
    move("Leaf flutter", "Jhoola", 1) { m ->
        rot = m.w(m.p * 2.2f) * m.a * 0.6f
        sx = 1f - abs(m.w(m.p * 1.7f)) * 0.04f
    }

    // ----- Float -----
    move("Float", "Float") { m -> y = m.w(m.p) * m.r }
    move("Daayein-baayein", "Float") { m -> x = m.w(m.p) * m.r }
    move("Tircha float", "Float") { m ->
        x = m.w(m.p) * m.r * 0.8f
        y = m.w(m.p) * m.r * 0.8f
    }
    move("Float + tilt", "Float") { m ->
        y = m.w(m.p) * m.r
        rot = m.w(m.p * 0.6f + 1f) * m.a * 0.5f
    }
    move("Slow drift", "Float") { m ->
        x = m.w(m.p * 0.35f) * m.r * 1.5f
        y = m.w(m.p * 0.23f + 1f) * m.r * 0.5f
    }
    move("Uchhalna", "Float") { m -> y = -abs(sin(m.p * 1.4f)) * m.r * 1.5f }
    move("Paani par tairna", "Float") { m ->
        y = m.w(m.p * 0.8f) * m.r * 0.6f
        rot = m.w(m.p * 0.8f + 1.6f) * m.a * 0.6f
    }
    move("Gubbara", "Float", 1) { m ->
        y = m.w(m.p * 0.5f) * m.r * 1.6f
        x = m.w(m.p * 0.31f + 2f) * m.r * 0.6f
        rot = m.w(m.p * 0.31f + 2f) * m.a * 0.7f
    }
    move("Pankh girna", "Float") { m ->
        x = sin(m.p * 0.9f) * m.r * 1.6f
        y = abs(cos(m.p * 0.9f)) * m.r * 0.9f
        rot = sin(m.p * 0.9f) * m.a * 2f
    }
    move("Titli udan", "Float") { m ->
        x = m.w(m.p * 0.6f) * m.r * 1.4f
        y = m.w(m.p * 1.3f) * m.r
        sx = 0.82f + 0.18f * abs(cos(m.p * 4f))
    }
    move("Chidiya", "Float") { m ->
        y = m.w(m.p * 1.6f) * m.r * 0.8f
        sy = 1f - abs(sin(m.p * 3.2f)) * 0.08f
    }
    move("Aath (8) chaal", "Float") { m ->
        x = sin(m.p * 0.7f) * m.r * 1.3f
        y = sin(m.p * 1.4f) * m.r * 0.6f
    }

    // ----- Saans -----
    move("Soft pulse", "Saans") { m ->
        sx = 1f + m.w(m.p) * m.r * 0.003f
        sy = sx
    }
    move("Breathe", "Saans", 1) { m -> sy = 1f + m.w(m.p * 0.7f) * m.r * 0.003f }
    move("Chaurai saans", "Saans") { m -> sx = 1f + m.w(m.p * 0.7f) * m.r * 0.004f }
    move("Dil dhadkan", "Saans") { m ->
        val beat = max(0f, sin(m.p * 2.4f)) + max(0f, sin(m.p * 2.4f - 0.9f)) * 0.6f
        sx = 1f + beat * m.r * 0.005f
        sy = sx
    }
    move("Phool khilna", "Saans") { m ->
        sx = 1f + m.w(m.p * 0.5f) * m.r * 0.006f
        sy = sx
        rot = m.w(m.p * 0.5f - 0.7f) * m.a * 0.5f
    }
    move("Jelly", "Saans", 1) { m ->
        val s = m.w(m.p * 1.8f) * m.r * 0.004f
        sx = 1f + s
        sy = 1f - s
    }
    move("Rubber", "Saans") { m ->
        sx = 1f + m.w(m.p * 1.5f) * m.r * 0.004f
        sy = 1f + m.w(m.p * 1.5f + 2f) * m.r * 0.004f
    }
    move("Paas-door", "Saans") { m ->
        sx = 1f + m.w(m.p * 0.3f) * m.r * 0.01f
        sy = sx
    }
    bend("Beech se phoolna", "Saans") { u, v, o ->
        val s = w(p) * r * 1.6f * sin(u * PI_F) * sin(v * PI_F)
        o[0] = (u - 0.5f) * s * 2f
        o[1] = (v - 0.5f) * s * 2f
    }
    bend("Pet wali saans", "Saans") { u, v, o -> o[0] = (u - 0.5f) * w(p * 0.8f) * r * 2.5f * sin(v * PI_F) }
    bend("Upar phoolna", "Saans") { u, v, o ->
        val h = 1f - v
        o[0] = (u - 0.5f) * w(p * 0.9f) * r * 2.5f * h
        o[1] = -w(p * 0.9f) * r * 0.5f * h
    }
    bend("Lehar wali saans", "Saans") { u, v, o ->
        o[0] = (u - 0.5f) * sin(p * 1.4f - v * 4f) * r * 1.6f
    }

    // ----- Ghoomna -----
    move("Gol ghoomna", "Ghoomna") { m ->
        x = cos(m.p * 0.7f) * m.r * 0.6f
        y = sin(m.p * 0.7f) * m.r * 0.6f
    }
    move("Bada chakkar", "Ghoomna") { m ->
        x = cos(m.p * 0.5f) * m.r * 1.8f
        y = sin(m.p * 0.5f) * m.r * 1.8f
    }
    move("Andakar", "Ghoomna") { m ->
        x = cos(m.p * 0.7f) * m.r * 1.6f
        y = sin(m.p * 0.7f) * m.r * 0.6f
    }
    move("Chakri", "Ghoomna") { m -> rot = (m.p * 25f) % 360f }
    move("Chakri ulti", "Ghoomna") { m -> rot = -((m.p * 25f) % 360f) }
    move("Tez chakri", "Ghoomna") { m -> rot = (m.p * 90f) % 360f }
    move("Aage-peeche ghoomna", "Ghoomna") { m -> rot = m.w(m.p * 0.5f) * m.a * 5f }
    move("3D palatna", "Ghoomna") { m -> sx = cos(m.p * 0.8f) }
    move("3D jhalak", "Ghoomna") { m -> sx = 1f - abs(m.w(m.p * 0.7f)) * 0.25f }
    move("3D jhukna", "Ghoomna", 1) { m -> sy = 1f - abs(m.w(m.p * 0.7f)) * 0.18f }
    bend("Bhanwar", "Ghoomna") { u, v, o ->
        val dx = u - 0.5f
        val dy = v - 0.5f
        val d = sqrt(dx * dx + dy * dy)
        val s = w(p * 0.8f) * max(0f, 0.7f - d) * r * 3.5f
        o[0] = -dy * s
        o[1] = dx * s
    }

    // ----- Chamak aur masti -----
    move("Soft glow", "Chamak") { m -> alpha = 0.85f + m.w(m.p) * 0.15f }
    move("Timtimana", "Chamak") { m -> alpha = 0.65f + 0.35f * sin(m.p * 4f) }
    move("Jugnu", "Chamak") { m ->
        alpha = 0.6f + 0.4f * m.w(m.p * 1.7f)
        x = m.w(m.p * 0.6f) * m.r
        y = m.w(m.p * 0.9f + 2f) * m.r
    }
    move("Aana-jaana", "Chamak") { m -> alpha = 0.5f + 0.5f * m.w(m.p * 0.6f) }
    bend("Diya ki lau", "Chamak") { _, v, o ->
        val h = 1f - v
        o[0] = (sin(p * 7f + h * 4f) * 0.25f + w(p * 1.3f) * 0.5f) * r * h
        o[1] = sin(p * 9f) * r * 0.3f * h
    }
    move("Halka kampan", "Chamak") { m ->
        x = sin(m.p * 17f) * m.r * 0.12f
        y = cos(m.p * 23f) * m.r * 0.12f
    }
    move("Kaanpna", "Chamak") { m -> rot = sin(m.p * 16f) * m.a * 0.35f }
    bend("Garmi ki lahar", "Chamak") { u, v, o ->
        o[0] = sin(p * 5f + v * 30f) * r * 0.12f
        o[1] = sin(p * 4f + u * 24f) * r * 0.08f
    }
}

// brush ka ek nishan: width aur bindu photo ki chaurai-lambai ke hisaab se (0..1)
class MotionStroke(val width: Float, val points: MutableList<Float>)

// brush wale hisse ko ek baar alag karke rakhta hai. strokes khali = poori photo
class MotionLayer(image: Bitmap, strokes: List<MotionStroke>) {
    val width = image.width
    val height = image.height
    val box = Rect(0, 0, image.width, image.height)
    var part: Bitmap = image
        private set
    var rest: Bitmap? = null
        private set

    init {
        if (strokes.isNotEmpty()) {
            val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            drawStrokes(Canvas(mask), strokes, width.toFloat(), height.toFloat(), 0xFF000000.toInt())
            val selected = image.copy(Bitmap.Config.ARGB_8888, true)
            val keep = Paint()
            keep.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
            Canvas(selected).drawBitmap(mask, 0f, 0f, keep)
            val others = image.copy(Bitmap.Config.ARGB_8888, true)
            val remove = Paint()
            remove.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
            Canvas(others).drawBitmap(mask, 0f, 0f, remove)
            rest = others
            val row = IntArray(width)
            var left = width
            var top = height
            var right = -1
            var bottom = -1
            for (y in 0 until height) {
                selected.getPixels(row, 0, width, 0, y, width, 1)
                for (x in 0 until width) {
                    if (row[x] ushr 24 > 10) {
                        if (x < left) left = x
                        if (x > right) right = x
                        if (y < top) top = y
                        bottom = y
                    }
                }
            }
            if (right >= 0) {
                box.set(left, top, right + 1, bottom + 1)
                part = Bitmap.createBitmap(selected, box.left, box.top, box.width(), box.height())
            } else {
                rest = image
                part = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                box.set(0, 0, 1, 1)
            }
        }
    }
}

fun drawStrokes(canvas: Canvas, strokes: List<MotionStroke>, w: Float, h: Float, color: Int) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = color
    paint.strokeCap = Paint.Cap.ROUND
    paint.strokeJoin = Paint.Join.ROUND
    val path = android.graphics.Path()
    for (s in strokes) {
        val pts = s.points
        if (pts.size < 2) continue
        val wide = s.width * w
        paint.style = Paint.Style.FILL
        canvas.drawCircle(pts[0] * w, pts[1] * h, wide / 2f, paint)
        if (pts.size > 2) {
            path.reset()
            path.moveTo(pts[0] * w, pts[1] * h)
            var i = 2
            while (i + 1 < pts.size) {
                path.lineTo(pts[i] * w, pts[i + 1] * h)
                i += 2
            }
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = wide
            canvas.drawPath(path, paint)
        }
    }
}

private const val COLS = 20
private const val ROWS = 28

// preview aur export dono isi se banate hain
class MotionPainter(private val clock: MotionClock) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val pose = MotionPose()
    private val input = MotionIn(clock)
    private val verts = FloatArray((COLS + 1) * (ROWS + 1) * 2)
    private val off = FloatArray(2)

    fun draw(canvas: Canvas, layer: MotionLayer, index: Int, opacity: Float = 1f) {
        val anim = motionAnims.getOrNull(index) ?: return
        input.r = clock.range * layer.width / 360f
        val base = (opacity.coerceIn(0f, 1f) * 255f).toInt()
        paint.alpha = base
        layer.rest?.let { canvas.drawBitmap(it, 0f, 0f, paint) }
        pose.reset()
        anim.pose?.invoke(pose, input)
        val box = layer.box
        val px = if (anim.pivot == 3) box.left.toFloat() else if (anim.pivot == 4) box.right.toFloat() else box.exactCenterX()
        val py = if (anim.pivot == 1) box.bottom.toFloat() else if (anim.pivot == 2) box.top.toFloat() else box.exactCenterY()
        paint.alpha = (base * pose.alpha.coerceIn(0f, 1f)).toInt()
        canvas.save()
        canvas.translate(px + pose.x, py + pose.y)
        canvas.rotate(pose.rot)
        if (pose.skew != 0f) canvas.skew(-pose.skew, 0f)
        canvas.scale(pose.sx, pose.sy)
        canvas.translate(-px, -py)
        val warp = anim.warp
        if (warp == null) {
            canvas.drawBitmap(layer.part, box.left.toFloat(), box.top.toFloat(), paint)
        } else {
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
        canvas.restore()
    }
}
