package com.clipforge.editor

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.util.UUID

fun mediaDir(context: Context): File {
    val dir = File(context.filesDir, "projects/project1/media")
    dir.mkdirs()
    return dir
}

fun listCopiedFiles(context: Context): List<File> {
    return mediaDir(context).listFiles()?.sortedBy { it.name } ?: emptyList()
}

fun copyToProject(context: Context, uri: Uri): File? {
    val resolver = context.contentResolver
    val mime = resolver.getType(uri)
    val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
    val out = File(mediaDir(context), UUID.randomUUID().toString() + "." + ext)
    return try {
        resolver.openInputStream(uri)?.use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        }
        if (out.exists() && out.length() > 0) out else null
    } catch (e: Exception) {
        null
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MediaScreen() }
    }
}

@Composable
fun MediaScreen() {
    val context = LocalContext.current
    var files by remember { mutableStateOf(listCopiedFiles(context)) }
    var message by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        var ok = 0
        for (uri in uris) {
            if (copyToProject(context, uri) != null) ok++
        }
        message = "$ok file(s) copied into the app"
        files = listCopiedFiles(context)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
            .padding(16.dp)
    ) {
        Spacer(Modifier.height(32.dp))
        Text("ClipForge", color = Color.White, fontSize = 28.sp)
        Spacer(Modifier.height(16.dp))
        Button(onClick = {
            picker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
            )
        }) {
            Text("Import photos / videos")
        }
        Spacer(Modifier.height(8.dp))
        Text(message, color = Color.LightGray)
        Spacer(Modifier.height(16.dp))
        Text("Files saved inside the app: " + files.size, color = Color.White)
        Spacer(Modifier.height(8.dp))
        LazyColumn {
            items(files) { f ->
                Text(f.name.take(8) + "...  " + f.extension + "  " + (f.length() / 1024) + " KB", color = Color.White)
            }
        }
    }
}
