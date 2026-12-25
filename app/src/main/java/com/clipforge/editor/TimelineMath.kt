package com.clipforge.editor

import android.media.MediaMetadataRetriever
import java.io.File

class TlItem(
    val clip: Clip,
    val index: Int,
    val isVideo: Boolean,
    val fullMs: Long,
    val lenMs: Long,
    val startAtMs: Long
) {
    val endAtMs: Long
        get() = startAtMs + lenMs
}

fun tlVideoFullMs(file: File): Long {
    return try {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(file.absolutePath)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            r.release()
        }
    } catch (e: Exception) {
        0L
    }
}

fun tlLoadDurations(mediaFolder: File?, clips: List<Clip>): Map<String, Long> {
    val m = HashMap<String, Long>()
    if (mediaFolder == null) return m
    for (c in clips) {
        if (m.containsKey(c.file)) continue
        val f = File(mediaFolder, c.file)
        if (isVideoFile(f)) {
            m[c.file] = tlVideoFullMs(f)
        }
    }
    return m
}

fun tlBuild(clips: List<Clip>, durations: Map<String, Long>): List<TlItem> {
    val out = ArrayList<TlItem>()
    var at = 0L
    var i = 0
    for (c in clips) {
        val isVideo = durations.containsKey(c.file)
        val full = if (isVideo) (durations[c.file] ?: 0L) else c.photoMs
        val rawLen = if (isVideo) {
            val e = if (c.endMs > 0) c.endMs else full
            ((e - c.startMs) / c.speed.coerceIn(0.25f, 4f)).toLong()
        } else {
            c.photoMs
        }
        val len = maxOf(500L, rawLen)
        out.add(TlItem(c, i, isVideo, full, len, at))
        at += len
        i += 1
    }
    return out
}

fun tlTotalMs(items: List<TlItem>): Long {
    val last = items.lastOrNull() ?: return 0L
    return last.endAtMs
}

fun tlIndexAt(items: List<TlItem>, tMs: Long): Int {
    if (items.isEmpty()) return 0
    for (it in items) {
        if (tMs < it.endAtMs) return it.index
    }
    return items.last().index
}
