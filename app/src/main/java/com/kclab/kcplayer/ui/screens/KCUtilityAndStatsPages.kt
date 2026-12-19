package com.kclab.kcplayer.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.AudioViewMode
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.VideoViewMode
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.ui.components.formatTime
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.util.AppLogger
import com.kclab.kcplayer.util.DiscoveredCastDevice
import com.kclab.kcplayer.util.FileHashResult
import com.kclab.kcplayer.util.FileToolsHelper
import com.kclab.kcplayer.util.LanShareAndCastHelper
import com.kclab.kcplayer.util.SystemPermissionHelper
import kotlinx.coroutines.launch

@Composable
fun GridLayoutPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Grid Layout", onBack = onBack)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(bottom = KCSpacing.BottomNavClearance),
            verticalArrangement = Arrangement.spacedBy(KCSpacing.ItemGap)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.card),
                    shape = KCShapes.Card
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Video View Mode", color = colors.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            VideoViewMode.entries.forEach { mode ->
                                val selected = uiState.videoViewMode == mode
                                Button(
                                    onClick = { viewModel.setVideoViewMode(mode) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selected) colors.accent else colors.card2
                                    ),
                                    shape = KCShapes.Pill,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        mode.name.lowercase().replaceFirstChar { it.uppercase() },
                                        color = if (selected) colors.onAccent else colors.text,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        val gridCfg = androidx.compose.ui.platform.LocalConfiguration.current
                        val isGridLand = gridCfg.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE || gridCfg.screenWidthDp >= 600
                        val videoColsOptions = if (isGridLand) listOf(4, 5, 6) else listOf(2, 3, 4)
                        val clampedVideoCols = uiState.videoGridColumns.coerceIn(videoColsOptions.first(), videoColsOptions.last())
                        Text("Video Grid Columns: $clampedVideoCols", color = colors.text, fontSize = 13.5.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            videoColsOptions.forEach { cols ->
                                val selected = clampedVideoCols == cols
                                Button(
                                    onClick = { viewModel.setVideoGridColumns(cols) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selected) colors.accent else colors.card2
                                    ),
                                    shape = KCShapes.Pill,
                                    contentPadding = PaddingValues(horizontal = 4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("${cols}x", color = if (selected) colors.onAccent else colors.text, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.card),
                    shape = KCShapes.Card
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Music View Mode", color = colors.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            AudioViewMode.entries.forEach { mode ->
                                val selected = uiState.audioViewMode == mode
                                Button(
                                    onClick = { viewModel.setAudioViewMode(mode) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selected) colors.accent else colors.card2
                                    ),
                                    shape = KCShapes.Pill,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        mode.name.lowercase().replaceFirstChar { it.uppercase() },
                                        color = if (selected) colors.onAccent else colors.text,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        Text("Music Grid Columns: ${uiState.audioGridColumns}", color = colors.text, fontSize = 13.5.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(2, 3, 4, 5).forEach { cols ->
                                val selected = uiState.audioGridColumns == cols
                                Button(
                                    onClick = { viewModel.setAudioGridColumns(cols) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selected) colors.accent else colors.card2
                                    ),
                                    shape = KCShapes.Pill,
                                    contentPadding = PaddingValues(horizontal = 4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("${cols}x", color = if (selected) colors.onAccent else colors.text, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.card),
                    shape = KCShapes.Card
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val folderCfg = androidx.compose.ui.platform.LocalConfiguration.current
                        val isFolderLand = folderCfg.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE || folderCfg.screenWidthDp >= 600
                        val folderColsOptions = if (isFolderLand) listOf(4, 5, 6) else listOf(3, 4, 5)
                        val clampedFolderCols = uiState.folderGridColumns.coerceIn(folderColsOptions.first(), folderColsOptions.last())
                        Text("Folder Grid Columns: $clampedFolderCols", color = colors.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            folderColsOptions.forEach { cols ->
                                val selected = clampedFolderCols == cols
                                Button(
                                    onClick = { viewModel.setFolderGridColumns(cols) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selected) colors.accent else colors.card2
                                    ),
                                    shape = KCShapes.Pill,
                                    contentPadding = PaddingValues(horizontal = 4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("${cols}x", color = if (selected) colors.onAccent else colors.text, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryPage(
    viewModel: KCPlayerViewModel,
    continueWatchingVideos: List<MediaItem>,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Playback History", onBack = onBack)
        if (continueWatchingVideos.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No playback history yet", color = colors.muted, fontSize = 14.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = KCSpacing.ScreenHorizontal),
                contentPadding = PaddingValues(bottom = KCSpacing.BottomNavClearance),
                verticalArrangement = Arrangement.spacedBy(KCSpacing.ItemGap)
            ) {
                items(continueWatchingVideos, key = { it.uri }, contentType = { "history_video_card" }) { item ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .clickable { viewModel.playVideoInList(item, continueWatchingVideos, resume = true) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(KCSpacing.CardPadding),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, color = colors.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "Watched ${formatTime(item.lastPositionMs)} / ${formatTime(item.durationMs)}",
                                    color = colors.muted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(AppIcons.PlayArrow, contentDescription = "Resume", tint = colors.text)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatisticsPage(
    videos: List<MediaItem>,
    audios: List<MediaItem>,
    favoriteVideos: List<MediaItem>,
    favoriteAudios: List<MediaItem>,
    history: List<MediaItem> = emptyList(),
    playlists: List<com.kclab.kcplayer.UserPlaylist> = emptyList(),
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors

    val statsData = remember(videos, audios, favoriteVideos, favoriteAudios, history, playlists) {
        val totalVideoBytes = videos.sumOf { it.sizeBytes }
        val totalAudioBytes = audios.sumOf { it.sizeBytes }
        val totalBytes = (totalVideoBytes + totalAudioBytes).coerceAtLeast(1L)
        val totalVideoDurationMs = videos.sumOf { it.durationMs }
        val totalAudioDurationMs = audios.sumOf { it.durationMs }
        val shortsCount = videos.count { it.durationMs in 1L..150_000L }
        val watchedCount = videos.count { it.isWatched || it.progressPercent >= 0.90f }
        val inProgressCount = history.count { it.lastPositionMs > 0L && it.progressPercent < 0.90f }
        val weekAgoMs = System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L
        val addedLast7Days = (videos + audios).count { it.dateAdded >= weekAgoMs }

        val resolutionBuckets = linkedMapOf(
            "4K UHD" to 0,
            "1440p 2K" to 0,
            "1080p Full HD" to 0,
            "720p HD" to 0,
            "SD / Other" to 0
        )
        videos.forEach { v ->
            val dims = Regex("(\\d{3,4})\\s*[xX×]\\s*(\\d{3,4})").find(v.resolution)
            val maxDim = dims?.let {
                maxOf(it.groupValues[1].toIntOrNull() ?: 0, it.groupValues[2].toIntOrNull() ?: 0)
            } ?: 0
            val minDim = dims?.let {
                minOf(it.groupValues[1].toIntOrNull() ?: 0, it.groupValues[2].toIntOrNull() ?: 0)
            } ?: 0
            val bucket = when {
                maxDim >= 3200 || minDim >= 2000 -> "4K UHD"
                maxDim >= 2200 || minDim >= 1300 -> "1440p 2K"
                maxDim >= 1700 || minDim >= 950 -> "1080p Full HD"
                maxDim >= 1100 || minDim >= 650 -> "720p HD"
                else -> "SD / Other"
            }
            resolutionBuckets[bucket] = (resolutionBuckets[bucket] ?: 0) + 1
        }

        val videoFormats = videos
            .groupingBy { it.format.trim().uppercase().ifBlank { "MP4" } }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(5)

        val audioFormats = audios
            .groupingBy { it.format.trim().uppercase().ifBlank { "MP3" } }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(5)

        val topFolders = (videos + audios)
            .groupBy { it.folderName.ifBlank { "Internal Storage" } }
            .map { (name, items) ->
                Triple(name, items.size, items.sumOf { it.sizeBytes })
            }
            .sortedByDescending { it.third }
            .take(5)

        val largestVideo = videos.maxByOrNull { it.sizeBytes }
        val longestVideo = videos.maxByOrNull { it.durationMs }
        val longestAudio = audios.maxByOrNull { it.durationMs }
        val topArtist = audios
            .map { it.artist.trim() }
            .filter { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) && !it.equals("Unknown Artist", ignoreCase = true) }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }

        StatsDashboardData(
            totalVideoBytes = totalVideoBytes,
            totalAudioBytes = totalAudioBytes,
            totalBytes = totalBytes,
            totalVideoDurationMs = totalVideoDurationMs,
            totalAudioDurationMs = totalAudioDurationMs,
            shortsCount = shortsCount,
            watchedCount = watchedCount,
            inProgressCount = inProgressCount,
            addedLast7Days = addedLast7Days,
            avgVideoDurationMs = if (videos.isNotEmpty()) totalVideoDurationMs / videos.size else 0L,
            avgAudioDurationMs = if (audios.isNotEmpty()) totalAudioDurationMs / audios.size else 0L,
            resolutionBuckets = resolutionBuckets.entries.filter { it.value > 0 },
            videoFormats = videoFormats,
            audioFormats = audioFormats,
            topFolders = topFolders,
            largestVideo = largestVideo,
            longestVideo = longestVideo,
            longestAudio = longestAudio,
            topArtistLabel = topArtist?.let { "${it.key} (${it.value})" }
        )
    }

    fun formatBytesSmart(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
        } else {
            String.format(java.util.Locale.US, "%.1f MB", mb)
        }
    }

    fun formatDurationSmart(ms: Long): String {
        val totalMinutes = (ms / 60_000L).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return when {
            hours > 0L -> "${hours}h ${mins}m"
            mins > 0L -> "${mins}m"
            ms > 0L -> "${ms / 1000L}s"
            else -> "0m"
        }
    }

    val totalItems = videos.size + audios.size
    val totalFavs = favoriteVideos.size + favoriteAudios.size
    val favPercent = if (totalItems > 0) (totalFavs * 100) / totalItems else 0
    val videoShare = (statsData.totalVideoBytes.toFloat() / statsData.totalBytes.toFloat()).coerceIn(0f, 1f)
    val audioShare = (statsData.totalAudioBytes.toFloat() / statsData.totalBytes.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Media Statistics", onBack = onBack)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal)
                .testTag("statistics_dashboard_list"),
            contentPadding = PaddingValues(top = 6.dp, bottom = KCSpacing.BottomNavClearance),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Library Overview Card
            item(key = "stats_hero") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.card),
                    shape = KCShapes.Card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Total Library Storage",
                                    color = colors.muted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = formatBytesSmart(statsData.totalVideoBytes + statsData.totalAudioBytes),
                                    color = colors.text,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Surface(
                                shape = KCShapes.Pill,
                                color = colors.accent.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "$totalItems items",
                                    color = colors.accent,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }

                        // Stacked Storage Share Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(KCShapes.Pill)
                                .background(colors.card2)
                        ) {
                            if (videoShare > 0f) {
                                Box(
                                    modifier = Modifier
                                        .weight(videoShare.coerceAtLeast(0.02f))
                                        .height(10.dp)
                                        .background(colors.accent)
                                )
                            }
                            if (audioShare > 0f) {
                                Box(
                                    modifier = Modifier
                                        .weight(audioShare.coerceAtLeast(0.02f))
                                        .height(10.dp)
                                        .background(colors.iosGreen)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(colors.accent)
                                )
                                Text(
                                    text = "Videos ${formatBytesSmart(statsData.totalVideoBytes)} (${(videoShare * 100).toInt()}%)",
                                    color = colors.text,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(colors.iosGreen)
                                )
                                Text(
                                    text = "Music ${formatBytesSmart(statsData.totalAudioBytes)} (${(audioShare * 100).toInt()}%)",
                                    color = colors.text,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // 2x2 Summary KPI Grid
            item(key = "stats_kpi_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatsKpiCard(
                            label = "Videos",
                            value = "${videos.size}",
                            sub = formatDurationSmart(statsData.totalVideoDurationMs) + " runtime",
                            accent = colors.accent,
                            modifier = Modifier.weight(1f)
                        )
                        StatsKpiCard(
                            label = "Music Tracks",
                            value = "${audios.size}",
                            sub = formatDurationSmart(statsData.totalAudioDurationMs) + " runtime",
                            accent = colors.iosGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatsKpiCard(
                            label = "Favorites",
                            value = "$totalFavs",
                            sub = "${favoriteVideos.size} vid • ${favoriteAudios.size} song ($favPercent%)",
                            accent = colors.iosRed,
                            modifier = Modifier.weight(1f)
                        )
                        StatsKpiCard(
                            label = "Shorts & Playlists",
                            value = "${statsData.shortsCount}",
                            sub = "${playlists.size} playlists saved",
                            accent = colors.accent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Watch Activity & Averages Card
            item(key = "stats_activity") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.card),
                    shape = KCShapes.Card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Playback Activity & Averages",
                            color = colors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        StatsKeyValueRow("Watched Videos", "${statsData.watchedCount} / ${videos.size}")
                        StatsKeyValueRow("In Progress / Resume", "${statsData.inProgressCount}")
                        StatsKeyValueRow("Added in Last 7 Days", "${statsData.addedLast7Days} items")
                        StatsKeyValueRow("Avg. Video Duration", formatDurationSmart(statsData.avgVideoDurationMs))
                        StatsKeyValueRow("Avg. Music Duration", formatDurationSmart(statsData.avgAudioDurationMs))
                        StatsKeyValueRow("Total Combined Runtime", formatDurationSmart(statsData.totalVideoDurationMs + statsData.totalAudioDurationMs))
                    }
                }
            }

            // Video Resolution Breakdown Card
            if (statsData.resolutionBuckets.isNotEmpty()) {
                item(key = "stats_resolutions") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Video Resolution Breakdown",
                                color = colors.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            val totalV = videos.size.coerceAtLeast(1)
                            statsData.resolutionBuckets.forEach { (label, count) ->
                                StatsBarRow(
                                    label = label,
                                    valueText = "$count (${(count * 100) / totalV}%)",
                                    fraction = count.toFloat() / totalV.toFloat(),
                                    barColor = colors.accent
                                )
                            }
                        }
                    }
                }
            }

            // File Formats Card
            if (statsData.videoFormats.isNotEmpty() || statsData.audioFormats.isNotEmpty()) {
                item(key = "stats_formats") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "File Formats Distribution",
                                color = colors.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (statsData.videoFormats.isNotEmpty()) {
                                val totalV = videos.size.coerceAtLeast(1)
                                Text("Video Formats", color = colors.muted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                statsData.videoFormats.forEach { (ext, count) ->
                                    StatsBarRow(
                                        label = ext,
                                        valueText = "$count",
                                        fraction = count.toFloat() / totalV.toFloat(),
                                        barColor = colors.accent
                                    )
                                }
                            }
                            if (statsData.audioFormats.isNotEmpty()) {
                                val totalA = audios.size.coerceAtLeast(1)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text("Audio Formats", color = colors.muted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                statsData.audioFormats.forEach { (ext, count) ->
                                    StatsBarRow(
                                        label = ext,
                                        valueText = "$count",
                                        fraction = count.toFloat() / totalA.toFloat(),
                                        barColor = colors.iosGreen
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Top Folders by Storage Card
            if (statsData.topFolders.isNotEmpty()) {
                item(key = "stats_folders") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Top Storage Folders",
                                color = colors.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            val maxFolderBytes = statsData.topFolders.maxOfOrNull { it.third }?.coerceAtLeast(1L) ?: 1L
                            statsData.topFolders.forEach { (name, count, sizeBytes) ->
                                StatsBarRow(
                                    label = "$name ($count)",
                                    valueText = formatBytesSmart(sizeBytes),
                                    fraction = sizeBytes.toFloat() / maxFolderBytes.toFloat(),
                                    barColor = colors.accent
                                )
                            }
                        }
                    }
                }
            }

            // Library Highlights Card
            if (statsData.largestVideo != null || statsData.longestVideo != null || statsData.longestAudio != null || statsData.topArtistLabel != null) {
                item(key = "stats_highlights") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Library Highlights",
                                color = colors.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            statsData.largestVideo?.let {
                                StatsKeyValueRow("Largest Video", "${it.title.take(22)} • ${formatBytesSmart(it.sizeBytes)}")
                            }
                            statsData.longestVideo?.let {
                                StatsKeyValueRow("Longest Video", "${it.title.take(22)} • ${formatDurationSmart(it.durationMs)}")
                            }
                            statsData.longestAudio?.let {
                                StatsKeyValueRow("Longest Track", "${it.title.take(22)} • ${formatDurationSmart(it.durationMs)}")
                            }
                            statsData.topArtistLabel?.let {
                                StatsKeyValueRow("Top Music Artist", it)
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class StatsDashboardData(
    val totalVideoBytes: Long,
    val totalAudioBytes: Long,
    val totalBytes: Long,
    val totalVideoDurationMs: Long,
    val totalAudioDurationMs: Long,
    val shortsCount: Int,
    val watchedCount: Int,
    val inProgressCount: Int,
    val addedLast7Days: Int,
    val avgVideoDurationMs: Long,
    val avgAudioDurationMs: Long,
    val resolutionBuckets: List<Map.Entry<String, Int>>,
    val videoFormats: List<Map.Entry<String, Int>>,
    val audioFormats: List<Map.Entry<String, Int>>,
    val topFolders: List<Triple<String, Int, Long>>,
    val largestVideo: MediaItem?,
    val longestVideo: MediaItem?,
    val longestAudio: MediaItem?,
    val topArtistLabel: String?
)

@Composable
private fun StatsKpiCard(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = KCTheme.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.card),
        shape = KCShapes.Card,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(label, color = colors.muted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(value, color = accent, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(sub, color = colors.muted, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun StatsKeyValueRow(label: String, value: String) {
    val colors = KCTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.muted,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            color = colors.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

@Composable
private fun StatsBarRow(
    label: String,
    valueText: String,
    fraction: Float,
    barColor: Color
) {
    val colors = KCTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = colors.text,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = valueText,
                color = barColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(KCShapes.Pill)
                .background(colors.card2)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .height(6.dp)
                    .clip(KCShapes.Pill)
                    .background(barColor)
            )
        }
    }
}

// -------------------------------------------------------------
// 12. CASTING & DLNA DISCOVERY PAGE
// -------------------------------------------------------------
@Composable
fun CastingToolPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    allVideos: List<MediaItem>,
    allAudios: List<MediaItem>,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val themeColors = KCTheme.colors
    val scope = rememberCoroutineScope()
    var isScanning by remember { mutableStateOf(false) }
    var devices by remember { mutableStateOf<List<DiscoveredCastDevice>>(emptyList()) }
    var selectedDevice by remember { mutableStateOf<DiscoveredCastDevice?>(null) }
    val isCastStreamRunning by LanShareAndCastHelper.isServerRunning.collectAsStateWithLifecycle()
    val castStreamUrl by LanShareAndCastHelper.serverUrl.collectAsStateWithLifecycle()
    var activeCastTitle by remember { mutableStateOf("") }

    fun scanCastDevices() {
        scope.launch {
            isScanning = true
            devices = LanShareAndCastHelper.discoverCastAndDlnaDevices(context)
            isScanning = false
        }
    }

    LaunchedEffect(Unit) {
        scanCastDevices()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (themeColors.isLight) Color.Transparent else themeColors.bg)
    ) {
        SubPageTopBar(
            title = "Cast & DLNA",
            onBack = onBack,
            actions = {
                IconButton(onClick = { scanCastDevices() }) {
                    Icon(AppIcons.Refresh, contentDescription = "Rescan Cast Devices", tint = themeColors.text)
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = themeColors.card),
                    shape = KCShapes.Card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(AppIcons.Cast, contentDescription = null, tint = themeColors.text.copy(alpha = 0.85f), modifier = Modifier.size(24.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Google Cast & DLNA Renderer Discovery", color = themeColors.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text(LanShareAndCastHelper.getAndroidVersionNote(), color = themeColors.muted, fontSize = 11.5.sp)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { scanCastDevices() },
                                enabled = !isScanning,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = themeColors.accent,
                                    contentColor = themeColors.onAccent
                                ),
                                shape = KCShapes.Pill,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (isScanning) "Scanning..." else "Scan Devices", color = themeColors.onAccent, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    try {
                                        context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        })
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "System Cast settings unavailable on this device", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = themeColors.card2,
                                    contentColor = themeColors.text
                                ),
                                shape = KCShapes.Pill,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("System Cast", color = themeColors.text, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            if (isCastStreamRunning && castStreamUrl.isNotBlank()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = themeColors.card2),
                        shape = KCShapes.Card,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cast_active_stream_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (activeCastTitle.isNotBlank()) {
                                    "Local Stream Active • $activeCastTitle"
                                } else {
                                    "Local Stream Active"
                                },
                                color = themeColors.text,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = castStreamUrl,
                                color = themeColors.accent,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Select your TV in System Cast or open this URL on your Smart TV browser.",
                                color = themeColors.muted,
                                fontSize = 11.5.sp
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("Cast Stream URL", castStreamUrl))
                                        Toast.makeText(context, "Stream URL copied", Toast.LENGTH_SHORT).show()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = themeColors.accent,
                                        contentColor = themeColors.onAccent
                                    ),
                                    shape = KCShapes.Pill,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cast_copy_url_button")
                                ) {
                                    Text("Copy URL", color = themeColors.onAccent, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                }
                                Button(
                                    onClick = {
                                        LanShareAndCastHelper.stopHttpShareServer()
                                        activeCastTitle = ""
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = themeColors.card,
                                        contentColor = themeColors.text
                                    ),
                                    shape = KCShapes.Pill,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cast_stop_stream_button")
                                ) {
                                    Text("Stop Stream", color = themeColors.text, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            if (isScanning) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = themeColors.accent)
                    }
                }
            } else if (devices.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = themeColors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No Google Cast, DLNA MediaRenderer, or Wireless Display receivers found on the current Wi-Fi network.",
                            color = themeColors.muted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(devices, key = { it.id }) { dev ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (selectedDevice?.id == dev.id) themeColors.card2 else themeColors.card
                        ),
                        shape = KCShapes.Card,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .clickable { selectedDevice = dev }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(AppIcons.Cast, contentDescription = null, tint = themeColors.text.copy(alpha = 0.85f), modifier = Modifier.size(26.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dev.name, color = themeColors.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${dev.protocol} • ${dev.address}", color = themeColors.accent, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (dev.description.isNotBlank()) {
                                    Text(dev.description, color = themeColors.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            if (selectedDevice != null) {
                item {
                    Text(
                        text = "Send Media to ${selectedDevice?.name}",
                        color = themeColors.text,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }
                items((allVideos + allAudios).take(12), key = { it.id }) { media ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = themeColors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .clickable {
                                activeCastTitle = media.title
                                LanShareAndCastHelper.startHttpShareServer(context, scope, listOf(media))
                                Toast.makeText(
                                    context,
                                    "Stream ready — pick your TV in Cast Settings or copy the URL",
                                    Toast.LENGTH_SHORT
                                ).show()
                                try {
                                    context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    })
                                } catch (_: Exception) {
                                    Toast.makeText(context, "System Cast settings unavailable — copy the stream URL above", Toast.LENGTH_SHORT).show()
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(media.title, color = themeColors.text, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${media.format} • ${formatTime(media.durationMs)}", color = themeColors.muted, fontSize = 11.sp)
                            }
                            Icon(AppIcons.Cast, contentDescription = "Cast Media", tint = themeColors.text)
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// 13. BATCH RENAME & MOVE TOOL PAGE
// -------------------------------------------------------------
@Composable
fun BatchRenameMovePage(
    viewModel: KCPlayerViewModel,
    allVideos: List<MediaItem>,
    allAudios: List<MediaItem>,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val themeColors = KCTheme.colors
    val scope = rememberCoroutineScope()
    val allItems = remember(allVideos, allAudios) { allVideos + allAudios }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var renamePrefix by remember { mutableStateOf("KC_Media") }
    var startNumberText by remember { mutableStateOf("1") }
    var targetFolderPath by remember { mutableStateOf("/storage/emulated/0/KC Player/Organized") }
    var isProcessing by remember { mutableStateOf(false) }
    var lastResultText by remember { mutableStateOf("") }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = SystemPermissionHelper.OpenDocumentTreeFromGeneralStorage(
            SystemPermissionHelper.GENERAL_MOVIES_INITIAL_URI
        )
    ) { treeUri ->
        if (treeUri != null) {
            SystemPermissionHelper.resolveTreeUriToPath(treeUri)?.let { resolved ->
                targetFolderPath = resolved
            }
        }
    }

    val selectedItems = remember(selectedIds, allItems) { allItems.filter { it.id in selectedIds } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (themeColors.isLight) Color.Transparent else themeColors.bg)
    ) {
        SubPageTopBar(title = "Batch Rename & Move", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = themeColors.card),
                    shape = KCShapes.Card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Batch Actions (${selectedItems.size} selected)", color = themeColors.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = renamePrefix,
                                onValueChange = { renamePrefix = it },
                                label = { Text("Prefix") },
                                singleLine = true,
                                shape = KCShapes.TextField,
                                modifier = Modifier.weight(2f)
                            )
                            OutlinedTextField(
                                value = startNumberText,
                                onValueChange = { startNumberText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Start #") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = KCShapes.TextField,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedTextField(
                            value = targetFolderPath,
                            onValueChange = { targetFolderPath = it },
                            label = { Text("Target Move Folder") },
                            singleLine = true,
                            shape = KCShapes.TextField,
                            trailingIcon = {
                                IconButton(
                                    onClick = { folderPickerLauncher.launch(null) },
                                    modifier = Modifier.testTag("batch_browse_folder_button")
                                ) {
                                    Icon(
                                        imageVector = AppIcons.FolderOpen,
                                        contentDescription = "Browse Folder",
                                        tint = themeColors.text
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        isProcessing = true
                                        val count = FileToolsHelper.batchRenameFiles(
                                            context = context,
                                            items = selectedItems,
                                            prefix = renamePrefix,
                                            startNumber = startNumberText.toIntOrNull() ?: 1
                                        )
                                        viewModel.scanAllMedia()
                                        lastResultText = "Renamed $count of ${selectedItems.size} file(s)"
                                        isProcessing = false
                                    }
                                },
                                enabled = !isProcessing && selectedItems.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = themeColors.accent,
                                    contentColor = themeColors.onAccent
                                ),
                                shape = KCShapes.Pill,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Rename All", color = themeColors.onAccent, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            }

                            Button(
                                onClick = {
                                    scope.launch {
                                        isProcessing = true
                                        val moved = FileToolsHelper.batchMoveFiles(
                                            context = context,
                                            items = selectedItems,
                                            targetDirPath = targetFolderPath.trim()
                                        )
                                        viewModel.scanAllMedia()
                                        lastResultText = "Moved $moved of ${selectedItems.size} file(s)"
                                        isProcessing = false
                                    }
                                },
                                enabled = !isProcessing && selectedItems.isNotEmpty() && targetFolderPath.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = themeColors.card2,
                                    contentColor = themeColors.text
                                ),
                                shape = KCShapes.Pill,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(AppIcons.DriveFileMove, contentDescription = null, tint = themeColors.text, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Move All", color = themeColors.text, fontSize = 12.sp)
                            }
                        }

                        if (lastResultText.isNotBlank()) {
                            Text(lastResultText, color = themeColors.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            items(allItems, key = { it.id }) { item ->
                val checked = item.id in selectedIds
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (checked) themeColors.accent.copy(alpha = 0.14f) else themeColors.card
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
                            .padding(horizontal = 10.dp, vertical = 8.dp),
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
                            Text(item.title, color = themeColors.text, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${item.folderName} • ${item.format}", color = themeColors.muted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// 14. FILE HASH CHECKER (MD5 / SHA-256) PAGE
// -------------------------------------------------------------
@Composable
fun FileHashCheckerPage(
    allVideos: List<MediaItem>,
    allAudios: List<MediaItem>,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val themeColors = KCTheme.colors
    val scope = rememberCoroutineScope()
    var isHashing by remember { mutableStateOf(false) }
    var hashResult by remember { mutableStateOf<FileHashResult?>(null) }
    var hashError by remember { mutableStateOf<String?>(null) }
    var expectedHash by remember { mutableStateOf("") }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = SystemPermissionHelper.OpenDocumentFromGeneralStorage()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isHashing = true
                hashError = null
                val name = uri.lastPathSegment?.substringAfterLast("/") ?: "Selected File"
                val result = FileToolsHelper.computeFileHashes(context, uri.toString(), "", name)
                hashResult = result.getOrNull()
                hashError = result.exceptionOrNull()?.message
                isHashing = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (themeColors.isLight) Color.Transparent else themeColors.bg)
    ) {
        SubPageTopBar(title = "File Hash Checker", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = themeColors.card),
                    shape = KCShapes.Card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Compute MD5 & SHA-256 Checksum", color = themeColors.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Button(
                            onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = themeColors.accent,
                                contentColor = themeColors.onAccent
                            ),
                            shape = KCShapes.Pill,
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(AppIcons.FolderOpen, contentDescription = null, tint = themeColors.onAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pick Any Device File", color = themeColors.onAccent, fontWeight = FontWeight.SemiBold)
                        }

                        if (isHashing) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(color = themeColors.accent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text("Computing cryptographic digests...", color = themeColors.muted, fontSize = 12.5.sp)
                            }
                        }

                        hashError?.let {
                            Text(it, color = Color(0xFFEF4444), fontSize = 12.sp)
                        }

                        hashResult?.let { res ->
                            Surface(
                                color = themeColors.card2,
                                shape = KCShapes.Card,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("${res.fileName} (${res.sizeBytes / 1024} KB)", color = themeColors.text, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("MD5: ${res.md5}", color = themeColors.muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                        IconButton(
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                cm.setPrimaryClip(ClipData.newPlainText("MD5", res.md5))
                                            },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(AppIcons.ContentCopy, contentDescription = "Copy MD5", tint = themeColors.text, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("SHA-256: ${res.sha256}", color = themeColors.muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                        IconButton(
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                cm.setPrimaryClip(ClipData.newPlainText("SHA256", res.sha256))
                                            },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(AppIcons.ContentCopy, contentDescription = "Copy SHA-256", tint = themeColors.text, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    OutlinedTextField(
                                        value = expectedHash,
                                        onValueChange = { expectedHash = it },
                                        label = { Text("Compare Expected MD5 / SHA-256") },
                                        singleLine = true,
                                        shape = KCShapes.TextField,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (expectedHash.isNotBlank()) {
                                        val norm = expectedHash.trim()
                                        val matched = norm.equals(res.md5, true) || norm.equals(res.sha256, true)
                                        Text(
                                            text = if (matched) "Checksum Verified: Exact Match" else "Checksum Mismatch",
                                            color = if (matched) Color(0xFF10B981) else Color(0xFFEF4444),
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("Or Select From Media Library", color = themeColors.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            items((allVideos + allAudios).take(25), key = { it.id }) { media ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = themeColors.card),
                    shape = KCShapes.Card,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KCShapes.Card)
                        .clickable {
                            scope.launch {
                                isHashing = true
                                hashError = null
                                val result = FileToolsHelper.computeFileHashes(context, media.uri, media.filePath, media.fileName.ifBlank { media.title })
                                hashResult = result.getOrNull()
                                hashError = result.exceptionOrNull()?.message
                                isHashing = false
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(media.title, color = themeColors.text, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${media.format} • ${media.folderName}", color = themeColors.muted, fontSize = 11.5.sp)
                        }
                        Text("Check", color = themeColors.accent, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// 15. DEBUG LOG VIEWER & CRASH REPORTER PAGE
// -------------------------------------------------------------
@Composable
fun LogViewerCrashReportPage(
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val themeColors = KCTheme.colors
    var logs by remember {
        mutableStateOf(AppLogger.getLogs().filter { it.level == "ERROR" || it.level == "CRASH" })
    }
    var crashReport by remember { mutableStateOf(AppLogger.getLastCrashReport()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (themeColors.isLight) Color.Transparent else themeColors.bg)
    ) {
        SubPageTopBar(
            title = "Error Logs & Crash Reports",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = {
                        logs = AppLogger.getLogs().filter { it.level == "ERROR" || it.level == "CRASH" }
                        crashReport = AppLogger.getLastCrashReport()
                    }
                ) {
                    Icon(AppIcons.Refresh, contentDescription = "Refresh Logs", tint = themeColors.text)
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            try {
                                context.startActivity(AppLogger.buildGitHubBugReportIntent())
                            } catch (_: Exception) {
                                Toast.makeText(context, "Unable to open browser", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = themeColors.accent,
                            contentColor = themeColors.onAccent
                        ),
                        shape = KCShapes.Pill,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("error_logs_github_button")
                    ) {
                        Icon(AppIcons.BugReport, contentDescription = null, tint = themeColors.onAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("GitHub", color = themeColors.onAccent, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            try {
                                context.startActivity(AppLogger.buildCrashEmailIntent())
                            } catch (_: Exception) {
                                Toast.makeText(context, "No email app found for ${AppLogger.DEVELOPER_EMAIL}", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = themeColors.card2,
                            contentColor = themeColors.text
                        ),
                        shape = KCShapes.Pill,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(AppIcons.Email, contentDescription = null, tint = themeColors.text, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Email", color = themeColors.text, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("KC Player Error Report", AppLogger.buildFullReportText()))
                            Toast.makeText(context, "Report copied", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = themeColors.card2,
                            contentColor = themeColors.text
                        ),
                        shape = KCShapes.Pill
                    ) {
                        Icon(AppIcons.ContentCopy, contentDescription = "Copy Report", tint = themeColors.text, modifier = Modifier.size(16.dp))
                    }

                    Button(
                        onClick = {
                            AppLogger.clearAll()
                            logs = emptyList()
                            crashReport = ""
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = themeColors.card2,
                            contentColor = themeColors.muted
                        ),
                        shape = KCShapes.Pill
                    ) {
                        Text("Clear", color = themeColors.muted, fontSize = 12.sp)
                    }
                }
            }

            if (crashReport.isNotBlank()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFEF4444).copy(alpha = 0.14f)),
                        shape = KCShapes.Card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(AppIcons.BugReport, contentDescription = null, tint = themeColors.text, modifier = Modifier.size(18.dp))
                                Text("Last Recorded Crash Stacktrace", color = Color(0xFFEF4444), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            }
                            Text(crashReport, color = themeColors.text, fontSize = 11.sp, lineHeight = 15.sp)
                        }
                    }
                }
            }

            item {
                Text("Error Logs (${logs.size}) • Developer: ${AppLogger.DEVELOPER_EMAIL}", color = themeColors.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            if (logs.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = themeColors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No errors or crashes logged yet.",
                            color = themeColors.muted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(logs) { entry ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = themeColors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "[${entry.timestamp}] ${entry.level} • ${entry.tag}",
                                color = Color(0xFFEF4444),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            )
                            Text(entry.message, color = themeColors.text, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
