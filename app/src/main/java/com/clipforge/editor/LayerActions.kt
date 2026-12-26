package com.clipforge.editor

import java.io.File
import java.util.UUID

// Main bar: clip ki copy uske theek peeche
fun duplicateClip(clips: List<Clip>, index: Int): List<Clip> {
    val c = clips.getOrNull(index) ?: return clips
    val list = ArrayList<Clip>(clips)
    list.add(index + 1, c.copy(id = UUID.randomUUID().toString()))
    return list
}

// PIP: copy uske baad; jagah na ho to thoda hata kar upar
fun duplicateLayer(o: Overlay, totalMs: Long): Overlay {
    val id = UUID.randomUUID().toString()
    val dur = if (o.durMs > 0L) o.durMs else maxOf(500L, totalMs - o.startMs)
    val next = o.startMs + dur
    return if (next + 500L <= totalMs) {
        o.copy(id = id, startMs = next, durMs = minOf(dur, totalMs - next))
    } else {
        copyLayer(o).copy(id = id)
    }
}

// PIP: usi samay par upar ki layer
fun copyLayer(o: Overlay): Overlay =
    o.copy(
        id = UUID.randomUUID().toString(),
        x = o.x + 0.06f,
        y = o.y + 0.06f
    )

// Main bar ki clip ko upar ki layer (PIP) banata hai
fun clipToLayer(projectDir: File, clip: Clip, startMs: Long, lenMs: Long): Overlay? {
    return try {
        val source = File(File(projectDir, "media"), clip.file)
        if (!source.exists()) return null
        val folder = File(projectDir, "overlays")
        folder.mkdirs()
        val name = UUID.randomUUID().toString() + "." + source.extension
        source.copyTo(File(folder, name))
        val video = isVideoFile(source)
        Overlay(
            id = UUID.randomUUID().toString(),
            text = "",
            color = -1,
            size = 0.5f,
            x = 0.25f,
            y = 0.25f,
            image = name,
            startMs = startMs,
            durMs = lenMs,
            video = if (video) name else "",
            vol = clip.volume,
            vOff = if (video) clip.startMs else 0L,
            opacity = clip.opacity,
            mask = clip.mask
        )
    } catch (e: Exception) {
        null
    }
}
