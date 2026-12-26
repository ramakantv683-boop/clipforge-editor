package com.clipforge.editor

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.LruCache
import java.util.WeakHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// 536 slow "hawa" animations: mesh warps, 3D folds, echoes and colour moods.

private const val H_PI = PI.toFloat()
private const val H_TAU = H_PI * 2f

fun interface Warp {
    fun go(a: Float, b: Float, p: Float, o: FloatArray)
}

// o = x, y, scale, turn, alpha, mirror
fun interface EchoFn {
    fun go(k: Int, w: Float, o: FloatArray)
}

class HawaFx(
    val warp: Warp? = null,
    val echo: EchoFn? = null,
    val tint: Int = -1,
    val dx: Float = 0f,
    val dy: Float = 0f
)

class HawaDef(val no: Int, val name: String, val cat: String, val fx: HawaFx)

private fun hcl(v: Float) = if (v < 0f) 0f else if (v > 1f) 1f else v
fun hawaSoft(t: Float) = t * t * (3f - 2f * t)
private fun s(v: Float) = sin(v)
private fun c(v: Float) = cos(v)
private fun hrnd(i: Int): Float {
    val x = sin(i * 127.1 + 311.7) * 43758.5453
    return (x - floor(x)).toFloat()
}
private fun cell(v: Float) = v.roundToInt()
private fun rad(a: Float, b: Float) = hypot(a, b)
private fun ang(a: Float, b: Float) = atan2(b, a)

private fun FloatArray.put(x: Float, y: Float) {
    this[0] = x
    this[1] = y
}

private fun FloatArray.rt(r: Float, t: Float) = put(r * cos(t), r * sin(t))

private fun FloatArray.six(x: Float, y: Float, s: Float, r: Float, a: Float, m: Float = 0f) {
    this[0] = x
    this[1] = y
    this[2] = s
    this[3] = r
    this[4] = a
    this[5] = m
}

private fun FloatArray.pr(x: Float, y: Float, z: Float) {
    val k = 1.8f / (1.8f + z)
    put(x * k, y * k)
}

// a warp runs in a turned / shifted frame so each variant has its own direction or centre
private fun framed(fn: Warp, angle: Float, cx: Float, cy: Float): Warp {
    val cr = cos(angle)
    val sr = sin(angle)
    return Warp { u, v, p, o ->
        val x = u - cx
        val y = v - cy
        fn.go(x * cr + y * sr, -x * sr + y * cr, p, o)
        val fx = o[0]
        val fy = o[1]
        o.put(fx * cr - fy * sr + cx, fx * sr + fy * cr + cy)
    }
}

private val dirs = listOf(
    "Neeche" to 0f, "Left" to H_PI / 2f, "Upar" to H_PI, "Right" to -H_PI / 2f,
    "Kona 1" to H_PI / 4f, "Kona 2" to -H_PI / 4f
)

private val spots = listOf(
    Triple("Beech", 0f, 0f), Triple("Upar", 0f, -0.25f), Triple("Neeche", 0f, 0.25f),
    Triple("Left", -0.25f, 0f), Triple("Right", 0.25f, 0f), Triple("Kona", -0.22f, -0.22f)
)

// 1. wind and wave loops (one direction per variant)
private fun windWarps(): List<Pair<String, Warp>> = listOf(
    "Patta Hawa" to Warp { a, b, w, o ->
        val h = 0.5f - b
        o.put(a + s(w + h * 2f) * 0.18f * h * h + s(w * 3f + b * 9f) * 0.006f, b + s(w * 2f + a * 5f) * 0.015f * h)
    },
    "Jhanda Lehar" to Warp { a, b, w, o -> o.put(a, b + s((a + 0.5f) * 9f - w * 2f) * 0.09f * (a + 0.5f)) },
    "Reshmi Kapda" to Warp { a, b, w, o -> o.put(a + s(b * 12f - w) * 0.025f, b + s(a * 12f - w * 2f) * 0.025f) },
    "S Lachak" to Warp { a, b, w, o -> o.put(a + s(b * H_TAU + w) * 0.07f, b) },
    "Narm Jhukna" to Warp { a, b, w, o ->
        val h = 0.5f - b
        o.put(a + s(w) * 0.22f * h * h, b + abs(s(w)) * 0.06f * h * h)
    },
    "Daali Hilna" to Warp { a, b, w, o ->
        val h = 0.5f - b
        val t = s(w + h) * 0.22f * h
        val y = b - 0.5f
        o.put(a * c(t) - y * s(t), a * s(t) + y * c(t) + 0.5f)
    },
    "Patti Sihran" to Warp { a, b, w, o ->
        o.put(a + s(w * 6f + b * 20f) * 0.014f * (0.5f - b), b + s(w * 5f + a * 18f) * 0.008f)
    },
    "Kinara Lehrana" to Warp { a, b, w, o -> o.put(a, b + s(w * 2f + a * 8f) * 0.09f * abs(a * 2f).pow(3)) },
    "Kona Uthna" to Warp { a, b, w, o ->
        val d = max(0f, a + b)
        val k = d * d * 0.2f * (1f + s(w))
        o.put(a - k * 0.5f, b - k)
    },
    "Titli Pankh" to Warp { a, b, w, o ->
        o.put(a * (1f - 0.35f * (1f + s(w * 2f)) * abs(a)), b - s(w * 2f) * a * a * 0.45f)
    },
    "Poonch Lehar" to Warp { a, b, w, o -> o.put(a, b + s(w * 2f - a * 6f) * 0.11f * (a + 0.5f).pow(2)) },
    "Patang Dol" to Warp { a, b, w, o -> o.put(a * (1f + 0.2f * s(w) * b), b * (1f + 0.2f * c(w) * a)) },
    "Gubbara Saans" to Warp { a, b, w, o -> o.put(a * (1f + s(w) * 0.14f * (1f - 4f * b * b)), b) },
    "Shahad Boond" to Warp { a, b, w, o ->
        val h = b + 0.5f
        o.put(a * (1f - h * 0.07f * (1f + s(w))), b + h * h * (1f + s(w)) * 0.08f)
    },
    "Jal Pratibimb" to Warp { a, b, w, o -> o.put(a + (if (b > 0f) s(b * 40f - w * 3f) * 0.09f * b else 0f), b) },
    "Garm Hawa" to Warp { a, b, w, o -> o.put(a + s(b * 22f - w * 3f) * 0.018f, b + s(a * 17f + w * 2f) * 0.012f) },
    "Veena Taar" to Warp { a, b, w, o -> o.put(a, b + s((a + 0.5f) * H_PI) * s(w * 3f) * 0.11f) },
    "Do Lehar Taar" to Warp { a, b, w, o -> o.put(a, b + s((a + 0.5f) * H_TAU) * c(w * 2f) * 0.1f) },
    "Jhoomar Jhoom" to Warp { a, b, w, o -> o.put(a * (1f + b * s(w) * 0.55f) + s(w) * 0.03f, b) },
    "Pankhi Saans" to Warp { a, b, w, o ->
        o.put(a + s(b * 8f * H_PI) * 0.03f * s(w), b + s(b * 8f * H_PI) * 0.022f * (1f + s(w)))
    },
    "Tirchi Lahar" to Warp { a, b, w, o ->
        val d = s((a + b) * 10f - w * 2f) * 0.03f
        o.put(a + d, b + d)
    }
)

// wind loops that move around a centre (one centre per variant)
private fun roundWarps(): List<Pair<String, Warp>> = listOf(
    "Talab Tarang" to Warp { a, b, w, o ->
        val r = rad(a, b)
        o.rt(r + s(r * 22f - w * 3f) * 0.025f, ang(a, b))
    },
    "Narm Bhanwar" to Warp { a, b, w, o ->
        val r = rad(a, b)
        o.rt(r, ang(a, b) + s(w) * 1.2f * max(0f, 0.7f - r))
    },
    "Kali Khilna" to Warp { a, b, w, o ->
        val t = ang(a, b)
        o.rt(rad(a, b) * (1f + 0.13f * s(w) * c(t * 6f)), t)
    },
    "Ubhaar" to Warp { a, b, w, o ->
        val r = rad(a, b)
        o.rt(r * (1f + 0.3f * (1f + s(w)) * max(0f, 1f - r * 2.2f)), ang(a, b))
    },
    "Chumbak Ghoomta" to Warp { a, b, w, o ->
        val px = c(w) * 0.2f
        val py = s(w) * 0.2f
        val k = max(0f, 1f - hypot(a - px, b - py) * 2.4f) * 0.45f
        o.put(a + (px - a) * k, b + (py - b) * k)
    },
    "Kaanch Lens" to Warp { a, b, w, o ->
        val px = s(w) * 0.3f
        val dx = a - px
        val k = 1f + max(0f, 1f - hypot(dx, b) * 3f) * 0.6f
        o.put(px + dx * k, b * k)
    },
    "Baadal Roop" to Warp { a, b, w, o ->
        o.put(a + s(b * 6f + w) * 0.035f + s(a * 9f - w * 2f) * 0.02f, b + c(a * 6f + w) * 0.035f + s(b * 9f + w * 2f) * 0.02f)
    },
    "Chaukona Saans" to Warp { a, b, w, o ->
        val t = ang(a, b)
        o.rt(rad(a, b) * (1f + 0.11f * s(t * 4f + w * 2f)), t)
    },
    "Ghoomti Tarang" to Warp { a, b, w, o ->
        val r = rad(a, b)
        val t = ang(a, b)
        o.rt(r + s(t * 3f - w * 2f) * 0.09f * r, t)
    },
    "Chakra Saans" to Warp { a, b, w, o ->
        val r = rad(a, b)
        o.rt(r, ang(a, b) + s(r * 14f - w * 2f) * 0.2f)
    }
)

// 2. entries: q goes 1 (far) to 0 (settled)
private fun entryWarps(): List<Pair<String, Warp>> = listOf(
    "Jinn Chirag Se" to Warp { a, b, q, o ->
        val k = hcl(q * 2f - (0.5f - b))
        o.put(a * (1f - k), b + k * (0.7f - b))
    },
    "Dhuan Se Banna" to Warp { a, b, q, o -> o.put(a + q * (s(b * 13f) + s(a * 7f + b * 5f)) * 0.22f, b - q * (0.3f + c(a * 11f) * 0.18f)) },
    "Mom Se Judna" to Warp { a, b, q, o -> o.put(a * (1f + q * 0.3f), b - q * (0.7f + 0.5f * s(a * 14f)) * (b + 0.6f)) },
    "Lehar Thehrav" to Warp { a, b, q, o -> o.put(a, b + s(a * 14f + q * 14f) * 0.2f * q) },
    "Bhanwar Se Banna" to Warp { a, b, q, o ->
        val r = rad(a, b)
        o.rt(r, ang(a, b) + q * 6f * max(0f, 0.75f - r))
    },
    "Aandhi Se Utarna" to Warp { a, b, q, o -> o.put(a * (1f - q * (0.5f - b)) + s(b * 12f + q * 14f) * 0.22f * q, b - q * 0.3f) },
    "Chadar Girna" to Warp { a, b, q, o ->
        val k = hcl(q * 1.6f - abs(a) * 0.8f)
        o.put(a, b - k * 1.1f)
    },
    "Pankhi Khulna" to Warp { a, b, q, o -> o.put(a * (1f - q * 0.95f), b + s(a * H_PI * 9f) * 0.14f * q) },
    "Kagaz Kholna" to Warp { a, b, q, o ->
        val e = 0.5f - q
        if (a <= e) {
            o.put(a, b)
        } else {
            val t = (a - e) * 12f
            o.put(e + s(t) / 12f, b - (1f - c(t)) * 0.03f)
        }
    },
    "Rabar Khinchav" to Warp { a, b, q, o ->
        val k = hcl(q * 1.7f - (a + b + 1f) * 0.35f)
        o.put(a - k * (a + 0.5f), b - k * (b + 0.5f))
    },
    "Silvat Sulajhna" to Warp { a, b, q, o ->
        o.put(
            a + q * (hrnd(cell(a * 7f) * 31 + cell(b * 7f)) - 0.5f) * 0.6f,
            b + q * (hrnd(cell(a * 7f) + cell(b * 7f) * 57) - 0.5f) * 0.6f
        )
    },
    "Ret Se Ubharna" to Warp { a, b, q, o -> o.put(a + q * (hrnd(cell((b + 0.5f) * 12f)) - 0.5f) * 1.6f, b + q * 0.1f) },
    "Chumbak Se Judna" to Warp { a, b, q, o ->
        val k = hcl(q * 1.8f - hypot(a - 0.5f, b + 0.5f) * 0.6f)
        o.put(a + k * (0.8f - a), b + k * (-0.8f - b))
    },
    "Phoonk Se Phoolna" to Warp { a, b, q, o ->
        val r = rad(a, b)
        o.rt(r * (1f - q) + s(r * H_PI * 2f) * q * (1f - q) * 0.5f, ang(a, b))
    },
    "Pankhudi Khulna" to Warp { a, b, q, o ->
        val t = ang(a, b)
        o.rt(rad(a, b) * (1f - q * (0.6f + 0.4f * c(t * 6f))), t)
    },
    "Jhonke Se Aana" to Warp { a, b, q, o -> o.put(a + q * (1f + 0.9f * (0.5f - b)), b - q * 0.2f * s(a * 6f)) },
    "Patta Utarna" to Warp { a, b, q, o ->
        val t = s(q * 9f) * 0.6f * q
        o.put(a * c(t) - b * s(t) + s(q * 8f) * 0.35f * q, a * s(t) + b * c(t) - q * 0.95f)
    },
    "Naagin Thehrav" to Warp { a, b, q, o -> o.put(a + s(b * 9f + q * 18f) * 0.3f * q, b) },
    "Boondon Se Banna" to Warp { a, b, q, o -> o.put(a, b - q * (0.4f + hrnd(cell((a + 0.5f) * 10f)) * 0.9f)) },
    "Aaina Lens Se" to Warp { a, b, q, o ->
        val r = rad(a, b)
        o.rt(r * (1f + q * 2.5f * max(0f, 0.8f - r)), ang(a, b))
    },
    "Seep Khulna" to Warp { a, b, q, o -> o.put(a * (1f - q * hcl(0.5f - b)), b * (1f - q * 0.6f) + q * 0.3f) },
    "Tirchi Chadar" to Warp { a, b, q, o -> o.put(a + q * b * 1.4f, b + q * a * 1.4f) },
    "Ghere Se Nikalna" to Warp { a, b, q, o ->
        val r = rad(a, b)
        o.rt(r * (1f - q * 0.85f), ang(a, b) - q * r * 7f)
    },
    "Dor Se Khinchna" to Warp { a, b, q, o -> o.put(a * (1f + q * 3f * c(b * H_PI)), b * (1f - q * 0.6f)) },
    "Toran Latakna" to Warp { a, b, q, o -> o.put(a, (b + 0.5f) * (1f - q) - 0.5f + s((a + 0.5f) * H_PI) * s(q * 10f) * 0.2f * q) },
    "Dhadkan Tarang" to Warp { a, b, q, o ->
        val r = rad(a, b)
        o.rt(r + s(r * 30f - q * 22f) * 0.13f * q, ang(a, b))
    },
    "Jaadu Ghera" to Warp { a, b, q, o ->
        val r = rad(a, b)
        o.rt(r * (1f + q * s(r * 11f)), ang(a, b) + q * H_TAU * r)
    },
    "Mor Pankh Kholna" to Warp { a, b, q, o ->
        val t = atan2(a, 0.5f - b) * (1f - q)
        val r = hypot(a, 0.5f - b)
        o.put(r * s(t), 0.5f - r * c(t))
    },
    "Machli Tairna" to Warp { a, b, q, o -> o.put(a - q * 1.3f, b + s(a * 9f + q * 12f) * 0.18f * q) },
    "Jharna Utarna" to Warp { a, b, q, o ->
        val k = hcl(q * 2f - (b + 0.5f))
        o.put(a + s(b * 16f) * 0.08f * k, b - k * (b + 0.75f))
    }
)

// 3. exits: e goes 0 to 1
private fun exitWarps(): List<Pair<String, Warp>> = listOf(
    "Hawa Me Udna" to Warp { a, b, e, o ->
        val k = hcl(e * 1.8f - (0.5f - a) * 0.6f)
        o.put(a + k * 1.3f, b - k * k * 0.7f + s(a * 9f) * k * 0.15f)
    },
    "Dhool Bikharna" to Warp { a, b, e, o ->
        o.put(
            a + e * (hrnd(cell(a * 9f) * 7 + cell(b * 9f)) - 0.5f) * 1.8f,
            b + e * (hrnd(cell(a * 9f) + cell(b * 9f) * 13) - 0.5f) * 1.8f
        )
    },
    "Paani Me Behna" to Warp { a, b, e, o -> o.put(a + s(b * 10f + e * 9f) * 0.2f * e, b + e * e * 1.1f) },
    "Zameen Me Samana" to Warp { a, b, e, o -> o.put(a * (1f + e * hcl(b + 0.5f)), min(b + e, 0.5f)) },
    "Kendra Me Khona" to Warp { a, b, e, o ->
        val r = rad(a, b)
        o.rt(r * max(0f, 1f - e).pow(1f + r * 3f), ang(a, b) + e * 5f)
    },
    "Do Hisse Udna" to Warp { a, b, e, o -> o.put(a + (if (a < 0f) -1f else 1f) * e * e, b + e * e * abs(a)) },
    "Mom Pighalna" to Warp { a, b, e, o -> o.put(a * (1f + e * 0.5f * hcl(b + 0.3f)), b + e * (0.5f + 0.5f * s(a * 17f)) * hcl(b + 0.8f)) },
    "Chingari Udna" to Warp { a, b, e, o -> o.put(a + s(b * 23f) * 0.2f * e, b - e * (0.4f + hrnd(cell((a + 0.5f) * 11f)) * 1.1f)) },
    "Lehar Me Ghulna" to Warp { a, b, e, o -> o.put(a + s(b * 18f + e * 14f) * 0.3f * e, b + s(a * 18f + e * 10f) * 0.3f * e) },
    "Dhaaga Banna" to Warp { a, b, e, o -> o.put(a * (1f + e * 1.5f), b * (1f - e).pow(3)) },
    "Aandhi Le Gayi" to Warp { a, b, e, o -> o.put(a - e * e * (1.4f + (0.5f - b)), b + s(e * 12f + a * 5f) * 0.12f * e) },
    "Gubbara Udna" to Warp { a, b, e, o -> o.put(a * (1f - e * hcl(b + 0.5f)), b - e * e * 1.3f) },
    "Rabar Tootna" to Warp { a, b, e, o ->
        val k = if (e < 0.6f) e * 0.8f else (1f - e) * 1.2f
        o.put(a + (if (e > 0.6f) (e - 0.6f) * 3.5f else 0f), b * (1f - k * 0.5f) + k * k)
    },
    "Ulta Bhanwar" to Warp { a, b, e, o ->
        val r = rad(a, b)
        o.rt(r * (1f + e * 1.6f), ang(a, b) - e * r * 9f)
    },
    "Chadar Khinchna" to Warp { a, b, e, o -> o.put(a + e * e * (b + 0.5f) * 2.4f, b + e * e * 0.3f) },
    "Khushboo Banna" to Warp { a, b, e, o -> o.put(a + s(b * 8f + e * 6f) * 0.25f * e * (0.5f - b), b - e * (0.5f - b) * 0.9f) },
    "Toofan Ghera" to Warp { a, b, e, o -> o.put(a * c(e * 9f + b * 5f * e) * (1f + e), b - e * 0.6f) },
    "Patte Jhadna" to Warp { a, b, e, o ->
        val k = hcl(e * 2f - hrnd(cell((a + 0.5f) * 5f)))
        o.put(a + s(k * 8f) * 0.18f * k, b + k * k * 1.2f)
    },
    "Suraj Dhalna" to Warp { a, b, e, o -> o.put(a * (1f + e * 0.4f), b * (1f - e * 0.7f) + e * e * 0.8f) },
    "Jinn Wapas" to Warp { a, b, e, o ->
        val k = hcl(e * 2f - (b + 0.5f))
        o.put(a * (1f - k), b + k * (-0.7f - b))
    }
)

// 4. depth: points in 3D, then projected
private fun deepWarps(): List<Pair<String, Warp>> = listOf(
    "Gol Belan" to Warp { a, b, w, o ->
        val t = a * 2.6f + s(w) * 0.9f
        o.pr(s(t) * 0.42f, b, 0.4f - c(t) * 0.4f)
    },
    "Kitaab Panna" to Warp { a, b, w, o ->
        val t = (1f - c(w)) * 0.9f
        val x = a + 0.5f
        o.pr(x * c(t) - 0.5f, b, -x * s(t) * 0.7f)
    },
    "Tambu Mod" to Warp { a, b, w, o -> o.pr(a, b, abs(a) * s(w) * 1.3f) },
    "Jhukta Card" to Warp { a, b, w, o -> o.pr(a, b * c(s(w) * 0.8f), b * s(s(w) * 0.8f)) },
    "Gol Gumbad" to Warp { a, b, w, o -> o.pr(a, b, (a * a + b * b) * s(w) * 2.2f) },
    "Gehri Lehar" to Warp { a, b, w, o -> o.pr(a, b, s(a * 9f - w * 2f) * 0.25f) },
    "Kinara Mudna" to Warp { a, b, w, o ->
        val d = max(0f, a - 0.1f)
        o.pr(a - d * d * (1f + s(w)), b, -d * (1f + s(w)) * 0.8f)
    },
    "Darwaza Palla" to Warp { a, b, w, o ->
        val t = s(w) * 1.1f
        val x = a + 0.5f
        o.pr(x * c(t) - 0.5f, b, x * s(t))
    },
    "Marod Reshmi" to Warp { a, b, w, o ->
        val t = b * s(w) * 2.6f
        o.pr(a * c(t), b, a * s(t))
    },
    "Ghati Gehrai" to Warp { a, b, w, o -> o.pr(a, b, c(hypot(a, b) * 9f - w) * 0.22f) }
)

// 5. echoes: k-th copy of the picture
private fun echoes(): List<Pair<String, EchoFn>> = listOf(
    "Parchhai Behna" to EchoFn { k, w, o -> o.six(s(w - k * 0.5f) * 0.2f, c(w * 0.5f - k * 0.3f) * 0.05f, 1f, 0f, 1f - k * 0.22f) },
    "Parchhai Gherav" to EchoFn { k, w, o -> o.six(c(w - k * 0.55f) * 0.17f, s(w - k * 0.55f) * 0.17f, 1f - k * 0.08f, 0f, 1f - k * 0.22f) },
    "Gunj Ghera" to EchoFn { k, w, o ->
        val p = (w / H_TAU + k / 4f) % 1f
        o.six(0f, 0f, 0.6f + p * 0.9f, 0f, 1f - p)
    },
    "Ghadi Parchhai" to EchoFn { k, w, o -> o.six(0f, 0f, 1f, s(w - k * 0.4f) * 0.6f, 1f - k * 0.22f) },
    "Aaina Jodi" to EchoFn { k, w, o ->
        o.six((if (k % 2 == 1) 1f else -1f) * (0.14f + s(w) * 0.08f), if (k > 1) 0.22f else -0.22f, 0.55f, 0f, 1f, (k % 2).toFloat())
    },
    "Gol Rangoli" to EchoFn { k, w, o ->
        val t = k * H_TAU / 4f + w * 0.5f
        val r = 0.2f + s(w) * 0.07f
        o.six(c(t) * r, s(t) * r, 0.5f, t, 1f)
    },
    "Seedhi Kadam" to EchoFn { k, w, o ->
        val m = (1f + s(w)) * 0.5f
        o.six((k - 1.5f) * 0.17f * m, (k - 1.5f) * 0.13f * m, 0.7f, 0f, 0.45f + k * 0.18f)
    },
    "Pankha Phailna" to EchoFn { k, w, o -> o.six(0f, 0.08f, 0.85f, (k - 1.5f) * (1f - c(w)) * 0.3f, 0.6f + k * 0.1f) },
    "Jugnu Saathi" to EchoFn { k, w, o ->
        if (k > 0) o.six(s(w * (k + 1) * 0.5f + k * 2f) * 0.34f, c(w * k * 0.5f + k) * 0.34f, 0.24f, s(w) * 0.3f, 0.85f)
        else o.six(0f, 0f, 0.8f, 0f, 1f)
    },
    "Jal Aaina" to EchoFn { k, w, o ->
        if (k < 1) o.six(0f, -0.17f, 0.7f, 0f, 1f)
        else o.six(s(w + k) * 0.02f * k, 0.17f + k * 0.1f, 0.7f, 0f, 0.55f - k * 0.14f, 2f)
    }
)

private fun turned(fn: EchoFn, angle: Float): EchoFn {
    val cr = cos(angle)
    val sr = sin(angle)
    return EchoFn { k, w, o ->
        fn.go(k, w, o)
        val x = o[0]
        val y = o[1]
        o[0] = x * cr - y * sr
        o[1] = x * sr + y * cr
    }
}

// 6. colour moods: the order here is the tint number
private val tintNames = listOf(
    "Rang Pravah", "Purani Yaad", "Rang Saans", "Subah Ujala", "Dhundh Se Saaf",
    "Shyam Safed", "Rang Palat", "Gehra Halka", "Sunehri Aabha", "Gulabi Aabha"
)

val hawaDefs: List<HawaDef> by lazy {
    val list = ArrayList<HawaDef>(540)
    fun add(name: String, cat: String, fx: HawaFx) {
        list.add(HawaDef(1001 + list.size, name, cat, fx))
    }
    for ((n, f) in windWarps()) for ((d, an) in dirs) add("$n $d", "Hawa", HawaFx(warp = framed(f, an, 0f, 0f)))
    for ((n, f) in roundWarps()) for ((p, x, y) in spots) add("$n $p", "Hawa", HawaFx(warp = framed(f, 0f, x, y)))
    for ((n, f) in entryWarps()) for ((d, an) in dirs) add("$n $d", "Entry", HawaFx(warp = framed(f, an, 0f, 0f)))
    val three = listOf(dirs[0], dirs[1], dirs[3])
    for ((n, f) in exitWarps()) for ((d, an) in three) add("$n $d", "Exit", HawaFx(warp = framed(f, an, 0f, 0f)))
    for ((n, f) in deepWarps()) for ((d, an) in dirs.take(4)) add("$n $d", "3D", HawaFx(warp = framed(f, an, 0f, 0f)))
    for ((n, f) in echoes()) for ((d, an) in dirs.take(4)) add("$n $d", "Echo", HawaFx(echo = turned(f, an)))
    val drifts = listOf(Triple("Thehra", 0f, 0f), Triple("Tairta", 0f, 0.07f), Triple("Jhulta", 0.08f, 0f))
    tintNames.forEachIndexed { t, n ->
        for ((d, x, y) in drifts) add("$n $d", "Rang", HawaFx(tint = t, dx = x, dy = y))
    }
    list
}

// ---------------- drawing ----------------

// draws the picture (w x h, centred on 0,0) bent by the warps, in order
private fun drawBent(c: Canvas, img: Bitmap, w: Float, h: Float, warps: List<Pair<Warp, Float>>, cells: Int, paint: Paint) {
    if (warps.isEmpty()) {
        c.drawBitmap(img, null, RectF(-w / 2f, -h / 2f, w / 2f, h / 2f), paint)
        return
    }
    val verts = FloatArray((cells + 1) * (cells + 1) * 2)
    val o = FloatArray(2)
    var n = 0
    for (j in 0..cells) {
        for (i in 0..cells) {
            var x = i.toFloat() / cells - 0.5f
            var y = j.toFloat() / cells - 0.5f
            for ((warp, p) in warps) {
                warp.go(x, y, p, o)
                x = o[0]
                y = o[1]
            }
            verts[n++] = x * w
            verts[n++] = y * h
        }
    }
    c.drawBitmapMesh(img, cells, cells, verts, 0, null, 0, paint)
}

private val blurred = WeakHashMap<Bitmap, Bitmap>()
private val glows = WeakHashMap<Bitmap, Bitmap>()

private fun blurOf(img: Bitmap): Bitmap = synchronized(blurred) {
    blurred.getOrPut(img) {
        val w = max(2, img.width * 28 / max(img.width, img.height))
        val h = max(2, img.height * 28 / max(img.width, img.height))
        Bitmap.createScaledBitmap(img, w, h, true)
    }
}

// soft outline of the picture, 1.4x its size
private fun glowOf(img: Bitmap): Bitmap = synchronized(glows) {
    glows.getOrPut(img) {
        val big = max(img.width, img.height).toFloat()
        val w = max(2, (img.width * 100 / big).toInt())
        val h = max(2, (img.height * 100 / big).toInt())
        val pad = Bitmap.createBitmap((w * 1.4f).toInt(), (h * 1.4f).toInt(), Bitmap.Config.ARGB_8888)
        Canvas(pad).drawBitmap(
            img, null,
            RectF(w * 0.2f, h * 0.2f, w * 1.2f, h * 1.2f),
            Paint(Paint.FILTER_BITMAP_FLAG)
        )
        val blur = Paint()
        blur.maskFilter = BlurMaskFilter(9f, BlurMaskFilter.Blur.NORMAL)
        val offset = IntArray(2)
        val soft = pad.extractAlpha(blur, offset)
        val out = Bitmap.createBitmap(pad.width, pad.height, Bitmap.Config.ALPHA_8)
        Canvas(out).drawBitmap(soft, offset[0].toFloat(), offset[1].toFloat(), Paint())
        soft.recycle()
        pad.recycle()
        out
    }
}

private fun scaleMatrix(k: Float, add: Float) = ColorMatrix(
    floatArrayOf(
        k, 0f, 0f, 0f, add,
        0f, k, 0f, 0f, add,
        0f, 0f, k, 0f, add,
        0f, 0f, 0f, 1f, 0f
    )
)

private fun tintMatrix(tint: Int, w: Float): ColorMatrix? {
    val m = ColorMatrix()
    return when (tint) {
        0 -> {
            val co = cos(w)
            val si = sin(w)
            ColorMatrix(
                floatArrayOf(
                    0.213f + co * 0.787f - si * 0.213f, 0.715f - co * 0.715f - si * 0.715f, 0.072f - co * 0.072f + si * 0.928f, 0f, 0f,
                    0.213f - co * 0.213f + si * 0.143f, 0.715f + co * 0.285f + si * 0.140f, 0.072f - co * 0.072f - si * 0.283f, 0f, 0f,
                    0.213f - co * 0.213f - si * 0.787f, 0.715f - co * 0.715f + si * 0.715f, 0.072f + co * 0.928f + si * 0.072f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
        1 -> {
            val k = (1f + s(w)) * 0.5f
            val j = 1f - k
            ColorMatrix(
                floatArrayOf(
                    j + k * 0.393f, k * 0.769f, k * 0.189f, 0f, 0f,
                    k * 0.349f, j + k * 0.686f, k * 0.168f, 0f, 0f,
                    k * 0.272f, k * 0.534f, j + k * 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
        2 -> m.apply { setSaturation(1f + s(w) * 0.95f) }
        3 -> scaleMatrix(1f + s(w) * 0.45f, 0f)
        5 -> m.apply { setSaturation(1f - (1f + s(w)) * 0.5f) }
        6 -> {
            val i = hcl(s(w) * 3f - 2f)
            scaleMatrix(1f - 2f * i, 255f * i)
        }
        7 -> {
            val k = 1f + s(w) * 0.6f
            scaleMatrix(k, 128f * (1f - k))
        }
        else -> null
    }
}

// loop effect + any entry / exit bends, at loop angle w
fun drawHawa(
    c: Canvas,
    img: Bitmap,
    width: Float,
    height: Float,
    loop: HawaFx?,
    w: Float,
    bends: List<Pair<Warp, Float>>,
    alpha: Float,
    cells: Int,
    paint: Paint
) {
    val size = max(width, height)
    val a = (alpha * 255f).toInt().coerceIn(0, 255)
    paint.alpha = a
    val loopWarp = loop?.warp
    val warps = if (loopWarp == null) bends else listOf(Pair(loopWarp, w)) + bends

    val echo = loop?.echo
    if (echo != null) {
        val o = FloatArray(6)
        for (k in 3 downTo 0) {
            echo.go(k, w, o)
            if (o[4] <= 0f) continue
            paint.alpha = (alpha * hcl(o[4]) * 255f).toInt()
            c.save()
            c.translate(o[0] * size, o[1] * size)
            c.rotate(o[3] * 180f / H_PI)
            c.scale(if (o[5] == 1f) -o[2] else o[2], if (o[5] == 2f) -o[2] else o[2])
            drawBent(c, img, width, height, warps, cells, paint)
            c.restore()
        }
        paint.alpha = a
        return
    }

    val tint = loop?.tint ?: -1
    c.save()
    if (loop != null && tint >= 0) c.translate(s(w) * loop.dx * size, s(w) * loop.dy * size)
    when (tint) {
        4 -> {
            val k = (1f + cos(w)) * 0.5f
            paint.alpha = (a * (1f - k * k)).toInt()
            drawBent(c, img, width, height, warps, cells, paint)
            paint.alpha = (a * k).toInt()
            drawBent(c, blurOf(img), width, height, warps, cells, paint)
        }
        8, 9 -> {
            val k = (1f + s(w)) * 0.5f
            val old = paint.color
            paint.color = if (tint == 8) 0xFFFFD76A.toInt() else 0xFFFF6FA5.toInt()
            paint.alpha = (a * (0.3f + 0.7f * k)).toInt()
            val gw = width * 0.7f * (1f + k * 0.04f)
            val gh = height * 0.7f * (1f + k * 0.04f)
            val glow = glowOf(img)
            c.drawBitmap(glow, null, RectF(-gw, -gh, gw, gh), paint)
            if (k > 0.5f) c.drawBitmap(glow, null, RectF(-gw, -gh, gw, gh), paint)
            paint.color = old
            paint.alpha = a
            drawBent(c, img, width, height, warps, cells, paint)
        }
        else -> {
            val m = tintMatrix(tint, w)
            if (m != null) paint.colorFilter = ColorMatrixColorFilter(m)
            drawBent(c, img, width, height, warps, cells, paint)
            paint.colorFilter = null
        }
    }
    paint.alpha = a
    c.restore()
}

// ---------------- a different picture for every card ----------------

private val pictures = LruCache<Int, Bitmap>(160)

fun hawaPicture(no: Int): Bitmap = pictures.get(no) ?: makePicture(no).also { pictures.put(no, it) }

private fun hsl(h: Float, sat: Float, light: Float): Int {
    val v = light + sat * min(light, 1f - light)
    val sv = if (v == 0f) 0f else 2f * (1f - light / v)
    return android.graphics.Color.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f, sv, v))
}

private fun makePicture(no: Int): Bitmap {
    val size = 128
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.scale(size / 100f, size / 100f)
    val n = no - 1001
    val hue = (n * 137.508f) % 360f
    val a = hsl(hue, 0.75f, 0.58f)
    val b = hsl(hue + 45f, 0.85f, 0.70f)
    val d = hsl(hue + 190f, 0.45f, 0.42f)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)

    fun fill(col: Int): Paint {
        p.style = Paint.Style.FILL
        p.color = col
        return p
    }
    fun pen(col: Int, width: Float): Paint {
        p.style = Paint.Style.STROKE
        p.color = col
        p.strokeWidth = width
        p.strokeCap = Paint.Cap.ROUND
        return p
    }
    fun dot(x: Float, y: Float, r: Float, col: Int) = c.drawCircle(x, y, r, fill(col))
    fun oval(x: Float, y: Float, rx: Float, ry: Float, turn: Float, col: Int) {
        c.save()
        c.rotate(turn * 180f / H_PI, x, y)
        c.drawOval(RectF(x - rx, y - ry, x + rx, y + ry), fill(col))
        c.restore()
    }
    fun arc(x: Float, y: Float, rx: Float, ry: Float, from: Float, sweep: Float, col: Int) =
        c.drawArc(RectF(x - rx, y - ry, x + rx, y + ry), from, sweep, false, fill(col))
    fun poly(col: Int, vararg v: Float) {
        val path = Path()
        path.moveTo(v[0], v[1])
        var i = 2
        while (i < v.size) {
            path.lineTo(v[i], v[i + 1])
            i += 2
        }
        path.close()
        c.drawPath(path, fill(col))
    }
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, col: Int, width: Float) =
        c.drawLine(x1, y1, x2, y2, pen(col, width))
    fun petals(k: Int, r: Float, wide: Float, col: Int) {
        for (i in 0 until k) {
            val t = i * H_TAU / k
            oval(50f + cos(t) * r / 2f, 50f + sin(t) * r / 2f, r / 2f, wide, t, col)
        }
    }
    fun star(k: Int, big: Float, small: Float, col: Int) {
        val path = Path()
        for (i in 0 until k * 2) {
            val t = -H_PI / 2f + i * H_PI / k
            val q = if (i % 2 == 1) small else big
            val x = 50f + cos(t) * q
            val y = 50f + sin(t) * q
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        c.drawPath(path, fill(col))
    }
    fun heart(x: Float, y: Float, m: Float, col: Int) {
        val path = Path()
        path.moveTo(x, y + m * 0.45f)
        path.cubicTo(x - m * 0.75f, y - m * 0.05f, x - m * 0.4f, y - m * 0.65f, x, y - m * 0.2f)
        path.cubicTo(x + m * 0.4f, y - m * 0.65f, x + m * 0.75f, y - m * 0.05f, x, y + m * 0.45f)
        c.drawPath(path, fill(col))
    }

    when (n % 20) {
        0 -> {
            petals(5 + n % 4, 42f, 13f, a)
            dot(50f, 50f, 11f, b)
        }
        1 -> {
            poly(a, 50f, 6f, 80f, 35f, 78f, 64f, 50f, 94f, 22f, 64f, 20f, 35f)
            line(50f, 12f, 50f, 90f, b, 3f)
            var y = 32f
            while (y < 75f) {
                line(50f, y + 10f, 70f, y, b, 2f)
                line(50f, y + 10f, 30f, y, b, 2f)
                y += 14f
            }
        }
        2 -> {
            heart(50f, 52f, 82f, a)
            heart(50f, 52f, 42f, b)
        }
        3 -> {
            oval(50f, 32f, 9f, 20f, 0f, b)
            arc(50f, 55f, 38f, 38f, 0f, 180f, a)
            line(12f, 55f, 88f, 55f, d, 5f)
        }
        4 -> {
            oval(50f, 62f, 30f, 27f, 0f, a)
            dot(50f, 28f, 12f, b)
            oval(36f, 28f, 6f, 14f, -0.8f, d)
            oval(64f, 28f, 6f, 14f, 0.8f, d)
            line(23f, 62f, 77f, 62f, b, 5f)
        }
        5 -> {
            line(50f, 66f, 50f, 96f, b, 1.5f)
            oval(50f, 38f, 27f, 32f, 0f, a)
            oval(40f, 26f, 6f, 10f, 0.5f, 0x99FFFFFF.toInt())
        }
        6 -> {
            star(5 + n % 4, 46f, 20f, a)
            dot(50f, 50f, 9f, b)
        }
        7 -> {
            oval(30f, 36f, 22f, 19f, 0.5f, a)
            oval(70f, 36f, 22f, 19f, -0.5f, a)
            oval(34f, 68f, 16f, 15f, 0f, b)
            oval(66f, 68f, 16f, 15f, 0f, b)
            line(50f, 28f, 50f, 80f, d, 6f)
        }
        8 -> {
            line(30f, 96f, 56f, 40f, b, 3f)
            oval(56f, 40f, 22f, 34f, 0.35f, d)
            oval(57f, 37f, 14f, 22f, 0.35f, a)
            dot(58f, 34f, 7f, b)
        }
        9 -> {
            line(50f, 4f, 50f, 20f, b, 2f)
            oval(50f, 50f, 30f, 32f, 0f, a)
            oval(50f, 50f, 13f, 32f, 0f, b)
            poly(d, 34f, 18f, 66f, 18f, 62f, 26f, 38f, 26f)
            poly(d, 38f, 78f, 62f, 78f, 50f, 96f)
        }
        10 -> {
            poly(a, 12f, 76f, 8f, 28f, 30f, 52f, 50f, 16f, 70f, 52f, 92f, 28f, 88f, 76f)
            poly(b, 12f, 78f, 88f, 78f, 88f, 90f, 12f, 90f)
            dot(50f, 16f, 6f, d)
        }
        11 -> {
            c.drawCircle(37f, 56f, 23f, pen(a, 8f))
            c.drawCircle(63f, 56f, 23f, pen(b, 8f))
            dot(37f, 30f, 7f, d)
        }
        12 -> {
            poly(a, 20f, 44f, 80f, 44f, 80f, 92f, 20f, 92f)
            poly(d, 14f, 32f, 86f, 32f, 86f, 46f, 14f, 46f)
            poly(b, 43f, 32f, 57f, 32f, 57f, 92f, 43f, 92f)
            oval(38f, 23f, 13f, 8f, 0.4f, b)
            oval(62f, 23f, 13f, 8f, -0.4f, b)
        }
        13 -> {
            poly(a, 14f, 64f, 86f, 64f, 86f, 92f, 14f, 92f)
            poly(b, 27f, 40f, 73f, 40f, 73f, 64f, 27f, 64f)
            line(50f, 24f, 50f, 40f, d, 5f)
            oval(50f, 17f, 5f, 9f, 0f, 0xFFFFB627.toInt())
        }
        14 -> {
            val path = Path()
            path.moveTo(62f, 8f)
            path.cubicTo(100f, 44f, 84f, 94f, 48f, 92f)
            path.cubicTo(8f, 90f, 10f, 40f, 44f, 42f)
            path.cubicTo(70f, 44f, 66f, 74f, 48f, 70f)
            path.cubicTo(80f, 62f, 78f, 30f, 62f, 8f)
            c.drawPath(path, fill(a))
            dot(46f, 58f, 7f, b)
        }
        15 -> {
            for (t in floatArrayOf(-1.1f, -0.55f, 0.55f, 1.1f, 0f)) {
                oval(50f + sin(t) * 26f, 62f - cos(t) * 22f, 12f, 28f, t, if (t != 0f) a else b)
            }
            arc(50f, 66f, 34f, 34f, 0f, 180f, d)
        }
        16 -> {
            val path = Path()
            path.moveTo(16f, 76f)
            path.quadTo(30f, 66f, 30f, 44f)
            path.cubicTo(30f, 8f, 70f, 8f, 70f, 44f)
            path.quadTo(70f, 66f, 84f, 76f)
            path.close()
            c.drawPath(path, fill(a))
            dot(50f, 85f, 8f, b)
            dot(50f, 13f, 6f, d)
        }
        17 -> {
            arc(50f, 52f, 42f, 42f, 180f, 180f, a)
            arc(50f, 52f, 15f, 42f, 180f, 180f, b)
            line(50f, 50f, 50f, 92f, d, 4f)
            var x = 12f
            while (x < 95f) {
                dot(x, 56f, 4f, b)
                x += 15f
            }
        }
        18 -> {
            val path = Path()
            path.arcTo(RectF(10f, 10f, 90f, 90f), 34f, 270f)
            path.cubicTo(20f, 30f, 30f, 82f, 83f, 73f)
            path.close()
            c.drawPath(path, fill(a))
            dot(72f, 34f, 7f, b)
            dot(84f, 52f, 4f, b)
        }
        else -> {
            petals(14, 46f, 7f, a)
            petals(9, 32f, 9f, b)
            petals(6, 19f, 7f, d)
            dot(50f, 50f, 6f, a)
        }
    }

    when ((n / 20) % 4) {
        1 -> for (i in 0 until 4) dot(if (i % 2 == 1) 91f else 9f, if (i > 1) 91f else 9f, 4f, b)
        2 -> c.drawCircle(50f, 50f, 48f, pen(b, 2f))
        3 -> {
            dot(12f, 14f, 3f, d)
            dot(88f, 20f, 4f, b)
            dot(10f, 82f, 4f, a)
        }
    }
    return bmp
}
