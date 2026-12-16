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

class ClipEdit(val startMs: Long, val endMs: Long)

class Project(
    val id: String,
    val name: String,
    val dir: File,
    val clipNames: List<String>,
    val edits: Map<String, ClipEdit> = emptyMap()
) {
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

fun writeProject(
    dir: File,
    name: String,
    clips: List<String>,
    edits: Map<String, ClipEdit> = emptyMap()
) {
    val o = JSONObject()
    o.put("version", 2)
    o.put("name", name)
    val arr = JSONArray()
    for (c in clips) arr.put(c)
    o.put("clips", arr)
    val eo = JSONObject()
    for ((k, v) in edits) {
        val one = JSONObject()
        one.put("start", v.startMs)
        one.put("end", v.endMs)
        eo.put(k, one)
    }
    o.put("edits", eo)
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
    val ordered = ArrayList<String>()
    val edits = HashMap<String, ClipEdit>()
    if (jsonFile.exists()) {
        try {
            val o = JSONObject(jsonFile.readText())
            name = o.optString("name", name)
            val arr = o.optJSONArray("clips")
            if (arr != null) {
                for (i in 0 until arr.length()) ordered.add(arr.getString(i))
            }
            val eo = o.optJSONObject("edits")
            if (eo != null) {
                val keys = eo.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val one = eo.optJSONObject(k)
                    if (one != null) {
                        edits[k] = ClipEdit(one.optLong("start", 0L), one.optLong("end", 0L))
                    }
                }
            }
        } catch (e: Exception) {
        }
    }
    val media = File(dir, "media")
    val onDisk = media.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") } ?: emptyList()
    val result = ArrayList<String>()
    for (n in ordered) {
        if (onDisk.any { it.name == n } && !result.contains(n)) result.add(n)
    }
    for (f in onDisk.sortedBy { it.lastModified() }) {
        if (!result.contains(f.name)) result.add(f.name)
    }
    if (!jsonFile.exists()) {
        if (result.isEmpty()) return null
        writeProject(dir, name, result, edits)
    }
    return Project(dir.name, name, dir, result, edits)
}

fun loadEdits(dir: File): Map<String, ClipEdit> {
    return readProject(dir)?.edits ?: emptyMap()
}

fun saveEdits(dir: File, edits: Map<String, ClipEdit>) {
    val p = readProject(dir) ?: return
    writeProject(dir, p.name, p.clipNames, edits)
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
    val list = ArrayList<String>(p.clipNames)
    if (!list.contains(fileName)) list.add(fileName)
    writeProject(p.dir, p.name, list, p.edits)
}
