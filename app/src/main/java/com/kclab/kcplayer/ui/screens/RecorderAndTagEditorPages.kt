package com.kclab.kcplayer.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.ui.components.formatTime
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCTheme

// -------------------------------------------------------------
// 10. RECORD VIDEO WITH FILTERS TOOL PAGE
// -------------------------------------------------------------
@Composable
fun VideoRecorderFiltersPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    allVideos: List<MediaItem>,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val themeColors = KCTheme.colors
    val context = LocalContext.current

    val filterPresets = listOf(
        "Standard" to themeColors.accent,
        "Cinema Warm" to Color(0xFFF59E0B),
        "Vivid HDR+" to Color(0xFF10B981),
        "Night Dim" to Color(0xFF6366F1),
        "Crisp Cool" to Color(0xFF06B6D4)
    )
    var selectedFilterIndex by remember { mutableIntStateOf(0) }
    var useHighCaptureQuality by remember { mutableStateOf(true) }

    val cameraLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.scanAllMedia()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (themeColors.isLight) Color.Transparent else themeColors.bg)
    ) {
        SubPageTopBar(title = "Camera Recorder & Filters", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                val activeFilter = filterPresets[selectedFilterIndex]
                Card(
                    shape = KCShapes.Card,
                    colors = CardDefaults.cardColors(containerColor = Color.Black),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(224.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        activeFilter.second.copy(alpha = 0.42f),
                                        Color(0xFF0F172A),
                                        activeFilter.second.copy(alpha = 0.24f)
                                    )
                                )
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                                .align(Alignment.TopCenter),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = KCShapes.Pill,
                                color = Color.Black.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = if (useHighCaptureQuality) "HIGH QUALITY CAPTURE" else "COMPACT CAPTURE",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }

                            Surface(
                                shape = KCShapes.Pill,
                                color = activeFilter.second.copy(alpha = 0.85f)
                            ) {
                                Text(
                                    text = "Preset: ${activeFilter.first}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = AppIcons.Videocam,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "System Camera + KC Color Enhancer",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Record with your camera, then play with live playback presets",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 11.sp
                            )
                        }

                        Button(
                            onClick = {
                                try {
                                    val intent = android.content.Intent(android.provider.MediaStore.ACTION_VIDEO_CAPTURE).apply {
                                        putExtra(
                                            android.provider.MediaStore.EXTRA_VIDEO_QUALITY,
                                            if (useHighCaptureQuality) 1 else 0
                                        )
                                    }
                                    cameraLauncher.launch(intent)
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Camera recorder is not available on this device", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = themeColors.accent),
                            shape = KCShapes.Pill,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 14.dp)
                                .testTag("open_camera_recorder_button")
                        ) {
                            Icon(AppIcons.Videocam, contentDescription = null, tint = themeColors.onAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Camera Recorder", color = themeColors.onAccent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = themeColors.card),
                    shape = KCShapes.Card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Camera Capture Quality", color = themeColors.text, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(true to "High Quality", false to "Compact Size").forEach { (isHigh, label) ->
                                val active = useHighCaptureQuality == isHigh
                                Surface(
                                    shape = KCShapes.Pill,
                                    color = if (active) themeColors.accent else themeColors.card2,
                                    modifier = Modifier
                                        .clip(KCShapes.Pill)
                                        .clickable { useHighCaptureQuality = isHigh }
                                ) {
                                    Text(
                                        text = label,
                                        color = if (active) themeColors.onAccent else themeColors.text,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Playback Color Enhancer Preset",
                    color = themeColors.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    filterPresets.forEachIndexed { idx, (name, color) ->
                        val isSelected = idx == selectedFilterIndex
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) color.copy(alpha = 0.22f) else themeColors.card
                            ),
                            border = if (isSelected) BorderStroke(1.5.dp, color) else null,
                            shape = KCShapes.Card,
                            modifier = Modifier
                                .width(115.dp)
                                .clip(KCShapes.Card)
                                .clickable { selectedFilterIndex = idx }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = name,
                                    color = themeColors.text,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (allVideos.isNotEmpty()) {
                item {
                    Text(
                        text = "Play Local Videos with Selected Preset",
                        color = themeColors.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(allVideos.take(6), key = { it.id }) { video ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = themeColors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .clickable {
                                val preset = when (selectedFilterIndex) {
                                    1 -> com.kclab.kcplayer.data.model.VideoEnhancerPreset.CINEMA
                                    2 -> com.kclab.kcplayer.data.model.VideoEnhancerPreset.VIVID
                                    3 -> com.kclab.kcplayer.data.model.VideoEnhancerPreset.NIGHT
                                    4 -> com.kclab.kcplayer.data.model.VideoEnhancerPreset.CRISP
                                    else -> com.kclab.kcplayer.data.model.VideoEnhancerPreset.STANDARD
                                }
                                viewModel.applyVideoEnhancerPreset(preset)
                                viewModel.playVideoInList(video, allVideos)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(video.title, color = themeColors.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Play with ${filterPresets[selectedFilterIndex].first} preset", color = themeColors.accent, fontSize = 11.5.sp)
                            }
                            Icon(AppIcons.PlayArrow, contentDescription = "Play with Preset", tint = themeColors.text)
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// 11. AUDIO TAG EDITOR TOOL PAGE
// -------------------------------------------------------------
@Composable
fun AudioTagEditorPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    allAudios: List<MediaItem>,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val themeColors = KCTheme.colors

    val targetAudio = remember(uiState.tagEditorTargetAudio, allAudios) {
        uiState.tagEditorTargetAudio?.let { target ->
            allAudios.firstOrNull { it.id == target.id } ?: target
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var editingSong by remember { mutableStateOf<MediaItem?>(null) }
    var editTitle by remember(targetAudio?.id) { mutableStateOf(targetAudio?.title ?: "") }
    var editArtist by remember(targetAudio?.id) { mutableStateOf(targetAudio?.artist ?: "") }
    var editAlbum by remember(targetAudio?.id) { mutableStateOf(targetAudio?.album ?: "") }
    var editGenre by remember(targetAudio?.id) {
        mutableStateOf(targetAudio?.let { uiState.customAudioGenres[it.id] ?: "Studio / Pop" } ?: "")
    }

    val filteredAudios = remember(allAudios, searchQuery) {
        if (searchQuery.isBlank()) allAudios
        else allAudios.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.artist.contains(searchQuery, ignoreCase = true) ||
                it.album.contains(searchQuery, ignoreCase = true)
        }
    }

    val coverPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val song = editingSong ?: targetAudio
        if (uri != null && song != null) {
            viewModel.setCustomArtwork(song, uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (themeColors.isLight) Color.Transparent else themeColors.bg)
    ) {
        SubPageTopBar(title = "Audio Tag Editor", onBack = onBack)

        if (targetAudio != null) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = themeColors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(KCShapes.Thumbnail)
                                        .background(themeColors.card2)
                                        .clickable { coverPickerLauncher.launch("image/*") },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (targetAudio.artworkUri.isNotBlank()) {
                                        SubcomposeAsyncImage(
                                            model = targetAudio.artworkUri,
                                            contentDescription = targetAudio.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                            error = {
                                                Icon(
                                                    AppIcons.MusicNote,
                                                    contentDescription = null,
                                                    tint = themeColors.text.copy(alpha = 0.85f),
                                                    modifier = Modifier.size(32.dp)
                                                )
                                            }
                                        )
                                    } else {
                                        Icon(
                                            AppIcons.MusicNote,
                                            contentDescription = null,
                                            tint = themeColors.text.copy(alpha = 0.85f),
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = targetAudio.title,
                                        color = themeColors.text,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${targetAudio.format} • ${formatTime(targetAudio.durationMs)}",
                                        color = themeColors.muted,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    OutlinedButton(
                                        onClick = { coverPickerLauncher.launch("image/*") },
                                        shape = KCShapes.Pill,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = if (targetAudio.artworkUri.isNotBlank()) "Change Cover Image" else "Pick Cover Image",
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = editTitle,
                                onValueChange = { editTitle = it },
                                label = { Text("Track Title") },
                                singleLine = true,
                                shape = KCShapes.TextField,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = editArtist,
                                onValueChange = { editArtist = it },
                                label = { Text("Artist") },
                                singleLine = true,
                                shape = KCShapes.TextField,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = editAlbum,
                                onValueChange = { editAlbum = it },
                                label = { Text("Album") },
                                singleLine = true,
                                shape = KCShapes.TextField,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = editGenre,
                                onValueChange = { editGenre = it },
                                label = { Text("Genre") },
                                singleLine = true,
                                shape = KCShapes.TextField,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("Pop", "Hip-Hop", "Rock", "Lo-Fi", "Electronic", "Bollywood", "Classical").forEach { g ->
                                    val selectedG = editGenre.equals(g, true)
                                    Surface(
                                        shape = KCShapes.Pill,
                                        color = if (selectedG) themeColors.accent else themeColors.card2,
                                        modifier = Modifier
                                            .clip(KCShapes.Pill)
                                            .clickable { editGenre = g }
                                    ) {
                                        Text(
                                            text = g,
                                            color = if (selectedG) themeColors.onAccent else themeColors.text,
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onBack,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = themeColors.card2,
                                        contentColor = themeColors.text
                                    ),
                                    shape = KCShapes.Pill,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("Cancel", color = themeColors.text)
                                }
                                Button(
                                    onClick = {
                                        viewModel.updateAudioMetadataTags(
                                            mediaId = targetAudio.id,
                                            title = editTitle,
                                            artist = editArtist,
                                            album = editAlbum,
                                            genre = editGenre
                                        )
                                        onBack()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = themeColors.accent,
                                        contentColor = themeColors.onAccent
                                    ),
                                    shape = KCShapes.Pill,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("save_single_audio_tags_button")
                                ) {
                                    Text("Save Tags", color = themeColors.onAccent, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search songs to edit tags...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = KCShapes.TextField
                )
            }

            if (filteredAudios.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = themeColors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No audio tracks found. Scan your device media to edit song titles, artists, albums, genres, and cover art.",
                            color = themeColors.muted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(filteredAudios, key = { it.id }, contentType = { "tag_editor_song_card" }) { song ->
                    val genre = uiState.customAudioGenres[song.id] ?: "Studio / Pop"
                    Card(
                        colors = CardDefaults.cardColors(containerColor = themeColors.card),
                        shape = KCShapes.Card,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .clickable {
                                editingSong = song
                                editTitle = song.title
                                editArtist = song.artist
                                editAlbum = song.album
                                editGenre = genre
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(KCShapes.Thumbnail)
                                        .background(themeColors.card2),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (song.artworkUri.isNotBlank()) {
                                        SubcomposeAsyncImage(
                                            model = song.artworkUri,
                                            contentDescription = song.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                            error = {
                                                Icon(AppIcons.MusicNote, contentDescription = null, tint = themeColors.text.copy(alpha = 0.85f))
                                            }
                                        )
                                    } else {
                                        Icon(AppIcons.MusicNote, contentDescription = null, tint = themeColors.text.copy(alpha = 0.85f))
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        color = themeColors.text,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${song.artist.ifBlank { "Unknown Artist" }} • ${song.album.ifBlank { "Unknown Album" }}",
                                        color = themeColors.muted,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Genre: $genre • ${song.format}",
                                        color = themeColors.accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    editingSong = song
                                    editTitle = song.title
                                    editArtist = song.artist
                                    editAlbum = song.album
                                    editGenre = genre
                                },
                                shape = KCShapes.Pill,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Edit Tags", fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    editingSong?.let { song ->
        val latestSong = allAudios.firstOrNull { it.id == song.id } ?: song
        com.kclab.kcplayer.ui.components.IosAlertSheet(
            onDismissRequest = { editingSong = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Edit Library Track Metadata", color = themeColors.text, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    Text("Saved inside KC Player's local library without modifying the source file.", color = themeColors.muted, fontSize = 11.5.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(KCShapes.Thumbnail)
                                .background(themeColors.card2)
                                .clickable { coverPickerLauncher.launch("image/*") },
                            contentAlignment = Alignment.Center
                        ) {
                            if (latestSong.artworkUri.isNotBlank()) {
                                SubcomposeAsyncImage(
                                    model = latestSong.artworkUri,
                                    contentDescription = latestSong.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                    error = {
                                        Icon(AppIcons.MusicNote, contentDescription = null, tint = themeColors.text.copy(alpha = 0.85f), modifier = Modifier.size(28.dp))
                                    }
                                )
                            } else {
                                Icon(AppIcons.MusicNote, contentDescription = null, tint = themeColors.text.copy(alpha = 0.85f), modifier = Modifier.size(28.dp))
                            }
                        }
                        OutlinedButton(
                            onClick = { coverPickerLauncher.launch("image/*") },
                            modifier = Modifier.weight(1f),
                            shape = KCShapes.Pill
                        ) {
                            Text(
                                text = if (latestSong.artworkUri.isNotBlank()) "Change Cover Image" else "Pick Cover Image",
                                fontSize = 12.sp
                            )
                        }
                    }
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text("Track Title") },
                        singleLine = true,
                        shape = KCShapes.TextField,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editArtist,
                        onValueChange = { editArtist = it },
                        label = { Text("Artist") },
                        singleLine = true,
                        shape = KCShapes.TextField,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editAlbum,
                        onValueChange = { editAlbum = it },
                        label = { Text("Album") },
                        singleLine = true,
                        shape = KCShapes.TextField,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editGenre,
                        onValueChange = { editGenre = it },
                        label = { Text("Genre") },
                        singleLine = true,
                        shape = KCShapes.TextField,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Pop", "Hip-Hop", "Rock", "Lo-Fi", "Electronic", "Bollywood", "Classical").forEach { g ->
                            val selectedG = editGenre.equals(g, true)
                            Surface(
                                shape = KCShapes.Pill,
                                color = if (selectedG) themeColors.accent else themeColors.card2,
                                modifier = Modifier
                                    .clip(KCShapes.Pill)
                                    .clickable { editGenre = g }
                            ) {
                                Text(
                                    text = g,
                                    color = if (selectedG) themeColors.onAccent else themeColors.text,
                                    fontSize = 11.5.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateAudioMetadataTags(
                            mediaId = song.id,
                            title = editTitle,
                            artist = editArtist,
                            album = editAlbum,
                            genre = editGenre
                        )
                        editingSong = null
                    },
                    shape = KCShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = themeColors.accent,
                        contentColor = themeColors.onAccent
                    )
                ) {
                    Text("Save Tags", color = themeColors.onAccent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingSong = null }) {
                    Text("Cancel", color = themeColors.muted)
                }
            }
        )
    }
}
