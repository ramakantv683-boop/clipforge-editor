package com.clipforge.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object Theme {
    val bg = Color(0xFF0B0B0F)
    val surface = Color(0xFF16161C)
    val surface2 = Color(0xFF22222B)
    val accent = Color(0xFFFF2D55)
    val accent2 = Color(0xFFFF7A3D)
    val sub = Color(0xFF8E8E9A)
    val gradient = Brush.horizontalGradient(listOf(accent, accent2))
}

val toolList = listOf(
    "✂️" to "Trim",
    "🔪" to "Split",
    "🔲" to "Crop",
    "🔄" to "Rotate",
    "🎵" to "Music",
    "🔤" to "Text",
    "😀" to "Sticker",
    "🖼️" to "Overlay",
    "🎨" to "Filter",
    "✨" to "Effects",
    "🔀" to "Transition",
    "📐" to "Canvas",
    "🌄" to "Background"
)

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

fun isVideoFile(f: File): Boolean {
    return f.extension.lowercase() in listOf("mp4", "3gp", "mkv", "webm")
}

fun loadThumb(file: File, size: Int): Bitmap? {
    return try {
        if (isVideoFile(file)) {
            val r = MediaMetadataRetriever()
            r.setDataSource(file.absolutePath)
            val bmp = r.getFrameAtTime(0)
            r.release()
            bmp
        } else {
            val opts = BitmapFactory.Options()
            opts.inJustDecodeBounds = true
            BitmapFactory.decodeFile(file.absolutePath, opts)
            var sample = 1
            while (opts.outWidth / sample > size * 2) sample *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = sample
            BitmapFactory.decodeFile(file.absolutePath, o2)
        }
    } catch (e: Exception) {
        null
    }
}

fun driveCheck(token: String): String {
    return try {
        val url = URL("https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&fields=files(id,name)")
        val c = url.openConnection() as HttpURLConnection
        c.setRequestProperty("Authorization", "Bearer " + token)
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val body = stream?.bufferedReader()?.readText() ?: ""
        if (code in 200..299) {
            "Signed in. Google Drive connected OK."
        } else {
            "Drive error " + code + ": " + body.take(150)
        }
    } catch (e: Exception) {
        "Drive check failed: " + e.message
    }
}

@Composable
fun MediaThumb(file: File, size: Int, modifier: Modifier, fit: ContentScale) {
    val bmp by produceState<Bitmap?>(initialValue = null, file) {
        value = withContext(Dispatchers.IO) { loadThumb(file, size) }
    }
    val b = bmp
    if (b != null) {
        Image(b.asImageBitmap(), null, modifier, contentScale = fit)
    } else {
        Box(modifier.background(Theme.surface2), contentAlignment = Alignment.Center) {
            Text("...", color = Theme.sub)
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

@Composable
fun App() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var screen by remember { mutableStateOf("home") }
    var files by remember { mutableStateOf(listCopiedFiles(context)) }
    var backupStatus by remember { mutableStateOf("Not signed in") }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        var ok = 0
        for (uri in uris) {
            if (copyToProject(context, uri) != null) ok++
        }
        files = listCopiedFiles(context)
        if (ok > 0) {
            Toast.makeText(context, "$ok file(s) copied into the app", Toast.LENGTH_SHORT).show()
            screen = "editor"
        }
    }

    val pickAction = {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    }

    val onToken: (String?) -> Unit = { token ->
        if (token == null) {
            backupStatus = "Sign-in failed: no access token"
        } else {
            backupStatus = "Signed in. Checking Google Drive..."
            scope.launch {
                backupStatus = withContext(Dispatchers.IO) { driveCheck(token) }
            }
        }
    }

    val authLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        try {
            val r = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(res.data)
            onToken(r.accessToken)
        } catch (e: Exception) {
            backupStatus = "Sign-in cancelled or failed: " + e.message
        }
    }

    val signIn = {
        backupStatus = "Opening Google sign-in..."
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.appdata")))
            .build()
        Identity.getAuthorizationClient(context).authorize(request)
            .addOnSuccessListener { result ->
                val pi = result.pendingIntent
                if (result.hasResolution() && pi != null) {
                    authLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                } else {
                    onToken(result.accessToken)
                }
            }
            .addOnFailureListener { e ->
                backupStatus = "Sign-in failed: " + e.message
            }
        Unit
    }

    if (screen == "editor") {
        BackHandler { screen = "home" }
        EditorScreen(files, onBack = { screen = "home" }, onAdd = pickAction)
    } else {
        HomeScreen(
            files.size,
            backupStatus,
            onNew = pickAction,
            onOpen = { screen = "editor" },
            onSignIn = signIn
        )
    }
}

@Composable
fun HomeScreen(
    count: Int,
    backupStatus: String,
    onNew: () -> Unit,
    onOpen: () -> Unit,
    onSignIn: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Theme.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(48.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "ClipForge",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Theme.surface),
                contentAlignment = Alignment.Center
            ) {
                Text("⚙️", fontSize = 18.sp)
            }
        }
        Spacer(Modifier.height(28.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigCard("🎬", "VIDEO", "Start a video project", true, Modifier.weight(1f), onNew)
            BigCard("🖼️", "PHOTO", "Start a photo project", false, Modifier.weight(1f), onNew)
        }
        Spacer(Modifier.height(32.dp))
        Text("My Projects", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Theme.surface)
                .clickable { if (count > 0) onOpen() else onNew() }
                .padding(16.dp)
        ) {
            if (count > 0) {
                Text("Project 1  •  $count media file(s) inside the app", color = Color.White)
            } else {
                Text("No project yet. Tap VIDEO or PHOTO to start.", color = Theme.sub)
            }
        }
        Spacer(Modifier.height(28.dp))
        Text("Cloud Backup (Google Drive)", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Theme.surface)
                .padding(16.dp)
        ) {
            Text(backupStatus, color = Color.White, fontSize = 14.sp)
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Theme.gradient)
                    .clickable { onSignIn() }
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text("Sign in with Google", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
fun BigCard(
    emoji: String,
    title: String,
    sub: String,
    gradient: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val bg = if (gradient) Modifier.background(Theme.gradient) else Modifier.background(Theme.surface)
    Column(
        modifier
            .height(130.dp)
            .clip(RoundedCornerShape(20.dp))
            .then(bg)
            .clickable { onClick() }
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(emoji, fontSize = 32.sp)
        Column {
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(sub, color = if (gradient) Color.White else Theme.sub, fontSize = 12.sp)
        }
    }
}

@Composable
fun IconBtn(symbol: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(symbol, color = Color.White, fontSize = 20.sp)
    }
}

@Composable
fun ToolItem(emoji: String, name: String, onClick: () -> Unit) {
    Column(
        Modifier
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Theme.surface2),
            contentAlignment = Alignment.Center
        ) {
            Text(emoji, fontSize = 22.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(name, color = Color.White, fontSize = 11.sp)
    }
}

@Composable
fun EditorScreen(files: List<File>, onBack: () -> Unit, onAdd: () -> Unit) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(0) }
    val sel = if (selected < files.size) selected else 0
    val soon = { name: String ->
        Toast.makeText(context, name + ": coming in a later step", Toast.LENGTH_SHORT).show()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Theme.bg)
    ) {
        Spacer(Modifier.height(40.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBtn("←") { onBack() }
            Spacer(Modifier.weight(1f))
            IconBtn("↶") { soon("Undo") }
            IconBtn("↷") { soon("Redo") }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Theme.gradient)
                    .clickable { soon("Export") }
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Text("Export", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(12.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (files.isNotEmpty()) {
                MediaThumb(files[sel], 1080, Modifier.fillMaxSize(), ContentScale.Fit)
            } else {
                Text("No media yet", color = Theme.sub, textAlign = TextAlign.Center)
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("00:00", color = Theme.sub, fontSize = 12.sp)
            Spacer(Modifier.width(16.dp))
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Theme.gradient)
                    .clickable { soon("Play") },
                contentAlignment = Alignment.Center
            ) {
                Text("▶", color = Color.White, fontSize = 18.sp)
            }
            Spacer(Modifier.width(16.dp))
            Text("00:00", color = Theme.sub, fontSize = 12.sp)
        }

        Column(
            Modifier
                .fillMaxWidth()
                .background(Theme.surface)
                .padding(vertical = 10.dp)
        ) {
            Text(
                "Timeline  •  " + files.size + " file(s)",
                color = Theme.sub,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 12.dp, bottom = 6.dp)
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(files) { i, f ->
                    val border = if (i == sel) {
                        Modifier.border(2.dp, Theme.accent, RoundedCornerShape(8.dp))
                    } else {
                        Modifier
                    }
                    Box(
                        Modifier
                            .size(width = 72.dp, height = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .then(border)
                            .clickable { selected = i }
                    ) {
                        MediaThumb(f, 200, Modifier.fillMaxSize(), ContentScale.Crop)
                    }
                }
                item {
                    Box(
                        Modifier
                            .size(width = 48.dp, height = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Theme.gradient)
                            .clickable { onAdd() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+", color = Color.White, fontSize = 24.sp)
                    }
                }
            }
        }

        LazyRow(
            Modifier
                .fillMaxWidth()
                .background(Theme.bg)
                .padding(vertical = 4.dp),
            contentPadding = PaddingValues(horizontal = 8.dp)
        ) {
            items(toolList) { t ->
                ToolItem(t.first, t.second) { soon(t.second) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
