package com.kclab.kcplayer.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.kclab.kcplayer.DownloadItem
import com.kclab.kcplayer.DownloadStatusType
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.downloader.MultiThreadDownloadEngine
import com.kclab.kcplayer.ui.components.IosModalBottomSheet
import com.kclab.kcplayer.ui.components.IosSwitch
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.util.SystemPermissionHelper
import java.io.File
import java.util.Locale

private enum class DownloadQueueFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    COMPLETED("Completed")
}

/**
 * Dedicated Downloads Queue & History screen opened from the top-right Download icon
 * across Home, Video, Audio, and Tools tabs.
 * Contains ONLY active download controls and completed history — no URL fetcher or paste box.
 */
@Composable
fun DownloadQueueHistoryPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit,
    showSettingsSheet: Boolean = false,
    onDismissSettingsSheet: () -> Unit = {}
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val context = LocalContext.current

    var selectedFilter by remember { mutableStateOf(DownloadQueueFilter.ALL) }

    val activeTasks = remember(uiState.downloadTasks) {
        uiState.downloadTasks.filter { it.statusType != DownloadStatusType.COMPLETED }
    }
    val completedTasks = remember(uiState.downloadTasks) {
        uiState.downloadTasks.filter { it.statusType == DownloadStatusType.COMPLETED }
    }

    val canvasBg = if (colors.isLight) Color.Transparent else colors.bg

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .testTag("download_queue_history_page")
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = KCSpacing.ScreenHorizontal,
                end = KCSpacing.ScreenHorizontal,
                top = 8.dp,
                bottom = KCSpacing.BottomNavClearance
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Filter Pills
            item(key = "queue_filter_pills") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DownloadQueueFilter.entries.forEach { filter ->
                        val picked = selectedFilter == filter
                        val count = when (filter) {
                            DownloadQueueFilter.ALL -> uiState.downloadTasks.size
                            DownloadQueueFilter.ACTIVE -> activeTasks.size
                            DownloadQueueFilter.COMPLETED -> completedTasks.size
                        }
                        Surface(
                            shape = KCShapes.Pill,
                            color = if (picked) colors.accent else colors.card,
                            modifier = Modifier
                                .clip(KCShapes.Pill)
                                .clickable { selectedFilter = filter }
                                .testTag("download_filter_${filter.name.lowercase(Locale.US)}")
                        ) {
                            Text(
                                text = "${filter.label} ($count)",
                                color = if (picked) Color.White else colors.text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            val showActiveSection = selectedFilter == DownloadQueueFilter.ALL || selectedFilter == DownloadQueueFilter.ACTIVE
            val showCompletedSection = selectedFilter == DownloadQueueFilter.ALL || selectedFilter == DownloadQueueFilter.COMPLETED

            if (showActiveSection && activeTasks.isNotEmpty()) {
                item(key = "active_section_header") {
                    Text(
                        text = "Active Downloads (${activeTasks.size})",
                        color = colors.text,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(activeTasks, key = { "active_${it.id}" }) { task ->
                    DownloadTaskCard(
                        task = task,
                        onPause = { viewModel.pauseDownload(task.id) },
                        onResume = { viewModel.resumeDownload(task.id) },
                        onRetry = { viewModel.retryDownload(task.id) },
                        onCancel = { viewModel.cancelDownload(task.id) },
                        onPreviewWhileDownloading = {
                            if (task.partFilePath.isNotBlank()) {
                                viewModel.playLocalFileDirect(task.partFilePath, task.title, task.isAudioOnly)
                            }
                        },
                        onPlayCompleted = {},
                        onShareCompleted = {},
                        onDeleteCompleted = {}
                    )
                }
            }

            if (showCompletedSection && completedTasks.isNotEmpty()) {
                item(key = "completed_section_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Completed History (${completedTasks.size})",
                            color = colors.text,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Clear History",
                            color = colors.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .clip(KCShapes.Pill)
                                .clickable {
                                    viewModel.clearCompletedDownloadHistory()
                                    Toast.makeText(context, "Download history cleared", Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("clear_download_history_button")
                        )
                    }
                }
                items(completedTasks, key = { "completed_${it.id}" }) { task ->
                    DownloadTaskCard(
                        task = task,
                        onPause = {},
                        onResume = {},
                        onRetry = {},
                        onCancel = { viewModel.cancelDownload(task.id) },
                        onPreviewWhileDownloading = {},
                        onPlayCompleted = {
                            if (task.filePath.isNotBlank()) {
                                viewModel.playLocalFileDirect(task.filePath, task.title, task.isAudioOnly)
                            }
                        },
                        onShareCompleted = {
                            if (task.filePath.isNotBlank()) {
                                val f = File(task.filePath)
                                SystemPermissionHelper.shareMediaFile(
                                    context = context,
                                    rawUri = android.net.Uri.fromFile(f).toString(),
                                    filePath = f.absolutePath,
                                    title = task.title,
                                    mimeType = if (task.isAudioOnly) "audio/*" else "video/*"
                                )
                            }
                        },
                        onDeleteCompleted = {
                            viewModel.deleteDownloadedTaskAndFile(task)
                        },
                        onRemoveFromHistory = {
                            viewModel.removeSingleDownloadHistoryItem(task.id)
                            Toast.makeText(context, "Removed from history", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }

            val isEmpty = when (selectedFilter) {
                DownloadQueueFilter.ALL -> uiState.downloadTasks.isEmpty()
                DownloadQueueFilter.ACTIVE -> activeTasks.isEmpty()
                DownloadQueueFilter.COMPLETED -> completedTasks.isEmpty()
            }
            if (isEmpty) {
                item(key = "queue_empty_state") {
                    Surface(
                        shape = KCShapes.Card,
                        color = colors.card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp, horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Download,
                                contentDescription = null,
                                tint = colors.muted,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = when (selectedFilter) {
                                    DownloadQueueFilter.ACTIVE -> "No Active Downloads"
                                    DownloadQueueFilter.COMPLETED -> "No Completed Downloads"
                                    DownloadQueueFilter.ALL -> "No Downloads Yet"
                                },
                                color = colors.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Use Video Downloader in the Tools tab to fetch streams and playlists.",
                                color = colors.muted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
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
internal fun DownloadEngineSettingsSheet(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onDismiss: () -> Unit
) {
    val colors = KCTheme.colors
    val context = LocalContext.current
    var videoDownloadPath by remember {
        mutableStateOf(
            com.kclab.kcplayer.util.KCStorageManager.getFeaturePathDisplay(
                context,
                com.kclab.kcplayer.util.KCStorageFeature.VIDEO_DOWNLOADS
            )
        )
    }
    var audioDownloadPath by remember {
        mutableStateOf(
            com.kclab.kcplayer.util.KCStorageManager.getFeaturePathDisplay(
                context,
                com.kclab.kcplayer.util.KCStorageFeature.AUDIO_DOWNLOADS
            )
        )
    }
    val videoFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            val resolved = com.kclab.kcplayer.util.KCStorageManager.setFeatureDirFromTreeUri(
                context,
                com.kclab.kcplayer.util.KCStorageFeature.VIDEO_DOWNLOADS,
                treeUri
            )
            videoDownloadPath = resolved
            viewModel.setDownloadPath(resolved)
            Toast.makeText(context, "Video download folder updated", Toast.LENGTH_SHORT).show()
        }
    }
    val audioFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            val resolved = com.kclab.kcplayer.util.KCStorageManager.setFeatureDirFromTreeUri(
                context,
                com.kclab.kcplayer.util.KCStorageFeature.AUDIO_DOWNLOADS,
                treeUri
            )
            audioDownloadPath = resolved
            Toast.makeText(context, "Audio download folder updated", Toast.LENGTH_SHORT).show()
        }
    }

    IosModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = "Download Engine Settings",
            color = colors.text,
            fontSize = 19.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.3).sp
        )
        Spacer(modifier = Modifier.height(14.dp))

        // Max Simultaneous Downloads (1-5)
        Text(
            text = "Max Simultaneous Downloads",
            color = colors.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            (1..5).forEach { count ->
                val selected = uiState.downloadMaxConcurrent == count
                Surface(
                    shape = KCShapes.Pill,
                    color = if (selected) colors.accent else colors.card2,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(KCShapes.Pill)
                        .clickable { viewModel.setDownloadMaxConcurrent(count) }
                        .testTag("download_concurrent_$count")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "$count",
                            color = if (selected) Color.White else colors.text,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Speed Limiter
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Speed Limiter",
                color = colors.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = if (uiState.downloadSpeedLimitMb <= 0f) "Unlimited"
                else "${String.format(Locale.US, "%.1f", uiState.downloadSpeedLimitMb)} MB/s",
                color = colors.accent,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                0f to "Unlimited",
                1f to "1 MB/s",
                2f to "2 MB/s",
                5f to "5 MB/s",
                10f to "10 MB/s",
                25f to "25 MB/s"
            ).forEach { (limit, label) ->
                val selected = kotlin.math.abs(uiState.downloadSpeedLimitMb - limit) < 0.1f
                Surface(
                    shape = KCShapes.Pill,
                    color = if (selected) colors.accent else colors.card2,
                    modifier = Modifier
                        .clip(KCShapes.Pill)
                        .clickable { viewModel.setDownloadSpeedLimitMb(limit) }
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else colors.text,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
        Slider(
            value = uiState.downloadSpeedLimitMb.coerceIn(0f, 50f),
            onValueChange = { viewModel.setDownloadSpeedLimitMb(it) },
            valueRange = 0f..50f,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent
            )
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Wi-Fi Only Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Wi-Fi Only Downloads", color = colors.text, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold)
                Text("Auto-pause on cellular and resume on Wi-Fi", color = colors.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            IosSwitch(
                checked = uiState.downloadWifiOnly,
                onCheckedChange = { viewModel.setDownloadWifiOnly(it) }
            )
        }

        // Pre-Download Free Storage Check Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Pre-Download Storage Check", color = colors.text, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold)
                Text("Verify free space before starting download", color = colors.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            IosSwitch(
                checked = uiState.downloadCheckStorage,
                onCheckedChange = { viewModel.setDownloadCheckStorage(it) }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Video Downloads Folder Picker (Independent)
        Surface(
            shape = KCShapes.Card,
            color = colors.card2,
            modifier = Modifier
                .fillMaxWidth()
                .clip(KCShapes.Card)
                .clickable { videoFolderPickerLauncher.launch(null) }
                .testTag("video_download_folder_picker_row")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = AppIcons.FolderOpen,
                    contentDescription = "Choose Video Download Folder",
                    tint = colors.accent,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Video Downloads Folder", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        text = videoDownloadPath,
                        color = colors.muted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
        Spacer(modifier = Modifier.height(8.dp))

        // Audio Downloads Folder Picker (Independent)
        Surface(
            shape = KCShapes.Card,
            color = colors.card2,
            modifier = Modifier
                .fillMaxWidth()
                .clip(KCShapes.Card)
                .clickable { audioFolderPickerLauncher.launch(null) }
                .testTag("audio_download_folder_picker_row")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = AppIcons.MusicNote,
                    contentDescription = "Choose Audio Download Folder",
                    tint = colors.accent,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Audio Downloads Folder", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        text = audioDownloadPath,
                        color = colors.muted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
internal fun DownloadTaskCard(
    task: DownloadItem,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onPreviewWhileDownloading: () -> Unit,
    onPlayCompleted: () -> Unit,
    onShareCompleted: () -> Unit,
    onDeleteCompleted: () -> Unit,
    onRemoveFromHistory: (() -> Unit)? = null
) {
    val colors = KCTheme.colors
    val statusColor = when (task.statusType) {
        DownloadStatusType.DOWNLOADING -> colors.accent
        DownloadStatusType.MERGING -> colors.accent
        DownloadStatusType.COMPLETED -> colors.iosGreen
        DownloadStatusType.PAUSED_NETWORK -> Color(0xFFF59E0B)
        DownloadStatusType.PAUSED -> colors.muted
        DownloadStatusType.QUEUED -> colors.muted
        DownloadStatusType.ERROR -> colors.iosRed
    }

    val canPreviewPartial = task.statusType != DownloadStatusType.COMPLETED &&
        task.partFilePath.isNotBlank() &&
        (task.downloadedBytes >= 32 * 1024L || runCatching {
            val f = java.io.File(task.partFilePath)
            f.exists() && f.length() >= 32 * 1024L
        }.getOrDefault(false))

    val normalizedPct = task.progressPercent.coerceIn(0f, 100f)

    Surface(
        shape = KCShapes.Card,
        color = colors.card,
        modifier = Modifier
            .fillMaxWidth()
            .clip(KCShapes.Card)
            .testTag("download_task_card_${task.id}")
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
                        .size(48.dp)
                        .clip(KCShapes.Thumbnail)
                        .background(colors.card2),
                    contentAlignment = Alignment.Center
                ) {
                    if (task.thumbnailUrl.isNotBlank()) {
                        AsyncImage(
                            model = task.thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = if (task.isAudioOnly) AppIcons.MusicNote else AppIcons.VideoTab,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        color = colors.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val specLine = buildList {
                        if (task.qualityLabel.isNotBlank()) add(task.qualityLabel)
                        if (task.codecLabel.isNotBlank()) add(task.codecLabel)
                        if (task.fps > 0) add("${task.fps}fps")
                    }.joinToString(" • ")
                    if (specLine.isNotBlank()) {
                        Text(
                            text = specLine,
                            color = colors.muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = KCShapes.Pill,
                        color = statusColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = task.statusType.label,
                            color = statusColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                    if (task.statusType == DownloadStatusType.COMPLETED && onRemoveFromHistory != null) {
                        Surface(
                            shape = CircleShape,
                            color = colors.card2,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .clickable { onRemoveFromHistory() }
                                .testTag("remove_history_item_${task.id}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = AppIcons.Close,
                                    contentDescription = "Remove from History",
                                    tint = colors.muted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (task.statusType != DownloadStatusType.COMPLETED) {
                LinearProgressIndicator(
                    progress = { (normalizedPct / 100f).coerceIn(0f, 1f) },
                    color = statusColor,
                    trackColor = colors.card2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (task.statusType == DownloadStatusType.MERGING) 7.dp else 6.dp)
                        .clip(KCShapes.Pill)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val leftTelemetry = when {
                    task.statusType == DownloadStatusType.ERROR -> task.status.ifBlank { "Download failed" }
                    task.statusType == DownloadStatusType.MERGING -> {
                        if (task.sizeText.isNotBlank()) "Merging audio & video • ${task.sizeText}"
                        else "Merging audio & video tracks..."
                    }
                    task.sizeText.isNotBlank() -> task.sizeText
                    task.totalBytes > 0L -> "${MultiThreadDownloadEngine.formatBytes(task.downloadedBytes)} / ${MultiThreadDownloadEngine.formatBytes(task.totalBytes)}"
                    task.downloadedBytes > 0L -> MultiThreadDownloadEngine.formatBytes(task.downloadedBytes)
                    else -> task.status
                }
                Text(
                    text = leftTelemetry,
                    color = when (task.statusType) {
                        DownloadStatusType.ERROR -> colors.iosRed
                        DownloadStatusType.MERGING -> statusColor
                        else -> colors.muted
                    },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                val rightTelemetry = buildList {
                    if (task.speedText.isNotBlank() && task.statusType == DownloadStatusType.DOWNLOADING) add(task.speedText)
                    if (task.etaText.isNotBlank() && task.statusType == DownloadStatusType.DOWNLOADING) add("ETA ${task.etaText}")
                    if (task.statusType != DownloadStatusType.COMPLETED && task.statusType != DownloadStatusType.ERROR) {
                        add("${normalizedPct.toInt()}%")
                    }
                }.joinToString(" • ")

                if (rightTelemetry.isNotBlank()) {
                    Text(
                        text = rightTelemetry,
                        color = when (task.statusType) {
                            DownloadStatusType.DOWNLOADING -> colors.accent
                            DownloadStatusType.MERGING -> statusColor
                            else -> colors.muted
                        },
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (task.statusType) {
                    DownloadStatusType.COMPLETED -> {
                        QueueActionChip(
                            icon = AppIcons.PlayArrow,
                            label = "Play",
                            tint = colors.accent,
                            onClick = onPlayCompleted,
                            modifier = Modifier.weight(1f)
                        )
                        QueueActionChip(
                            icon = AppIcons.Share,
                            label = "Share",
                            tint = colors.text,
                            onClick = onShareCompleted,
                            modifier = Modifier.weight(1f)
                        )
                        if (onRemoveFromHistory != null) {
                            QueueActionChip(
                                icon = AppIcons.Close,
                                label = "Remove",
                                tint = colors.muted,
                                onClick = onRemoveFromHistory,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        QueueActionChip(
                            icon = AppIcons.Delete,
                            label = "Delete",
                            tint = colors.iosRed,
                            onClick = onDeleteCompleted,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    DownloadStatusType.ERROR -> {
                        QueueActionChip(
                            icon = AppIcons.Refresh,
                            label = "Retry",
                            tint = colors.accent,
                            onClick = onRetry,
                            modifier = Modifier.weight(1f)
                        )
                        if (canPreviewPartial) {
                            QueueActionChip(
                                icon = AppIcons.PlayArrow,
                                label = "Play Partial",
                                tint = colors.iosGreen,
                                onClick = onPreviewWhileDownloading,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        QueueActionChip(
                            icon = AppIcons.Close,
                            label = "Remove",
                            tint = colors.iosRed,
                            onClick = onCancel,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    DownloadStatusType.PAUSED, DownloadStatusType.PAUSED_NETWORK -> {
                        QueueActionChip(
                            icon = AppIcons.PlayArrow,
                            label = "Resume",
                            tint = colors.accent,
                            onClick = onResume,
                            modifier = Modifier.weight(1f)
                        )
                        if (canPreviewPartial) {
                            QueueActionChip(
                                icon = AppIcons.VideoTab,
                                label = "Preview",
                                tint = colors.iosGreen,
                                onClick = onPreviewWhileDownloading,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        QueueActionChip(
                            icon = AppIcons.Close,
                            label = "Cancel",
                            tint = colors.iosRed,
                            onClick = onCancel,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    DownloadStatusType.MERGING -> {
                        QueueActionChip(
                            icon = AppIcons.Refresh,
                            label = "Merging ${normalizedPct.toInt()}%",
                            tint = statusColor,
                            onClick = {},
                            modifier = Modifier.weight(1f)
                        )
                        QueueActionChip(
                            icon = AppIcons.Close,
                            label = "Cancel",
                            tint = colors.iosRed,
                            onClick = onCancel,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    else -> {
                        QueueActionChip(
                            icon = AppIcons.Pause,
                            label = "Pause",
                            tint = colors.text,
                            onClick = onPause,
                            modifier = Modifier.weight(1f)
                        )
                        if (canPreviewPartial) {
                            QueueActionChip(
                                icon = AppIcons.PlayArrow,
                                label = "Preview",
                                tint = colors.accent,
                                onClick = onPreviewWhileDownloading,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        QueueActionChip(
                            icon = AppIcons.Close,
                            label = "Cancel",
                            tint = colors.iosRed,
                            onClick = onCancel,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = KCTheme.colors
    Surface(
        shape = KCShapes.Pill,
        color = colors.card2,
        modifier = modifier
            .height(36.dp)
            .clip(KCShapes.Pill)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(text = label, color = tint, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
    }
}
