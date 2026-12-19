package com.kclab.kcplayer.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.kclab.kcplayer.DownloadStatusType
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.SubPage
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.downloader.MultiThreadDownloadEngine
import com.kclab.kcplayer.downloader.ProAudioTrackOption
import com.kclab.kcplayer.downloader.ProMediaParser
import com.kclab.kcplayer.downloader.ProParsedMedia
import com.kclab.kcplayer.downloader.ProPlaylistEntry
import com.kclab.kcplayer.downloader.ProSubtitleOption
import com.kclab.kcplayer.downloader.ProVideoStreamOption
import com.kclab.kcplayer.ui.components.IosSwitch
import com.kclab.kcplayer.ui.components.formatTime
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCTheme
import kotlinx.coroutines.launch
import java.util.Locale

private data class PlaylistQualityChoice(
    val id: String,
    val label: String,
    val maxHeight: Int = 0, // 0 = Best Available
    val isAudioOnly: Boolean = false,
    val preferredAudioExt: String = ""
)

/**
 * Video Downloader (accessible inside the Tools tab).
 * Dynamic stream & playlist parser: displays ONLY real discovered streams, audio tracks,
 * subtitles, chapters, playlists (with global quality & format selector), and HD thumbnails.
 */
@Composable
fun ProDownloadPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit,
    showSettingsSheet: Boolean = false,
    onDismissSettingsSheet: () -> Unit = {}
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var urlInput by remember { mutableStateOf(uiState.pendingDownloaderUrl) }
    var clipboardDetectedUrl by remember { mutableStateOf<String?>(null) }
    var dismissedClipboardUrl by remember { mutableStateOf<String?>(null) }

    fun scanClipboardForUrl() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = cm.primaryClip ?: return
        if (clip.itemCount <= 0) return
        val text = clip.getItemAt(0).coerceToText(context)?.toString()?.trim().orEmpty()
        val valid = ProMediaParser.validateHttpUrl(text)
        if (valid != null && valid != dismissedClipboardUrl && valid != urlInput.trim()) {
            clipboardDetectedUrl = valid
        } else if (valid == null) {
            clipboardDetectedUrl = null
        }
    }

    LaunchedEffect(uiState.pendingDownloaderUrl) {
        scanClipboardForUrl()
        val pending = uiState.pendingDownloaderUrl
        if (pending.isNotBlank()) {
            urlInput = pending
            viewModel.inspectProDownloadUrl(pending)
            viewModel.consumePendingDownloaderUrl()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scanClipboardForUrl()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val canvasBg = if (colors.isLight) Color.Transparent else colors.bg
    val activeCount = uiState.downloadTasks.count { it.statusType.isActiveOrPending }
    val completedCount = uiState.downloadTasks.count { it.statusType == DownloadStatusType.COMPLETED }
    val totalSpeedBps = uiState.downloadTasks
        .filter { it.statusType == DownloadStatusType.DOWNLOADING }
        .sumOf { it.speedBytesPerSec }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .testTag("pro_download_page")
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = KCSpacing.ScreenHorizontal,
                end = KCSpacing.ScreenHorizontal,
                top = 8.dp,
                bottom = KCSpacing.BottomNavClearance
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Compact Clipboard Link Detector Banner
            item(key = "clipboard_banner") {
                AnimatedVisibility(visible = clipboardDetectedUrl != null) {
                    val detected = clipboardDetectedUrl ?: return@AnimatedVisibility
                    Surface(
                        shape = KCShapes.Card,
                        color = colors.accent.copy(alpha = if (colors.isLight) 0.10f else 0.18f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .clickable {
                                urlInput = detected
                                clipboardDetectedUrl = null
                                viewModel.inspectProDownloadUrl(detected)
                            }
                            .testTag("clipboard_detector_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = AppIcons.ContentPaste,
                                contentDescription = "Fetch Copied Link",
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Copied link detected • Tap to Fetch",
                                    color = colors.accent,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = detected,
                                    color = colors.muted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    dismissedClipboardUrl = detected
                                    clipboardDetectedUrl = null
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Close,
                                    contentDescription = "Dismiss Banner",
                                    tint = colors.muted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // URL Input & Dynamic Inspect Card
            item(key = "url_input_card") {
                Surface(
                    shape = KCShapes.Card,
                    color = colors.card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            placeholder = {
                                Text(
                                    "Paste video, playlist, .mp4, or .m3u8 URL...",
                                    color = colors.muted,
                                    fontSize = 13.5.sp
                                )
                            },
                            singleLine = true,
                            shape = KCShapes.TextField,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.border,
                                focusedTextColor = colors.text,
                                unfocusedTextColor = colors.text,
                                cursorColor = colors.accent
                            ),
                            trailingIcon = {
                                if (urlInput.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            urlInput = ""
                                            viewModel.clearProParsedMedia()
                                        }
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Clear,
                                            contentDescription = "Clear URL",
                                            tint = colors.muted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            val text = cm?.primaryClip?.takeIf { it.itemCount > 0 }
                                                ?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                                            if (text.isNotBlank()) {
                                                urlInput = text
                                                viewModel.inspectProDownloadUrl(text)
                                            } else {
                                                Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.ContentPaste,
                                            contentDescription = "Paste Link",
                                            tint = colors.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pro_download_url_input")
                        )

                        Button(
                            onClick = {
                                val trimmed = urlInput.trim()
                                if (trimmed.isBlank()) {
                                    Toast.makeText(context, "Paste a valid media URL first", Toast.LENGTH_SHORT).show()
                                } else {
                                    viewModel.inspectProDownloadUrl(trimmed)
                                }
                            },
                            enabled = !uiState.isInspectingProUrl,
                            shape = KCShapes.Pill,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("pro_fetch_streams_button")
                        ) {
                            if (uiState.isInspectingProUrl) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Inspecting Available Streams...", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                            } else {
                                Icon(
                                    imageVector = AppIcons.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Fetch Available Streams", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }

            // Quick link to Downloads Queue & History
            item(key = "open_queue_shortcut_row") {
                Surface(
                    shape = KCShapes.Card,
                    color = colors.card,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KCShapes.Card)
                        .clickable { viewModel.navigateToSubPage(SubPage.DOWNLOAD_QUEUE) }
                        .testTag("open_download_queue_shortcut")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(KCShapes.Circle)
                                .background(colors.accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.Download,
                                contentDescription = "Downloads Queue",
                                tint = colors.accent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Downloads Queue & History",
                                color = colors.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            val speedText = MultiThreadDownloadEngine.formatSpeed(totalSpeedBps)
                            val sub = buildList {
                                add("$activeCount active")
                                add("$completedCount completed")
                                if (speedText.isNotBlank()) add(speedText)
                            }.joinToString(" • ")
                            Text(
                                text = sub,
                                color = if (activeCount > 0) colors.accent else colors.muted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Icon(
                            imageVector = AppIcons.ChevronRight,
                            contentDescription = null,
                            tint = colors.muted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Dynamic Parsed Stream / Playlist Inspector
            val parsed = uiState.proParsedMedia
            if (parsed != null) {
                item(key = "parsed_media_card_${parsed.originalUrl}") {
                    if (parsed.errorMessage != null) {
                        Surface(
                            shape = KCShapes.Card,
                            color = colors.card,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = AppIcons.Warning,
                                        contentDescription = "Inspection Error",
                                        tint = colors.iosRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Could Not Inspect Stream",
                                        color = colors.text,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Text(
                                    text = parsed.errorMessage,
                                    color = colors.muted,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                OutlinedButton(
                                    onClick = { viewModel.inspectProDownloadUrl(parsed.originalUrl) },
                                    shape = KCShapes.Pill
                                ) {
                                    Text("Retry", fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    } else if (parsed.isPlaylist) {
                        ProPlaylistInspectorCard(
                            parsed = parsed,
                            onStreamSelected = { selectedEntries, asAudio ->
                                viewModel.playNetworkStreamPlaylist(
                                    playlistName = parsed.playlistName.ifBlank { parsed.title },
                                    entries = selectedEntries,
                                    startIndex = 0,
                                    openAsAudio = asAudio
                                )
                            },
                            onDownloadSelected = { selectedEntries, qualityChoice, lang ->
                                viewModel.enqueueProPlaylistDownloads(
                                    playlistName = parsed.playlistName.ifBlank { parsed.title },
                                    entries = selectedEntries,
                                    audioOnlyMode = qualityChoice.isAudioOnly,
                                    preferredAudioLang = lang,
                                    maxResolutionHeight = qualityChoice.maxHeight,
                                    qualityLabel = qualityChoice.label,
                                    preferredAudioExt = qualityChoice.preferredAudioExt
                                )
                                viewModel.clearProParsedMedia()
                            }
                        )
                    } else {
                        ProSingleMediaInspectorCard(
                            parsed = parsed,
                            onSaveThumbnail = {
                                if (parsed.thumbnailUrl.isNotBlank()) {
                                    scope.launch {
                                        val res = ProMediaParser.saveHdThumbnail(
                                            context = context,
                                            thumbnailUrl = parsed.thumbnailUrl,
                                            title = parsed.title
                                        )
                                        res.onSuccess { f ->
                                            Toast.makeText(context, "Saved HD Thumbnail: ${f.name}", Toast.LENGTH_SHORT).show()
                                        }.onFailure { err ->
                                            Toast.makeText(context, err.message ?: "Failed to save thumbnail", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            },
                            onStartDownload = { selectedVideo, selectedAudio, audioOnly, selectedSub, embedChapters ->
                                viewModel.enqueueProSingleDownload(
                                    parsed = parsed,
                                    selectedVideo = selectedVideo,
                                    selectedAudio = selectedAudio,
                                    audioOnlyMode = audioOnly,
                                    selectedSubtitle = selectedSub,
                                    embedChapters = embedChapters
                                )
                                viewModel.clearProParsedMedia()
                            }
                        )
                    }
                }
            }
        }
    }

    if (showSettingsSheet) {
        DownloadEngineSettingsSheet(
            viewModel = viewModel,
            uiState = uiState,
            onDismiss = onDismissSettingsSheet
        )
    }
}

@Composable
private fun ProSingleMediaInspectorCard(
    parsed: ProParsedMedia,
    onSaveThumbnail: () -> Unit,
    onStartDownload: (
        selectedVideo: ProVideoStreamOption?,
        selectedAudio: ProAudioTrackOption?,
        audioOnly: Boolean,
        selectedSubtitle: ProSubtitleOption?,
        embedChapters: Boolean
    ) -> Unit
) {
    val colors = KCTheme.colors
    val hasVideos = parsed.videoStreams.isNotEmpty()
    val hasAudios = parsed.audioTracks.isNotEmpty()

    var audioOnlyMode by remember(parsed.originalUrl) { mutableStateOf(!hasVideos && hasAudios) }
    var selectedVideo by remember(parsed.originalUrl) { mutableStateOf(parsed.videoStreams.firstOrNull()) }
    var selectedAudio by remember(parsed.originalUrl) { mutableStateOf(parsed.audioTracks.firstOrNull()) }
    var selectedSubtitle by remember(parsed.originalUrl) { mutableStateOf<ProSubtitleOption?>(null) }
    var embedChapters by remember(parsed.originalUrl) { mutableStateOf(parsed.chapters.isNotEmpty()) }

    Surface(
        shape = KCShapes.Card,
        color = colors.card,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pro_single_inspector_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // HD Thumbnail & Metadata Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (parsed.thumbnailUrl.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .width(108.dp)
                            .aspectRatio(16f / 9f)
                            .clip(KCShapes.Thumbnail)
                            .background(colors.card2)
                    ) {
                        AsyncImage(
                            model = parsed.thumbnailUrl,
                            contentDescription = "HD Thumbnail",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = parsed.title,
                        color = colors.text,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildList {
                        if (parsed.uploader.isNotBlank()) add(parsed.uploader)
                        if (parsed.durationSeconds > 0L) add(formatTime(parsed.durationSeconds * 1000L))
                    }.joinToString(" • ")
                    if (meta.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = meta,
                            color = colors.muted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (parsed.thumbnailUrl.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = KCShapes.Pill,
                            color = colors.card2,
                            modifier = Modifier
                                .clip(KCShapes.Pill)
                                .clickable(onClick = onSaveThumbnail)
                                .testTag("save_hd_thumbnail_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Save,
                                    contentDescription = "Save HD Thumbnail",
                                    tint = colors.accent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Save HD Thumbnail",
                                    color = colors.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }

            // Video vs Audio-Only Mode Toggle
            if (hasVideos && hasAudios) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(false to "Video Streams", true to "Audio Only").forEach { (isAudio, label) ->
                        val active = audioOnlyMode == isAudio
                        Surface(
                            shape = KCShapes.Pill,
                            color = if (active) colors.accent else colors.card2,
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(KCShapes.Pill)
                                .clickable { audioOnlyMode = isAudio }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    color = if (active) Color.White else colors.text,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }

            // Dynamic Video Streams (ONLY real discovered streams)
            if (!audioOnlyMode && hasVideos) {
                Text(
                    text = "Detected Video Streams (${parsed.videoStreams.size})",
                    color = colors.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    parsed.videoStreams.forEach { stream ->
                        val isPicked = selectedVideo?.id == stream.id
                        Surface(
                            shape = KCShapes.Card,
                            color = if (isPicked) colors.accent.copy(alpha = 0.13f) else colors.card2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KCShapes.Card)
                                .border(
                                    width = if (isPicked) 1.5.dp else 0.dp,
                                    color = if (isPicked) colors.accent else Color.Transparent,
                                    shape = KCShapes.Card
                                )
                                .clickable { selectedVideo = stream }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isPicked) AppIcons.CheckCircle else AppIcons.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (isPicked) colors.accent else colors.muted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stream.label,
                                        color = colors.text,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val tags = buildList {
                                        if (stream.codec.isNotBlank()) add(stream.codec)
                                        if (stream.fps > 0) add("${stream.fps} FPS")
                                        add(stream.containerExt.uppercase(Locale.US))
                                        if (stream.isHls) add("HLS")
                                        else if (stream.isProgressive) add("Direct Preview")
                                        else add("Adaptive Merge")
                                    }.joinToString(" • ")
                                    Text(
                                        text = tags,
                                        color = colors.muted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (stream.sizeText.isNotBlank()) {
                                    Text(
                                        text = stream.sizeText,
                                        color = colors.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Dynamic Audio Tracks Selector (multi-language / M4A / MP3)
            if (hasAudios && (audioOnlyMode || selectedVideo?.isProgressive == false)) {
                Text(
                    text = if (audioOnlyMode) "Detected Audio Tracks (${parsed.audioTracks.size})"
                    else "Audio Track Language (${parsed.audioTracks.size})",
                    color = colors.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    parsed.audioTracks.forEach { track ->
                        val picked = selectedAudio?.id == track.id
                        Surface(
                            shape = KCShapes.Pill,
                            color = if (picked) colors.accent else colors.card2,
                            modifier = Modifier
                                .clip(KCShapes.Pill)
                                .clickable { selectedAudio = track }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = track.language.ifBlank { track.label },
                                    color = if (picked) Color.White else colors.text,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "${track.codec} • ${track.bitrateKbps}k${if (track.sizeText.isNotBlank()) " • ${track.sizeText}" else ""}",
                                    color = if (picked) Color.White.copy(alpha = 0.85f) else colors.muted,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Dynamic Subtitles Selector (.srt / .vtt)
            if (!audioOnlyMode && parsed.subtitles.isNotEmpty()) {
                Text(
                    text = "Subtitles (.srt / .vtt)",
                    color = colors.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = KCShapes.Pill,
                        color = if (selectedSubtitle == null) colors.accent else colors.card2,
                        modifier = Modifier
                            .clip(KCShapes.Pill)
                            .clickable { selectedSubtitle = null }
                    ) {
                        Text(
                            text = "None",
                            color = if (selectedSubtitle == null) Color.White else colors.text,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    parsed.subtitles.take(15).forEach { sub ->
                        val picked = selectedSubtitle?.id == sub.id
                        Surface(
                            shape = KCShapes.Pill,
                            color = if (picked) colors.accent else colors.card2,
                            modifier = Modifier
                                .clip(KCShapes.Pill)
                                .clickable { selectedSubtitle = sub }
                        ) {
                            Text(
                                text = "${sub.languageName} (.${sub.formatExt})",
                                color = if (picked) Color.White else colors.text,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Chapters Embed Toggle
            if (parsed.chapters.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = AppIcons.BookmarkAdd,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Save ${parsed.chapters.size} Chapters",
                            color = colors.text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    IosSwitch(
                        checked = embedChapters,
                        onCheckedChange = { embedChapters = it }
                    )
                }
            }

            Button(
                onClick = {
                    onStartDownload(
                        if (audioOnlyMode) null else selectedVideo,
                        selectedAudio,
                        audioOnlyMode,
                        if (audioOnlyMode) null else selectedSubtitle,
                        embedChapters
                    )
                },
                enabled = (audioOnlyMode && selectedAudio != null) || (!audioOnlyMode && selectedVideo != null),
                shape = KCShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("pro_start_download_button")
            ) {
                Icon(imageVector = AppIcons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (audioOnlyMode) "Download Audio" else "Download Now",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
private fun ProPlaylistInspectorCard(
    parsed: ProParsedMedia,
    onStreamSelected: (List<ProPlaylistEntry>, Boolean) -> Unit = { _, _ -> },
    onDownloadSelected: (List<ProPlaylistEntry>, PlaylistQualityChoice, String) -> Unit
) {
    val colors = KCTheme.colors
    val selectedIds = remember(parsed.originalUrl) {
        mutableStateListOf<String>().apply { addAll(parsed.playlistItems.map { it.id }) }
    }

    // Build global playlist quality & format options strictly from real available streams probed on the playlist
    val qualityChoices = remember(parsed.originalUrl, parsed.videoStreams, parsed.audioTracks) {
        val list = mutableListOf<PlaylistQualityChoice>()
        list.add(
            PlaylistQualityChoice(
                id = "best_available",
                label = "Best Available",
                maxHeight = 0,
                isAudioOnly = false
            )
        )
        parsed.videoStreams
            .map { it.resolutionHeight }
            .filter { it > 0 }
            .distinct()
            .sortedDescending()
            .forEach { height ->
                val tierLabel = when {
                    height >= 2160 -> "2160p 4K"
                    height >= 1440 -> "1440p 2K"
                    else -> "${height}p"
                }
                list.add(
                    PlaylistQualityChoice(
                        id = "vid_${height}p",
                        label = tierLabel,
                        maxHeight = height,
                        isAudioOnly = false
                    )
                )
            }

        val discoveredAudioExts = parsed.audioTracks
            .map { it.outputExt.lowercase(Locale.US) }
            .filter { it.isNotBlank() }
            .distinct()
        if (discoveredAudioExts.isNotEmpty()) {
            discoveredAudioExts.forEach { ext ->
                list.add(
                    PlaylistQualityChoice(
                        id = "audio_$ext",
                        label = "Audio Only ${ext.uppercase(Locale.US)}",
                        maxHeight = 0,
                        isAudioOnly = true,
                        preferredAudioExt = ext
                    )
                )
            }
        } else {
            list.add(
                PlaylistQualityChoice(
                    id = "audio_m4a",
                    label = "Audio Only M4A",
                    maxHeight = 0,
                    isAudioOnly = true,
                    preferredAudioExt = "m4a"
                )
            )
        }
        list
    }

    val audioLanguages = remember(parsed.originalUrl, parsed.audioTracks) {
        val detected = parsed.audioTracks.map { it.language }.filter { it.isNotBlank() }.distinct()
        if (detected.isNotEmpty()) {
            (listOf("Original") + detected.filterNot { it.equals("Original", ignoreCase = true) }).distinct()
        } else {
            listOf("Original")
        }
    }

    var selectedQuality by remember(parsed.originalUrl) { mutableStateOf(qualityChoices.first()) }
    var preferredLang by remember(parsed.originalUrl) { mutableStateOf(audioLanguages.first()) }
    val safeFolder = ProMediaParser.sanitizeFileName(parsed.playlistName.ifBlank { parsed.title }, 32, "Playlist")
    val targetRoot = if (selectedQuality.isAudioOnly) "Music/KC Player/$safeFolder/" else "Movies/KC Player/$safeFolder/"

    Surface(
        shape = KCShapes.Card,
        color = colors.card,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pro_playlist_inspector_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = parsed.playlistName.ifBlank { parsed.title },
                color = colors.text,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${parsed.playlistItems.size} items • Saves to $targetRoot",
                color = colors.muted,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )

            // Playlist Global Quality & Format Selector Bar (above the video list)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KCShapes.Card)
                    .background(colors.card2)
                    .padding(10.dp)
                    .testTag("playlist_quality_selector_bar"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Playlist Quality & Format",
                    color = colors.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    qualityChoices.forEach { choice ->
                        val picked = selectedQuality.id == choice.id
                        Surface(
                            shape = KCShapes.Pill,
                            color = if (picked) colors.accent else colors.card,
                            modifier = Modifier
                                .clip(KCShapes.Pill)
                                .clickable { selectedQuality = choice }
                                .testTag("playlist_quality_chip_${choice.id}")
                        ) {
                            Text(
                                text = choice.label,
                                color = if (picked) Color.White else colors.text,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                if (audioLanguages.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        audioLanguages.forEach { lang ->
                            val picked = preferredLang == lang
                            Surface(
                                shape = KCShapes.Pill,
                                color = if (picked) colors.accent else colors.card,
                                modifier = Modifier
                                    .clip(KCShapes.Pill)
                                    .clickable { preferredLang = lang }
                            ) {
                                Text(
                                    text = "Audio: $lang",
                                    color = if (picked) Color.White else colors.text,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        selectedIds.clear()
                        selectedIds.addAll(parsed.playlistItems.map { it.id })
                    },
                    shape = KCShapes.Pill,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Select All", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                }
                OutlinedButton(
                    onClick = { selectedIds.clear() },
                    shape = KCShapes.Pill,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Clear", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "${selectedIds.size}/${parsed.playlistItems.size} selected",
                    color = colors.muted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .clip(KCShapes.Card)
                    .background(colors.card2)
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(parsed.playlistItems, key = { it.id }) { entry ->
                        val checked = selectedIds.contains(entry.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KCShapes.Card)
                                .clickable {
                                    if (checked) selectedIds.remove(entry.id) else selectedIds.add(entry.id)
                                }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (it) {
                                        if (!selectedIds.contains(entry.id)) selectedIds.add(entry.id)
                                    } else {
                                        selectedIds.remove(entry.id)
                                    }
                                },
                                colors = CheckboxDefaults.colors(checkedColor = colors.accent)
                            )
                            if (entry.thumbnailUrl.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .width(56.dp)
                                        .aspectRatio(16f / 9f)
                                        .clip(KCShapes.Thumbnail)
                                        .background(colors.card)
                                ) {
                                    AsyncImage(
                                        model = entry.thumbnailUrl,
                                        contentDescription = entry.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    color = colors.text,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (entry.durationSeconds > 0L || entry.uploader.isNotBlank()) {
                                    Text(
                                        text = buildList {
                                            if (entry.uploader.isNotBlank()) add(entry.uploader)
                                            if (entry.durationSeconds > 0L) add(formatTime(entry.durationSeconds * 1000L))
                                        }.joinToString(" • "),
                                        color = colors.muted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val chosen = parsed.playlistItems.filter { selectedIds.contains(it.id) }
                        onStreamSelected(chosen, selectedQuality.isAudioOnly)
                    },
                    enabled = selectedIds.isNotEmpty(),
                    shape = KCShapes.Pill,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("pro_stream_playlist_button")
                ) {
                    Icon(
                        imageVector = AppIcons.PlayArrow,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Stream (${selectedIds.size})",
                        color = colors.accent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.5.sp,
                        maxLines = 1
                    )
                }

                Button(
                    onClick = {
                        val chosen = parsed.playlistItems.filter { selectedIds.contains(it.id) }
                        onDownloadSelected(chosen, selectedQuality, preferredLang)
                    },
                    enabled = selectedIds.isNotEmpty(),
                    shape = KCShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.5f)
                        .height(48.dp)
                        .testTag("pro_download_playlist_button")
                ) {
                    Icon(imageVector = AppIcons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    val actionPrefix = if (selectedIds.size == parsed.playlistItems.size) {
                        "All (${selectedIds.size})"
                    } else {
                        "Selected (${selectedIds.size})"
                    }
                    Text(
                        text = "$actionPrefix • ${selectedQuality.label}",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
