package org.cleanpipe.desktop.ui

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.desktop.account.DesktopBrowserLogin
import org.cleanpipe.desktop.account.DesktopDiagnosticsLog
import org.cleanpipe.desktop.account.DesktopYoutubeAccountManager
import org.cleanpipe.desktop.account.FirefoxProfileSession
import org.cleanpipe.desktop.data.AppThemeMode
import org.cleanpipe.desktop.data.DesktopDatabase
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.platform.copyToClipboard
import org.cleanpipe.ui.platform.rememberPlatformContext
import org.cleanpipe.ui.platform.showToast
import org.cleanpipe.ui.theme.LibronFontFamily
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.videopage.VideoPage
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    val colors = LocalUiColors.current
    Surface(
        color = colors.card,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
internal fun YouTubeSignInDialog(
    accounts: DesktopYoutubeAccountManager,
    onDismiss: () -> Unit
) {
    val colors = LocalUiColors.current
    val context = rememberPlatformContext()
    val scope = rememberCoroutineScope()

    var embeddedAvailable by remember { mutableStateOf<Boolean?>(null) }
    var firefoxSessions by remember { mutableStateOf<List<FirefoxProfileSession>>(emptyList()) }
    var activeProcess by remember { mutableStateOf<Process?>(null) }
    var busyMessage by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    var showManual by remember { mutableStateOf(false) }
    var cookieInput by remember { mutableStateOf("") }
    var dataSyncId by remember { mutableStateOf("") }
    var refreshTick by remember { mutableStateOf(0) }

    LaunchedEffect(refreshTick) {
        withContext(Dispatchers.IO) {
            val browserOk = DesktopBrowserLogin.isEmbeddedBrowserAvailable()
            val ff = DesktopBrowserLogin.findFirefoxSessions()
            embeddedAvailable = browserOk
            firefoxSessions = ff
            if (!browserOk && ff.isEmpty()) showManual = true
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeProcess?.let { proc ->
                if (proc.isAlive) proc.destroy()
            }
        }
    }

    fun startBrowserLogin() {
        busyMessage = "Complete sign-in in the browser window..."
        error = null
        scope.launch {
            val browserResult = withContext(Dispatchers.IO) {
                DesktopBrowserLogin.runEmbeddedBrowserLogin { proc -> activeProcess = proc }
            }
            activeProcess = null
            val extracted = browserResult.getOrElse { err ->
                busyMessage = null
                error = err.message ?: "Browser login failed"
                return@launch
            }
            if (extracted == null) {
                busyMessage = null
                return@launch
            }
            busyMessage = "Verifying YouTube session..."
            val signInRes = withContext(Dispatchers.IO) {
                runCatching { accounts.signIn(extracted.cookies, extracted.dataSyncId) }
            }
            busyMessage = null
            signInRes.onSuccess {
                showToast(context, "Signed in to YouTube")
                onDismiss()
            }.onFailure { err ->
                error = err.message ?: "YouTube rejected the session"
            }
        }
    }

    fun importFirefoxSession(session: FirefoxProfileSession) {
        busyMessage = "Verifying Firefox session (${session.profileName})..."
        error = null
        scope.launch {
            val signInRes = withContext(Dispatchers.IO) {
                runCatching { accounts.signIn(session.cookies, null) }
            }
            busyMessage = null
            signInRes.onSuccess {
                showToast(context, "Signed in from Firefox")
                onDismiss()
            }.onFailure { err ->
                error = err.message ?: "Could not validate Firefox session"
            }
        }
    }

    val busy = busyMessage != null

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Sign in to YouTube") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Your password is entered directly on Google's sign-in page inside an isolated private window. CleanPipe only stores the resulting session cookies locally.",
                    fontSize = 13.sp,
                    color = colors.textSecondary,
                    fontFamily = LibronFontFamily
                )

                Button(
                    enabled = !busy && embeddedAvailable == true,
                    onClick = ::startBrowserLogin,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        when (embeddedAvailable) {
                            null -> "Checking browser engine..."
                            true -> "Sign in in Browser Window"
                            false -> "Browser Window unavailable (install PySide6 or WebKit2GTK)"
                        }
                    )
                }

                if (firefoxSessions.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 2.dp))
                    Text(
                        "Detected signed-in Firefox session:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    firefoxSessions.forEach { session ->
                        OutlinedButton(
                            enabled = !busy,
                            onClick = { importFirefoxSession(session) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Use Firefox (${session.profileName})")
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            enabled = !busy,
                            onClick = { DesktopBrowserLogin.openYoutubeInSystemBrowser() }
                        ) { Text("Open in Firefox / Browser") }
                        TextButton(
                            enabled = !busy,
                            onClick = { refreshTick++ }
                        ) { Text("Re-scan Firefox") }
                    }
                }

                HorizontalDivider(Modifier.padding(vertical = 2.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !busy) { showManual = !showManual }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (showManual) "▼ Manual cookies / cookies.txt" else "▶ Manual cookies / cookies.txt",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary
                    )
                }

                if (showManual) {
                    OutlinedTextField(
                        value = cookieInput,
                        onValueChange = { cookieInput = it; error = null },
                        label = { Text("Cookies (header or cookies.txt)") },
                        maxLines = 4,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dataSyncId,
                        onValueChange = { dataSyncId = it },
                        label = { Text("DATASYNC_ID (optional, Brand Accounts)") },
                        singleLine = true,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            enabled = !busy,
                            onClick = {
                                pickFile(save = false, title = "Select cookies.txt") { file ->
                                    if (file != null && file.isFile) {
                                        cookieInput = runCatching { file.readText() }.getOrDefault("")
                                        error = null
                                    }
                                }
                            }
                        ) { Text("Load cookies.txt") }
                        Button(
                            enabled = !busy && cookieInput.isNotBlank(),
                            onClick = {
                                busyMessage = "Verifying cookies with YouTube..."
                                error = null
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        runCatching {
                                            accounts.signInWithCookies(cookieInput, dataSyncId.ifBlank { null })
                                        }
                                    }
                                    busyMessage = null
                                    res.onSuccess {
                                        showToast(context, "Signed in to YouTube")
                                        onDismiss()
                                    }.onFailure { err ->
                                        error = err.message ?: "Sign in failed"
                                    }
                                }
                            }
                        ) { Text("Verify") }
                    }
                }

                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
                if (busyMessage != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp))
                        Text(busyMessage!!, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            if (busy && activeProcess != null) {
                TextButton(onClick = {
                    activeProcess?.destroy()
                    activeProcess = null
                    busyMessage = null
                }) { Text("Abort Browser") }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
internal fun AddToPlaylistDialog(
    video: VideoItem,
    db: DesktopDatabase,
    onDismiss: () -> Unit
) {
    val context = rememberPlatformContext()
    val playlists by db.observePlaylists().collectAsState(initial = emptyList())
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save to playlist") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    video.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val id = db.watchLaterId()
                            db.addToPlaylist(id, video)
                            showToast(context, "Added to Watch later")
                            onDismiss()
                        }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(UiIcons.History, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Watch later", fontSize = 14.sp)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            db.toggleLoved(video)
                            showToast(context, "Updated Loved videos")
                            onDismiss()
                        }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(UiIcons.ThumbUpFilled, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Loved videos", fontSize = 14.sp)
                }
                playlists.filter { it.bookmark == null }.forEach { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                db.addToPlaylist(pl.id, video)
                                showToast(context, "Added to ${pl.name}")
                                onDismiss()
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(UiIcons.PlaylistStack, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("${pl.name} (${pl.videoCount})", fontSize = 14.sp)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("New playlist") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = newName.isNotBlank(),
                        onClick = {
                            val name = newName.trim()
                            val id = db.createPlaylist(name)
                            db.addToPlaylist(id, video)
                            showToast(context, "Created & saved to $name")
                            onDismiss()
                        }
                    ) { Text("Add") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
internal fun AboutDesktopScreen(onBack: () -> Unit) {
    val colors = LocalUiColors.current
    val ffmpegAvailable = remember {
        listOf("/usr/sbin/ffmpeg", "/usr/bin/ffmpeg").any { File(it).canExecute() }
    }
    Column(Modifier.fillMaxSize().background(colors.page)) {
        ScreenTopBar(title = "About CleanPipe", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("CleanPipe for Linux Desktop", color = colors.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(
                "Privacy-respecting desktop YouTube client built with Compose Multiplatform, CleanPipe Extractor, QuickJS, SQLite, and LibVLC.",
                color = colors.textSecondary,
                fontFamily = LibronFontFamily,
                fontSize = 14.sp
            )
            SectionCard("Runtime Environment") {
                Text("Java: ${System.getProperty("java.version")}", color = colors.textPrimary, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                Text("OS: ${System.getProperty("os.name")} ${System.getProperty("os.arch")}", color = colors.textPrimary, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                Text("FFmpeg muxing: ${if (ffmpegAvailable) "Available" else "Not found"}", color = colors.textPrimary, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                Text("License: GNU GPLv3+", color = colors.textSecondary, fontSize = 13.sp)
            }
        }
    }
}

internal fun pickFile(
    save: Boolean,
    title: String,
    suggestedName: String? = null,
    onResult: (File?) -> Unit
) {
    SwingUtilities.invokeLater {
        val mode = if (save) FileDialog.SAVE else FileDialog.LOAD
        val dialog = FileDialog(null as Frame?, title, mode).apply {
            if (suggestedName != null) file = suggestedName
            isVisible = true
        }
        val selected = if (dialog.file != null) File(dialog.directory, dialog.file) else null
        dialog.dispose()
        onResult(selected)
    }
}

internal fun pickDirectory(currentPath: String, onResult: (File?) -> Unit) {
    SwingUtilities.invokeLater {
        val chooser = JFileChooser(File(currentPath).takeIf { it.exists() }).apply {
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            dialogTitle = "Select Download Folder"
        }
        val result = chooser.showOpenDialog(null)
        onResult(if (result == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null)
    }
}
