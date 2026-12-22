package com.clipforge.editor

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

object CrashLog {
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val sw = StringWriter()
                e.printStackTrace(PrintWriter(sw))
                File(app.filesDir, "last_crash.txt")
                    .writeText("Thread: " + t.name + "\n" + sw.toString())
            } catch (x: Throwable) {
            }
            if (old != null) {
                old.uncaughtException(t, e)
            }
        }
    }

    fun read(context: Context): String {
        val f = File(context.applicationContext.filesDir, "last_crash.txt")
        return if (f.exists()) f.readText() else ""
    }

    fun clear(context: Context) {
        File(context.applicationContext.filesDir, "last_crash.txt").delete()
    }
}
