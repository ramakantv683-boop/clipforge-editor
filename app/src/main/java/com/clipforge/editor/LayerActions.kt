package com.clipforge.editor

import java.io.File
import java.util.UUID

// Text panel ke Duplicate / Copy button yahan se kaam karte hain
var textLayerAction: ((String) -> Unit)? = null

// Main bar: clip ki copy uske theek peeche
fun duplicateClip(clips: List<Clip>, index: Int): List<Clip> {
    val c = clips.getOrNull(index) ?: return clips
    val list = ArrayList<Clip>(clips)
    list.add(index + 1, c.copy(id = UUID.randomUUID().toString()))
    return list
}

// PIP / text: copy hamesha original ke PEECHE.
// Jagah na ho to original aadha, copy baaki aadhe me.
// Return: nayi list aur copy ki id (null = bahut chhoti layer)
fun duplicateBehind(list: List<Overlay>, id: String, totalMs: Long): Pair<List<Overlay>, String>? {
    val index = list.indexOfFirst { it.id == id }
    if (index < 0) return null
    val o = list[index]
    val newId = UUID.randomUUID().toString()
    val dur = if (o.durMs > 0L) o.durMs else maxOf(500L, totalMs - o.startMs)
    val end = o.startMs + dur
    val room = totalMs - end
    val out = ArrayList<Overlay>(list)
    if (room >= 500L) {
        out.add(index + 1, o.copy(id = newId, startMs = end, durMs = minOf(dur, room)))
    } else {
        val half = dur / 2L
        if (half < 500L) return null
        out[index] = o.copy(durMs = half)
        out.add(index + 1, o.copy(id = newId, startMs = o.startMs + half, durMs = dur - half))
    }
    return out to newId
}

// PIP / text: usi samay par upar ki layer
fun copyLayer(o: Overlay): Overlay =
    o.copy(
        id = UUID.randomUUID().toString(),
        x = o.x + 0.06f,
        y = o.y + 0.06f
    )

// Purana naam, taaki agla step hone tak build na toote
fun duplicateLayer(o: Overlay, totalMs: Long): Overlay {
    val result = duplicateBehind(listOf(o), o.id, totalMs) ?: return copyLayer(o)
    return result.first.last()
}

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
        // photo kati hui ho to PIP ke liye kati hui file banao
        val baked = if (!video && clip.crop.isNotEmpty()) bakeCrop(folder, name, clip.crop) else null
        Overlay(
            id = UUID.randomUUID().toString(),
            text = "",
            color = -1,
            size = 0.5f,
            x = 0.25f,
            y = 0.25f,
            image = baked ?: name,
            orig = if (baked != null) name else "",
            crop = if (video || baked != null) clip.crop else "",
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
