package com.kclab.kcplayer.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.UserPlaylist
import com.kclab.kcplayer.VideoSortOption
import com.kclab.kcplayer.VideoViewMode
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.ui.components.formatTime
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.util.SystemPermissionHelper

@Composable
fun PlaylistsPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    allVideos: List<MediaItem>,
    allAudios: List<MediaItem>,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val themeColors = KCTheme.colors
    var viewMode by remember { mutableStateOf(uiState.videoViewMode) }
    var gridColumns by remember { mutableIntStateOf(uiState.videoGridColumns) }
    var sortOption by remember { mutableStateOf(uiState.videoSortOption) }

    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showAddMediaDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var playlistToExport by remember { mutableStateOf<UserPlaylist?>(null) }
    var exportFormat by remember { mutableStateOf("M3U") }

    val importPlaylistLauncher = rememberLauncherForActivityResult(
        contract = SystemPermissionHelper.OpenDocumentFromGeneralStorage()
    ) { uri ->
        if (uri != null) {
            viewModel.importPlaylistFromUri(context, uri)
        }
    }

    val exportPlaylistLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri ->
        val pl = playlistToExport
        if (uri != null && pl != null) {
            viewModel.exportPlaylistToUri(context, uri, pl, exportFormat)
        }
        playlistToExport = null
    }

    val selectedPlaylist = uiState.userPlaylists.find { it.id == selectedPlaylistId }
    val allMediaMap = remember(allVideos, allAudios) {
        (allVideos + allAudios).associateBy { it.id }
    }

    var activePlaylistMenuId by remember { mutableStateOf<String?>(null) }
    var activeMediaMenuId by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (themeColors.isLight) Color.Transparent else themeColors.bg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(if (themeColors.isLight) Color.Transparent else themeColors.bg)
        ) {
            SubPageTopBar(
                title = selectedPlaylist?.name ?: "Playlists",
                onBack = {
                    if (selectedPlaylist != null) {
                        selectedPlaylistId = null
                    } else {
                        onBack()
                    }
                },
                actions = {
                    if (selectedPlaylist == null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(end = 6.dp, bottom = 4.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    importPlaylistLauncher.launch(
                                        arrayOf("audio/x-mpegurl", "application/vnd.apple.mpegurl", "audio/x-scpls", "*/*")
                                    )
                                },
                                border = androidx.compose.foundation.BorderStroke(1.dp, themeColors.border),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = themeColors.card2,
                                    contentColor = themeColors.text
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                shape = KCShapes.Pill,
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("import_playlist_button")
                            ) {
                                Text("Import", color = themeColors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            )

            MediaGridSortToolbar(
                title = if (selectedPlaylist != null) {
                    "${selectedPlaylist.mediaIds.size} Items in ${selectedPlaylist.name}"
                } else {
                    "Your Playlists (${uiState.userPlaylists.size})"
                },
                viewMode = viewMode,
                gridColumns = gridColumns,
                sortOption = sortOption,
                onToggleViewMode = {
                    viewMode = if (viewMode == VideoViewMode.GRID) VideoViewMode.LIST else VideoViewMode.GRID
                },
                onCycleGridColumns = {
                    gridColumns = when (gridColumns) {
                        1 -> 2
                        2 -> 3
                        3 -> 4
                        else -> 1
                    }
                },
                onSelectSortOption = { sortOption = it }
            )

            if (selectedPlaylist == null) {
                val sortedPlaylists = remember(uiState.userPlaylists, sortOption) {
                    when (sortOption) {
                        VideoSortOption.NAME_ASC -> uiState.userPlaylists.sortedBy { it.name.lowercase() }
                        VideoSortOption.NAME_DESC -> uiState.userPlaylists.sortedByDescending { it.name.lowercase() }
                        VideoSortOption.DATE_ASC -> uiState.userPlaylists.sortedBy { it.createdAt }
                        else -> uiState.userPlaylists.sortedByDescending { it.createdAt }
                    }
                }

                if (sortedPlaylists.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("No playlists created yet", color = themeColors.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Tap the '+' button at the bottom right to create a playlist", color = themeColors.muted, fontSize = 13.sp)
                        }
                    }
                } else if (viewMode == VideoViewMode.GRID) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(gridColumns.coerceIn(1, 4)),
                        state = rememberLazyGridState(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(sortedPlaylists, key = { it.id }, contentType = { "playlist_grid_card" }) { pl ->
                            val isMenuOpen = activePlaylistMenuId == pl.id
                            val plMediaItems = remember(pl.mediaIds, allMediaMap) {
                                pl.mediaIds.mapNotNull { allMediaMap[it] }
                            }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = themeColors.card),
                                shape = KCShapes.Card,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KCShapes.Card)
                                    .clickable { selectedPlaylistId = pl.id }
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Videocam,
                                            contentDescription = null,
                                            tint = themeColors.text,
                                            modifier = Modifier.size(26.dp)
                                        )
                                        Box {
                                            IconButton(
                                                onClick = { activePlaylistMenuId = pl.id },
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .testTag("playlist_more_options_${pl.id}")
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.MoreVert,
                                                    contentDescription = "More Options",
                                                    tint = themeColors.muted,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = isMenuOpen,
                                                onDismissRequest = { activePlaylistMenuId = null },
                                                shape = KCShapes.Dropdown,
                                                modifier = Modifier.background(themeColors.card2)
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("Open Playlist", color = themeColors.text) },
                                                    onClick = {
                                                        activePlaylistMenuId = null
                                                        selectedPlaylistId = pl.id
                                                    }
                                                )
                                                if (plMediaItems.isNotEmpty()) {
                                                    DropdownMenuItem(
                                                        text = { Text("Play All", color = themeColors.text) },
                                                        onClick = {
                                                            activePlaylistMenuId = null
                                                            viewModel.playFromPlaylist(plMediaItems.first(), plMediaItems, shuffle = false)
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Shuffle Play", color = themeColors.text) },
                                                        onClick = {
                                                            activePlaylistMenuId = null
                                                            viewModel.playFromPlaylist(plMediaItems.first(), plMediaItems, shuffle = true)
                                                        }
                                                    )
                                                }
                                                DropdownMenuItem(
                                                    text = { Text("Add Media", color = themeColors.text) },
                                                    onClick = {
                                                        activePlaylistMenuId = null
                                                        selectedPlaylistId = pl.id
                                                        showAddMediaDialog = true
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Export .M3U", color = themeColors.text) },
                                                    onClick = {
                                                        activePlaylistMenuId = null
                                                        playlistToExport = pl
                                                        exportFormat = "M3U"
                                                        exportPlaylistLauncher.launch("${pl.name.ifBlank { "playlist" }}.m3u")
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Delete Playlist", color = Color(0xFFEF4444)) },
                                                    onClick = {
                                                        activePlaylistMenuId = null
                                                        viewModel.deletePlaylist(pl.id)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = pl.name,
                                        color = themeColors.text,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${pl.mediaIds.size} tracks",
                                        color = themeColors.muted,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = rememberLazyListState(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(sortedPlaylists, key = { it.id }, contentType = { "playlist_list_card" }) { pl ->
                            val isMenuOpen = activePlaylistMenuId == pl.id
                            val plMediaItems = remember(pl.mediaIds, allMediaMap) {
                                pl.mediaIds.mapNotNull { allMediaMap[it] }
                            }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = themeColors.card),
                                shape = KCShapes.Card,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KCShapes.Card)
                                    .clickable { selectedPlaylistId = pl.id }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(AppIcons.Videocam, contentDescription = null, tint = themeColors.text, modifier = Modifier.size(24.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(pl.name, color = themeColors.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                            Text("${pl.mediaIds.size} items", color = themeColors.muted, fontSize = 12.sp)
                                        }
                                    }
                                    Box {
                                        IconButton(
                                            onClick = { activePlaylistMenuId = pl.id },
                                            modifier = Modifier.testTag("playlist_more_options_${pl.id}")
                                        ) {
                                            Icon(AppIcons.MoreVert, contentDescription = "More Options", tint = themeColors.muted)
                                        }
                                        DropdownMenu(
                                            expanded = isMenuOpen,
                                            onDismissRequest = { activePlaylistMenuId = null },
                                            shape = KCShapes.Dropdown,
                                            modifier = Modifier.background(themeColors.card2)
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Open Playlist", color = themeColors.text) },
                                                onClick = {
                                                    activePlaylistMenuId = null
                                                    selectedPlaylistId = pl.id
                                                }
                                            )
                                            if (plMediaItems.isNotEmpty()) {
                                                DropdownMenuItem(
                                                    text = { Text("Play All", color = themeColors.text) },
                                                    onClick = {
                                                        activePlaylistMenuId = null
                                                        viewModel.playFromPlaylist(plMediaItems.first(), plMediaItems, shuffle = false)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Shuffle Play", color = themeColors.text) },
                                                    onClick = {
                                                        activePlaylistMenuId = null
                                                        viewModel.playFromPlaylist(plMediaItems.first(), plMediaItems, shuffle = true)
                                                    }
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text("Add Media", color = themeColors.text) },
                                                onClick = {
                                                    activePlaylistMenuId = null
                                                    selectedPlaylistId = pl.id
                                                    showAddMediaDialog = true
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Export .M3U", color = themeColors.text) },
                                                onClick = {
                                                    activePlaylistMenuId = null
                                                    playlistToExport = pl
                                                    exportFormat = "M3U"
                                                    exportPlaylistLauncher.launch("${pl.name.ifBlank { "playlist" }}.m3u")
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Delete Playlist", color = Color(0xFFEF4444)) },
                                                onClick = {
                                                    activePlaylistMenuId = null
                                                    viewModel.deletePlaylist(pl.id)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val playlistItems = remember(selectedPlaylist.mediaIds, allMediaMap, sortOption) {
                    val raw = selectedPlaylist.mediaIds.mapNotNull { allMediaMap[it] }
                    sortMediaItemsList(raw, sortOption)
                }

                if (playlistItems.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Playlist is empty. Tap the '+' button at the bottom right to add media.", color = themeColors.muted, fontSize = 14.sp)
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { viewModel.playFromPlaylist(playlistItems.first(), playlistItems, shuffle = false) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = themeColors.accent,
                                contentColor = themeColors.onAccent
                            ),
                            shape = KCShapes.Pill,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .testTag("playlist_play_all_button")
                        ) {
                            Icon(AppIcons.PlayArrow, contentDescription = null, tint = themeColors.onAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play All", color = themeColors.onAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { viewModel.playFromPlaylist(playlistItems.first(), playlistItems, shuffle = true) },
                            shape = KCShapes.Pill,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .testTag("playlist_shuffle_button")
                        ) {
                            Icon(AppIcons.Shuffle, contentDescription = null, tint = themeColors.text, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Shuffle", color = themeColors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                playlistToExport = selectedPlaylist
                                exportFormat = "M3U"
                                exportPlaylistLauncher.launch("${selectedPlaylist.name.ifBlank { "playlist" }}.m3u")
                            },
                            shape = KCShapes.Pill,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .testTag("playlist_export_m3u_button")
                        ) {
                            Text("Export .M3U", color = themeColors.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = {
                                playlistToExport = selectedPlaylist
                                exportFormat = "PLS"
                                exportPlaylistLauncher.launch("${selectedPlaylist.name.ifBlank { "playlist" }}.pls")
                            },
                            shape = KCShapes.Pill,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .testTag("playlist_export_pls_button")
                        ) {
                            Text("Export .PLS", color = themeColors.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (viewMode == VideoViewMode.GRID) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(gridColumns.coerceIn(1, 4)),
                            state = rememberLazyGridState(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = playlistItems.withIndex().toList(),
                                key = { "${it.value.id}_${it.value.uri}_${it.index}" },
                                contentType = { "playlist_media_grid_card" }
                            ) { (_, item) ->
                                val isItemMenuOpen = activeMediaMenuId == item.id
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = themeColors.card),
                                    shape = KCShapes.Card,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(KCShapes.Card)
                                        .clickable { viewModel.playFromPlaylist(item, playlistItems) }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(16f / 9f)
                                                .clip(KCShapes.Thumbnail)
                                                .background(themeColors.card2)
                                        ) {
                                            val parsedUri = remember(item.uri) { Uri.parse(item.uri) }
                                            val parsedMediaId = remember(item.id) { item.id.substringAfterLast("_").toLongOrNull() ?: 0L }
                                            com.kclab.kcplayer.ui.components.VideoThumbnail(
                                                uri = parsedUri,
                                                mediaId = parsedMediaId,
                                                filePath = item.filePath,
                                                customThumbnailUri = item.artworkUri,
                                                lastModified = item.dateModified,
                                                fileSize = item.sizeBytes,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(item.title, color = themeColors.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(formatTime(item.durationMs), color = themeColors.muted, fontSize = 11.sp)
                                            Box {
                                                IconButton(
                                                    onClick = { activeMediaMenuId = item.id },
                                                    modifier = Modifier
                                                        .size(24.dp)
                                                        .testTag("playlist_item_more_${item.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = AppIcons.MoreVert,
                                                        contentDescription = "More Options",
                                                        tint = themeColors.muted,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = isItemMenuOpen,
                                                    onDismissRequest = { activeMediaMenuId = null },
                                                    shape = KCShapes.Dropdown,
                                                    modifier = Modifier.background(themeColors.card2)
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text("Play Now", color = themeColors.text) },
                                                        onClick = {
                                                            activeMediaMenuId = null
                                                            viewModel.playFromPlaylist(item, playlistItems)
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Share", color = themeColors.text) },
                                                        onClick = {
                                                            activeMediaMenuId = null
                                                            SystemPermissionHelper.shareMediaFile(
                                                                context = context,
                                                                rawUri = item.uri,
                                                                filePath = item.filePath,
                                                                title = item.title,
                                                                mimeType = item.mimeType
                                                            )
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Remove from Playlist", color = Color(0xFFEF4444)) },
                                                        onClick = {
                                                            activeMediaMenuId = null
                                                            viewModel.removeMediaFromPlaylist(selectedPlaylist.id, item.id)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = rememberLazyListState(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = playlistItems.withIndex().toList(),
                                key = { "${it.value.id}_${it.value.uri}_${it.index}" },
                                contentType = { "playlist_media_list_card" }
                            ) { (_, item) ->
                                val isItemMenuOpen = activeMediaMenuId == item.id
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = themeColors.card),
                                    shape = KCShapes.Card,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(KCShapes.Card)
                                        .clickable { viewModel.playFromPlaylist(item, playlistItems) }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.title, color = themeColors.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${formatTime(item.durationMs)} • ${item.format}", color = themeColors.muted, fontSize = 12.sp)
                                        }
                                        Box {
                                            IconButton(
                                                onClick = { activeMediaMenuId = item.id },
                                                modifier = Modifier.testTag("playlist_item_more_${item.id}")
                                            ) {
                                                Icon(AppIcons.MoreVert, contentDescription = "More Options", tint = themeColors.muted)
                                            }
                                            DropdownMenu(
                                                expanded = isItemMenuOpen,
                                                onDismissRequest = { activeMediaMenuId = null },
                                                shape = KCShapes.Dropdown,
                                                modifier = Modifier.background(themeColors.card2)
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("Play Now", color = themeColors.text) },
                                                    onClick = {
                                                        activeMediaMenuId = null
                                                        viewModel.playFromPlaylist(item, playlistItems)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Share", color = themeColors.text) },
                                                    onClick = {
                                                        activeMediaMenuId = null
                                                        SystemPermissionHelper.shareMediaFile(
                                                            context = context,
                                                            rawUri = item.uri,
                                                            filePath = item.filePath,
                                                            title = item.title,
                                                            mimeType = item.mimeType
                                                        )
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Remove from Playlist", color = Color(0xFFEF4444)) },
                                                    onClick = {
                                                        activeMediaMenuId = null
                                                        viewModel.removeMediaFromPlaylist(selectedPlaylist.id, item.id)
                                                    }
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

        // Bottom-Right Corner Icon Button for Creating New Playlist / Adding Media to Playlist
        Surface(
            shape = CircleShape,
            color = themeColors.accent,
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 20.dp, bottom = 24.dp)
                .size(56.dp)
                .clip(CircleShape)
                .clickable {
                    if (selectedPlaylist != null) {
                        showAddMediaDialog = true
                    } else {
                        newPlaylistName = ""
                        showCreatePlaylistDialog = true
                    }
                }
                .testTag("playlist_new_bottom_right_fab")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = AppIcons.Add,
                    contentDescription = if (selectedPlaylist != null) "Add Media" else "New Playlist",
                    tint = themeColors.onAccent,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }

    if (showCreatePlaylistDialog) {
        com.kclab.kcplayer.ui.components.IosAlertSheet(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("Create Playlist", color = themeColors.text, fontWeight = FontWeight.Bold, fontSize = 18.sp) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    placeholder = { Text("Playlist Name") },
                    singleLine = true,
                    shape = KCShapes.TextField,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createPlaylist(newPlaylistName, emptyList())
                        showCreatePlaylistDialog = false
                    },
                    shape = KCShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = themeColors.accent,
                        contentColor = themeColors.onAccent
                    )
                ) {
                    Text("Create", color = themeColors.onAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Cancel", color = themeColors.muted)
                }
            }
        )
    }

    if (showAddMediaDialog && selectedPlaylist != null) {
        var selectedTab by remember { mutableIntStateOf(0) } // 0 = Videos, 1 = Music
        val activeList = if (selectedTab == 0) allVideos else allAudios
        com.kclab.kcplayer.ui.components.IosAlertSheet(
            onDismissRequest = { showAddMediaDialog = false },
            scrollable = false,
            title = {
                Text(
                    "Select Items for ${selectedPlaylist.name}",
                    color = themeColors.text,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Videos (${allVideos.size})" to 0, "Music (${allAudios.size})" to 1).forEach { (label, idx) ->
                            val isSelectedTab = selectedTab == idx
                            Surface(
                                shape = KCShapes.Pill,
                                color = if (isSelectedTab) themeColors.accent else themeColors.card2,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(KCShapes.Pill)
                                    .clickable { selectedTab = idx }
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSelectedTab) themeColors.onAccent else themeColors.text,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${selectedPlaylist.mediaIds.size} selected in playlist",
                            color = themeColors.muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Select All",
                            color = themeColors.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .clip(KCShapes.Pill)
                                .clickable {
                                    activeList.forEach { media ->
                                        if (!selectedPlaylist.mediaIds.contains(media.id)) {
                                            viewModel.addMediaToPlaylist(selectedPlaylist.id, media.id)
                                        }
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }

                    LazyColumn(
                        modifier = Modifier.height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(activeList, key = { it.id }, contentType = { "candidate_row" }) { media ->
                            val isAdded = selectedPlaylist.mediaIds.contains(media.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KCShapes.Card)
                                    .background(if (isAdded) themeColors.accent.copy(alpha = 0.14f) else themeColors.card)
                                    .clickable {
                                        if (isAdded) {
                                            viewModel.removeMediaFromPlaylist(selectedPlaylist.id, media.id)
                                        } else {
                                            viewModel.addMediaToPlaylist(selectedPlaylist.id, media.id)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = media.title,
                                        color = themeColors.text,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (isAdded) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${formatTime(media.durationMs)} • ${media.format.ifBlank { if (selectedTab == 0) "Video" else "Audio" }}",
                                        color = themeColors.muted,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = if (isAdded) AppIcons.CheckCircle else AppIcons.Add,
                                    contentDescription = null,
                                    tint = if (isAdded) themeColors.accent else themeColors.muted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showAddMediaDialog = false },
                    shape = KCShapes.Pill,
                    colors = ButtonDefaults.buttonColors(containerColor = themeColors.accent, contentColor = themeColors.onAccent)
                ) {
                    Text("Done", color = themeColors.onAccent, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
