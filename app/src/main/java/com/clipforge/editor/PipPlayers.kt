package com.clipforge.editor

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import java.io.File
import kotlinx.coroutines.delay

class PipPlayers(private val context: Context) {
    private val map = HashMap<String, ExoPlayer>()
    private val paths = HashMap<String, String>()
    private val ratios = HashMap<String, Float>()

    fun get(ov: Overlay, overlayDir: File): ExoPlayer {
        val path = File(overlayDir, ov.video).absolutePath
        val old = map[ov.id]
        if (old != null && paths[ov.id] == path) return old
        old?.release()
        val p = ExoPlayer.Builder(context).build()
        p.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
        p.prepare()
        p.playWhenReady = false
        map[ov.id] = p
        paths[ov.id] = path
        return p
    }

    fun peek(id: String): ExoPlayer? {
        return map[id]
    }

    fun ratioOf(overlayDir: File, name: String): Float {
        val cached = ratios[name]
        if (cached != null) return cached
        var r = 16f / 9f
        try {
            val m = MediaMetadataRetriever()
            try {
                m.setDataSource(File(overlayDir, name).absolutePath)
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
        ratios[name] = r
        return r
    }

    fun prune(alive: Set<String>) {
        val gone = ArrayList<String>()
        for (id in map.keys) {
            if (!alive.contains(id)) gone.add(id)
        }
        for (id in gone) {
            map[id]?.release()
            map.remove(id)
            paths.remove(id)
        }
    }

    fun releaseAll() {
        for (p in map.values) {
            p.release()
        }
        map.clear()
        paths.clear()
    }
}

@Composable
fun PipSync(
    pips: PipPlayers,
    overlays: List<Overlay>,
    playMs: Long,
    playingAll: Boolean
) {
    val ovS = rememberUpdatedState(overlays)
    val playMsS = rememberUpdatedState(playMs)
    val playingS = rememberUpdatedState(playingAll)
    LaunchedEffect(Unit) {
        while (true) {
            val alive = HashSet<String>()
            val t = playMsS.value
            for (ov in ovS.value) {
                if (ov.video.isEmpty()) continue
                alive.add(ov.id)
                val p = pips.peek(ov.id) ?: continue
                p.volume = ov.vol.coerceIn(0f, 1f)
                val end = if (ov.durMs > 0L) ov.startMs + ov.durMs else Long.MAX_VALUE
                val inWin = t >= ov.startMs && t < end
                val want = ov.vOff + (t - ov.startMs)
                if (inWin && playingS.value) {
                    if (Math.abs(p.currentPosition - want) > 500L) {
                        p.seekTo(want)
                    }
                    if (!p.playWhenReady) {
                        p.playWhenReady = true
                    }
                } else {
                    if (p.playWhenReady) {
                        p.playWhenReady = false
                    }
                    if (inWin && Math.abs(p.currentPosition - want) > 120L) {
                        p.seekTo(want)
                    }
                }
            }
            pips.prune(alive)
            delay(60)
        }
    }
}
