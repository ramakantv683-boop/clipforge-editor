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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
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
    val bg = Color(0xFF09090D)
    val surface = Color(0xFF13131A)
    val surface2 = Color(0xFF1E1E28)
    val accent = Color(0xFF22D3EE)
    val accent2 = Color(0xFF8B5CF6)
    val sub = Color(0xFF8E8E9E)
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

fun projectSizeBytes(p: Project): Long {
    var total = 0L
    for (f in p.dir.walkTopDown()) {
        if (f.isFile) total += f.length()
    }
    return total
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
    var driveFiles by remember { mutableStateOf<List<BackupFileInfo>>(emptyList()) }
    var driveFilesMsg by remember { mutableStateOf("Tap Refresh to view Drive backup files.") }
    var projectStates by remember { mutableStateOf>(emptyMap()) }
    val pending = remember { mutableStateOf<((String) -> Unit)?>(null) }

    val setProjState: (String, String) -> Unit = { id, st ->
        val next = HashMap(projectStates)
        next[id] = st
        projectStates = next
    }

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

    val launchPicker: () -> Unit = {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    }

    val startNew: () -> Unit = {
        val p = createProject(context)
        pickTarget = p.id
        projects = listProjects(context)
        launchPicker()
    }

    val addToCurrent: () -> Unit = {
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

    LaunchedEffect(screen) {
        if (screen == "menu") {
            unused = withContext(Dispatchers.IO) { findUnused(context) }
        }
    }

    val doBackup: () -> Unit = {
        withToken { token ->
            scope.launch {
                backupStatus = "Backing up..."
                val msg = withContext(Dispatchers.IO) {
                    backupAll(context, token) { p: String -> backupStatus = p }
                }
                backupStatus = msg
            }
        }
    }

    val doBackupOne: (Project) -> Unit = { proj ->
        val pid = proj.id
        val pname = proj.name
        withToken { token ->
            scope.launch {
                setProjState(pid, "Syncing...")
                val msg = withContext(Dispatchers.IO) {
                    backupProject(context, proj, token) { p: String ->
                        setProjState(pid, p)
                    }
                }
                setProjState(pid, msg)
                backupStatus = pname + ": " + msg
            }
        }
    }

    val doLoadDriveFiles: () -> Unit = {
        withToken { token ->
            scope.launch {
                driveFilesMsg = "Loading backup files from Drive..."
                try {
                    val list = withContext(Dispatchers.IO) { listDriveBackups(token) }
                    driveFiles = list
                    driveFilesMsg = if (list.isEmpty()) "No backup files in Drive." else list.size.toString() + " file(s) in Drive."
                } catch (e: Exception) {
                    driveFilesMsg = "Error: " + (e.message ?: "failed")
                }
            }
        }
    }

    val doRestore: () -> Unit = {
        withToken { token ->
            scope.launch {
                backupStatus = "Restoring..."
                val msg = withContext(Dispatchers.IO) {
                    restoreAll(context, token) { p: String -> backupStatus = p }
                }
                projects = listProjects(context)
                backupStatus = msg
                unused = withContext(Dispatchers.IO) { findUnused(context) }
            }
        }
    }

    val doDriveCleanup: () -> Unit = {
        withToken { token ->
            scope.launch {
                backupStatus = "Cleaning Google Drive..."
                val msg = withContext(Dispatchers.IO) {
                    driveCleanup(context, token) { p: String -> backupStatus = p }
                }
                backupStatus = msg
            }
        }
    }

    val doDeleteUnused: () -> Unit = {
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
    } else if (screen == "menu") {
        BackHandler { screen = "home" }
        StudioMenuScreen(
            backupStatus = backupStatus,
            unused = unused,
            driveFiles = driveFiles,
            driveFilesMsg = driveFilesMsg,
            onBack = { screen = "home" },
            onBackupAll = doBackup,
            onRestoreAll = doRestore,
            onRefreshDriveFiles = doLoadDriveFiles,
            onDeleteUnused = doDeleteUnused,
            onDriveCleanup = doDriveCleanup
        )
    } else {
        HomeScreen(
            projects = projects,
            projectStates = projectStates,
            onNew = startNew,
            onOpen = { p ->
                currentId = p.id
                screen = "editor"
            },
            onBackupProject = doBackupOne,
            onDelete = { p ->
                deleteProject(p)
                projects = listProjects(context)
            },
            onOpenMenu = { screen = "menu" }
        )
    }
}

@Composable
fun GradientButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Theme.gradient)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
fun StudioMenuScreen(
    backupStatus: String,
    unused: UnusedInfo?,
    driveFiles: List<BackupFileInfo>,
    driveFilesMsg: String,
    onBack: () -> Unit,
    onBackupAll: () -> Unit,
    onRestoreAll: () -> Unit,
    onRefreshDriveFiles: () -> Unit,
    onDeleteUnused: () -> Unit,
    onDriveCleanup: () -> Unit
) {
    var tab by remember { mutableStateOf("backup") }
    var confirm by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .background(Theme.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(44.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Theme.surface)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Text("←", color = Color.White, fontSize = 20.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("ClipForge Menu", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Backup, Restore & App Info", color = Theme.sub, fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Backup & Restore", tab == "backup") { tab = "backup" }
            Chip("Drive Files", tab == "files") { tab = "files" }
            Chip("App Info", tab == "info") { tab = "info" }
        }

        Spacer(Modifier.height(18.dp))
        if (tab == "backup") {
            Surface(
                color = Theme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF232330)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Google Drive Backup", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(backupStatus, color = Theme.accent, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GradientButton("Back up all", onBackupAll)
                        Chip("Restore", false, onRestoreAll)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Surface(
                color = Theme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF232330)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Unused Files", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    val uText = when {
                        unused == null -> "Checking..."
                        unused.files.isEmpty() -> "No unused files on this phone."
                        else -> unused.files.size.toString() + " unused file(s), " + fmtBytes(unused.bytes)
                    }
                    Text(uText, color = Theme.sub, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("Clean Phone", confirm == "local") { confirm = "local" }
                        Chip("Clean Drive", confirm == "drive") { confirm = "drive" }
                    }
                    if (confirm == "local") {
                        Spacer(Modifier.height(10.dp))
                        Text("Delete unused files from phone?", color = Color.White, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GradientButton("Yes, delete") {
                                confirm = ""
                                onDeleteUnused()
                            }
                            Chip("Cancel", false) { confirm = "" }
                        }
                    }
                    if (confirm == "drive") {
                        Spacer(Modifier.height(10.dp))
                        Text("Remove unused backup copies from Drive?", color = Color.White, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GradientButton("Yes, remove") {
                                confirm = ""
                                onDriveCleanup()
                            }
                            Chip("Cancel", false) { confirm = "" }
                        }
                    }
                }
            }
        } else if (tab == "files") {
            Surface(
                color = Theme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF232330)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Drive Backup Files", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Chip("Refresh", false, onRefreshDriveFiles)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(driveFilesMsg, color = Theme.sub, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    for (item in driveFiles.take(40)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                item.name,
                                color = Color.White,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(fmtBytes(item.size), color = Theme.sub, fontSize = 12.sp)
                        }
                    }
                }
            }
        } else {
            Surface(
                color = Theme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF232330)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("ClipForge Studio", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text("Package: com.clipforge.editor", color = Theme.sub, fontSize = 13.sp)
                    Text("Cloud Storage: Google Drive AppData", color = Theme.sub, fontSize = 13.sp)
                    Text("Video / Photo / PIP / Text Animations", color = Theme.sub, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
fun HomeScreen(
    projects: List<Project>,
    projectStates: Map<String, String>,
    onNew: () -> Unit,
    onOpen: (Project) -> Unit,
    onBackupProject: (Project) -> Unit,
    onDelete: (Project) -> Unit,
    onOpenMenu: () -> Unit
) {
    var toDelete by remember { mutableStateOf<Project?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Theme.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(44.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Theme.surface)
                    .border(1.dp, Color(0xFF252533), RoundedCornerShape(12.dp))
                    .clickable { onOpenMenu() },
                contentAlignment = Alignment.Center
            ) {
                Text("≡", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Text("ClipForge", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Theme.accent2.copy(alpha = 0.25f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text("PRO", color = Color(0xFFC4B5FD), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Theme.surface)
                    .border(1.dp, Color(0xFF252533), RoundedCornerShape(20.dp))
                    .clickable { onOpenMenu() }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text("● Drive", color = Color(0xFF34D399), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(20.dp))
        Surface(
            color = Theme.surface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, Color(0xFF2E2E42)),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onNew() }
        ) {
            Row(
                Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Theme.surface2)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("STUDIO WORKSPACE", color = Theme.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("+ New Project", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text("Video, Photo, PIP & Text Animations", color = Theme.sub, fontSize = 12.sp)
                }
                Spacer(Modifier.width(12.dp))
                Box(
                    Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Theme.gradient),
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickTile("🎬", "Video", Modifier.weight(1f), onNew)
            QuickTile("🖼️", "Photo", Modifier.weight(1f), onNew)
            QuickTile("☁️", "Backup", Modifier.weight(1f), onOpenMenu)
        }

        Spacer(Modifier.height(24.dp))
        Text("Drafts (" + projects.size + ")", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text("Tap Backup next to any draft to sync it to Drive.", color = Theme.sub, fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))

        if (projects.isEmpty()) {
            Surface(
                color = Theme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF232330)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "No drafts yet. Tap + New Project to start.",
                    color = Theme.sub,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        for (p in projects) {
            val asking = toDelete?.id == p.id
            val firstClip = p.clipFiles().firstOrNull()
            val pState = projectStates[p.id] ?: "Backup"
            val isSynced = pState.startsWith("Synced")
            Surface(
                color = Theme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF232330)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Theme.surface2)
                                .clickable { onOpen(p) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (firstClip != null) {
                                MediaThumb(firstClip, 96, Modifier.fillMaxSize(), ContentScale.Crop)
                            } else {
                                Text("▶", color = Theme.accent, fontSize = 18.sp)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(
                            Modifier
                                .weight(1f)
                                .clickable { onOpen(p) }
                        ) {
                            Text(
                                p.name,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                p.clipNames.size.toString() + " file(s) • " + fmtBytes(projectSizeBytes(p)),
                                color = Theme.sub,
                                fontSize = 11.sp
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSynced) Color(0xFF064E3B) else Theme.surface2)
                                .border(
                                    1.dp,
                                    if (isSynced) Color(0xFF10B981) else Color(0xFF343448),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onBackupProject(p) }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                pState,
                                color = if (isSynced) Color(0xFF6EE7B7) else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable { toDelete = p },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🗑️", fontSize = 16.sp)
                        }
                    }
                    if (asking) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Delete this draft from phone? Drive backup is not removed.",
                            color = Theme.sub,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GradientButton("Delete") {
                                toDelete = null
                                onDelete(p)
                            }
                            Chip("Cancel", false) { toDelete = null }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
fun QuickTile(emoji: String, label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        color = Theme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF232330)),
        modifier = modifier.clickable { onClick() }
    ) {
        Column(
            Modifier.padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(emoji, fontSize = 20.sp)
            Spacer(Modifier.height(4.dp))
            Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}
