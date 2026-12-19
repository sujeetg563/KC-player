package com.kclab.kcplayer.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.SubPage
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.data.model.MediaType
import com.kclab.kcplayer.ui.components.formatTime
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.util.LanShareAndCastHelper
import com.kclab.kcplayer.util.SystemPermissionHelper

@Composable
fun ShareReceivePage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val themeColors = KCTheme.colors
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("SEND") }
    val isServerRunning by LanShareAndCastHelper.isServerRunning.collectAsState()
    val serverUrl by LanShareAndCastHelper.serverUrl.collectAsState()
    val allVideos by viewModel.allVideos.collectAsState()
    val allAudios by viewModel.allAudios.collectAsState()
    val libraryCandidates = remember(allVideos, allAudios) { (allVideos + allAudios).take(40) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var pickedExternalItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var receiveUrl by remember { mutableStateOf("") }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val mapped = uris.mapIndexed { idx, uri ->
                val name = uri.lastPathSegment?.substringAfterLast("/") ?: "File_${idx + 1}"
                val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                MediaItem(
                    id = "lan_pick_${uri.hashCode()}",
                    title = name,
                    fileName = name,
                    uri = uri.toString(),
                    mimeType = mime,
                    format = name.substringAfterLast('.', "FILE").uppercase(),
                    mediaType = if (mime.startsWith("audio")) MediaType.AUDIO else MediaType.VIDEO
                )
            }
            pickedExternalItems = (pickedExternalItems + mapped).distinctBy { it.uri }
        }
    }

    val activeShareList = remember(selectedIds, libraryCandidates, pickedExternalItems) {
        libraryCandidates.filter { it.id in selectedIds } + pickedExternalItems
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (themeColors.isLight) Color.Transparent else themeColors.bg)
    ) {
        SubPageTopBar(
            title = "LAN File Share",
            onBack = onBack,
            actions = {
                if (isServerRunning) {
                    Surface(
                        shape = KCShapes.Pill,
                        color = themeColors.iosRed.copy(alpha = 0.14f),
                        modifier = Modifier
                            .clip(KCShapes.Pill)
                            .clickable { LanShareAndCastHelper.stopHttpShareServer() }
                            .testTag("lan_top_stop_button")
                    ) {
                        Text(
                            text = "Stop Server",
                            color = Color(0xFFEF4444),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }
                InfoHintIcon(
                    title = "LAN HTTP File Share",
                    message = "Start a local HTTP server on port 8899 over Wi-Fi or Hotspot, or share local video/audio files directly with Android's System Share Sheet."
                )
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (mode == "SEND") themeColors.accent else themeColors.card
                        ),
                        shape = KCShapes.Pill,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(KCShapes.Pill)
                            .clickable { mode = "SEND" }
                            .testTag("lan_mode_send")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                AppIcons.ArrowForward,
                                contentDescription = null,
                                tint = if (mode == "SEND") themeColors.onAccent else themeColors.text,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Share (Server)",
                                color = if (mode == "SEND") themeColors.onAccent else themeColors.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (mode == "RECEIVE") themeColors.accent else themeColors.card
                        ),
                        shape = KCShapes.Pill,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(KCShapes.Pill)
                            .clickable { mode = "RECEIVE" }
                            .testTag("lan_mode_receive")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                AppIcons.Download,
                                contentDescription = null,
                                tint = if (mode == "RECEIVE") themeColors.onAccent else themeColors.text,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Receive (Client)",
                                color = if (mode == "RECEIVE") themeColors.onAccent else themeColors.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (mode == "SEND") {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = themeColors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 250.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isServerRunning) "HTTP Share Server Active" else "Local Wi-Fi HTTP Server",
                                    color = themeColors.text,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${activeShareList.size} selected",
                                    color = themeColors.accent,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                            Text(
                                text = "Serve selected media over local Wi-Fi or Hotspot so nearby devices can stream or download directly in any browser (port 8899).",
                                color = themeColors.muted,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )

                            if (isServerRunning && serverUrl.isNotBlank()) {
                                Surface(
                                    color = themeColors.card2,
                                    shape = KCShapes.Card,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Open in Browser / Sender URL", color = themeColors.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Text(serverUrl, color = themeColors.accent, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                                        }
                                        IconButton(
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                cm.setPrimaryClip(ClipData.newPlainText("KC Share URL", serverUrl))
                                                Toast.makeText(context, "URL copied", Toast.LENGTH_SHORT).show()
                                            }
                                        ) {
                                            Icon(AppIcons.ContentCopy, contentDescription = "Copy URL", tint = themeColors.text)
                                        }
                                    }
                                }

                                val qrMatrix = remember(serverUrl) {
                                    com.kclab.kcplayer.util.SimpleQrEncoder.encode(serverUrl)
                                }
                                if (qrMatrix != null) {
                                    Surface(
                                        shape = KCShapes.Card,
                                        color = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.CenterHorizontally)
                                            .testTag("lan_share_qr_code")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            androidx.compose.foundation.Canvas(
                                                modifier = Modifier.size(164.dp)
                                            ) {
                                                val n = qrMatrix.size
                                                val cell = size.width / n.toFloat()
                                                for (r in 0 until n) {
                                                    for (c in 0 until n) {
                                                        if (qrMatrix[r][c]) {
                                                            drawRect(
                                                                color = Color.Black,
                                                                topLeft = androidx.compose.ui.geometry.Offset(c * cell, r * cell),
                                                                size = androidx.compose.ui.geometry.Size(cell + 0.5f, cell + 0.5f)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "Scan to open in browser",
                                                color = Color(0xFF1A1C2E),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { filePicker.launch(arrayOf("*/*")) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = themeColors.card2,
                                        contentColor = themeColors.text
                                    ),
                                    shape = KCShapes.Pill,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("lan_pick_files_button")
                                ) {
                                    Icon(AppIcons.FolderOpen, contentDescription = null, tint = themeColors.text, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pick Files", color = themeColors.text, fontSize = 12.5.sp)
                                }

                                Button(
                                    onClick = {
                                        if (isServerRunning) {
                                            LanShareAndCastHelper.stopHttpShareServer()
                                        } else {
                                            val itemsToShare = activeShareList.ifEmpty { libraryCandidates.take(10) }
                                            LanShareAndCastHelper.startHttpShareServer(context, scope, itemsToShare)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isServerRunning) Color(0xFFEF4444) else themeColors.accent,
                                        contentColor = if (isServerRunning) Color.White else themeColors.onAccent
                                    ),
                                    shape = KCShapes.Pill,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("lan_toggle_server_button")
                                ) {
                                    val btnTint = if (isServerRunning) Color.White else themeColors.onAccent
                                    Icon(
                                        if (isServerRunning) AppIcons.Clear else AppIcons.Wifi,
                                        contentDescription = null,
                                        tint = btnTint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isServerRunning) "Stop Server" else "Start Server", color = btnTint, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                }
                            }

                            Button(
                                onClick = {
                                    val firstItem = activeShareList.firstOrNull() ?: libraryCandidates.firstOrNull()
                                    if (firstItem != null) {
                                        SystemPermissionHelper.shareMediaFile(
                                            context = context,
                                            rawUri = firstItem.uri,
                                            filePath = firstItem.filePath,
                                            title = firstItem.title,
                                            mimeType = firstItem.mimeType.ifBlank {
                                                if (firstItem.mediaType == MediaType.AUDIO) "audio/*" else "video/*"
                                            }
                                        )
                                    } else {
                                        Toast.makeText(context, "Select or pick a file to share", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = themeColors.card2,
                                    contentColor = themeColors.text
                                ),
                                shape = KCShapes.Pill,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .testTag("lan_system_share_button")
                            ) {
                                Icon(AppIcons.Share, contentDescription = null, tint = themeColors.text, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "System Share",
                                    color = themeColors.text,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (isServerRunning && serverUrl.isNotBlank()) {
                                Button(
                                    onClick = {
                                        try {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, "Open in browser or KC Player: $serverUrl")
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, "Share LAN Link"))
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "No compatible sharing app found", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = themeColors.card2,
                                        contentColor = themeColors.text
                                    ),
                                    shape = KCShapes.Pill,
                                    modifier = Modifier.fillMaxWidth().height(46.dp)
                                ) {
                                    Icon(AppIcons.Share, contentDescription = null, tint = themeColors.text, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share Server URL", color = themeColors.text, fontSize = 12.5.sp)
                                }
                            }
                        }
                    }
                }

                if (pickedExternalItems.isNotEmpty()) {
                    item {
                        Text("Picked Files (${pickedExternalItems.size})", color = themeColors.text, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    }
                    items(pickedExternalItems, key = { it.id }) { ext ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = themeColors.card),
                            shape = KCShapes.Card,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(ext.title, color = themeColors.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        SystemPermissionHelper.shareMediaFile(
                                            context = context,
                                            rawUri = ext.uri,
                                            filePath = ext.filePath,
                                            title = ext.title,
                                            mimeType = ext.mimeType.ifBlank { "video/*" }
                                        )
                                    }
                                ) {
                                    Icon(AppIcons.Share, contentDescription = "Share File", tint = themeColors.text, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { pickedExternalItems = pickedExternalItems.filterNot { it.id == ext.id } }) {
                                    Icon(AppIcons.Clear, contentDescription = "Remove", tint = themeColors.muted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                item {
                    Text("Quick-Select Library Media", color = themeColors.text, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                }
                items(libraryCandidates, key = { it.id }) { item ->
                    val checked = item.id in selectedIds
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (checked) themeColors.accent.copy(alpha = 0.12f) else themeColors.card
                        ),
                        shape = KCShapes.Card,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .clickable {
                                selectedIds = if (checked) selectedIds - item.id else selectedIds + item.id
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedIds = if (checked) selectedIds - item.id else selectedIds + item.id
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, color = themeColors.text, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${item.format} • ${formatTime(item.durationMs)}", color = themeColors.muted, fontSize = 11.sp)
                            }
                            IconButton(
                                onClick = {
                                    SystemPermissionHelper.shareMediaFile(
                                        context = context,
                                        rawUri = item.uri,
                                        filePath = item.filePath,
                                        title = item.title,
                                        mimeType = item.mimeType.ifBlank {
                                            if (item.mediaType == MediaType.AUDIO) "audio/*" else "video/*"
                                        }
                                    )
                                }
                            ) {
                                Icon(AppIcons.Share, contentDescription = "Share File", tint = themeColors.text, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            } else {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = themeColors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Connect to Sender HTTP URL", color = themeColors.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                "Enter the direct file URL displayed by the sender (for example http://192.168.1.5:8899/s/<token>/file/0) to stream or download.",
                                color = themeColors.muted,
                                fontSize = 12.5.sp
                            )
                            OutlinedTextField(
                                value = receiveUrl,
                                onValueChange = { receiveUrl = it },
                                placeholder = { Text("http://192.168.1.5:8899/s/<token>/file/0", color = themeColors.muted) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = themeColors.accent,
                                    unfocusedBorderColor = themeColors.border,
                                    focusedTextColor = themeColors.text,
                                    unfocusedTextColor = themeColors.text,
                                    cursorColor = themeColors.accent
                                ),
                                shape = KCShapes.TextField,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (receiveUrl.isNotBlank()) {
                                            viewModel.playNetworkStream(receiveUrl.trim(), false)
                                        }
                                    },
                                    enabled = receiveUrl.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = themeColors.card2,
                                        contentColor = themeColors.text
                                    ),
                                    shape = KCShapes.Pill,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(AppIcons.PlayArrow, contentDescription = null, tint = themeColors.text, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Stream", color = themeColors.text)
                                }
                                Button(
                                    onClick = {
                                        if (receiveUrl.isNotBlank()) {
                                            viewModel.startDownload(receiveUrl.trim())
                                            viewModel.navigateToSubPage(SubPage.DOWNLOAD_QUEUE)
                                        }
                                    },
                                    enabled = receiveUrl.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = themeColors.accent,
                                        contentColor = themeColors.onAccent
                                    ),
                                    shape = KCShapes.Pill,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(AppIcons.Download, contentDescription = null, tint = themeColors.onAccent, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Download", color = themeColors.onAccent, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
