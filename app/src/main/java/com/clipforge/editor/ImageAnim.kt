package com.clipforge.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlaySettings
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// Animations for image / PNG / element overlays.

private const val PIF = PI.toFloat()
private const val TAU = PIF * 2f

// Shared between the panel, the preview and EditorScreen
var imgAnimPanelOpen by mutableStateOf(false)
var imgAnimRestart by mutableStateOf(0)
var imgAnimSample by mutableStateOf<Bitmap?>(null)
var imgAnimTotalMs by mutableStateOf(0L)

class AnimState(
    var x: Float = 0f,
    var y: Float = 0f,
    var s: Float = 1f,
    var sx: Float = 1f,
    var sy: Float = 1f,
    var r: Float = 0f,
    var a: Float = 1f,
    var k: Float = 0f,
    var px: Float = 0f,
    var py: Float = 0f
)

class ImgAnim(
    val id: String,
    val name: String,
    val cat: String,
    val move: ((Float) -> AnimState)? = null,
    val reveal: ((Path, Float) -> Unit)? = null,
    val cols: Int = 0,
    val rows: Int = 0,
    val piece: ((Float, Int, Int, Int) -> AnimState)? = null,
    val fx: HawaFx? = null,
    val no: Int = 0
)

private fun cl(v: Float) = if (v < 0f) 0f else if (v > 1f) 1f else v
private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun sn(v: Float) = sin(v)
private fun cs(v: Float) = cos(v)
private fun rnd(i: Int): Float {
    val x = sin(i * 127.1 + 311.7) * 43758.5453
    return (x - floor(x)).toFloat()
}

private fun eOut(t: Float) = 1f - (1f - t).pow(3)
private fun eBack(t: Float) = 1f + 2.7f * (t - 1f).pow(3) + 1.7f * (t - 1f).pow(2)
private fun eElastic(t: Float): Float = when {
    t <= 0f -> 0f
    t >= 1f -> 1f
    else -> 2f.pow(-9f * t) * sn((t * 10f - 0.75f) * TAU / 3f) + 1f
}
private fun eBounce(v: Float): Float {
    val n = 7.5625f
    val d = 2.75f
    var t = v
    return when {
        t < 1f / d -> n * t * t
        t < 2f / d -> { t -= 1.5f / d; n * t * t + 0.75f }
        t < 2.5f / d -> { t -= 2.25f / d; n * t * t + 0.9375f }
        else -> { t -= 2.625f / d; n * t * t + 0.984375f }
    }
}

private fun entranceList(): List<Pair<String, (Float) -> AnimState>> {
    val list = ArrayList<Pair<String, (Float) -> AnimState>>()
    fun add(n: String, f: (Float) -> AnimState) { list.add(Pair(n, f)) }

    val dirs = listOf(
        Triple("Left", -1f, 0f), Triple("Right", 1f, 0f), Triple("Top", 0f, -1f), Triple("Bottom", 0f, 1f),
        Triple("Top Left", -1f, -1f), Triple("Top Right", 1f, -1f),
        Triple("Bottom Left", -1f, 1f), Triple("Bottom Right", 1f, 1f)
    )
    for ((d, x, y) in dirs) {
        fun at(e: Float, m: Float) = AnimState(x = x * m * (1f - e), y = y * m * (1f - e))
        add("Slide $d") { p -> at(eOut(p), 1.5f).also { it.a = cl(p * 3f) } }
        add("Bounce $d") { p -> at(eBounce(p), 1.2f).also { it.a = cl(p * 3f) } }
        add("Elastic $d") { p -> at(eElastic(p), 1.1f).also { it.a = cl(p * 3f) } }
        add("Spin $d") { p ->
            at(eOut(p), 1.5f).also {
                it.r = (if (x != 0f) x else 1f) * TAU * (1f - eOut(p))
                it.a = cl(p * 3f)
            }
        }
        add("Zoom $d") { p ->
            at(eOut(p), 1f).also {
                it.s = 0.1f + 0.9f * eBack(p)
                it.a = cl(p * 3f)
            }
        }
        add("Swoop $d") { p ->
            val e = eOut(p)
            val w = sn(e * PIF) * 0.6f
            AnimState(
                x = x * 1.4f * (1f - e) - y * w,
                y = y * 1.4f * (1f - e) + x * w,
                r = (1f - e) * (if (x != 0f) x else y),
                a = cl(p * 3f)
            )
        }
    }
    for ((d, x, y) in dirs.take(4)) {
        add("Stretch $d") { p ->
            val e = eBack(p)
            val k = 1f - cl(p * 1.3f)
            AnimState(
                x = x * 1.3f * (1f - e),
                y = y * 1.3f * (1f - e),
                sx = if (x != 0f) 1f + k else 1f - k * 0.4f,
                sy = if (y != 0f) 1f + k else 1f - k * 0.4f,
                a = cl(p * 3f)
            )
        }
        add("Swing $d") { p ->
            AnimState(
                px = x * 0.5f,
                py = y * 0.5f,
                r = (if (x != 0f) x else -y) * 1.6f * (1f - eElastic(p)),
                a = cl(p * 3f)
            )
        }
        add("Grow $d") { p ->
            AnimState(
                px = x * 0.5f,
                py = y * 0.5f,
                sx = if (x != 0f) eBack(p) else 1f,
                sy = if (y != 0f) eBack(p) else 1f,
                a = cl(p * 4f)
            )
        }
    }
    add("Skew Left") { p -> AnimState(x = -1.3f * (1f - eOut(p)), k = 0.9f * (1f - eBack(p)), a = cl(p * 3f)) }
    add("Skew Right") { p -> AnimState(x = 1.3f * (1f - eOut(p)), k = -0.9f * (1f - eBack(p)), a = cl(p * 3f)) }
    add("Soft Fade") { p -> AnimState(a = p) }
    add("Zoom In") { p -> AnimState(s = eOut(p), a = p) }
    add("Big to Small") { p -> AnimState(s = lerp(2.4f, 1f, eOut(p)), a = p) }
    add("Pop") { p -> AnimState(s = eBack(p), a = cl(p * 4f)) }
    add("Elastic Pop") { p -> AnimState(s = eElastic(p), a = cl(p * 4f)) }
    add("Bounce Pop") { p -> AnimState(s = eBounce(p), a = cl(p * 4f)) }
    add("Spin Zoom") { p -> AnimState(s = eOut(p), r = -TAU * (1f - eOut(p)), a = p) }
    add("Reverse Spin Zoom") { p -> AnimState(s = eOut(p), r = TAU * (1f - eOut(p)), a = p) }
    add("Chakri Entry") { p -> AnimState(s = eOut(p), r = 3f * TAU * (1f - eOut(p)), a = p) }
    add("Flip Card") { p -> AnimState(sx = cs((1f - eOut(p)) * PIF * 1.5f), a = cl(p * 3f)) }
    add("Flip Up") { p -> AnimState(sy = cs((1f - eOut(p)) * PIF * 1.5f), a = cl(p * 3f)) }
    add("Coin Flip") { p -> AnimState(sx = cs((1f - eOut(p)) * PIF * 5f), y = -0.5f * sn(p * PIF), a = cl(p * 3f)) }
    add("Drop Squash") { p ->
        val f = cl(p / 0.6f)
        val q = cl((p - 0.6f) / 0.4f)
        val w = sn(q * PIF * 3f) * 0.25f * (1f - q)
        AnimState(y = -1.6f * (1f - f * f), sx = 1f + w, sy = 1f - w, py = 0.5f, a = cl(p * 5f))
    }
    add("Rise Float") { p -> AnimState(y = 0.7f * (1f - eOut(p)), a = p) }
    add("Stamp") { p ->
        val f = cl(p / 0.45f)
        AnimState(
            s = lerp(3f, 1f, f * f),
            r = if (p > 0.45f) sn(p * 50f) * 0.05f * (1f - p) else -0.3f * (1f - f),
            a = f
        )
    }
    add("Blink In") { p -> AnimState(a = if (p >= 1f || floor(p * 9f).toInt() % 2 != 0) p else 0f) }
    add("Diya Flicker") { p ->
        AnimState(a = if (p >= 1f) 1f else cl(p + (rnd(floor(p * 24f).toInt()) - 0.5f) * 0.9f))
    }
    add("Spiral In") { p ->
        val r = 1.4f * (1f - eOut(p))
        val a = p * TAU * 1.5f
        AnimState(x = r * cs(a), y = r * sn(a), s = 0.2f + 0.8f * p, a = p)
    }
    add("Spiral Twirl") { p ->
        val r = 0.8f * (1f - p)
        val a = -p * TAU * 3f
        AnimState(x = r * cs(a), y = r * sn(a), r = a * (1f - p), a = p)
    }
    add("Jelly In") { p ->
        val w = sn(p * PIF * 5f) * 0.35f * (1f - p)
        AnimState(s = eOut(cl(p * 2f)), sx = 1f + w, sy = 1f - w)
    }
    add("Twist In") { p -> AnimState(r = PIF * (1f - eBack(p)), sx = eOut(p), a = p) }
    return list
}

// loops: w goes 0..TAU, k = strength
private fun loopList(): List<Pair<String, (Float, Float) -> AnimState>> = listOf(
    "Float" to { w: Float, k: Float -> AnimState(y = sn(w) * 0.1f * k) },
    "Side Sway" to { w: Float, k: Float -> AnimState(x = sn(w) * 0.14f * k) },
    "Jhula" to { w: Float, k: Float -> AnimState(py = -0.5f, r = sn(w) * 0.28f * k) },
    "Toran Swing" to { w: Float, k: Float -> AnimState(py = -0.5f, k = sn(w) * 0.25f * k) },
    "Pulse" to { w: Float, k: Float -> AnimState(s = 1f + sn(w * 2f) * 0.09f * k) },
    "Dil Dhadkan" to { w: Float, k: Float ->
        val u = w / TAU
        val b = if (u < 0.5f) max(0f, sn(u * TAU * 4f)) else 0f
        AnimState(s = 1f + b * 0.18f * k)
    },
    "Wobble" to { w: Float, k: Float -> AnimState(r = sn(w * 3f) * 0.14f * k) },
    "Slow Spin" to { w: Float, k: Float ->
        AnimState(r = w * (if (k > 1f) 2f else if (k < 0.7f) -1f else 1f), s = 0.9f)
    },
    "Jelly" to { w: Float, k: Float ->
        AnimState(sx = 1f + sn(w * 3f) * 0.13f * k, sy = 1f - sn(w * 3f) * 0.13f * k)
    },
    "Jump" to { w: Float, k: Float -> AnimState(y = -abs(sn(w)) * 0.25f * k + 0.05f) },
    "Shake" to { w: Float, k: Float -> AnimState(x = sn(w * 12f) * 0.05f * k) },
    "Orbit" to { w: Float, k: Float -> AnimState(x = cs(w) * 0.12f * k, y = sn(w) * 0.12f * k) },
    "Infinity Path" to { w: Float, k: Float -> AnimState(x = sn(w) * 0.18f * k, y = sn(w * 2f) * 0.09f * k) },
    "Glow Blink" to { w: Float, k: Float -> AnimState(a = 1f - (sn(w * 2f) + 1f) * 0.3f * k) },
    "Breathe Tilt" to { w: Float, k: Float -> AnimState(s = 1f + sn(w) * 0.08f * k, r = cs(w) * 0.08f * k) },
    "3D Turn" to { w: Float, k: Float -> AnimState(sx = cs(w * (if (k > 1f) 2f else 1f))) },
    "Nod" to { w: Float, k: Float -> AnimState(py = 0.5f, sy = 1f + sn(w * 2f) * 0.1f * k) },
    "Dance" to { w: Float, k: Float ->
        AnimState(r = sn(w * 2f) * 0.18f * k, y = -abs(sn(w * 2f)) * 0.12f * k)
    },
    "Ghumar" to { w: Float, k: Float -> AnimState(r = sn(w) * 0.5f * k, s = 1f + cs(w * 2f) * 0.07f * k) },
    "Rubber" to { w: Float, k: Float -> AnimState(sx = 1f + max(0f, sn(w * 4f)) * 0.2f * k, py = 0.5f) }
)

private fun Path.box(x: Float, y: Float, w: Float, h: Float) {
    if (w > 0f && h > 0f) addRect(x, y, x + w, y + h, Path.Direction.CW)
}

private fun Path.shape(points: List<Pair<Float, Float>>, s: Float) {
    points.forEachIndexed { j, pt ->
        if (j == 0) moveTo(pt.first * s, pt.second * s) else lineTo(pt.first * s, pt.second * s)
    }
    close()
}

private fun Path.star(s: Float, n: Int, inner: Float) {
    val pts = (0 until n * 2).map { j ->
        val a = -PIF / 2f + j * PIF / n
        val r = if (j % 2 == 1) inner else 1f
        Pair(cs(a) * r, sn(a) * r)
    }
    shape(pts, s)
}

private fun Path.fan(from: Float, to: Float) {
    moveTo(0f, 0f)
    for (j in 0..40) {
        val a = from + (to - from) * j / 40f
        lineTo(cs(a) * 0.8f, sn(a) * 0.8f)
    }
    close()
}

private fun revealList(): List<ImgAnim> {
    val list = ArrayList<ImgAnim>()
    fun add(n: String, f: (Path, Float) -> Unit) {
        list.add(ImgAnim("img:$n", n, "Reveal", reveal = f))
    }
    add("Wipe Left") { c, p -> c.box(-0.5f, -0.5f, p, 1f) }
    add("Wipe Right") { c, p -> c.box(0.5f - p, -0.5f, p, 1f) }
    add("Wipe Down") { c, p -> c.box(-0.5f, -0.5f, 1f, p) }
    add("Wipe Up") { c, p -> c.box(-0.5f, 0.5f - p, 1f, p) }
    for ((n, x, y) in listOf(
        Triple("Top Left", 1f, 1f), Triple("Top Right", -1f, 1f),
        Triple("Bottom Left", 1f, -1f), Triple("Bottom Right", -1f, -1f)
    )) {
        add("Corner Wipe $n") { c, p ->
            val v = p * 2f
            c.moveTo(-0.5f * x, -0.5f * y)
            c.lineTo((-0.5f + v) * x, -0.5f * y)
            c.lineTo(-0.5f * x, (-0.5f + v) * y)
            c.close()
        }
    }
    add("Circle Open") { c, p -> c.addCircle(0f, 0f, p * 0.75f, Path.Direction.CW) }
    add("Circle Close In") { c, p ->
        c.box(-0.5f, -0.5f, 1f, 1f)
        c.addCircle(0f, 0f, 0.75f * (1f - p), Path.Direction.CCW)
    }
    add("Diamond Open") { c, p ->
        c.shape(listOf(Pair(0f, -1f), Pair(1f, 0f), Pair(0f, 1f), Pair(-1f, 0f)), p * 1.05f)
    }
    add("Square Open") { c, p -> c.box(-p / 2f, -p / 2f, p, p) }
    add("Heart Reveal") { c, p ->
        val s = p * 2.6f
        c.moveTo(0f, 0.4f * s)
        c.cubicTo(-0.75f * s, -0.1f * s, -0.4f * s, -0.7f * s, 0f, -0.25f * s)
        c.cubicTo(0.4f * s, -0.7f * s, 0.75f * s, -0.1f * s, 0f, 0.4f * s)
        c.close()
    }
    add("Star Reveal") { c, p -> c.star(p * 1.6f, 5, 0.45f) }
    add("Flower Reveal") { c, p -> c.star(p * 0.95f, 12, 0.75f) }
    add("Sunburst Reveal") { c, p -> c.star(p * 2.2f, 16, 0.35f) }
    add("Mandap Arch Rise") { c, p ->
        val y = 0.5f - p * 1.5f
        c.moveTo(-0.5f, 0.5f)
        c.lineTo(-0.5f, y + 0.4f)
        c.quadTo(-0.3f, y + 0.35f, 0f, y)
        c.quadTo(0.3f, y + 0.35f, 0.5f, y + 0.4f)
        c.lineTo(0.5f, 0.5f)
        c.close()
    }
    add("Curtain Open") { c, p -> c.box(-p / 2f, -0.5f, p, 1f) }
    add("Curtain Close In") { c, p ->
        c.box(-0.5f, -0.5f, p / 2f, 1f)
        c.box(0.5f - p / 2f, -0.5f, p / 2f, 1f)
    }
    add("Gate Open Vertical") { c, p -> c.box(-0.5f, -p / 2f, 1f, p) }
    add("Gate Close In") { c, p ->
        c.box(-0.5f, -0.5f, 1f, p / 2f)
        c.box(-0.5f, 0.5f - p / 2f, 1f, p / 2f)
    }
    for (n in listOf(4, 8)) {
        add("Blinds Horizontal $n") { c, p ->
            for (j in 0 until n) c.box(-0.5f, -0.5f + j.toFloat() / n, 1f, p / n)
        }
        add("Blinds Vertical $n") { c, p ->
            for (j in 0 until n) c.box(-0.5f + j.toFloat() / n, -0.5f, p / n, 1f)
        }
    }
    add("Checker Reveal") { c, p ->
        for (x in 0 until 6) for (y in 0 until 6) {
            val q = cl(p * 2f - ((x + y) % 2))
            c.box(-0.5f + x / 6f, -0.5f + y / 6f, q / 6f, 1f / 6f)
        }
    }
    add("Clock Sweep") { c, p -> c.fan(-PIF / 2f, -PIF / 2f + p * TAU) }
    add("Reverse Clock Sweep") { c, p -> c.fan(-PIF / 2f - p * TAU, -PIF / 2f) }
    add("Double Clock") { c, p ->
        c.fan(-PIF / 2f, -PIF / 2f + p * PIF)
        c.fan(PIF / 2f, PIF / 2f + p * PIF)
    }
    add("Hand Fan Open") { c, p -> c.fan(-PIF / 2f - p * PIF, -PIF / 2f + p * PIF) }
    add("Petal Fan") { c, p -> for (j in 0 until 8) c.fan(j * PIF / 4f, j * PIF / 4f + p * PIF / 4f) }
    for ((n, zig) in listOf(Pair("Wave", false), Pair("Zigzag", true))) {
        for (down in listOf(true, false)) {
            add(n + " Wipe " + (if (down) "Down" else "Right")) { c, p ->
                val e = -0.62f + p * 1.24f
                val pts = ArrayList<Pair<Float, Float>>()
                pts.add(Pair(-0.5f, -0.5f))
                for (j in 0..16) {
                    val u = -0.5f + j / 16f
                    val off = if (zig) (if (j % 2 == 1) 0.08f else -0.04f) else sn(j * 0.8f + p * 8f) * 0.07f
                    pts.add(Pair(u, e + off))
                }
                pts.add(Pair(0.5f, -0.5f))
                c.shape(if (down) pts else pts.map { Pair(it.second, it.first) }, 1f)
            }
        }
    }

    // the image cut into pieces
    fun pieces(n: String, nx: Int, ny: Int, f: (Float, Int, Int, Int) -> AnimState) {
        list.add(ImgAnim("img:$n", n, "Reveal", cols = nx, rows = ny, piece = f))
    }
    fun seg(p: Float, d: Float) = eOut(cl((p - d * 0.5f) / 0.5f))
    pieces("Patti Jodo Horizontal", 1, 10) { p, _, y, _ ->
        val e = seg(p, y / 10f)
        AnimState(x = (if (y % 2 == 1) 1f else -1f) * (1f - e), a = e)
    }
    pieces("Patti Jodo Vertical", 10, 1) { p, x, _, _ ->
        val e = seg(p, x / 10f)
        AnimState(y = (if (x % 2 == 1) 1f else -1f) * (1f - e), a = e)
    }
    pieces("Tukde Center Burst", 6, 6) { p, x, y, _ ->
        val e = eOut(p)
        AnimState(x = (x - 2.5f) * 0.35f * (1f - e), y = (y - 2.5f) * 0.35f * (1f - e), a = p * 1.5f)
    }
    pieces("Tukde Barsaat", 6, 6) { p, _, _, j ->
        val e = seg(p, rnd(j))
        AnimState(y = -(1f - e), r = (1f - e) * 3f, a = e)
    }
    pieces("Mosaic Fade", 8, 8) { p, _, _, j -> AnimState(a = seg(p, rnd(j))) }
    pieces("Diagonal Tiles", 6, 6) { p, x, y, _ ->
        val e = seg(p, (x + y) / 10f)
        AnimState(s = e, a = e)
    }
    pieces("Spiral Tiles", 6, 6) { p, x, y, _ ->
        val e = seg(p, hypot(x - 2.5f, y - 2.5f) / 3.6f)
        AnimState(r = (1f - e) * PIF, s = e, a = e)
    }
    pieces("Flip Tiles", 5, 5) { p, x, _, _ ->
        val e = seg(p, x / 5f)
        AnimState(r = (1f - e) * TAU, s = e, a = e)
    }
    return list
}

val imageAnims: List<ImgAnim> by lazy {
    val list = ArrayList<ImgAnim>()
    val ins = entranceList()
    for ((n, f) in ins) list.add(ImgAnim("img:$n In", "$n In", "Entry", move = f))
    for ((n, f) in ins) list.add(ImgAnim("img:$n Out", "$n Out", "Exit", move = f))
    for ((n, f) in loopList()) {
        for ((g, k) in listOf(Pair("Soft", 0.5f), Pair("Medium", 1f), Pair("Zordar", 1.7f))) {
            list.add(ImgAnim("img:$n $g", "$n $g", "Loop", move = { t -> f(t * TAU, k) }))
        }
    }
    list.addAll(revealList())
    for (d in hawaDefs) list.add(ImgAnim("img:h:${d.name}", d.name, d.cat, fx = d.fx, no = d.no))
    list
}

private val imageAnimById: Map<String, ImgAnim> by lazy { imageAnims.associateBy { it.id } }

fun hasImageAnim(ov: Overlay): Boolean =
    ov.animIn.startsWith("img:") || ov.animOut.startsWith("img:") || ov.animLoop.startsWith("img:")

// animSpeed: 0..10 = old levels, 100..200 = position of the speed line (0.02x .. 2x)
private fun rateOf(speed: Int): Float =
    if (speed >= 100) 0.02f * 100f.pow((speed - 100) / 100f) else 1f + speed * 0.25f
private fun linePosOf(speed: Int): Float =
    (kotlin.math.ln(rateOf(speed) / 0.02f) / kotlin.math.ln(100f) * 100f).coerceIn(0f, 100f)
private fun inMsOf(anim: ImgAnim?, speed: Int) = (if (anim?.fx != null) 2100f else 1200f) / rateOf(speed)
private fun loopMsOf(anim: ImgAnim?, speed: Int) = (if (anim?.fx != null) 3000f else 2600f) / rateOf(speed)

// Draws the image (w x h, centred on 0,0). p = entry progress, q = exit progress (1 = fully visible).
private fun drawState(
    c: Canvas,
    img: Bitmap,
    w: Float,
    h: Float,
    enter: ImgAnim?,
    p: Float,
    exit: ImgAnim?,
    q: Float,
    loop: ImgAnim?,
    phase: Float,
    alpha: Float,
    paint: Paint,
    cells: Int = 16
) {
    val states = ArrayList<AnimState>()
    val enterMove = enter?.move
    if (enterMove != null && p < 1f) states.add(enterMove(p))
    val exitMove = exit?.move
    if (exitMove != null && q < 1f) states.add(exitMove(q))
    val loopMove = loop?.move
    if (loopMove != null) states.add(loopMove(phase % 1f))

    val t = AnimState()
    for (v in states) {
        t.x += v.x
        t.y += v.y
        t.s *= v.s
        t.sx *= v.sx
        t.sy *= v.sy
        t.r += v.r
        t.k += v.k
        t.a *= v.a
        if (t.px == 0f && t.py == 0f) {
            t.px = v.px
            t.py = v.py
        }
    }
    // new hawa entry / exit: bend the picture and fade it in / out
    val bends = ArrayList<Pair<Warp, Float>>()
    var fade = 1f
    val enterWarp = enter?.fx?.warp
    if (enterWarp != null && p < 1f) {
        val k = hawaSoft(p)
        bends.add(Pair(enterWarp, 1f - k))
        fade *= cl(k * 2.5f)
    }
    val exitWarp = exit?.fx?.warp
    if (exitWarp != null && q < 1f) {
        val e = hawaSoft(1f - q)
        bends.add(Pair(exitWarp, e))
        fade *= cl((1f - e) * 2.5f)
    }

    val total = cl(t.a) * alpha * fade
    if (total <= 0.003f) return

    val size = max(w, h)
    c.save()
    c.translate(t.x * size, t.y * size)
    val px = t.px * w
    val py = t.py * h
    c.translate(px, py)
    c.rotate(t.r * 180f / PIF)
    if (t.k != 0f) c.skew(t.k, 0f)
    c.scale(t.s * t.sx, t.s * t.sy)
    c.translate(-px, -py)

    paint.alpha = (total * 255f).toInt()
    val dst = RectF(-w / 2f, -h / 2f, w / 2f, h / 2f)
    val piece = enter?.piece
    val reveal = enter?.reveal
    if (piece != null && p < 1f) {
        val nx = enter!!.cols
        val ny = enter!!.rows
        val pw = w / nx
        val ph = h / ny
        for (y in 0 until ny) {
            for (x in 0 until nx) {
                val o = piece(p, x, y, x + y * nx)
                if (o.a <= 0f) continue
                paint.alpha = (total * cl(o.a) * 255f).toInt()
                c.save()
                c.translate(-w / 2f + (x + 0.5f) * pw + o.x * w, -h / 2f + (y + 0.5f) * ph + o.y * h)
                c.rotate(o.r * 180f / PIF)
                c.scale(o.s, o.s)
                val src = Rect(
                    x * img.width / nx, y * img.height / ny,
                    (x + 1) * img.width / nx, (y + 1) * img.height / ny
                )
                c.drawBitmap(img, src, RectF(-pw / 2f, -ph / 2f, pw / 2f + 0.6f, ph / 2f + 0.6f), paint)
                c.restore()
            }
        }
    } else if (reveal != null && p < 1f) {
        val path = Path()
        reveal(path, eOut(p))
        c.save()
        c.scale(w, h)
        c.clipPath(path)
        c.scale(1f / w, 1f / h)
        c.drawBitmap(img, null, dst, paint)
        c.restore()
    } else if (loop?.fx != null || bends.isNotEmpty()) {
        drawHawa(c, img, w, h, loop?.fx, phase * TAU, bends, total, cells, paint)
    } else {
        c.drawBitmap(img, null, dst, paint)
    }
    c.restore()
}

// The overlay at time tMs of its life
fun drawImageAnim(
    c: Canvas,
    img: Bitmap,
    w: Float,
    h: Float,
    ov: Overlay,
    tMs: Long,
    lifeMs: Long,
    alpha: Float,
    paint: Paint
) {
    val enter = imageAnimById[ov.animIn]
    val exit = imageAnimById[ov.animOut]
    val loop = imageAnimById[ov.animLoop]
    val inEdge = max(1f, min(inMsOf(enter, ov.animSpeed), lifeMs / 2f))
    val outEdge = max(1f, min(inMsOf(exit, ov.animSpeed), lifeMs / 2f))
    drawState(
        c, img, w, h,
        enter, cl(tMs / inEdge),
        exit, cl((lifeMs - tMs) / outEdge),
        loop, tMs / loopMsOf(loop, ov.animSpeed),
        alpha, paint
    )
}

// Used by PreviewArea in place of the still image
@Composable
fun AnimatedImage(file: File, ov: Overlay, modifier: Modifier, playing: Boolean, playMs: Long, selected: Boolean) {
    val bmp = produceState<Bitmap?>(initialValue = null, file) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            BitmapFactory.decodeFile(file.absolutePath, o)
            var sample = 1
            while (max(o.outWidth, o.outHeight) / sample > 1200) sample *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = sample
            BitmapFactory.decodeFile(file.absolutePath, o2)
        }
    }.value ?: return

    val previewing = selected && imgAnimPanelOpen && !playing
    if (selected && imgAnimPanelOpen) SideEffect { imgAnimSample = bmp }

    var clock by remember { mutableStateOf(0L) }
    LaunchedEffect(previewing, imgAnimRestart, ov.animIn, ov.animOut, ov.animLoop, ov.animSpeed) {
        clock = 0L
        if (previewing) {
            val start = withFrameMillis { it }
            while (true) {
                withFrameMillis { clock = it - start }
            }
        }
    }

    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    androidx.compose.foundation.Canvas(modifier.aspectRatio(bmp.width.toFloat() / bmp.height.toFloat())) {
        drawIntoCanvas { canvas ->
            val c = canvas.nativeCanvas
            val w = size.width
            val h = size.height
            c.save()
            c.translate(w / 2f, h / 2f)
            val life: Long
            val t: Long
            if (playing) {
                life = animLifeMs(ov, if (imgAnimTotalMs > 0L) imgAnimTotalMs else 60000L)
                t = (playMs - ov.startMs).coerceIn(0L, life)
                drawImageAnim(c, bmp, w, h, ov, t, life, ov.opacity, paint)
            } else if (previewing && hasImageAnim(ov)) {
                if (ov.animIn.isEmpty() && ov.animOut.isEmpty()) {
                    // loop only: run without restarting, so slow motion stays smooth
                    life = 100_000_000L
                    t = clock
                } else {
                    val edge = max(
                        inMsOf(imageAnimById[ov.animIn], ov.animSpeed),
                        inMsOf(imageAnimById[ov.animOut], ov.animSpeed)
                    )
                    life = (edge * 2f + 1400f).toLong()
                    t = min(clock % (life + 500L), life)
                }
                drawImageAnim(c, bmp, w, h, ov, t, life, ov.opacity, paint)
            } else {
                drawState(c, bmp, w, h, null, 1f, null, 1f, null, 0f, ov.opacity, paint)
            }
            c.restore()
        }
    }
}

// Used by export
@androidx.annotation.OptIn(UnstableApi::class)
class ImageAnimOverlay(
    private val img: Bitmap,
    private val ov: Overlay,
    private val outW: Int,
    private val outH: Int,
    private val lifeMs: Long
) : BitmapOverlay() {
    private val startUs = ov.startMs * 1000L
    private val endUs = if (ov.durMs > 0L) (ov.startMs + ov.durMs) * 1000L else Long.MAX_VALUE
    private val w = ov.size * outW
    private val h = w * img.height / img.width
    private val sx = max(0.001f, ov.sx)
    private val sy = max(0.001f, ov.sy)
    private val cx = ov.x * outW + w * sx / 2f
    private val cy = ov.y * outH + h * sy / 2f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shown = OverlaySettings.Builder().build()
    private val frames = arrayOfNulls<Bitmap>(2)
    private var index = 0

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        index = 1 - index
        val frame = frames[index]
            ?: Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).also { frames[index] = it }
        frame.eraseColor(0)
        if (presentationTimeUs >= startUs && presentationTimeUs < endUs) {
            val c = Canvas(frame)
            c.translate(cx, cy)
            c.rotate(ov.rot)
            c.scale(if (ov.flip) -sx else sx, sy)
            drawImageAnim(c, img, w, h, ov, (presentationTimeUs - startUs) / 1000L, lifeMs, ov.opacity, paint)
        }
        return frame
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings = shown
}

private val animTabs = listOf("All", "Hawa", "Entry", "Exit", "3D", "Echo", "Rang", "Loop", "Reveal")

private val sampleImage: Bitmap by lazy {
    val b = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    val path = Path()
    path.star(54f, 10, 0.72f)
    path.offset(60f, 60f)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = 0xFFFF9F1C.toInt()
    c.drawPath(path, p)
    p.color = 0xFFD62839.toInt()
    c.drawCircle(60f, 60f, 22f, p)
    b
}

@Composable
private fun AnimCell(anim: ImgAnim, img: Bitmap, clock: () -> Long, selected: Boolean, onClick: () -> Unit) {
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    Column(Modifier.clickable { onClick() }, horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.foundation.Canvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF262626))
                .border(2.dp, if (selected) Theme.accent else Color.Transparent, RoundedCornerShape(8.dp))
        ) {
            // every hawa card has its own picture
            val pic = if (anim.fx != null) hawaPicture(anim.no) else img
            val fx = anim.fx != null
            val now = clock()
            val t = if (fx) (now % 3000L) / 3000f else (now % 2600L) / 2600f
            val isIn = anim.cat == "Entry" || anim.cat == "Reveal"
            val isOut = anim.cat == "Exit"
            val box = size.width * 0.62f
            val big = max(pic.width, pic.height).toFloat()
            val w = box * pic.width / big
            val h = box * pic.height / big
            drawIntoCanvas { canvas ->
                val c = canvas.nativeCanvas
                c.save()
                c.translate(size.width / 2f, size.height / 2f)
                drawState(
                    c, pic, w, h,
                    if (isIn) anim else null, if (fx) cl((t - 0.03f) / 0.7f) else cl((t - 0.04f) / 0.56f),
                    if (isOut) anim else null, if (fx) 1f - cl((t - 0.2f) / 0.7f) else 1f - cl((t - 0.4f) / 0.5f),
                    if (!isIn && !isOut) anim else null, if (fx) (now % 600_000L) / 3000f else t,
                    1f, paint, 8
                )
                c.restore()
            }
        }
        Text(
            anim.name,
            color = if (selected) Color.White else Color(0xFF9A9A9E),
            fontSize = 8.sp,
            lineHeight = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.height(24.dp)
        )
    }
}

@Composable
fun ImageAnimPanel(
    settings: Settings,
    selOv: String?,
    onUpdateOverlay: (String, (Overlay) -> Overlay) -> Unit,
    onClose: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("All") }
    var clock by remember { mutableStateOf(0L) }
    val context = LocalContext.current
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val chosen = settings.overlays.firstOrNull { it.id == selOv && it.image.isNotEmpty() && it.video.isEmpty() }

    DisposableEffect(Unit) {
        imgAnimPanelOpen = true
        onDispose {
            imgAnimPanelOpen = false
            imgAnimSample = null
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameMillis { clock = it }
        }
    }

    val q = query.trim().lowercase()
    val shown = remember(q, tab) {
        imageAnims.filter { a ->
            (tab == "All" || a.cat == tab) &&
                q.split(" ").all { (a.name + " " + a.cat + (if (a.no > 0) " #" + a.no else "")).lowercase().contains(it) }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                cursorBrush = SolidColor(Color(0xFF2ECC71)),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF262626))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text("Search: zoom, curtain, jhula…", color = Color(0xFF8E8E93), fontSize = 14.sp)
                    }
                    inner()
                }
            )
            Text(
                "✓", color = Color.White, fontSize = 20.sp,
                modifier = Modifier.clickable { onClose() }.padding(start = 10.dp, end = 4.dp)
            )
        }

        if (chosen != null) {
            var pos by remember(chosen.id, chosen.animSpeed) { mutableStateOf(linePosOf(chosen.animSpeed)) }
            val rate = 0.02f * 100f.pow(pos / 100f)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Dheema", color = Color(0xFF8E8E93), fontSize = 11.sp)
                Slider(
                    value = pos,
                    onValueChange = { pos = it },
                    onValueChangeFinished = {
                        onUpdateOverlay(chosen.id) { it.copy(animSpeed = 100 + pos.roundToInt()) }
                        imgAnimRestart++
                    },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(thumbColor = Theme.accent, activeTrackColor = Theme.accent),
                    modifier = Modifier.weight(1f).height(32.dp).padding(horizontal = 8.dp)
                )
                Text("Tez", color = Color(0xFF8E8E93), fontSize = 11.sp)
                Text(
                    String.format(java.util.Locale.US, "%.2fx", rate),
                    color = Color.White,
                    fontSize = 12.sp,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(46.dp)
                )
            }
        }

        LazyRow(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Chip("✕ Hatao", false) {
                    if (chosen != null) {
                        onUpdateOverlay(chosen.id) { it.copy(animIn = "", animOut = "", animLoop = "") }
                    }
                }
            }
            items(animTabs) { name -> Chip(name, tab == name) { tab = name } }
        }

        if (chosen == null) {
            Text(
                "Pehle preview mein kisi PNG ya element par tap karo",
                color = Color(0xFFE8B84B),
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        val img = imgAnimSample ?: sampleImage
        LazyVerticalGrid(
            columns = GridCells.Fixed(6),
            modifier = Modifier.fillMaxWidth().height((screenHeight * 0.19f).toInt().dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            items(shown, key = { it.id }) { a ->
                val on = chosen != null &&
                    (chosen.animIn == a.id || chosen.animOut == a.id || chosen.animLoop == a.id)
                AnimCell(a, img, { clock }, on) {
                    if (chosen == null) {
                        Toast.makeText(context, "Pehle preview mein element par tap karo", Toast.LENGTH_SHORT).show()
                    } else {
                        onUpdateOverlay(chosen.id) {
                            when (a.cat) {
                                "Exit" -> it.copy(animOut = a.id)
                                "Loop", "Hawa", "3D", "Echo", "Rang" -> it.copy(animLoop = a.id)
                                else -> it.copy(animIn = a.id)
                            }
                        }
                        imgAnimRestart++
                    }
                }
            }
        }
    }
}
