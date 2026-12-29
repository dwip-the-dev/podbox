package com.dwip.podbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dwip.podbox.AppState
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    app: AppState,
    onBack: () -> Unit,
) {
    var endpoint by remember(app.settingsRevision) { mutableStateOf(app.store.transcribeEndpoint ?: "") }
    var captions by remember(app.settingsRevision) { mutableStateOf(app.captionsEnabled) }
    var name by remember(app.settingsRevision) { mutableStateOf(app.userName) }
    var nameSaved by remember { mutableStateOf(false) }
    var endpointSaved by remember { mutableStateOf(false) }
    var keySaved by remember { mutableStateOf(false) }
    var groqKey by remember(app.settingsRevision) { mutableStateOf(app.store.transcribeKey ?: "") }
    var skipSilence by remember(app.settingsRevision) { mutableStateOf(app.store.skipSilence) }
    var confirmClear by remember { mutableStateOf(false) }
    var storageTick by remember { mutableStateOf(0) }
    val pickPhoto = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri -> if (uri != null) app.updateProfileImage(uri) }

    val settingsContext = androidx.compose.ui.platform.LocalContext.current
    var backupStatus by remember { mutableStateOf<String?>(null) }
    var backupOk by remember { mutableStateOf(true) }
    val exportBackup = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val ok = runCatching {
                settingsContext.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(app.store.exportAll().toByteArray())
                } != null
            }.getOrDefault(false)
            backupOk = ok
            backupStatus = if (ok) "Backup saved" else "Could not write the backup"
        }
    }
    val importBackup = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val text = runCatching {
                settingsContext.contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            val ok = text != null && app.store.importAll(text)
            backupOk = ok
            if (ok) {
                app.reloadFromStore()
                nameSaved = false
                endpointSaved = false
                keySaved = false
            }
            backupStatus = if (ok) "Backup restored" else "That file is not a PodBox backup"
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(bottom = 60.dp),
    ) {
        item {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Palette.text,
                    )
                }
                ProfileAvatar(letter = name.ifBlank { "L" }, photoPath = app.profileImagePath, size = 30)
                Spacer(Modifier.size(10.dp))
                Text(
                    text = "Profile & Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Palette.text,
                )
            }
        }

        item {
            SettingsCard(title = "Your profile") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProfileAvatar(letter = name.ifBlank { "L" }, photoPath = app.profileImagePath, size = 56)
                    Spacer(Modifier.size(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Profile photo", style = MaterialTheme.typography.titleMedium, color = Palette.text)
                        Text("Stored only on this device", style = MaterialTheme.typography.bodySmall, color = Palette.textDim)
                    }
                    PillButton(text = "Choose") { pickPhoto.launch("image/*") }
                }
                if (!app.profileImagePath.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Remove photo",
                        style = MaterialTheme.typography.labelLarge,
                        color = Palette.danger,
                        modifier = Modifier
                            .clickable { app.clearProfileImage() }
                            .semantics { role = Role.Button },
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "Name",
                    style = MaterialTheme.typography.labelLarge,
                    color = Palette.textDim,
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Palette.card)
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                ) {
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it.take(24); nameSaved = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Your name" },
                        textStyle = TextStyle(color = Palette.text, fontSize = 16.sp),
                        cursorBrush = SolidColor(Palette.primary),
                        singleLine = true,
                    )
                }
                Spacer(Modifier.height(12.dp))
                PillButton(text = if (nameSaved) "Saved" else "Save name") {
                    val saved = name.trim().ifBlank { "Listener" }
                    name = saved
                    app.updateName(saved)
                    nameSaved = true
                }
            }
        }

        item {
            SettingsCard(title = "Subtitles & transcript") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Captions over the artwork",
                            style = MaterialTheme.typography.titleMedium,
                            color = Palette.text,
                        )
                        Text(
                            text = "Show the spoken line while the episode plays.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.textDim,
                        )
                    }
                    Switch(
                        checked = captions,
                        onCheckedChange = {
                            captions = it
                            app.applyCaptionsEnabled(it)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Palette.onPrimary,
                            checkedTrackColor = Palette.primary,
                            uncheckedThumbColor = Palette.textDim,
                            uncheckedTrackColor = Palette.muted,
                        ),
                    )
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-generate captions", style = MaterialTheme.typography.titleMedium, color = Palette.text)
                        Text("Use Cloudflare / Groq when a feed has no transcript.", style = MaterialTheme.typography.bodySmall, color = Palette.textDim)
                    }
                    var autoGen by remember(app.settingsRevision) { mutableStateOf(app.store.captionsAutoGenerate) }
                    Switch(
                        checked = autoGen,
                        onCheckedChange = {
                            autoGen = it
                            app.store.captionsAutoGenerate = it
                            app.notifySettingsChanged()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Palette.onPrimary,
                            checkedTrackColor = Palette.primary,
                            uncheckedThumbColor = Palette.textDim,
                            uncheckedTrackColor = Palette.muted,
                        ),
                    )
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("On-device captions", style = MaterialTheme.typography.titleMedium, color = Palette.text)
                        Text(
                            "Whisper tiny.en (75 MB model included). Runs on this phone — works offline, no key, no server. Turn off to use Cloudflare / Groq instead.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.textDim,
                        )
                    }
                    var onDevice by remember(app.settingsRevision) { mutableStateOf(app.store.onDeviceCaptions) }
                    Switch(
                        checked = onDevice,
                        onCheckedChange = {
                            onDevice = it
                            app.store.onDeviceCaptions = it
                            app.notifySettingsChanged()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Palette.onPrimary,
                            checkedTrackColor = Palette.primary,
                            uncheckedThumbColor = Palette.textDim,
                            uncheckedTrackColor = Palette.muted,
                        ),
                    )
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Skip silences",
                            style = MaterialTheme.typography.titleMedium,
                            color = Palette.text,
                        )
                        Text(
                            text = "Jump over dead air so episodes finish sooner.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.textDim,
                        )
                    }
                    Switch(
                        checked = skipSilence,
                        onCheckedChange = {
                            skipSilence = it
                            app.store.skipSilence = it
                            app.notifySettingsChanged()
                            com.dwip.podbox.play.PlayerHub.setSkipSilence(it)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Palette.onPrimary,
                            checkedTrackColor = Palette.primary,
                            uncheckedThumbColor = Palette.textDim,
                            uncheckedTrackColor = Palette.muted,
                        ),
                    )
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    text = "Transcribe endpoint (optional)",
                    style = MaterialTheme.typography.titleMedium,
                    color = Palette.text,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "PodBox reads transcripts published in the podcast feed first. For episodes with none, the on-device Whisper model runs on this phone. If on-device captions are off or fail, the Worker and Groq race in parallel and the first captions returned are shown.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.textDim,
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Palette.card)
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                ) {
                    BasicTextField(
                        value = endpoint,
                        onValueChange = { endpoint = it; endpointSaved = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Transcribe endpoint" },
                        textStyle = TextStyle(color = Palette.text, fontSize = 14.sp),
                        cursorBrush = SolidColor(Palette.primary),
                        singleLine = true,
                        decorationBox = { inner ->
                            if (endpoint.isEmpty()) {
                                Text(
                                    text = "https://your-worker.workers.dev",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Palette.textFaint,
                                )
                            }
                            inner()
                        },
                    )
                }
                Spacer(Modifier.height(12.dp))
                PillButton(text = if (endpointSaved) "Saved" else "Save endpoint") {
                    app.store.transcribeEndpoint = endpoint
                    endpointSaved = true
                    app.notifySettingsChanged()
                }

                Spacer(Modifier.height(22.dp))
                Text(
                    text = "Free Whisper key (Groq)",
                    style = MaterialTheme.typography.titleMedium,
                    color = Palette.text,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Grab a free key at console.groq.com, paste it here. It stays on this device and is only sent to the transcription endpoint when an episode has no published transcript.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.textDim,
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Palette.card)
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                ) {
                    BasicTextField(
                        value = groqKey,
                        onValueChange = { groqKey = it; keySaved = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Groq API key" },
                        textStyle = TextStyle(color = Palette.text, fontSize = 14.sp),
                        cursorBrush = SolidColor(Palette.primary),
                        singleLine = true,
                        decorationBox = { inner ->
                            if (groqKey.isEmpty()) {
                                Text(
                                    text = "gsk_…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Palette.textFaint,
                                )
                            }
                            inner()
                        },
                    )
                }
                Spacer(Modifier.height(12.dp))
                PillButton(text = if (keySaved) "Saved" else "Save key") {
                    app.store.transcribeKey = groqKey
                    keySaved = true
                    app.notifySettingsChanged()
                }
            }
        }

        item {
            SettingsCard(title = "Playback & offline") {
                var autoDl by remember(app.settingsRevision) { mutableStateOf(app.store.autoDownload) }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-download new episodes", style = MaterialTheme.typography.titleMedium, color = Palette.text)
                        Text("Save up to 3 fresh episodes from your shows for offline listening.", style = MaterialTheme.typography.bodySmall, color = Palette.textDim)
                    }
                    Switch(
                        checked = autoDl,
                        onCheckedChange = {
                            autoDl = it
                            app.store.autoDownload = it
                            app.notifySettingsChanged()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Palette.onPrimary,
                            checkedTrackColor = Palette.primary,
                            uncheckedThumbColor = Palette.textDim,
                            uncheckedTrackColor = Palette.muted,
                        ),
                    )
                }
            }
        }

        item {
            SettingsCard(title = "Backup & restore") {
                Text(
                    text = "Save your shows, progress, queue, bookmarks and settings to a file on this phone — useful before reinstalling. Restoring replaces the current data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.textDim,
                )
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PillButton(text = "Export backup") {
                        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                            .format(java.util.Date())
                        exportBackup.launch("podbox-backup-$stamp.json")
                    }
                    PillButton(text = "Restore backup") {
                        importBackup.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                }
                backupStatus?.let { status ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        status,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (backupOk) Palette.primary else Palette.danger,
                    )
                }
            }
        }

        item {
            SettingsCard(title = "Storage") {
                val context = androidx.compose.ui.platform.LocalContext.current
                val usedBytes = remember(app.downloads, app.settingsRevision, storageTick) {
                    com.dwip.podbox.data.Downloads.usedBytes(context)
                }
                Text(
                    text = "Downloads",
                    style = MaterialTheme.typography.titleMedium,
                    color = Palette.text,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (usedBytes > 0) "${usedBytes / (1024 * 1024)} MB on this device"
                    else "Nothing downloaded yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.textDim,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Clear app data",
                    style = MaterialTheme.typography.titleMedium,
                    color = Palette.danger,
                    modifier = Modifier
                        .clickable { confirmClear = true }
                        .semantics { role = Role.Button },
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Removes subscriptions, progress, downloads and keys. Restart the app afterwards.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.textFaint,
                )
            }
        }

        item {
            SettingsCard(title = "Updates") {
                UpdatesContent()
            }
        }

        item {
            SettingsCard(title = "About") {
                Text(
                    text = "PodBox ${com.dwip.podbox.data.Updater.currentVersionName} (build ${com.dwip.podbox.data.Updater.currentVersionCode})",
                    style = MaterialTheme.typography.titleMedium,
                    color = Palette.text,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "A free, open-source podcast player. MIT licensed. No accounts, no ads, no subscriptions — playback, subtitles and transcripts are all yours.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.textDim,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Podcast search and artwork come from Apple's public iTunes Search API. Transcripts come from the podcast's own RSS feed, or from a transcribe endpoint you run yourself.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.textFaint,
                )
            }
        }
    }

    if (confirmClear) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = Palette.card,
            title = { Text("Clear all app data?", color = Palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "This removes all subscriptions, downloads, bookmarks, history, your profile and keys from this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.textDim,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmClear = false
                    app.clearAllData()
                    app.reloadFromStore()
                    storageTick++
                    nameSaved = false
                    endpointSaved = false
                    keySaved = false
                }) {
                    Text("Clear everything", color = Palette.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmClear = false }) {
                    Text("Cancel", color = Palette.text)
                }
            },
        )
    }
}

@Composable
private fun UpdatesContent() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var status by remember { mutableStateOf<String?>(null) }
    var available by remember { mutableStateOf<com.dwip.podbox.data.UpdateInfo?>(null) }
    var apk by remember { mutableStateOf<java.io.File?>(null) }

    Text(
        text = "PodBox ${com.dwip.podbox.data.Updater.currentVersionName} · build ${com.dwip.podbox.data.Updater.currentVersionCode}",
        style = MaterialTheme.typography.titleMedium,
        color = Palette.text,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text = status ?: "Checks GitHub Releases for the newest build and installs it over this one.",
        style = MaterialTheme.typography.bodySmall,
        color = if (status == null) Palette.textDim else Palette.primary,
    )
    available?.let { info ->
        if (apk == null && !downloading) {
            Spacer(Modifier.height(8.dp))
            if (info.notes.isNotBlank()) {
                Text(
                    text = info.notes.lineSequence().filterNot { it.contains("versionCode") || it.contains("versionName") }.joinToString("\n").trim().take(300),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.textDim,
                )
            }
        }
    }
    if (downloading) {
        Spacer(Modifier.height(10.dp))
        androidx.compose.material3.LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = Palette.primary,
            trackColor = Palette.muted,
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
        )
        Spacer(Modifier.height(4.dp))
        Text("Downloading update… ${(progress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = Palette.textDim)
    }
    Spacer(Modifier.height(12.dp))
    when {
        apk != null -> PillButton(text = "Install update") {
            val file = apk ?: return@PillButton
            if (!com.dwip.podbox.data.Updater.install(context, file)) {
                com.dwip.podbox.data.Updater.openInstallPermission(context)
                status = "Allow installs from PodBox, then tap Install update again."
            }
        }
        available != null -> PillButton(text = if (downloading) "Downloading…" else "Download & install", enabled = !downloading) {
            if (downloading) return@PillButton
            val info = available ?: return@PillButton
            downloading = true
            progress = 0f
            status = "Downloading ${info.versionName}…"
            scope.launch {
                val file = com.dwip.podbox.data.Updater.download(context, info) { p -> scope.launch { progress = p } }
                downloading = false
                if (file != null) {
                    apk = file
                    if (com.dwip.podbox.data.Updater.canInstall(context)) {
                        status = "Update downloaded — tap Install update."
                    } else {
                        com.dwip.podbox.data.Updater.openInstallPermission(context)
                        status = "Allow installs from PodBox, then tap Install update."
                    }
                } else {
                    status = "Update download failed. Check your connection and try again."
                }
            }
        }
        else -> PillButton(text = if (checking) "Checking…" else "Check for updates", enabled = !checking && !downloading) {
            if (checking || downloading) return@PillButton
            checking = true
            status = "Checking for updates…"
            scope.launch {
                val info = runCatching { com.dwip.podbox.data.Updater.latest() }.getOrNull()
                checking = false
                when {
                    info == null -> {
                        available = null
                        apk = null
                        status = "Couldn't check for updates. Check your connection and try again."
                    }
                    info.versionCode <= com.dwip.podbox.data.Updater.currentVersionCode -> {
                        available = null
                        apk = null
                        status = "You're up to date."
                    }
                    else -> {
                        available = info
                        status = "Update available: ${info.versionName}"
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = Palette.textDim,
            letterSpacing = 1.4.sp,
        )
        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .glassSurface(radius = 22)
                .padding(18.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun PillButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .bouncyClickable(onClick = onClick, enabled = enabled, pressedScale = 0.94f)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) Palette.primary else Palette.cardHigh)
            .padding(horizontal = 18.dp, vertical = 11.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) Palette.onPrimary else Palette.textFaint,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
