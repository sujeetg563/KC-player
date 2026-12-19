package com.kclab.kcplayer.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.SubPage
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.VideoSortOption
import com.kclab.kcplayer.VideoViewMode
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.ui.components.FolderBrandIcon
import com.kclab.kcplayer.ui.components.VideoThumbnail
import com.kclab.kcplayer.ui.components.formatTime
import com.kclab.kcplayer.ui.components.rememberFileSize
import com.kclab.kcplayer.ui.tabs.VideoTabViewModel
import com.kclab.kcplayer.ui.tabs.rememberTabLazyGridState
import com.kclab.kcplayer.ui.tabs.rememberTabLazyListState
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCStrings
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.util.SystemPermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun filterVideos(list: List<MediaItem>, query: String, folder: String?): List<MediaItem> {
    return list.filter { item ->
        val itemFolder = item.folderName.ifBlank { "Internal Storage" }
        val matchesFolder = folder == null ||
            itemFolder.equals(folder, ignoreCase = true) ||
            item.folderName.equals(folder, ignoreCase = true)
        val matchesQuery = query.isBlank() ||
            item.title.contains(query, ignoreCase = true) ||
            itemFolder.contains(query, ignoreCase = true) ||
            item.format.contains(query, ignoreCase = true)
        matchesFolder && matchesQuery
    }
}

internal fun filterAudios(list: List<MediaItem>, query: String): List<MediaItem> {
    return list.filter { item ->
        query.isBlank() ||
            item.title.contains(query, ignoreCase = true) ||
            item.artist.contains(query, ignoreCase = true) ||
            item.album.contains(query, ignoreCase = true) ||
            item.format.contains(query, ignoreCase = true)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun VideosSection(
    videos: List<MediaItem>,
    allVideos: List<MediaItem>,
    continueWatchingVideos: List<MediaItem> = emptyList(),
    videoHistory: List<MediaItem> = emptyList(),
    currentPlayingMediaId: String? = null,
    hasActiveMiniPlayer: Boolean = false,
    uiState: UiState,
    viewModel: KCPlayerViewModel,
    videoTabViewModel: VideoTabViewModel,
    searchQuery: String,
    selectedMediaIds: Set<String>,
    selectedFolderNames: Set<String>,
    selectedFolder: String?,
    subTab: VideoFilterSubTab,
    onSelectSubTab: (VideoFilterSubTab) -> Unit,
    viewMode: VideoViewMode,
    gridColumns: Int = 2,
    onSelectGridColumns: (Int) -> Unit = {},
    sortOption: VideoSortOption,
    isScanning: Boolean = false,
    hasAskedPermission: Boolean = true,
    onClearFolderFilter: () -> Unit,
    onToggleViewMode: () -> Unit,
    onSelectSortOption: (VideoSortOption) -> Unit,
    onPlayVideo: (MediaItem, List<MediaItem>) -> Unit,
    onPlayAll: (List<MediaItem>) -> Unit,
    onToggleFavorite: (MediaItem) -> Unit,
    onResetProgress: (MediaItem) -> Unit,
    onHideVideo: (MediaItem) -> Unit,
    onConfirmDelete: (MediaItem) -> Unit,
    onRenameVideo: (MediaItem) -> Unit = {},
    onShowDetails: (MediaItem) -> Unit,
    onRequestPermission: () -> Unit,
    onRescan: () -> Unit,
    onSelectFolder: (String) -> Unit = {},
    onAddToPlaylist: (MediaItem) -> Unit = {},
    onShortsTouchActive: (Boolean) -> Unit = {},
    onShortsCirclesVisibleChanged: (Boolean) -> Unit = {}
) {
    val kcColors = KCTheme.colors
    val listBottomPadding = if (hasActiveMiniPlayer) {
        KCSpacing.BottomNavClearance + 24.dp
    } else {
        KCSpacing.BottomNavClearance
    }

    val visibleVideoTabs = remember(
        uiState.showVideoTabAll,
        uiState.showVideoTabFavorites,
        uiState.showVideoTabHistory,
        uiState.showVideoTabPlaylists
    ) {
        buildList {
            if (uiState.showVideoTabAll) add(VideoFilterSubTab.ALL)
            if (uiState.showVideoTabFavorites) add(VideoFilterSubTab.FAVORITES)
            if (uiState.showVideoTabHistory) add(VideoFilterSubTab.HISTORY)
            if (uiState.showVideoTabPlaylists) add(VideoFilterSubTab.PLAYLISTS)
        }
    }

    val isStandardVideoTabMode = selectedFolder == null &&
        subTab != VideoFilterSubTab.FOLDERS &&
        subTab != VideoFilterSubTab.TREE_VIEW

    LaunchedEffect(visibleVideoTabs, subTab, selectedFolder) {
        if (isStandardVideoTabMode && visibleVideoTabs.isNotEmpty() && subTab !in visibleVideoTabs) {
            onSelectSubTab(visibleVideoTabs.first())
        } else if (isStandardVideoTabMode && visibleVideoTabs.isEmpty() && subTab != VideoFilterSubTab.ALL) {
            onSelectSubTab(VideoFilterSubTab.ALL)
        }
    }

    val allTabVideoCount = remember(allVideos, uiState.hideShortsFromAllVideos, uiState.storiesMaxLengthSec) {
        val cutoffMs = if (uiState.hideShortsFromAllVideos) {
            maxOf(30_000L, uiState.storiesMaxLengthSec * 1000L)
        } else {
            30_000L
        }
        val nonStories = allVideos.filter { it.durationMs <= 0L || it.durationMs > cutoffMs }
        (nonStories.ifEmpty { allVideos }).distinctBy { it.id }.size
    }

    val sortedVideos by produceState(
        initialValue = videos,
        key1 = videos,
        key2 = sortOption,
        key3 = Triple(subTab, selectedFolder, Pair(uiState.hideShortsFromAllVideos, uiState.storiesMaxLengthSec))
    ) {
        if (subTab == VideoFilterSubTab.FOLDERS || subTab == VideoFilterSubTab.TREE_VIEW || subTab == VideoFilterSubTab.PLAYLISTS) {
            value = emptyList()
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            val filtered = if (subTab == VideoFilterSubTab.ALL && selectedFolder == null) {
                val cutoffMs = if (uiState.hideShortsFromAllVideos) {
                    maxOf(30_000L, uiState.storiesMaxLengthSec * 1000L)
                } else {
                    30_000L
                }
                val nonStories = videos.filter { it.durationMs <= 0L || it.durationMs > cutoffMs }
                nonStories.ifEmpty { videos }
            } else {
                videos
            }
            if (subTab == VideoFilterSubTab.HISTORY) {
                filtered.distinctBy { it.id }
            } else {
                val sorted = when (sortOption) {
                    VideoSortOption.DATE_DESC -> filtered.sortedByDescending { it.dateAdded }
                    VideoSortOption.DATE_ASC -> filtered.sortedBy { it.dateAdded }
                    VideoSortOption.NAME_ASC -> filtered.sortedBy { it.title.lowercase() }
                    VideoSortOption.NAME_DESC -> filtered.sortedByDescending { it.title.lowercase() }
                    VideoSortOption.DURATION_DESC -> filtered.sortedByDescending { it.durationMs }
                    VideoSortOption.DURATION_ASC -> filtered.sortedBy { it.durationMs }
                    VideoSortOption.SIZE_DESC -> filtered.sortedByDescending { it.sizeBytes }
                    VideoSortOption.SIZE_ASC -> filtered.sortedBy { it.sizeBytes }
                }
                sorted.distinctBy { it.id }
            }
        }
    }

    val videoTabsRowContent: @Composable () -> Unit = {
        if (isStandardVideoTabMode && visibleVideoTabs.isNotEmpty()) {
            LibraryFilterTabsRow(
                tabs = visibleVideoTabs,
                selectedTab = subTab,
                labelFor = { tab ->
                    if (tab == VideoFilterSubTab.ALL) "Videos ($allTabVideoCount)" else tab.label
                },
                testTagFor = { tab -> "video_chip_${tab.name.lowercase()}" },
                onSelectTab = onSelectSubTab
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        val lastPlayedVideo = remember(videoHistory, continueWatchingVideos, allVideos) {
            videoHistory.firstOrNull()
                ?: continueWatchingVideos.firstOrNull()
                ?: allVideos.filter { it.lastPositionMs > 0L }.maxByOrNull { it.dateModified }
        }
        val highlightedVideoId = remember(currentPlayingMediaId, lastPlayedVideo) {
            currentPlayingMediaId ?: lastPlayedVideo?.id
        }

        // PAGE-BY-PAGE TREE VIEW
        if (subTab == VideoFilterSubTab.TREE_VIEW && selectedFolder == null) {
            var currentTreePath by rememberSaveable { mutableStateOf("") }
            BackHandler(enabled = currentTreePath.isNotEmpty()) {
                currentTreePath = currentTreePath.substringBeforeLast('/', "")
            }

            val treePage by produceState(
                initialValue = VideoTreePageData(),
                key1 = allVideos,
                key2 = searchQuery,
                key3 = currentTreePath
            ) {
                value = withContext(Dispatchers.Default) {
                    val filtered = if (searchQuery.isBlank()) allVideos
                    else allVideos.filter {
                        it.title.contains(searchQuery, ignoreCase = true) ||
                            it.folderName.contains(searchQuery, ignoreCase = true) ||
                            it.filePath.contains(searchQuery, ignoreCase = true)
                    }
                    buildVideoTreePage(filtered, currentTreePath)
                }
            }

            val treeListState = rememberTabLazyListState(
                key = "v_tree_page_${currentTreePath.ifBlank { "root" }}",
                itemCount = treePage.subFolders.size + treePage.videos.size,
                getSaved = { videoTabViewModel.getScrollPosition(it) },
                onSave = { k, i, o -> videoTabViewModel.saveScrollPosition(k, i, o) }
            )

            if (currentTreePath.isNotEmpty()) {
                val crumbs = remember(currentTreePath) { currentTreePath.split('/').filter { it.isNotBlank() } }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = { currentTreePath = currentTreePath.substringBeforeLast('/', "") },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("tree_page_back_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.ArrowBack,
                            contentDescription = "Up one folder",
                            tint = kcColors.text,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Storage",
                            color = kcColors.muted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(KCShapes.Pill)
                                .clickable { currentTreePath = "" }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                        crumbs.forEachIndexed { idx, segment ->
                            Icon(
                                imageVector = AppIcons.KeyboardArrowRight,
                                contentDescription = null,
                                tint = kcColors.muted.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp)
                            )
                            val targetPath = crumbs.take(idx + 1).joinToString("/")
                            val isCurrent = idx == crumbs.lastIndex
                            Text(
                                text = segment,
                                color = if (isCurrent) kcColors.accent else kcColors.text,
                                fontSize = 13.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(KCShapes.Pill)
                                    .clickable(enabled = !isCurrent) { currentTreePath = targetPath }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            PullToRefreshBox(
                isRefreshing = isScanning,
                onRefresh = onRescan,
                modifier = Modifier.fillMaxSize()
            ) {
                if (treePage.subFolders.isEmpty() && treePage.videos.isEmpty()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        item {
                            Column(
                                modifier = Modifier.padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = AppIcons.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.size(60.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = if (currentTreePath.isBlank()) "No videos found on your device." else "This folder is empty.",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = treeListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("video_tree_view_list"),
                        contentPadding = PaddingValues(top = 6.dp, bottom = listBottomPadding),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(
                            items = treePage.subFolders,
                            key = { "tpf_${it.pathKey}" },
                            contentType = { "tree_folder" }
                        ) { folder ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KCShapes.Card)
                                    .clickable { currentTreePath = folder.pathKey }
                                    .padding(horizontal = 0.dp, vertical = 7.dp)
                                    .testTag("tree_folder_${folder.pathKey}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (folder.archivePath != null) {
                                    com.kclab.kcplayer.ui.components.ZipArchiveThumbnail(
                                        archiveFilePath = folder.archivePath,
                                        archiveName = folder.name,
                                        sampleEntryName = folder.sampleEntryName,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(KCShapes.Thumbnail)
                                    )
                                } else {
                                    FolderBrandIcon(
                                        folderName = folder.name,
                                        size = 56.dp
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = folder.name,
                                        color = kcColors.text,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        lineHeight = 19.sp,
                                        letterSpacing = (-0.2).sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subInfo = buildList {
                                        if (folder.subFolderCount > 0) {
                                            add(if (folder.subFolderCount == 1) "1 folder" else "${folder.subFolderCount} folders")
                                        }
                                        if (folder.totalVideoCount > 0) {
                                            add(if (folder.totalVideoCount == 1) "1 video" else "${folder.totalVideoCount} videos")
                                        }
                                    }.joinToString(" • ")
                                    if (subInfo.isNotEmpty()) {
                                        Text(
                                            text = subInfo,
                                            color = kcColors.muted,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        items(
                            items = treePage.videos,
                            key = { "tpv_${it.id}" },
                            contentType = { "tree_video" }
                        ) { video ->
                            val isSelected = selectedMediaIds.contains(video.id)
                            val isLocked = video.id in uiState.lockedVideoIds
                            VideoListItem(
                                video = video,
                                uiState = uiState,
                                isSelected = isSelected,
                                isHighlighted = highlightedVideoId != null && video.id == highlightedVideoId,
                                onPlay = {
                                    if (selectedMediaIds.isNotEmpty()) {
                                        videoTabViewModel.toggleMediaSelection(video.id)
                                    } else {
                                        onPlayVideo(video, treePage.videos)
                                    }
                                },
                                onLongClick = { videoTabViewModel.toggleMediaSelection(video.id) },
                                onPlayAsAudio = {
                                    if (isLocked) onPlayVideo(video, treePage.videos)
                                    else viewModel.playVideoAsAudio(video)
                                },
                                onConvertToMp3 = { viewModel.openMp4ToMp3ForVideo(video) },
                                onRename = { onRenameVideo(video) },
                                onAddToPlaylist = { onAddToPlaylist(video) },
                                onToggleFavorite = { onToggleFavorite(video) },
                                onResetProgress = { onResetProgress(video) },
                                onHide = { onHideVideo(video) },
                                onToggleVideoLock = { viewModel.requestVideoLockToggle(video) },
                                onDelete = { onConfirmDelete(video) },
                                onDetails = { onShowDetails(video) },
                                onSendToDownloadQueue = { viewModel.sendCloudItemToDownloadQueue(video) }
                            )
                        }
                    }
                }
            }
            return
        }

        // PLAYLISTS SUB-TAB
        if (subTab == VideoFilterSubTab.PLAYLISTS && selectedFolder == null) {
            val videoIdSet = remember(allVideos) { allVideos.map { it.id }.toSet() }
            val videoPlaylists = remember(uiState.userPlaylists, videoIdSet, searchQuery) {
                uiState.userPlaylists.filter { pl ->
                    val hasVideos = pl.mediaIds.isEmpty() || pl.mediaIds.any { it in videoIdSet }
                    val matchesSearch = searchQuery.isBlank() || pl.name.contains(searchQuery, ignoreCase = true)
                    hasVideos && matchesSearch
                }
            }
            videoTabsRowContent()
            if (videoPlaylists.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = AppIcons.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.size(60.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No video playlists yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = kcColors.text,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Add videos to a playlist or create one in Playlists.",
                            style = MaterialTheme.typography.bodySmall,
                            color = kcColors.muted,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = { viewModel.navigateToSubPage(SubPage.PLAYLISTS) },
                            modifier = Modifier.testTag("video_playlists_manage_button")
                        ) {
                            Text("Manage Playlists")
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("video_playlists_list"),
                    contentPadding = PaddingValues(top = 6.dp, bottom = listBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(videoPlaylists, key = { "vpl_${it.id}" }) { playlist ->
                        val playlistVideos = remember(playlist.mediaIds, allVideos) {
                            val byId = allVideos.associateBy { it.id }
                            playlist.mediaIds.mapNotNull { byId[it] }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KCShapes.Card)
                                .clickable {
                                    if (playlistVideos.isNotEmpty()) {
                                        onPlayVideo(playlistVideos.first(), playlistVideos)
                                    } else {
                                        viewModel.navigateToSubPage(SubPage.PLAYLISTS)
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 8.dp)
                                .testTag("video_playlist_row_${playlist.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(KCShapes.Thumbnail)
                                    .background(kcColors.accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = AppIcons.QueueMusic,
                                    contentDescription = playlist.name,
                                    tint = kcColors.accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    color = kcColors.text,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (playlistVideos.size == 1) "1 video" else "${playlistVideos.size} videos",
                                    color = kcColors.muted,
                                    fontSize = 11.5.sp
                                )
                            }
                            Icon(
                                imageVector = AppIcons.KeyboardArrowRight,
                                contentDescription = "Open Playlist",
                                tint = kcColors.muted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
            return
        }

        // FOLDERS VIEW
        if (subTab == VideoFilterSubTab.FOLDERS && selectedFolder == null) {
            val folderViewMode = uiState.folderViewMode
            val folderConfig = androidx.compose.ui.platform.LocalConfiguration.current
            val isFolderLandscape = folderConfig.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            val folderScreenW = folderConfig.screenWidthDp
            val folderCols = if (isFolderLandscape || folderScreenW >= 600) {
                uiState.folderGridColumns.coerceIn(4, 6)
            } else {
                uiState.folderGridColumns.coerceIn(3, 5)
            }
            val sortedFolders by produceState(
                initialValue = emptyList<Map.Entry<String, List<MediaItem>>>(),
                key1 = allVideos,
                key2 = searchQuery,
                key3 = sortOption
            ) {
                value = withContext(Dispatchers.Default) {
                    val grouped = allVideos
                        .filter {
                            val fName = it.folderName.trim()
                            !fName.equals(".Statuses", ignoreCase = true) &&
                                !fName.equals("Statuses", ignoreCase = true) &&
                                !it.filePath.contains("/.Statuses", ignoreCase = true) &&
                                !it.filePath.contains("\\.Statuses", ignoreCase = true)
                        }
                        .groupBy { it.folderName.ifBlank { "Internal Storage" } }
                        .let { map ->
                            if (searchQuery.isBlank()) map
                            else map.filterKeys { it.contains(searchQuery, ignoreCase = true) }
                        }
                    val entries = grouped.entries.toList()
                    when (sortOption) {
                        VideoSortOption.NAME_ASC -> entries.sortedBy { it.key.lowercase() }
                        VideoSortOption.NAME_DESC -> entries.sortedByDescending { it.key.lowercase() }
                        VideoSortOption.SIZE_DESC, VideoSortOption.DURATION_DESC -> entries.sortedByDescending { it.value.size }
                        VideoSortOption.SIZE_ASC, VideoSortOption.DURATION_ASC -> entries.sortedBy { it.value.size }
                        VideoSortOption.DATE_DESC -> entries.sortedByDescending { it.value.maxOfOrNull { v -> v.dateAdded } ?: 0L }
                        VideoSortOption.DATE_ASC -> entries.sortedBy { it.value.minOfOrNull { v -> v.dateAdded } ?: 0L }
                    }
                }
            }

            // Folder multi-selection actions are unified in HomeScreen's Top Bar (no duplicate inline bar here)
            LaunchedEffect(Unit) {
                onShortsCirclesVisibleChanged(false)
            }

            val folderGridState = rememberTabLazyGridState(
                key = "v_folders_grid",
                itemCount = sortedFolders.size,
                getSaved = { videoTabViewModel.getScrollPosition(it) },
                onSave = { k, i, o -> videoTabViewModel.saveScrollPosition(k, i, o) }
            )
            val folderListState = rememberTabLazyListState(
                key = "v_folders_list",
                itemCount = sortedFolders.size,
                getSaved = { videoTabViewModel.getScrollPosition(it) },
                onSave = { k, i, o -> videoTabViewModel.saveScrollPosition(k, i, o) }
            )
            val showFolderLastPlayedByScroll by if (folderViewMode == VideoViewMode.GRID) {
                rememberIsGridScrollingUp(folderGridState)
            } else {
                rememberIsListScrollingUp(folderListState)
            }

            Box(modifier = Modifier.fillMaxSize()) {
                PullToRefreshBox(
                    isRefreshing = isScanning,
                    onRefresh = onRescan,
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (folderViewMode == VideoViewMode.GRID) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(folderCols),
                            state = folderGridState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 8.dp, bottom = KCSpacing.BottomNavClearance),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(sortedFolders, key = { "vfold_${it.key}" }, contentType = { "folder_grid_item" }) { (folderName, list) ->
                                val isSelected = selectedFolderNames.contains(folderName)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(KCShapes.Card)
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                            else Color.Transparent
                                        )
                                        .then(
                                            if (isSelected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, KCShapes.Card)
                                            else Modifier
                                        )
                                        .combinedClickable(
                                            onClick = {
                                                if (selectedFolderNames.isNotEmpty()) {
                                                    videoTabViewModel.toggleFolderSelection(folderName)
                                                } else {
                                                    onSelectFolder(folderName)
                                                }
                                            },
                                            onLongClick = { videoTabViewModel.toggleFolderSelection(folderName) }
                                        )
                                        .padding(horizontal = 6.dp, vertical = 8.dp)
                                        .testTag("folder_card_$folderName"),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    val archiveInfo = remember(folderName, list) {
                                        val first = list.firstOrNull()
                                        when {
                                            first != null && com.kclab.kcplayer.player.ZipMediaStreamServer.isZipMediaUri(first.uri) -> {
                                                val parsed = com.kclab.kcplayer.player.ZipMediaStreamServer.parseZipMediaUri(first.uri)
                                                parsed?.first to parsed?.second
                                            }
                                            folderName.endsWith(".zip", ignoreCase = true) ||
                                                folderName.endsWith(".rar", ignoreCase = true) ||
                                                folderName.endsWith(".7z", ignoreCase = true) ->
                                                (first?.filePath?.substringBefore("!/")?.takeIf { it.isNotBlank() }) to
                                                    (first?.filePath?.substringAfter("!/", "")?.takeIf { it.isNotBlank() })
                                            else -> null to null
                                        }
                                    }
                                    val archivePath = archiveInfo.first
                                    val sampleEntryName = archiveInfo.second
                                    val isArchiveFolder = archivePath != null ||
                                        folderName.endsWith(".zip", ignoreCase = true) ||
                                        folderName.endsWith(".rar", ignoreCase = true) ||
                                        folderName.endsWith(".7z", ignoreCase = true)
                                    val folderIconSize = if (folderCols >= 4) 64.dp else 76.dp
                                    if (isArchiveFolder) {
                                        com.kclab.kcplayer.ui.components.ZipArchiveThumbnail(
                                            archiveFilePath = archivePath,
                                            archiveName = folderName,
                                            sampleEntryName = sampleEntryName,
                                            modifier = Modifier
                                                .size(folderIconSize)
                                                .clip(KCShapes.Thumbnail)
                                        )
                                    } else {
                                        FolderBrandIcon(
                                            folderName = folderName,
                                            size = folderIconSize
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    if (uiState.showVideoFolder) {
                                        Text(
                                            text = folderName,
                                            color = kcColors.text,
                                            fontSize = if (folderCols >= 4) 12.sp else 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            lineHeight = if (folderCols >= 4) 15.sp else 17.sp,
                                            letterSpacing = (-0.25).sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    Text(
                                        text = if (list.size == 1) "1 video" else "${list.size} videos",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = folderListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 6.dp, bottom = KCSpacing.BottomNavClearance),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            items(sortedFolders, key = { "vfold_${it.key}" }, contentType = { "folder_list_item" }) { (folderName, list) ->
                                val isSelected = selectedFolderNames.contains(folderName)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(KCShapes.Card)
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                            else Color.Transparent
                                        )
                                        .then(
                                            if (isSelected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, KCShapes.Card)
                                            else Modifier
                                        )
                                        .combinedClickable(
                                            onClick = {
                                                if (selectedFolderNames.isNotEmpty()) {
                                                    videoTabViewModel.toggleFolderSelection(folderName)
                                                } else {
                                                    onSelectFolder(folderName)
                                                }
                                            },
                                            onLongClick = { videoTabViewModel.toggleFolderSelection(folderName) }
                                        )
                                        .padding(vertical = 8.dp, horizontal = 0.dp)
                                        .testTag("folder_card_$folderName"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Start
                                ) {
                                    val archiveInfo = remember(folderName, list) {
                                        val first = list.firstOrNull()
                                        when {
                                            first != null && com.kclab.kcplayer.player.ZipMediaStreamServer.isZipMediaUri(first.uri) -> {
                                                val parsed = com.kclab.kcplayer.player.ZipMediaStreamServer.parseZipMediaUri(first.uri)
                                                parsed?.first to parsed?.second
                                            }
                                            folderName.endsWith(".zip", ignoreCase = true) ||
                                                folderName.endsWith(".rar", ignoreCase = true) ||
                                                folderName.endsWith(".7z", ignoreCase = true) ->
                                                (first?.filePath?.substringBefore("!/")?.takeIf { it.isNotBlank() }) to
                                                    (first?.filePath?.substringAfter("!/", "")?.takeIf { it.isNotBlank() })
                                            else -> null to null
                                        }
                                    }
                                    val archivePath = archiveInfo.first
                                    val sampleEntryName = archiveInfo.second
                                    val isArchiveFolder = archivePath != null ||
                                        folderName.endsWith(".zip", ignoreCase = true) ||
                                        folderName.endsWith(".rar", ignoreCase = true) ||
                                        folderName.endsWith(".7z", ignoreCase = true)
                                    if (isArchiveFolder) {
                                        com.kclab.kcplayer.ui.components.ZipArchiveThumbnail(
                                            archiveFilePath = archivePath,
                                            archiveName = folderName,
                                            sampleEntryName = sampleEntryName,
                                            modifier = Modifier
                                                .size(62.dp)
                                                .clip(KCShapes.Thumbnail)
                                        )
                                    } else {
                                        FolderBrandIcon(
                                            folderName = folderName,
                                            size = 62.dp
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.Start
                                    ) {
                                        if (uiState.showVideoFolder) {
                                            Text(
                                                text = folderName,
                                                color = kcColors.text,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                lineHeight = 19.sp,
                                                letterSpacing = (-0.25).sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Start
                                            )
                                        }
                                        Text(
                                            text = if (list.size == 1) "1 video" else "${list.size} videos",
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Start
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = AppIcons.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                StylishLastPlayedFab(
                    visible = uiState.showLastPlayedCard && lastPlayedVideo != null && showFolderLastPlayedByScroll,
                    onClick = { lastPlayedVideo?.let { onPlayVideo(it, allVideos) } },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = 12.dp,
                            bottom = if (uiState.useFloatingNavBar) (uiState.floatingNavBottomMarginDp + 76).dp else 14.dp
                        )
                )
            }
            return
        }

        val eligibleStories = remember(allVideos, uiState.seenStoryIds, uiState.lockedVideoIds) {
            val fixedStoryMaxDurMs = 30_000L
            val filtered = allVideos.filter { it.durationMs in 1..fixedStoryMaxDurMs && it.id !in uiState.lockedVideoIds }
            val (unseen, seen) = filtered.partition { !uiState.seenStoryIds.contains(it.id) }
            val combined = (unseen.sortedByDescending { it.dateAdded } + seen.sortedByDescending { it.dateAdded })
            combined.take(20)
        }

        val smallVideosSection = @Composable {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (selectedFolder == null && uiState.showStoriesRow && eligibleStories.isNotEmpty()) {
                    val strings = KCStrings.current
                    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                        Text(
                            text = strings.quickClips,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.3).sp,
                            color = kcColors.text,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        StoriesRow(
                            stories = eligibleStories,
                            seenStoryIds = uiState.seenStoryIds,
                            onStoryClick = { _, index ->
                                viewModel.openStoryViewer(eligibleStories, index)
                            },
                            onHorizontalTouchActive = onShortsTouchActive
                        )
                    }
                }
            }
        }

        if (sortedVideos.isEmpty()) {
            videoTabsRowContent()
            if (isScanning || !uiState.hasCompletedInitialLoad) {
                PullToRefreshBox(
                    isRefreshing = true,
                    onRefresh = onRescan,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }
                return
            }
            val context = LocalContext.current
            val hasAllFilesAccess = SystemPermissionHelper.hasDefaultFileAccess(context)
            val emptyTitle = when {
                subTab == VideoFilterSubTab.FAVORITES -> "No video in Favourite"
                subTab == VideoFilterSubTab.HISTORY -> "No video playback history yet."
                selectedFolder != null -> "No video found in $selectedFolder folder."
                else -> "No videos found on your device."
            }
            PullToRefreshBox(
                isRefreshing = isScanning,
                onRefresh = onRescan,
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    item {
                        Column(
                            modifier = Modifier.padding(horizontal = 32.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(kcColors.accent.copy(alpha = if (kcColors.isLight) 0.10f else 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (subTab == VideoFilterSubTab.FAVORITES) AppIcons.FavoriteBorder else AppIcons.VideoTab,
                                    contentDescription = null,
                                    tint = kcColors.accent,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = emptyTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = kcColors.text,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Swipe down to refresh your library",
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                color = kcColors.muted
                            )
                            if (!hasAllFilesAccess) {
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    onClick = onRequestPermission,
                                    shape = KCShapes.Pill,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = kcColors.accent,
                                        contentColor = kcColors.onAccent
                                    )
                                ) {
                                    Text("Grant Storage Access", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
            return
        }

        val videoScrollScopeKey = selectedFolder ?: subTab.name
        val videoGridState = rememberTabLazyGridState(
            key = "v_videos_${videoScrollScopeKey}_grid",
            itemCount = sortedVideos.size,
            getSaved = { videoTabViewModel.getScrollPosition(it) },
            onSave = { k, i, o -> videoTabViewModel.saveScrollPosition(k, i, o) }
        )
        val videoListState = rememberTabLazyListState(
            key = "v_videos_${videoScrollScopeKey}_list",
            itemCount = sortedVideos.size,
            getSaved = { videoTabViewModel.getScrollPosition(it) },
            onSave = { k, i, o -> videoTabViewModel.saveScrollPosition(k, i, o) }
        )
        val showVideoLastPlayedByScroll by if (viewMode == VideoViewMode.GRID) {
            rememberIsGridScrollingUp(videoGridState)
        } else {
            rememberIsListScrollingUp(videoListState)
        }

        val hasShortsCirclesItem = subTab == VideoFilterSubTab.ALL &&
            selectedFolder == null &&
            uiState.showStoriesRow &&
            eligibleStories.isNotEmpty()
        LaunchedEffect(hasShortsCirclesItem, viewMode, videoGridState, videoListState) {
            if (!hasShortsCirclesItem) {
                onShortsCirclesVisibleChanged(false)
            } else {
                androidx.compose.runtime.snapshotFlow {
                    if (viewMode == VideoViewMode.GRID) {
                        videoGridState.layoutInfo.visibleItemsInfo.any { it.contentType == "small_videos_header" }
                    } else {
                        videoListState.layoutInfo.visibleItemsInfo.any { it.contentType == "small_videos_header" }
                    }
                }.collect { visible ->
                    onShortsCirclesVisibleChanged(visible)
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            PullToRefreshBox(
                isRefreshing = isScanning,
                onRefresh = { onRescan() },
                modifier = Modifier.fillMaxSize()
            ) {
                if (viewMode == VideoViewMode.GRID) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(gridColumns.coerceIn(1, 5)),
                        state = videoGridState,
                        modifier = Modifier.fillMaxSize().testTag("video_grid_view"),
                        contentPadding = PaddingValues(top = 4.dp, bottom = listBottomPadding),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (subTab == VideoFilterSubTab.ALL && selectedFolder == null && uiState.showStoriesRow && eligibleStories.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, contentType = "small_videos_header") {
                                smallVideosSection()
                            }
                        }
                        if (isStandardVideoTabMode && visibleVideoTabs.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, contentType = "video_filter_tabs_header") {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    videoTabsRowContent()
                                }
                            }
                        }
                        items(sortedVideos, key = { it.id }, contentType = { "media_item" }) { video ->
                            val isSelected = selectedMediaIds.contains(video.id)
                            val isLocked = video.id in uiState.lockedVideoIds
                            VideoGridItem(
                                video = video,
                                uiState = uiState,
                                isSelected = isSelected,
                                gridColumns = gridColumns,
                                onPlay = {
                                    if (selectedMediaIds.isNotEmpty()) {
                                        videoTabViewModel.toggleMediaSelection(video.id)
                                    } else {
                                        onPlayVideo(video, sortedVideos)
                                    }
                                },
                                onLongClick = { videoTabViewModel.toggleMediaSelection(video.id) },
                                onPlayAsAudio = {
                                    if (isLocked) onPlayVideo(video, sortedVideos)
                                    else viewModel.playVideoAsAudio(video)
                                },
                                onConvertToMp3 = { viewModel.openMp4ToMp3ForVideo(video) },
                                onRename = { onRenameVideo(video) },
                                onAddToPlaylist = { onAddToPlaylist(video) },
                                onToggleFavorite = { onToggleFavorite(video) },
                                onResetProgress = { onResetProgress(video) },
                                onHide = { onHideVideo(video) },
                                onToggleVideoLock = { viewModel.requestVideoLockToggle(video) },
                                onDelete = { onConfirmDelete(video) },
                                onDetails = { onShowDetails(video) },
                                onSendToDownloadQueue = { viewModel.sendCloudItemToDownloadQueue(video) }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = videoListState,
                        modifier = Modifier.fillMaxSize().testTag("video_list_view"),
                        contentPadding = PaddingValues(top = 4.dp, bottom = listBottomPadding),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (subTab == VideoFilterSubTab.ALL && selectedFolder == null && uiState.showStoriesRow && eligibleStories.isNotEmpty()) {
                            item(contentType = "small_videos_header") {
                                smallVideosSection()
                            }
                        }
                        if (isStandardVideoTabMode && visibleVideoTabs.isNotEmpty()) {
                            item(contentType = "video_filter_tabs_header") {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    videoTabsRowContent()
                                }
                            }
                        }
                        items(sortedVideos, key = { it.id }, contentType = { "media_item" }) { video ->
                            val isSelected = selectedMediaIds.contains(video.id)
                            val isLocked = video.id in uiState.lockedVideoIds
                            val isHighlighted = highlightedVideoId != null && video.id == highlightedVideoId
                            VideoListItem(
                                video = video,
                                uiState = uiState,
                                isSelected = isSelected,
                                isHighlighted = isHighlighted,
                                onPlay = {
                                    if (selectedMediaIds.isNotEmpty()) {
                                        videoTabViewModel.toggleMediaSelection(video.id)
                                    } else {
                                        onPlayVideo(video, sortedVideos)
                                    }
                                },
                                onLongClick = { videoTabViewModel.toggleMediaSelection(video.id) },
                                onPlayAsAudio = {
                                    if (isLocked) onPlayVideo(video, sortedVideos)
                                    else viewModel.playVideoAsAudio(video)
                                },
                                onConvertToMp3 = { viewModel.openMp4ToMp3ForVideo(video) },
                                onRename = { onRenameVideo(video) },
                                onAddToPlaylist = { onAddToPlaylist(video) },
                                onToggleFavorite = { onToggleFavorite(video) },
                                onResetProgress = { onResetProgress(video) },
                                onHide = { onHideVideo(video) },
                                onToggleVideoLock = { viewModel.requestVideoLockToggle(video) },
                                onDelete = { onConfirmDelete(video) },
                                onDetails = { onShowDetails(video) },
                                onSendToDownloadQueue = { viewModel.sendCloudItemToDownloadQueue(video) }
                            )
                        }
                    }
                }
            }

            StylishLastPlayedFab(
                visible = uiState.showLastPlayedCard && lastPlayedVideo != null && showVideoLastPlayedByScroll,
                onClick = { lastPlayedVideo?.let { onPlayVideo(it, sortedVideos) } },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = 12.dp,
                        bottom = if (uiState.useFloatingNavBar) (uiState.floatingNavBottomMarginDp + 76).dp else 14.dp
                    )
            )
        }
    }
}

@Composable
private fun rememberIsListScrollingUp(listState: LazyListState): State<Boolean> {
    val isScrollingUp = remember(listState) { mutableStateOf(true) }
    LaunchedEffect(listState) {
        var previousIndex = listState.firstVisibleItemIndex
        var previousOffset = listState.firstVisibleItemScrollOffset
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (currentIndex, currentOffset) ->
                val next = when {
                    currentIndex == 0 && currentOffset < 24 -> true
                    currentIndex != previousIndex -> currentIndex < previousIndex
                    kotlin.math.abs(currentOffset - previousOffset) >= 24 -> currentOffset < previousOffset
                    else -> isScrollingUp.value
                }
                if (currentIndex != previousIndex || kotlin.math.abs(currentOffset - previousOffset) >= 24) {
                    previousIndex = currentIndex
                    previousOffset = currentOffset
                }
                if (isScrollingUp.value != next) {
                    isScrollingUp.value = next
                }
            }
    }
    return isScrollingUp
}

@Composable
private fun rememberIsGridScrollingUp(gridState: LazyGridState): State<Boolean> {
    val isScrollingUp = remember(gridState) { mutableStateOf(true) }
    LaunchedEffect(gridState) {
        var previousIndex = gridState.firstVisibleItemIndex
        var previousOffset = gridState.firstVisibleItemScrollOffset
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (currentIndex, currentOffset) ->
                val next = when {
                    currentIndex == 0 && currentOffset < 24 -> true
                    currentIndex != previousIndex -> currentIndex < previousIndex
                    kotlin.math.abs(currentOffset - previousOffset) >= 24 -> currentOffset < previousOffset
                    else -> isScrollingUp.value
                }
                if (currentIndex != previousIndex || kotlin.math.abs(currentOffset - previousOffset) >= 24) {
                    previousIndex = currentIndex
                    previousOffset = currentOffset
                }
                if (isScrollingUp.value != next) {
                    isScrollingUp.value = next
                }
            }
    }
    return isScrollingUp
}

@Composable
private fun StylishLastPlayedFab(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val kcColors = KCTheme.colors
    val fabShape = KCShapes.Circle
    val brandBlue = kcColors.kcBrandBlue
    val solidGradient = remember(brandBlue) {
        val brandDeep = lerp(brandBlue, Color.Black, 0.16f)
        Brush.linearGradient(
            colors = listOf(brandBlue, brandDeep)
        )
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) +
            scaleIn(
                initialScale = 0.78f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f)
            ) +
            slideInVertically(tween(200)) { it / 2 },
        exit = fadeOut(tween(150)) +
            scaleOut(targetScale = 0.78f, animationSpec = tween(150)) +
            slideOutVertically(tween(170)) { it / 2 },
        modifier = modifier
    ) {
        Surface(
            shape = fabShape,
            color = brandBlue,
            shadowElevation = 12.dp,
            border = BorderStroke(1.2.dp, kcColors.surface),
            modifier = Modifier
                .size(52.dp)
                .clip(fabShape)
                .clickable(onClick = onClick)
                .testTag("last_played_media_card")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(solidGradient),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.PlayArrow,
                    contentDescription = "Play Recent Video",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
fun DurationBadge(durationMs: Long, modifier: Modifier = Modifier) {
    Surface(
        shape = KCShapes.Pill,
        color = Color.Black.copy(alpha = 0.78f),
        modifier = modifier
    ) {
        Text(
            text = formatTime(durationMs),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoGridItem(
    video: MediaItem,
    uiState: UiState,
    isSelected: Boolean = false,
    gridColumns: Int = 2,
    onPlay: () -> Unit,
    onLongClick: () -> Unit = {},
    onPlayAsAudio: () -> Unit = {},
    onConvertToMp3: () -> Unit = {},
    onRename: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onToggleFavorite: () -> Unit,
    onResetProgress: () -> Unit,
    onHide: () -> Unit,
    onToggleVideoLock: () -> Unit = {},
    onDelete: () -> Unit,
    onDetails: () -> Unit,
    onSendToDownloadQueue: () -> Unit = {}
) {
    val kcColors = KCTheme.colors
    val isCloudItem = remember(video.id, video.filePath) {
        com.kclab.kcplayer.util.CloudAndBackupManager.isCloudMediaItem(video)
    }
    val isVideoLocked = video.id in uiState.lockedVideoIds
    var menuExpanded by remember { mutableStateOf(false) }
    val isSingleColumnCard = gridColumns == 1
    val thumbHeight = when (gridColumns) {
        1 -> 196.dp
        2 -> 118.dp
        3 -> 86.dp
        else -> 72.dp
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KCShapes.Thumbnail)
            .background(
                if (isSelected) kcColors.card2
                else Color.Transparent
            )
            .combinedClickable(
                onClick = onPlay,
                onLongClick = onLongClick
            )
            .testTag("video_grid_card_${video.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(thumbHeight)
                .clip(KCShapes.Thumbnail)
                .background(kcColors.card)
        ) {
            if (isVideoLocked) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(kcColors.card2),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Lock,
                            contentDescription = "Password Protected Video",
                            tint = kcColors.accent,
                            modifier = Modifier.size(if (isSingleColumnCard) 34.dp else 24.dp)
                        )
                        Text(
                            text = "LOCKED",
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = kcColors.text.copy(alpha = 0.8f)
                        )
                    }
                }
            } else if (uiState.showThumbnails) {
                val parsedUri = remember(video.uri) { Uri.parse(video.uri) }
                val parsedMediaId = remember(video.id) { video.id.substringAfterLast("_").toLongOrNull() ?: 0L }
                VideoThumbnail(
                    uri = parsedUri,
                    mediaId = parsedMediaId,
                    filePath = video.filePath,
                    customThumbnailUri = video.artworkUri,
                    lastModified = video.dateModified,
                    fileSize = video.sizeBytes,
                    isLocked = isVideoLocked
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.VideoTab,
                        contentDescription = null,
                        tint = kcColors.muted.copy(alpha = 0.45f),
                        modifier = Modifier.size(if (isSingleColumnCard) 42.dp else 28.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isSingleColumnCard) 64.dp else 46.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                        )
                    )
            )

            if (isCloudItem) {
                Surface(
                    shape = KCShapes.Pill,
                    color = kcColors.accent.copy(alpha = 0.88f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "Cloud",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(22.dp)
                        .clip(KCShapes.Circle)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(AppIcons.Check, contentDescription = "Selected", tint = Color.Black, modifier = Modifier.size(14.dp))
                }
            } else if (video.isWatched) {
                Surface(
                    shape = KCShapes.Pill,
                    color = Color.Black.copy(alpha = 0.68f),
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                ) {
                    Text(
                        text = "Watched",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            val leftOverlayTag = remember(uiState.showResolutionBadge, uiState.showVideoFormat, video.resolution, video.format) {
                when {
                    uiState.showResolutionBadge && video.resolution.isNotBlank() -> video.resolution
                    uiState.showVideoFormat && video.format.isNotBlank() -> video.format
                    else -> ""
                }
            }
            val formattedDuration = remember(video.durationMs) { formatTime(video.durationMs) }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (leftOverlayTag.isNotEmpty()) {
                    Text(
                        text = leftOverlayTag,
                        fontSize = if (isSingleColumnCard) 10.sp else 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 1
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                if (uiState.showDurationBadge) {
                    Text(
                        text = formattedDuration,
                        fontSize = if (isSingleColumnCard) 11.sp else 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }

            if (uiState.showContinueWatching && video.progressPercent > 0.05f && !video.isWatched) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(Color.White.copy(alpha = 0.22f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(video.progressPercent.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(kcColors.accent)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 7.dp)
        ) {
            if (uiState.showVideoName) {
                val displayTitle = if (video.fileName.isNotBlank()) video.fileName else video.title
                Text(
                    text = displayTitle,
                    fontSize = if (isSingleColumnCard) 14.sp else 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp,
                    color = kcColors.text,
                    maxLines = if (isSingleColumnCard) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(2.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val formattedSize = rememberFileSize(video.sizeBytes)
                val metaLine = remember(uiState.showVideoFolder, uiState.showFileSizeBadge, video.folderName, formattedSize) {
                    buildString {
                        if (uiState.showVideoFolder && video.folderName.isNotBlank()) append(video.folderName)
                        if (uiState.showFileSizeBadge) {
                            if (isNotEmpty()) append(" • ")
                            append(formattedSize)
                        }
                    }
                }
                if (metaLine.isNotEmpty()) {
                    Text(
                        text = metaLine,
                        fontSize = if (isSingleColumnCard) 11.5.sp else 10.sp,
                        color = kcColors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (isSingleColumnCard) {
                        IconButton(
                            onClick = onPlayAsAudio,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Headphones,
                                contentDescription = "Play as Audio",
                                tint = kcColors.muted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (video.isFavorite) AppIcons.Favorite else AppIcons.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (video.isFavorite) kcColors.iosRed else kcColors.muted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    if (isCloudItem) {
                        IconButton(
                            onClick = onSendToDownloadQueue,
                            modifier = Modifier.size(if (isSingleColumnCard) 32.dp else 28.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.CloudDownload,
                                contentDescription = "Download from Cloud",
                                tint = kcColors.accent,
                                modifier = Modifier.size(if (isSingleColumnCard) 17.dp else 15.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(if (isSingleColumnCard) 32.dp else 28.dp)
                    ) {
                        Icon(
                            AppIcons.MoreVert,
                            contentDescription = "Menu",
                            tint = kcColors.muted,
                            modifier = Modifier.size(if (isSingleColumnCard) 18.dp else 16.dp)
                        )
                    }
                }
            }
        }
    }

    if (menuExpanded) {
        VideoItemActionsBottomSheet(
            video = video,
            isVideoLocked = isVideoLocked,
            onDismiss = { menuExpanded = false },
            onPlay = onPlay,
            onPlayAsAudio = onPlayAsAudio,
            onConvertToMp3 = onConvertToMp3,
            onRename = onRename,
            onAddToPlaylist = onAddToPlaylist,
            onToggleFavorite = onToggleFavorite,
            onDetails = onDetails,
            onResetProgress = onResetProgress,
            onHide = onHide,
            onToggleVideoLock = onToggleVideoLock,
            onDelete = onDelete,
            onSendToDownloadQueue = onSendToDownloadQueue
        )
    }
}

@Composable
private fun VideoItemActionsBottomSheet(
    video: MediaItem,
    isVideoLocked: Boolean = false,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onPlayAsAudio: () -> Unit,
    onConvertToMp3: () -> Unit = {},
    onRename: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDetails: () -> Unit,
    onResetProgress: () -> Unit,
    onHide: () -> Unit,
    onToggleVideoLock: () -> Unit = {},
    onDelete: () -> Unit,
    onSendToDownloadQueue: () -> Unit = {}
) {
    val context = LocalContext.current
    val isCloudItem = remember(video.id, video.filePath) {
        com.kclab.kcplayer.util.CloudAndBackupManager.isCloudMediaItem(video)
    }
    val titleText = if (video.fileName.isNotBlank()) video.fileName else video.title
    val subtitleText = "${video.folderName} • ${rememberFileSize(video.sizeBytes)}"

    val actions = buildList {
        add(
            com.kclab.kcplayer.ui.components.IosSheetAction(
                label = if (isCloudItem) "Stream Directly" else "Play",
                icon = AppIcons.PlayArrow,
                onClick = onPlay
            )
        )
        if (isCloudItem) {
            add(
                com.kclab.kcplayer.ui.components.IosSheetAction(
                    label = "Send to Pro Download Queue",
                    icon = AppIcons.CloudDownload,
                    onClick = onSendToDownloadQueue
                )
            )
        }
        add(com.kclab.kcplayer.ui.components.IosSheetAction(label = "Play as Audio", icon = AppIcons.Headphones, onClick = onPlayAsAudio))
        if (!isCloudItem) {
            add(
                com.kclab.kcplayer.ui.components.IosSheetAction(
                    label = "Convert to MP3",
                    icon = AppIcons.MusicNote,
                    onClick = onConvertToMp3
                )
            )
        }
        add(
            com.kclab.kcplayer.ui.components.IosSheetAction(
                label = if (isVideoLocked) "Unlock Video" else "Lock Video",
                icon = AppIcons.Lock,
                onClick = onToggleVideoLock
            )
        )
        add(com.kclab.kcplayer.ui.components.IosSheetAction(label = "Add to Playlist", icon = AppIcons.PlaylistAdd, onClick = onAddToPlaylist))
        add(com.kclab.kcplayer.ui.components.IosSheetAction(label = "Rename", icon = AppIcons.Edit, onClick = onRename))
        add(
            com.kclab.kcplayer.ui.components.IosSheetAction(
                label = if (video.isFavorite) "Remove Favorite" else "Add to Favorites",
                icon = if (video.isFavorite) AppIcons.Favorite else AppIcons.FavoriteBorder,
                onClick = onToggleFavorite
            )
        )
        add(
            com.kclab.kcplayer.ui.components.IosSheetAction(
                label = "Share",
                icon = AppIcons.Share,
                onClick = {
                    SystemPermissionHelper.shareMediaFile(
                        context = context,
                        rawUri = video.uri,
                        filePath = video.filePath,
                        title = video.title,
                        mimeType = video.mimeType.ifBlank { "video/*" }
                    )
                }
            )
        )
        add(com.kclab.kcplayer.ui.components.IosSheetAction(label = "Details", icon = AppIcons.Info, onClick = onDetails))
        if (video.lastPositionMs > 0) {
            add(com.kclab.kcplayer.ui.components.IosSheetAction(label = "Reset Progress", icon = AppIcons.Refresh, onClick = onResetProgress))
        }
        add(com.kclab.kcplayer.ui.components.IosSheetAction(label = "Make Private", icon = AppIcons.VisibilityOff, onClick = onHide))
        add(com.kclab.kcplayer.ui.components.IosSheetAction(label = "Delete", icon = AppIcons.Delete, isDestructive = true, onClick = onDelete))
    }

    com.kclab.kcplayer.ui.components.IosActionSheet(
        onDismissRequest = onDismiss,
        title = titleText,
        subtitle = subtitleText,
        actions = actions
    )
}

private data class VideoTreeFolderPageItem(
    val pathKey: String,
    val name: String,
    val subFolderCount: Int,
    val totalVideoCount: Int,
    val archivePath: String? = null,
    val sampleEntryName: String? = null
)

private data class VideoTreePageData(
    val subFolders: List<VideoTreeFolderPageItem> = emptyList(),
    val videos: List<MediaItem> = emptyList()
)

private data class ExtractedDirSegments(
    val segments: List<String>,
    val archivePath: String? = null,
    val archiveStartIdx: Int = -1,
    val sampleEntryName: String? = null
)

private fun extractRelativeDirSegments(video: MediaItem): ExtractedDirSegments {
    val uriStr = video.uri
    if (com.kclab.kcplayer.player.ZipMediaStreamServer.isZipMediaUri(uriStr)) {
        val parsed = com.kclab.kcplayer.player.ZipMediaStreamServer.parseZipMediaUri(uriStr)
        if (parsed != null && parsed.first.isNotBlank()) {
            val zipPath = parsed.first
            val entryName = parsed.second
            val cleaned = zipPath
                .removePrefix("/storage/emulated/0/")
                .removePrefix("/sdcard/")
                .trim('/')
            val outerSegs = cleaned.split('/').filter { it.isNotBlank() }.toMutableList()
            val archiveStartIdx = (outerSegs.size - 1).coerceAtLeast(0)
            // Append nested .zip layers (and inner subdirs) from chained entryName (e.g. "sub/inner.zip!/clip.mp4")
            val chainParts = entryName.split("!/")
            if (chainParts.size > 1) {
                for (i in 0 until chainParts.lastIndex) {
                    val nestedZipName = chainParts[i].substringAfterLast('/').ifBlank { chainParts[i] }
                    if (nestedZipName.isNotBlank()) {
                        outerSegs.add(nestedZipName)
                    }
                }
            }
            if (outerSegs.isNotEmpty()) {
                return ExtractedDirSegments(
                    segments = outerSegs,
                    archivePath = zipPath,
                    archiveStartIdx = archiveStartIdx,
                    sampleEntryName = entryName
                )
            }
        }
    }
    val rawPath = video.filePath.substringBefore("!/")
    if (rawPath.isNotBlank()) {
        val dirPath = rawPath.substringBeforeLast('/', "")
            .removePrefix("/storage/emulated/0")
            .removePrefix("/sdcard")
            .trim('/')
        val segs = dirPath.split('/').filter { it.isNotBlank() }
        if (segs.isNotEmpty()) return ExtractedDirSegments(segments = segs)
    }
    val fallback = video.folderName.ifBlank { "Internal Storage" }
    return ExtractedDirSegments(segments = listOf(fallback))
}

private fun buildVideoTreePage(
    videos: List<MediaItem>,
    currentPath: String
): VideoTreePageData {
    class MutableDirNode(val name: String, val pathKey: String) {
        val children = linkedMapOf<String, MutableDirNode>()
        val items = mutableListOf<MediaItem>()
        var archivePath: String? = null
        var sampleEntryName: String? = null
        fun countAllVideos(): Int = items.size + children.values.sumOf { it.countAllVideos() }
    }

    val root = MutableDirNode("", "")
    videos.distinctBy { it.id }.forEach { video ->
        val extracted = extractRelativeDirSegments(video)
        var cursor = root
        val pathBuilder = StringBuilder()
        extracted.segments.forEachIndexed { idx, segment ->
            if (pathBuilder.isNotEmpty()) pathBuilder.append('/')
            pathBuilder.append(segment)
            val key = pathBuilder.toString()
            cursor = cursor.children.getOrPut(segment) { MutableDirNode(segment, key) }
            if (extracted.archivePath != null && extracted.archiveStartIdx >= 0 && idx >= extracted.archiveStartIdx) {
                if (cursor.archivePath == null) {
                    cursor.archivePath = extracted.archivePath
                }
                if (cursor.sampleEntryName == null && extracted.sampleEntryName != null) {
                    cursor.sampleEntryName = extracted.sampleEntryName
                }
            }
        }
        cursor.items.add(video)
    }

    var target = root
    if (currentPath.isNotBlank()) {
        for (seg in currentPath.split('/').filter { it.isNotBlank() }) {
            target = target.children[seg] ?: return VideoTreePageData()
        }
    }

    val subFolders = target.children.values
        .sortedBy { it.name.lowercase() }
        .map { child ->
            VideoTreeFolderPageItem(
                pathKey = child.pathKey,
                name = child.name,
                subFolderCount = child.children.size,
                totalVideoCount = child.countAllVideos(),
                archivePath = child.archivePath,
                sampleEntryName = child.sampleEntryName
            )
        }
    val sortedVideos = target.items.sortedBy { it.title.lowercase() }
    return VideoTreePageData(subFolders = subFolders, videos = sortedVideos)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoListItem(
    video: MediaItem,
    uiState: UiState,
    isSelected: Boolean = false,
    isHighlighted: Boolean = false,
    onPlay: () -> Unit,
    onLongClick: () -> Unit = {},
    onPlayAsAudio: () -> Unit = {},
    onConvertToMp3: () -> Unit = {},
    onRename: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onToggleFavorite: () -> Unit,
    onResetProgress: () -> Unit,
    onHide: () -> Unit,
    onToggleVideoLock: () -> Unit = {},
    onDelete: () -> Unit,
    onDetails: () -> Unit,
    onSendToDownloadQueue: () -> Unit = {}
) {
    val kcColors = KCTheme.colors
    val isCloudItem = remember(video.id, video.filePath) {
        com.kclab.kcplayer.util.CloudAndBackupManager.isCloudMediaItem(video)
    }
    val isVideoLocked = video.id in uiState.lockedVideoIds
    var menuExpanded by remember { mutableStateOf(false) }

    val extBadge = remember(video.fileName, video.filePath) {
        val src = video.fileName.ifBlank { video.filePath }
        src.substringAfterLast('.', "").uppercase().take(4).takeIf { it.isNotBlank() && it.length <= 4 }
    }

    Surface(
        color = when {
            isSelected -> kcColors.card2
            isHighlighted -> kcColors.card
            else -> Color.Transparent
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onPlay,
                onLongClick = onLongClick
            )
            .testTag("video_card_${video.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 0.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(138.dp)
                    .height(80.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(kcColors.card),
                contentAlignment = Alignment.Center
            ) {
                if (isVideoLocked) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(kcColors.card2),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.Lock,
                            contentDescription = "Password Protected Video",
                            tint = kcColors.accent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                } else if (uiState.showThumbnails) {
                    val parsedUri = remember(video.uri) { Uri.parse(video.uri) }
                    val parsedMediaId = remember(video.id) { video.id.substringAfterLast("_").toLongOrNull() ?: 0L }
                    VideoThumbnail(
                        uri = parsedUri,
                        mediaId = parsedMediaId,
                        filePath = video.filePath,
                        customThumbnailUri = video.artworkUri,
                        lastModified = video.dateModified,
                        fileSize = video.sizeBytes,
                        isLocked = isVideoLocked
                    )
                } else {
                    Icon(
                        imageVector = AppIcons.VideoTab,
                        contentDescription = null,
                        tint = kcColors.muted.copy(alpha = 0.55f),
                        modifier = Modifier.size(26.dp)
                    )
                }

                if (uiState.showDurationBadge && video.durationMs > 0L) {
                    val formattedDuration = remember(video.durationMs) { formatTime(video.durationMs) }
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = Color.Black.copy(alpha = 0.78f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                    ) {
                        Text(
                            text = formattedDuration,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                        )
                    }
                }

                if (uiState.showContinueWatching && video.progressPercent > 0.05f && !video.isWatched) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color.White.copy(alpha = 0.24f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(video.progressPercent.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(kcColors.accent)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (uiState.showVideoName) {
                    Text(
                        text = video.title,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp,
                        color = if (isHighlighted) kcColors.accent else kcColors.text,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val formattedSize = rememberFileSize(video.sizeBytes)
                val metaLine = remember(
                    uiState.showResolutionBadge,
                    uiState.showFileSizeBadge,
                    video.resolution,
                    video.sizeBytes,
                    formattedSize,
                    extBadge
                ) {
                    buildList {
                        if (uiState.showResolutionBadge && video.resolution.isNotBlank()) {
                            add(video.resolution)
                        }
                        if (uiState.showFileSizeBadge && video.sizeBytes > 0L) {
                            add(formattedSize)
                        }
                        if (!extBadge.isNullOrBlank()) {
                            add(extBadge)
                        }
                    }.joinToString(" • ")
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (video.isFavorite) {
                        Icon(
                            imageVector = AppIcons.Favorite,
                            contentDescription = "Favorite",
                            tint = kcColors.accent,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    if (metaLine.isNotEmpty()) {
                        Text(
                            text = metaLine,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = kcColors.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (isCloudItem) {
                IconButton(
                    onClick = onSendToDownloadQueue,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.CloudDownload,
                        contentDescription = "Download from Cloud",
                        tint = kcColors.accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { menuExpanded = true }
                    .testTag("video_more_btn_${video.id}")
            ) {
                Icon(
                    AppIcons.MoreVert,
                    contentDescription = "More Options",
                    tint = kcColors.muted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }

    if (menuExpanded) {
        VideoItemActionsBottomSheet(
            video = video,
            isVideoLocked = isVideoLocked,
            onDismiss = { menuExpanded = false },
            onPlay = onPlay,
            onPlayAsAudio = onPlayAsAudio,
            onConvertToMp3 = onConvertToMp3,
            onRename = onRename,
            onAddToPlaylist = onAddToPlaylist,
            onToggleFavorite = onToggleFavorite,
            onDetails = onDetails,
            onResetProgress = onResetProgress,
            onHide = onHide,
            onToggleVideoLock = onToggleVideoLock,
            onDelete = onDelete,
            onSendToDownloadQueue = onSendToDownloadQueue
        )
    }
}
