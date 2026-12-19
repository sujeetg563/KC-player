package com.kclab.kcplayer.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.kclab.kcplayer.AudioSortOption
import com.kclab.kcplayer.HomeSection
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.SubPage
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.VideoSortOption
import com.kclab.kcplayer.VideoViewMode
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.data.model.MediaType
import com.kclab.kcplayer.player.PlaybackState
import com.kclab.kcplayer.ui.tabs.HomeTabCoordinatorViewModel
import com.kclab.kcplayer.ui.tabs.HomeTabKey
import com.kclab.kcplayer.ui.tabs.MusicTabViewModel
import com.kclab.kcplayer.ui.tabs.SettingsTabViewModel
import com.kclab.kcplayer.ui.tabs.ToolsTabViewModel
import com.kclab.kcplayer.ui.tabs.VideoTabViewModel
import com.kclab.kcplayer.ui.tabs.rememberTabLazyListState
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCStrings
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.ui.theme.kcTopWashBackground
import com.kclab.kcplayer.util.SystemPermissionHelper
import kotlinx.coroutines.flow.distinctUntilChanged

internal enum class VideoFilterSubTab(val label: String) {
    ALL("Videos"),
    FOLDERS("Folders"),
    TREE_VIEW("Tree View"),
    FAVORITES("Favorites"),
    HISTORY("History"),
    PLAYLISTS("Playlists")
}

internal enum class AudioFilterSubTab(val label: String) {
    ALL("Tracks"),
    FOLDERS("Folders"),
    FAVORITES("Favorites"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    GENRES("Genres")
}

@Composable
internal fun <T> LibraryFilterTabsRow(
    tabs: List<T>,
    selectedTab: T,
    labelFor: (T) -> String,
    testTagFor: (T) -> String,
    onSelectTab: (T) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: androidx.compose.ui.unit.Dp = 0.dp
) {
    val kcColors = KCTheme.colors
    val tabShape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = horizontalPadding, end = horizontalPadding, top = 4.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEach { tab ->
            val selected = selectedTab == tab
            Surface(
                shape = tabShape,
                color = if (selected) kcColors.accent else kcColors.card,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) kcColors.accent else kcColors.border
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(tabShape)
                    .clickable { onSelectTab(tab) }
                    .testTag(testTagFor(tab))
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelFor(tab),
                        color = if (selected) kcColors.onAccent else kcColors.text,
                        fontSize = 13.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    playbackTransport: com.kclab.kcplayer.player.PlaybackTransportState,
    videos: List<MediaItem>,
    favoriteVideos: List<MediaItem>,
    continueWatchingVideos: List<MediaItem>,
    audios: List<MediaItem>,
    favoriteAudios: List<MediaItem>,
    videoHistory: List<MediaItem> = emptyList(),
    tabCoordinator: HomeTabCoordinatorViewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
    videoTabViewModel: VideoTabViewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
    musicTabViewModel: MusicTabViewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
    toolsTabViewModel: ToolsTabViewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
    settingsTabViewModel: SettingsTabViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
) {
    val context = LocalContext.current
    val activeTab by tabCoordinator.currentTab.collectAsState()
    val videoTabState by videoTabViewModel.state.collectAsState()
    val musicTabState by musicTabViewModel.state.collectAsState()
    val toolsTabState by toolsTabViewModel.state.collectAsState()
    val settingsTabState by settingsTabViewModel.state.collectAsState()

    val pagerState = rememberPagerState(
        initialPage = activeTab.pageIndex,
        pageCount = { HomeTabKey.entriesList.size }
    )

    val searchFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    var showRatingDialog by remember { mutableStateOf(false) }
    var videoToDelete by remember { mutableStateOf<MediaItem?>(null) }
    var videoToRename by remember { mutableStateOf<MediaItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    var mediaForAddToPlaylist by remember { mutableStateOf<MediaItem?>(null) }
    var showBatchAddToPlaylistDialog by remember { mutableStateOf(false) }
    val hiddenVideos by viewModel.hiddenVideos.collectAsState()

    val videoSubTab = remember(videoTabState.subTabName, uiState.isFolderLayoutLocked, uiState.currentSection) {
        when (videoTabState.subTabName) {
            VideoFilterSubTab.ALL.name -> VideoFilterSubTab.ALL
            VideoFilterSubTab.FOLDERS.name -> VideoFilterSubTab.FOLDERS
            VideoFilterSubTab.TREE_VIEW.name -> VideoFilterSubTab.TREE_VIEW
            VideoFilterSubTab.FAVORITES.name -> VideoFilterSubTab.FAVORITES
            VideoFilterSubTab.HISTORY.name, "CONTINUE" -> VideoFilterSubTab.HISTORY
            VideoFilterSubTab.PLAYLISTS.name -> VideoFilterSubTab.PLAYLISTS
            else -> if (uiState.isFolderLayoutLocked || uiState.currentSection == HomeSection.FOLDERS) {
                VideoFilterSubTab.FOLDERS
            } else {
                VideoFilterSubTab.ALL
            }
        }
    }
    val audioSubTab = remember(musicTabState.subTabName) {
        AudioFilterSubTab.entries.firstOrNull { it.name == musicTabState.subTabName } ?: AudioFilterSubTab.ALL
    }
    val isRearrangingTools = toolsTabState.isRearranging

    val onUpdateVideoSubTab: (VideoFilterSubTab) -> Unit = { tab ->
        videoTabViewModel.clearFolder()
        viewModel.selectFolder(null)
        videoTabViewModel.setSubTab(tab.name)
        if (tab == VideoFilterSubTab.FOLDERS) {
            viewModel.toggleFolderLayoutLock(forceEnabled = true)
        } else if (uiState.isFolderLayoutLocked || uiState.currentSection == HomeSection.FOLDERS) {
            viewModel.toggleFolderLayoutLock(forceEnabled = false)
        }
    }

    val onSelectTabSection: (HomeSection) -> Unit = { section ->
        val targetTab = HomeTabKey.fromHomeSection(section)
        tabCoordinator.selectTab(targetTab)
        viewModel.setSection(section)
    }

    var hasCompletedInitialTabRestore by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (tabCoordinator.wasRestoredFromSavedState) {
            val restoredTab = tabCoordinator.currentTab.value
            viewModel.setSection(restoredTab.toHomeSection(uiState.isFolderLayoutLocked))
            val restoredFolder = videoTabViewModel.state.value.currentFolderPath
            if (restoredFolder != null) {
                viewModel.selectFolder(restoredFolder)
            }
            videoTabViewModel.state.value.sortOptionName?.let { name ->
                runCatching { VideoSortOption.valueOf(name) }.getOrNull()?.let { viewModel.setVideoSortOption(it) }
            }
            musicTabViewModel.state.value.sortOptionName?.let { name ->
                runCatching { AudioSortOption.valueOf(name) }.getOrNull()?.let { viewModel.setAudioSortOption(it) }
            }
        } else {
            tabCoordinator.selectSection(uiState.currentSection)
        }
        hasCompletedInitialTabRestore = true
    }

    LaunchedEffect(uiState.currentSection, hasCompletedInitialTabRestore) {
        if (!hasCompletedInitialTabRestore) return@LaunchedEffect
        val targetTab = HomeTabKey.fromHomeSection(uiState.currentSection)
        if (tabCoordinator.currentTab.value != targetTab) {
            tabCoordinator.selectTab(targetTab)
        }
    }

    LaunchedEffect(uiState.videoSortOption, hasCompletedInitialTabRestore) {
        if (hasCompletedInitialTabRestore) {
            videoTabViewModel.setSortOption(uiState.videoSortOption.name)
        }
    }

    LaunchedEffect(uiState.audioSortOption, hasCompletedInitialTabRestore) {
        if (hasCompletedInitialTabRestore) {
            musicTabViewModel.setSortOption(uiState.audioSortOption.name)
        }
    }

    LaunchedEffect(activeTab) {
        if (pagerState.currentPage != activeTab.pageIndex) {
            pagerState.animateScrollToPage(
                page = activeTab.pageIndex,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 620f
                )
            )
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val settledTab = HomeTabKey.fromPageIndex(page)
                if (tabCoordinator.currentTab.value != settledTab) {
                    tabCoordinator.selectTab(settledTab)
                }
                if (HomeTabKey.fromHomeSection(viewModel.uiState.value.currentSection) != settledTab) {
                    viewModel.setSection(settledTab.toHomeSection(viewModel.uiState.value.isFolderLayoutLocked))
                }
            }
    }

    val activeSearchOpen = when (activeTab) {
        HomeTabKey.VIDEO -> videoTabState.isSearchOpen
        HomeTabKey.MUSIC -> musicTabState.isSearchOpen
        HomeTabKey.TOOLS -> toolsTabState.isSearchOpen
        HomeTabKey.SETTINGS -> settingsTabState.isSearchOpen
    }
    val activeSearchQuery = when (activeTab) {
        HomeTabKey.VIDEO -> videoTabState.searchQuery
        HomeTabKey.MUSIC -> musicTabState.searchQuery
        HomeTabKey.TOOLS -> toolsTabState.searchQuery
        HomeTabKey.SETTINGS -> settingsTabState.searchQuery
    }
    val setActiveSearchOpen: (Boolean) -> Unit = { open ->
        when (activeTab) {
            HomeTabKey.VIDEO -> videoTabViewModel.setSearchOpen(open)
            HomeTabKey.MUSIC -> musicTabViewModel.setSearchOpen(open)
            HomeTabKey.TOOLS -> toolsTabViewModel.setSearchOpen(open)
            HomeTabKey.SETTINGS -> settingsTabViewModel.setSearchOpen(open)
        }
    }
    val setActiveSearchQuery: (String) -> Unit = { query ->
        when (activeTab) {
            HomeTabKey.VIDEO -> videoTabViewModel.setSearchQuery(query)
            HomeTabKey.MUSIC -> musicTabViewModel.setSearchQuery(query)
            HomeTabKey.TOOLS -> toolsTabViewModel.setSearchQuery(query)
            HomeTabKey.SETTINGS -> settingsTabViewModel.setSearchQuery(query)
        }
    }
    val activeSelectedMediaIds = when (activeTab) {
        HomeTabKey.VIDEO -> videoTabState.selectedMediaIds
        HomeTabKey.MUSIC -> musicTabState.selectedMediaIds
        else -> emptySet()
    }
    val activeSelectedFolderNames = when (activeTab) {
        HomeTabKey.VIDEO -> videoTabState.selectedFolderNames
        HomeTabKey.MUSIC -> musicTabState.selectedFolderNames
        else -> emptySet()
    }
    val clearActiveSelections: () -> Unit = {
        when (activeTab) {
            HomeTabKey.VIDEO -> {
                videoTabViewModel.clearAllSelections()
                viewModel.clearSelection()
                viewModel.clearFolderSelection()
            }
            HomeTabKey.MUSIC -> musicTabViewModel.clearAllSelections()
            else -> Unit
        }
    }

    var profileMenuExpanded by remember { mutableStateOf(false) }
    var showVideoDownloadSettingsSheet by remember { mutableStateOf(false) }
    var subPageTopBarActions by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    var isTouchingShortsRow by remember { mutableStateOf(false) }
    var isShortsCirclesVisible by remember { mutableStateOf(false) }
    val isMiniPlayerExpanded = uiState.isMiniPlayerExpandedPref
    val setMiniPlayerExpanded: (Boolean) -> Unit = { expanded ->
        viewModel.setMiniPlayerExpandedPref(expanded)
    }
    val topBarPrefs = remember(context) {
        context.getSharedPreferences("kc_video_topbar_prefs", Context.MODE_PRIVATE)
    }
    var showVideoTopBarQShot by remember {
        mutableStateOf(topBarPrefs.getBoolean("show_qshot", true))
    }
    var showVideoTopBarHistory by remember {
        mutableStateOf(topBarPrefs.getBoolean("show_history", false))
    }
    var showVideoTopBarStream by remember {
        mutableStateOf(topBarPrefs.getBoolean("show_stream", false))
    }
    var showVideoTopBarSearch by remember {
        mutableStateOf(topBarPrefs.getBoolean("show_search_v2", false))
    }
    LaunchedEffect(uiState.currentSubPage) {
        if (uiState.currentSubPage == SubPage.NONE) {
            subPageTopBarActions = null
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val anyGranted = permissions.values.any { it }
        viewModel.setStoragePermission(anyGranted)
    }

    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val hasDefaultAccess = SystemPermissionHelper.hasDefaultFileAccess(context)
                viewModel.setStoragePermission(hasDefaultAccess)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        val hasAllFiles = SystemPermissionHelper.hasDefaultFileAccess(context)
        viewModel.setStoragePermission(hasAllFiles)
        if (!hasAllFiles && SystemPermissionHelper.shouldPromptOneTimeBroadStorageAccess(context)) {
            SystemPermissionHelper.markOneTimeBroadStorageAccessPrompted(context)
            SystemPermissionHelper.requestBroadStorageAccess(context) { perms ->
                permissionLauncher.launch(perms)
            }
        }
        if (!uiState.hasAskedStoragePermission) {
            viewModel.markStoragePermissionAsked()
        }
    }

    val kcColors = KCTheme.colors
    val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val showSideNavRail = isLandscape &&
        !uiState.isVideoPlayerFullscreen &&
        !uiState.isStoryViewerOpen &&
        uiState.currentSubPage == SubPage.NONE

    CompositionLocalProvider(
        LocalSubPageTopBarActionsSetter provides { subPageTopBarActions = it }
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = if (uiState.useFloatingNavBar && uiState.currentSubPage == SubPage.NONE && !showSideNavRail) {
                WindowInsets(0, 0, 0, 0)
            } else {
                ScaffoldDefaults.contentWindowInsets
            },
            modifier = Modifier
                .fillMaxSize()
                .kcTopWashBackground(kcColors),
            topBar = {
                if (true) {
                    val activeVideoFolder = if (activeTab == HomeTabKey.VIDEO) videoTabState.currentFolderPath else null
                    val isSubPage = uiState.currentSubPage != SubPage.NONE || activeVideoFolder != null
                    val isToolsMainTab = activeTab == HomeTabKey.TOOLS
                    val showSearchInput = (activeSearchOpen || activeSearchQuery.isNotEmpty()) &&
                        uiState.currentSubPage == SubPage.NONE &&
                        !isToolsMainTab
                    LaunchedEffect(activeSearchOpen, activeTab, uiState.currentSubPage) {
                        if (activeSearchOpen && uiState.currentSubPage == SubPage.NONE && !isToolsMainTab) {
                            runCatching { searchFocusRequester.requestFocus() }
                        } else if (!showSearchInput) {
                            keyboardController?.hide()
                        }
                    }
                    val strings = KCStrings.current
                    val isVideoFolderViewTop = uiState.isFolderLayoutLocked || videoSubTab == VideoFilterSubTab.FOLDERS || uiState.currentSection == HomeSection.FOLDERS
                    val mainTabTitle = when (activeTab) {
                        HomeTabKey.VIDEO -> if (isVideoFolderViewTop) strings.foldersTab else strings.videoHeader
                        HomeTabKey.MUSIC -> strings.musicHeader
                        HomeTabKey.TOOLS -> strings.toolsHeader
                        HomeTabKey.SETTINGS -> strings.settingsHeader
                    }
                    val isLightMainTopBar = kcColors.isLight && !isSubPage
                    val topBarTitleColor = if (isLightMainTopBar) kcColors.brandTitle else kcColors.text
                    val topBarIconTint = kcColors.text
                    val isMediaMultiSelected = uiState.currentSubPage == SubPage.NONE && activeSelectedMediaIds.isNotEmpty()
                    val isFolderMultiSelected = uiState.currentSubPage == SubPage.NONE && !isMediaMultiSelected && activeSelectedFolderNames.isNotEmpty()
                    val isTopBarSelectionActive = isMediaMultiSelected || isFolderMultiSelected
                    val isTopBarSearchActive = !isTopBarSelectionActive && showSearchInput

                    // Keep Shorts icon visibility accurate when switching tabs, folders, or settings
                    LaunchedEffect(activeTab, activeVideoFolder, videoSubTab, uiState.showStoriesRow, uiState.isFolderLayoutLocked) {
                        if (activeTab != HomeTabKey.VIDEO ||
                            activeVideoFolder != null ||
                            videoSubTab != VideoFilterSubTab.ALL ||
                            uiState.isFolderLayoutLocked ||
                            !uiState.showStoriesRow
                        ) {
                            isShortsCirclesVisible = false
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (kcColors.isLight) Color.Transparent else kcColors.bg)
                            .statusBarsPadding()
                    ) {
                        val resolvedTitle = if (isSubPage) {
                            if (uiState.currentSubPage == SubPage.NONE && activeVideoFolder != null) {
                                activeVideoFolder.substringAfterLast('/').ifEmpty { activeVideoFolder }
                            } else {
                                when (uiState.currentSubPage) {
                                    SubPage.SETTINGS_HOME -> "Settings"
                                    SubPage.SETTINGS_PERMISSIONS -> "Permissions"
                                    SubPage.SETTINGS_GENERAL -> "General"
                                    SubPage.SETTINGS_GENERAL_CARD_DISPLAY -> "Card Display"
                                    SubPage.SETTINGS_GENERAL_LANDSCAPE_TAB -> "Landscape Tab"
                                    SubPage.SETTINGS_GENERAL_FOLDER_VISIBILITY -> "Folder Visibility"
                                    SubPage.SETTINGS_APPEARANCE -> "Appearance"
                                    SubPage.SETTINGS_VIDEO -> "Video Settings"
                                    SubPage.SETTINGS_SHORTS -> "Shorts Settings"
                                    SubPage.SETTINGS_MUSIC -> "Music Settings"
                                    SubPage.SETTINGS_APP -> "App & Storage"
                                    SubPage.SETTINGS_ABOUT -> "About"
                                    SubPage.SETTINGS_DONATE -> "Support"
                                    SubPage.SETTINGS_CONTACT -> "Contact"
                                    SubPage.SETTINGS_THEME_ACCENT -> "Accent Colors"
                                    SubPage.SETTINGS_BADGES_UI -> "Thumbnails & Badges"
                                    SubPage.SETTINGS_SUBTITLE_STYLE -> "Subtitles & Font"
                                    SubPage.SETTINGS_PLAYBACK_BEHAVIOR -> "Playback & Gestures"
                                    SubPage.SETTINGS_CODECS_35 -> "Supported Codecs"
                                    SubPage.SETTINGS_DECODER_PRIORITY -> "Decoder Priority"
                                    SubPage.SETTINGS_HDR_COLOR -> "HDR & Color"
                                    SubPage.SETTINGS_VIDEO_FILTERS -> "Video Filters"
                                    SubPage.SETTINGS_AUDIO_DSP -> "Audio Effects & DSP"
                                    SubPage.SETTINGS_AUDIO_OUTPUT -> "Audio Output"
                                    SubPage.SETTINGS_LANGUAGES -> "Languages"
                                    SubPage.SETTINGS_STARTUP -> "Startup Behavior"
                                    SubPage.SETTINGS_NETWORK_PRO -> "Network Engine"
                                    SubPage.GRID_LAYOUT -> "Grid Layout"
                                    SubPage.HISTORY -> "History"
                                    SubPage.STATISTICS -> "Statistics"
                                    SubPage.NETWORK_STREAM -> "Network Stream"
                                    SubPage.STATUS_SAVER -> "Status Saver"
                                    SubPage.VIDEO_DOWNLOADER -> "Video Downloader"
                                    SubPage.DOWNLOAD_QUEUE -> "Downloads"
                                    SubPage.SHARE_RECEIVE -> "LAN Share"
                                    SubPage.EQUALIZER -> "Equalizer"
                                    SubPage.SUBTITLE_SYNC -> "Subtitle Sync"
                                    SubPage.CHAPTER_VIDEOS -> "Chapters"
                                    SubPage.PLAYLISTS -> "Playlists"
                                    SubPage.PRIVATE_VIDEOS -> "Private Vault"
                                    SubPage.VIDEO_RECORDER_FILTERS -> "Screen Capture"
                                    SubPage.AUDIO_TAG_EDITOR -> "Tag Editor"
                                    SubPage.SETTINGS_ADVANCED -> "Advanced"
                                    SubPage.TOOLS_CASTING -> "Cast & DLNA"
                                    SubPage.TOOLS_BATCH_RENAME -> "Batch Rename"
                                    SubPage.TOOLS_FILE_HASH -> "Hash Checker"
                                    SubPage.TOOLS_LOG_VIEWER -> "Debug Logs"
                                    SubPage.TOOLS_MP4_TO_MP3 -> "MP4 to MP3"
                                    SubPage.TOOLS_AUDIO_SPLITTER -> "Audio Splitter"
                                    SubPage.SETTINGS_CLOUD_BACKUP -> "Cloud & Backup"
                                    SubPage.SHORTS_GRID -> "Shorts"
                                    else -> mainTabTitle
                                }
                            }
                        } else {
                            "KC Player"
                        }

                        val topBarIconSize = com.kclab.kcplayer.ui.theme.kcResponsiveIconSize()
                        when {
                            isTopBarSelectionActive -> {
                                // Unified Selection Bar rendered directly ON the Top Bar
                                val allLibraryPool = remember(videos, audios) { videos + audios }
                                val selectedCount = if (isMediaMultiSelected) activeSelectedMediaIds.size else activeSelectedFolderNames.size
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = KCSpacing.MinRowHeight)
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                        .testTag("top_bar_selection_bar"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        IconButton(
                                            onClick = { clearActiveSelections() },
                                            modifier = Modifier.size(KCSpacing.MinTouchTarget)
                                        ) {
                                            Icon(
                                                AppIcons.Close,
                                                contentDescription = "Clear Selection",
                                                tint = topBarIconTint,
                                                modifier = Modifier.size(topBarIconSize)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Text(
                                            text = "$selectedCount selected",
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = kcColors.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        if (isMediaMultiSelected) {
                                            IconButton(
                                                onClick = {
                                                    val selectedItems = allLibraryPool.filter { activeSelectedMediaIds.contains(it.id) }
                                                    if (selectedItems.isNotEmpty()) {
                                                        val first = selectedItems.first()
                                                        if (first.mediaType == MediaType.AUDIO) {
                                                            viewModel.playAudioInList(first, selectedItems)
                                                        } else {
                                                            viewModel.playVideoInList(first, selectedItems)
                                                        }
                                                        clearActiveSelections()
                                                    }
                                                },
                                                modifier = Modifier.size(KCSpacing.MinTouchTarget)
                                            ) {
                                                Icon(AppIcons.PlayArrow, contentDescription = "Play Selected", tint = topBarIconTint, modifier = Modifier.size(21.dp))
                                            }
                                            IconButton(
                                                onClick = { showBatchAddToPlaylistDialog = true },
                                                modifier = Modifier
                                                    .size(KCSpacing.MinTouchTarget)
                                                    .testTag("batch_add_to_playlist_button")
                                            ) {
                                                Icon(
                                                    AppIcons.PlaylistAdd,
                                                    contentDescription = "Add Selected to Playlist",
                                                    tint = kcColors.accent,
                                                    modifier = Modifier.size(21.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    when (activeTab) {
                                                        HomeTabKey.MUSIC -> {
                                                            val base = if (audioSubTab == AudioFilterSubTab.FAVORITES) favoriteAudios else audios
                                                            val cat = musicTabState.currentCategoryValue
                                                            val pool = if (cat != null && audioSubTab == AudioFilterSubTab.FOLDERS) {
                                                                base.filter { it.folderName.ifBlank { "Internal Storage" }.equals(cat, ignoreCase = true) }
                                                            } else base
                                                            musicTabViewModel.selectAllMedia(pool.map { it.id })
                                                        }
                                                        HomeTabKey.VIDEO -> {
                                                            val base = when (videoSubTab) {
                                                                VideoFilterSubTab.FAVORITES -> favoriteVideos
                                                                VideoFilterSubTab.HISTORY -> videoHistory
                                                                else -> videos
                                                            }
                                                            val folder = videoTabState.currentFolderPath
                                                            val pool = if (folder != null) base.filter { it.folderName == folder } else base
                                                            videoTabViewModel.selectAllMedia(pool.map { it.id })
                                                        }
                                                        else -> Unit
                                                    }
                                                },
                                                modifier = Modifier.size(KCSpacing.MinTouchTarget)
                                            ) {
                                                Icon(AppIcons.SelectAll, contentDescription = "Select All", tint = topBarIconTint, modifier = Modifier.size(20.dp))
                                            }
                                            if (activeTab != HomeTabKey.MUSIC) {
                                                IconButton(
                                                    onClick = {
                                                        viewModel.hideSelectedMedia(allLibraryPool, overrideIds = activeSelectedMediaIds)
                                                        clearActiveSelections()
                                                    },
                                                    modifier = Modifier.size(KCSpacing.MinTouchTarget)
                                                ) {
                                                    Icon(AppIcons.Lock, contentDescription = "Make Private", tint = topBarIconTint, modifier = Modifier.size(19.dp))
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    viewModel.deleteSelectedMedia(allLibraryPool, overrideIds = activeSelectedMediaIds)
                                                    clearActiveSelections()
                                                },
                                                modifier = Modifier
                                                    .size(KCSpacing.MinTouchTarget)
                                                    .testTag("batch_delete_selected_button")
                                            ) {
                                                Icon(AppIcons.Delete, contentDescription = "Delete Selected", tint = topBarIconTint, modifier = Modifier.size(19.dp))
                                            }
                                        } else if (isFolderMultiSelected) {
                                            val activeFolderPool = if (activeTab == HomeTabKey.MUSIC) audios else videos
                                            IconButton(
                                                onClick = {
                                                    val allFolderNames = activeFolderPool.map { it.folderName.ifBlank { "Internal Storage" } }.distinct()
                                                    if (activeTab == HomeTabKey.MUSIC) {
                                                        musicTabViewModel.selectAllFolders(allFolderNames)
                                                    } else if (activeTab == HomeTabKey.VIDEO) {
                                                        videoTabViewModel.selectAllFolders(allFolderNames)
                                                    }
                                                },
                                                modifier = Modifier.size(KCSpacing.MinTouchTarget)
                                            ) {
                                                Icon(AppIcons.SelectAll, contentDescription = "Select All Folders", tint = topBarIconTint, modifier = Modifier.size(20.dp))
                                            }
                                            IconButton(
                                                onClick = {
                                                    if (activeTab == HomeTabKey.MUSIC) {
                                                        val matching = audios.filter { activeSelectedFolderNames.contains(it.folderName.ifBlank { "Internal Storage" }) }
                                                        clearActiveSelections()
                                                        if (matching.isNotEmpty()) viewModel.playAudioInList(matching.first(), matching)
                                                    } else {
                                                        viewModel.playSelectedFolders(videos, overrideNames = activeSelectedFolderNames)
                                                        clearActiveSelections()
                                                    }
                                                },
                                                modifier = Modifier.size(KCSpacing.MinTouchTarget)
                                            ) {
                                                Icon(AppIcons.PlayArrow, contentDescription = "Play Selected Folders", tint = topBarIconTint, modifier = Modifier.size(21.dp))
                                            }
                                            if (activeTab != HomeTabKey.MUSIC) {
                                                IconButton(
                                                    onClick = {
                                                        viewModel.hideSelectedFolders(overrideNames = activeSelectedFolderNames)
                                                        clearActiveSelections()
                                                    },
                                                    modifier = Modifier.size(KCSpacing.MinTouchTarget)
                                                ) {
                                                    Icon(AppIcons.VisibilityOff, contentDescription = "Hide Selected Folders", tint = topBarIconTint, modifier = Modifier.size(19.dp))
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    viewModel.deleteSelectedFolders(allLibraryPool, overrideNames = activeSelectedFolderNames)
                                                    clearActiveSelections()
                                                },
                                                modifier = Modifier
                                                    .size(KCSpacing.MinTouchTarget)
                                                    .testTag("batch_delete_folders_button")
                                            ) {
                                                Icon(AppIcons.Delete, contentDescription = "Delete Selected Folders", tint = topBarIconTint, modifier = Modifier.size(19.dp))
                                            }
                                        }
                                    }
                                }
                            }

                            isTopBarSearchActive -> {
                                // Unified Search Bar rendered directly ON the Top Bar
                                val searchPlaceholder = when (activeTab) {
                                    HomeTabKey.VIDEO -> if (activeVideoFolder != null) {
                                        "Search in ${activeVideoFolder.substringAfterLast('/').ifEmpty { activeVideoFolder }}..."
                                    } else if (isVideoFolderViewTop) {
                                        "Search folders..."
                                    } else {
                                        "Search videos..."
                                    }
                                    HomeTabKey.MUSIC -> "Search tracks, artists & albums..."
                                    HomeTabKey.TOOLS -> "Search tools..."
                                    HomeTabKey.SETTINGS -> "Search settings..."
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = KCSpacing.MinRowHeight)
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                        .testTag("search_input_field"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            setActiveSearchQuery("")
                                            setActiveSearchOpen(false)
                                            keyboardController?.hide()
                                        },
                                        modifier = Modifier
                                            .size(KCSpacing.MinTouchTarget)
                                            .testTag("search_toggle_button")
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.ArrowBack,
                                            contentDescription = "Close Search",
                                            tint = topBarIconTint,
                                            modifier = Modifier.size(topBarIconSize)
                                        )
                                    }
                                    androidx.compose.foundation.text.BasicTextField(
                                        value = activeSearchQuery,
                                        onValueChange = { setActiveSearchQuery(it) },
                                        singleLine = true,
                                        cursorBrush = SolidColor(kcColors.accent),
                                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                                            color = kcColors.text,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 4.dp)
                                            .focusRequester(searchFocusRequester),
                                        decorationBox = { innerTextField ->
                                            if (activeSearchQuery.isEmpty()) {
                                                Text(
                                                    text = searchPlaceholder,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = kcColors.muted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            innerTextField()
                                        }
                                    )
                                    if (activeSearchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { setActiveSearchQuery("") },
                                            modifier = Modifier.size(KCSpacing.MinTouchTarget)
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.Close,
                                                contentDescription = "Clear Search",
                                                tint = topBarIconTint,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            else -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = KCSpacing.MinRowHeight)
                                        .padding(start = if (isSubPage) 4.dp else 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        if (isSubPage) {
                                            com.kclab.kcplayer.ui.components.IosCircularBackButton(
                                                onClick = {
                                                    if (uiState.currentSubPage != SubPage.NONE) {
                                                        viewModel.navigateBack()
                                                    } else if (activeVideoFolder != null) {
                                                        videoTabViewModel.navigateUpFolder()
                                                        viewModel.selectFolder(videoTabViewModel.state.value.currentFolderPath)
                                                    }
                                                },
                                                modifier = Modifier.testTag("subpage_back_button")
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }

                                        Text(
                                            text = if (!isSubPage && resolvedTitle == "KC Player") "KC Player" else resolvedTitle,
                                            color = topBarTitleColor,
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (uiState.currentSubPage == SubPage.NONE) {
                                            val isVideoMainTab = activeTab == HomeTabKey.VIDEO
                                            // Show Shorts icon in Video, Folder, and Tree views; clicking opens the 2x2 Shorts grid page
                                            if (isVideoMainTab && activeVideoFolder == null && showVideoTopBarQShot) {
                                                IconButton(
                                                    onClick = { viewModel.navigateToSubPage(SubPage.SHORTS_GRID) },
                                                    modifier = Modifier
                                                        .size(KCSpacing.MinTouchTarget)
                                                        .testTag("top_bar_shorts_button")
                                                ) {
                                                    Icon(
                                                        imageVector = AppIcons.Shorts,
                                                        contentDescription = "Shorts",
                                                        tint = topBarIconTint,
                                                        modifier = Modifier.size(topBarIconSize)
                                                    )
                                                }
                                            }
                                            if (isVideoMainTab && activeVideoFolder == null && showVideoTopBarHistory) {
                                                IconButton(
                                                    onClick = { viewModel.navigateToSubPage(SubPage.HISTORY) },
                                                    modifier = Modifier
                                                        .size(KCSpacing.MinTouchTarget)
                                                        .testTag("top_bar_history_button")
                                                ) {
                                                    Icon(
                                                        imageVector = AppIcons.History,
                                                        contentDescription = "History",
                                                        tint = topBarIconTint,
                                                        modifier = Modifier.size(topBarIconSize)
                                                    )
                                                }
                                            }
                                            if (isVideoMainTab && activeVideoFolder == null && showVideoTopBarStream) {
                                                IconButton(
                                                    onClick = { viewModel.navigateToSubPage(SubPage.NETWORK_STREAM) },
                                                    modifier = Modifier
                                                        .size(KCSpacing.MinTouchTarget)
                                                        .testTag("top_bar_stream_button")
                                                ) {
                                                    Icon(
                                                        imageVector = AppIcons.Language,
                                                        contentDescription = "Network Stream",
                                                        tint = topBarIconTint,
                                                        modifier = Modifier.size(topBarIconSize)
                                                    )
                                                }
                                            }

                                            if (isToolsMainTab) {
                                                val activeDownloadCount = uiState.downloadTasks.count { it.statusType.isActiveOrPending }
                                                IconButton(
                                                    onClick = { viewModel.navigateToSubPage(SubPage.DOWNLOAD_QUEUE) },
                                                    modifier = Modifier
                                                        .size(KCSpacing.MinTouchTarget)
                                                        .testTag("top_bar_downloads_queue_button")
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = AppIcons.Download,
                                                            contentDescription = "Downloads Queue & History",
                                                            tint = topBarIconTint,
                                                            modifier = Modifier.size(topBarIconSize)
                                                        )
                                                        if (activeDownloadCount > 0) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .align(Alignment.TopEnd)
                                                                    .size(16.dp)
                                                                    .clip(CircleShape)
                                                                    .background(kcColors.accent),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Text(
                                                                    text = if (activeDownloadCount > 9) "9+" else activeDownloadCount.toString(),
                                                                    color = Color.White,
                                                                    fontSize = 9.sp,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    maxLines = 1
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            if (!isToolsMainTab && (!isVideoMainTab || activeVideoFolder != null || showVideoTopBarSearch)) {
                                                IconButton(
                                                    onClick = { setActiveSearchOpen(true) },
                                                    modifier = Modifier
                                                        .size(KCSpacing.MinTouchTarget)
                                                        .testTag("search_toggle_button")
                                                ) {
                                                    Icon(
                                                        imageVector = AppIcons.Search,
                                                        contentDescription = "Search",
                                                        tint = topBarIconTint,
                                                        modifier = Modifier.size(topBarIconSize)
                                                    )
                                                }
                                            }

                                            if (activeTab != HomeTabKey.SETTINGS) {
                                                IconButton(
                                                    onClick = { profileMenuExpanded = true },
                                                    modifier = Modifier
                                                        .size(KCSpacing.MinTouchTarget)
                                                        .testTag("more_menu_button")
                                                ) {
                                                    Icon(
                                                        imageVector = AppIcons.MoreVert,
                                                        contentDescription = "Quick Settings",
                                                        tint = topBarIconTint,
                                                        modifier = Modifier.size(topBarIconSize)
                                                    )
                                                }
                                            }
                                        } else {
                                            subPageTopBarActions?.invoke()
                                            if (uiState.currentSubPage == SubPage.VIDEO_DOWNLOADER || uiState.currentSubPage == SubPage.DOWNLOAD_QUEUE) {
                                                IconButton(
                                                    onClick = { showVideoDownloadSettingsSheet = true },
                                                    modifier = Modifier
                                                        .size(KCSpacing.MinTouchTarget)
                                                        .testTag("download_settings_button")
                                                ) {
                                                    Icon(
                                                        imageVector = AppIcons.Tune,
                                                        contentDescription = "Download Settings",
                                                        tint = kcColors.text,
                                                        modifier = Modifier.size(20.dp)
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
            },
            bottomBar = {
                if (!uiState.useFloatingNavBar &&
                    !uiState.isVideoPlayerFullscreen &&
                    !uiState.isStoryViewerOpen &&
                    uiState.currentSubPage == SubPage.NONE
                ) {
                    val hasActiveAudio = uiState.isMiniPlayerEnabled &&
                        playbackTransport.currentItem?.mediaType == MediaType.AUDIO
                    val isVideoFolderView = uiState.isFolderLayoutLocked || videoSubTab == VideoFilterSubTab.FOLDERS || uiState.currentSection == HomeSection.FOLDERS
                    com.kclab.kcplayer.ui.components.KCMorphingBottomBar(
                        currentSection = activeTab.toHomeSection(uiState.isFolderLayoutLocked),
                        onSelectSection = onSelectTabSection,
                        playbackTransport = playbackTransport,
                        playbackProgressFlow = viewModel.playbackProgress,
                        hasActiveAudio = hasActiveAudio,
                        isLandscape = isLandscape,
                        showSideNavRail = showSideNavRail,
                        isExpandedMiniBar = isMiniPlayerExpanded,
                        onSetExpandedMiniBar = setMiniPlayerExpanded,
                        onTogglePlayPause = { viewModel.playbackManager.togglePlayPause() },
                        onNext = { viewModel.playbackManager.playNext() },
                        onPrevious = { viewModel.playbackManager.playPrevious() },
                        onOpenFullScreen = { viewModel.openAudioPlayer() },
                        onDismissPlayback = { viewModel.dismissMiniPlayer() },
                        isVideoFolderView = isVideoFolderView,
                        isFloatingNavBar = false,
                        floatingNavShowLabels = uiState.floatingNavShowLabels,
                        navBarHeightDp = 58,
                        showActivePill = false
                    )
                }
            }
        ) { innerPadding ->
            val isVideoFolderViewRail = uiState.isFolderLayoutLocked || videoSubTab == VideoFilterSubTab.FOLDERS || uiState.currentSection == HomeSection.FOLDERS
            val isActiveTabInsideFolder = (activeTab == HomeTabKey.VIDEO && videoTabState.isInsideFolder) ||
                (activeTab == HomeTabKey.MUSIC && musicTabState.isInsideFolderOrCategory)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showSideNavRail && uiState.landscapeTabPosition != "RIGHT") {
                    KCLandscapeSideNavRail(
                        currentSection = activeTab.toHomeSection(uiState.isFolderLayoutLocked),
                        onSelectSection = onSelectTabSection,
                        isRightSide = false,
                        isMusicPlaying = playbackTransport.currentItem?.mediaType == MediaType.AUDIO && playbackTransport.isPlaying,
                        isVideoFolderView = isVideoFolderViewRail,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(Color.Transparent)
                ) {
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        userScrollEnabled = uiState.currentSubPage == SubPage.NONE && !isRearrangingTools && !isTouchingShortsRow,
                        flingBehavior = PagerDefaults.flingBehavior(
                            state = pagerState,
                            pagerSnapDistance = PagerSnapDistance.atMost(1),
                            snapPositionalThreshold = 0.16f,
                            snapAnimationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 650f
                            )
                        ),
                        modifier = Modifier.fillMaxSize()
                    ) { pageIndex ->
                        when (HomeTabKey.fromPageIndex(pageIndex)) {
                            HomeTabKey.VIDEO -> {
                                val allowedVideos = remember(
                                    videos,
                                    uiState.folderFilterMode,
                                    uiState.whitelistedVideoFolders,
                                    uiState.excludedVideoFolders,
                                    uiState.autoHideShortClipsUnder10s,
                                    uiState.autoHideSmallClipsUnder5Mb
                                ) {
                                    videos.filter { video ->
                                        val folderName = video.folderName.ifBlank { "Internal Storage" }
                                        val passesFolder = if (uiState.folderFilterMode == "WHITELIST") {
                                            uiState.whitelistedVideoFolders.isEmpty() || folderName in uiState.whitelistedVideoFolders
                                        } else {
                                            folderName !in uiState.excludedVideoFolders
                                        }
                                        val passesShort = !uiState.autoHideShortClipsUnder10s || video.durationMs <= 0L || video.durationMs >= 10_000L
                                        val passesSmall = !uiState.autoHideSmallClipsUnder5Mb || video.sizeBytes <= 0L || video.sizeBytes >= 5L * 1024L * 1024L
                                        passesFolder && passesShort && passesSmall
                                    }
                                }
                                val currentVideoFolder = videoTabState.currentFolderPath
                                val effectiveSubTab = when {
                                    currentVideoFolder != null -> VideoFilterSubTab.ALL
                                    videoSubTab == VideoFilterSubTab.TREE_VIEW -> VideoFilterSubTab.TREE_VIEW
                                    uiState.isFolderLayoutLocked || uiState.currentSection == HomeSection.FOLDERS -> VideoFilterSubTab.FOLDERS
                                    else -> videoSubTab
                                }
                                val activeFolderKey = currentVideoFolder?.let { "vfolder_$it" }
                                val effectiveViewMode = if (activeFolderKey != null) {
                                    if (uiState.perFolderViewModes[activeFolderKey] == "LIST") VideoViewMode.LIST
                                    else if (uiState.perFolderViewModes[activeFolderKey] == "GRID") VideoViewMode.GRID
                                    else uiState.videoViewMode
                                } else {
                                    uiState.videoViewMode
                                }
                                val config = androidx.compose.ui.platform.LocalConfiguration.current
                                val isVideoLandscape = config.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                                val screenWidthDp = config.screenWidthDp
                                val baseGridCols = if (activeFolderKey != null) {
                                    uiState.perFolderGridColumns[activeFolderKey] ?: uiState.videoGridColumns
                                } else {
                                    uiState.videoGridColumns
                                }
                                val effectiveGridCols = if (isVideoLandscape || screenWidthDp >= 600) {
                                    baseGridCols.coerceIn(4, 6)
                                } else {
                                    baseGridCols.coerceIn(2, 4)
                                }

                                val visibleVideoSubTabs = remember(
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
                                val useSwipeableVideoSubPager = currentVideoFolder == null &&
                                    effectiveSubTab != VideoFilterSubTab.FOLDERS &&
                                    effectiveSubTab != VideoFilterSubTab.TREE_VIEW &&
                                    visibleVideoSubTabs.size > 1
                                val hasActiveMiniPlayer = uiState.isMiniPlayerEnabled &&
                                    playbackTransport.currentItem?.mediaType == MediaType.AUDIO

                                @Composable
                                fun RenderVideosPage(pageSubTab: VideoFilterSubTab) {
                                    val pageActiveList = when (pageSubTab) {
                                        VideoFilterSubTab.ALL, VideoFilterSubTab.FOLDERS, VideoFilterSubTab.TREE_VIEW, VideoFilterSubTab.PLAYLISTS -> allowedVideos
                                        VideoFilterSubTab.FAVORITES -> favoriteVideos
                                        VideoFilterSubTab.HISTORY -> videoHistory
                                    }
                                    val pageFilteredVideos = remember(pageActiveList, videoTabState.searchQuery, currentVideoFolder) {
                                        filterVideos(pageActiveList, videoTabState.searchQuery, currentVideoFolder)
                                    }
                                    VideosSection(
                                        videos = pageFilteredVideos,
                                        allVideos = allowedVideos,
                                        continueWatchingVideos = continueWatchingVideos,
                                        videoHistory = videoHistory,
                                        currentPlayingMediaId = playbackTransport.currentItem?.mediaId,
                                        hasActiveMiniPlayer = hasActiveMiniPlayer,
                                        uiState = uiState,
                                        viewModel = viewModel,
                                        videoTabViewModel = videoTabViewModel,
                                        searchQuery = videoTabState.searchQuery,
                                        selectedMediaIds = videoTabState.selectedMediaIds,
                                        selectedFolderNames = videoTabState.selectedFolderNames,
                                        selectedFolder = currentVideoFolder,
                                        subTab = pageSubTab,
                                        onSelectSubTab = onUpdateVideoSubTab,
                                        viewMode = effectiveViewMode,
                                        gridColumns = effectiveGridCols,
                                        onSelectGridColumns = { cols ->
                                            if (activeFolderKey != null) {
                                                viewModel.setPerFolderGridColumns(activeFolderKey, cols)
                                            } else {
                                                viewModel.setVideoGridColumns(cols)
                                            }
                                        },
                                        sortOption = uiState.videoSortOption,
                                        isScanning = uiState.isScanning,
                                        hasAskedPermission = uiState.hasAskedStoragePermission,
                                        onClearFolderFilter = {
                                            videoTabViewModel.navigateUpFolder()
                                            viewModel.selectFolder(videoTabViewModel.state.value.currentFolderPath)
                                        },
                                        onSelectFolder = { folder ->
                                            videoTabViewModel.openFolder(folder)
                                            viewModel.selectFolder(folder)
                                        },
                                        onToggleViewMode = {
                                            if (activeFolderKey != null) {
                                                viewModel.togglePerFolderViewMode(activeFolderKey, uiState.videoViewMode == VideoViewMode.GRID)
                                            } else {
                                                viewModel.setVideoViewMode(
                                                    if (uiState.videoViewMode == VideoViewMode.GRID) VideoViewMode.LIST else VideoViewMode.GRID
                                                )
                                            }
                                        },
                                        onSelectSortOption = {
                                            videoTabViewModel.setSortOption(it.name)
                                            viewModel.setVideoSortOption(it)
                                        },
                                        onPlayVideo = { video, list -> viewModel.playVideoInList(video, list) },
                                        onPlayAll = { viewModel.playAll(it) },
                                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                                        onResetProgress = { viewModel.resetProgress(it) },
                                        onHideVideo = { viewModel.hideVideo(it) },
                                        onConfirmDelete = { videoToDelete = it },
                                        onRenameVideo = { video ->
                                            videoToRename = video
                                            renameText = video.title
                                        },
                                        onAddToPlaylist = { media -> mediaForAddToPlaylist = media },
                                        onShowDetails = { viewModel.setVideoInfoDialogVisible(it) },
                                        onRequestPermission = {
                                            SystemPermissionHelper.requestBroadStorageAccess(context) { perms ->
                                                permissionLauncher.launch(perms)
                                            }
                                        },
                                        onRescan = { viewModel.scanDeviceVideos() },
                                        onShortsTouchActive = { touching -> isTouchingShortsRow = touching },
                                        onShortsCirclesVisibleChanged = { visible ->
                                            if (pageSubTab == effectiveSubTab) {
                                                isShortsCirclesVisible = visible
                                            }
                                        }
                                    )
                                }

                                if (useSwipeableVideoSubPager) {
                                    val videoSubPagerState = rememberPagerState(
                                        initialPage = visibleVideoSubTabs.indexOf(effectiveSubTab).coerceAtLeast(0),
                                        pageCount = { visibleVideoSubTabs.size }
                                    )
                                    LaunchedEffect(effectiveSubTab, visibleVideoSubTabs) {
                                        val targetIdx = visibleVideoSubTabs.indexOf(effectiveSubTab)
                                        if (targetIdx >= 0 && videoSubPagerState.currentPage != targetIdx) {
                                            videoSubPagerState.animateScrollToPage(
                                                page = targetIdx,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                                    stiffness = 650f
                                                )
                                            )
                                        }
                                    }
                                    LaunchedEffect(videoSubPagerState, visibleVideoSubTabs) {
                                        snapshotFlow { videoSubPagerState.settledPage }
                                            .distinctUntilChanged()
                                            .collect { page ->
                                                val settled = visibleVideoSubTabs.getOrNull(page)
                                                if (settled != null && settled != effectiveSubTab) {
                                                    onUpdateVideoSubTab(settled)
                                                }
                                            }
                                    }
                                    HorizontalPager(
                                        state = videoSubPagerState,
                                        beyondViewportPageCount = 1,
                                        userScrollEnabled = !isTouchingShortsRow,
                                        flingBehavior = PagerDefaults.flingBehavior(
                                            state = videoSubPagerState,
                                            pagerSnapDistance = PagerSnapDistance.atMost(1),
                                            snapPositionalThreshold = 0.14f,
                                            snapAnimationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = 650f
                                            )
                                        ),
                                        modifier = Modifier.fillMaxSize()
                                    ) { subPageIdx ->
                                        RenderVideosPage(visibleVideoSubTabs[subPageIdx])
                                    }
                                } else {
                                    RenderVideosPage(effectiveSubTab)
                                }
                            }

                            HomeTabKey.MUSIC -> {
                                val musicSubTabs = AudioFilterSubTab.entries
                                val musicSubPagerState = rememberPagerState(
                                    initialPage = musicSubTabs.indexOf(audioSubTab).coerceAtLeast(0),
                                    pageCount = { musicSubTabs.size }
                                )
                                LaunchedEffect(audioSubTab) {
                                    val targetIdx = musicSubTabs.indexOf(audioSubTab)
                                    if (targetIdx >= 0 && musicSubPagerState.currentPage != targetIdx) {
                                        musicSubPagerState.animateScrollToPage(
                                            page = targetIdx,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = 650f
                                            )
                                        )
                                    }
                                }
                                LaunchedEffect(musicSubPagerState) {
                                    snapshotFlow { musicSubPagerState.settledPage }
                                        .distinctUntilChanged()
                                        .collect { page ->
                                            val settledTab = musicSubTabs.getOrNull(page)
                                            if (settledTab != null && settledTab != audioSubTab) {
                                                musicTabViewModel.openCategory(null)
                                                musicTabViewModel.setSubTab(settledTab.name)
                                            }
                                        }
                                }
                                val allFilteredAudios = remember(audios, musicTabState.searchQuery) {
                                    filterAudios(audios, musicTabState.searchQuery)
                                }
                                val favFilteredAudios = remember(favoriteAudios, musicTabState.searchQuery) {
                                    filterAudios(favoriteAudios, musicTabState.searchQuery)
                                }

                                Column(modifier = Modifier.fillMaxSize()) {
                                    LibraryFilterTabsRow(
                                        tabs = musicSubTabs,
                                        selectedTab = audioSubTab,
                                        labelFor = { tab -> if (tab == AudioFilterSubTab.ALL) "Tracks (${audios.size})" else tab.label },
                                        testTagFor = { tab -> "music_chip_${tab.name.lowercase()}" },
                                        onSelectTab = { tab ->
                                            musicTabViewModel.openCategory(null)
                                            musicTabViewModel.setSubTab(tab.name)
                                        },
                                        horizontalPadding = KCSpacing.ScreenHorizontal
                                    )
                                    HorizontalPager(
                                        state = musicSubPagerState,
                                        beyondViewportPageCount = 1,
                                        userScrollEnabled = musicTabState.currentCategoryValue == null,
                                        flingBehavior = PagerDefaults.flingBehavior(
                                            state = musicSubPagerState,
                                            pagerSnapDistance = PagerSnapDistance.atMost(1),
                                            snapPositionalThreshold = 0.14f,
                                            snapAnimationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = 650f
                                            )
                                        ),
                                        modifier = Modifier.weight(1f).fillMaxWidth()
                                    ) { subPageIdx ->
                                        val pageAudioSubTab = musicSubTabs[subPageIdx]
                                        val pageAudios = if (pageAudioSubTab == AudioFilterSubTab.FAVORITES) {
                                            favFilteredAudios
                                        } else {
                                            allFilteredAudios
                                        }
                                        MusicSection(
                                            audios = pageAudios,
                                            allAudiosCount = audios.size,
                                            showFilterTabsRow = false,
                                            currentPlayingMediaId = playbackTransport.currentItem?.mediaId,
                                            uiState = uiState,
                                            viewModel = viewModel,
                                            musicTabViewModel = musicTabViewModel,
                                            selectedCategoryValue = if (pageAudioSubTab == audioSubTab) musicTabState.currentCategoryValue else null,
                                            onSelectCategoryValue = { musicTabViewModel.openCategory(it) },
                                            selectedMediaIds = musicTabState.selectedMediaIds,
                                            selectedFolderNames = musicTabState.selectedFolderNames,
                                            subTab = pageAudioSubTab,
                                            onSelectSubTab = { musicTabViewModel.setSubTab(it.name) },
                                            viewMode = uiState.audioViewMode,
                                            gridColumns = uiState.audioGridColumns,
                                            onToggleViewMode = { viewModel.toggleAudioViewMode() },
                                            onSelectGridColumns = { viewModel.setAudioGridColumns(it) },
                                            sortOption = uiState.audioSortOption,
                                            isScanning = uiState.isScanning,
                                            onSelectSortOption = {
                                                musicTabViewModel.setSortOption(it.name)
                                                viewModel.setAudioSortOption(it)
                                            },
                                            onPlayAudio = { audio, list -> viewModel.playAudioInList(audio, list) },
                                            onPlayAll = { viewModel.playAllAudio(it) },
                                            onShuffleAll = { viewModel.shuffleAllAudio(it) },
                                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                                            onAddToPlaylist = { media -> mediaForAddToPlaylist = media },
                                            onRenameAudio = { audio ->
                                                videoToRename = audio
                                                renameText = audio.title
                                            },
                                            onDeleteAudio = { audio -> videoToDelete = audio },
                                            hasAskedPermission = uiState.hasAskedStoragePermission,
                                            onRequestPermission = {
                                                SystemPermissionHelper.requestBroadStorageAccess(context) { perms ->
                                                    permissionLauncher.launch(perms)
                                                }
                                            },
                                            onRescan = { viewModel.scanDeviceAudios() },
                                            categoryArtworks = uiState.categoryArtworks,
                                            onFetchCategoryArtwork = { key, query, isArtist ->
                                                viewModel.fetchCategoryArtworkIfNeeded(key, query, isArtist)
                                            }
                                        )
                                    }
                                }
                            }

                            HomeTabKey.TOOLS -> {
                                ToolsTabSection(
                                    videos = videos,
                                    audios = audios,
                                    continueWatchingVideos = continueWatchingVideos,
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    isRearranging = toolsTabState.isRearranging,
                                    onRearrangingChange = { toolsTabViewModel.setRearranging(it) },
                                    searchQuery = toolsTabState.searchQuery,
                                    toolsTabViewModel = toolsTabViewModel
                                )
                            }

                            HomeTabKey.SETTINGS -> {
                                val settingsListState = rememberTabLazyListState(
                                    key = "settings_home_list",
                                    itemCount = 12,
                                    getSaved = { settingsTabViewModel.getScrollPosition(it) },
                                    onSave = { k, i, o -> settingsTabViewModel.saveScrollPosition(k, i, o) }
                                )
                                SettingsHomeScreen(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    onBack = { onSelectTabSection(HomeTabKey.VIDEO.toHomeSection(uiState.isFolderLayoutLocked)) },
                                    searchQueryOverride = settingsTabState.searchQuery,
                                    listState = settingsListState,
                                    enableBackHandler = false
                                )
                            }
                        }
                    }

                    if (uiState.currentSubPage != SubPage.NONE) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .kcTopWashBackground(kcColors, topOffsetDp = 92.dp)
                                .clickable(
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                )
                        ) {
                            when (uiState.currentSubPage) {
                                SubPage.SETTINGS_HOME -> SettingsHomeScreen(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_PERMISSIONS -> PermissionsSettingsPage(viewModel = viewModel, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_GENERAL -> GeneralSettingsPage(viewModel = viewModel, uiState = uiState, allVideos = videos, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_GENERAL_CARD_DISPLAY -> GeneralCardDisplayPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_GENERAL_LANDSCAPE_TAB -> GeneralLandscapeTabPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_GENERAL_FOLDER_VISIBILITY -> GeneralFolderVisibilityPage(viewModel = viewModel, uiState = uiState, allVideos = videos, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_APPEARANCE -> AppearanceSettingsPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_VIDEO -> VideoSettingsPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_SHORTS -> ShortsSettingsPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_MUSIC -> MusicSettingsPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_APP -> AppSettingsPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_ABOUT -> AboutPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_DONATE -> AboutPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_CONTACT -> ContactPage(onBack = { viewModel.navigateBack() })
                                SubPage.GRID_LAYOUT -> GridLayoutPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.HISTORY -> HistoryPage(viewModel = viewModel, continueWatchingVideos = continueWatchingVideos, onBack = { viewModel.navigateBack() })
                                SubPage.STATISTICS -> StatisticsPage(
                                    videos = videos,
                                    audios = audios,
                                    favoriteVideos = favoriteVideos,
                                    favoriteAudios = favoriteAudios,
                                    history = continueWatchingVideos,
                                    playlists = uiState.userPlaylists,
                                    onBack = { viewModel.navigateBack() }
                                )
                                SubPage.NETWORK_STREAM -> NetworkStreamPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.STATUS_SAVER -> StatusSaverPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.VIDEO_DOWNLOADER -> ProDownloadPage(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    onBack = { viewModel.navigateBack() },
                                    showSettingsSheet = showVideoDownloadSettingsSheet,
                                    onDismissSettingsSheet = { showVideoDownloadSettingsSheet = false }
                                )
                                SubPage.DOWNLOAD_QUEUE -> DownloadQueueHistoryPage(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    onBack = { viewModel.navigateBack() },
                                    showSettingsSheet = showVideoDownloadSettingsSheet,
                                    onDismissSettingsSheet = { showVideoDownloadSettingsSheet = false }
                                )
                                SubPage.SHARE_RECEIVE -> ShareReceivePage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.EQUALIZER -> {
                                    val eqPlaybackState by viewModel.playbackState.collectAsState()
                                    EqualizerSubPage(viewModel = viewModel, uiState = uiState, playbackState = eqPlaybackState, onBack = { viewModel.navigateBack() })
                                }
                                SubPage.SUBTITLE_SYNC -> {
                                    val subPlaybackState by viewModel.playbackState.collectAsState()
                                    SubtitleSyncSubPage(viewModel = viewModel, playbackState = subPlaybackState, onBack = { viewModel.navigateBack() })
                                }
                                SubPage.CHAPTER_VIDEOS -> ChapterVideosPage(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    allVideos = videos,
                                    onBack = { viewModel.navigateBack() }
                                )
                                SubPage.PLAYLISTS -> PlaylistsPage(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    allVideos = videos,
                                    allAudios = audios,
                                    onBack = { viewModel.navigateBack() }
                                )
                                SubPage.PRIVATE_VIDEOS -> PrivateVideosPage(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    hiddenVideos = hiddenVideos,
                                    allVideos = videos,
                                    onBack = { viewModel.navigateBack() }
                                )
                                SubPage.VIDEO_RECORDER_FILTERS -> VideoRecorderFiltersPage(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    allVideos = videos,
                                    onBack = { viewModel.navigateBack() }
                                )
                                SubPage.AUDIO_TAG_EDITOR -> AudioTagEditorPage(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    allAudios = audios,
                                    onBack = { viewModel.navigateBack() }
                                )
                                SubPage.SETTINGS_ADVANCED -> AdvancedCodecSettingsPage(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    onBack = { viewModel.navigateBack() }
                                )
                                SubPage.SETTINGS_THEME_ACCENT -> ThemeAccentSubPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_BADGES_UI -> BadgesUiSubPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_SUBTITLE_STYLE -> SubtitleStyleSubPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_PLAYBACK_BEHAVIOR -> PlaybackBehaviorSubPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_CODECS_35 -> Codecs35SubPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_DECODER_PRIORITY -> DecoderPrioritySubPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_HDR_COLOR -> HdrColorSubPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_VIDEO_FILTERS -> VideoFiltersSubPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_AUDIO_DSP -> {
                                    val dspPlaybackState by viewModel.playbackState.collectAsState()
                                    AudioDspSubPage(viewModel = viewModel, uiState = uiState, playbackState = dspPlaybackState, onBack = { viewModel.navigateBack() })
                                }
                                SubPage.SETTINGS_AUDIO_OUTPUT -> {
                                    val outPlaybackState by viewModel.playbackState.collectAsState()
                                    AudioOutputSubPage(viewModel = viewModel, uiState = uiState, playbackState = outPlaybackState, onBack = { viewModel.navigateBack() })
                                }
                                SubPage.SETTINGS_LANGUAGES -> LanguagesSubPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_STARTUP -> StartupSubPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_NETWORK_PRO -> NetworkProSubPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.TOOLS_CASTING -> CastingToolPage(viewModel = viewModel, uiState = uiState, allVideos = videos, allAudios = audios, onBack = { viewModel.navigateBack() })
                                SubPage.TOOLS_BATCH_RENAME -> BatchRenameMovePage(viewModel = viewModel, allVideos = videos, allAudios = audios, onBack = { viewModel.navigateBack() })
                                SubPage.TOOLS_FILE_HASH -> FileHashCheckerPage(allVideos = videos, allAudios = audios, onBack = { viewModel.navigateBack() })
                                SubPage.TOOLS_LOG_VIEWER -> LogViewerCrashReportPage(onBack = { viewModel.navigateBack() })
                                SubPage.TOOLS_MP4_TO_MP3 -> Mp4ToMp3ConverterPage(
                                    viewModel = viewModel,
                                    allVideos = videos,
                                    playlists = uiState.userPlaylists,
                                    onBack = { viewModel.navigateBack() }
                                )
                                SubPage.TOOLS_AUDIO_SPLITTER -> AudioSplitterPage(viewModel = viewModel, allAudios = audios, onBack = { viewModel.navigateBack() })
                                SubPage.TOOLS_SELF_DESTRUCT_SHARE -> SelfDestructSharePage(viewModel = viewModel, allVideos = videos, allAudios = audios, onBack = { viewModel.navigateBack() })
                                SubPage.SETTINGS_CLOUD_BACKUP -> CloudAndBackupSettingsPage(viewModel = viewModel, uiState = uiState, onBack = { viewModel.navigateBack() })
                                SubPage.SHORTS_GRID -> ShortsGridPage(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    allVideos = videos,
                                    onBack = { viewModel.navigateBack() }
                                )
                                SubPage.NONE -> Unit
                            }
                        }
                    }

                    val hasActiveLandscapeAudio = showSideNavRail &&
                        uiState.isMiniPlayerEnabled &&
                        !uiState.isVideoPlayerFullscreen &&
                        !uiState.isStoryViewerOpen &&
                        playbackTransport.currentItem?.mediaType == MediaType.AUDIO &&
                        uiState.currentSubPage == SubPage.NONE
                    if (hasActiveLandscapeAudio) {
                        com.kclab.kcplayer.ui.components.LandscapeCircleMiniPlayer(
                            playbackTransport = playbackTransport,
                            playbackProgressFlow = viewModel.playbackProgress,
                            isExpanded = isMiniPlayerExpanded,
                            onSetExpanded = setMiniPlayerExpanded,
                            onTogglePlayPause = { viewModel.playbackManager.togglePlayPause() },
                            onNext = { viewModel.playbackManager.playNext() },
                            onPrevious = { viewModel.playbackManager.playPrevious() },
                            onOpenFullScreen = { viewModel.openAudioPlayer() },
                            onDismissPlayback = { viewModel.dismissMiniPlayer() },
                            modifier = Modifier.align(
                                if (isMiniPlayerExpanded) Alignment.BottomCenter
                                else if (uiState.landscapeTabPosition == "RIGHT") Alignment.BottomStart
                                else Alignment.BottomEnd
                            )
                        )
                    }

                    if (uiState.useFloatingNavBar &&
                        !showSideNavRail &&
                        !uiState.isVideoPlayerFullscreen &&
                        !uiState.isStoryViewerOpen &&
                        uiState.currentSubPage == SubPage.NONE
                    ) {
                        val hasActiveAudioFloating = uiState.isMiniPlayerEnabled &&
                            playbackTransport.currentItem?.mediaType == MediaType.AUDIO
                        val isVideoFolderViewFloating = uiState.isFolderLayoutLocked || videoSubTab == VideoFilterSubTab.FOLDERS || uiState.currentSection == HomeSection.FOLDERS

                        com.kclab.kcplayer.ui.components.FloatingRightCornerMiniDisc(
                            playbackTransport = playbackTransport,
                            playbackProgressFlow = viewModel.playbackProgress,
                            visible = hasActiveAudioFloating && !isMiniPlayerExpanded,
                            onExpandMiniBar = { setMiniPlayerExpanded(true) },
                            onOpenFullScreen = { viewModel.openAudioPlayer() },
                            onTogglePlayPause = { viewModel.playbackManager.togglePlayPause() },
                            onNext = { viewModel.playbackManager.playNext() },
                            onPrevious = { viewModel.playbackManager.playPrevious() },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(
                                    end = 14.dp,
                                    bottom = (uiState.floatingNavBottomMarginDp + 140).dp
                                )
                        )

                        com.kclab.kcplayer.ui.components.KCMorphingBottomBar(
                            currentSection = activeTab.toHomeSection(uiState.isFolderLayoutLocked),
                            onSelectSection = onSelectTabSection,
                            playbackTransport = playbackTransport,
                            playbackProgressFlow = viewModel.playbackProgress,
                            hasActiveAudio = hasActiveAudioFloating,
                            isLandscape = isLandscape,
                            showSideNavRail = false,
                            isExpandedMiniBar = isMiniPlayerExpanded,
                            onSetExpandedMiniBar = setMiniPlayerExpanded,
                            onTogglePlayPause = { viewModel.playbackManager.togglePlayPause() },
                            onNext = { viewModel.playbackManager.playNext() },
                            onPrevious = { viewModel.playbackManager.playPrevious() },
                            onOpenFullScreen = { viewModel.openAudioPlayer() },
                            onDismissPlayback = { viewModel.dismissMiniPlayer() },
                            isVideoFolderView = isVideoFolderViewFloating,
                            isFloatingNavBar = true,
                            floatingNavGlassStyle = uiState.floatingNavGlassStyle,
                            floatingNavOpacity = uiState.floatingNavOpacity,
                            floatingNavBottomMarginDp = uiState.floatingNavBottomMarginDp,
                            floatingNavHorizontalMarginDp = uiState.floatingNavHorizontalMarginDp,
                            floatingNavCornerRadiusDp = uiState.floatingNavCornerRadiusDp,
                            floatingNavShowLabels = uiState.floatingNavShowLabels,
                            navBarHeightDp = 58,
                            showActivePill = false,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    // Persistent background MP4-to-MP3 conversion status pill (visible even after navigating back)
                    val mp3ConvState by viewModel.mp3ConversionState.collectAsState()
                    val showMp3Banner = (mp3ConvState.isConverting || !mp3ConvState.lastCompletedMessage.isNullOrBlank()) &&
                        uiState.currentSubPage != SubPage.TOOLS_MP4_TO_MP3 &&
                        !uiState.isVideoPlayerFullscreen &&
                        !uiState.isStoryViewerOpen
                    if (showMp3Banner) {
                        val bottomClearance = when {
                            uiState.currentSubPage != SubPage.NONE -> 16.dp
                            uiState.useFloatingNavBar && !showSideNavRail -> (uiState.floatingNavBottomMarginDp + 82).dp
                            else -> 16.dp
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = kcColors.card.copy(alpha = 0.96f),
                            border = BorderStroke(
                                1.dp,
                                if (mp3ConvState.isConverting) kcColors.accent.copy(alpha = 0.45f)
                                else kcColors.iosGreen.copy(alpha = 0.45f)
                            ),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(start = 14.dp, end = 14.dp, bottom = bottomClearance)
                                .fillMaxWidth()
                                .widthIn(max = 540.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    viewModel.navigateToSubPage(SubPage.TOOLS_MP4_TO_MP3)
                                }
                                .testTag("floating_mp3_conversion_banner")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(
                                                (if (mp3ConvState.isConverting) kcColors.accent else kcColors.iosGreen)
                                                    .copy(alpha = 0.16f)
                                            )
                                    ) {
                                        val bannerThumb = if (mp3ConvState.isConverting) {
                                            mp3ConvState.currentFileThumbnailUri
                                        } else {
                                            mp3ConvState.results.firstOrNull()?.thumbnailUri.orEmpty()
                                        }
                                        if (bannerThumb.isNotBlank()) {
                                            com.kclab.kcplayer.ui.components.VideoThumbnail(
                                                uri = remember(bannerThumb) { android.net.Uri.parse(bannerThumb) },
                                                mediaId = bannerThumb.hashCode().toLong(),
                                                filePath = bannerThumb,
                                                customThumbnailUri = if (bannerThumb.startsWith("http") || bannerThumb.endsWith(".jpg") || bannerThumb.endsWith(".png")) {
                                                    bannerThumb
                                                } else {
                                                    ""
                                                },
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (mp3ConvState.isConverting) AppIcons.MusicNote else AppIcons.CheckCircle,
                                                contentDescription = "Audio Conversion",
                                                tint = if (mp3ConvState.isConverting) kcColors.accent else kcColors.iosGreen,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (mp3ConvState.isConverting) {
                                                "Converting (${mp3ConvState.currentFileIndex}/${mp3ConvState.totalFilesCount}) • ${(mp3ConvState.currentFileProgress * 100).toInt()}%"
                                            } else {
                                                mp3ConvState.lastCompletedMessage.orEmpty()
                                            },
                                            color = kcColors.text,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (mp3ConvState.isConverting) {
                                                mp3ConvState.currentFileTitle
                                            } else {
                                                "Tap to view converted audio"
                                            },
                                            color = kcColors.muted,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (mp3ConvState.isConverting) {
                                                viewModel.cancelMp3Conversion()
                                            } else {
                                                viewModel.dismissMp3CompletedMessage()
                                            }
                                        },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("floating_mp3_banner_action")
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Close,
                                            contentDescription = if (mp3ConvState.isConverting) "Cancel Conversion" else "Dismiss",
                                            tint = kcColors.muted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (mp3ConvState.isConverting) {
                                    androidx.compose.material3.LinearProgressIndicator(
                                        progress = { mp3ConvState.overallProgress.coerceIn(0f, 1f) },
                                        color = kcColors.accent,
                                        trackColor = kcColors.card2,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(KCShapes.Pill)
                                    )
                                }
                            }
                        }
                    }
                }

                if (showSideNavRail && uiState.landscapeTabPosition == "RIGHT") {
                    KCLandscapeSideNavRail(
                        currentSection = activeTab.toHomeSection(uiState.isFolderLayoutLocked),
                        onSelectSection = onSelectTabSection,
                        isRightSide = true,
                        isMusicPlaying = playbackTransport.currentItem?.mediaType == MediaType.AUDIO && playbackTransport.isPlaying,
                        isVideoFolderView = isVideoFolderViewRail,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
        }
    }

    if (showRatingDialog) {
        val dlgColors = KCTheme.colors
        com.kclab.kcplayer.ui.components.IosAlertSheet(
            onDismissRequest = { showRatingDialog = false },
            icon = {
                Icon(AppIcons.Star, contentDescription = null, tint = dlgColors.text, modifier = Modifier.size(24.dp))
            },
            title = {
                Text("Rate KC Player", fontWeight = FontWeight.Bold, color = dlgColors.text, fontSize = 20.sp, letterSpacing = (-0.3).sp)
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Enjoying KC Player? Give us a 5-star rating to support future updates!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = dlgColors.muted,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(5) {
                            Icon(AppIcons.Star, contentDescription = null, tint = dlgColors.text, modifier = Modifier.size(26.dp))
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showRatingDialog = false },
                    shape = KCShapes.Pill,
                    colors = ButtonDefaults.buttonColors(containerColor = dlgColors.accent, contentColor = dlgColors.onAccent)
                ) {
                    Text("Rate 5 Stars", color = dlgColors.onAccent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRatingDialog = false }) {
                    Text("Maybe Later", color = dlgColors.muted, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    videoToDelete?.let { video ->
        val dlgColors = KCTheme.colors
        com.kclab.kcplayer.ui.components.IosAlertSheet(
            onDismissRequest = { videoToDelete = null },
            icon = { Icon(AppIcons.Delete, contentDescription = null, tint = dlgColors.text, modifier = Modifier.size(22.dp)) },
            title = { Text("Delete this video?", color = dlgColors.text, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = (-0.3).sp) },
            text = {
                Text(
                    "Are you sure you want to delete '${video.title}'? This action cannot be undone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = dlgColors.muted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteVideo(video)
                        videoToDelete = null
                    },
                    shape = KCShapes.Pill,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF453A))
                ) {
                    Text("Delete", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { videoToDelete = null }) {
                    Text("Cancel", color = dlgColors.muted, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    videoToRename?.let { video ->
        val dlgColors = KCTheme.colors
        com.kclab.kcplayer.ui.components.IosAlertSheet(
            onDismissRequest = { videoToRename = null },
            icon = { Icon(AppIcons.Edit, contentDescription = null, tint = dlgColors.text, modifier = Modifier.size(22.dp)) },
            title = { Text("Rename Media", color = dlgColors.text, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = (-0.3).sp) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Media Name") },
                    singleLine = true,
                    shape = KCShapes.TextField,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = renameText.trim()
                        if (trimmed.isNotBlank()) {
                            viewModel.renameMediaItem(video, trimmed)
                        }
                        videoToRename = null
                    },
                    shape = KCShapes.Pill,
                    colors = ButtonDefaults.buttonColors(containerColor = dlgColors.accent, contentColor = dlgColors.onAccent)
                ) {
                    Text("Save", color = dlgColors.onAccent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { videoToRename = null }) {
                    Text("Cancel", color = dlgColors.muted, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    mediaForAddToPlaylist?.let { targetMedia ->
        AddToPlaylistDialog(
            media = targetMedia,
            playlists = uiState.userPlaylists,
            onDismiss = { mediaForAddToPlaylist = null },
            onSelectMoreFromList = {
                if (activeTab == HomeTabKey.MUSIC) {
                    if (!musicTabState.selectedMediaIds.contains(targetMedia.id)) {
                        musicTabViewModel.toggleMediaSelection(targetMedia.id)
                    }
                } else {
                    if (!videoTabState.selectedMediaIds.contains(targetMedia.id)) {
                        videoTabViewModel.toggleMediaSelection(targetMedia.id)
                    }
                }
                mediaForAddToPlaylist = null
            },
            onSelectPlaylist = { playlistId ->
                viewModel.addMediaToPlaylist(playlistId, targetMedia.id)
                mediaForAddToPlaylist = null
            },
            onCreateAndAdd = { newName ->
                viewModel.addMediaToNewPlaylist(newName, targetMedia.id)
                mediaForAddToPlaylist = null
            }
        )
    }

    if (showBatchAddToPlaylistDialog && activeSelectedMediaIds.isNotEmpty()) {
        val selectedIds = activeSelectedMediaIds.toList()
        val firstSelectedItem = remember(selectedIds, videos, audios) {
            (videos + audios).firstOrNull { it.id in activeSelectedMediaIds }
        }
        if (firstSelectedItem != null) {
            AddToPlaylistDialog(
                media = firstSelectedItem,
                selectedCount = selectedIds.size,
                playlists = uiState.userPlaylists,
                onDismiss = { showBatchAddToPlaylistDialog = false },
                onSelectPlaylist = { playlistId ->
                    selectedIds.forEach { id ->
                        viewModel.addMediaToPlaylist(playlistId, id)
                    }
                    showBatchAddToPlaylistDialog = false
                    clearActiveSelections()
                },
                onCreateAndAdd = { newName ->
                    viewModel.createPlaylist(newName, selectedIds)
                    showBatchAddToPlaylistDialog = false
                    clearActiveSelections()
                }
            )
        }
    }

    uiState.pendingVideoLockTarget?.let { targetVideo ->
        VideoLockAuthDialog(
            video = targetVideo,
            action = uiState.pendingVideoLockAction,
            onDismiss = { viewModel.dismissVideoLockDialog() },
            onAuthenticated = { newPass, expiryDurationMs, maxPlays ->
                viewModel.completeVideoLockAction(
                    newPasswordIfConfigured = newPass.orEmpty(),
                    expiryDurationMs = expiryDurationMs,
                    maxPlays = maxPlays
                )
            }
        )
    }

    if (profileMenuExpanded) {
        QuickSettingsDialog(
            viewModel = viewModel,
            uiState = uiState,
            videoSubTab = videoSubTab,
            onSelectVideoSubTab = onUpdateVideoSubTab,
            audioSubTab = audioSubTab,
            onSelectAudioSubTab = { musicTabViewModel.setSubTab(it.name) },
            activeVideoFolder = if (activeTab == HomeTabKey.VIDEO) videoTabState.currentFolderPath else null,
            activeMusicCategory = if (activeTab == HomeTabKey.MUSIC) musicTabState.currentCategoryValue else null,
            onExitVideoFolder = {
                videoTabViewModel.navigateUpFolder()
                viewModel.selectFolder(videoTabViewModel.state.value.currentFolderPath)
            },
            hasActiveAudioItem = playbackTransport.currentItem?.mediaType == MediaType.AUDIO,
            isMiniPlayerExpanded = isMiniPlayerExpanded,
            onSetMiniPlayerExpanded = setMiniPlayerExpanded,
            showVideoTopBarQShot = showVideoTopBarQShot,
            showVideoTopBarHistory = showVideoTopBarHistory,
            showVideoTopBarStream = showVideoTopBarStream,
            showVideoTopBarSearch = showVideoTopBarSearch,
            onUpdateVideoTopBarIcons = { qshot, history, stream, search ->
                showVideoTopBarQShot = qshot
                showVideoTopBarHistory = history
                showVideoTopBarStream = stream
                showVideoTopBarSearch = search
                topBarPrefs.edit()
                    .putBoolean("show_qshot", qshot)
                    .putBoolean("show_history", history)
                    .putBoolean("show_stream", stream)
                    .putBoolean("show_search_v2", search)
                    .apply()
            },
            isRearrangingTools = isRearrangingTools,
            onToggleRearrangeTools = { toolsTabViewModel.setRearranging(!isRearrangingTools) },
            onDismiss = { profileMenuExpanded = false }
        )
    }
}
