package com.clipforge.editor

import android.media.MediaMetadataRetriever
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// animation ki ghadi: sirf wahi hissa dobara banta hai jo ise padhta hai
object AnimClock {
    var ms by mutableStateOf(0L)
}

class AnimXf(
    val alpha: Float = 1f,
    val sx: Float = 1f,
    val sy: Float = 1f,
    val dx: Float = 0f,
    val dy: Float = 0f,
    val rot: Float = 0f,
    val color: Int = 0
)

class AnimPreset(
    val id: String,
    val name: String,
    val kind: String,
    val category: String,
    val letter: Boolean,
    val order: String,
    val ms: Int,
    val fade: Boolean,
    val strength: Float,
    val palette: IntArray? = null,
    val mode: String = ""
)

class BasicKind(val id: String, val name: String, val category: String)

class Palette(val collection: String, val name: String, val colors: IntArray)

fun col(v: Long): Int {
    return v.toInt()
}

fun clamp01(x: Float): Float {
    return max(0f, min(1f, x))
}

fun easeOut(p: Float): Float {
    val q = 1f - p
    return 1f - q * q * q
}

fun easeBack(p: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val q = p - 1f
    return 1f + c3 * q * q * q + c1 * q * q
}

fun easeBounce(p: Float): Float {
    val n1 = 7.5625f
    val d1 = 2.75f
    return if (p < 1f / d1) {
        n1 * p * p
    } else if (p < 2f / d1) {
        val q = p - 1.5f / d1
        n1 * q * q + 0.75f
    } else if (p < 2.5f / d1) {
        val q = p - 2.25f / d1
        n1 * q * q + 0.9375f
    } else {
        val q = p - 2.625f / d1
        n1 * q * q + 0.984375f
    }
}

fun easeElastic(p: Float): Float {
    if (p <= 0f) return 0f
    if (p >= 1f) return 1f
    val c4 = (2.0 * PI / 3.0)
    return (2.0.pow(-10.0 * p) * sin((p * 10.0 - 0.75) * c4) + 1.0).toFloat()
}

fun lerpColor(a: Int, b: Int, t: Float): Int {
    val tt = clamp01(t)
    val ar = (a shr 16) and 0xFF
    val ag = (a shr 8) and 0xFF
    val ab = a and 0xFF
    val br = (b shr 16) and 0xFF
    val bg = (b shr 8) and 0xFF
    val bb = b and 0xFF
    val r = (ar + (br - ar) * tt).toInt()
    val g = (ag + (bg - ag) * tt).toInt()
    val bl = (ab + (bb - ab) * tt).toInt()
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
}

fun paletteAt(cols: IntArray, pos: Float): Int {
    val n = cols.size
    if (n == 1) return cols[0]
    val p = pos - floor(pos)
    val seg = p * n
    val i = floor(seg).toInt() % n
    val f = seg - floor(seg)
    return lerpColor(cols[i], cols[(i + 1) % n], f)
}

val palettes: List<Palette> = listOf(
    Palette("Grading", "Teal Orange", intArrayOf(col(0xFF00B3B3), col(0xFFFF8C42))),
    Palette("Grading", "Golden Hour", intArrayOf(col(0xFFFFD36E), col(0xFFFF8A3D), col(0xFFD94F30))),
    Palette("Grading", "Noir Blue", intArrayOf(col(0xFF1E3A5F), col(0xFF5B9BD5), col(0xFFB8D8F0))),
    Palette("Grading", "Vintage Film", intArrayOf(col(0xFFD9B77E), col(0xFF9C6B3E), col(0xFF5E3B26))),
    Palette("Grading", "Moody Green", intArrayOf(col(0xFF1F4D3A), col(0xFF4F9D69), col(0xFFC4E3B5))),
    Palette("Neon", "Neon Pink", intArrayOf(col(0xFFFF2E93), col(0xFFFF77D4))),
    Palette("Neon", "Neon Blue", intArrayOf(col(0xFF00E5FF), col(0xFF2979FF))),
    Palette("Neon", "Neon Lime", intArrayOf(col(0xFFB6FF00), col(0xFF00FF9C))),
    Palette("Neon", "Neon Purple", intArrayOf(col(0xFFB400FF), col(0xFF6A00FF), col(0xFFFF00E5))),
    Palette("Neon", "Neon Sunset", intArrayOf(col(0xFFFF2E63), col(0xFFFFB400), col(0xFFFF6A00))),
    Palette("Pastel", "Pastel Candy", intArrayOf(col(0xFFFFC1E3), col(0xFFC1E1FF), col(0xFFFFF3B0))),
    Palette("Pastel", "Pastel Sky", intArrayOf(col(0xFFB5DEFF), col(0xFFE0F2FF))),
    Palette("Pastel", "Pastel Mint", intArrayOf(col(0xFFB8F2D8), col(0xFFE3FFF1))),
    Palette("Pastel", "Pastel Peach", intArrayOf(col(0xFFFFD1B3), col(0xFFFFE9DA))),
    Palette("Pastel", "Pastel Lilac", intArrayOf(col(0xFFD9C2FF), col(0xFFF1E8FF))),
    Palette("Nature", "Forest", intArrayOf(col(0xFF2D6A4F), col(0xFF95D5B2))),
    Palette("Nature", "Ocean", intArrayOf(col(0xFF0077B6), col(0xFF00B4D8), col(0xFF90E0EF))),
    Palette("Nature", "Aurora", intArrayOf(col(0xFF00FFA3), col(0xFF7B2FFF), col(0xFF00C2FF))),
    Palette("Nature", "Desert", intArrayOf(col(0xFFE9C46A), col(0xFFF4A261), col(0xFFE76F51))),
    Palette("Nature", "Meadow", intArrayOf(col(0xFF8AC926), col(0xFFFFCA3A))),
    Palette("Fire & Ice", "Fire", intArrayOf(col(0xFFFFD60A), col(0xFFFF7A00), col(0xFFD00000))),
    Palette("Fire & Ice", "Ice", intArrayOf(col(0xFFE0FBFC), col(0xFF98C1D9), col(0xFF3D5A80))),
    Palette("Fire & Ice", "Lava", intArrayOf(col(0xFFFF4800), col(0xFF9D0208))),
    Palette("Fire & Ice", "Frost", intArrayOf(col(0xFFFFFFFF), col(0xFF8ECAE6))),
    Palette("Fire & Ice", "Ember", intArrayOf(col(0xFFFFB703), col(0xFFFB5607))),
    Palette("Luxe", "Gold", intArrayOf(col(0xFFFFD700), col(0xFFB8860B))),
    Palette("Luxe", "Silver", intArrayOf(col(0xFFF5F5F5), col(0xFF9E9E9E))),
    Palette("Luxe", "Rose Gold", intArrayOf(col(0xFFF7CAC9), col(0xFFB76E79))),
    Palette("Luxe", "Royal", intArrayOf(col(0xFF4A00E0), col(0xFFFFD700))),
    Palette("Luxe", "Midnight", intArrayOf(col(0xFF0B1D51), col(0xFF7C83FD)))
)

fun basicIn(kind: String, p0: Float, fade: Boolean): AnimXf {
    val p = clamp01(p0)
    val e = easeOut(p)
    val a = if (kind == "fade" || fade) p else min(1f, p * 5f)
    return when (kind) {
        "fade" -> AnimXf(alpha = p)
        "zoomIn" -> {
            val s = 0.2f + 0.8f * e
            AnimXf(a, s, s)
        }
        "zoomOut" -> {
            val s = 2.6f - 1.6f * e
            AnimXf(a, s, s)
        }
        "stretchX" -> AnimXf(a, sx = 0.1f + 0.9f * e)
        "stretchY" -> AnimXf(a, sy = 0.1f + 0.9f * e)
        "slideL" -> AnimXf(a, dx = -0.4f * (1f - e))
        "slideR" -> AnimXf(a, dx = 0.4f * (1f - e))
        "slideU" -> AnimXf(a, dy = -0.4f * (1f - e))
        "slideD" -> AnimXf(a, dy = 0.4f * (1f - e))
        "slideUL" -> AnimXf(a, dx = -0.3f * (1f - e), dy = -0.3f * (1f - e))
        "slideUR" -> AnimXf(a, dx = 0.3f * (1f - e), dy = -0.3f * (1f - e))
        "slideDL" -> AnimXf(a, dx = -0.3f * (1f - e), dy = 0.3f * (1f - e))
        "slideDR" -> AnimXf(a, dx = 0.3f * (1f - e), dy = 0.3f * (1f - e))
        "drop" -> AnimXf(a, dy = -0.5f * (1f - p) * (1f - p))
        "rise" -> AnimXf(a, dy = 0.5f * (1f - p) * (1f - p))
        "rotCW" -> AnimXf(a, rot = -90f * (1f - e))
        "rotCCW" -> AnimXf(a, rot = 90f * (1f - e))
        "spin" -> AnimXf(a, e, e, rot = 360f * (1f - e))
        "flipX" -> AnimXf(a, sx = max(0.02f, e))
        "flipY" -> AnimXf(a, sy = max(0.02f, e))
        "swing" -> AnimXf(a, rot = 40f * (1f - p) * sin(p * 9.4248f))
        "pop" -> {
            val s = max(0f, easeBack(p))
            AnimXf(a, s, s)
        }
        "bounce" -> AnimXf(a, dy = -0.35f * (1f - easeBounce(p)))
        "elastic" -> {
            val s = max(0f, easeElastic(p))
            AnimXf(a, s, s)
        }
        else -> AnimXf(alpha = p)
    }
}

fun letterKindState(kind: String, p0: Float): AnimXf {
    val p = clamp01(p0)
    val e = easeOut(p)
    return when (kind) {
        "fade" -> AnimXf(alpha = p)
        "rise" -> AnimXf(alpha = p, dy = 0.12f * (1f - e))
        "drop" -> AnimXf(alpha = p, dy = -0.12f * (1f - e))
        "zoom" -> AnimXf(alpha = p, sx = e, sy = e)
        "spin" -> AnimXf(alpha = p, sx = e, sy = e, rot = 270f * (1f - e))
        "slideL" -> AnimXf(alpha = p, dx = -0.15f * (1f - e))
        "slideR" -> AnimXf(alpha = p, dx = 0.15f * (1f - e))
        "pop" -> {
            val s = max(0f, easeBack(p))
            AnimXf(alpha = min(1f, p * 4f), sx = s, sy = s)
        }
        "bounce" -> AnimXf(alpha = min(1f, p * 4f), dy = -0.15f * (1f - easeBounce(p)))
        "rotate" -> AnimXf(alpha = p, rot = 90f * (1f - e))
        "flipY" -> AnimXf(alpha = p, sy = max(0.02f, e))
        "stretch" -> AnimXf(alpha = p, sx = 0.1f + 0.9f * e)
        "type" -> AnimXf(alpha = if (p > 0f) 1f else 0f)
        else -> AnimXf(alpha = p)
    }
}

fun orderValue(order: String, i: Int, n: Int): Float {
    if (n <= 1) return 0f
    val f = i.toFloat() / (n - 1)
    return when (order) {
        "rtl" -> 1f - f
        "center" -> abs(f - 0.5f) * 2f
        "edges" -> 1f - abs(f - 0.5f) * 2f
        "random" -> (((i * 7919 + 13) % n).toFloat() / (n - 1)).coerceIn(0f, 1f)
        else -> f
    }
}

fun letterState(p: AnimPreset, prog: Float, i: Int, n: Int, base: Int): AnimXf {
    val idx = if (i < 0) 0 else i
    val cnt = if (i < 0) 1 else n
    val o = orderValue(p.order, idx, cnt)
    val spread = if (p.kind == "type") 0.95f else 0.6f
    val pi = clamp01((prog - o * spread) / (1f - spread))
    val st = letterKindState(p.kind, pi)
    val pal = p.palette
    if (pal != null && pi < 1f) {
        val c = lerpColor(paletteAt(pal, o), base, pi)
        return AnimXf(st.alpha, st.sx, st.sy, st.dx, st.dy, st.rot, c)
    }
    return st
}

fun presetState(p: AnimPreset, prog: Float, i: Int, n: Int, base: Int): AnimXf {
    return if (p.letter) letterState(p, prog, i, n, base) else basicIn(p.kind, prog, p.fade)
}

fun loopState(p: AnimPreset, cycles: Float, i: Int, n: Int, base: Int): AnimXf {
    val st = p.strength
    val tw = (2.0 * PI * cycles).toFloat()
    val ph = cycles - floor(cycles)
    val idx = if (i < 0) 0 else i
    val cnt = if (i < 0) 1 else n
    val li = idx.toFloat() / max(1, cnt)
    val pal = p.palette
    if (pal != null) {
        return when (p.mode) {
            "cycle" -> AnimXf(color = paletteAt(pal, cycles * 0.5f))
            "wave" -> AnimXf(color = paletteAt(pal, cycles * 0.5f - li))
            "flash" -> AnimXf(color = if (ph < 0.5f) base else paletteAt(pal, cycles * 0.5f))
            "shimmer" -> {
                val d = abs(ph * 1.4f - 0.2f - li)
                val bump = max(0f, 1f - d * 4f)
                val s = 1f + 0.1f * bump
                AnimXf(sx = s, sy = s, color = lerpColor(base, paletteAt(pal, li), bump))
            }
            else -> AnimXf()
        }
    }
    return when (p.kind) {
        "pulse" -> {
            val s = 1f + 0.08f * st * sin(tw)
            AnimXf(sx = s, sy = s)
        }
        "float" -> AnimXf(dy = 0.02f * st * sin(tw))
        "sway" -> AnimXf(dx = 0.02f * st * sin(tw))
        "shake" -> AnimXf(dx = 0.012f * st * sin(tw * 8f))
        "wobble" -> AnimXf(rot = 6f * st * sin(tw))
        "swingL" -> AnimXf(rot = 15f * st * sin(tw))
        "spin" -> AnimXf(rot = 360f * ph)
        "bounceL" -> AnimXf(dy = -0.04f * st * abs(sin(tw / 2f)))
        "blink" -> AnimXf(alpha = if (ph < 0.5f) 1f else 1f - 0.75f * min(1f, st))
        "heartbeat" -> {
            val k = exp(-60f * (ph - 0.1f) * (ph - 0.1f)) + exp(-60f * (ph - 0.3f) * (ph - 0.3f))
            val s = 1f + 0.15f * st * k
            AnimXf(sx = s, sy = s)
        }
        "jelly" -> AnimXf(sx = 1f + 0.1f * st * sin(tw), sy = 1f - 0.1f * st * sin(tw))
        "breathe" -> AnimXf(alpha = 1f - 0.4f * min(1f, st) * (0.5f + 0.5f * sin(tw)))
        "wave" -> AnimXf(dy = 0.03f * st * sin(tw - li * 6.2832f))
        "hop" -> AnimXf(dy = -0.03f * st * abs(sin(tw / 2f - li * 3.1416f)))
        "wobbleL" -> AnimXf(rot = 10f * st * sin(tw + li * 6.2832f))
        "pulseL" -> {
            val s = 1f + 0.2f * st * sin(tw - li * 6.2832f)
            AnimXf(sx = s, sy = s)
        }
        "fadeWave" -> AnimXf(alpha = 0.4f + 0.6f * (0.5f + 0.5f * sin(tw - li * 6.2832f)))
        else -> AnimXf()
    }
}

val basicKinds = listOf(
    BasicKind("fade", "Fade", "Fade & Zoom"),
    BasicKind("zoomIn", "Zoom In", "Fade & Zoom"),
    BasicKind("zoomOut", "Zoom Out", "Fade & Zoom"),
    BasicKind("stretchX", "Stretch Wide", "Fade & Zoom"),
    BasicKind("stretchY", "Stretch Tall", "Fade & Zoom"),
    BasicKind("slideL", "Slide from Left", "Slide"),
    BasicKind("slideR", "Slide from Right", "Slide"),
    BasicKind("slideU", "Slide from Top", "Slide"),
    BasicKind("slideD", "Slide from Bottom", "Slide"),
    BasicKind("slideUL", "Slide from Top-Left", "Slide"),
    BasicKind("slideUR", "Slide from Top-Right", "Slide"),
    BasicKind("slideDL", "Slide from Bottom-Left", "Slide"),
    BasicKind("slideDR", "Slide from Bottom-Right", "Slide"),
    BasicKind("drop", "Drop", "Slide"),
    BasicKind("rise", "Rise", "Slide"),
    BasicKind("rotCW", "Rotate Right", "Rotate & Flip"),
    BasicKind("rotCCW", "Rotate Left", "Rotate & Flip"),
    BasicKind("spin", "Spin", "Rotate & Flip"),
    BasicKind("flipX", "Flip Horizontal", "Rotate & Flip"),
    BasicKind("flipY", "Flip Vertical", "Rotate & Flip"),
    BasicKind("swing", "Swing", "Rotate & Flip"),
    BasicKind("pop", "Pop", "Bounce & Pop"),
    BasicKind("bounce", "Bounce", "Bounce & Pop"),
    BasicKind("elastic", "Elastic", "Bounce & Pop")
)

val letterKinds = listOf(
    "fade" to "Fade",
    "rise" to "Rise",
    "drop" to "Drop",
    "zoom" to "Zoom",
    "spin" to "Spin",
    "slideL" to "Slide Left",
    "slideR" to "Slide Right",
    "pop" to "Pop",
    "bounce" to "Bounce",
    "rotate" to "Rotate",
    "flipY" to "Flip",
    "stretch" to "Stretch"
)

val revealKinds = listOf(
    "fade" to "Fade",
    "rise" to "Rise",
    "zoom" to "Zoom",
    "pop" to "Pop",
    "drop" to "Drop",
    "spin" to "Spin"
)

val orderList = listOf(
    "ltr" to "Left to Right",
    "rtl" to "Right to Left",
    "center" to "Centre Out",
    "edges" to "Edges In",
    "random" to "Random"
)

fun buildPresets(prefix: String): List<AnimPreset> {
    val list = ArrayList<AnimPreset>()
    for (k in basicKinds) {
        for (fd in listOf(false, true)) {
            if (k.id == "fade" && fd) continue
            val nm = k.name + (if (fd) " + Fade" else "")
            val id = prefix + ":" + k.id + ":" + (if (fd) "f" else "n")
            list.add(AnimPreset(id, nm, k.id, k.category, false, "", 1000, fd, 1f))
        }
    }
    for (k in letterKinds) {
        for (o in orderList) {
            val nm = "Letters " + k.second + " · " + o.second
            val id = prefix + ":L:" + k.first + ":" + o.first
            list.add(AnimPreset(id, nm, k.first, "Single Letter", true, o.first, 1200, true, 1f))
        }
    }
    for (o in listOf("ltr" to "Left to Right", "rtl" to "Right to Left")) {
        val nm = "Typewriter · " + o.second
        val id = prefix + ":T:" + o.first
        list.add(AnimPreset(id, nm, "type", "Typewriter", true, o.first, 1500, true, 1f))
    }
    for (pi in 0 until 15) {
        val pal = palettes[pi]
        val cat = pal.collection + " · " + pal.name
        for (k in revealKinds) {
            for (o in orderList) {
                val nm = k.second + " · " + o.second + " · " + pal.name
                val id = prefix + ":C:" + pal.name + ":" + k.first + ":" + o.first
                list.add(AnimPreset(id, nm, k.first, cat, true, o.first, 1400, true, 1f, pal.colors, ""))
            }
        }
    }
    return list
}

fun buildLoops(): List<AnimPreset> {
    val list = ArrayList<AnimPreset>()
    val kinds = listOf(
        Triple("pulse", "Pulse", false),
        Triple("float", "Float", false),
        Triple("sway", "Sway", false),
        Triple("shake", "Shake", false),
        Triple("wobble", "Wobble", false),
        Triple("swingL", "Swing", false),
        Triple("spin", "Spin Around", false),
        Triple("bounceL", "Bounce", false),
        Triple("blink", "Blink", false),
        Triple("heartbeat", "Heartbeat", false),
        Triple("jelly", "Jelly", false),
        Triple("breathe", "Breathe", false),
        Triple("wave", "Letters Wave", true),
        Triple("hop", "Letters Hop", true),
        Triple("wobbleL", "Letters Wobble", true),
        Triple("pulseL", "Letters Pulse", true),
        Triple("fadeWave", "Letters Fade Wave", true)
    )
    val strengths = listOf("Soft" to 0.6f, "Strong" to 1.2f)
    for (k in kinds) {
        for (st in strengths) {
            val nm = k.second + " · " + st.first
            val id = "loop:" + k.first + ":" + st.first
            val cat = if (k.third) "Letters" else "Whole Text"
            list.add(AnimPreset(id, nm, k.first, cat, k.third, "ltr", if (k.third) 1800 else 1500, true, st.second))
        }
    }
    val modes = listOf(
        Triple("cycle", "Cycle", 3000),
        Triple("wave", "Wave", 2600),
        Triple("flash", "Flash", 1200),
        Triple("shimmer", "Shimmer", 2200)
    )
    val collections = listOf("Grading", "Neon", "Pastel", "Nature", "Fire & Ice", "Luxe")
    for (collection in collections) {
        for (pal in palettes.filter { it.collection == collection }) {
            for (m in modes) {
                val letter = m.first == "wave" || m.first == "shimmer"
                val nm = pal.name + " · " + m.second
                val id = "loop:C:" + pal.name + ":" + m.first
                list.add(
                    AnimPreset(id, nm, m.first, "Colour Loop · " + collection, letter, "ltr", m.third, true, 1f, pal.colors, m.first)
                )
            }
        }
    }
    return list
}

val inPresets: List<AnimPreset> = buildPresets("in")
val outPresets: List<AnimPreset> = buildPresets("out")
val loopPresets: List<AnimPreset> = buildLoops()
val animById: Map<String, AnimPreset> = (inPresets + outPresets + loopPresets).associateBy { it.id }
val animTotalCount: Int = inPresets.size + outPresets.size + loopPresets.size

fun effMs(p: AnimPreset, speed: Int): Float {
    return max(150f, p.ms / (1f + speed * 0.25f))
}

fun speedWord(level: Int): String {
    return when {
        level <= 0 -> "Normal"
        level < 5 -> "Quicker"
        level == 5 -> "Medium"
        level < 10 -> "Fast"
        else -> "Fastest"
    }
}

fun isLetterMode(ov: Overlay): Boolean {
    return listOf(ov.animIn, ov.animOut, ov.animLoop).any { animById[it]?.letter == true }
}

fun animLifeMs(ov: Overlay, totalMs: Long): Long {
    return if (ov.durMs > 0L) ov.durMs else maxOf(500L, totalMs - ov.startMs)
}

fun evalAnim(ov: Overlay, tMs: Long, lifeMs: Long, i: Int, n: Int): AnimXf {
    var a = 1f
    var sx = 1f
    var sy = 1f
    var dx = 0f
    var dy = 0f
    var rot = 0f
    var color = 0
    val pin = animById[ov.animIn]
    if (pin != null) {
        val st = presetState(pin, clamp01(tMs.toFloat() / effMs(pin, ov.animSpeed)), i, n, ov.color)
        a *= st.alpha
        sx *= st.sx
        sy *= st.sy
        dx += st.dx
        dy += st.dy
        rot += st.rot
        if (st.color != 0) color = st.color
    }
    val pout = animById[ov.animOut]
    if (pout != null) {
        val q = clamp01((lifeMs - tMs).toFloat() / effMs(pout, ov.animSpeed))
        val st = presetState(pout, q, i, n, ov.color)
        a *= st.alpha
        sx *= st.sx
        sy *= st.sy
        dx += st.dx
        dy += st.dy
        rot += st.rot
        if (st.color != 0) color = st.color
    }
    val pl = animById[ov.animLoop]
    if (pl != null) {
        val st = loopState(pl, tMs.toFloat() / effMs(pl, ov.animSpeed), i, n, ov.color)
        a *= st.alpha
        sx *= st.sx
        sy *= st.sy
        dx += st.dx
        dy += st.dy
        rot += st.rot
        if (st.color != 0) color = st.color
    }
    return AnimXf(a, sx, sy, dx, dy, rot, color)
}

fun cardXf(p: AnimPreset, tab: String, clock: Long, i: Int, n: Int): AnimXf {
    val cyc = (p.ms + 900).toLong()
    val t = (clock % cyc).toFloat()
    val white = 0xFFFFFFFF.toInt()
    return when (tab) {
        "in" -> presetState(p, clamp01(t / p.ms), i, n, white)
        "out" -> presetState(p, 1f - clamp01((t - 600f) / p.ms), i, n, white)
        else -> loopState(p, (clock % (p.ms.toLong() * 10L)).toFloat() / p.ms, i, n, white)
    }
}

fun computeTotalMs(mediaFolder: File?, clips: List<Clip>): Long {
    if (mediaFolder == null) return 0L
    var total = 0L
    for (c in clips) {
        val f = File(mediaFolder, c.file)
        if (isVideoFile(f)) {
            var full = 0L
            try {
                val r = MediaMetadataRetriever()
                r.setDataSource(f.absolutePath)
                full = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                r.release()
            } catch (e: Exception) {
            }
            val end = if (c.endMs > 0L) c.endMs else full
            total += max(0L, end - c.startMs)
        } else {
            total += c.photoMs
        }
    }
    return total
}

@Composable
fun AnimLetters(
    text: String,
    color: Color,
    fontSp: TextUnit,
    unitW: Float,
    unitH: Float,
    letterMode: Boolean,
    xfOf: (Int, Int) -> AnimXf,
    modifier: Modifier = Modifier
) {
    if (letterMode) {
        Row(modifier) {
            val n = text.length
            for (i in 0 until n) {
                val xf = xfOf(i, n)
                val c = if (xf.color != 0) Color(xf.color) else color
                Text(
                    text[i].toString(),
                    color = c.copy(alpha = xf.alpha.coerceIn(0f, 1f)),
                    fontSize = fontSp,
                    modifier = Modifier.graphicsLayer {
                        translationX = xf.dx * unitW
                        translationY = xf.dy * unitH
                        scaleX = xf.sx
                        scaleY = xf.sy
                        rotationZ = xf.rot
                    }
                )
            }
        }
    } else {
        val xf = xfOf(-1, 1)
        val c = if (xf.color != 0) Color(xf.color) else color
        Text(
            text,
            color = c.copy(alpha = xf.alpha.coerceIn(0f, 1f)),
            fontSize = fontSp,
            modifier = modifier.graphicsLayer {
                translationX = xf.dx * unitW
                translationY = xf.dy * unitH
                scaleX = xf.sx
                scaleY = xf.sy
                rotationZ = xf.rot
            }
        )
    }
}

@Composable
fun AnimCard(p: AnimPreset, tab: String, selected: Boolean, clock: Long, onClick: () -> Unit) {
    val density = LocalDensity.current
    val wDp = 104.dp
    val hDp = 52.dp
    val unitW = with(density) { wDp.toPx() }
    val unitH = with(density) { hDp.toPx() }
    // chhote card 20 baar per second kaafi hain, isse phone par bojh kam
    val tick by remember { derivedStateOf { AnimClock.ms / 50L * 50L } }
    val borderMod = if (selected) {
        Modifier.border(2.dp, Theme.accent, RoundedCornerShape(10.dp))
    } else {
        Modifier
    }
    Column(
        Modifier
            .width(wDp)
            .clip(RoundedCornerShape(10.dp))
            .background(Theme.surface)
            .then(borderMod)
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(wDp, hDp)
                .clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            AnimLetters(
                "Abc",
                Color.White,
                20.sp,
                unitW,
                unitH,
                p.letter,
                { i, n -> cardXf(p, tab, tick, i, n) }
            )
        }
        Text(
            p.name,
            color = Color.White,
            fontSize = 9.sp,
            textAlign = TextAlign.Center,
            maxLines = 3,
            modifier = Modifier
                .padding(horizontal = 4.dp, vertical = 3.dp)
                .height(38.dp)
        )
    }
}
