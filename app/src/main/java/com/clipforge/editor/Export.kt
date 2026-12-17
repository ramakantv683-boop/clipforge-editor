package com.clipforge.editor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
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
import androidx.compose.foundation.layout.padding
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
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.delay

@androidx.annotation.OptIn(UnstableApi::class)
class VolumeProcessor(private val gain: Float) : BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        val out = replaceOutputBuffer(size)
        while (inputBuffer.remaining() >= 2) {
            val s = inputBuffer.short.toInt()
            var v = (s * gain).toInt()
            if (v > 32767) v = 32767
            if (v < -32768) v = -32768
            out.putShort(v.toShort())
        }
        out.flip()
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
fun filterEffects(name: String): List<Effect> {
    val list = ArrayList<Effect>()
    when (name) {
        "bw" -> {
            list.add(HslAdjustment.Builder().adjustSaturation(-100f).build())
        }
        "sepia" -> {
            list.add(HslAdjustment.Builder().adjustSaturation(-60f).build())
            list.add(RgbAdjustment.Builder().setRedScale(1.15f).setBlueScale(0.8f).build())
        }
        "warm" -> {
            list.add(RgbAdjustment.Builder().setRedScale(1.12f).setBlueScale(0.88f).build())
        }
        "cool" -> {
            list.add(RgbAdjustment.Builder().setRedScale(0.88f).setBlueScale(1.12f).build())
        }
        "vivid" -> {
            list.add(HslAdjustment.Builder().adjustSaturation(40f).build())
            list.add(Contrast(0.1f))
        }
        "fade" -> {
            list.add(Contrast(-0.15f))
            list.add(Brightness(0.08f))
        }
        "drama" -> {
            list.add(Contrast(0.3f))
            list.add(HslAdjustment.Builder().adjustSaturation(-20f).build())
        }
    }
    return list
}

fun saveVideoToGallery(context: Context, src: File): String {
    if (Build.VERSION.SDK_INT < 29) {
        return "Saving to gallery needs Android 10 or newer."
    }
    return try {
        val values = ContentValues()
        values.put(MediaStore.Video.Media.DISPLAY_NAME, "ClipForge_" + System.currentTimeMillis() + ".mp4")
        values.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        values.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/ClipForge")
        values.put(MediaStore.Video.Media.IS_PENDING, 1)
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: return "Could not create the file in the gallery."
        resolver.openOutputStream(uri)?.use { out ->
            src.inputStream().use { it.copyTo(out) }
        }
        values.clear()
        values.put(MediaStore.Video.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        src.delete()
        "Done! Saved in your gallery: Movies/ClipForge"
    } catch (e: Exception) {
        "Save failed: " + e.message
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
fun startExport(
    context: Context,
    clips: List<Pair<File, ClipEdit?>>,
    settings: Settings,
    musicFile: File?,
    overlayDir: File?,
    shortSide: Int,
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
            val sp = SpannableString(ov.text)
            val px = Math.max(8, (ov.size * height).toInt())
            sp.setSpan(AbsoluteSizeSpan(px, false), 0, sp.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sp.setSpan(ForegroundColorSpan(ov.color), 0, sp.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            overlayList.add(TextOverlay.createStaticTextOverlay(sp, os))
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
            overlayList.add(BitmapOverlay.createStaticBitmapOverlay(scaled, os))
        }
    }
    if (overlayList.isNotEmpty()) {
        val overlayEffect: Effect = OverlayEffect(ImmutableList.copyOf(overlayList))
        compBuilder.setEffects(Effects(emptyList(), listOf(overlayEffect)))
    }
    val composition = compBuilder.build()

    val out = File(context.cacheDir, "export_" + System.currentTimeMillis() + ".mp4")

    return try {
        val transformer = Transformer.Builder(context)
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
fun ExportPanel(
    clips: List<Pair<File, ClipEdit?>>,
    settings: Settings,
    musicFile: File?,
    overlayDir: File?
) {
    val context = LocalContext.current
    var exporting by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Transformer?>(null) }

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

    val run = { h: Int ->
        message = ""
        progress = 0
        exporting = true
        val t = startExport(context, clips, settings, musicFile, overlayDir, h) { msg ->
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
            .background(Theme.surface2)
            .padding(16.dp)
    ) {
        Text(
            "Export video, shape " + settings.canvas +
                (if (musicFile != null) ", with music" else "") +
                (if (settings.overlays.isNotEmpty()) ", with text/stickers/photos" else "") +
                " (photos are shown for the time you set)",
            color = Color.White,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(10.dp))
        if (exporting) {
            Text("Exporting... " + progress + "%   (please stay on this screen)", color = Color.White, fontSize = 14.sp)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GradientButton("720p HD") { run(720) }
                GradientButton("1080p Full HD") { run(1080) }
            }
        }
        if (message.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(message, color = Color.White, fontSize = 13.sp)
        }
    }
}
