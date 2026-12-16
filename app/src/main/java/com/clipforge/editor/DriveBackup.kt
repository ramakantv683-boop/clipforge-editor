package com.clipforge.editor

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

class DriveItem(val id: String, val size: Long, val md5: String)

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

fun backupAll(context: Context, token: String, onProgress: (String) -> Unit): String {
    try {
        val root = File(context.filesDir, "projects")
        val all = root.walkTopDown()
            .filter { it.isFile && !it.name.endsWith(".part") }
            .toList()
        if (all.isEmpty()) return "Nothing to back up yet. Import media first."

        val existing = driveList(token)
        var done = 0
        var skipped = 0
        for (f in all) {
            val name = f.relativeTo(context.filesDir).path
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
            val name = f.relativeTo(context.filesDir).path
            if (sameFile(after[name], f)) ok++
        }
        return if (ok == all.size) {
            "Backup verified: all " + ok + " file(s) are in Google Drive. New uploads: " + done
        } else {
            "Backup incomplete: only " + ok + " of " + all.size + " file(s) verified in Drive."
        }
    } catch (e: Exception) {
        return "Backup failed: " + e.message
    }
}

fun restoreAll(context: Context, token: String, onProgress: (String) -> Unit): String {
    try {
        val items = driveList(token)
        val names = items.keys.filter { it.startsWith("projects/") }
        if (names.isEmpty()) return "No backup found in Google Drive."

        val projectsRoot = File(context.filesDir, "projects").canonicalFile
        var got = 0
        var had = 0
        for (name in names) {
            val target = File(context.filesDir, name).canonicalFile
            if (!target.path.startsWith(projectsRoot.path + File.separator)) continue
            val item = items[name] ?: continue
            if (target.exists()) {
                if (target.name.endsWith(".json") || target.length() == item.size) {
                    had++
                    continue
                }
            }
            onProgress("Restoring " + (got + had + 1) + " of " + names.size + "...")
            target.parentFile?.mkdirs()
            val c = URL("https://www.googleapis.com/drive/v3/files/" + item.id + "?alt=media")
                .openConnection() as HttpURLConnection
            c.connectTimeout = 30000
            c.readTimeout = 300000
            c.setRequestProperty("Authorization", "Bearer " + token)
            if (c.responseCode !in 200..299) {
                return "Restore stopped: download error " + c.responseCode
            }
            val tmp = File(target.path + ".part")
            c.inputStream.use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            if (tmp.length() != item.size) {
                tmp.delete()
                return "Restore stopped: a file came back with the wrong size."
            }
            if (target.exists()) target.delete()
            tmp.renameTo(target)
            got++
        }
        return "Restore complete: " + got + " restored, " + had + " already on this phone."
    } catch (e: Exception) {
        return "Restore failed: " + e.message
    }
}
