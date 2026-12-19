package com.clipforge.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Bundle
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import java.io.File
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

fun isVideoFile(f: File): Boolean {
    return f.extension.lowercase() in listOf("mp4", "3gp", "mkv", "webm")
}

fun fmtBytes(b: Long): String {
    if (b < 1024L) return b.toString() + " B"
    if (b < 1024L * 1024L) return String.format("%.1f KB", b / 1024.0)
    if (b < 1024L * 1024L * 1024L) return String.format("%.1f MB", b / (1024.0 * 1024.0))
    return String.format("%.2f GB", b / (1024.0 * 1024.0 * 1024.0))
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
    var projects by remember { mutableStateOf(listProjects(context)) }
    var currentId by remember { mutableStateOf<String?>(null) }
    var pickTarget by remember { mutableStateOf<String?>(null) }
    var backupStatus by remember { mutableStateOf("Not backed up yet") }
    var unused by remember { mutableStateOf<UnusedInfo?>(null) }
    val pending = remember { mutableStateOf<((String) -> Unit)?>(null) }

    val current = projects.firstOrNull { it.id == currentId }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        val target = listProjects(context).firstOrNull { it.id == pickTarget }
        if (target != null) {
            var ok = 0
            for (uri in uris) {
                val f = copyToProject(context, target, uri)
                if (f != null) {
                    val fresh = readProject(target.dir) ?: target
                    addClip(fresh, f.name)
                    ok++
                }
            }
            if (ok == 0 && target.clipNames.isEmpty()) {
                deleteProject(target)
            } else if (ok > 0) {
                Toast.makeText(context, "$ok file(s) copied into the project", Toast.LENGTH_SHORT).show()
                currentId = target.id
                screen = "editor"
            }
        }
        projects = listProjects(context)
    }

    val launchPicker = {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    }

    val startNew = {
        val p = createProject(context)
        pickTarget = p.id
        projects = listProjects(context)
        launchPicker()
    }

    val addToCurrent = {
        pickTarget = currentId
        launchPicker()
    }

    val authLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        try {
            val r = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(res.data)
            val t = r.accessToken
            val action = pending.value
            if (t != null && action != null) {
                action(t)
            } else {
                backupStatus = "Sign-in failed: no access token"
            }
        } catch (e: Exception) {
            backupStatus = "Sign-in cancelled or failed: " + e.message
        }
    }

    val withToken: ((String) -> Unit) -> Unit = { action ->
        pending.value = action
        backupStatus = "Opening Google sign-in..."
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.appdata")))
            .build()
        Identity.getAuthorizationClient(context).authorize(request)
            .addOnSuccessListener { result ->
                val pi = result.pendingIntent
                val t = result.accessToken
                if (result.hasResolution() && pi != null) {
                    authLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                } else if (t != null) {
                    action(t)
                } else {
                    backupStatus = "Sign-in failed: no access token"
                }
            }
            .addOnFailureListener { e ->
                backupStatus = "Sign-in failed: " + e.message
            }
    }

    val refreshUnused = {
        scope.launch {
            unused = withContext(Dispatchers.IO) { findUnused(context) }
        }
    }

    LaunchedEffect(screen) {
        if (screen == "settings") {
            unused = withContext(Dispatchers.IO) { findUnused(context) }
        }
    }

    val doBackup = {
        withToken { token ->
            scope.launch {
                backupStatus = "Backing up..."
                val msg = withContext(Dispatchers.IO) {
                    backupAll(context, token) { p -> backupStatus = p }
                }
                backupStatus = msg
            }
        }
    }

    val doRestore = {
        withToken { token ->
            scope.launch {
                backupStatus = "Restoring..."
                val msg = withContext(Dispatchers.IO) {
                    restoreAll(context, token) { p -> backupStatus = p }
                }
                projects = listProjects(context)
                backupStatus = msg
                unused = withContext(Dispatchers.IO) { findUnused(context) }
            }
        }
    }

    val doDriveCleanup = {
        withToken { token ->
            scope.launch {
                backupStatus = "Cleaning Google Drive..."
                val msg = withContext(Dispatchers.IO) {
                    driveCleanup(context, token) { p -> backupStatus = p }
                }
                backupStatus = msg
            }
        }
    }

    val doDeleteUnused = {
        scope.launch {
            val n = withContext(Dispatchers.IO) { deleteUnused(context) }
            projects = listProjects(context)
            backupStatus = "Deleted " + n + " unused file(s) from this phone."
            unused = withContext(Dispatchers.IO) { findUnused(context) }
        }
    }

    if (screen == "editor" && current != null) {
        BackHandler {
            projects = listProjects(context)
            screen = "home"
        }
        EditorScreen(
            current.clipFiles(),
            onBack = {
                projects = listProjects(context)
                screen = "home"
            },
            onAdd = addToCurrent
        )
    } else if (screen == "settings") {
        BackHandler { screen = "home" }
        SettingsScreen(
            backupStatus,
            unused,
            onBack = { screen = "home" },
            onBackup = doBackup,
            onRestore = doRestore,
            onDeleteUnused = doDeleteUnused,
            onDriveCleanup = doDriveCleanup
        )
    } else {
        HomeScreen(
            projects,
            onNew = startNew,
            onOpen = { p ->
                currentId = p.id
                screen = "editor"
            },
            onDelete = { p ->
                deleteProject(p)
                projects = listProjects(context)
            },
            onSettings = { screen = "settings" }
        )
    }
}

@Composable
fun GradientButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Theme.gradient)
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Text(text, color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SettingsScreen(
    backupStatus: String,
    unused: UnusedInfo?,
    onBack: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onDeleteUnused: () -> Unit,
    onDriveCleanup: () -> Unit
) {
    var confirm by remember { mutableStateOf("") }
    Column(
        Modifier
            .fillMaxSize()
            .background(Theme.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(48.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Theme.surface)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Text("←", color = Color.White, fontSize = 20.sp)
            }
            Spacer(Modifier.width(12.dp))
            Text("Settings", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(24.dp))
        Text("Cloud Backup (Google Drive)", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            "Only the photos, videos, music and overlay pictures that you added and used in your projects " +
                "(plus the project settings) are backed up. Files that no project uses are skipped.",
            color = Theme.sub,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Theme.surface)
                .padding(16.dp)
        ) {
            Text(backupStatus, color = Color.White, fontSize = 14.sp)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GradientButton("Back up now", onBackup)
                GradientButton("Restore", onRestore)
            }
        }

        Spacer(Modifier.height(28.dp))
        Text("Unused files", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            "Unused files are files that stay in a project folder but are not used any more " +
                "(for example a clip you removed from the timeline, or a song you replaced).",
            color = Theme.sub,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Theme.surface)
                .padding(16.dp)
        ) {
            if (unused == null) {
                Text("Checking...", color = Color.White, fontSize = 14.sp)
            } else if (unused.files.isEmpty()) {
                Text("No unused files on this phone.", color = Color.White, fontSize = 14.sp)
            } else {
                Text(
                    unused.files.size.toString() + " unused file(s), " + fmtBytes(unused.bytes) + " in total.",
                    color = Color.White,
                    fontSize = 14.sp
                )
            }
            Spacer(Modifier.height(12.dp))
            GradientButton("Delete unused files from this phone") { confirm = "local" }
            Spacer(Modifier.height(8.dp))
            GradientButton("Remove unused files from Google Drive") { confirm = "drive" }

            if (confirm == "local") {
                Spacer(Modifier.height(12.dp))
                Text(
                    "These files will be deleted from this phone for ever. This cannot be undone. Delete them?",
                    color = Color.White,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GradientButton("Yes, delete") {
                        confirm = ""
                        onDeleteUnused()
                    }
                    Chip("Cancel", false) { confirm = "" }
                }
            }
            if (confirm == "drive") {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Google Drive will remove backup copies of files that your projects on this phone no longer use. " +
                        "Backups of projects you deleted from this phone are not touched. Continue?",
                    color = Color.White,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GradientButton("Yes, remove") {
                        confirm = ""
                        onDriveCleanup()
                    }
                    Chip("Cancel", false) { confirm = "" }
                }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
fun HomeScreen(
    projects: List<Project>,
    onNew: () -> Unit,
    onOpen: (Project) -> Unit,
    onDelete: (Project) -> Unit,
    onSettings: () -> Unit
) {
    var toDelete by remember { mutableStateOf<Project?>(null) }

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
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Theme.surface)
                    .clickable { onSettings() },
                contentAlignment = Alignment.Center
            ) {
                Text("⚙️", fontSize = 20.sp)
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

        if (projects.isEmpty()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Theme.surface)
                    .padding(16.dp)
            ) {
                Text("No project yet. Tap VIDEO or PHOTO to start.", color = Theme.sub)
            }
        }

        for (p in projects) {
            val asking = toDelete?.id == p.id
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Theme.surface)
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier
                            .weight(1f)
                            .clickable { onOpen(p) }
                    ) {
                        Text(p.name, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(p.clipNames.size.toString() + " media file(s)", color = Theme.sub, fontSize = 12.sp)
                    }
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { toDelete = p },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🗑️", fontSize = 18.sp)
                    }
                }
                if (asking) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Delete this project from the phone? This cannot be undone. A copy already in Google Drive is not removed.",
                        color = Theme.sub,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GradientButton("Delete") {
                            toDelete = null
                            onDelete(p)
                        }
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Theme.surface2)
                                .clickable { toDelete = null }
                                .padding(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            Text("Cancel", color = Color.White)
                        }
                    }
                }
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
