package com.kclab.kcplayer.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.ui.components.IosModalBottomSheet
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.util.CloudAccountConfig
import com.kclab.kcplayer.util.CloudAndBackupManager
import com.kclab.kcplayer.util.CloudProviderType
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Cloud Drive Integration (Google Drive, WebDAV, Direct Cloud Folders)
 * + 1-Tap Cloud & Local JSON Backup/Restore for KC Player Settings.
 */
@Composable
fun CloudAndBackupSettingsPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val context = LocalContext.current
    val isOnline = remember(uiState.isSyncingCloud, uiState.isCloudBackupRunning) {
        CloudAndBackupManager.isInternetAvailable(context)
    }

    var showAddAccountSheet by remember { mutableStateOf(false) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportSettingsBackupToUri(uri) { ok, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importSettingsBackupFromUri(uri) { ok, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    val backupCapableAccounts = remember(uiState.cloudAccounts) {
        uiState.cloudAccounts.filter {
            it.provider == CloudProviderType.WEBDAV || it.provider == CloudProviderType.GOOGLE_DRIVE
        }
    }

    val canvasBg = if (colors.isLight) colors.surface else colors.bg

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .testTag("cloud_backup_settings_page"),
        contentPadding = PaddingValues(
            start = KCSpacing.ScreenHorizontal,
            end = KCSpacing.ScreenHorizontal,
            top = 10.dp,
            bottom = KCSpacing.BottomNavClearance
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Cloud Storage Accounts Section
        item(key = "cloud_accounts_header") {
            Surface(
                shape = KCShapes.Card,
                color = colors.card,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cloud Storage Accounts",
                                color = colors.text,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Indexed cloud videos & audios appear directly in your Video and Music lists.",
                                color = colors.muted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = KCShapes.Pill,
                            color = (if (isOnline) colors.iosGreen else colors.iosRed).copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (isOnline) "Online" else "Offline",
                                color = if (isOnline) colors.iosGreen else colors.iosRed,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (uiState.cloudSyncStatus.isNotBlank()) {
                        Text(
                            text = uiState.cloudSyncStatus,
                            color = colors.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { showAddAccountSheet = true },
                            shape = KCShapes.Pill,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("add_cloud_account_button")
                        ) {
                            Icon(imageVector = AppIcons.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Link Cloud", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        }

                        OutlinedButton(
                            onClick = { viewModel.syncAllCloudAccountsNow() },
                            enabled = !uiState.isSyncingCloud && uiState.cloudAccounts.isNotEmpty() && isOnline,
                            shape = KCShapes.Pill,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("sync_cloud_accounts_button")
                        ) {
                            if (uiState.isSyncingCloud) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            } else {
                                Icon(imageVector = AppIcons.Sync, contentDescription = null, modifier = Modifier.size(17.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sync Library", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // Connected Cloud Accounts List
        if (uiState.cloudAccounts.isEmpty()) {
            item(key = "no_cloud_accounts") {
                Surface(
                    shape = KCShapes.Card,
                    color = colors.card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No cloud drives linked yet. Connect Google Drive, a WebDAV server, or a Direct Cloud Folder to stream and download directly inside KC Player.",
                        color = colors.muted,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(uiState.cloudAccounts, key = { it.id }) { account ->
                Surface(
                    shape = KCShapes.Card,
                    color = colors.card,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cloud_account_card_${account.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = AppIcons.CloudDownload,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = account.name,
                                    color = colors.text,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${account.provider.displayName} • ${safeHostLabel(account.endpointUrl)}",
                                    color = colors.muted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    viewModel.removeCloudAccount(account.id)
                                    Toast.makeText(context, "Removed '${account.name}'", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(
                                    imageVector = AppIcons.Delete,
                                    contentDescription = "Remove Account",
                                    tint = colors.iosRed,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${account.indexedVideoCount} Videos • ${account.indexedAudioCount} Audios",
                                color = colors.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (account.lastSyncedAtMs > 0L) {
                                Text(
                                    text = "Synced ${formatTimestamp(account.lastSyncedAtMs)}",
                                    color = colors.muted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Settings Backup & Restore Section
        item(key = "backup_restore_card") {
            Surface(
                shape = KCShapes.Card,
                color = colors.card,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Backup & Restore KC Player Settings",
                        color = colors.text,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Saves preferences, theme, custom EQ presets, bookmarks, chapters, and linked cloud accounts.",
                        color = colors.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    if (uiState.lastCloudBackupMs > 0L) {
                        Text(
                            text = "Last Cloud Backup: ${formatTimestamp(uiState.lastCloudBackupMs)}",
                            color = colors.iosGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    // 1-Tap Cloud Backup & Restore (when internet is available & cloud account linked)
                    val primaryCloudBackupAccount = backupCapableAccounts.firstOrNull()
                    if (isOnline && primaryCloudBackupAccount != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.performCloudSettingsBackup(primaryCloudBackupAccount) { _, msg ->
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }
                                },
                                enabled = !uiState.isCloudBackupRunning,
                                shape = KCShapes.Pill,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .testTag("cloud_backup_now_button")
                            ) {
                                if (uiState.isCloudBackupRunning) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else {
                                    Icon(imageVector = AppIcons.Save, contentDescription = null, modifier = Modifier.size(17.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cloud Backup", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            }

                            OutlinedButton(
                                onClick = {
                                    viewModel.performCloudSettingsRestore(primaryCloudBackupAccount) { _, msg ->
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }
                                },
                                enabled = !uiState.isCloudBackupRunning,
                                shape = KCShapes.Pill,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .testTag("cloud_restore_now_button")
                            ) {
                                Icon(imageVector = AppIcons.Restore, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cloud Restore", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            }
                        }
                    } else {
                        Text(
                            text = if (!isOnline) "Connect to the internet for 1-tap Cloud Backup, or use Local JSON Backup below."
                            else "Link a Google Drive or WebDAV account above to enable 1-tap Cloud Backup & Restore.",
                            color = colors.muted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Local JSON Backup & Restore Fallback
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { exportJsonLauncher.launch("kc_player_settings_backup.json") },
                            shape = KCShapes.Pill,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("export_local_json_button")
                        ) {
                            Icon(imageVector = AppIcons.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export .json", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp)
                        }

                        OutlinedButton(
                            onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                            shape = KCShapes.Pill,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("import_local_json_button")
                        ) {
                            Icon(imageVector = AppIcons.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import .json", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp)
                        }
                    }
                }
            }
        }
    }

    // Add Cloud Account Modal Sheet
    if (showAddAccountSheet) {
        var provider by remember { mutableStateOf(CloudProviderType.GOOGLE_DRIVE) }
        var nameInput by remember { mutableStateOf("") }
        var endpointInput by remember { mutableStateOf("") }
        var usernameInput by remember { mutableStateOf("") }
        var secretInput by remember { mutableStateOf("") }

        IosModalBottomSheet(onDismissRequest = { showAddAccountSheet = false }) {
            Text(
                text = "Link Cloud Storage",
                color = colors.text,
                fontSize = 19.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.3).sp
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CloudProviderType.entries.forEach { p ->
                    val active = provider == p
                    Surface(
                        shape = KCShapes.Pill,
                        color = if (active) colors.accent else colors.card2,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(KCShapes.Pill)
                            .clickable { provider = p }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                            Text(
                                text = when (p) {
                                    CloudProviderType.GOOGLE_DRIVE -> "Google Drive"
                                    CloudProviderType.WEBDAV -> "WebDAV"
                                    CloudProviderType.DIRECT_CLOUD -> "Direct Folder"
                                },
                                color = if (active) Color.White else colors.text,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                label = { Text("Account Name (e.g. My Movies Cloud)", fontSize = 12.sp) },
                singleLine = true,
                shape = KCShapes.TextField,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.text,
                    unfocusedTextColor = colors.text
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))

            val endpointHint = when (provider) {
                CloudProviderType.GOOGLE_DRIVE -> "Google Drive Folder URL or Folder ID"
                CloudProviderType.WEBDAV -> "WebDAV URL (https://cloud.example.com/dav/)"
                CloudProviderType.DIRECT_CLOUD -> "Direct Folder / S3 XML / JSON / M3U URL"
            }
            OutlinedTextField(
                value = endpointInput,
                onValueChange = { endpointInput = it },
                label = { Text(endpointHint, fontSize = 12.sp) },
                singleLine = true,
                shape = KCShapes.TextField,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.text,
                    unfocusedTextColor = colors.text
                ),
                modifier = Modifier.fillMaxWidth()
            )

            if (provider == CloudProviderType.WEBDAV) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = usernameInput,
                    onValueChange = { usernameInput = it },
                    label = { Text("Username (optional)", fontSize = 12.sp) },
                    singleLine = true,
                    shape = KCShapes.TextField,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.text,
                        unfocusedTextColor = colors.text
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            val secretLabel = when (provider) {
                CloudProviderType.GOOGLE_DRIVE -> "OAuth Bearer Token or Drive API Key"
                CloudProviderType.WEBDAV -> "Password / App Token (encrypted via Keystore)"
                CloudProviderType.DIRECT_CLOUD -> "Optional Bearer Token"
            }
            OutlinedTextField(
                value = secretInput,
                onValueChange = { secretInput = it },
                label = { Text(secretLabel, fontSize = 12.sp) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                shape = KCShapes.TextField,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.text,
                    unfocusedTextColor = colors.text
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val endpoint = endpointInput.trim()
                    if (endpoint.isBlank()) {
                        Toast.makeText(context, "Enter a cloud endpoint or folder ID", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val acc = CloudAccountConfig(
                        id = "acc_${System.currentTimeMillis()}",
                        name = nameInput.trim().ifBlank { provider.displayName },
                        provider = provider,
                        endpointUrl = endpoint,
                        username = usernameInput.trim(),
                        secretToken = secretInput.trim()
                    )
                    viewModel.addOrUpdateCloudAccount(acc) { ok, msg ->
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        if (ok) showAddAccountSheet = false
                    }
                },
                enabled = !uiState.isSyncingCloud,
                shape = KCShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("confirm_link_cloud_button")
            ) {
                if (uiState.isSyncingCloud) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Connecting & Indexing...", fontWeight = FontWeight.ExtraBold)
                } else {
                    Text("Connect & Index Media", fontWeight = FontWeight.ExtraBold)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

private fun safeHostLabel(endpoint: String): String {
    val host = runCatching { URI(endpoint).host }.getOrNull()
    return if (!host.isNullOrBlank()) host else endpoint.take(28)
}

private fun formatTimestamp(ms: Long): String {
    return runCatching {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(ms))
    }.getOrDefault("")
}
