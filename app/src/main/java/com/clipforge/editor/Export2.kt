package com.clipforge.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.google.common.collect.ImmutableList
import java.io.File
import kotlinx.coroutines.delay

@androidx.annotation.OptIn(UnstableApi::class)
fun startExport2(
    context: Context,
    clips: List<Pair<File, ClipEdit?>>,
    settings: Settings,
    musicFile: File?,
    overlayDir: File?,
    shortSide: Int,
    quality: Int,
    totalMs: Long,
    onDone: (String) -> Unit
): Transformer? {
    if (clips.isEmpty()) {
        onDone("Nothing to export. Add a clip first.")
        return null
    }
    val size = canvasSize(settings.canvas, shortSide)
    val width = size.first
    val height = size.second
    val items = ArrayList<EditedMediaItem>()
    for (pair in clips) {
        val f = pair.first
        val t = pair.second
        val effectList = ArrayList<Effect>()
        if (t != null && (t.flipH || t.flipV)) {
            effectList.add(
                ScaleAndRotateTransformation.Builder()
                    .setScale(if (t.flipH) -1f else 1f, if (t.flipV) -1f else 1f)
                    .build()
            )
        }
        if (t != null && t.rotation % 360 != 0) {
            effectList.add(
                ScaleAndRotateTransformation.Builder()
                    .setRotationDegrees(-t.rotation.toFloat())
                    .build()
            )
        }
        if (t != null && t.filter.isNotEmpty()) {
            effectList.addAll(filterEffects(t.filter))
        }
        val layout = if (t != null && t.fill) {
            Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
        } else {
            Presentation.LAYOUT_SCALE_TO_FIT
        }
        effectList.add(Presentation.createForWidthAndHeight(width, height, layout))
        val fx = Effects(emptyList(), effectList)
        if (isVideoFile(f)) {
            val clip = MediaItem.ClippingConfiguration.Builder()
            if (t != null) {
                clip.setStartPositionMs(t.startMs)
                if (t.endMs > 0) clip.setEndPositionMs(t.endMs)
            }
            val mi = MediaItem.Builder()
                .setUri(Uri.fromFile(f))
                .setClippingConfiguration(clip.build())
                .build()
            val b = EditedMediaItem.Builder(mi).setEffects(fx)
            if (settings.muteOriginal) b.setRemoveAudio(true)
            items.add(b.build())
        } else {
            val mi = MediaItem.fromUri(Uri.fromFile(f))
            val photoUs = (t?.photoMs ?: 3000L) * 1000L
            items.add(
                EditedMediaItem.Builder(mi)
                    .setDurationUs(photoUs)
                    .setFrameRate(30)
                    .setEffects(fx)
                    .build()
            )
        }
    }

    val sb = EditedMediaItemSequence.Builder()
    for (i in items) sb.addItem(i)
    val videoSeq = sb.build()

    val compBuilder = if (musicFile != null && musicFile.exists()) {
        val mi = MediaItem.fromUri(Uri.fromFile(musicFile))
        val audioFx = Effects(listOf<AudioProcessor>(VolumeProcessor(settings.musicVolume)), emptyList())
        val ai = EditedMediaItem.Builder(mi)
            .setRemoveVideo(true)
            .setEffects(audioFx)
            .build()
        val ab = EditedMediaItemSequence.Builder()
        ab.addItem(ai)
        ab.setIsLooping(true)
        Composition.Builder(videoSeq, ab.build())
    } else {
        Composition.Builder(videoSeq)
    }

    val overlayList = ArrayList<TextureOverlay>()
    for (ov in settings.overlays) {
        val os = OverlaySettings.Builder()
            .setOverlayFrameAnchor(-1f, 1f)
            .setBackgroundFrameAnchor(ov.x * 2f - 1f, 1f - ov.y * 2f)
            .build()
        if (ov.image.isEmpty()) {
            if (ov.text.isEmpty()) continue
            val animated = ov.animIn.isNotEmpty() || ov.animOut.isNotEmpty() ||
                ov.animLoop.isNotEmpty() || ov.startMs > 0L || ov.durMs > 0L
            if (animated) {
                overlayList.addAll(buildAnimatedTextOverlays(ov, width, height, totalMs))
            } else {
                val sp = SpannableString(ov.text)
                val px = Math.max(8, (ov.size * height).toInt())
                sp.setSpan(AbsoluteSizeSpan(px, false), 0, sp.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sp.setSpan(ForegroundColorSpan(ov.color), 0, sp.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                overlayList.add(TextOverlay.createStaticTextOverlay(sp, os))
            }
        } else if (overlayDir != null) {
            val f = File(overlayDir, ov.image)
            if (!f.exists()) continue
            val targetW = Math.max(16, (ov.size * width).toInt())
            val bounds = BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            BitmapFactory.decodeFile(f.absolutePath, bounds)
            if (bounds.outWidth <= 0) continue
            var sample = 1
            while (bounds.outWidth / sample > targetW * 2) sample *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = sample
            val raw = BitmapFactory.decodeFile(f.absolutePath, o2) ?: continue
            val targetH = Math.max(16, (raw.height.toFloat() * targetW / raw.width).toInt())
            val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
            val startUs = ov.startMs * 1000L
            val endUs = if (ov.durMs > 0L) (ov.startMs + ov.durMs) * 1000L else Long.MAX_VALUE
            overlayList.add(TimedBitmapOverlay(scaled, os, startUs, endUs))
        }
    }
    if (overlayList.isNotEmpty()) {
        val overlayEffect: Effect = OverlayEffect(ImmutableList.copyOf(overlayList))
        compBuilder.setEffects(Effects(emptyList(), listOf(overlayEffect)))
    }
    val composition = compBuilder.build()

    val bpp = when (quality) {
        0 -> 0.05
        2 -> 0.18
        else -> 0.10
    }
    var bitrate = (width.toLong() * height.toLong() * 30L * bpp).toInt()
    bitrate = Math.max(500_000, Math.min(40_000_000, bitrate))

    val out = File(context.cacheDir, "export_" + System.currentTimeMillis() + ".mp4")

    return try {
        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder().setBitrate(bitrate).build()
            )
            .build()
        val transformer = Transformer.Builder(context)
            .setEncoderFactory(encoderFactory)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    Thread {
                        val msg = saveVideoToGallery(context, out)
                        Handler(Looper.getMainLooper()).post { onDone(msg) }
                    }.start()
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    out.delete()
                    onDone("Export failed: " + exportException.errorCodeName + " " + exportException.message)
                }
            })
            .build()
        transformer.start(composition, out.absolutePath)
        transformer
    } catch (e: Exception) {
        onDone("Export could not start: " + e.message)
        null
    }
}

@Composable
fun ExportPanel2(
    clips: List<Pair<File, ClipEdit?>>,
    settings: Settings,
    musicFile: File?,
    overlayDir: File?,
    photo: Pair<File, ClipEdit?>? = null,
    totalMs: Long = 0L
) {
    val context = LocalContext.current
    var exporting by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Transformer?>(null) }
    var vRes by remember { mutableStateOf(720) }
    var quality by remember { mutableStateOf(1) }
    var pRes by remember { mutableStateOf(1080) }
    var png by remember { mutableStateOf(false) }
    var savingPhoto by remember { mutableStateOf(false) }
    var photoMessage by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose { job?.cancel() }
    }

    LaunchedEffect(exporting) {
        val holder = ProgressHolder()
        while (exporting) {
            val tr = job
            if (tr != null) {
                tr.getProgress(holder)
                progress = holder.progress
            }
            delay(300)
        }
    }

    val run = {
        message = ""
        progress = 0
        exporting = true
        val t = startExport2(context, clips, settings, musicFile, overlayDir, vRes, quality, totalMs) { msg ->
            exporting = false
            job = null
            message = msg
        }
        if (t == null) {
            exporting = false
        } else {
            job = t
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 300.dp)
            .verticalScroll(rememberScrollState())
            .background(Theme.surface2)
            .padding(16.dp)
    ) {
        Text(
            "Export video, shape " + settings.canvas +
                (if (musicFile != null) ", with music" else "") +
                (if (settings.overlays.isNotEmpty()) ", with text/stickers/photos" else ""),
            color = Color.White,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(8.dp))
        Text("Video size", color = Theme.sub, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("480p", vRes == 480) { vRes = 480 }
            Chip("720p", vRes == 720) { vRes = 720 }
            Chip("1080p", vRes == 1080) { vRes = 1080 }
        }
        Spacer(Modifier.height(6.dp))
        Text("Quality (higher = sharper, bigger file)", color = Theme.sub, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Low", quality == 0) { quality = 0 }
            Chip("Medium", quality == 1) { quality = 1 }
            Chip("High", quality == 2) { quality = 2 }
        }
        Spacer(Modifier.height(10.dp))
        if (exporting) {
            Text("Exporting... " + progress + "%   (please stay on this screen)", color = Color.White, fontSize = 14.sp)
        } else {
            GradientButton("Export video") { run() }
        }
        if (message.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(message, color = Color.White, fontSize = 13.sp)
        }

        if (photo != null) {
            Spacer(Modifier.height(14.dp))
            Text("Selected photo: save as a picture", color = Color.White, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("JPG", !png) { png = false }
                Chip("PNG", png) { png = true }
            }
            Spacer(Modifier.height(6.dp))
            Text("Picture size (short side in pixels)", color = Theme.sub, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("1080", pRes == 1080) { pRes = 1080 }
                Chip("1440", pRes == 1440) { pRes = 1440 }
                Chip("2160", pRes == 2160) { pRes = 2160 }
            }
            Spacer(Modifier.height(8.dp))
            if (savingPhoto) {
                Text("Saving picture...", color = Color.White, fontSize = 14.sp)
            } else {
                GradientButton("Save photo") {
                    photoMessage = ""
                    savingPhoto = true
                    savePhotoAsync(
                        context,
                        photo.first,
                        photo.second,
                        settings,
                        overlayDir,
                        pRes,
                        png
                    ) { msg ->
                        savingPhoto = false
                        photoMessage = msg
                    }
                }
            }
            if (photoMessage.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(photoMessage, color = Color.White, fontSize = 13.sp)
            }
        }
    }
} 
