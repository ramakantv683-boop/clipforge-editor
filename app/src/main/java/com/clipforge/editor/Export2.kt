package com.clipforge.editor

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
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
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation
import androidx.media3.common.util.Size
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.media3.effect.Crop
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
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

private fun errChain(e: Throwable): String {
    val sb = StringBuilder()
    var c: Throwable? = e
    var last: Throwable = e
    var depth = 0
    while (c != null && depth < 6) {
        sb.append(c.javaClass.simpleName)
        sb.append(": ")
        sb.append(c.message ?: "")
        sb.append("\n")
        last = c
        c = c.cause
        depth += 1
    }
    val st = last.stackTrace
    var n = 0
    for (el in st) {
        if (n >= 7) break
        sb.append("  at ")
        sb.append(el.className.substringAfterLast('.'))
        sb.append(".")
        sb.append(el.methodName)
        sb.append(":")
        sb.append(el.lineNumber)
        sb.append("\n")
        n += 1
    }
    return sb.toString()
}

// canvas zoom wali clip: poori tasveer ko preview jaisi jagah aur naap par rakhta hai
@androidx.annotation.OptIn(UnstableApi::class)
private class ZoomFrame(
    private val outW: Int,
    private val outH: Int,
    private val fill: Boolean,
    private val zoom: Float,
    private val panX: Float,
    private val panY: Float
) : MatrixTransformation {
    private val matrix = Matrix()

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        val rx = outW.toFloat() / inputWidth
        val ry = outH.toFloat() / inputHeight
        val s = (if (fill) maxOf(rx, ry) else minOf(rx, ry)) * zoom
        matrix.reset()
        matrix.postScale(inputWidth * s / outW, inputHeight * s / outH)
        matrix.postTranslate(panX * 2f, -panY * 2f)
        return Size(outW, outH)
    }

    override fun getMatrix(presentationTimeUs: Long): Matrix = matrix
}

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
    includePip: Boolean,
    onDone: (String) -> Unit
): Transformer? {
    if (clips.isEmpty()) {
        onDone("Nothing to export. Add a clip first.")
        return null
    }
    val size = canvasSize(settings.canvas, shortSide)
    val width = size.first
    val height = size.second
    val saved = clips.first().first.parentFile?.parentFile?.let { loadClips(it) } ?: emptyList()
    var savedMs = 0L
    val items = ArrayList<EditedMediaItem>()
    for ((index, pair) in clips.withIndex()) {
        val f = pair.first
        val t = pair.second
        val c = saved.getOrNull(index)?.takeIf { it.file == f.name }
        val speed = if (isVideoFile(f)) (c?.speed ?: 1f).coerceIn(0.25f, 4f) else 1f
        val volume = (c?.volume ?: 1f).coerceIn(0f, 1f)
        val effectList = ArrayList<Effect>()
        if (speed != 1f) {
            effectList.add(SpeedChangeEffect(speed))
        }
        val cut = parseCut(c?.crop ?: "")
        if (!cut.full) {
            effectList.add(Crop(cut.l * 2f - 1f, cut.r * 2f - 1f, 1f - cut.b * 2f, 1f - cut.t * 2f))
        }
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
        if (t != null && (t.zoom != 1f || t.panX != 0f || t.panY != 0f)) {
            effectList.add(ZoomFrame(width, height, t.fill, t.zoom, t.panX, t.panY))
        } else {
            effectList.add(Presentation.createForWidthAndHeight(width, height, layout))
        }
        if (isVideoFile(f)) {
            val audioList = ArrayList<AudioProcessor>()
            if (!settings.muteOriginal) {
                if (speed != 1f) {
                    val sonic = SonicAudioProcessor()
                    sonic.setSpeed(speed)
                    audioList.add(sonic)
                }
                if (volume < 1f) audioList.add(VolumeProcessor(volume))
            }
            if (speed != 1f) {
                val start = t?.startMs ?: 0L
                val end = if (t != null && t.endMs > 0) t.endMs else tlVideoFullMs(f)
                val len = maxOf(0L, end - start)
                savedMs += len - (len / speed).toLong()
            }
            val clip = MediaItem.ClippingConfiguration.Builder()
            if (t != null) {
                clip.setStartPositionMs(t.startMs)
                if (t.endMs > 0) clip.setEndPositionMs(t.endMs)
            }
            val mi = MediaItem.Builder()
                .setUri(Uri.fromFile(f))
                .setClippingConfiguration(clip.build())
                .build()
            val b = EditedMediaItem.Builder(mi).setEffects(Effects(audioList, effectList))
            if (settings.muteOriginal) b.setRemoveAudio(true)
            items.add(b.build())
        } else {
            var source = f
            // main photo par brush animation
            val motion = parseMotion(c?.motion ?: "")
            if (motion != null && motion.anim >= 0) {
                try {
                    val pic = loadMotionBitmap(f, Math.min(2048, Math.max(width, height)))
                    if (pic != null) {
                        val even = Bitmap.createScaledBitmap(
                            pic, Math.max(2, pic.width / 2 * 2), Math.max(2, pic.height / 2 * 2), true
                        )
                        val temp = File(context.cacheDir, "motion_clip_" + index + ".png")
                        temp.outputStream().use { even.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        source = temp
                        val moving: TextureOverlay = ClipMotionOverlay(even, motion)
                        effectList.add(0, OverlayEffect(ImmutableList.copyOf(listOf(moving))))
                    }
                } catch (e: Throwable) {
                    onDone("Photo animation build failed:\n" + errChain(e))
                    return null
                }
            }
            val mi = MediaItem.fromUri(Uri.fromFile(source))
            val photoUs = (t?.photoMs ?: 3000L) * 1000L
            items.add(
                EditedMediaItem.Builder(mi)
                    .setDurationUs(photoUs)
                    .setFrameRate(30)
                    .setEffects(Effects(emptyList(), effectList))
                    .build()
            )
        }
    }
    val realTotal = maxOf(0L, totalMs - savedMs)

    val sb = EditedMediaItemSequence.Builder()
    for (i in items) sb.addItem(i)
    val videoSeq = sb.build()

    val seqs = ArrayList<EditedMediaItemSequence>()
    seqs.add(videoSeq)

    if (includePip) {
        try {
            for (ov in settings.overlays) {
                if (ov.video.isNotEmpty()) {
                    val pipAudio = buildPipAudioSeq(ov, overlayDir, realTotal)
                    if (pipAudio != null) {
                        seqs.add(pipAudio)
                    }
                }
            }
        } catch (e: Throwable) {
            onDone("PIP audio build failed:\n" + errChain(e))
            return null
        }
    }

    if (musicFile != null && musicFile.exists()) {
        val mi = MediaItem.fromUri(Uri.fromFile(musicFile))
        val audioFx = Effects(listOf<AudioProcessor>(VolumeProcessor(settings.musicVolume)), emptyList())
        val ai = EditedMediaItem.Builder(mi)
            .setRemoveVideo(true)
            .setEffects(audioFx)
            .build()
        val ab = EditedMediaItemSequence.Builder()
        ab.addItem(ai)
        ab.setIsLooping(true)
        seqs.add(ab.build())
    }

    val compBuilder = if (seqs.size > 1) {
        val rest = seqs.subList(1, seqs.size).toTypedArray()
        Composition.Builder(seqs[0], *rest)
    } else {
        Composition.Builder(seqs[0])
    }

    val overlayList: List<TextureOverlay> = try {
        val list = ArrayList<TextureOverlay>()
        // clips ke beech ka transition sabse neeche, taaki text/photo uske upar rahein
        val projectDir = clips.first().first.parentFile?.parentFile
        if (projectDir != null) {
            transitionOverlay(projectDir, width, height)?.let { list.add(it) }
        }
        for (ov in settings.overlays) {
            if (ov.video.isNotEmpty()) {
                if (includePip) {
                    list.addAll(buildPipFrameOverlays(ov, overlayDir, width, height, realTotal))
                }
            } else {
                list.addAll(buildAllOverlays(settings.copy(overlays = listOf(ov)), overlayDir, width, height, realTotal))
            }
        }
        list
    } catch (e: Throwable) {
        onDone("Overlay build failed:\n" + errChain(e))
        return null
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
    bitrate = Math.max(500_000, Math.min(60_000_000, bitrate))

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
                    onDone(
                        "Export failed: " + exportException.errorCodeName + "\n" +
                            errChain(exportException)
                    )
                }
            })
            .build()
        transformer.start(composition, out.absolutePath)
        transformer
    } catch (e: Throwable) {
        onDone("Export could not start:\n" + errChain(e))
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
    var withPip by remember { mutableStateOf(true) }
    var pRes by remember { mutableStateOf(1080) }
    var png by remember { mutableStateOf(false) }
    var savingPhoto by remember { mutableStateOf(false) }
    var photoMessage by remember { mutableStateOf("") }
    var crashText by remember { mutableStateOf("") }
    val hasPip = settings.overlays.any { it.video.isNotEmpty() }

    DisposableEffect(Unit) {
        onDispose { job?.cancel() }
    }

    LaunchedEffect(Unit) {
        CrashLog.install(context)
        crashText = CrashLog.read(context)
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
        val t = startExport2(
            context, clips, settings, musicFile, overlayDir, vRes, quality, totalMs, withPip
        ) { msg ->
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
        if (crashText.isNotEmpty()) {
            Text(
                "Last crash report (send a screenshot of this to Claude):",
                color = Color(0xFFFFB4A9),
                fontSize = 12.sp
            )
            Text(crashText.take(1800), color = Color.White, fontSize = 9.sp)
            Spacer(Modifier.height(6.dp))
            Chip("Clear report", false) {
                CrashLog.clear(context)
                crashText = ""
            }
            Spacer(Modifier.height(10.dp))
        }
        Text(
            "Export video, shape " + settings.canvas +
                (if (musicFile != null) ", with music" else "") +
                (if (settings.overlays.isNotEmpty()) ", with text/stickers/photos/PIP" else ""),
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("2K (1440p)", vRes == 1440) { vRes = 1440 }
            Chip("4K (2160p)", vRes == 2160) { vRes = 2160 }
        }
        Spacer(Modifier.height(6.dp))
        Text("Quality (higher = sharper, bigger file)", color = Theme.sub, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Low", quality == 0) { quality = 0 }
            Chip("Medium", quality == 1) { quality = 1 }
            Chip("High", quality == 2) { quality = 2 }
        }
        if (hasPip) {
            Spacer(Modifier.height(6.dp))
            Text("PIP videos in the export", color = Theme.sub, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("PIP: ON", withPip) { withPip = true }
                Chip("PIP: OFF", !withPip) { withPip = false }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (exporting) {
            Text("Exporting... " + progress + "%   (please stay on this screen)", color = Color.White, fontSize = 14.sp)
        } else {
            GradientButton("Export video") { run() }
        }
        if (message.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(message, color = Color.White, fontSize = if (message.length > 120) 10.sp else 13.sp)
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
