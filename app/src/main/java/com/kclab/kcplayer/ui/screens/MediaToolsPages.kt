package com.kclab.kcplayer.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.ui.components.IosAlertSheet
import com.kclab.kcplayer.ui.components.formatTime
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.ui.theme.PlusJakartaSansFontFamily
import com.kclab.kcplayer.util.ConvertedAudioResult
import com.kclab.kcplayer.util.MediaToolsEngine
import com.kclab.kcplayer.util.SelfDestructPackage
import com.kclab.kcplayer.util.SplitAudioPartResult
import com.kclab.kcplayer.util.SystemPermissionHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

// -----------------------------------------------------------------------------
// 1. MP4 TO MP3 CONVERTER (Single & Batch, 128k / 192k / 320k -> Music/KC Player/)
// -----------------------------------------------------------------------------
@Composable
fun Mp4ToMp3ConverterPage(
    viewModel: KCPlayerViewModel,
    allVideos: List<MediaItem>,
    playlists: List<com.kclab.kcplayer.UserPlaylist> = emptyList(),
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val context = LocalContext.current
    val conversionState by viewModel.mp3ConversionState.collectAsState()

    val localVideos = remember(allVideos) { allVideos.filter { !it.filePath.startsWith("cloud://") } }
    val localVideosById = remember(localVideos) { localVideos.associateBy { it.id } }
    val videoFolders = remember(localVideos) {
        localVideos.groupBy { it.folderName.ifBlank { "Videos" } }
            .entries
            .sortedByDescending { it.value.size }
    }
    val videoPlaylists = remember(playlists, localVideosById) {
        playlists.mapNotNull { pl ->
            val items = pl.mediaIds.mapNotNull { localVideosById[it] }
            if (items.isNotEmpty()) pl.name to items else null
        }
    }
    val selectedIds = remember { mutableStateListOf<String>() }

    // Pre-select a video when opened via "Convert to MP3" in the video item options sheet
    LaunchedEffect(conversionState.preselectedVideoId, localVideos) {
        val targetId = conversionState.preselectedVideoId
        if (!targetId.isNullOrBlank() && localVideos.any { it.id == targetId }) {
            selectedIds.clear()
            selectedIds.add(targetId)
            viewModel.consumePreselectedMp3VideoId()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.dismissMp3CompletedMessage()
    }

    val bitrateKbps = conversionState.bitrateKbps
    val isConverting = conversionState.isConverting
    val currentFileTitle = conversionState.currentFileTitle
    val currentFileThumb = conversionState.currentFileThumbnailUri
    val currentFileIndex = conversionState.currentFileIndex
    val totalFilesCount = conversionState.totalFilesCount
    val currentFileProgress = conversionState.currentFileProgress
    val results = conversionState.results

    val canvasBg = if (colors.isLight) Color.Transparent else colors.bg

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .testTag("mp4_to_mp3_page"),
        contentPadding = PaddingValues(
            start = KCSpacing.ScreenHorizontal,
            end = KCSpacing.ScreenHorizontal,
            top = 10.dp,
            bottom = KCSpacing.BottomNavClearance
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Bitrate & Output Config Card
        item(key = "converter_config") {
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
                        text = "Single & Batch Audio Extractor",
                        color = colors.text,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Output folder: Music/KC Player/ • Saves video cover art",
                        color = colors.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(128, 192, 320).forEach { br ->
                            val active = bitrateKbps == br
                            Surface(
                                shape = KCShapes.Pill,
                                color = if (active) colors.accent else colors.card2,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(KCShapes.Pill)
                                    .clickable(enabled = !isConverting) { viewModel.setMp3BitrateKbps(br) }
                                    .testTag("bitrate_option_$br")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${br}k",
                                        color = if (active) Color.White else colors.text,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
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
                                selectedIds.addAll(localVideos.map { it.id })
                            },
                            enabled = !isConverting && localVideos.isNotEmpty(),
                            shape = KCShapes.Pill,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Select All", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        OutlinedButton(
                            onClick = { selectedIds.clear() },
                            enabled = !isConverting && selectedIds.isNotEmpty(),
                            shape = KCShapes.Pill,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Clear", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = "${selectedIds.size} selected",
                            color = colors.accent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    if (videoPlaylists.isNotEmpty() || videoFolders.size > 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Quick Select Playlist or Folder",
                                color = colors.muted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                videoPlaylists.forEach { (plName, plItems) ->
                                    val allChosen = plItems.all { selectedIds.contains(it.id) }
                                    Surface(
                                        shape = KCShapes.Pill,
                                        color = if (allChosen) colors.accent else colors.card2,
                                        modifier = Modifier
                                            .clip(KCShapes.Pill)
                                            .clickable(enabled = !isConverting) {
                                                selectedIds.clear()
                                                selectedIds.addAll(plItems.map { it.id })
                                            }
                                    ) {
                                        Text(
                                            text = "Playlist: $plName (${plItems.size})",
                                            color = if (allChosen) Color.White else colors.text,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                                videoFolders.forEach { (folderName, folderItems) ->
                                    val allChosen = folderItems.all { selectedIds.contains(it.id) }
                                    Surface(
                                        shape = KCShapes.Pill,
                                        color = if (allChosen) colors.accent.copy(alpha = 0.85f) else colors.card2,
                                        modifier = Modifier
                                            .clip(KCShapes.Pill)
                                            .clickable(enabled = !isConverting) {
                                                selectedIds.clear()
                                                selectedIds.addAll(folderItems.map { it.id })
                                            }
                                    ) {
                                        Text(
                                            text = "$folderName (${folderItems.size})",
                                            color = if (allChosen) Color.White else colors.text,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (isConverting) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 56.dp, height = 36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.card2),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (currentFileThumb.isNotBlank()) {
                                        com.kclab.kcplayer.ui.components.VideoThumbnail(
                                            uri = remember(currentFileThumb) { Uri.parse(currentFileThumb) },
                                            mediaId = currentFileTitle.hashCode().toLong(),
                                            filePath = currentFileThumb,
                                            customThumbnailUri = if (currentFileThumb.startsWith("http") || currentFileThumb.endsWith(".jpg") || currentFileThumb.endsWith(".png")) {
                                                currentFileThumb
                                            } else {
                                                ""
                                            },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = AppIcons.Movie,
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Converting ($currentFileIndex/$totalFilesCount): $currentFileTitle",
                                        color = colors.text,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${(currentFileProgress * 100).toInt()}% • Embedding video thumbnail",
                                        color = colors.accent,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = { currentFileProgress.coerceIn(0f, 1f) },
                                color = colors.accent,
                                trackColor = colors.card2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(KCShapes.Pill)
                            )
                            Text(
                                text = "Runs in background if you navigate back",
                                color = colors.muted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                            OutlinedButton(
                                onClick = { viewModel.cancelMp3Conversion() },
                                shape = KCShapes.Pill,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cancel_mp4_to_mp3_button")
                            ) {
                                Text("Cancel Conversion", color = colors.iosRed, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    } else {
                        Button(
                            onClick = {
                                val chosen = localVideos.filter { selectedIds.contains(it.id) }
                                if (chosen.isEmpty()) {
                                    Toast.makeText(context, "Select at least one video", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                viewModel.startMp3Conversion(chosen, bitrateKbps)
                            },
                            enabled = selectedIds.isNotEmpty(),
                            shape = KCShapes.Pill,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("start_mp4_to_mp3_button")
                        ) {
                            Icon(imageVector = AppIcons.Headphones, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (selectedIds.size > 1) "Convert ${selectedIds.size} Videos (${bitrateKbps}k)"
                                else "Convert to Audio (${bitrateKbps}k)",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }

        // Converted Outputs
        if (results.isNotEmpty()) {
            item(key = "converted_header") {
                Text(
                    text = "Converted Audio (${results.size})",
                    color = colors.text,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            items(results, key = { it.outputFile.absolutePath }) { item ->
                Surface(
                    shape = KCShapes.Card,
                    color = colors.card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.iosGreen.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (item.thumbnailUri.isNotBlank()) {
                                com.kclab.kcplayer.ui.components.VideoThumbnail(
                                    uri = remember(item.thumbnailUri) { Uri.parse(item.thumbnailUri) },
                                    mediaId = item.outputFile.absolutePath.hashCode().toLong(),
                                    filePath = item.outputFile.absolutePath,
                                    customThumbnailUri = if (item.thumbnailUri.startsWith("http") || item.thumbnailUri.endsWith(".jpg") || item.thumbnailUri.endsWith(".png")) {
                                        item.thumbnailUri
                                    } else {
                                        ""
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = AppIcons.MusicNote,
                                    contentDescription = null,
                                    tint = colors.iosGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.outputFile.name,
                                color = colors.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("${item.bitrateKbps} kbps • ${formatMb(item.sizeBytes)}")
                                    if (item.hasEmbeddedArtwork) append(" • Art saved")
                                },
                                color = colors.muted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = {
                                viewModel.playLocalFileDirect(item.outputFile.absolutePath, item.sourceTitle, isAudio = true)
                            }
                        ) {
                            Icon(imageVector = AppIcons.PlayArrow, contentDescription = "Play", tint = colors.accent)
                        }
                        IconButton(
                            onClick = {
                                SystemPermissionHelper.shareMediaFile(
                                    context = context,
                                    rawUri = Uri.fromFile(item.outputFile).toString(),
                                    filePath = item.outputFile.absolutePath,
                                    title = item.sourceTitle,
                                    mimeType = "audio/*"
                                )
                            }
                        ) {
                            Icon(imageVector = AppIcons.Share, contentDescription = "Share", tint = colors.muted)
                        }
                    }
                }
            }
        }

        // Video Picker List
        item(key = "video_picker_header") {
            Text(
                text = "Select Videos (${localVideos.size})",
                color = colors.text,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        if (localVideos.isEmpty()) {
            item(key = "no_local_videos") {
                Text(
                    text = "No local videos found on device.",
                    color = colors.muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            items(localVideos, key = { it.id }) { video ->
                val checked = selectedIds.contains(video.id)
                Surface(
                    shape = KCShapes.Card,
                    color = if (checked) colors.accent.copy(alpha = 0.12f) else colors.card,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KCShapes.Card)
                        .clickable(enabled = !isConverting) {
                            if (checked) selectedIds.remove(video.id) else selectedIds.add(video.id)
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
                            onCheckedChange = { isChecked ->
                                if (!isConverting) {
                                    if (isChecked) {
                                        if (!selectedIds.contains(video.id)) selectedIds.add(video.id)
                                    } else {
                                        selectedIds.remove(video.id)
                                    }
                                }
                            },
                            colors = CheckboxDefaults.colors(checkedColor = colors.accent)
                        )
                        Box(
                            modifier = Modifier
                                .size(width = 56.dp, height = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.card2),
                            contentAlignment = Alignment.Center
                        ) {
                            com.kclab.kcplayer.ui.components.VideoThumbnail(
                                uri = remember(video.uri) { Uri.parse(video.uri) },
                                mediaId = video.id.toLongOrNull() ?: video.id.hashCode().toLong(),
                                filePath = video.filePath,
                                customThumbnailUri = video.artworkUri,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = video.title,
                                color = colors.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${video.folderName.ifBlank { "Video" }} • ${formatTime(video.durationMs)} • ${formatMb(video.sizeBytes)}",
                                color = colors.muted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// 2. AUDIO SPLITTER (N Equal Parts OR Fixed Duration Intervals)
// -----------------------------------------------------------------------------
@Composable
fun AudioSplitterPage(
    viewModel: KCPlayerViewModel,
    allAudios: List<MediaItem>,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val localAudios = remember(allAudios) { allAudios.filter { !it.filePath.startsWith("cloud://") } }
    var selectedAudio by remember(localAudios) { mutableStateOf(localAudios.firstOrNull()) }
    var isSplitting by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf("") }
    var progressFraction by remember { mutableFloatStateOf(0f) }
    var splitJob by remember { mutableStateOf<Job?>(null) }
    val splitResults = remember { mutableStateListOf<SplitAudioPartResult>() }

    val canvasBg = if (colors.isLight) Color.Transparent else colors.bg

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .testTag("audio_splitter_page"),
        contentPadding = PaddingValues(
            start = KCSpacing.ScreenHorizontal,
            end = KCSpacing.ScreenHorizontal,
            top = 10.dp,
            bottom = KCSpacing.BottomNavClearance
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "splitter_config") {
            Surface(
                shape = KCShapes.Card,
                color = colors.card,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val activeAudio = selectedAudio
                    if (activeAudio != null) {
                        val durationSec = (activeAudio.durationMs / 1000L).coerceAtLeast(1L)
                        val dynamicParts = when {
                            durationSec <= 45L -> 2
                            durationSec <= 120L -> 3
                            durationSec <= 240L -> 4
                            durationSec <= 420L -> ((durationSec / 55L).toInt()).coerceIn(4, 8)
                            durationSec <= 1800L -> ((durationSec / 120L).toInt()).coerceIn(5, 15)
                            else -> ((durationSec / 300L).toInt()).coerceIn(6, 24)
                        }
                        Text(
                            text = activeAudio.title,
                            color = colors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Duration: ${formatTime(activeAudio.durationMs)} • Dynamic Acoustic Cut (~$dynamicParts segments at exact silence & zero-crossing valleys)",
                            color = colors.muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "Select an audio file below to dynamically detect exact cut points",
                            color = colors.muted,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (isSplitting) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(progressText, color = colors.text, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                                Text("${(progressFraction * 100).toInt()}%", color = colors.accent, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            LinearProgressIndicator(
                                progress = { progressFraction.coerceIn(0f, 1f) },
                                color = colors.accent,
                                trackColor = colors.card2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(KCShapes.Pill)
                            )
                            OutlinedButton(
                                onClick = {
                                    splitJob?.cancel()
                                    isSplitting = false
                                },
                                shape = KCShapes.Pill,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Cancel", color = colors.iosRed, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    } else {
                        Button(
                            onClick = {
                                val target = selectedAudio
                                if (target == null) {
                                    Toast.makeText(context, "Select an audio file first", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                isSplitting = true
                                progressFraction = 0f
                                progressText = "Analyzing waveform & dynamic silence valleys..."
                                splitResults.clear()
                                splitJob = scope.launch {
                                    val res = MediaToolsEngine.splitAudioFile(
                                        context = context,
                                        audio = target,
                                        equalPartsCount = null,
                                        intervalSeconds = null,
                                        onProgress = { idx, total, frac ->
                                            progressText = "Splitting Dynamic Part $idx of $total"
                                            progressFraction = frac
                                        }
                                    )
                                    isSplitting = false
                                    res.onSuccess { parts ->
                                        splitResults.addAll(parts)
                                        viewModel.scanAllMedia()
                                        Toast.makeText(
                                            context,
                                            "Created ${parts.size} dynamic audio parts in Music/KC Player/Splits/",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }.onFailure { err ->
                                        Toast.makeText(context, err.message ?: "Audio split failed", Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                            enabled = selectedAudio != null,
                            shape = KCShapes.Pill,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("start_audio_split_button")
                        ) {
                            Icon(imageVector = AppIcons.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Split Audio Dynamically", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        }
                    }
                }
            }
        }

        if (splitResults.isNotEmpty()) {
            item(key = "split_results_header") {
                Text(
                    text = "Split Parts (${splitResults.size})",
                    color = colors.text,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            items(splitResults, key = { it.outputFile.absolutePath }) { part ->
                Surface(
                    shape = KCShapes.Card,
                    color = colors.card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Part ${part.partNumber}/${part.totalParts} • ${part.outputFile.name}",
                                color = colors.text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${formatTime(part.startMs)} – ${formatTime(part.endMs)}",
                                color = colors.muted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = {
                                viewModel.playLocalFileDirect(part.outputFile.absolutePath, part.outputFile.nameWithoutExtension, isAudio = true)
                            }
                        ) {
                            Icon(imageVector = AppIcons.PlayArrow, contentDescription = "Play Part", tint = colors.accent)
                        }
                        IconButton(
                            onClick = {
                                SystemPermissionHelper.shareMediaFile(
                                    context = context,
                                    rawUri = Uri.fromFile(part.outputFile).toString(),
                                    filePath = part.outputFile.absolutePath,
                                    title = part.outputFile.nameWithoutExtension,
                                    mimeType = "audio/*"
                                )
                            }
                        ) {
                            Icon(imageVector = AppIcons.Share, contentDescription = "Share Part", tint = colors.muted)
                        }
                    }
                }
            }
        }

        item(key = "audio_picker_header") {
            Text(
                text = "Pick Audio Track (${localAudios.size})",
                color = colors.text,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        if (localAudios.isEmpty()) {
            item(key = "no_local_audios") {
                Text("No local audio files found on device.", color = colors.muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            items(localAudios, key = { it.id }) { audio ->
                val picked = selectedAudio?.id == audio.id
                Surface(
                    shape = KCShapes.Card,
                    color = if (picked) colors.accent.copy(alpha = 0.12f) else colors.card,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KCShapes.Card)
                        .border(
                            width = if (picked) 1.5.dp else 0.dp,
                            color = if (picked) colors.accent else Color.Transparent,
                            shape = KCShapes.Card
                        )
                        .clickable(enabled = !isSplitting) { selectedAudio = audio }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (picked) AppIcons.CheckCircle else AppIcons.MusicNote,
                            contentDescription = null,
                            tint = if (picked) colors.accent else colors.muted,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = audio.title,
                                color = colors.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${audio.artist.ifBlank { "Unknown Artist" }} • ${formatTime(audio.durationMs)}",
                                color = colors.muted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// 3. SELF-DESTRUCT VIDEO SHARE (.kcsecure AES-256-GCM expiry & play-count burn)
// -----------------------------------------------------------------------------
@Composable
fun SelfDestructSharePage(
    viewModel: KCPlayerViewModel,
    allVideos: List<MediaItem>,
    allAudios: List<MediaItem>,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val localVideos = remember(allVideos) { allVideos.filter { !it.filePath.startsWith("cloud://") } }
    val localAudios = remember(allAudios) { allAudios.filter { !it.filePath.startsWith("cloud://") } }

    var pickAudioTab by remember { mutableStateOf(false) }
    var selectedMedia by remember(localVideos, localAudios, pickAudioTab) {
        mutableStateOf(if (pickAudioTab) localAudios.firstOrNull() else localVideos.firstOrNull())
    }
    var expiryDurationMs by remember { mutableLongStateOf(60L * 60L * 1000L) } // 1 hour default
    var maxPlays by remember { mutableIntStateOf(1) }
    var optionalPin by remember { mutableStateOf("") }
    var showOptionalPin by remember { mutableStateOf(false) }
    var isCreating by remember { mutableStateOf(false) }
    var packages by remember { mutableStateOf<List<SelfDestructPackage>>(emptyList()) }
    var pinPromptPackage by remember { mutableStateOf<SelfDestructPackage?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var showUnlockPin by remember { mutableStateOf(false) }
    var lockedVideoIds by remember { mutableStateOf(com.kclab.kcplayer.util.VideoLockManager.getLockedVideoIds(context)) }
    var lockedRules by remember { mutableStateOf(com.kclab.kcplayer.util.VideoLockManager.getLockRules(context)) }

    LaunchedEffect(Unit) {
        packages = MediaToolsEngine.loadSelfDestructPackages(context)
        lockedVideoIds = com.kclab.kcplayer.util.VideoLockManager.getLockedVideoIds(context)
        lockedRules = com.kclab.kcplayer.util.VideoLockManager.getLockRules(context)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = MediaToolsEngine.importSelfDestructPackage(context, uri)
                res.onSuccess { pkg ->
                    packages = MediaToolsEngine.loadSelfDestructPackages(context)
                    Toast.makeText(context, "Imported protected package '${pkg.title}'", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Import failed", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    SubPageTopBar(
        title = "Self-Destruct & Lock Sync",
        onBack = onBack,
        actions = {
            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("*/*")) },
                shape = KCShapes.Pill,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .height(34.dp)
                    .testTag("self_destruct_top_import_button")
            ) {
                Icon(
                    imageVector = AppIcons.FolderOpen,
                    contentDescription = "Import .kcsecure",
                    tint = colors.text,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text("Import", color = colors.text, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    )

    fun sharePackageFile(pkg: SelfDestructPackage) {
        val file = File(pkg.encryptedFilePath)
        if (!file.exists()) {
            Toast.makeText(context, "Package already burned or missing", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(android.content.Intent.EXTRA_STREAM, contentUri)
                putExtra(android.content.Intent.EXTRA_SUBJECT, "${pkg.title} (Self-Destruct Media)")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(android.content.Intent.createChooser(intent, "Share Protected .kcsecure Media"))
        }.onFailure {
            Toast.makeText(context, "Unable to share package file", Toast.LENGTH_SHORT).show()
        }
    }

    fun openAndPlayPackage(pkg: SelfDestructPackage, pin: String = "") {
        scope.launch {
            val res = MediaToolsEngine.unlockAndPreparePlayback(context, pkg, pin)
            res.onSuccess { (ephemeralFile, updatedPkg) ->
                packages = MediaToolsEngine.loadSelfDestructPackages(context)
                val isAudio = updatedPkg.mimeType.startsWith("audio/")
                viewModel.playLocalFileDirect(ephemeralFile.absolutePath, updatedPkg.title, isAudio)
                if (updatedPkg.isDestroyed) {
                    Toast.makeText(context, "Final play unlocked — encrypted package shredded", Toast.LENGTH_LONG).show()
                }
            }.onFailure { err ->
                packages = MediaToolsEngine.loadSelfDestructPackages(context)
                Toast.makeText(context, err.message ?: "Unable to unlock package", Toast.LENGTH_LONG).show()
            }
        }
    }

    val canvasBg = if (colors.isLight) Color.Transparent else colors.bg
    val syncedLockedVideos = remember(localVideos, lockedVideoIds) {
        localVideos.filter { it.id in lockedVideoIds }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .testTag("self_destruct_share_page"),
        contentPadding = PaddingValues(
            start = KCSpacing.ScreenHorizontal,
            end = KCSpacing.ScreenHorizontal,
            top = 10.dp,
            bottom = KCSpacing.BottomNavClearance
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Create Self-Destruct Package Card
        item(key = "create_sd_card") {
            Surface(
                shape = KCShapes.Card,
                color = colors.card,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Self-Destruct & In-Place Lock",
                            color = colors.text,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "AES-256 encrypted .kcsecure share or synced in-place video lock with expiry & play-count limits",
                            color = colors.muted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Expiry Timer Selector
                    Text("Expiry Timer", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            15L * 60_000L to "15 min",
                            60L * 60_000L to "1 hour",
                            6L * 3600_000L to "6 hours",
                            24L * 3600_000L to "24 hours",
                            7L * 24L * 3600_000L to "7 days",
                            0L to "No Timer"
                        ).forEach { (ms, label) ->
                            val picked = expiryDurationMs == ms
                            Surface(
                                shape = KCShapes.Pill,
                                color = if (picked) colors.accent else colors.card2,
                                modifier = Modifier
                                    .clip(KCShapes.Pill)
                                    .clickable { expiryDurationMs = ms }
                            ) {
                                Text(
                                    text = label,
                                    color = if (picked) Color.White else colors.text,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    // Play Count Limit Selector
                    Text("Play-Count Limit", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1 to "1 Play", 2 to "2 Plays", 3 to "3 Plays", 5 to "5 Plays", 0 to "Unlimited").forEach { (plays, label) ->
                            val picked = maxPlays == plays
                            Surface(
                                shape = KCShapes.Pill,
                                color = if (picked) colors.accent else colors.card2,
                                modifier = Modifier
                                    .clip(KCShapes.Pill)
                                    .clickable { maxPlays = plays }
                            ) {
                                Text(
                                    text = label,
                                    color = if (picked) Color.White else colors.text,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    // Optional PIN with Show/Hide toggle
                    OutlinedTextField(
                        value = optionalPin,
                        onValueChange = { if (it.length <= 16) optionalPin = it },
                        label = { Text("Optional Access PIN / Password", fontSize = 12.sp) },
                        singleLine = true,
                        visualTransformation = if (showOptionalPin) {
                            androidx.compose.ui.text.input.VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { showOptionalPin = !showOptionalPin }) {
                                Icon(
                                    imageVector = if (showOptionalPin) AppIcons.VisibilityOff else AppIcons.Visibility,
                                    contentDescription = if (showOptionalPin) "Hide Password" else "Show Password",
                                    tint = colors.muted
                                )
                            }
                        },
                        shape = KCShapes.TextField,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.text,
                            unfocusedTextColor = colors.text
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Source Media Selector Tabs
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(false to "Videos (${localVideos.size})", true to "Audio (${localAudios.size})").forEach { (isAudio, label) ->
                            val active = pickAudioTab == isAudio
                            Surface(
                                shape = KCShapes.Pill,
                                color = if (active) colors.accent else colors.card2,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(KCShapes.Pill)
                                    .clickable { pickAudioTab = isAudio }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(label, color = if (active) Color.White else colors.text, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }

                    val sourceList = if (pickAudioTab) localAudios else localVideos
                    if (sourceList.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 170.dp)
                                .clip(KCShapes.Card)
                                .background(colors.card2)
                                .padding(6.dp)
                        ) {
                            LazyColumn {
                                items(sourceList.take(30), key = { it.id }) { media ->
                                    val picked = selectedMedia?.id == media.id
                                    val isLockedNow = media.id in lockedVideoIds
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(KCShapes.Card)
                                            .background(if (picked) colors.accent.copy(alpha = 0.16f) else Color.Transparent)
                                            .clickable { selectedMedia = media }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (picked) AppIcons.CheckCircle else if (isLockedNow) AppIcons.Lock else if (pickAudioTab) AppIcons.MusicNote else AppIcons.VideoTab,
                                            contentDescription = null,
                                            tint = if (picked || isLockedNow) colors.accent else colors.muted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (isLockedNow) "${media.title} (Locked)" else media.title,
                                            color = if (picked) colors.accent else colors.text,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val target = selectedMedia ?: return@Button
                                if (expiryDurationMs == 0L && maxPlays == 0) {
                                    Toast.makeText(context, "Set either an expiry timer or a play-count limit", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                isCreating = true
                                scope.launch {
                                    if (optionalPin.isNotBlank() && !com.kclab.kcplayer.util.VideoLockManager.hasPasswordSet(context)) {
                                        com.kclab.kcplayer.util.VideoLockManager.setPassword(context, optionalPin)
                                    }
                                    val res = MediaToolsEngine.createSelfDestructPackage(
                                        context = context,
                                        media = target,
                                        expiryDurationMs = expiryDurationMs,
                                        maxPlays = maxPlays,
                                        optionalPin = optionalPin
                                    )
                                    isCreating = false
                                    res.onSuccess { pkg ->
                                        optionalPin = ""
                                        packages = MediaToolsEngine.loadSelfDestructPackages(context)
                                        Toast.makeText(context, "Protected package created! Ready to share.", Toast.LENGTH_SHORT).show()
                                        sharePackageFile(pkg)
                                    }.onFailure { err ->
                                        Toast.makeText(context, err.message ?: "Failed to create package", Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                            enabled = !isCreating && selectedMedia != null,
                            shape = KCShapes.Pill,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("create_self_destruct_button")
                        ) {
                            Icon(imageVector = AppIcons.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isCreating) "Encrypting..." else "Share (.kcsecure)",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.5.sp,
                                maxLines = 1
                            )
                        }

                        if (!pickAudioTab && selectedMedia != null) {
                            OutlinedButton(
                                onClick = {
                                    val target = selectedMedia ?: return@OutlinedButton
                                    if (optionalPin.isNotBlank()) {
                                        com.kclab.kcplayer.util.VideoLockManager.setPassword(context, optionalPin)
                                    }
                                    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                        com.kclab.kcplayer.util.VideoLockManager.lockVideo(
                                            context = context,
                                            video = target,
                                            expiryDurationMs = expiryDurationMs,
                                            maxPlays = maxPlays
                                        )
                                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                            lockedVideoIds = com.kclab.kcplayer.util.VideoLockManager.getLockedVideoIds(context)
                                            lockedRules = com.kclab.kcplayer.util.VideoLockManager.getLockRules(context)
                                            Toast.makeText(
                                                context,
                                                "Synced In-Place Lock & Self-Destruct rule applied to '${target.title}'",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                shape = KCShapes.Pill,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("sync_lock_video_button")
                            ) {
                                Icon(imageVector = AppIcons.Lock, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Lock In-Place",
                                    color = colors.text,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.5.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Synced In-Place Locked Videos Section
        if (syncedLockedVideos.isNotEmpty()) {
            item(key = "synced_locked_videos_header") {
                Text(
                    text = "Synced Locked Videos (${syncedLockedVideos.size})",
                    color = colors.text,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            items(syncedLockedVideos, key = { "locked_${it.id}" }) { vid ->
                val rule = lockedRules[vid.id]
                Surface(
                    shape = KCShapes.Card,
                    color = colors.card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = AppIcons.Lock,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = vid.title,
                                    color = colors.text,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val ruleDesc = buildList {
                                    add("AES-256 Locked")
                                    if (rule != null && rule.maxPlays > 0) add("${rule.remainingPlays}/${rule.maxPlays} plays left")
                                    if (rule != null && rule.expiresAtMs > 0L) add(formatRemainingExpiry(rule.expiresAtMs))
                                }.joinToString(" • ")
                                Text(
                                    text = ruleDesc,
                                    color = colors.muted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    com.kclab.kcplayer.util.SystemPermissionHelper.shareMediaFile(
                                        context = context,
                                        rawUri = vid.uri,
                                        filePath = vid.filePath,
                                        title = vid.title,
                                        mediaId = vid.id
                                    )
                                },
                                shape = KCShapes.Pill,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Share Enc", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            OutlinedButton(
                                onClick = { viewModel.requestVideoLockToggle(vid) },
                                shape = KCShapes.Pill,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Unlock", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }

        // Active & Burned Packages List
        item(key = "packages_header") {
            Text(
                text = "Protected Packages (${packages.size})",
                color = colors.text,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        if (packages.isEmpty()) {
            item(key = "no_packages") {
                Text(
                    text = "No self-destruct packages yet. Create one above or tap Import in the top bar to open a shared .kcsecure file.",
                    color = colors.muted,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            items(packages, key = { it.id }) { pkg ->
                val expired = pkg.isExpired()
                Surface(
                    shape = KCShapes.Card,
                    color = colors.card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (expired) AppIcons.VisibilityOff else if (pkg.hasPin) AppIcons.Lock else AppIcons.Timer,
                                contentDescription = null,
                                tint = if (expired) colors.iosRed else colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pkg.title,
                                    color = colors.text,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val meta = if (expired) {
                                    "Destroyed / Expired"
                                } else {
                                    buildList {
                                        if (pkg.maxPlays > 0) add("${pkg.remainingPlays}/${pkg.maxPlays} plays left")
                                        else add("Unlimited plays")
                                        if (pkg.expiresAtMs > 0L) add(formatRemainingExpiry(pkg.expiresAtMs))
                                        if (pkg.hasPin) add("PIN locked")
                                    }.joinToString(" • ")
                                }
                                Text(
                                    text = meta,
                                    color = if (expired) colors.iosRed else colors.muted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!expired) {
                                OutlinedButton(
                                    onClick = {
                                        if (pkg.hasPin) {
                                            pinInput = ""
                                            pinPromptPackage = pkg
                                        } else {
                                            openAndPlayPackage(pkg)
                                        }
                                    },
                                    shape = KCShapes.Pill,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Play", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                OutlinedButton(
                                    onClick = { sharePackageFile(pkg) },
                                    shape = KCShapes.Pill,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Share", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        packages = MediaToolsEngine.burnPackageNow(context, pkg.id)
                                        Toast.makeText(context, "Package shredded", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = KCShapes.Pill,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Burn", color = colors.iosRed, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        packages = MediaToolsEngine.removeDestroyedPackageEntry(context, pkg.id)
                                    },
                                    shape = KCShapes.Pill,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Remove Record", color = colors.muted, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // PIN Unlock Sheet with Show/Hide toggle
    pinPromptPackage?.let { pkg ->
        IosAlertSheet(
            onDismissRequest = { pinPromptPackage = null },
            icon = {
                Icon(
                    imageVector = AppIcons.Lock,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = "Enter Access PIN",
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = colors.text
                )
            },
            text = {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 16) pinInput = it },
                    label = { Text("PIN / Password") },
                    singleLine = true,
                    shape = KCShapes.TextField,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.border,
                        focusedLabelColor = colors.accent,
                        unfocusedLabelColor = colors.muted,
                        focusedTextColor = colors.text,
                        unfocusedTextColor = colors.text,
                        cursorColor = colors.accent
                    ),
                    visualTransformation = if (showUnlockPin) {
                        androidx.compose.ui.text.input.VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showUnlockPin = !showUnlockPin }) {
                            Icon(
                                imageVector = if (showUnlockPin) AppIcons.VisibilityOff else AppIcons.Visibility,
                                contentDescription = if (showUnlockPin) "Hide PIN" else "Show PIN",
                                tint = colors.muted
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val entered = pinInput
                        pinPromptPackage = null
                        openAndPlayPackage(pkg, entered)
                    },
                    modifier = Modifier.testTag("unlock_pin_confirm_button")
                ) {
                    Text("Unlock & Play", color = colors.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pinPromptPackage = null },
                    modifier = Modifier.testTag("unlock_pin_cancel_button")
                ) {
                    Text("Cancel", color = colors.muted)
                }
            }
        )
    }
}

private fun formatMb(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

private fun formatRemainingExpiry(expiresAtMs: Long): String {
    val diff = (expiresAtMs - System.currentTimeMillis()).coerceAtLeast(0L)
    val mins = diff / 60_000L
    val hours = mins / 60L
    val days = hours / 24L
    return when {
        days > 0 -> "Expires in ${days}d ${hours % 24}h"
        hours > 0 -> "Expires in ${hours}h ${mins % 60}m"
        else -> "Expires in ${mins.coerceAtLeast(1)}m"
    }
}
