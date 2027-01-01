package com.clipforge.editor

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

private fun photoPrefs(context: Context) =
    context.getSharedPreferences("photoclip", Context.MODE_PRIVATE)

// gallery se li photo kitne second ki clip bane (1 se 10)
fun photoSeconds(context: Context): Int =
    photoPrefs(context).getInt("seconds", 3).coerceIn(1, 10)

private fun savePhotoSeconds(context: Context, seconds: Int) {
    photoPrefs(context).edit().putInt("seconds", seconds).apply()
}

// clip jodo; photo ho to chuni hui lambai lagao, video apni poori lambai ki rahegi
fun addClipTimed(context: Context, p: Project, fileName: String) {
    addClip(p, fileName)
    if (isVideoFile(File(File(p.dir, "media"), fileName))) return
    val fresh = readProject(p.dir) ?: return
    val ms = photoSeconds(context) * 1000L
    val list = fresh.clips.map { if (it.file == fileName) it.copy(photoMs = ms) else it }
    writeProject(p.dir, fresh.name, list, fresh.settings)
}

// ≡ menu wala card
@Composable
fun PhotoSecondsCard() {
    val context = LocalContext.current
    var seconds by remember { mutableStateOf(photoSeconds(context)) }
    Surface(
        color = Theme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF232330)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Photo clip kitne second", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Gallery se li gayi nayi photo " + seconds + " second ki clip banegi.",
                color = Theme.sub,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (s in 1..10) {
                    Chip(s.toString() + "s", seconds == s) {
                        seconds = s
                        savePhotoSeconds(context, s)
                    }
                }
            }
        }
    }
}
