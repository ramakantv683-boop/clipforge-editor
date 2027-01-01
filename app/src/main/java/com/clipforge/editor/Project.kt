package com.clipforge.editor

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

class ClipEdit(
    val startMs: Long,
    val endMs: Long,
    val rotation: Int = 0,
    val fill: Boolean = false,
    val filter: String = "",
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val photoMs: Long = 3000L,
    val crop: String = "",
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f
)

data class Clip(
    val id: String,
    val file: String,
    val startMs: Long,
    val endMs: Long,
    val rotation: Int = 0,
    val fill: Boolean = false,
    val filter: String = "",
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val photoMs: Long = 3000L,
    val volume: Float = 1f,
    val speed: Float = 1f,
    val opacity: Float = 1f,
    val mask: String = "",
    val crop: String = "",
    // canvas par do ungli se: kitna bada, aur kitna khiska (canvas ka hissa)
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val motion: String = "",
    // is clip ke baad wala transition, "number:millisecond"
    val transition: String = ""
)

data class Overlay(
    val id: String,
    val text: String,
    val color: Int,
    val size: Float,
    val x: Float,
    val y: Float,
    val image: String = "",
    val animIn: String = "",
    val animOut: String = "",
    val animLoop: String = "",
    val startMs: Long = 0L,
    val durMs: Long = 0L,
    val animSpeed: Int = 0,
    val rot: Float = 0f,
    val flip: Boolean = false,
    val sx: Float = 1f,
    val sy: Float = 1f,
    val video: String = "",
    val vol: Float = 1f,
    val vOff: Long = 0L,
    val opacity: Float = 1f,
    val mask: String = "",
    val crop: String = "",
    val orig: String = "",
    val font: String = "",
    val fx: Int = 0,
    val color2: Int = -16777216,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val align: Int = 1,
    val motion: String = "",
    val look: String = "",
    // tala: laga ho to layer apni jagah se nahi hilti
    val locked: Boolean = false
)

// timeline ki audio patti: file projectDir/audio ke andar hoti hai
data class AudioClip(
    val id: String,
    val file: String,
    val name: String,
    val startMs: Long,
    val inMs: Long,
    val outMs: Long,
    val srcMs: Long,
    val volume: Float = 1f
) {
    val lenMs: Long
        get() = maxOf(0L, outMs - inMs)
}

data class Settings(
    val canvas: String = "16:9",
    val musicFile: String = "",
    val musicName: String = "",
    val musicVolume: Float = 0.6f,
    val muteOriginal: Boolean = false,
    val overlays: List<Overlay> = emptyList(),
    val bg: String = "",
    val audio: List<AudioClip> = emptyList()
)

class Project(
    val id: String,
    val name: String,
    val dir: File,
    val clips: List<Clip>,
    val settings: Settings = Settings()
) {
    val canvas: String
        get() = settings.canvas

    val clipNames: List<String>
        get() = clips.map { it.file }.distinct()

    fun clipFiles(): List<File> {
        val media = File(dir, "media")
        return clipNames.map { File(media, it) }
    }
}

fun canvasRatio(c: String): Float {
    val parts = c.split(":")
    if (parts.size != 2) return 16f / 9f
    val w = parts[0].toFloatOrNull() ?: return 16f / 9f
    val h = parts[1].toFloatOrNull() ?: return 16f / 9f
    if (w <= 0f || h <= 0f) return 16f / 9f
    return w / h
}

fun canvasSize(canvas: String, shortSide: Int): Pair<Int, Int> {
    val r = canvasRatio(canvas)
    var w: Int
    var h: Int
    if (r >= 1f) {
        h = shortSide
        w = Math.round(shortSide * r)
    } else {
        w = shortSide
        h = Math.round(shortSide / r)
    }
    if (w % 2 == 1) w += 1
    if (h % 2 == 1) h += 1
    return Pair(w, h)
}

fun projectsRoot(context: Context): File {
    val d = File(context.filesDir, "projects")
    d.mkdirs()
    return d
}

fun writeProject(dir: File, name: String, clips: List<Clip>, settings: Settings = Settings()) {
    val o = JSONObject()
    o.put("version", 15)
    o.put("name", name)
    o.put("canvas", settings.canvas)
    o.put("muteOriginal", settings.muteOriginal)
    o.put("bg", settings.bg)
    val m = JSONObject()
    m.put("file", settings.musicFile)
    m.put("name", settings.musicName)
    m.put("volume", settings.musicVolume.toDouble())
    o.put("music", m)
    val ovArr = JSONArray()
    for (ov in settings.overlays) {
        val one = JSONObject()
        one.put("id", ov.id)
        one.put("text", ov.text)
        one.put("color", ov.color)
        one.put("size", ov.size.toDouble())
        one.put("x", ov.x.toDouble())
        one.put("y", ov.y.toDouble())
        one.put("image", ov.image)
        one.put("animIn", ov.animIn)
        one.put("animOut", ov.animOut)
        one.put("animLoop", ov.animLoop)
        one.put("startMs", ov.startMs)
        one.put("durMs", ov.durMs)
        one.put("animSpeed", ov.animSpeed)
        one.put("rot", ov.rot.toDouble())
        one.put("flip", ov.flip)
        one.put("locked", ov.locked)
        one.put("sx", ov.sx.toDouble())
        one.put("sy", ov.sy.toDouble())
        one.put("video", ov.video)
        one.put("vol", ov.vol.toDouble())
        one.put("vOff", ov.vOff)
        one.put("opacity", ov.opacity.toDouble())
        one.put("mask", ov.mask)
        one.put("crop", ov.crop)
        one.put("orig", ov.orig)
        one.put("font", ov.font)
        one.put("fx", ov.fx)
        one.put("color2", ov.color2)
        one.put("bold", ov.bold)
        one.put("italic", ov.italic)
        one.put("align", ov.align)
        one.put("motion", ov.motion)
        one.put("look", ov.look)
        ovArr.put(one)
    }
    o.put("overlays", ovArr)
    val auArr = JSONArray()
    for (a in settings.audio) {
        val one = JSONObject()
        one.put("id", a.id)
        one.put("file", a.file)
        one.put("name", a.name)
        one.put("startMs", a.startMs)
        one.put("inMs", a.inMs)
        one.put("outMs", a.outMs)
        one.put("srcMs", a.srcMs)
        one.put("volume", a.volume.toDouble())
        auArr.put(one)
    }
    o.put("audio", auArr)
    val arr = JSONArray()
    for (c in clips) {
        val one = JSONObject()
        one.put("id", c.id)
        one.put("file", c.file)
        one.put("start", c.startMs)
        one.put("end", c.endMs)
        one.put("rotation", c.rotation)
        one.put("fill", c.fill)
        one.put("filter", c.filter)
        one.put("flipH", c.flipH)
        one.put("flipV", c.flipV)
        one.put("photoMs", c.photoMs)
        one.put("volume", c.volume.toDouble())
        one.put("speed", c.speed.toDouble())
        one.put("opacity", c.opacity.toDouble())
        one.put("mask", c.mask)
        one.put("crop", c.crop)
        one.put("zoom", c.zoom.toDouble())
        one.put("panX", c.panX.toDouble())
        one.put("panY", c.panY.toDouble())
        one.put("motion", c.motion)
        one.put("transition", c.transition)
        arr.put(one)
    }
    o.put("clips", arr)
    val tmp = File(dir, "project.json.part")
    tmp.writeText(o.toString())
    val target = File(dir, "project.json")
    if (target.exists()) target.delete()
    tmp.renameTo(target)
}

fun readProject(dir: File): Project? {
    if (!dir.isDirectory) return null
    val jsonFile = File(dir, "project.json")
    var name = if (dir.name == "project1") "Project 1" else dir.name
    var settings = Settings()
    val clips = ArrayList<Clip>()
    var migrated = false
    var broken = false
    if (jsonFile.exists()) {
        try {
            val o = JSONObject(jsonFile.readText())
            name = o.optString("name", name)
            val mo = o.optJSONObject("music")
            val overlays = ArrayList<Overlay>()
            val oa = o.optJSONArray("overlays")
            if (oa != null) {
                for (i in 0 until oa.length()) {
                    val one = oa.getJSONObject(i)
                    overlays.add(
                        Overlay(
                            id = one.optString("id", UUID.randomUUID().toString()),
                            text = one.optString("text", ""),
                            color = one.optInt("color", -1),
                            size = one.optDouble("size", 0.08).toFloat(),
                            x = one.optDouble("x", 0.3).toFloat(),
                            y = one.optDouble("y", 0.4).toFloat(),
                            image = one.optString("image", ""),
                            animIn = one.optString("animIn", ""),
                            animOut = one.optString("animOut", ""),
                            animLoop = one.optString("animLoop", ""),
                            startMs = one.optLong("startMs", 0L),
                            durMs = one.optLong("durMs", 0L),
                            animSpeed = one.optInt("animSpeed", 0),
                            rot = one.optDouble("rot", 0.0).toFloat(),
                            flip = one.optBoolean("flip", false),
                            locked = one.optBoolean("locked", false),
                            sx = one.optDouble("sx", 1.0).toFloat(),
                            sy = one.optDouble("sy", 1.0).toFloat(),
                            video = one.optString("video", ""),
                            vol = one.optDouble("vol", 1.0).toFloat(),
                            vOff = one.optLong("vOff", 0L),
                            opacity = one.optDouble("opacity", 1.0).toFloat(),
                            mask = one.optString("mask", ""),
                            crop = one.optString("crop", ""),
                            orig = one.optString("orig", ""),
                            font = one.optString("font", ""),
                            fx = one.optInt("fx", 0),
                            color2 = one.optInt("color2", -16777216),
                            bold = one.optBoolean("bold", false),
                            italic = one.optBoolean("italic", false),
                            align = one.optInt("align", 1),
                            motion = one.optString("motion", ""),
                            look = one.optString("look", "")
                        )
                    )
                }
            }
            val audio = ArrayList<AudioClip>()
            val au = o.optJSONArray("audio")
            if (au != null) {
                for (i in 0 until au.length()) {
                    val one = au.getJSONObject(i)
                    audio.add(
                        AudioClip(
                            id = one.optString("id", UUID.randomUUID().toString()),
                            file = one.optString("file", ""),
                            name = one.optString("name", "Audio"),
                            startMs = one.optLong("startMs", 0L),
                            inMs = one.optLong("inMs", 0L),
                            outMs = one.optLong("outMs", 0L),
                            srcMs = one.optLong("srcMs", 0L),
                            volume = one.optDouble("volume", 1.0).toFloat()
                        )
                    )
                }
            }
            settings = Settings(
                canvas = o.optString("canvas", "16:9"),
                musicFile = mo?.optString("file", "") ?: "",
                musicName = mo?.optString("name", "") ?: "",
                musicVolume = (mo?.optDouble("volume", 0.6) ?: 0.6).toFloat(),
                muteOriginal = o.optBoolean("muteOriginal", false),
                overlays = overlays,
                bg = o.optString("bg", ""),
                audio = audio
            )
            val oldEdits = HashMap<String, ClipEdit>()
            val eo = o.optJSONObject("edits")
            if (eo != null) {
                val keys = eo.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val one = eo.optJSONObject(k)
                    if (one != null) {
                        oldEdits[k] = ClipEdit(one.optLong("start", 0L), one.optLong("end", 0L))
                    }
                }
            }
            val arr = o.optJSONArray("clips")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.get(i)
                    if (item is JSONObject) {
                        clips.add(
                            Clip(
                                id = item.optString("id", UUID.randomUUID().toString()),
                                file = item.getString("file"),
                                startMs = item.optLong("start", 0L),
                                endMs = item.optLong("end", 0L),
                                rotation = item.optInt("rotation", 0),
                                fill = item.optBoolean("fill", false),
                                filter = item.optString("filter", ""),
                                flipH = item.optBoolean("flipH", false),
                                flipV = item.optBoolean("flipV", false),
                                photoMs = item.optLong("photoMs", 3000L),
                                volume = item.optDouble("volume", 1.0).toFloat(),
                                speed = item.optDouble("speed", 1.0).toFloat(),
                                opacity = item.optDouble("opacity", 1.0).toFloat(),
                                mask = item.optString("mask", ""),
                                crop = item.optString("crop", ""),
                                zoom = item.optDouble("zoom", 1.0).toFloat(),
                                panX = item.optDouble("panX", 0.0).toFloat(),
                                panY = item.optDouble("panY", 0.0).toFloat(),
                                motion = item.optString("motion", ""),
                                transition = item.optString("transition", "")
                            )
                        )
                    } else {
                        val fname = item.toString()
                        val old = oldEdits[fname]
                        clips.add(
                            Clip(
                                id = UUID.randomUUID().toString(),
                                file = fname,
                                startMs = old?.startMs ?: 0L,
                                endMs = old?.endMs ?: 0L
                            )
                        )
                        migrated = true
                    }
                }
            }
        } catch (e: Exception) {
            broken = true
            clips.clear()
        }
    }
    val media = File(dir, "media")
    val onDisk = media.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") } ?: emptyList()
    val valid = ArrayList<Clip>()
    for (c in clips) {
        if (File(media, c.file).exists()) valid.add(c)
    }
    if (!jsonFile.exists() || broken) {
        for (f in onDisk.sortedBy { it.lastModified() }) {
            valid.add(Clip(id = UUID.randomUUID().toString(), file = f.name, startMs = 0L, endMs = 0L))
        }
        if (valid.isEmpty()) return null
        writeProject(dir, name, valid, settings)
    } else if (migrated) {
        writeProject(dir, name, valid, settings)
    }
    return Project(dir.name, name, dir, valid, settings)
}

fun loadClips(dir: File): List<Clip> {
    return readProject(dir)?.clips ?: emptyList()
}

fun loadSettings(dir: File): Settings {
    return readProject(dir)?.settings ?: Settings()
}

fun saveSettings(dir: File, clips: List<Clip>, settings: Settings) {
    val p = readProject(dir) ?: return
    writeProject(dir, p.name, clips, settings)
}

fun listProjects(context: Context): List<Project> {
    val dirs = projectsRoot(context).listFiles()?.filter { it.isDirectory } ?: emptyList()
    return dirs.mapNotNull { readProject(it) }
        .sortedByDescending { File(it.dir, "project.json").lastModified() }
}

fun createProject(context: Context): Project {
    val id = "p" + System.currentTimeMillis()
    val dir = File(projectsRoot(context), id)
    File(dir, "media").mkdirs()
    val stamp = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date())
    val name = "Project " + stamp
    writeProject(dir, name, emptyList(), Settings())
    return Project(id, name, dir, emptyList(), Settings())
}

fun deleteProject(p: Project) {
    p.dir.deleteRecursively()
}

fun copyToProject(context: Context, p: Project, uri: Uri): File? {
    val resolver = context.contentResolver
    val mime = resolver.getType(uri)
    val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
    val media = File(p.dir, "media")
    media.mkdirs()
    val out = File(media, UUID.randomUUID().toString() + "." + ext)
    return try {
        resolver.openInputStream(uri)?.use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        }
        if (out.exists() && out.length() > 0) out else null
    } catch (e: Exception) {
        null
    }
}

fun copyAudio(context: Context, projectDir: File, uri: Uri): Pair<String, String>? {
    return try {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri)
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "m4a"
        var display = "Music"
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                display = c.getString(0) ?: display
            }
        }
        val dir = File(projectDir, "audio")
        dir.mkdirs()
        val out = File(dir, UUID.randomUUID().toString() + "." + ext)
        resolver.openInputStream(uri)?.use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        }
        if (out.exists() && out.length() > 0) Pair(out.name, display) else null
    } catch (e: Exception) {
        null
    }
}

fun copyOverlayImage(context: Context, projectDir: File, uri: Uri): String? {
    return try {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri)
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "jpg"
        val dir = File(projectDir, "overlays")
        dir.mkdirs()
        val out = File(dir, UUID.randomUUID().toString() + "." + ext)
        resolver.openInputStream(uri)?.use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        }
        if (out.exists() && out.length() > 0) out.name else null
    } catch (e: Exception) {
        null
    }
}

fun addClip(p: Project, fileName: String) {
    if (p.clips.any { it.file == fileName }) return
    val list = ArrayList<Clip>(p.clips)
    list.add(Clip(id = UUID.randomUUID().toString(), file = fileName, startMs = 0L, endMs = 0L))
    writeProject(p.dir, p.name, list, p.settings)
}
