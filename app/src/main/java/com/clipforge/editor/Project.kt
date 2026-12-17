package com.clipforge.editor

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

class ClipEdit(val startMs: Long, val endMs: Long, val rotation: Int = 0)

class Clip(
    val id: String,
    val file: String,
    val startMs: Long,
    val endMs: Long,
    val rotation: Int = 0
)

class Project(
    val id: String,
    val name: String,
    val dir: File,
    val clips: List<Clip>
) {
    val clipNames: List<String>
        get() = clips.map { it.file }.distinct()

    fun clipFiles(): List<File> {
        val media = File(dir, "media")
        return clipNames.map { File(media, it) }
    }
}

fun projectsRoot(context: Context): File {
    val d = File(context.filesDir, "projects")
    d.mkdirs()
    return d
}

fun writeProject(dir: File, name: String, clips: List<Clip>) {
    val o = JSONObject()
    o.put("version", 4)
    o.put("name", name)
    val arr = JSONArray()
    for (c in clips) {
        val one = JSONObject()
        one.put("id", c.id)
        one.put("file", c.file)
        one.put("start", c.startMs)
        one.put("end", c.endMs)
        one.put("rotation", c.rotation)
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
    val clips = ArrayList<Clip>()
    var migrated = false
    var broken = false
    if (jsonFile.exists()) {
        try {
            val o = JSONObject(jsonFile.readText())
            name = o.optString("name", name)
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
                                item.optString("id", UUID.randomUUID().toString()),
                                item.getString("file"),
                                item.optLong("start", 0L),
                                item.optLong("end", 0L),
                                item.optInt("rotation", 0)
                            )
                        )
                    } else {
                        val fname = item.toString()
                        val old = oldEdits[fname]
                        clips.add(
                            Clip(
                                UUID.randomUUID().toString(),
                                fname,
                                old?.startMs ?: 0L,
                                old?.endMs ?: 0L,
                                0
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
            valid.add(Clip(UUID.randomUUID().toString(), f.name, 0L, 0L, 0))
        }
        if (valid.isEmpty()) return null
        writeProject(dir, name, valid)
    } else if (migrated) {
        writeProject(dir, name, valid)
    }
    return Project(dir.name, name, dir, valid)
}

fun loadClips(dir: File): List<Clip> {
    return readProject(dir)?.clips ?: emptyList()
}

fun saveClips(dir: File, clips: List<Clip>) {
    val p = readProject(dir) ?: return
    writeProject(dir, p.name, clips)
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
    writeProject(dir, name, emptyList())
    return Project(id, name, dir, emptyList())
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

fun addClip(p: Project, fileName: String) {
    if (p.clips.any { it.file == fileName }) return
    val list = ArrayList<Clip>(p.clips)
    list.add(Clip(UUID.randomUUID().toString(), fileName, 0L, 0L, 0))
    writeProject(p.dir, p.name, list)
}
