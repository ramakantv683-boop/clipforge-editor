package com.clipforge.editor

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

class DriveItem(val id: String, val size: Long, val md5: String)

class UnusedInfo(val files: List<File>, val bytes: Long)

class BackupFileInfo(val name: String, val size: Long, val id: String)

fun md5Of(file: File): String {
    val md = MessageDigest.getInstance("MD5")
    file.inputStream().use { input ->
        val buf = ByteArray(8192)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

fun sameFile(item: DriveItem?, f: File): Boolean {
    if (item == null || item.size != f.length()) return false
    if (f.name.endsWith(".json")) return item.md5 == md5Of(f)
    return true
}

fun driveList(token: String): Map<String, DriveItem> {
    val result = HashMap<String, DriveItem>()
    var page: String? = null
    do {
        var u = "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&pageSize=1000&fields=nextPageToken,files(id,name,size,md5Checksum)"
        if (page != null) u += "&pageToken=" + page
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 30000
        c.readTimeout = 60000
        c.setRequestProperty("Authorization", "Bearer " + token)
        if (c.responseCode !in 200..299) {
            throw Exception("Drive list error " + c.responseCode)
        }
        val json = JSONObject(c.inputStream.bufferedReader().readText())
        val arr = json.optJSONArray("files")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val sz = o.optString("size", "0").toLongOrNull() ?: 0L
                result[o.getString("name")] = DriveItem(
                    o.getString("id"),
                    sz,
                    o.optString("md5Checksum", "")
                )
            }
        }
        page = if (json.has("nextPageToken")) json.getString("nextPageToken") else null
    } while (page != null)
    return result
}

fun listDriveBackups(token: String): List<BackupFileInfo> {
    val map = driveList(token)
    return map.entries
        .map { BackupFileInfo(it.key, it.value.size, it.value.id) }
        .sortedBy { it.name }
}

fun driveDelete(token: String, id: String) {
    val c = URL("https://www.googleapis.com/drive/v3/files/" + id).openConnection() as HttpURLConnection
    c.requestMethod = "DELETE"
    c.connectTimeout = 30000
    c.readTimeout = 60000
    c.setRequestProperty("Authorization", "Bearer " + token)
    val code = c.responseCode
    if (code !in 200..299 && code != 404) {
        throw Exception("Drive delete error " + code)
    }
}

fun driveUploadFile(token: String, name: String, file: File): String? {
    try {
        val startConn = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable")
            .openConnection() as HttpURLConnection
        startConn.requestMethod = "POST"
        startConn.connectTimeout = 30000
        startConn.readTimeout = 60000
        startConn.setRequestProperty("Authorization", "Bearer " + token)
        startConn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        startConn.setRequestProperty("X-Upload-Content-Type", "application/octet-stream")
        startConn.setRequestProperty("X-Upload-Content-Length", file.length().toString())
        startConn.doOutput = true
        val meta = JSONObject()
        meta.put("name", name)
        meta.put("parents", JSONArray().put("appDataFolder"))
        startConn.outputStream.use { it.write(meta.toString().toByteArray()) }
        if (startConn.responseCode !in 200..299) {
            return "could not start upload (" + startConn.responseCode + ")"
        }
        val session = startConn.getHeaderField("Location") ?: return "no upload address from Drive"

        val put = URL(session).openConnection() as HttpURLConnection
        put.requestMethod = "PUT"
        put.connectTimeout = 30000
        put.readTimeout = 300000
        put.doOutput = true
        put.setFixedLengthStreamingMode(file.length())
        put.setRequestProperty("Content-Type", "application/octet-stream")
        file.inputStream().use { input ->
            put.outputStream.use { output -> input.copyTo(output) }
        }
        return if (put.responseCode in 200..299) null else "upload failed (" + put.responseCode + ")"
    } catch (e: Exception) {
        return e.message ?: "unknown error"
    }
}

fun keepSet(dir: File): Set<String>? {
    val jf = File(dir, "project.json")
    if (!jf.exists()) return null
    return try {
        val o = JSONObject(jf.readText())
        val s = HashSet<String>()
        s.add("project.json")
        val arr = o.optJSONArray("clips")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val item = arr.get(i)
                if (item is JSONObject) {
                    s.add("media/" + item.optString("file", ""))
                } else {
                    s.add("media/" + item.toString())
                }
            }
        }
        val m = o.optJSONObject("music")
        val mf = m?.optString("file", "") ?: ""
        if (mf.isNotEmpty()) s.add("audio/" + mf)
        val oa = o.optJSONArray("overlays")
        if (oa != null) {
            for (i in 0 until oa.length()) {
                val one = oa.getJSONObject(i)
                for (field in listOf("image", "video", "orig")) {
                    val name = one.optString(field, "")
                    if (name.isNotEmpty()) s.add("overlays/" + name)
                }
            }
        }
        val au = o.optJSONArray("audio")
        if (au != null) {
            for (i in 0 until au.length()) {
                val name = au.getJSONObject(i).optString("file", "")
                if (name.isNotEmpty()) s.add("audio/" + name)
            }
        }
        s
    } catch (e: Exception) {
        null
    }
}

// Drive backup mein music / audio nahi jata, baki sab jata hai
fun backupSet(dir: File): Set<String>? {
    return keepSet(dir)?.filterNot { it.startsWith("audio/") }?.toSet()
}

// backup wali project.json: usme se gaane ki jankari hata di jati hai
private fun backupJson(context: Context, dir: File): File {
    val o = JSONObject(File(dir, "project.json").readText())
    o.put("audio", JSONArray())
    val m = o.optJSONObject("music")
    if (m != null) {
        m.put("file", "")
        m.put("name", "")
    }
    val temp = File(context.cacheDir, "backup_" + dir.name + ".json")
    temp.writeText(o.toString())
    return temp
}

fun relName(dir: File, f: File): String {
    return f.relativeTo(dir).path.replace(File.separatorChar, '/')
}

fun projectKeptFiles(dir: File): List<File> {
    val keep = backupSet(dir) ?: return emptyList()
    val out = ArrayList<File>()
    for (rel in keep) {
        val f = File(dir, rel)
        if (f.isFile) out.add(f)
    }
    return out
}

fun keptFiles(context: Context): List<File> {
    val result = ArrayList<File>()
    val dirs = projectsRoot(context).listFiles()?.filter { it.isDirectory } ?: emptyList()
    for (d in dirs) {
        result.addAll(projectKeptFiles(d))
    }
    return result
}

fun findUnused(context: Context): UnusedInfo {
    val list = ArrayList<File>()
    var bytes = 0L
    val dirs = projectsRoot(context).listFiles()?.filter { it.isDirectory } ?: emptyList()
    for (d in dirs) {
        val keep = keepSet(d) ?: continue
        for (f in d.walkTopDown()) {
            if (!f.isFile) continue
            if (!keep.contains(relName(d, f))) {
                list.add(f)
                bytes += f.length()
            }
        }
    }
    return UnusedInfo(list, bytes)
}

fun deleteUnused(context: Context): Int {
    val info = findUnused(context)
    var n = 0
    for (f in info.files) {
        if (f.delete()) n++
    }
    return n
}

fun driveCleanup(context: Context, token: String, onProgress: (String) -> Unit): String {
    try {
        val items = driveList(token)
        val dirs = projectsRoot(context).listFiles()?.filter { it.isDirectory } ?: emptyList()
        var removed = 0
        for (d in dirs) {
            val keep = backupSet(d) ?: continue
            val prefix = "projects/" + d.name + "/"
            for (entry in items.entries) {
                val name = entry.key
                if (!name.startsWith(prefix)) continue
                val rel = name.substring(prefix.length)
                if (!keep.contains(rel)) {
                    onProgress("Removing unused files from Google Drive...")
                    driveDelete(token, entry.value.id)
                    removed++
                }
            }
        }
        return "Drive cleanup done: " + removed + " unused file(s) removed. Projects you deleted from this phone were not touched."
    } catch (e: Exception) {
        return "Drive cleanup failed: " + e.message
    }
}

fun backupProject(context: Context, project: Project, token: String, onProgress: (String) -> Unit): String {
    try {
        val files = projectKeptFiles(project.dir)
        if (files.isEmpty()) return "Nothing to back up for " + project.name
        val existing = driveList(token)
        var done = 0
        for (f in files) {
            val name = f.relativeTo(context.filesDir).path.replace(File.separatorChar, '/')
            val send = if (f.name == "project.json") backupJson(context, project.dir) else f
            val ex = existing[name]
            if (sameFile(ex, send)) continue
            onProgress("Uploading " + project.name + " (" + (done + 1) + ")...")
            if (ex != null) driveDelete(token, ex.id)
            val err = driveUploadFile(token, name, send)
            if (err != null) return "Backup stopped: " + err
            done++
        }
        // is video ka pehle gaya hua music Drive se hata do
        val audioPrefix = project.dir.relativeTo(context.filesDir).path.replace(File.separatorChar, '/') + "/audio/"
        for (entry in existing.entries) {
            if (entry.key.startsWith(audioPrefix)) driveDelete(token, entry.value.id)
        }
        return "Synced ✓ (" + done + " file(s))"
    } catch (e: Exception) {
        return "Backup failed: " + e.message
    }
}

fun backupAll(context: Context, token: String, onProgress: (String) -> Unit): String {
    try {
        val all = keptFiles(context)
        if (all.isEmpty()) return "Nothing to back up yet. Import media first."

        val existing = driveList(token)
        var done = 0
        var skipped = 0
        for (f in all) {
            val name = f.relativeTo(context.filesDir).path.replace(File.separatorChar, '/')
            val ex = existing[name]
            if (sameFile(ex, f)) {
                skipped++
                continue
            }
            onProgress("Uploading " + (done + skipped + 1) + " of " + all.size + "...")
            if (ex != null) driveDelete(token, ex.id)
            val err = driveUploadFile(token, name, f)
            if (err != null) return "Backup stopped: " + err
            done++
        }

        onProgress("Verifying backup in Google Drive...")
        val after = driveList(token)
        var ok = 0
        for (f in all) {
            val name = f.relativeTo(context.filesDir).path.replace(File.separatorChar, '/')
            if (sameFile(after[name], f)) ok++
        }
        return if (ok == all.size) {
            "Backup verified: all " + ok + " file(s) you added are in Google Drive. New uploads: " + done
        } else {
            "Backup incomplete: only " + ok + " of " + all.size + " file(s) verified in Drive."
        }
    } catch (e: Exception) {
        return "Backup failed: " + e.message
    }
}

fun downloadFromDrive(token: String, item: DriveItem, target: File): String? {
    try {
        target.parentFile?.mkdirs()
        val c = URL("https://www.googleapis.com/drive/v3/files/" + item.id + "?alt=media")
            .openConnection() as HttpURLConnection
        c.connectTimeout = 30000
        c.readTimeout = 300000
        c.setRequestProperty("Authorization", "Bearer " + token)
        if (c.responseCode !in 200..299) {
            return "download error " + c.responseCode
        }
        val tmp = File(target.path + ".part")
        c.inputStream.use { input ->
            tmp.outputStream().use { output -> input.copyTo(output) }
        }
        if (tmp.length() != item.size) {
            tmp.delete()
            return "a file came back with the wrong size"
        }
        if (target.exists()) target.delete()
        tmp.renameTo(target)
        return null
    } catch (e: Exception) {
        return e.message ?: "unknown error"
    }
}

fun restoreAll(context: Context, token: String, onProgress: (String) -> Unit): String {
    try {
        val items = driveList(token)
        val jsonNames = items.keys.filter { it.startsWith("projects/") && it.endsWith("/project.json") }
        if (jsonNames.isEmpty()) return "No backup found in Google Drive."

        val projectsRootDir = File(context.filesDir, "projects").canonicalFile
        var got = 0
        var had = 0

        for (name in jsonNames) {
            val item = items[name] ?: continue
            val target = File(context.filesDir, name).canonicalFile
            if (!target.path.startsWith(projectsRootDir.path + File.separator)) continue
            if (target.exists()) {
                had++
                continue
            }
            onProgress("Restoring project settings...")
            val err = downloadFromDrive(token, item, target)
            if (err != null) return "Restore stopped: " + err
            got++
        }

        for (name in jsonNames) {
            val dir = File(context.filesDir, name).canonicalFile.parentFile ?: continue
            if (!dir.path.startsWith(projectsRootDir.path + File.separator)) continue
            val keep = keepSet(dir) ?: continue
            val prefix = "projects/" + dir.name + "/"
            for (rel in keep) {
                if (rel == "project.json") continue
                val item = items[prefix + rel] ?: continue
                val target = File(dir, rel).canonicalFile
                if (!target.path.startsWith(projectsRootDir.path + File.separator)) continue
                if (target.exists() && target.length() == item.size) {
                    had++
                    continue
                }
                onProgress("Restoring your files... (" + (got + had) + ")")
                val err = downloadFromDrive(token, item, target)
                if (err != null) return "Restore stopped: " + err
                got++
            }
        }
        return "Restore complete: " + got + " restored, " + had + " already on this phone."
    } catch (e: Exception) {
        return "Restore failed: " + e.message
    }
}
