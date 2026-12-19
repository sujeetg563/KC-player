package com.kclab.kcplayer.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.ui.components.formatTime
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCTheme

@Composable
fun ChapterVideosPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    allVideos: List<MediaItem>,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val themeColors = KCTheme.colors

    var selectedVideoForChapterEdit by remember { mutableStateOf<MediaItem?>(null) }
    var bulkChapterText by remember { mutableStateOf("") }
    var chapterTitleInput by remember { mutableStateOf("") }
    var chapterMinutesInput by remember { mutableStateOf("0") }
    var chapterSecondsInput by remember { mutableStateOf("0") }
    var searchQuery by remember { mutableStateOf("") }
    var showOnlyWithChapters by remember { mutableStateOf(false) }

    // Automatically discover pre-existing chapters (embedded MP4 metadata, sidecar .chapters.json, downloaded chapters)
    LaunchedEffect(allVideos) {
        viewModel.discoverPreExistingChaptersForVideos(allVideos)
    }

    val videosWithChaptersCount = remember(allVideos, uiState.videoChapters) {
        allVideos.count { !uiState.videoChapters[it.id].isNullOrEmpty() }
    }

    val displayVideos = remember(allVideos, uiState.videoChapters, searchQuery, showOnlyWithChapters) {
        allVideos
            .filter { video ->
                val matchesSearch = searchQuery.isBlank() ||
                    video.title.contains(searchQuery, ignoreCase = true) ||
                    video.folderName.contains(searchQuery, ignoreCase = true)
                val hasChapters = !uiState.videoChapters[video.id].isNullOrEmpty()
                matchesSearch && (!showOnlyWithChapters || hasChapters)
            }
            .sortedWith(
                compareByDescending<MediaItem> { !uiState.videoChapters[it.id].isNullOrEmpty() }
                    .thenByDescending { uiState.videoChapters[it.id]?.size ?: 0 }
                    .thenByDescending { it.dateModified }
            )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (themeColors.isLight) Color.Transparent else themeColors.bg)
            .testTag("chapter_videos_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search any video to view or add chapters...", color = themeColors.muted, fontSize = 13.sp) },
                leadingIcon = { Icon(AppIcons.Search, contentDescription = null, tint = themeColors.muted, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = KCShapes.TextField,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("chapter_search_field")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = KCShapes.Pill,
                    color = if (!showOnlyWithChapters) themeColors.accent else themeColors.card,
                    modifier = Modifier
                        .clip(KCShapes.Pill)
                        .clickable { showOnlyWithChapters = false }
                        .testTag("chapter_filter_all")
                ) {
                    Text(
                        text = "All Videos (${allVideos.size})",
                        color = if (!showOnlyWithChapters) themeColors.onAccent else themeColors.text,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
                Surface(
                    shape = KCShapes.Pill,
                    color = if (showOnlyWithChapters) themeColors.accent else themeColors.card,
                    modifier = Modifier
                        .clip(KCShapes.Pill)
                        .clickable { showOnlyWithChapters = true }
                        .testTag("chapter_filter_with_chapters")
                ) {
                    Text(
                        text = "With Chapters ($videosWithChaptersCount)",
                        color = if (showOnlyWithChapters) themeColors.onAccent else themeColors.text,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        if (displayVideos.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (showOnlyWithChapters) "No videos with chapters yet. Switch to All Videos to add chapters to any video." else "No videos found",
                    color = themeColors.muted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(24.dp)
                )
            }
        } else {
            LazyColumn(
                state = rememberLazyListState(),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 6.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(displayVideos, key = { it.uri }, contentType = { "chapter_video_card" }) { video ->
                    val chapters = uiState.videoChapters[video.id].orEmpty()
                    Card(
                        colors = CardDefaults.cardColors(containerColor = themeColors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.playVideoInList(video, displayVideos) }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(96.dp)
                                        .aspectRatio(16f / 9f)
                                        .clip(KCShapes.Thumbnail)
                                        .background(themeColors.card2),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val parsedUri = remember(video.uri) { Uri.parse(video.uri) }
                                    val parsedMediaId = remember(video.id) { video.id.substringAfterLast("_").toLongOrNull() ?: 0L }
                                    com.kclab.kcplayer.ui.components.VideoThumbnail(
                                        uri = parsedUri,
                                        mediaId = parsedMediaId,
                                        filePath = video.filePath,
                                        customThumbnailUri = video.artworkUri,
                                        lastModified = video.dateModified,
                                        fileSize = video.sizeBytes
                                    )
                                    Surface(
                                        shape = KCShapes.Pill,
                                        color = Color.Black.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(4.dp)
                                    ) {
                                        Text(
                                            text = formatTime(video.durationMs),
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = video.title,
                                        color = themeColors.text,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = if (chapters.isNotEmpty()) {
                                            "${chapters.size} Chapters • Saved Permanently"
                                        } else {
                                            "No Chapters • ${formatTime(video.durationMs)}"
                                        },
                                        color = if (chapters.isNotEmpty()) themeColors.accent else themeColors.muted,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Surface(
                                    shape = KCShapes.Pill,
                                    color = if (chapters.isNotEmpty()) themeColors.accent.copy(alpha = 0.16f) else themeColors.card2,
                                    modifier = Modifier
                                        .clip(KCShapes.Pill)
                                        .clickable {
                                            selectedVideoForChapterEdit = video
                                            bulkChapterText = ""
                                            chapterTitleInput = ""
                                            chapterMinutesInput = "0"
                                            chapterSecondsInput = "0"
                                        }
                                        .testTag("chapter_count_badge_${video.id}")
                                ) {
                                    Text(
                                        text = "${chapters.size}",
                                        color = if (chapters.isNotEmpty()) themeColors.accent else themeColors.muted,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        selectedVideoForChapterEdit = video
                                        bulkChapterText = ""
                                        chapterTitleInput = ""
                                        chapterMinutesInput = "0"
                                        chapterSecondsInput = "0"
                                    },
                                    shape = KCShapes.Pill,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("add_chapter_btn_${video.id}")
                                ) {
                                    Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Add Chapter", fontSize = 12.sp)
                                }
                            }

                            if (chapters.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    chapters.forEachIndexed { idx, ch ->
                                        Surface(
                                            shape = KCShapes.Pill,
                                            color = themeColors.card2,
                                            modifier = Modifier
                                                .clip(KCShapes.Pill)
                                                .clickable {
                                                    viewModel.playVideoInList(
                                                        clickedVideo = video,
                                                        videoList = displayVideos,
                                                        resume = false,
                                                        customStartPositionMs = ch.positionMs
                                                    )
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.PlayArrow,
                                                    contentDescription = null,
                                                    tint = themeColors.text,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "${idx + 1}. ${ch.title} (${formatTime(ch.positionMs)})",
                                                    color = themeColors.text,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Icon(
                                                    imageVector = AppIcons.Clear,
                                                    contentDescription = "Delete Chapter",
                                                    tint = themeColors.muted,
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clickable { viewModel.removeVideoChapter(video.id, ch.id) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedVideoForChapterEdit?.let { video ->
        com.kclab.kcplayer.ui.components.IosAlertSheet(
            onDismissRequest = { selectedVideoForChapterEdit = null },
            title = {
                Text("Add Chapters", color = themeColors.text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(video.title, color = themeColors.accent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)

                    Text(
                        text = "Single Chapter",
                        color = themeColors.text,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = chapterTitleInput,
                        onValueChange = { chapterTitleInput = it },
                        label = { Text("Chapter Title") },
                        placeholder = { Text("e.g. Intro, Part 2") },
                        singleLine = true,
                        shape = KCShapes.TextField,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = chapterMinutesInput,
                            onValueChange = { chapterMinutesInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Minutes") },
                            singleLine = true,
                            shape = KCShapes.TextField,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = chapterSecondsInput,
                            onValueChange = { chapterSecondsInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Seconds") },
                            singleLine = true,
                            shape = KCShapes.TextField,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = themeColors.border)

                    Text(
                        text = "Or Paste Multiple Timestamps:",
                        color = themeColors.text,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = bulkChapterText,
                        onValueChange = { bulkChapterText = it },
                        label = { Text("Paste timestamps & chapter names") },
                        placeholder = { Text("00:00 Intro, 05:30 Highlights, 12:45 Ending") },
                        minLines = 3,
                        maxLines = 5,
                        shape = KCShapes.TextField,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (chapterTitleInput.isNotBlank()) {
                            val mins = chapterMinutesInput.toLongOrNull() ?: 0L
                            val secs = chapterSecondsInput.toLongOrNull() ?: 0L
                            val posMs = ((mins * 60L) + secs).coerceAtLeast(0L) * 1000L
                            viewModel.addVideoChapter(video.id, chapterTitleInput.trim(), posMs)
                        }
                        if (bulkChapterText.isNotBlank()) {
                            viewModel.parseAndAddChaptersFromText(video.id, bulkChapterText)
                        }
                        selectedVideoForChapterEdit = null
                    },
                    shape = KCShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = themeColors.accent,
                        contentColor = themeColors.onAccent
                    )
                ) {
                    Text("Save Chapters", color = themeColors.onAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedVideoForChapterEdit = null }) {
                    Text("Cancel", color = themeColors.muted)
                }
            }
        )
    }
}
