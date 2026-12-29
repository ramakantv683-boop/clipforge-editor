package com.clipforge.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.TextureOverlay
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

@androidx.annotation.OptIn(UnstableApi::class)
class XfTextOverlay(
    private val ov: Overlay,
    private val text: String,
    private val pxRender: Int,
    private val kx: Float,
    private val letterIdx: Int,
    private val letterCount: Int,
    private val centerX: Float,
    private val centerY: Float,
    private val outW: Int,
    private val outH: Int,
    private val startUs: Long,
    private val lifeMs: Long
) : TextOverlay() {
    private val cache = HashMap<Int, SpannableString>()

    private fun xfAt(presentationTimeUs: Long, quantize: Boolean): AnimXf? {
        var tMs = (presentationTimeUs - startUs) / 1000L
        if (tMs < 0L || tMs > lifeMs) return null
        if (quantize) tMs = (tMs / 100L) * 100L
        return evalAnim(ov, tMs, lifeMs, letterIdx, letterCount)
    }

    override fun getText(presentationTimeUs: Long): SpannableString {
        val xf = xfAt(presentationTimeUs, true)
        val c = if (xf != null && xf.color != 0) {
            xf.color and 0xFFF0F0F0.toInt()
        } else {
            ov.color
        }
        return cache.getOrPut(c) {
            val sp = SpannableString(text)
            sp.setSpan(AbsoluteSizeSpan(pxRender, false), 0, sp.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sp.setSpan(ForegroundColorSpan(c), 0, sp.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sp
        }
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        val xf = xfAt(presentationTimeUs, false)
            ?: return OverlaySettings.Builder().setAlphaScale(0f).build()
        val px2 = centerX + xf.dx * outW
        val py2 = centerY + xf.dy * outH
        val ax = (px2 / outW * 2f - 1f).coerceIn(-1f, 1f)
        val ay = (1f - py2 / outH * 2f).coerceIn(-1f, 1f)
        val sxF = Math.max(0.001f, xf.sx) * Math.max(0.001f, ov.sx) * kx
        val syF = Math.max(0.001f, xf.sy) * Math.max(0.001f, ov.sy) * kx
        return OverlaySettings.Builder()
            .setBackgroundFrameAnchor(ax, ay)
            .setOverlayFrameAnchor(0f, 0f)
            .setScale(sxF, syF)
            .setRotationDegrees(-(xf.rot + ov.rot))
            .setAlphaScale(Math.max(0f, Math.min(1f, xf.alpha)))
            .build()
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
fun buildXfTextOverlays(ov: Overlay, width: Int, height: Int, totalMs: Long): List<TextureOverlay> {
    val list = ArrayList<TextureOverlay>()
    val life = animLifeMs(ov, if (totalMs > 0L) totalMs else 60000L)
    val px = Math.max(8, (ov.size * height).toInt())
    val pxR = Math.min(px, 400)
    val kx = px.toFloat() / pxR.toFloat()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.textSize = px.toFloat()
    val fm = paint.fontMetrics
    val textH = fm.descent - fm.ascent
    val totalW = paint.measureText(ov.text)
    val sx = Math.max(0.001f, ov.sx)
    val sy = Math.max(0.001f, ov.sy)
    val x0 = ov.x * width
    val y0 = ov.y * height
    val startUs = ov.startMs * 1000L
    val cxF = totalW * sx / 2f
    val cyF = textH * sy / 2f
    val rad = Math.toRadians(ov.rot.toDouble())
    val cr = cos(rad).toFloat()
    val sr = sin(rad).toFloat()
    if (!isLetterMode(ov)) {
        list.add(
            XfTextOverlay(
                ov, ov.text, pxR, kx, -1, 1,
                x0 + cxF, y0 + cyF, width, height, startUs, life
            )
        )
    } else {
        val n = ov.text.length
        for (i in 0 until n) {
            val ch = ov.text.substring(i, i + 1)
            if (ch.isBlank()) continue
            val before = paint.measureText(ov.text.substring(0, i))
            val w = paint.measureText(ch)
            val lx = before + w / 2f
            val ly = textH / 2f
            val vx = lx * sx - cxF
            val vy = ly * sy - cyF
            val rx = vx * cr - vy * sr
            val ry = vx * sr + vy * cr
            list.add(
                XfTextOverlay(
                    ov, ch, pxR, kx, i, n,
                    x0 + cxF + rx, y0 + cyF + ry, width, height, startUs, life
                )
            )
        }
    }
    return list
}

// naye style wale text ka animation
@androidx.annotation.OptIn(UnstableApi::class)
class XfArtOverlay(
    private val ov: Overlay,
    private val art: Bitmap,
    private val k: Float,
    private val letterIdx: Int,
    private val letterCount: Int,
    private val centerX: Float,
    private val centerY: Float,
    private val outW: Int,
    private val outH: Int,
    private val startUs: Long,
    private val lifeMs: Long
) : BitmapOverlay() {
    override fun getBitmap(presentationTimeUs: Long): Bitmap = art

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        val tMs = (presentationTimeUs - startUs) / 1000L
        if (tMs < 0L || tMs > lifeMs) return OverlaySettings.Builder().setAlphaScale(0f).build()
        val xf = evalAnim(ov, tMs, lifeMs, letterIdx, letterCount)
        val px = centerX + xf.dx * outW
        val py = centerY + xf.dy * outH
        val ax = (px / outW * 2f - 1f).coerceIn(-1f, 1f)
        val ay = (1f - py / outH * 2f).coerceIn(-1f, 1f)
        val sxF = Math.max(0.001f, xf.sx) * Math.max(0.001f, ov.sx) * k
        val syF = Math.max(0.001f, xf.sy) * Math.max(0.001f, ov.sy) * k
        return OverlaySettings.Builder()
            .setBackgroundFrameAnchor(ax, ay)
            .setOverlayFrameAnchor(0f, 0f)
            .setScale(sxF, syF)
            .setRotationDegrees(-(xf.rot + ov.rot))
            .setAlphaScale((xf.alpha * ov.opacity).coerceIn(0f, 1f))
            .build()
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
fun buildArtOverlays(ov: Overlay, width: Int, height: Int, totalMs: Long): List<TextureOverlay> {
    val life = animLifeMs(ov, if (totalMs > 0L) totalMs else 60000L)
    val px = Math.max(8, (ov.size * height).toInt())
    val art = buildTextArt(ov, px.toFloat(), isLetterMode(ov))
    val sx = Math.max(0.001f, ov.sx)
    val sy = Math.max(0.001f, ov.sy)
    val cxF = art.width * sx / 2f
    val cyF = art.height * sy / 2f
    val rad = Math.toRadians(ov.rot.toDouble())
    val cr = cos(rad).toFloat()
    val sr = sin(rad).toFloat()
    return art.pieces.map { p ->
        val vx = p.cx * sx - cxF
        val vy = p.cy * sy - cyF
        XfArtOverlay(
            ov, p.bitmap, art.k, p.index, p.count,
            ov.x * width + cxF + vx * cr - vy * sr,
            ov.y * height + cyF + vx * sr + vy * cr,
            width, height, ov.startMs * 1000L, life
        )
    }
}

// poore frame wali bitmap mein se sirf bhara hua hissa rakho, usi jagah par
@androidx.annotation.OptIn(UnstableApi::class)
private fun addTrimmed(out: ArrayList<TextureOverlay>, frame: Bitmap, startUs: Long, endUs: Long) {
    val w = frame.width
    val h = frame.height
    val row = IntArray(w)
    var left = w
    var top = h
    var right = -1
    var bottom = -1
    for (y in 0 until h) {
        frame.getPixels(row, 0, w, 0, y, w, 1)
        for (x in 0 until w) {
            if (row[x] ushr 24 != 0) {
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                bottom = y
            }
        }
    }
    if (right < 0) {
        frame.recycle()
        return
    }
    val cw = right - left + 1
    val ch = bottom - top + 1
    val cut = Bitmap.createBitmap(frame, left, top, cw, ch)
    if (cut !== frame) frame.recycle()
    val place = OverlaySettings.Builder()
        .setBackgroundFrameAnchor((left + cw / 2f) / w * 2f - 1f, 1f - (top + ch / 2f) / h * 2f)
        .setOverlayFrameAnchor(0f, 0f)
        .build()
    out.add(TimedBitmapOverlay(cut, place, startUs, endUs))
}

@androidx.annotation.OptIn(UnstableApi::class)
fun buildAllOverlays(
    settings: Settings,
    overlayDir: File?,
    width: Int,
    height: Int,
    totalMs: Long
): List<TextureOverlay> {
    val out = ArrayList<TextureOverlay>()
    for (ov in settings.overlays) {
        val sx = Math.max(0.001f, ov.sx)
        val sy = Math.max(0.001f, ov.sy)
        if (ov.image.isEmpty()) {
            if (ov.text.isEmpty()) continue
            val animated = ov.animIn.isNotEmpty() || ov.animOut.isNotEmpty() ||
                ov.animLoop.isNotEmpty() || ov.startMs > 0L || ov.durMs > 0L
            if (animated) {
                if (isFancy(ov)) {
                    out.addAll(buildArtOverlays(ov, width, height, totalMs))
                } else {
                    out.addAll(buildXfTextOverlays(ov, width, height, totalMs))
                }
            } else if (isFancy(ov)) {
                val frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                drawArt(Canvas(frame), ov, width, height)
                addTrimmed(out, frame, 0L, Long.MAX_VALUE)
            } else {
                val px = Math.max(8, (ov.size * height).toInt())
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                paint.color = ov.color
                paint.textSize = px.toFloat()
                val fm = paint.fontMetrics
                val textH = fm.descent - fm.ascent
                val textW = paint.measureText(ov.text)
                val wS = textW * sx
                val hS = textH * sy
                val cx = ov.x * width + wS / 2f
                val cy = ov.y * height + hS / 2f
                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                c.save()
                c.translate(cx, cy)
                c.rotate(ov.rot)
                c.translate(-wS / 2f, -hS / 2f)
                if (ov.flip) {
                    c.translate(wS, 0f)
                    c.scale(-1f, 1f)
                }
                c.scale(sx, sy)
                c.drawText(ov.text, 0f, -fm.ascent, paint)
                c.restore()
                addTrimmed(out, bmp, 0L, Long.MAX_VALUE)
            }
        } else if (overlayDir != null) {
            val f = File(overlayDir, ov.image)
            if (!f.exists()) continue
            // Animation2 wali photo
            val motion = parseMotion(ov.motion)
            if (motion != null && motion.anim >= 0) {
                val pic = loadMotionBitmap(f, Math.min(2048, Math.max(width, height))) ?: continue
                out.add(MotionOverlay(pic, motion, ov, width, height))
                continue
            }
            val tW = ov.size * width
            val bmpW = Math.max(8, Math.min(tW.toInt(), width * 2))
            val bounds = BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            BitmapFactory.decodeFile(f.absolutePath, bounds)
            if (bounds.outWidth <= 0) continue
            var sample = 1
            while (bounds.outWidth / sample > bmpW * 2) sample *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = sample
            val raw = BitmapFactory.decodeFile(f.absolutePath, o2) ?: continue
            if (hasImageAnim(ov)) {
                val life = animLifeMs(ov, if (totalMs > 0L) totalMs else 60000L)
                out.add(ImageAnimOverlay(raw, ov, width, height, life))
                continue
            }
            val ratio = raw.height.toFloat() / raw.width.toFloat()
            val bmpH = Math.max(8, (bmpW * ratio).toInt())
            val scaled = Bitmap.createScaledBitmap(raw, bmpW, bmpH, true)
            val k = tW / bmpW.toFloat()
            val wS = tW * sx
            val hS = tW * ratio * sy
            val cx = ov.x * width + wS / 2f
            val cy = ov.y * height + hS / 2f
            val frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val c = Canvas(frame)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            c.save()
            c.translate(cx, cy)
            c.rotate(ov.rot)
            c.translate(-wS / 2f, -hS / 2f)
            if (ov.flip) {
                c.translate(wS, 0f)
                c.scale(-1f, 1f)
            }
            c.scale(sx * k, sy * k)
            c.drawBitmap(scaled, 0f, 0f, p)
            c.restore()
            if (scaled !== raw) raw.recycle()
            scaled.recycle()
            val startUs = ov.startMs * 1000L
            val endUs = if (ov.durMs > 0L) (ov.startMs + ov.durMs) * 1000L else Long.MAX_VALUE
            addTrimmed(out, frame, startUs, endUs)
        }
    }
    return out
}
