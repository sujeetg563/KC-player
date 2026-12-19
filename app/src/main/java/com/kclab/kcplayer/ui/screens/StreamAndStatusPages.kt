package com.kclab.kcplayer.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.SubPage
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.VideoSortOption
import com.kclab.kcplayer.VideoViewMode
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.data.model.MediaType
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.util.SystemPermissionHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val LocalSubPageTopBarActionsSetter = androidx.compose.runtime.staticCompositionLocalOf<((@Composable () -> Unit)?) -> Unit> { {} }

@Composable
fun SubPageTopBar(
    title: String,
    onBack: () -> Unit,
    actions: (@Composable () -> Unit)? = null
) {
    val setActions = LocalSubPageTopBarActionsSetter.current
    val latestActions = androidx.compose.runtime.rememberUpdatedState(actions)
    androidx.compose.runtime.DisposableEffect(setActions, actions != null) {
        if (actions != null) {
            setActions { latestActions.value?.invoke() }
        } else {
            setActions(null)
        }
        onDispose {
            setActions(null)
        }
    }
}

@Composable
fun InfoHintIcon(
    title: String,
    message: String
) {
    val themeColors = KCTheme.colors
    var showDialog by remember { mutableStateOf(false) }

    IconButton(
        onClick = { showDialog = true },
        modifier = Modifier
            .size(com.kclab.kcplayer.ui.theme.KCSpacing.MinTouchTarget)
            .testTag("info_hint_icon")
    ) {
        Icon(
            imageVector = AppIcons.Info,
            contentDescription = title,
            tint = themeColors.text,
            modifier = Modifier.size(com.kclab.kcplayer.ui.theme.kcResponsiveIconSize())
        )
    }

    if (showDialog) {
        com.kclab.kcplayer.ui.components.IosAlertSheet(
            onDismissRequest = { showDialog = false },
            icon = {
                Icon(AppIcons.Info, contentDescription = null, tint = themeColors.text, modifier = Modifier.size(24.dp))
            },
            title = {
                Text(title, color = themeColors.text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            },
            text = {
                Text(message, color = themeColors.muted, fontSize = 14.sp, lineHeight = 20.sp)
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text("Got it", color = themeColors.accent, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

// -------------------------------------------------------------
// 1. NETWORK STREAM PAGE
// -------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkStreamPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val themeColors = KCTheme.colors
    val scope = rememberCoroutineScope()
    var urlText by remember { mutableStateOf("") }
    var openAsAudio by remember { mutableStateOf(false) }
    var showNetworkQuickSheet by remember { mutableStateOf(false) }
    var proxyInput by remember(uiState.networkProxy) { mutableStateOf(uiState.networkProxy) }
    var headersInput by remember(uiState.networkCustomHeaders) { mutableStateOf(uiState.networkCustomHeaders) }
    var isLoadingPlaylist by remember { mutableStateOf(false) }
    var loadedPlaylistName by remember { mutableStateOf("") }
    var loadedPlaylistSourceUrl by remember { mutableStateOf("") }
    var loadedPlaylistEntries by remember { mutableStateOf<List<com.kclab.kcplayer.downloader.ProPlaylistEntry>>(emptyList()) }
    var savedPlaylists by remember { mutableStateOf(viewModel.loadSavedStreamPlaylists()) }

    fun loadPlaylistFromInput(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return
        val lines = trimmed.lineSequence().map { it.trim() }.filter { it.startsWith("http", ignoreCase = true) || it.startsWith("rtsp", ignoreCase = true) || it.startsWith("smb", ignoreCase = true) }.toList()
        if (lines.size > 1) {
            val entries = lines.mapIndexed { idx, line ->
                val inferredTitle = line.substringAfterLast("/").substringBefore("?").ifBlank { "Stream ${idx + 1}" }
                com.kclab.kcplayer.downloader.ProPlaylistEntry(
                    id = "multi_${idx}_${line.hashCode()}",
                    title = inferredTitle,
                    url = line
                )
            }
            loadedPlaylistName = "Custom Stream List (${entries.size})"
            loadedPlaylistSourceUrl = lines.first()
            loadedPlaylistEntries = entries
            Toast.makeText(context, "Loaded ${entries.size} streams", Toast.LENGTH_SHORT).show()
            return
        }
        isLoadingPlaylist = true
        scope.launch {
            val parsed = com.kclab.kcplayer.downloader.ProMediaParser.inspectUrl(trimmed)
            isLoadingPlaylist = false
            if (parsed.errorMessage != null) {
                Toast.makeText(context, parsed.errorMessage, Toast.LENGTH_LONG).show()
            } else if (parsed.isPlaylist && parsed.playlistItems.isNotEmpty()) {
                loadedPlaylistName = parsed.playlistName.ifBlank { parsed.title.ifBlank { "Stream Playlist" } }
                loadedPlaylistSourceUrl = trimmed
                loadedPlaylistEntries = parsed.playlistItems
            } else {
                loadedPlaylistName = parsed.title.ifBlank { "Stream" }
                loadedPlaylistSourceUrl = trimmed
                loadedPlaylistEntries = listOf(
                    com.kclab.kcplayer.downloader.ProPlaylistEntry(
                        id = "single_${trimmed.hashCode()}",
                        title = parsed.title.ifBlank { "Stream" },
                        url = trimmed,
                        thumbnailUrl = parsed.thumbnailUrl,
                        uploader = parsed.uploader,
                        durationSeconds = parsed.durationSeconds
                    )
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (themeColors.isLight) Color.Transparent else themeColors.bg)
    ) {
        SubPageTopBar(
            title = "Network Stream",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { showNetworkQuickSheet = true },
                    modifier = Modifier.testTag("network_stream_quick_settings_btn")
                ) {
                    Icon(
                        imageVector = AppIcons.Tune,
                        contentDescription = "Network Stream Quick Settings",
                        tint = themeColors.text
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(bottom = KCSpacing.BottomNavClearance),
            verticalArrangement = Arrangement.spacedBy(KCSpacing.SectionGap)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = themeColors.card),
                    shape = KCShapes.Card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Supported Protocols",
                            color = themeColors.muted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "HTTP" to "http://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                                "HTTPS" to "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                                "HLS .m3u8" to "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
                                "DASH .mpd" to "https://dash.akamaized.net/envivio/EnvivioDash3/manifest.mpd",
                                "RTSP" to "rtsp://192.168.1.10:554/stream",
                                "SMB" to "smb://192.168.1.10/Share/video.mp4",
                                "NFS" to "nfs://192.168.1.10/exports/media.mkv",
                                "WebDAV" to "https://webdav.example.com/media.mp4",
                                "FTP" to "ftp://192.168.1.10:21/media.mp4"
                            ).forEach { (label, template) ->
                                Surface(
                                    shape = KCShapes.Pill,
                                    color = themeColors.card2,
                                    modifier = Modifier
                                        .clip(KCShapes.Pill)
                                        .clickable { urlText = template }
                                ) {
                                    Text(
                                        text = label,
                                        color = themeColors.text,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = urlText,
                            onValueChange = { urlText = it },
                            placeholder = { Text("Stream URL, .m3u/.m3u8 playlist, YouTube playlist, or multi-line URLs", color = themeColors.muted, fontSize = 13.sp) },
                            minLines = 1,
                            maxLines = 4,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = themeColors.accent,
                                unfocusedBorderColor = themeColors.border,
                                focusedTextColor = themeColors.text,
                                unfocusedTextColor = themeColors.text,
                                cursorColor = themeColors.accent
                            ),
                            shape = KCShapes.TextField,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stream_url_input"),
                            trailingIcon = {
                                if (urlText.isNotBlank()) {
                                    IconButton(onClick = { urlText = "" }) {
                                        Icon(AppIcons.Clear, contentDescription = "Clear", tint = themeColors.muted)
                                    }
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = clipboard.primaryClip
                                    if (clip != null && clip.itemCount > 0) {
                                        val pasteText = clip.getItemAt(0).text?.toString() ?: ""
                                        if (pasteText.isNotBlank()) {
                                            urlText = pasteText.trim()
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = themeColors.card2,
                                    contentColor = themeColors.text
                                ),
                                shape = KCShapes.Pill,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(AppIcons.ContentPaste, contentDescription = null, tint = themeColors.text, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Paste", color = themeColors.text, fontWeight = FontWeight.ExtraBold)
                            }

                            Button(
                                onClick = {
                                    val trimmed = urlText.trim()
                                    if (trimmed.isNotBlank()) {
                                        val multiLines = trimmed.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
                                        val looksLikePlaylist = multiLines.size > 1 ||
                                            com.kclab.kcplayer.downloader.ProMediaParser.isYouTubePlaylistUrl(trimmed) ||
                                            trimmed.substringBefore("?").lowercase().endsWith(".m3u")
                                        if (looksLikePlaylist) {
                                            loadPlaylistFromInput(trimmed)
                                        } else {
                                            viewModel.playNetworkStream(trimmed, openAsAudio)
                                        }
                                    }
                                },
                                enabled = urlText.isNotBlank() && !isLoadingPlaylist,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = themeColors.accent,
                                    contentColor = themeColors.onAccent
                                ),
                                shape = KCShapes.Pill,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("play_stream_button")
                            ) {
                                Icon(AppIcons.PlayArrow, contentDescription = null, tint = themeColors.onAccent)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Play", color = themeColors.onAccent, fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = { loadPlaylistFromInput(urlText) },
                            enabled = urlText.isNotBlank() && !isLoadingPlaylist,
                            shape = KCShapes.Pill,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("load_stream_playlist_button")
                        ) {
                            if (isLoadingPlaylist) {
                                CircularProgressIndicator(
                                    color = themeColors.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Loading Playlist...", color = themeColors.accent, fontWeight = FontWeight.Bold)
                            } else {
                                Icon(AppIcons.QueueMusic, contentDescription = null, tint = themeColors.accent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Load Playlist / Preview", color = themeColors.accent, fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Open as Audio", color = themeColors.text, fontSize = 14.sp)
                            com.kclab.kcplayer.ui.components.IosSwitch(
                                checked = openAsAudio,
                                onCheckedChange = { openAsAudio = it }
                            )
                        }
                    }
                }
            }

            // Loaded Playlist Preview Card
            if (loadedPlaylistEntries.isNotEmpty()) {
                item(key = "loaded_stream_playlist_card") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = themeColors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stream_playlist_preview_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = loadedPlaylistName,
                                        color = themeColors.text,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${loadedPlaylistEntries.size} stream item(s)",
                                        color = themeColors.muted,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (loadedPlaylistSourceUrl.isNotBlank()) {
                                            viewModel.saveStreamPlaylist(loadedPlaylistName, loadedPlaylistSourceUrl)
                                            savedPlaylists = viewModel.loadSavedStreamPlaylists()
                                            Toast.makeText(context, "Saved playlist", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Icon(AppIcons.Save, contentDescription = "Save Stream Playlist", tint = themeColors.accent)
                                }
                                IconButton(
                                    onClick = { loadedPlaylistEntries = emptyList() }
                                ) {
                                    Icon(AppIcons.Close, contentDescription = "Close Playlist", tint = themeColors.muted)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        viewModel.playNetworkStreamPlaylist(
                                            playlistName = loadedPlaylistName,
                                            entries = loadedPlaylistEntries,
                                            startIndex = 0,
                                            openAsAudio = openAsAudio
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = themeColors.accent,
                                        contentColor = themeColors.onAccent
                                    ),
                                    shape = KCShapes.Pill,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("stream_playlist_play_all_btn")
                                ) {
                                    Icon(AppIcons.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Play All", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.enqueueProPlaylistDownloads(
                                            playlistName = loadedPlaylistName,
                                            entries = loadedPlaylistEntries,
                                            audioOnlyMode = openAsAudio,
                                            preferredAudioExt = if (openAsAudio) "m4a" else ""
                                        )
                                    },
                                    shape = KCShapes.Pill,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("stream_playlist_download_btn")
                                ) {
                                    Icon(AppIcons.Download, contentDescription = null, tint = themeColors.accent, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Download", color = themeColors.accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp)
                                    .clip(KCShapes.Card)
                                    .background(themeColors.card2)
                                    .padding(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                loadedPlaylistEntries.take(40).forEachIndexed { idx, entry ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(KCShapes.Card)
                                            .clickable {
                                                viewModel.playNetworkStreamPlaylist(
                                                    playlistName = loadedPlaylistName,
                                                    entries = loadedPlaylistEntries,
                                                    startIndex = idx,
                                                    openAsAudio = openAsAudio
                                                )
                                            }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (entry.thumbnailUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = entry.thumbnailUrl,
                                                contentDescription = entry.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .width(56.dp)
                                                    .aspectRatio(16f / 9f)
                                                    .clip(KCShapes.Thumbnail)
                                                    .background(themeColors.card)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(themeColors.card),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "${idx + 1}",
                                                    color = themeColors.accent,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.title,
                                                color = themeColors.text,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (entry.durationSeconds > 0L || entry.uploader.isNotBlank()) {
                                                Text(
                                                    text = buildList {
                                                        if (entry.uploader.isNotBlank()) add(entry.uploader)
                                                        if (entry.durationSeconds > 0L) {
                                                            val s = entry.durationSeconds
                                                            val h = s / 3600L
                                                            val m = (s % 3600L) / 60L
                                                            val sec = s % 60L
                                                            val formatted = if (h > 0L) {
                                                                String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, sec)
                                                            } else {
                                                                String.format(java.util.Locale.US, "%d:%02d", m, sec)
                                                            }
                                                            add(formatted)
                                                        }
                                                    }.joinToString(" • "),
                                                    color = themeColors.muted,
                                                    fontSize = 11.sp,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                viewModel.playNetworkStreamPlaylist(
                                                    playlistName = loadedPlaylistName,
                                                    entries = loadedPlaylistEntries,
                                                    startIndex = idx,
                                                    openAsAudio = openAsAudio
                                                )
                                            }
                                        ) {
                                            Icon(AppIcons.PlayArrow, contentDescription = "Play Item", tint = themeColors.accent)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Saved Stream Playlists
            if (savedPlaylists.isNotEmpty()) {
                item(key = "saved_stream_playlists_header") {
                    Text(
                        text = "Saved Stream Playlists (${savedPlaylists.size})",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = themeColors.text
                    )
                }
                items(savedPlaylists, key = { "saved_pl_${it.second}" }) { (plName, plUrl) ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = themeColors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .clickable {
                                urlText = plUrl
                                loadPlaylistFromInput(plUrl)
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(themeColors.accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(AppIcons.QueueMusic, contentDescription = null, tint = themeColors.accent, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(plName, color = themeColors.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(plUrl, color = themeColors.muted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(
                                onClick = {
                                    viewModel.removeSavedStreamPlaylist(plUrl)
                                    savedPlaylists = viewModel.loadSavedStreamPlaylists()
                                }
                            ) {
                                Icon(AppIcons.Delete, contentDescription = "Delete Saved Playlist", tint = themeColors.muted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent Streams",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = themeColors.text
                    )
                    if (uiState.recentStreamUrls.isNotEmpty()) {
                        IconButton(onClick = { viewModel.clearRecentStreamUrls() }) {
                            Icon(AppIcons.Delete, contentDescription = "Clear recent", tint = themeColors.muted)
                        }
                    }
                }
            }

            if (uiState.recentStreamUrls.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No recent stream URLs", color = themeColors.muted, fontSize = 14.sp)
                    }
                }
            } else {
                items(uiState.recentStreamUrls) { streamUrl ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = themeColors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .clickable {
                                urlText = streamUrl
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(themeColors.card2),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(AppIcons.Language, contentDescription = null, tint = themeColors.text.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = streamUrl,
                                color = themeColors.text,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { viewModel.removeRecentStreamUrl(streamUrl) }) {
                                Icon(AppIcons.Clear, contentDescription = "Remove", tint = themeColors.muted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNetworkQuickSheet) {
        com.kclab.kcplayer.ui.components.IosModalBottomSheet(
            onDismissRequest = { showNetworkQuickSheet = false },
            scrollable = true
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                com.kclab.kcplayer.ui.components.KCSheetHeader(
                    title = "Network & Protocol Settings",
                    onClose = { showNetworkQuickSheet = false }
                )
                Text(
                    text = "SMB / NFS / WebDAV / FTP / HTTP buffer, cache, proxy, and reconnect tuning.",
                    color = themeColors.muted,
                    fontSize = 13.sp
                )

                Column {
                    Text(
                        text = "Stream Read-Ahead Buffer: ${uiState.networkBufferMs / 1000}s",
                        color = themeColors.text,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Slider(
                        value = uiState.networkBufferMs.toFloat(),
                        onValueChange = { viewModel.setNetworkProConfig(bufferMs = it.toInt()) },
                        valueRange = 5000f..300000f,
                        colors = SliderDefaults.colors(
                            thumbColor = themeColors.accent,
                            activeTrackColor = themeColors.accent
                        )
                    )
                }

                Column {
                    Text(
                        text = "Disk Stream Cache: ${uiState.networkCacheMb} MB",
                        color = themeColors.text,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Slider(
                        value = uiState.networkCacheMb.toFloat(),
                        onValueChange = { viewModel.setNetworkProConfig(cacheMb = it.toInt()) },
                        valueRange = 16f..2048f,
                        colors = SliderDefaults.colors(
                            thumbColor = themeColors.accent,
                            activeTrackColor = themeColors.accent
                        )
                    )
                }

                Column {
                    Text(
                        text = "Auto-Reconnect Attempts: ${uiState.networkReconnectAttempts}",
                        color = themeColors.text,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Slider(
                        value = uiState.networkReconnectAttempts.toFloat(),
                        onValueChange = { viewModel.setNetworkProConfig(reconnectAttempts = it.toInt()) },
                        valueRange = 0f..15f,
                        steps = 14,
                        colors = SliderDefaults.colors(
                            thumbColor = themeColors.accent,
                            activeTrackColor = themeColors.accent
                        )
                    )
                }

                OutlinedTextField(
                    value = proxyInput,
                    onValueChange = { proxyInput = it },
                    label = { Text("HTTP / SOCKS Proxy (optional)", fontSize = 12.sp) },
                    placeholder = { Text("http://127.0.0.1:8080", fontSize = 12.sp) },
                    singleLine = true,
                    shape = KCShapes.TextField,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = headersInput,
                    onValueChange = { headersInput = it },
                    label = { Text("Custom Headers (Key:Value;...)", fontSize = 12.sp) },
                    placeholder = { Text("User-Agent:KCPlayer;Referer:https://...", fontSize = 12.sp) },
                    singleLine = true,
                    shape = KCShapes.TextField,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            showNetworkQuickSheet = false
                            viewModel.navigateToSubPage(SubPage.SETTINGS_NETWORK_PRO)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = themeColors.card2,
                            contentColor = themeColors.text
                        ),
                        shape = KCShapes.Pill,
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Text("Full Engine", color = themeColors.text, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Button(
                        onClick = {
                            viewModel.setNetworkProConfig(
                                proxy = proxyInput.trim(),
                                customHeaders = headersInput.trim()
                            )
                            Toast.makeText(context, "Network stream settings saved", Toast.LENGTH_SHORT).show()
                            showNetworkQuickSheet = false
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = themeColors.accent,
                            contentColor = themeColors.onAccent
                        ),
                        shape = KCShapes.Pill,
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Text("Apply", color = themeColors.onAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// 2. STATUS SAVER PAGE
// -------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusSaverPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val themeColors = KCTheme.colors
    val scope = rememberCoroutineScope()
    var isRefreshing by remember { mutableStateOf(false) }
    var previewImageItem by remember { mutableStateOf<com.kclab.kcplayer.StatusItem?>(null) }

    val statusFolderLauncher = rememberLauncherForActivityResult(
        contract = SystemPermissionHelper.OpenDocumentTreeFromGeneralStorage(
            SystemPermissionHelper.WHATSAPP_STATUS_INITIAL_URI
        )
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.setWhatsAppStatusFolderUri(treeUri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadWhatsAppStatuses()
    }

    val allStatuses = uiState.statusItems
    val hasFolderAccess = remember(uiState.whatsappStatusFolderUri, allStatuses) {
        viewModel.hasValidStatusFolderAccess() ||
            SystemPermissionHelper.hasAllFilesAccess(context) ||
            allStatuses.isNotEmpty()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (themeColors.isLight) Color.Transparent else themeColors.bg)
    ) {
        SubPageTopBar(
            title = "WhatsApp Status Saver",
            onBack = onBack,
            actions = {
                TextButton(
                    onClick = {
                        val waIntent = context.packageManager.getLaunchIntentForPackage("com.whatsapp")
                            ?: context.packageManager.getLaunchIntentForPackage("com.whatsapp.w4b")
                        if (waIntent != null) {
                            context.startActivity(waIntent)
                        } else {
                            val initialUri = try {
                                Uri.parse(SystemPermissionHelper.WHATSAPP_STATUS_INITIAL_URI)
                            } catch (_: Exception) {
                                null
                            }
                            statusFolderLauncher.launch(initialUri)
                        }
                    },
                    modifier = Modifier.testTag("open_status_top_button")
                ) {
                    Icon(
                        AppIcons.FolderOpen,
                        contentDescription = "Open Status",
                        tint = themeColors.text,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "Open Status",
                        color = themeColors.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                InfoHintIcon(
                    title = "Status Saver Help",
                    message = "View statuses in WhatsApp first, then pull down on this screen to refresh. Only statuses from the WhatsApp .Statuses folder are shown."
                )
            }
        )

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                scope.launch {
                    isRefreshing = true
                    viewModel.loadWhatsAppStatuses()
                    delay(500)
                    isRefreshing = false
                }
            },
            modifier = Modifier.fillMaxSize()
        ) {
            if (!hasFolderAccess && allStatuses.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(themeColors.card2),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(AppIcons.FolderOpen, contentDescription = null, tint = themeColors.text.copy(alpha = 0.85f), modifier = Modifier.size(36.dp))
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "One-Time Status Folder Access",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = themeColors.text
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Grant All Files Access or select the WhatsApp .Statuses folder once. KC Player will load photos and videos automatically.",
                            fontSize = 13.sp,
                            color = themeColors.muted,
                            lineHeight = 18.sp
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                SystemPermissionHelper.openAllFilesAccessSettings(context)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = themeColors.accent,
                                contentColor = themeColors.onAccent
                            ),
                            shape = KCShapes.Pill,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("grant_status_all_files_button")
                        ) {
                            Icon(AppIcons.FolderOpen, contentDescription = null, tint = themeColors.onAccent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Allow All Files Access", color = themeColors.onAccent, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                val initialUri = try {
                                    Uri.parse(SystemPermissionHelper.WHATSAPP_STATUS_INITIAL_URI)
                                } catch (_: Exception) {
                                    null
                                }
                                statusFolderLauncher.launch(initialUri)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = themeColors.card2,
                                contentColor = themeColors.text
                            ),
                            shape = KCShapes.Pill,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("grant_status_folder_button")
                        ) {
                            Icon(AppIcons.FolderOpen, contentDescription = null, tint = themeColors.text)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Or Pick .Statuses Folder", color = themeColors.text, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            } else if (allStatuses.isEmpty()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(1),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(32.dp)
                ) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 80.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(themeColors.card2),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(AppIcons.Download, contentDescription = null, tint = themeColors.text.copy(alpha = 0.85f), modifier = Modifier.size(32.dp))
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                "No Statuses Found Yet",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = themeColors.text
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "View a status in WhatsApp, then swipe down here to refresh.",
                                fontSize = 13.sp,
                                color = themeColors.muted
                            )
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = KCSpacing.ScreenHorizontal, vertical = 8.dp),
                    contentPadding = PaddingValues(bottom = KCSpacing.BottomNavClearance),
                    horizontalArrangement = Arrangement.spacedBy(KCSpacing.ItemGap),
                    verticalArrangement = Arrangement.spacedBy(KCSpacing.ItemGap)
                ) {
                    items(allStatuses, key = { it.id }) { item ->
                        val resolvedUriString = item.uri.ifBlank { item.file?.let { Uri.fromFile(it).toString() } ?: "" }
                        val resolvedModel: Any = item.file ?: Uri.parse(resolvedUriString)
                        val resolvedName = item.displayName.ifBlank { item.file?.name ?: "WhatsApp_Status" }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = themeColors.card),
                            shape = KCShapes.Card,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.75f)
                                .clip(KCShapes.Card)
                                .clickable {
                                    if (item.isVideo) {
                                        val media = MediaItem(
                                            id = "status_${item.id.hashCode()}",
                                            title = resolvedName,
                                            uri = resolvedUriString,
                                            filePath = item.file?.absolutePath ?: "",
                                            durationMs = 0L,
                                            sizeBytes = item.file?.length() ?: 0L,
                                            mediaType = MediaType.VIDEO
                                        )
                                        viewModel.playVideoInList(media, listOf(media), resume = false)
                                    } else {
                                        previewImageItem = item
                                    }
                                }
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                if (item.isVideo) {
                                    com.kclab.kcplayer.ui.components.VideoThumbnail(
                                        uri = Uri.parse(resolvedUriString),
                                        mediaId = 0L,
                                        filePath = item.file?.absolutePath ?: "",
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    AsyncImage(
                                        model = resolvedModel,
                                        contentDescription = resolvedName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                if (item.isVideo) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .background(Color.Black.copy(alpha = 0.6f), KCShapes.Pill)
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            AppIcons.Videocam,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }

                                // Bottom actions bar
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(Color.Black.copy(alpha = 0.65f))
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (item.isSaved) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp)) {
                                            Icon(AppIcons.CheckCircle, contentDescription = "Saved", tint = themeColors.text, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text("Saved", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                    } else {
                                        IconButton(
                                            onClick = {
                                                viewModel.saveStatusItem(item)
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(AppIcons.Download, contentDescription = "Save", tint = Color.White, modifier = Modifier.size(18.dp))
                                        }
                                    }

                                    // Open Status button
                                    Surface(
                                        shape = KCShapes.Pill,
                                        color = themeColors.accent.copy(alpha = 0.88f),
                                        modifier = Modifier
                                            .clip(KCShapes.Pill)
                                            .clickable {
                                                if (item.isVideo) {
                                                    val media = MediaItem(
                                                        id = "status_${item.id.hashCode()}",
                                                        title = resolvedName,
                                                        uri = resolvedUriString,
                                                        filePath = item.file?.absolutePath ?: "",
                                                        durationMs = 0L,
                                                        sizeBytes = item.file?.length() ?: 0L,
                                                        mediaType = MediaType.VIDEO
                                                    )
                                                    viewModel.playVideoInList(media, listOf(media), resume = false)
                                                } else {
                                                    previewImageItem = item
                                                }
                                            }
                                            .testTag("open_status_item_${item.id.hashCode()}")
                                    ) {
                                        Text(
                                            text = "Open",
                                            color = Color.Black,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            try {
                                                val shareUri = SystemPermissionHelper.toShareableUri(
                                                    context = context,
                                                    rawUri = resolvedUriString,
                                                    filePath = item.file?.absolutePath ?: ""
                                                ) ?: return@IconButton
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = if (item.isVideo) "video/*" else "image/*"
                                                    putExtra(Intent.EXTRA_STREAM, shareUri)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(Intent.createChooser(shareIntent, "Share Status"))
                                            } catch (_: Exception) {
                                                Toast.makeText(context, "Unable to share status", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(AppIcons.Share, contentDescription = "Share", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    previewImageItem?.let { item ->
        val resolvedUriString = item.uri.ifBlank { item.file?.let { Uri.fromFile(it).toString() } ?: "" }
        val resolvedModel: Any = item.file ?: Uri.parse(resolvedUriString)
        val resolvedName = item.displayName.ifBlank { item.file?.name ?: "WhatsApp Status" }

        com.kclab.kcplayer.ui.components.IosAlertSheet(
            onDismissRequest = { previewImageItem = null },
            scrollable = false,
            title = {
                Text(
                    resolvedName,
                    color = themeColors.text,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .clip(KCShapes.Card)
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = resolvedModel,
                        contentDescription = resolvedName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!item.isSaved) {
                            viewModel.saveStatusItem(item)
                        }
                        previewImageItem = null
                    },
                    enabled = !item.isSaved,
                    colors = ButtonDefaults.buttonColors(containerColor = themeColors.accent, contentColor = themeColors.onAccent),
                    shape = KCShapes.Pill
                ) {
                    Text(if (item.isSaved) "Already Saved" else "Save to Gallery", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { previewImageItem = null }) {
                    Text("Close", color = themeColors.muted)
                }
            }
        )
    }
}

// -------------------------------------------------------------
// SHARED TOOLBAR: GRID / LIST TOGGLE + GRID SIZE + SORT
// -------------------------------------------------------------
@Composable
fun MediaGridSortToolbar(
    title: String,
    viewMode: VideoViewMode,
    gridColumns: Int,
    sortOption: VideoSortOption,
    onToggleViewMode: () -> Unit,
    onCycleGridColumns: () -> Unit,
    onSelectSortOption: (VideoSortOption) -> Unit,
    trailingExtra: @Composable () -> Unit = {}
) {
    val themeColors = KCTheme.colors
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = themeColors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            trailingExtra()

            // 1. Grid / List View Mode Icon Button
            Surface(
                shape = KCShapes.Circle,
                color = themeColors.card,
                modifier = Modifier
                    .size(34.dp)
                    .clip(KCShapes.Circle)
                    .clickable { onToggleViewMode() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (viewMode == VideoViewMode.GRID) AppIcons.List else AppIcons.GridView,
                        contentDescription = "Toggle Grid or List",
                        tint = themeColors.text,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 2. Grid Size (Columns) Icon Button
            if (viewMode == VideoViewMode.GRID) {
                Surface(
                    shape = KCShapes.Pill,
                    color = themeColors.card,
                    modifier = Modifier
                        .height(34.dp)
                        .clip(KCShapes.Pill)
                        .clickable { onCycleGridColumns() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = AppIcons.GridOn,
                            contentDescription = "Grid Size",
                            tint = themeColors.text,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "${gridColumns}x",
                            color = themeColors.text,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // 3. Sort Button & Dropdown
            Box {
                Surface(
                    shape = KCShapes.Circle,
                    color = themeColors.card,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(KCShapes.Circle)
                        .clickable { sortMenuExpanded = true }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = AppIcons.Sort,
                            contentDescription = "Sort",
                            tint = themeColors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (sortMenuExpanded) {
                    com.kclab.kcplayer.ui.components.IosActionSheet(
                        onDismissRequest = { sortMenuExpanded = false },
                        title = "Sort Media",
                        actions = VideoSortOption.entries.map { option ->
                            val sortIcon = when (option) {
                                VideoSortOption.DATE_DESC -> AppIcons.History
                                VideoSortOption.DATE_ASC -> AppIcons.ArrowUpward
                                VideoSortOption.NAME_ASC -> AppIcons.Sort
                                VideoSortOption.NAME_DESC -> AppIcons.SwapVert
                                VideoSortOption.DURATION_DESC -> AppIcons.Timer
                                VideoSortOption.DURATION_ASC -> AppIcons.Speed
                                VideoSortOption.SIZE_DESC -> AppIcons.Storage
                                VideoSortOption.SIZE_ASC -> AppIcons.Folder
                            }
                            com.kclab.kcplayer.ui.components.IosSheetAction(
                                label = option.displayName,
                                icon = sortIcon,
                                isSelected = sortOption == option,
                                onClick = { onSelectSortOption(option) }
                            )
                        }
                    )
                }
            }
        }
    }
}

fun sortMediaItemsList(items: List<MediaItem>, sortOption: VideoSortOption): List<MediaItem> {
    return when (sortOption) {
        VideoSortOption.DATE_DESC -> items.sortedByDescending { it.dateAdded }
        VideoSortOption.DATE_ASC -> items.sortedBy { it.dateAdded }
        VideoSortOption.NAME_ASC -> items.sortedBy { it.title.lowercase() }
        VideoSortOption.NAME_DESC -> items.sortedByDescending { it.title.lowercase() }
        VideoSortOption.DURATION_DESC -> items.sortedByDescending { it.durationMs }
        VideoSortOption.DURATION_ASC -> items.sortedBy { it.durationMs }
        VideoSortOption.SIZE_DESC -> items.sortedByDescending { it.sizeBytes }
        VideoSortOption.SIZE_ASC -> items.sortedBy { it.sizeBytes }
    }
}
