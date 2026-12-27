package com.clipforge.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import java.io.File

fun pipWindowMs(ov: Overlay, totalMs: Long): Long {
    var d = if (ov.durMs > 0L) ov.durMs else Long.MAX_VALUE
    if (totalMs > 0L) {
        d = Math.min(d, totalMs - ov.startMs)
    }
    return if (d == Long.MAX_VALUE) 0L else d
}

private fun pipRatioOf(f: File): Float {
    var r = 16f / 9f
    try {
        val m = MediaMetadataRetriever()
        try {
            m.setDataSource(f.absolutePath)
            val w = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toFloatOrNull() ?: 0f
            val h = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toFloatOrNull() ?: 0f
            val rot = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (w > 0f && h > 0f) {
                r = if (rot == 90 || rot == 270) h / w else w / h
            }
        } finally {
            m.release()
        }
    } catch (e: Exception) {
    }
    return r
}

private fun pipHasAudio(f: File): Boolean {
    var has = false
    try {
        val m = MediaMetadataRetriever()
        try {
            m.setDataSource(f.absolutePath)
            has = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
        } finally {
            m.release()
        }
    } catch (e: Exception) {
    }
    return has
}

@androidx.annotation.OptIn(UnstableApi::class)
class PipFrameOverlay(
    private val file: File,
    private val ov: Overlay,
    private val outW: Int,
    private val outH: Int,
    private val ratio: Float,
    durMs: Long
) : BitmapOverlay() {
    private val startUs: Long = ov.startMs * 1000L
    private val endUs: Long = startUs + durMs * 1000L
    private val cut: Cut = parseCut(ov.crop)
    private val sx: Float = Math.max(0.001f, ov.sx)
    private val sy: Float = Math.max(0.001f, ov.sy)
    private val tW: Float = ov.size * outW
    private val bw: Int = Math.max(8, Math.min(tW.toInt(), outW * 2))
    private val bh: Int = Math.max(8, (bw / ratio).toInt())
    private val k: Float = tW / bw.toFloat()
    // crop ho to poora frame bada nikalte hain, phir uska hissa lete hain
    private val gw: Int = if (cut.full) bw else Math.max(8, Math.min((bw / cut.w).toInt(), outW * 3))
    private val gh: Int = if (cut.full) bh else Math.max(8, (gw * bh * cut.h / (bw * cut.w)).toInt())
    private val wS: Float = tW * sx
    private val hS: Float = (tW / ratio) * sy
    private val cx: Float = ov.x * outW + wS / 2f
    private val cy: Float = ov.y * outH + hS / 2f
    private val shown: OverlaySettings = OverlaySettings.Builder().build()
    private val hidden: OverlaySettings = OverlaySettings.Builder().setAlphaScale(0f).build()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ring = arrayOfNulls<Bitmap>(3)
    private var ringIdx = 0
    private var lastKey = -1L
    private var lastBmp: Bitmap? = null
    private var lastFrame: Bitmap? = null
    private var blank: Bitmap? = null
    private var retriever: MediaMetadataRetriever? = null
    private var retrieverTried = false

    private fun blankBitmap(): Bitmap {
        var b = blank
        if (b == null) {
            b = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            blank = b
        }
        return b
    }

    private fun nextRing(): Bitmap {
        ringIdx = (ringIdx + 1) % 3
        var b = ring[ringIdx]
        if (b == null) {
            b = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            ring[ringIdx] = b
        }
        b.eraseColor(0)
        return b
    }

    private fun openRetriever(): MediaMetadataRetriever? {
        if (retriever == null && !retrieverTried) {
            retrieverTried = true
            try {
                val m = MediaMetadataRetriever()
                m.setDataSource(file.absolutePath)
                retriever = m
            } catch (e: Exception) {
                retriever = null
            }
        }
        return retriever
    }

    private fun closeRetriever() {
        try {
            retriever?.release()
        } catch (e: Exception) {
        }
        retriever = null
    }

    private fun grabFrame(srcUs: Long): Bitmap? {
        val r = openRetriever() ?: return null
        return try {
            if (Build.VERSION.SDK_INT >= 27) {
                r.getScaledFrameAtTime(srcUs, MediaMetadataRetriever.OPTION_CLOSEST, gw, gh)
            } else {
                val raw = r.getFrameAtTime(srcUs, MediaMetadataRetriever.OPTION_CLOSEST)
                if (raw == null) null else Bitmap.createScaledBitmap(raw, gw, gh, true)
            }
        } catch (e: Exception) {
            null
        }
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        if (presentationTimeUs < startUs || presentationTimeUs >= endUs) {
            if (presentationTimeUs >= endUs) {
                closeRetriever()
            }
            return blankBitmap()
        }
        val rel = presentationTimeUs - startUs
        val key = rel / 50000L
        val cached = lastBmp
        if (key == lastKey && cached != null) {
            return cached
        }
        val srcUs = ov.vOff * 1000L + key * 50000L
        var frame = grabFrame(srcUs)
        if (frame == null) {
            frame = lastFrame
        }
        if (frame == null) {
            return blankBitmap()
        }
        lastFrame = frame
        val target = nextRing()
        val c = Canvas(target)
        c.save()
        c.translate(cx, cy)
        c.rotate(ov.rot)
        c.translate(-wS / 2f, -hS / 2f)
        if (ov.flip) {
            c.translate(wS, 0f)
            c.scale(-1f, 1f)
        }
        c.scale(sx * k, sy * k)
        if (cut.full) {
            c.drawBitmap(frame, 0f, 0f, paint)
        } else {
            val part = android.graphics.Rect(
                (cut.l * frame.width).toInt(), (cut.t * frame.height).toInt(),
                (cut.r * frame.width).toInt(), (cut.b * frame.height).toInt()
            )
            c.drawBitmap(frame, part, android.graphics.Rect(0, 0, bw, bh), paint)
        }
        c.restore()
        lastKey = key
        lastBmp = target
        return target
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        return if (presentationTimeUs >= startUs && presentationTimeUs < endUs) shown else hidden
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
fun buildPipFrameOverlays(
    ov: Overlay,
    overlayDir: File?,
    width: Int,
    height: Int,
    totalMs: Long
): List<TextureOverlay> {
    val out = ArrayList<TextureOverlay>()
    if (overlayDir == null || ov.video.isEmpty()) return out
    val f = File(overlayDir, ov.video)
    if (!f.exists()) return out
    val durMs = pipWindowMs(ov, totalMs)
    if (durMs < 300L) return out
    val part = parseCut(ov.crop)
    out.add(PipFrameOverlay(f, ov, width, height, pipRatioOf(f) * part.w / part.h, durMs))
    return out
}

@androidx.annotation.OptIn(UnstableApi::class)
fun buildPipAudioSeq(ov: Overlay, overlayDir: File?, totalMs: Long): EditedMediaItemSequence? {
    if (overlayDir == null || ov.video.isEmpty()) return null
    if (ov.vol <= 0.001f) return null
    val f = File(overlayDir, ov.video)
    if (!f.exists() || !pipHasAudio(f)) return null
    val durMs = pipWindowMs(ov, totalMs)
    if (durMs < 300L) return null
    val clip = MediaItem.ClippingConfiguration.Builder()
        .setStartPositionMs(ov.vOff)
        .setEndPositionMs(ov.vOff + durMs)
        .build()
    val mi = MediaItem.Builder()
        .setUri(Uri.fromFile(f))
        .setClippingConfiguration(clip)
        .build()
    val fx = Effects(listOf<AudioProcessor>(VolumeProcessor(ov.vol.coerceIn(0f, 1f))), emptyList())
    val item = EditedMediaItem.Builder(mi)
        .setRemoveVideo(true)
        .setEffects(fx)
        .build()
    val sb = EditedMediaItemSequence.Builder()
    val startUs = ov.startMs * 1000L
    if (startUs > 0L) {
        sb.addGap(startUs)
    }
    sb.addItem(item)
    return sb.build()
}
