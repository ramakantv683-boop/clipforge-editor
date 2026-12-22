package com.clipforge.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import androidx.media3.common.util.UnstableApi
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
        val flipK = if (ov.flip) -1f else 1f
        val sxF = Math.max(0.001f, xf.sx) * Math.max(0.001f, ov.sx) * kx * flipK
        val syF = Math.max(0.001f, xf.sy) * Math.max(0.001f, ov.sy) * kx
        return OverlaySettings.Builder()
            .setBackgroundFrameAnchor(px2 / outW * 2f - 1f, 1f - py2 / outH * 2f)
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
            var lx = before + w / 2f
            if (ov.flip) lx = totalW - lx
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
        val flipK = if (ov.flip) -1f else 1f
        if (ov.image.isEmpty()) {
            if (ov.text.isEmpty()) continue
            val animated = ov.animIn.isNotEmpty() || ov.animOut.isNotEmpty() ||
                ov.animLoop.isNotEmpty() || ov.startMs > 0L || ov.durMs > 0L
            if (animated) {
                out.addAll(buildXfTextOverlays(ov, width, height, totalMs))
            } else {
                val px = Math.max(8, (ov.size * height).toInt())
                val pxR = Math.min(px, 400)
                val kx = px.toFloat() / pxR.toFloat()
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                paint.textSize = px.toFloat()
                val fm = paint.fontMetrics
                val textH = fm.descent - fm.ascent
                val textW = paint.measureText(ov.text)
                val cxPx = ov.x * width + textW * sx / 2f
                val cyPx = ov.y * height + textH * sy / 2f
                val os = OverlaySettings.Builder()
                    .setOverlayFrameAnchor(0f, 0f)
                    .setBackgroundFrameAnchor(cxPx / width * 2f - 1f, 1f - cyPx / height * 2f)
                    .setScale(sx * kx * flipK, sy * kx)
                    .setRotationDegrees(-ov.rot)
                    .build()
                val sp = SpannableString(ov.text)
                sp.setSpan(AbsoluteSizeSpan(pxR, false), 0, sp.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sp.setSpan(ForegroundColorSpan(ov.color), 0, sp.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                out.add(TextOverlay.createStaticTextOverlay(sp, os))
            }
        } else if (overlayDir != null) {
            val f = File(overlayDir, ov.image)
            if (!f.exists()) continue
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
            val ratio = raw.height.toFloat() / raw.width.toFloat()
            val bmpH = Math.max(8, (bmpW * ratio).toInt())
            var scaled = Bitmap.createScaledBitmap(raw, bmpW, bmpH, true)
            if (ov.flip) {
                val m = Matrix()
                m.postScale(-1f, 1f)
                scaled = Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, m, true)
            }
            val k = tW / bmpW.toFloat()
            val naturalH = tW * ratio
            val cxPx = ov.x * width + tW * sx / 2f
            val cyPx = ov.y * height + naturalH * sy / 2f
            val os = OverlaySettings.Builder()
                .setOverlayFrameAnchor(0f, 0f)
                .setBackgroundFrameAnchor(cxPx / width * 2f - 1f, 1f - cyPx / height * 2f)
                .setScale(sx * k, sy * k)
                .setRotationDegrees(-ov.rot)
                .build()
            val startUs = ov.startMs * 1000L
            val endUs = if (ov.durMs > 0L) (ov.startMs + ov.durMs) * 1000L else Long.MAX_VALUE
            out.add(TimedBitmapOverlay(scaled, os, startUs, endUs))
        }
    }
    return out
}
