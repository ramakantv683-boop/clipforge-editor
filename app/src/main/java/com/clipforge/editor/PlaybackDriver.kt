package com.clipforge.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay

@Composable
fun PlaybackDriver(
    exo: ExoPlayer,
    musicPlayer: ExoPlayer,
    playingAll: Boolean,
    items: List<TlItem>,
    cur: Clip?,
    playMs: Long,
    loadedId: Array<String?>,
    pendingSeek: LongArray,
    hasMusic: Boolean,
    settings: Settings,
    onDur: (Long) -> Unit,
    onPlayMs: (Long) -> Unit,
    onGoTo: (Int) -> Unit,
    onStop: () -> Unit
) {
    val playingS = rememberUpdatedState(playingAll)
    val itemsS = rememberUpdatedState(items)
    val curS = rememberUpdatedState(cur)
    val playMsS = rememberUpdatedState(playMs)
    val durCb = rememberUpdatedState(onDur)
    val playMsCb = rememberUpdatedState(onPlayMs)
    val goCb = rememberUpdatedState(onGoTo)
    val stopCb = rememberUpdatedState(onStop)

    LaunchedEffect(settings.musicVolume, settings.muteOriginal) {
        musicPlayer.volume = settings.musicVolume
        exo.volume = if (settings.muteOriginal) 0f else (curS.value?.volume ?: 1f)
    }

    LaunchedEffect(cur?.id, cur?.speed, playingAll) {
        exo.setPlaybackSpeed((cur?.speed ?: 1f).coerceIn(0.25f, 4f))
    }

    LaunchedEffect(playingAll, hasMusic) {
        if (playingAll && hasMusic) {
            val md = musicPlayer.duration
            if (md > 0) musicPlayer.seekTo(playMsS.value % md)
            musicPlayer.play()
        } else {
            musicPlayer.pause()
        }
    }

    LaunchedEffect(Unit) {
        var last = System.nanoTime()
        var accId: String? = null
        var acc = 0L
        while (true) {
            val now = System.nanoTime()
            val dt = minOf(200L, (now - last) / 1000000L)
            last = now
            val pos = exo.currentPosition
            val dur = if (exo.duration > 0) exo.duration else 0L
            durCb.value(dur)
            val c = curS.value
            val list = itemsS.value
            if (playingS.value && c != null && loadedId[0] == c.id) {
                val item = list.firstOrNull { x -> x.clip.id == c.id }
                if (item != null) {
                    var finished = false
                    if (item.isVideo) {
                        accId = null
                        val endMs = if (c.endMs > 0) c.endMs else dur
                        if (exo.isPlaying) {
                            val speed = c.speed.coerceIn(0.25f, 4f)
                            val t = item.startAtMs + ((pos - c.startMs) / speed).toLong()
                            playMsCb.value(t.coerceIn(item.startAtMs, item.endAtMs))
                            if (endMs > 0 && pos >= endMs) finished = true
                        } else if (exo.playbackState == Player.STATE_ENDED && exo.currentMediaItem != null) {
                            finished = true
                        }
                    } else {
                        if (accId != c.id) {
                            accId = c.id
                            acc = maxOf(0L, playMsS.value - item.startAtMs)
                        }
                        acc += dt
                        playMsCb.value(minOf(item.endAtMs, item.startAtMs + acc))
                        if (acc >= item.lenMs) finished = true
                    }
                    if (finished) {
                        accId = null
                        loadedId[0] = null
                        val next = list.getOrNull(item.index + 1)
                        exo.pause()
                        if (next == null) {
                            playMsCb.value(item.endAtMs)
                            stopCb.value()
                        } else {
                            playMsCb.value(next.startAtMs)
                            pendingSeek[0] = if (next.isVideo) next.clip.startMs else -1L
                            goCb.value(next.index)
                        }
                    }
                }
            } else {
                accId = null
            }
            delay(40)
        }
    }
}
