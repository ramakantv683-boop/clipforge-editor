package com.clipforge.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

// Animation2 ke easing aur 12 animations. Baad mein text ya sticker par bhi lag sakte hain.

val motionEaseNames = listOf("Smooth", "Natural hawa", "Ruk-ruk ke", "Linear (sirf tulna)")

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

    fun wave(p: Float): Float {
        var out = 0f
        for (i in mix.indices) if (mix[i] > 0.0005f) out += mix[i] * motionWave(i, p)
        return out
    }
}

class MotionPose(
    val x: Float = 0f,
    val y: Float = 0f,
    val rot: Float = 0f,
    val sx: Float = 1f,
    val sy: Float = 1f,
    val alpha: Float = 1f
)

// pivot: 0 beech, 1 neeche, 2 upar
class MotionAnim(val name: String, val pivot: Int, val pose: (MotionClock, Float, Float) -> MotionPose)

const val MOTION_SOFT_GLOW = 10
const val MOTION_LEHRANA = 11

// pose(clock, range pixel, angle degree)
val motionAnims: List<MotionAnim> = listOf(
    MotionAnim("Float", 0) { c, r, _ -> MotionPose(y = c.wave(c.phase) * r) },
    MotionAnim("Wind sway", 1) { c, _, a -> MotionPose(rot = c.wave(c.phase * 0.75f) * a) },
    MotionAnim("Latakta jhoola", 2) { c, _, a -> MotionPose(rot = c.wave(c.phase * 0.8f) * a) },
    MotionAnim("Gentle tilt", 0) { c, _, a -> MotionPose(rot = c.wave(c.phase * 0.5f) * a * 0.6f) },
    MotionAnim("Soft pulse", 0) { c, r, _ ->
        val s = 1f + c.wave(c.phase) * r * 0.003f
        MotionPose(sx = s, sy = s)
    },
    MotionAnim("Breathe", 1) { c, r, _ -> MotionPose(sy = 1f + c.wave(c.phase * 0.7f) * r * 0.003f) },
    MotionAnim("Slow drift", 0) { c, r, _ ->
        MotionPose(x = c.wave(c.phase * 0.35f) * r * 1.5f, y = c.wave(c.phase * 0.23f + 1f) * r * 0.5f)
    },
    MotionAnim("Leaf flutter", 1) { c, _, a ->
        MotionPose(rot = c.wave(c.phase * 2.2f) * a * 0.6f, sx = 1f - abs(c.wave(c.phase * 1.7f)) * 0.04f)
    },
    MotionAnim("Gol ghoomna", 0) { c, r, _ ->
        MotionPose(x = cos(c.phase * 0.7f) * r * 0.6f, y = sin(c.phase * 0.7f) * r * 0.6f)
    },
    MotionAnim("Float + tilt", 0) { c, r, a ->
        MotionPose(y = c.wave(c.phase) * r, rot = c.wave(c.phase * 0.6f + 1f) * a * 0.5f)
    },
    MotionAnim("Soft glow", 0) { c, _, _ -> MotionPose(alpha = 0.85f + c.wave(c.phase) * 0.15f) },
    MotionAnim("Lehrana", 0) { _, _, _ -> MotionPose() }
)

// kisi bhi layer par animation. box = us layer ka bhara hua hissa
class MotionPainter {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val src = Rect()
    private val dst = RectF()

    fun draw(canvas: Canvas, layer: Bitmap, box: Rect, index: Int, clock: MotionClock, range: Float) {
        if (index == MOTION_LEHRANA) {
            paint.alpha = 255
            var y = box.top
            while (y < box.bottom) {
                val k = ((y - box.top).toFloat() / box.height()).coerceIn(0f, 1f)
                val bottom = min(y + 4, box.bottom)
                val dx = sin(clock.phase * 1.2f - k * 5f) * range * 0.6f * k
                src.set(box.left, y, box.right, bottom)
                dst.set(box.left + dx, y.toFloat(), box.right + dx, bottom.toFloat())
                canvas.drawBitmap(layer, src, dst, paint)
                y += 4
            }
            return
        }
        val anim = motionAnims.getOrElse(index) { motionAnims[0] }
        val pose = anim.pose(clock, range, clock.angle)
        val px = box.exactCenterX()
        val py = if (anim.pivot == 1) box.bottom.toFloat() else if (anim.pivot == 2) box.top.toFloat() else box.exactCenterY()
        paint.alpha = (pose.alpha.coerceIn(0f, 1f) * 255f).toInt()
        canvas.save()
        canvas.translate(px + pose.x, py + pose.y)
        canvas.rotate(pose.rot)
        canvas.scale(pose.sx, pose.sy)
        canvas.translate(-px, -py)
        canvas.drawBitmap(layer, 0f, 0f, paint)
        canvas.restore()
    }
}
