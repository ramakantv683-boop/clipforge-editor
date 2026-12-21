package com.clipforge.editor

import android.graphics.Bitmap
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlaySettings

@androidx.annotation.OptIn(UnstableApi::class)
class TimedBitmapOverlay(
    private val bmp: Bitmap,
    private val shown: OverlaySettings,
    private val startUs: Long,
    private val endUs: Long
) : BitmapOverlay() {
    private val hidden: OverlaySettings = OverlaySettings.Builder()
        .setOverlayFrameAnchor(-1f, 1f)
        .setAlphaScale(0f)
        .build()

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        return bmp
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        return if (presentationTimeUs >= startUs && presentationTimeUs < endUs) shown else hidden
    }
}
