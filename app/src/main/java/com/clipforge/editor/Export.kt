package com.clipforge.editor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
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
class AnimTextOverlay(
    private val ov: Overlay,
    private val text: String,
    private val px: Int,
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
            sp.setSpan(AbsoluteSizeSpan(px, false), 0, sp.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sp.setSpan(ForegroundColorSpan(c), 0, sp.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sp
        }
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        val xf = xfAt(presentationTimeUs, false)
            ?: return OverlaySettings.Builder().setAlphaScale(0f).build()
        val px2 = centerX + xf.dx * outW
        val py2 = centerY + xf.dy * outH
        return OverlaySettings.Builder()
            .setBackgroundFrameAnchor(px2 / outW * 2f - 1f, 1f - py2 / outH * 2f)
            .setOverlayFrameAnchor(0f, 0f)
            .setScale(Math.max(0.001f, xf.sx), Math.max(0.001f, xf.sy))
            .setRotationDegrees(-xf.rot)
            .setAlphaScale(Math.max(0f, Math.min(1f, xf.alpha)))
            .build()
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
fun buildAnimatedTextOverlays(ov: Overlay, width: Int, height: Int, totalMs: Long): List<TextureOverlay> {
    val list = ArrayList<TextureOverlay>()
    val life = animLifeMs(ov, if (totalMs > 0L) totalMs else 60000L)
    val px = Math.max(8, (ov.size * height).toInt())
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.textSize = px.toFloat()
    val fm = paint.fontMetrics
    val textH = fm.descent - fm.ascent
    val x0 = ov.x * width
    val y0 = ov.y * height
    val cy = y0 + textH / 2f
    val startUs = ov.startMs * 1000L
    if (!isLetterMode(ov)) {
        val w = paint.measureText(ov.text)
        list.add(AnimTextOverlay(ov, ov.text, px, -1, 1, x0 + w / 2f, cy, width, height, startUs, life))
    } else {
        val n = ov.text.length
        for (i in 0 until n) {
            val ch = ov.text.substring(i, i + 1)
            if (ch.isBlank()) continue
            val before = paint.measureText(ov.text.substring(0, i))
            val w = paint.measureText(ch)
            list.add(
                AnimTextOverlay(ov, ch, px, i, n, x0 + before + w / 2f, cy, width, height, startUs, life)
            )
        }
    }
    return list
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

fun renderPhotoToGallery(
    context: Context,
    file: File,
    edit: ClipEdit?,
    settings: Settings,
    overlayDir: File?,
    shortSide: Int,
    png: Boolean
): String {
    if (Build.VERSION.SDK_INT < 29) {
        return "Saving to gallery needs Android 10 or newer."
    }
    return try {
        val size = canvasSize(settings.canvas, shortSide)
        val w = size.first
        val h = size.second

        val bounds = BitmapFactory.Options()
        bounds.inJustDecodeBounds = true
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0) return "Could not read this photo."
        var sample = 1
        while (bounds.outWidth / sample > Math.max(w, h) * 2) sample *= 2
        val o2 = BitmapFactory.Options()
        o2.inSampleSize = sample
        val whole = BitmapFactory.decodeFile(file.absolutePath, o2)
            ?: return "Could not read this photo."
        val cut = parseCut(edit?.crop ?: "")
        val src = if (cut.full) {
            whole
        } else {
            val cx = (cut.l * whole.width).toInt().coerceIn(0, whole.width - 1)
            val cy = (cut.t * whole.height).toInt().coerceIn(0, whole.height - 1)
            Bitmap.createBitmap(
                whole, cx, cy,
                (cut.w * whole.width).toInt().coerceIn(1, whole.width - cx),
                (cut.h * whole.height).toInt().coerceIn(1, whole.height - cy)
            )
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(0xFF000000.toInt())

        val rot = edit?.rotation ?: 0
        val swapped = rot % 180 == 90
        val bw = src.width.toFloat()
        val bh = src.height.toFloat()
        val rw = if (swapped) bh else bw
        val rh = if (swapped) bw else bh
        val fitScale = Math.min(w / rw, h / rh)
        val fillScale = Math.max(w / rw, h / rh)
        val s = if (edit?.fill == true) fillScale else fitScale

        val m = Matrix()
        m.postTranslate(-bw / 2f, -bh / 2f)
        m.postScale(
            if (edit?.flipH == true) -1f else 1f,
            if (edit?.flipV == true) -1f else 1f
        )
        m.postRotate(rot.toFloat())
        m.postScale(s, s)
        m.postTranslate(w / 2f, h / 2f)
        // canvas par kiya hua zoom aur khiskana
        if (edit != null) {
            m.postScale(edit.zoom, edit.zoom, w / 2f, h / 2f)
            m.postTranslate(edit.panX * w, edit.panY * h)
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val fm = filterMatrix(edit?.filter ?: "")
        if (fm != null) {
            paint.colorFilter = ColorMatrixColorFilter(ColorMatrix(fm))
        }
        canvas.drawBitmap(src, m, paint)

        for (ov in settings.overlays) {
            if (ov.image.isEmpty()) {
                if (ov.text.isEmpty()) continue
                if (isFancy(ov)) {
                    drawArt(canvas, ov, w, h)
                    continue
                }
                val tp = Paint(Paint.ANTI_ALIAS_FLAG)
                tp.color = ov.color
                tp.textSize = ov.size * h
                val baseY = ov.y * h - tp.ascent()
                canvas.drawText(ov.text, ov.x * w, baseY, tp)
            } else if (overlayDir != null) {
                val f = File(overlayDir, ov.image)
                if (!f.exists()) continue
                val targetW = Math.max(16, (ov.size * w).toInt())
                val ob = BitmapFactory.Options()
                ob.inJustDecodeBounds = true
                BitmapFactory.decodeFile(f.absolutePath, ob)
                if (ob.outWidth <= 0) continue
                var sm = 1
                while (ob.outWidth / sm > targetW * 2) sm *= 2
                val oo = BitmapFactory.Options()
                oo.inSampleSize = sm
                val raw = BitmapFactory.decodeFile(f.absolutePath, oo) ?: continue
                val targetH = Math.max(16, (raw.height.toFloat() * targetW / raw.width).toInt())
                val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                canvas.drawBitmap(scaled, ov.x * w, ov.y * h, null)
            }
        }

        val values = ContentValues()
        val ext = if (png) ".png" else ".jpg"
        values.put(MediaStore.Images.Media.DISPLAY_NAME, "ClipForge_" + System.currentTimeMillis() + ext)
        values.put(MediaStore.Images.Media.MIME_TYPE, if (png) "image/png" else "image/jpeg")
        values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ClipForge")
        values.put(MediaStore.Images.Media.IS_PENDING, 1)
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return "Could not create the picture in the gallery."
        resolver.openOutputStream(uri)?.use { os ->
            if (png) {
                out.compress(Bitmap.CompressFormat.PNG, 100, os)
            } else {
                out.compress(Bitmap.CompressFormat.JPEG, 95, os)
            }
        }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        "Done! Picture saved: Pictures/ClipForge (" + w + " x " + h + ")"
    } catch (e: Exception) {
        "Photo save failed: " + e.message
    }
}

fun savePhotoAsync(
    context: Context,
    file: File,
    edit: ClipEdit?,
    settings: Settings,
    overlayDir: File?,
    shortSide: Int,
    png: Boolean,
    onDone: (String) -> Unit
) {
    Thread {
        val msg = renderPhotoToGallery(context, file, edit, settings, overlayDir, shortSide, png)
        Handler(Looper.getMainLooper()).post { onDone(msg) }
    }.start()
}

@androidx.annotation.OptIn(UnstableApi::class)
fun startExport(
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
            overlayList.add(BitmapOverlay.createStaticBitmapOverlay(scaled, os))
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
fun ExportPanel(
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
        val t = startExport(context, clips, settings, musicFile, overlayDir, vRes, quality, totalMs) { msg ->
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
