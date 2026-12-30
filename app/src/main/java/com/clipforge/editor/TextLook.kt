package com.clipforge.editor

import org.json.JSONObject

// text ka border, shadow, glow, label aur spacing. rang 0 = nahi lagana
data class TextLook(
    val bc: Int = 0,
    val bw: Int = 0,
    val sc: Int = 0,
    val sx: Int = 50,
    val sy: Int = 50,
    val sb: Int = 0,
    val sa: Int = 0,
    val gc: Int = 0,
    val gw: Int = 0,
    val lc: Int = 0,
    val la: Int = 0,
    val line: Int = 0,
    val letter: Int = 0,
    val u: Boolean = false,
    val caps: Boolean = false,
    val curve: Int = 0
)

fun parseLook(s: String): TextLook {
    if (s.isEmpty()) return TextLook()
    return try {
        val o = JSONObject(s)
        TextLook(
            bc = o.optInt("bc", 0),
            bw = o.optInt("bw", 0),
            sc = o.optInt("sc", 0),
            sx = o.optInt("sx", 50),
            sy = o.optInt("sy", 50),
            sb = o.optInt("sb", 0),
            sa = o.optInt("sa", 0),
            gc = o.optInt("gc", 0),
            gw = o.optInt("gw", 0),
            lc = o.optInt("lc", 0),
            la = o.optInt("la", 0),
            line = o.optInt("line", 0),
            letter = o.optInt("letter", 0),
            u = o.optBoolean("u", false),
            caps = o.optBoolean("caps", false),
            curve = o.optInt("curve", 0)
        )
    } catch (e: Exception) {
        TextLook()
    }
}

fun TextLook.save(): String {
    if (this == TextLook()) return ""
    val o = JSONObject()
    o.put("bc", bc)
    o.put("bw", bw)
    o.put("sc", sc)
    o.put("sx", sx)
    o.put("sy", sy)
    o.put("sb", sb)
    o.put("sa", sa)
    o.put("gc", gc)
    o.put("gw", gw)
    o.put("lc", lc)
    o.put("la", la)
    o.put("line", line)
    o.put("letter", letter)
    o.put("u", u)
    o.put("caps", caps)
    o.put("curve", curve)
    return o.toString()
}

// patti khinchte waqt: pehla badlav undo mein jata hai, baaki usi mein
object TextDrag {
    var on = false
    var saved = false

    fun start() {
        if (!on) {
            on = true
            saved = false
        }
    }

    fun end() {
        on = false
        saved = false
    }
}
