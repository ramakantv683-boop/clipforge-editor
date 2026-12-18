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

class AnimXf(
    val alpha: Float = 1f,
    val sx: Float = 1f,
    val sy: Float = 1f,
    val dx: Float = 0f,
    val dy: Float = 0f,
    val rot: Float = 0f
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
    val strength: Float
)

class BasicKind(val id: String, val name: String, val category: String)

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

fun letterState(p: AnimPreset, prog: Float, i: Int, n: Int): AnimXf {
    val idx = if (i < 0) 0 else i
    val cnt = if (i < 0) 1 else n
    val o = orderValue(p.order, idx, cnt)
    val spread = if (p.kind == "type") 0.95f else 0.6f
    val pi = clamp01((prog - o * spread) / (1f - spread))
    return letterKindState(p.kind, pi)
}

fun presetState(p: AnimPreset, prog: Float, i: Int, n: Int): AnimXf {
    return if (p.letter) letterState(p, prog, i, n) else basicIn(p.kind, prog, p.fade)
}

fun loopState(p: AnimPreset, cycles: Float, i: Int, n: Int): AnimXf {
    val st = p.strength
    val tw = (2.0 * PI * cycles).toFloat()
    val ph = cycles - floor(cycles)
    val idx = if (i < 0) 0 else i
    val cnt = if (i < 0) 1 else n
    val li = idx.toFloat() / max(1, cnt)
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

fun buildPresets(prefix: String): List<AnimPreset> {
    val list = ArrayList<AnimPreset>()
    val speeds = listOf("Slow" to 1400, "Normal" to 800, "Fast" to 400)
    for (k in basicKinds) {
        for (sp in speeds) {
            for (fd in listOf(false, true)) {
                if (k.id == "fade" && fd) continue
                val nm = k.name + " · " + sp.first + (if (fd) " · Fade" else "")
                val id = prefix + ":" + k.id + ":" + sp.second + ":" + (if (fd) "f" else "n")
                list.add(AnimPreset(id, nm, k.id, k.category, false, "", sp.second, fd, 1f))
            }
        }
    }
    val lspeeds = listOf("Normal" to 1000, "Fast" to 600)
    val orders = listOf(
        "ltr" to "Left to Right",
        "rtl" to "Right to Left",
        "center" to "Centre Out",
        "edges" to "Edges In",
        "random" to "Random"
    )
    for (k in letterKinds) {
        for (o in orders) {
            for (sp in lspeeds) {
                val nm = "Letters " + k.second + " · " + o.second + " · " + sp.first
                val id = prefix + ":L:" + k.first + ":" + o.first + ":" + sp.second
                list.add(AnimPreset(id, nm, k.first, "Single Letter", true, o.first, sp.second, true, 1f))
            }
        }
    }
    val tspeeds = listOf("Slow" to 2000, "Normal" to 1200, "Fast" to 700)
    for (o in listOf("ltr" to "Left to Right", "rtl" to "Right to Left")) {
        for (sp in tspeeds) {
            val nm = "Typewriter · " + o.second + " · " + sp.first
            val id = prefix + ":T:" + o.first + ":" + sp.second
            list.add(AnimPreset(id, nm, "type", "Typewriter", true, o.first, sp.second, true, 1f))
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
    val speeds = listOf("Slow" to 2500, "Normal" to 1500, "Fast" to 800)
    val strengths = listOf("Soft" to 0.6f, "Strong" to 1.2f)
    for (k in kinds) {
        for (sp in speeds) {
            for (st in strengths) {
                val nm = k.second + " · " + sp.first + " · " + st.first
                val id = "loop:" + k.first + ":" + sp.second + ":" + st.first
                val cat = if (k.third) "Letters" else "Whole Text"
                list.add(AnimPreset(id, nm, k.first, cat, k.third, "ltr", sp.second, true, st.second))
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
    val pin = animById[ov.animIn]
    if (pin != null) {
        val st = presetState(pin, clamp01(tMs.toFloat() / pin.ms), i, n)
        a *= st.alpha
        sx *= st.sx
        sy *= st.sy
        dx += st.dx
        dy += st.dy
        rot += st.rot
    }
    val pout = animById[ov.animOut]
    if (pout != null) {
        val q = clamp01((lifeMs - tMs).toFloat() / pout.ms)
        val st = presetState(pout, q, i, n)
        a *= st.alpha
        sx *= st.sx
        sy *= st.sy
        dx += st.dx
        dy += st.dy
        rot += st.rot
    }
    val pl = animById[ov.animLoop]
    if (pl != null) {
        val st = loopState(pl, tMs.toFloat() / pl.ms, i, n)
        a *= st.alpha
        sx *= st.sx
        sy *= st.sy
        dx += st.dx
        dy += st.dy
        rot += st.rot
    }
    return AnimXf(a, sx, sy, dx, dy, rot)
}

fun cardXf(p: AnimPreset, tab: String, clock: Long, i: Int, n: Int): AnimXf {
    val cyc = (p.ms + 900).toLong()
    val t = (clock % cyc).toFloat()
    return when (tab) {
        "in" -> presetState(p, clamp01(t / p.ms), i, n)
        "out" -> presetState(p, 1f - clamp01((t - 600f) / p.ms), i, n)
        else -> loopState(p, (clock % (p.ms.toLong() * 10L)).toFloat() / p.ms, i, n)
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
                Text(
                    text[i].toString(),
                    color = color.copy(alpha = xf.alpha.coerceIn(0f, 1f)),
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
        Text(
            text,
            color = color.copy(alpha = xf.alpha.coerceIn(0f, 1f)),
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
    val wDp = 96.dp
    val hDp = 52.dp
    val unitW = with(density) { wDp.toPx() }
    val unitH = with(density) { hDp.toPx() }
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
                { i, n -> cardXf(p, tab, clock, i, n) }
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
