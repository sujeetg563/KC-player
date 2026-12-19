package com.kclab.kcplayer.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.kclab.kcplayer.AudioSortOption
import com.kclab.kcplayer.AudioViewMode
import com.kclab.kcplayer.HomeSection
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.SubPage
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.ui.components.FolderBrandIcon
import com.kclab.kcplayer.ui.components.formatTime
import com.kclab.kcplayer.ui.tabs.MusicTabViewModel
import com.kclab.kcplayer.ui.tabs.rememberTabLazyGridState
import com.kclab.kcplayer.ui.tabs.rememberTabLazyListState
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCStrings
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.util.SystemPermissionHelper

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun MusicSection(
    audios: List<MediaItem>,
    allAudiosCount: Int = audios.size,
    showFilterTabsRow: Boolean = true,
    currentPlayingMediaId: String? = null,
    uiState: UiState,
    viewModel: KCPlayerViewModel,
    musicTabViewModel: MusicTabViewModel,
    selectedCategoryValue: String?,
    onSelectCategoryValue: (String?) -> Unit,
    selectedMediaIds: Set<String>,
    selectedFolderNames: Set<String>,
    subTab: AudioFilterSubTab,
    onSelectSubTab: (AudioFilterSubTab) -> Unit,
    viewMode: AudioViewMode,
    gridColumns: Int,
    onToggleViewMode: () -> Unit,
    onSelectGridColumns: (Int) -> Unit,
    sortOption: AudioSortOption,
    isScanning: Boolean = false,
    onSelectSortOption: (AudioSortOption) -> Unit,
    onPlayAudio: (MediaItem, List<MediaItem>) -> Unit,
    onPlayAll: (List<MediaItem>) -> Unit,
    onShuffleAll: (List<MediaItem>) -> Unit,
    onToggleFavorite: (MediaItem) -> Unit,
    onAddToPlaylist: (MediaItem) -> Unit = {},
    onRenameAudio: (MediaItem) -> Unit = {},
    onDeleteAudio: (MediaItem) -> Unit = {},
    hasAskedPermission: Boolean = true,
    onRequestPermission: () -> Unit,
    onRescan: () -> Unit,
    categoryArtworks: Map<String, String> = emptyMap(),
    onFetchCategoryArtwork: (String, String, Boolean) -> Unit = { _, _, _ -> }
) {
    val kcColors = KCTheme.colors
    val context = LocalContext.current
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var audioForMenu by remember { mutableStateOf<MediaItem?>(null) }

    val activeMusicFolderKey = remember(subTab, selectedCategoryValue) {
        if (selectedCategoryValue != null) "mfolder_${subTab.name}_$selectedCategoryValue"
        else "mtab_${subTab.name}"
    }
    val effectiveAudioViewMode = remember(uiState.perFolderViewModes, activeMusicFolderKey, viewMode) {
        when (uiState.perFolderViewModes[activeMusicFolderKey]) {
            "GRID" -> AudioViewMode.GRID
            "LIST" -> AudioViewMode.LIST
            else -> viewMode
        }
    }
    val isMusicLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val effectiveAudioGridCols = remember(uiState.perFolderGridColumns, activeMusicFolderKey, gridColumns, isMusicLandscape) {
        val base = uiState.perFolderGridColumns[activeMusicFolderKey] ?: gridColumns
        if (isMusicLandscape) maxOf(base, 4).coerceAtMost(5) else base.coerceIn(2, 5)
    }

    fun deriveGenre(item: MediaItem): String {
        val text = "${item.title} ${item.artist} ${item.album} ${item.folderName}".lowercase()
        return when {
            text.contains("rock") || text.contains("metal") || text.contains("guitar") -> "Rock"
            text.contains("pop") || text.contains("dance") || text.contains("hit") -> "Pop"
            text.contains("hip") || text.contains("rap") || text.contains("trap") || text.contains("beat") -> "Hip-Hop & Rap"
            text.contains("edm") || text.contains("electro") || text.contains("synth") || text.contains("club") -> "Electronic"
            text.contains("classic") || text.contains("piano") || text.contains("symphony") || text.contains("orchestra") -> "Classical"
            text.contains("lofi") || text.contains("chill") || text.contains("ambient") || text.contains("relax") -> "Chill & Lo-Fi"
            text.contains("ost") || text.contains("soundtrack") || text.contains("theme") || text.contains("score") -> "Soundtrack"
            text.contains("podcast") || text.contains("voice") || text.contains("record") -> "Voice & Podcast"
            text.contains("acoustic") || text.contains("folk") || text.contains("indie") -> "Indie & Acoustic"
            else -> "Pop & Local Hits"
        }
    }

    val baseSortedAudios = remember(audios, sortOption) {
        when (sortOption) {
            AudioSortOption.TITLE_ASC -> audios.sortedBy { it.title.lowercase() }
            AudioSortOption.TITLE_DESC -> audios.sortedByDescending { it.title.lowercase() }
            AudioSortOption.ARTIST_ASC -> audios.sortedBy { it.artist.lowercase() }
            AudioSortOption.ARTIST_DESC -> audios.sortedByDescending { it.artist.lowercase() }
            AudioSortOption.ALBUM_ASC -> audios.sortedBy { it.album.lowercase() }
            AudioSortOption.ALBUM_DESC -> audios.sortedByDescending { it.album.lowercase() }
            AudioSortOption.DURATION_DESC -> audios.sortedByDescending { it.durationMs }
            AudioSortOption.DURATION_ASC -> audios.sortedBy { it.durationMs }
            AudioSortOption.DATE_DESC -> audios.sortedByDescending { it.dateAdded }
            AudioSortOption.DATE_ASC -> audios.sortedBy { it.dateAdded }
        }
    }

    val sortedAudios = remember(baseSortedAudios, subTab, selectedCategoryValue) {
        val list = if (selectedCategoryValue == null) {
            baseSortedAudios
        } else {
            when (subTab) {
                AudioFilterSubTab.FOLDERS -> baseSortedAudios.filter {
                    it.folderName.ifBlank { "Internal Storage" }.equals(selectedCategoryValue, ignoreCase = true)
                }
                AudioFilterSubTab.ARTISTS -> baseSortedAudios.filter {
                    it.artist.ifBlank { "Unknown Artist" }.equals(selectedCategoryValue, ignoreCase = true)
                }
                AudioFilterSubTab.ALBUMS -> baseSortedAudios.filter {
                    it.album.ifBlank { "Unknown Album" }.equals(selectedCategoryValue, ignoreCase = true)
                }
                AudioFilterSubTab.GENRES -> baseSortedAudios.filter {
                    deriveGenre(it).equals(selectedCategoryValue, ignoreCase = true)
                }
                else -> baseSortedAudios
            }
        }
        list.distinctBy { it.uri }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = KCSpacing.ScreenHorizontal)
    ) {
        if (showFilterTabsRow) {
            LibraryFilterTabsRow(
                tabs = AudioFilterSubTab.entries,
                selectedTab = subTab,
                labelFor = { tab -> if (tab == AudioFilterSubTab.ALL) "Tracks ($allAudiosCount)" else tab.label },
                testTagFor = { tab -> "music_chip_${tab.name.lowercase()}" },
                onSelectTab = { tab ->
                    onSelectCategoryValue(null)
                    onSelectSubTab(tab)
                }
            )
        }

        if (selectedCategoryValue != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = KCShapes.Pill,
                    color = kcColors.card2,
                    modifier = Modifier
                        .clip(KCShapes.Pill)
                        .clickable { onSelectCategoryValue(null) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            AppIcons.Close,
                            contentDescription = "Exit ${subTab.label}",
                            tint = kcColors.text,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${subTab.label}: $selectedCategoryValue (${sortedAudios.size})",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.2).sp,
                            color = kcColors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
        }

        val musicToolbarContent: @Composable () -> Unit = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = KCShapes.Pill,
                        color = kcColors.card2,
                        modifier = Modifier
                            .clip(KCShapes.Pill)
                            .clickable(enabled = sortedAudios.isNotEmpty()) { onPlayAll(sortedAudios) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(AppIcons.PlayArrow, contentDescription = null, tint = kcColors.text, modifier = Modifier.size(14.dp))
                            Text(KCStrings.current.playAll, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = kcColors.text)
                        }
                    }

                    Surface(
                        shape = KCShapes.Pill,
                        color = kcColors.card2,
                        modifier = Modifier
                            .clip(KCShapes.Pill)
                            .clickable(enabled = sortedAudios.isNotEmpty()) { onShuffleAll(sortedAudios) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(AppIcons.Shuffle, contentDescription = null, tint = kcColors.text, modifier = Modifier.size(14.dp))
                            Text(KCStrings.current.shuffle, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = kcColors.text)
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = {
                            viewModel.togglePerFolderViewMode(activeMusicFolderKey, effectiveAudioViewMode == AudioViewMode.GRID)
                        },
                        modifier = Modifier.size(40.dp).testTag("audio_view_mode_toggle")
                    ) {
                        Icon(
                            imageVector = if (effectiveAudioViewMode == AudioViewMode.GRID) AppIcons.ViewList else AppIcons.GridView,
                            contentDescription = "Toggle Grid/List View",
                            tint = kcColors.text,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    if (effectiveAudioViewMode == AudioViewMode.GRID) {
                        var columnsMenuExpanded by remember { mutableStateOf(false) }
                        Box {
                            Surface(
                                shape = KCShapes.Pill,
                                color = kcColors.card2,
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(KCShapes.Pill)
                                    .clickable { columnsMenuExpanded = true }
                                    .testTag("audio_columns_button")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${effectiveAudioGridCols}×",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = kcColors.text
                                    )
                                }
                            }
                            if (columnsMenuExpanded) {
                                com.kclab.kcplayer.ui.components.IosActionSheet(
                                    onDismissRequest = { columnsMenuExpanded = false },
                                    title = "Grid Columns",
                                    actions = listOf(2, 3, 4, 5).map { cols ->
                                        val colIcon = when (cols) {
                                            2 -> AppIcons.ViewList
                                            3 -> AppIcons.GridView
                                            4 -> AppIcons.GridViewFill
                                            else -> AppIcons.MoreTab
                                        }
                                        com.kclab.kcplayer.ui.components.IosSheetAction(
                                            label = "$cols Columns",
                                            icon = colIcon,
                                            isSelected = effectiveAudioGridCols == cols,
                                            onClick = {
                                                viewModel.setPerFolderGridColumns(activeMusicFolderKey, cols)
                                                onSelectGridColumns(cols)
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { sortMenuExpanded = true },
                            modifier = Modifier.size(40.dp).testTag("audio_sort_button")
                        ) {
                            Icon(
                                AppIcons.Sort,
                                contentDescription = "Sort",
                                tint = kcColors.text,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        if (sortMenuExpanded) {
                            com.kclab.kcplayer.ui.components.IosActionSheet(
                                onDismissRequest = { sortMenuExpanded = false },
                                title = "Sort Music",
                                actions = AudioSortOption.values().map { option ->
                                    val sortIcon = when (option) {
                                        AudioSortOption.TITLE_ASC -> AppIcons.MusicNote
                                        AudioSortOption.TITLE_DESC -> AppIcons.SwapVert
                                        AudioSortOption.ARTIST_ASC -> AppIcons.Person
                                        AudioSortOption.ARTIST_DESC -> AppIcons.Mic
                                        AudioSortOption.ALBUM_ASC -> AppIcons.Album
                                        AudioSortOption.ALBUM_DESC -> AppIcons.LibraryMusic
                                        AudioSortOption.DURATION_DESC -> AppIcons.Timer
                                        AudioSortOption.DURATION_ASC -> AppIcons.Speed
                                        AudioSortOption.DATE_DESC -> AppIcons.History
                                        AudioSortOption.DATE_ASC -> AppIcons.ArrowUpward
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

        if (baseSortedAudios.isEmpty()) {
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
            val hasAllFilesAccess = SystemPermissionHelper.hasDefaultFileAccess(context)
            val emptyTitle = when (subTab) {
                AudioFilterSubTab.FAVORITES -> "No music in Favourite"
                else -> "No music found on your device."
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
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
                                    .background(kcColors.accent.copy(alpha = if (kcColors.isLight) 0.10f else 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (subTab == AudioFilterSubTab.FAVORITES) AppIcons.FavoriteBorder else AppIcons.MusicNote,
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
                                text = "Swipe down to scan your audio library",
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

        if ((subTab == AudioFilterSubTab.FOLDERS || subTab == AudioFilterSubTab.ARTISTS || subTab == AudioFilterSubTab.ALBUMS || subTab == AudioFilterSubTab.GENRES) && selectedCategoryValue == null) {
            val groupedMap = remember(baseSortedAudios, subTab) {
                when (subTab) {
                    AudioFilterSubTab.FOLDERS -> baseSortedAudios.groupBy { it.folderName.ifBlank { "Internal Storage" } }
                    AudioFilterSubTab.ARTISTS -> baseSortedAudios.groupBy { it.artist.ifBlank { "Unknown Artist" } }
                    AudioFilterSubTab.ALBUMS -> baseSortedAudios.groupBy { it.album.ifBlank { "Unknown Album" } }
                    AudioFilterSubTab.GENRES -> baseSortedAudios.groupBy { deriveGenre(it) }
                    else -> emptyMap()
                }
            }
            val groupEntries = remember(groupedMap) { groupedMap.entries.sortedBy { it.key.lowercase() } }

            val musicScreenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
            val musicCategoryCols = when {
                musicScreenW >= 840 -> 5
                isMusicLandscape || musicScreenW >= 600 -> 4
                musicScreenW < 380 -> 2
                subTab == AudioFilterSubTab.FOLDERS -> uiState.folderGridColumns.coerceIn(2, 4)
                else -> effectiveAudioGridCols.coerceIn(2, 4)
            }

            PullToRefreshBox(
                isRefreshing = isScanning,
                onRefresh = onRescan,
                modifier = Modifier.fillMaxSize()
            ) {
                if (subTab == AudioFilterSubTab.FOLDERS && effectiveAudioViewMode == AudioViewMode.LIST) {
                    val catListState = rememberTabLazyListState(
                        key = "m_cat_${subTab.name}_list",
                        itemCount = groupEntries.size,
                        getSaved = { musicTabViewModel.getScrollPosition(it) },
                        onSave = { k, i, o -> musicTabViewModel.saveScrollPosition(k, i, o) }
                    )
                    LazyColumn(
                        state = catListState,
                        modifier = Modifier.fillMaxSize().testTag("music_category_list"),
                        contentPadding = PaddingValues(bottom = KCSpacing.BottomNavClearance),
                        verticalArrangement = Arrangement.spacedBy(KCSpacing.ItemGap)
                    ) {
                        item(contentType = "music_toolbar") {
                            musicToolbarContent()
                        }
                        items(groupEntries, key = { "cat_list_${subTab.name}_${it.key}" }, contentType = { "music_folder_list_card" }) { (groupName, tracks) ->
                            val isSelected = selectedFolderNames.contains(groupName)
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.surface
                                ),
                                border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                                shape = KCShapes.Card,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KCShapes.Card)
                                    .combinedClickable(
                                        onClick = {
                                            if (selectedFolderNames.isNotEmpty()) {
                                                musicTabViewModel.toggleFolderSelection(groupName)
                                            } else {
                                                onSelectCategoryValue(groupName)
                                            }
                                        },
                                        onLongClick = { musicTabViewModel.toggleFolderSelection(groupName) }
                                    )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp, horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Start
                                ) {
                                    val musicArchivePath = remember(groupName, tracks) {
                                        val first = tracks.firstOrNull()
                                        if (first != null && com.kclab.kcplayer.player.ZipMediaStreamServer.isZipMediaUri(first.uri)) {
                                            com.kclab.kcplayer.player.ZipMediaStreamServer.extractZipFilePath(first.uri)
                                        } else null
                                    }
                                    val isMusicArchiveFolder = musicArchivePath != null ||
                                        groupName.endsWith(".zip", ignoreCase = true) ||
                                        groupName.endsWith(".rar", ignoreCase = true) ||
                                        groupName.endsWith(".7z", ignoreCase = true)
                                    if (isMusicArchiveFolder) {
                                        com.kclab.kcplayer.ui.components.ZipArchiveThumbnail(
                                            archiveFilePath = musicArchivePath,
                                            archiveName = groupName,
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(KCShapes.Thumbnail)
                                        )
                                    } else {
                                        FolderBrandIcon(
                                            folderName = groupName,
                                            size = 38.dp
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.Start
                                    ) {
                                        Text(
                                            text = groupName,
                                            color = kcColors.text,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                            letterSpacing = (-0.25).sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Start
                                        )
                                        Text(
                                            text = "${tracks.size} songs",
                                            fontSize = 11.sp,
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
                } else {
                    val catGridState = rememberTabLazyGridState(
                        key = "m_cat_${subTab.name}_grid",
                        itemCount = groupEntries.size,
                        getSaved = { musicTabViewModel.getScrollPosition(it) },
                        onSave = { k, i, o -> musicTabViewModel.saveScrollPosition(k, i, o) }
                    )
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(musicCategoryCols),
                        state = catGridState,
                        modifier = Modifier.fillMaxSize().testTag("music_category_grid"),
                        contentPadding = PaddingValues(bottom = KCSpacing.BottomNavClearance),
                        horizontalArrangement = Arrangement.spacedBy(KCSpacing.ItemGap),
                        verticalArrangement = Arrangement.spacedBy(KCSpacing.ItemGap)
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }, contentType = "music_toolbar") {
                            musicToolbarContent()
                        }
                        items(groupEntries, key = { "cat_${subTab.name}_${it.key}" }, contentType = { "music_group_grid_card" }) { (groupName, tracks) ->
                            val embeddedTrackArt = remember(tracks) {
                                tracks.firstOrNull { it.artworkUri.isNotBlank() }?.artworkUri
                            }
                            val catKey = "${subTab.name}_$groupName"
                            val resolvedArtwork = embeddedTrackArt ?: categoryArtworks[catKey]

                            LaunchedEffect(catKey, embeddedTrackArt) {
                                if (embeddedTrackArt.isNullOrBlank() && subTab != AudioFilterSubTab.FOLDERS) {
                                    onFetchCategoryArtwork(
                                        catKey,
                                        groupName,
                                        subTab == AudioFilterSubTab.ARTISTS
                                    )
                                }
                            }

                            val fallbackIcon = when (subTab) {
                                AudioFilterSubTab.FOLDERS -> AppIcons.Folder
                                AudioFilterSubTab.ARTISTS -> AppIcons.Person
                                AudioFilterSubTab.ALBUMS -> AppIcons.Album
                                else -> AppIcons.LibraryMusic
                            }
                            val artShape = if (subTab == AudioFilterSubTab.ARTISTS) KCShapes.Circle else KCShapes.Thumbnail
                            val isFolderSelected = subTab == AudioFilterSubTab.FOLDERS && selectedFolderNames.contains(groupName)

                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isFolderSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.surface
                                ),
                                border = if (isFolderSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                                shape = KCShapes.Card,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KCShapes.Card)
                                    .combinedClickable(
                                        onClick = {
                                            if (subTab == AudioFilterSubTab.FOLDERS && selectedFolderNames.isNotEmpty()) {
                                                musicTabViewModel.toggleFolderSelection(groupName)
                                            } else {
                                                onSelectCategoryValue(groupName)
                                            }
                                        },
                                        onLongClick = {
                                            if (subTab == AudioFilterSubTab.FOLDERS) {
                                                musicTabViewModel.toggleFolderSelection(groupName)
                                            }
                                        }
                                    )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    if (subTab == AudioFilterSubTab.FOLDERS) {
                                        val musicGridArchivePath = remember(groupName, tracks) {
                                            val first = tracks.firstOrNull()
                                            if (first != null && com.kclab.kcplayer.player.ZipMediaStreamServer.isZipMediaUri(first.uri)) {
                                                com.kclab.kcplayer.player.ZipMediaStreamServer.extractZipFilePath(first.uri)
                                            } else null
                                        }
                                        val isMusicGridArchive = musicGridArchivePath != null ||
                                            groupName.endsWith(".zip", ignoreCase = true) ||
                                            groupName.endsWith(".rar", ignoreCase = true) ||
                                            groupName.endsWith(".7z", ignoreCase = true)
                                        val folderGridIconSize = if (musicCategoryCols >= 4) 34.dp else 40.dp
                                        if (isMusicGridArchive) {
                                            com.kclab.kcplayer.ui.components.ZipArchiveThumbnail(
                                                archiveFilePath = musicGridArchivePath,
                                                archiveName = groupName,
                                                modifier = Modifier
                                                    .size(folderGridIconSize)
                                                    .clip(KCShapes.Thumbnail)
                                            )
                                        } else {
                                            FolderBrandIcon(
                                                folderName = groupName,
                                                size = folderGridIconSize
                                            )
                                        }
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(artShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (!resolvedArtwork.isNullOrBlank()) {
                                                val artCtx = LocalContext.current
                                                val artReq = remember(resolvedArtwork) {
                                                    ImageRequest.Builder(artCtx)
                                                        .data(Uri.parse(resolvedArtwork))
                                                        .size(240, 240)
                                                        .crossfade(false)
                                                        .build()
                                                }
                                                Icon(
                                                    imageVector = fallbackIcon,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                                AsyncImage(
                                                    model = artReq,
                                                    contentDescription = groupName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = fallbackIcon,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = groupName,
                                        color = kcColors.text,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = if (musicCategoryCols >= 4) 12.sp else 13.5.sp,
                                        letterSpacing = (-0.25).sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = "${tracks.size} songs",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
            return
        }

        val musicScrollScopeKey = "${subTab.name}_${selectedCategoryValue ?: "root"}"
        val musicGridState = rememberTabLazyGridState(
            key = "m_tracks_${musicScrollScopeKey}_grid",
            itemCount = sortedAudios.size,
            getSaved = { musicTabViewModel.getScrollPosition(it) },
            onSave = { k, i, o -> musicTabViewModel.saveScrollPosition(k, i, o) }
        )
        val musicListState = rememberTabLazyListState(
            key = "m_tracks_${musicScrollScopeKey}_list",
            itemCount = sortedAudios.size,
            getSaved = { musicTabViewModel.getScrollPosition(it) },
            onSave = { k, i, o -> musicTabViewModel.saveScrollPosition(k, i, o) }
        )
        PullToRefreshBox(
            isRefreshing = isScanning,
            onRefresh = onRescan,
            modifier = Modifier.fillMaxSize()
        ) {
            if (effectiveAudioViewMode == AudioViewMode.GRID) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(effectiveAudioGridCols.coerceIn(1, 5)),
                    state = musicGridState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("music_grid_view"),
                    contentPadding = PaddingValues(bottom = KCSpacing.BottomNavClearance),
                    horizontalArrangement = Arrangement.spacedBy(KCSpacing.ItemGap),
                    verticalArrangement = Arrangement.spacedBy(KCSpacing.ItemGap)
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }, contentType = "music_toolbar") {
                        musicToolbarContent()
                    }
                    items(sortedAudios, key = { it.uri }, contentType = { "media_item" }) { audio ->
                        val isSelected = selectedMediaIds.contains(audio.id)
                        SongGridItem(
                            audio = audio,
                            showMusicName = uiState.showMusicName,
                            showThumbnails = uiState.showThumbnails,
                            showDurationBadge = uiState.showDurationBadge,
                            showFormatBadge = uiState.showVideoFormat,
                            isSelected = isSelected,
                            columns = effectiveAudioGridCols,
                            onPlay = {
                                if (selectedMediaIds.isNotEmpty()) {
                                    musicTabViewModel.toggleMediaSelection(audio.id)
                                } else {
                                    onPlayAudio(audio, sortedAudios)
                                }
                            },
                            onLongClick = { musicTabViewModel.toggleMediaSelection(audio.id) },
                            onToggleFavorite = { onToggleFavorite(audio) },
                            onMoreClick = { audioForMenu = audio },
                            onSendToDownloadQueue = { viewModel.sendCloudItemToDownloadQueue(audio) }
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = musicListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("music_list_view"),
                    contentPadding = PaddingValues(bottom = KCSpacing.BottomNavClearance),
                    verticalArrangement = Arrangement.spacedBy(KCSpacing.ItemGap)
                ) {
                    item(contentType = "music_toolbar") {
                        musicToolbarContent()
                    }
                    items(sortedAudios, key = { it.uri }, contentType = { "media_item" }) { audio ->
                        val isSelected = selectedMediaIds.contains(audio.id)
                        val isActiveTrack = currentPlayingMediaId != null && (currentPlayingMediaId == audio.id || currentPlayingMediaId.endsWith(audio.id))
                        SongListItem(
                            audio = audio,
                            showMusicName = uiState.showMusicName,
                            showThumbnails = uiState.showThumbnails,
                            showDurationBadge = uiState.showDurationBadge,
                            showFormatBadge = uiState.showVideoFormat,
                            showFileSizeBadge = uiState.showFileSizeBadge,
                            isSelected = isSelected,
                            isPlaying = isActiveTrack,
                            onPlay = {
                                if (selectedMediaIds.isNotEmpty()) {
                                    musicTabViewModel.toggleMediaSelection(audio.id)
                                } else {
                                    onPlayAudio(audio, sortedAudios)
                                }
                            },
                            onLongClick = { musicTabViewModel.toggleMediaSelection(audio.id) },
                            onToggleFavorite = { onToggleFavorite(audio) },
                            onMoreClick = { audioForMenu = audio },
                            onSendToDownloadQueue = { viewModel.sendCloudItemToDownloadQueue(audio) }
                        )
                    }
                }
            }
        }
    }

    audioForMenu?.let { song ->
        MusicItemActionsBottomSheet(
            audio = song,
            onDismiss = { audioForMenu = null },
            onPlay = { onPlayAudio(song, sortedAudios) },
            onAddToPlaylist = { onAddToPlaylist(song) },
            onEqualizer = { viewModel.navigateToSubPage(SubPage.EQUALIZER) },
            onSleepTimer = { viewModel.navigateToSubPage(SubPage.SETTINGS_AUDIO_OUTPUT) },
            onEditTags = { viewModel.openAudioTagEditor(song) },
            onRename = { onRenameAudio(song) },
            onToggleFavorite = { onToggleFavorite(song) },
            onShare = {
                SystemPermissionHelper.shareMediaFile(
                    context = context,
                    rawUri = song.uri,
                    filePath = song.filePath,
                    title = song.title,
                    mimeType = song.mimeType.ifBlank { "audio/*" }
                )
            },
            onDetails = { viewModel.setVideoInfoDialogVisible(song) },
            onSettings = { viewModel.setSection(HomeSection.SETTINGS) },
            onDelete = { onDeleteAudio(song) },
            onSendToDownloadQueue = { viewModel.sendCloudItemToDownloadQueue(song) }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongGridItem(
    audio: MediaItem,
    showMusicName: Boolean = true,
    showThumbnails: Boolean = true,
    showDurationBadge: Boolean = true,
    showFormatBadge: Boolean = true,
    isSelected: Boolean = false,
    columns: Int,
    onPlay: () -> Unit,
    onLongClick: () -> Unit = {},
    onToggleFavorite: () -> Unit,
    onMoreClick: () -> Unit = {},
    onSendToDownloadQueue: () -> Unit = {}
) {
    val kcColors = KCTheme.colors
    val isCloudItem = remember(audio.id, audio.filePath) {
        com.kclab.kcplayer.util.CloudAndBackupManager.isCloudMediaItem(audio)
    }
    Surface(
        color = if (isSelected) kcColors.card2 else kcColors.card,
        shape = KCShapes.Card,
        modifier = Modifier
            .fillMaxWidth()
            .clip(KCShapes.Card)
            .combinedClickable(
                onClick = onPlay,
                onLongClick = onLongClick
            )
            .testTag("song_grid_item_${audio.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(KCShapes.Thumbnail)
                    .background(kcColors.card2),
                contentAlignment = Alignment.Center
            ) {
                if (!showThumbnails) {
                    Icon(
                        imageVector = AppIcons.MusicNote,
                        contentDescription = "Music Track",
                        tint = kcColors.muted.copy(alpha = 0.5f),
                        modifier = Modifier.size(28.dp)
                    )
                } else if (audio.artworkUri.isNotBlank()) {
                    val artContext = LocalContext.current
                    val artRequest = remember(audio.artworkUri) {
                        ImageRequest.Builder(artContext)
                            .data(Uri.parse(audio.artworkUri))
                            .size(256, 256)
                            .crossfade(false)
                            .build()
                    }
                    Icon(
                        imageVector = AppIcons.MusicNote,
                        contentDescription = "Music Track",
                        tint = kcColors.muted.copy(alpha = 0.5f),
                        modifier = Modifier.size(28.dp)
                    )
                    AsyncImage(
                        model = artRequest,
                        contentDescription = "Album Artwork",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = AppIcons.MusicNote,
                        contentDescription = "Music Track",
                        tint = kcColors.muted.copy(alpha = 0.5f),
                        modifier = Modifier.size(28.dp)
                    )
                }

                if (isCloudItem) {
                    Surface(
                        shape = KCShapes.Pill,
                        color = kcColors.accent.copy(alpha = 0.88f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = "Cloud",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                if (showDurationBadge) {
                    val formattedDuration = remember(audio.durationMs) { formatTime(audio.durationMs) }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(28.dp)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
                    )
                    Text(
                        text = formattedDuration,
                        fontSize = if (columns >= 4) 8.sp else 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(7.dp))

            if (showMusicName) {
                Text(
                    text = audio.title,
                    fontSize = if (columns >= 4) 11.sp else 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp,
                    color = kcColors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = audio.artist.ifBlank { "Unknown Artist" },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = kcColors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isCloudItem) {
                    IconButton(
                        onClick = onSendToDownloadQueue,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.CloudDownload,
                            contentDescription = "Download from Cloud",
                            tint = kcColors.accent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.MoreVert,
                        contentDescription = "Song Options",
                        tint = kcColors.muted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongListItem(
    audio: MediaItem,
    showMusicName: Boolean = true,
    showThumbnails: Boolean = true,
    showDurationBadge: Boolean = true,
    showFormatBadge: Boolean = true,
    showFileSizeBadge: Boolean = true,
    isSelected: Boolean = false,
    isPlaying: Boolean = false,
    onPlay: () -> Unit,
    onLongClick: () -> Unit = {},
    onToggleFavorite: () -> Unit,
    onMoreClick: () -> Unit = {},
    onSendToDownloadQueue: () -> Unit = {}
) {
    val kcColors = KCTheme.colors
    val isCloudItem = remember(audio.id, audio.filePath) {
        com.kclab.kcplayer.util.CloudAndBackupManager.isCloudMediaItem(audio)
    }
    Surface(
        color = when {
            isSelected -> kcColors.card2
            isPlaying -> kcColors.card
            else -> Color.Transparent
        },
        shape = KCShapes.Card,
        modifier = Modifier
            .fillMaxWidth()
            .clip(KCShapes.Card)
            .combinedClickable(
                onClick = onPlay,
                onLongClick = onLongClick
            )
            .testTag("song_item_${audio.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(KCShapes.Thumbnail)
                    .background(kcColors.card),
                contentAlignment = Alignment.Center
            ) {
                if (!showThumbnails) {
                    Icon(
                        imageVector = AppIcons.MusicNote,
                        contentDescription = "Music Track",
                        tint = kcColors.muted.copy(alpha = 0.55f),
                        modifier = Modifier.size(22.dp)
                    )
                } else if (audio.artworkUri.isNotBlank()) {
                    val artContext = LocalContext.current
                    val artRequest = remember(audio.artworkUri) {
                        ImageRequest.Builder(artContext)
                            .data(Uri.parse(audio.artworkUri))
                            .size(160, 160)
                            .crossfade(false)
                            .build()
                    }
                    Icon(
                        imageVector = AppIcons.MusicNote,
                        contentDescription = "Music Track",
                        tint = kcColors.muted.copy(alpha = 0.55f),
                        modifier = Modifier.size(22.dp)
                    )
                    AsyncImage(
                        model = artRequest,
                        contentDescription = "Album Artwork",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = AppIcons.MusicNote,
                        contentDescription = "Music Track",
                        tint = kcColors.muted.copy(alpha = 0.55f),
                        modifier = Modifier.size(22.dp)
                    )
                }

                if (isPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.42f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.PlayArrow,
                            contentDescription = "Now Playing",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                if (showMusicName) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = audio.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.25).sp,
                            color = if (isPlaying) kcColors.accent else kcColors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isCloudItem) {
                            Surface(
                                shape = KCShapes.Pill,
                                color = kcColors.accent.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "Cloud",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = kcColors.accent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                val subtitleLine = remember(audio.artist, audio.durationMs, audio.format, showDurationBadge, showFormatBadge) {
                    buildList {
                        add(audio.artist.ifBlank { "Unknown Artist" })
                        if (showDurationBadge) add(formatTime(audio.durationMs))
                        if (showFormatBadge && audio.format.isNotBlank()) add(audio.format)
                    }.joinToString(" • ")
                }
                Text(
                    text = subtitleLine,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = kcColors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = if (audio.isFavorite) AppIcons.Favorite else AppIcons.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (audio.isFavorite) kcColors.text else kcColors.muted,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = AppIcons.MoreVert,
                    contentDescription = "More Options",
                    tint = kcColors.muted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun MusicItemActionsBottomSheet(
    audio: MediaItem,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onEqualizer: () -> Unit = {},
    onSleepTimer: () -> Unit = {},
    onEditTags: () -> Unit,
    onRename: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    onDetails: () -> Unit,
    onSettings: () -> Unit = {},
    onDelete: () -> Unit,
    onSendToDownloadQueue: () -> Unit = {}
) {
    val isCloudItem = remember(audio.id, audio.filePath) {
        com.kclab.kcplayer.util.CloudAndBackupManager.isCloudMediaItem(audio)
    }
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
        add(com.kclab.kcplayer.ui.components.IosSheetAction(label = "Add to Playlist", icon = AppIcons.PlaylistAdd, onClick = onAddToPlaylist))
        add(com.kclab.kcplayer.ui.components.IosSheetAction(label = "Equalizer", icon = AppIcons.Equalizer, onClick = onEqualizer))
        add(com.kclab.kcplayer.ui.components.IosSheetAction(label = "Sleep Timer", icon = AppIcons.Timer, onClick = onSleepTimer))
        add(com.kclab.kcplayer.ui.components.IosSheetAction(label = "Share", icon = AppIcons.Share, onClick = onShare))
        add(com.kclab.kcplayer.ui.components.IosSheetAction(label = "Details", icon = AppIcons.Info, onClick = onDetails))
        add(com.kclab.kcplayer.ui.components.IosSheetAction(label = "Settings", icon = AppIcons.Settings, onClick = onSettings))
        add(
            com.kclab.kcplayer.ui.components.IosSheetAction(
                label = if (audio.isFavorite) "Remove Favorite" else "Favorite",
                icon = if (audio.isFavorite) AppIcons.Favorite else AppIcons.FavoriteBorder,
                onClick = onToggleFavorite
            )
        )
        add(com.kclab.kcplayer.ui.components.IosSheetAction(label = "Edit Tags & Cover", icon = AppIcons.Palette, onClick = onEditTags))
        add(com.kclab.kcplayer.ui.components.IosSheetAction(label = "Rename", icon = AppIcons.Edit, onClick = onRename))
        add(com.kclab.kcplayer.ui.components.IosSheetAction(label = "Delete", icon = AppIcons.Delete, isDestructive = true, onClick = onDelete))
    }

    com.kclab.kcplayer.ui.components.IosActionSheet(
        onDismissRequest = onDismiss,
        title = audio.title,
        subtitle = "${audio.artist.ifBlank { "Unknown Artist" }} • ${audio.folderName}",
        actions = actions
    )
}

@Composable
internal fun AddToPlaylistDialog(
    media: MediaItem,
    selectedCount: Int = 1,
    playlists: List<com.kclab.kcplayer.UserPlaylist>,
    onDismiss: () -> Unit,
    onSelectMoreFromList: (() -> Unit)? = null,
    onSelectPlaylist: (String) -> Unit,
    onCreateAndAdd: (String) -> Unit
) {
    val colors = KCTheme.colors
    var newName by remember { mutableStateOf("") }

    com.kclab.kcplayer.ui.components.IosAlertSheet(
        onDismissRequest = onDismiss,
        scrollable = false,
        title = {
            Text(
                if (selectedCount > 1) "Add $selectedCount Items to Playlist" else "Add to Playlist",
                color = colors.text,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                letterSpacing = (-0.3).sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedCount > 1) "$selectedCount items selected from list" else media.title,
                        color = colors.muted,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (onSelectMoreFromList != null && selectedCount == 1) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = KCShapes.Pill,
                            color = colors.accent.copy(alpha = 0.14f),
                            modifier = Modifier
                                .clip(KCShapes.Pill)
                                .clickable { onSelectMoreFromList() }
                                .testTag("select_more_for_playlist_button")
                        ) {
                            Text(
                                text = "Select Multiple",
                                color = colors.accent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                if (playlists.isNotEmpty()) {
                    com.kclab.kcplayer.ui.components.IosGroupedCard(containerColor = colors.card2) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                        ) {
                            items(playlists.size, key = { playlists[it].id }) { idx ->
                                val pl = playlists[idx]
                                val alreadyIn = selectedCount == 1 && pl.mediaIds.contains(media.id)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectPlaylist(pl.id) }
                                        .padding(horizontal = 16.dp, vertical = 13.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(pl.name, color = colors.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = (-0.2).sp)
                                    Text(
                                        text = if (alreadyIn) "Added" else "${pl.mediaIds.size} items",
                                        color = if (alreadyIn) colors.text else colors.muted,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (alreadyIn) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }
                                if (idx < playlists.lastIndex) {
                                    com.kclab.kcplayer.ui.components.IosInsetDivider(startIndent = 16.dp)
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Or Create New Playlist") },
                    singleLine = true,
                    shape = KCShapes.TextField,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = newName.trim()
                    if (trimmed.isNotBlank()) onCreateAndAdd(trimmed)
                },
                enabled = newName.isNotBlank(),
                shape = KCShapes.Pill,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
            ) {
                Text("Create & Add", color = colors.onAccent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.muted)
            }
        }
    )
}
