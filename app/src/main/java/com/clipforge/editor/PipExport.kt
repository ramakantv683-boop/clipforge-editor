package com.clipforge.editor

import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.VideoCompositorSettings
import java.io.File

class PipSlot(
    val seq: EditedMediaItemSequence,
    val shown: OverlaySettings,
    val startUs: Long,
    val endUs: Long
)

private fun pipRatio(f: File): Float {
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

@androidx.annotation.OptIn(UnstableApi::class)
fun buildPipSlots(
    settings: Settings,
    overlayDir: File?,
    width: Int,
    height: Int,
    totalMs: Long
): List<PipSlot> {
    val out = ArrayList<PipSlot>()
    if (overlayDir == null) return out
    for (ov in settings.overlays) {
        if (ov.video.isEmpty()) continue
        val f = File(overlayDir, ov.video)
        if (!f.exists()) continue
        val sx = Math.max(0.001f, ov.sx)
        val sy = Math.max(0.001f, ov.sy)
        var durMs = if (ov.durMs > 0L) ov.durMs else Long.MAX_VALUE
        if (totalMs > 0L) {
            durMs = Math.min(durMs, totalMs - ov.startMs)
        }
        if (durMs < 300L || durMs == Long.MAX_VALUE) continue
        val ratio = pipRatio(f)
        val tW = ov.size * width
        val bw0 = Math.max(8, Math.min(tW.toInt(), width * 2))
        val bw = bw0 - (bw0 % 2)
        val bh0 = Math.max(8, (bw / ratio).toInt())
        val bh = bh0 - (bh0 % 2)
        val k = tW / bw.toFloat()
        val hNat = tW / ratio
        val wS = tW * sx
        val hS = hNat * sy
        val cx = ov.x * width + wS / 2f
        val cy = ov.y * height + hS / 2f
        val ax = (cx / width * 2f - 1f).coerceIn(-1f, 1f)
        val ay = (1f - cy / height * 2f).coerceIn(-1f, 1f)
        val shown = OverlaySettings.Builder()
            .setOverlayFrameAnchor(0f, 0f)
            .setBackgroundFrameAnchor(ax, ay)
            .setScale(sx * k, sy * k)
            .setRotationDegrees(-ov.rot)
            .build()

        val videoFx = ArrayList<Effect>()
        if (ov.flip) {
            videoFx.add(ScaleAndRotateTransformation.Builder().setScale(-1f, 1f).build())
        }
        videoFx.add(Presentation.createForWidthAndHeight(bw, bh, Presentation.LAYOUT_SCALE_TO_FIT))
        val audioFx = listOf<AudioProcessor>(VolumeProcessor(ov.vol.coerceIn(0f, 1f)))
        val fx = Effects(audioFx, videoFx)

        val clip = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(ov.vOff)
            .setEndPositionMs(ov.vOff + durMs)
            .build()
        val mi = MediaItem.Builder()
            .setUri(Uri.fromFile(f))
            .setClippingConfiguration(clip)
            .build()
        val item = EditedMediaItem.Builder(mi).setEffects(fx).build()

        val startUs = ov.startMs * 1000L
        val sb = EditedMediaItemSequence.Builder()
        if (startUs > 0L) {
            sb.addGap(startUs)
        }
        sb.addItem(item)
        out.add(PipSlot(sb.build(), shown, startUs, startUs + durMs * 1000L))
    }
    return out
}

@androidx.annotation.OptIn(UnstableApi::class)
class PipCompositor(
    private val outW: Int,
    private val outH: Int,
    private val slots: List<PipSlot>
) : VideoCompositorSettings {
    private val hidden: OverlaySettings = OverlaySettings.Builder().setAlphaScale(0f).build()
    private val plain: OverlaySettings = OverlaySettings.Builder().build()

    override fun getOutputSize(inputSizes: List<Size>): Size {
        return Size(outW, outH)
    }

    override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
        if (inputId <= 0) return plain
        val s = slots.getOrNull(inputId - 1) ?: return hidden
        return if (presentationTimeUs >= s.startUs && presentationTimeUs < s.endUs) s.shown else hidden
    }
}
