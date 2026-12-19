package com.kclab.kcplayer

import com.kclab.kcplayer.ui.theme.AppIcons

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import com.kclab.kcplayer.data.model.MediaType
import com.kclab.kcplayer.data.model.StartupBehavior
import androidx.annotation.RequiresApi
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.kclab.kcplayer.player.FloatingPopupService
import androidx.activity.viewModels
import com.kclab.kcplayer.ui.tabs.HomeTabCoordinatorViewModel
import com.kclab.kcplayer.ui.tabs.HomeTabKey
import com.kclab.kcplayer.ui.tabs.MusicTabViewModel
import com.kclab.kcplayer.ui.tabs.SettingsTabViewModel
import com.kclab.kcplayer.ui.tabs.ToolsTabViewModel
import com.kclab.kcplayer.ui.tabs.VideoTabViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.kclab.kcplayer.ui.components.AudioTrackDialog
import com.kclab.kcplayer.ui.components.EqualizerDialog
import com.kclab.kcplayer.ui.components.GestureSensitivityDialog
import com.kclab.kcplayer.ui.components.NetworkStreamDialog
import com.kclab.kcplayer.ui.components.QueueManagerSheet
import com.kclab.kcplayer.ui.components.SaveNamedQueueDialog
import com.kclab.kcplayer.ui.components.SubtitleSyncDialog
import com.kclab.kcplayer.ui.components.VideoInfoDialog
import com.kclab.kcplayer.ui.screens.AudioPlayerScreen
import com.kclab.kcplayer.ui.screens.HomeScreen
import com.kclab.kcplayer.ui.screens.StoryViewerScreen
import com.kclab.kcplayer.ui.screens.VideoPlayerScreen
import androidx.compose.ui.draw.clip
import com.kclab.kcplayer.ui.theme.KCPlayerTheme
import com.kclab.kcplayer.ui.theme.KCShapes

class MainActivity : ComponentActivity() {
    private val viewModel: KCPlayerViewModel by viewModels()
    private val tabCoordinator: HomeTabCoordinatorViewModel by viewModels()
    private val videoTabViewModel: VideoTabViewModel by viewModels()
    private val musicTabViewModel: MusicTabViewModel by viewModels()
    private val toolsTabViewModel: ToolsTabViewModel by viewModels()
    private val settingsTabViewModel: SettingsTabViewModel by viewModels()

    companion object {
        private const val ACTION_PIP_PLAY_PAUSE = "com.kclab.kcplayer.PIP_PLAY_PAUSE"
        private const val ACTION_PIP_NEXT = "com.kclab.kcplayer.PIP_NEXT"
        private const val ACTION_PIP_PREV = "com.kclab.kcplayer.PIP_PREV"
    }

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_PLAY_PAUSE -> viewModel.playbackManager.togglePlayPause()
                ACTION_PIP_NEXT -> viewModel.playbackManager.playNext()
                ACTION_PIP_PREV -> viewModel.playbackManager.playPrevious()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_NEXT)
            addAction(ACTION_PIP_PREV)
        }
        androidx.core.content.ContextCompat.registerReceiver(
            this,
            pipReceiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )

        // Single unified OnBackPressedCallback on OnBackPressedDispatcher (no deprecated onBackPressed).
        // Follows exact priority order strictly on the active tab without mutating other tabs' state.
        fun shouldInterceptBack(): Boolean {
            val state = viewModel.uiState.value
            if ((state.isVideoPlayerFullscreen && !state.isInPipMode) ||
                state.isStoryViewerOpen ||
                state.isAudioPlayerOpen ||
                state.currentSubPage != SubPage.NONE
            ) {
                return true
            }
            val activeTab = tabCoordinator.currentTab.value
            val hasActiveTabBackAction = when (activeTab) {
                HomeTabKey.VIDEO -> {
                    val vs = videoTabViewModel.state.value
                    vs.hasSelection || vs.hasActiveSearch || vs.isInsideFolder ||
                        state.selectedMediaIds.isNotEmpty() || state.selectedFolderNames.isNotEmpty()
                }
                HomeTabKey.MUSIC -> {
                    val ms = musicTabViewModel.state.value
                    ms.hasSelection || ms.hasActiveSearch || ms.isInsideFolderOrCategory
                }
                HomeTabKey.TOOLS -> {
                    val ts = toolsTabViewModel.state.value
                    ts.isRearranging || ts.hasActiveSearch
                }
                HomeTabKey.SETTINGS -> {
                    settingsTabViewModel.state.value.hasActiveSearch
                }
            }
            return hasActiveTabBackAction || activeTab != HomeTabKey.VIDEO
        }

        val unifiedBackCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                val state = viewModel.uiState.value
                // Fullscreen overlays / SubPages fallback (child BackHandlers still take precedence when active)
                when {
                    state.isVideoPlayerFullscreen && !state.isInPipMode -> {
                        viewModel.closeVideoPlayer()
                        return
                    }
                    state.isStoryViewerOpen -> {
                        viewModel.closeStoryViewer()
                        return
                    }
                    state.isAudioPlayerOpen -> {
                        viewModel.closeAudioPlayer()
                        return
                    }
                    state.currentSubPage != SubPage.NONE -> {
                        viewModel.navigateBack()
                        return
                    }
                }

                // Active tab ONLY, in strict priority order:
                // (a) Selection mode -> clear selection (or stop Tools rearrange)
                // (b) Search open / non-empty -> close search & clear query
                // (c) Inside a folder/category -> go up 1 level
                // (d) Not on first tab (VIDEO) -> switch to first tab without resetting departed tab
                // (e) Otherwise -> disabled callback lets system exit cleanly
                val activeTab = tabCoordinator.currentTab.value
                val handledOnActiveTab = when (activeTab) {
                    HomeTabKey.VIDEO -> {
                        val vs = videoTabViewModel.state.value
                        when {
                            vs.hasSelection || state.selectedMediaIds.isNotEmpty() || state.selectedFolderNames.isNotEmpty() -> {
                                videoTabViewModel.clearAllSelections()
                                viewModel.clearSelection()
                                viewModel.clearFolderSelection()
                                true
                            }
                            vs.hasActiveSearch -> {
                                videoTabViewModel.closeSearch()
                                true
                            }
                            vs.isInsideFolder -> {
                                videoTabViewModel.navigateUpFolder()
                                viewModel.selectFolder(videoTabViewModel.state.value.currentFolderPath)
                                true
                            }
                            else -> false
                        }
                    }
                    HomeTabKey.MUSIC -> {
                        val ms = musicTabViewModel.state.value
                        when {
                            ms.hasSelection -> {
                                musicTabViewModel.clearAllSelections()
                                true
                            }
                            ms.hasActiveSearch -> {
                                musicTabViewModel.closeSearch()
                                true
                            }
                            ms.isInsideFolderOrCategory -> {
                                musicTabViewModel.navigateUpCategory()
                                true
                            }
                            else -> false
                        }
                    }
                    HomeTabKey.TOOLS -> {
                        val ts = toolsTabViewModel.state.value
                        when {
                            ts.isRearranging -> {
                                toolsTabViewModel.stopRearranging()
                                true
                            }
                            ts.hasActiveSearch -> {
                                toolsTabViewModel.closeSearch()
                                true
                            }
                            else -> false
                        }
                    }
                    HomeTabKey.SETTINGS -> {
                        val ss = settingsTabViewModel.state.value
                        if (ss.hasActiveSearch) {
                            settingsTabViewModel.closeSearch()
                            true
                        } else {
                            false
                        }
                    }
                }
                if (handledOnActiveTab) return

                if (activeTab != HomeTabKey.VIDEO) {
                    tabCoordinator.selectTab(HomeTabKey.VIDEO)
                    viewModel.setSection(HomeTabKey.VIDEO.toHomeSection(state.isFolderLayoutLocked))
                    return
                }

                // Fallback: disable and delegate to system exit
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
            }
        }
        onBackPressedDispatcher.addCallback(this, unifiedBackCallback)

        val tabStateTrigger = combine(
            tabCoordinator.currentTab,
            videoTabViewModel.state,
            musicTabViewModel.state,
            toolsTabViewModel.state,
            settingsTabViewModel.state
        ) { tab, _, _, _, _ -> tab }

        lifecycleScope.launch {
            combine(viewModel.uiState, tabStateTrigger) { _, _ ->
                shouldInterceptBack()
            }.collect { enabled ->
                unifiedBackCallback.isEnabled = enabled
            }
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val playbackTransport by viewModel.playbackTransport.collectAsStateWithLifecycle()
            val videos by viewModel.allVideos.collectAsStateWithLifecycle()
            val favoriteVideos by viewModel.favoriteVideos.collectAsStateWithLifecycle()
            val continueWatchingVideos by viewModel.continueWatchingVideos.collectAsStateWithLifecycle()
            val videoHistory by viewModel.videoHistory.collectAsStateWithLifecycle()
            val audios by viewModel.allAudios.collectAsStateWithLifecycle()
            val favoriteAudios by viewModel.favoriteAudios.collectAsStateWithLifecycle()

            val subtitlePickerLauncher = rememberLauncherForActivityResult(
                contract = com.kclab.kcplayer.util.SystemPermissionHelper.OpenDocumentFromGeneralStorage()
            ) { uri ->
                uri?.let {
                    try {
                        contentResolver.takePersistableUriPermission(
                            it,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (_: Exception) {}
                    viewModel.loadExternalSubtitle(it)
                }
            }

            val startupFilePickerLauncher = rememberLauncherForActivityResult(
                contract = com.kclab.kcplayer.util.SystemPermissionHelper.OpenDocumentFromGeneralStorage()
            ) { uri ->
                uri?.let {
                    try {
                        contentResolver.takePersistableUriPermission(
                            it,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (_: Exception) {}
                    viewModel.importUri(it)
                }
            }

            val deleteIntentSenderLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { result ->
                viewModel.onSystemDeleteApproved(result.resultCode == RESULT_OK)
            }

            LaunchedEffect(uiState.pendingDeleteIntentSender) {
                val sender = uiState.pendingDeleteIntentSender
                if (sender != null) {
                    runCatching {
                        deleteIntentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
                    }.onFailure {
                        viewModel.onSystemDeleteApproved(false)
                    }
                }
            }

            val expandPopupTick by FloatingPopupService.expandToFullscreenTrigger.collectAsStateWithLifecycle()
            val closedPopupTick by FloatingPopupService.closedTrigger.collectAsStateWithLifecycle()

            LaunchedEffect(expandPopupTick) {
                if (expandPopupTick > 0L) {
                    viewModel.closeFloatingVideoPopup(expandToFullscreen = true)
                }
            }

            LaunchedEffect(closedPopupTick) {
                if (closedPopupTick > 0L) {
                    viewModel.closeFloatingVideoPopup(expandToFullscreen = false)
                }
            }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted && playbackTransport.currentItem != null) {
                    com.kclab.kcplayer.player.KCPlaybackService.requestRefresh()
                }
            }

            var hasRequestedNotifPermission by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(false)
            }

            LaunchedEffect(playbackTransport.currentItem?.id) {
                if (playbackTransport.currentItem != null &&
                    !hasRequestedNotifPermission &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !com.kclab.kcplayer.util.SystemPermissionHelper.hasNotificationsPermission(this@MainActivity)
                ) {
                    hasRequestedNotifPermission = true
                    runCatching {
                        notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            LaunchedEffect(Unit) {
                handleIncomingIntent(intent)
            }

            // Proactively sync PiP params (including Android 12+ Auto-PiP on Home gesture when video is playing)
            LaunchedEffect(
                playbackTransport.isPlaying,
                uiState.isInPipMode,
                uiState.isVideoPlayerFullscreen,
                uiState.autoPipEnabled
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val shouldAutoEnter = uiState.autoPipEnabled &&
                        uiState.isVideoPlayerFullscreen &&
                        playbackTransport.isPlaying &&
                        playbackTransport.currentItem?.mediaType == MediaType.VIDEO
                    if (uiState.isInPipMode || uiState.isVideoPlayerFullscreen || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        updatePipParams(
                            isPlaying = playbackTransport.isPlaying,
                            autoEnterEnabled = shouldAutoEnter
                        )
                    }
                }
            }

            // Apply Window HDR ColorMode when HDR / Dolby Vision is enabled during fullscreen video
            LaunchedEffect(uiState.isVideoPlayerFullscreen, uiState.videoEnhancerConfig.hdrEnabled) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    window.colorMode = if (uiState.isVideoPlayerFullscreen && uiState.videoEnhancerConfig.hdrEnabled) {
                        ActivityInfo.COLOR_MODE_HDR
                    } else {
                        ActivityInfo.COLOR_MODE_DEFAULT
                    }
                }
            }

            // Execute configured Startup Behavior once media library is ready
            LaunchedEffect(videos.size, uiState.startupBehavior) {
                if (uiState.startupBehavior == StartupBehavior.OPEN_FILE_DIALOG || videos.isNotEmpty()) {
                    viewModel.applyStartupBehaviorOnLaunch()
                }
            }

            LaunchedEffect(uiState.shouldTriggerStartupFileDialog) {
                if (uiState.shouldTriggerStartupFileDialog) {
                    viewModel.consumeStartupFileDialog()
                    startupFilePickerLauncher.launch(arrayOf("video/*", "audio/*"))
                }
            }

            KCPlayerTheme(
                themeMode = uiState.themeMode,
                amoledBlack = uiState.amoledBlackEnabled,
                accentColor = uiState.accentColor,
                gradientColor = uiState.gradientColor,
                customAccentHex = uiState.customAccentHex,
                customGradientStartHex = uiState.customGradientStartHex,
                customGradientEndHex = uiState.customGradientEndHex,
                forceBlackSystemBars = uiState.isVideoPlayerFullscreen || uiState.isStoryViewerOpen,
                playerTheme = uiState.selectedTheme,
                appLanguage = uiState.appLanguage,
                appFontKey = "plus_jakarta",
                appFontScale = 1.0f
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = com.kclab.kcplayer.ui.theme.KCTheme.colors.bg
                ) {
                    androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
                        HomeScreen(
                            viewModel = viewModel,
                            uiState = uiState,
                            playbackTransport = playbackTransport,
                            videos = videos,
                            favoriteVideos = favoriteVideos,
                            continueWatchingVideos = continueWatchingVideos,
                            videoHistory = videoHistory,
                            audios = audios,
                            favoriteAudios = favoriteAudios,
                            tabCoordinator = tabCoordinator,
                            videoTabViewModel = videoTabViewModel,
                            musicTabViewModel = musicTabViewModel,
                            toolsTabViewModel = toolsTabViewModel,
                            settingsTabViewModel = settingsTabViewModel
                        )

                        if (uiState.isAudioPlayerOpen) {
                            androidx.compose.foundation.layout.Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(
                                        interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                        indication = null,
                                        onClick = {}
                                    )
                            ) {
                                val audioPlaybackState by viewModel.playbackState.collectAsStateWithLifecycle()
                                AudioPlayerScreen(
                                    viewModel = viewModel,
                                    playbackState = audioPlaybackState,
                                    visualizerStyle = uiState.visualizerStyle,
                                    onBack = { viewModel.closeAudioPlayer() }
                                )
                            }
                        }

                        if (uiState.isStoryViewerOpen) {
                            androidx.compose.foundation.layout.Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(
                                        interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                        indication = null,
                                        onClick = {}
                                    )
                            ) {
                                StoryViewerScreen(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    onClose = { viewModel.closeStoryViewer() }
                                )
                            }
                        }

                        if (uiState.isVideoPlayerFullscreen) {
                            androidx.compose.foundation.layout.Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(
                                        interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                        indication = null,
                                        onClick = {}
                                    )
                            ) {
                                val videoPlaybackState by viewModel.playbackState.collectAsStateWithLifecycle()
                                VideoPlayerScreen(
                                    viewModel = viewModel,
                                    playbackState = videoPlaybackState,
                                    isLocked = uiState.isScreenLocked,
                                    brightness = uiState.brightnessPercent,
                                    volume = uiState.volumePercent,
                                    isInPipMode = uiState.isInPipMode,
                                    onEnterPip = { viewModel.openFloatingVideoPopup() },
                                    onBack = { viewModel.closeVideoPlayer() }
                                )
                            }
                        }

                        // In-App Draggable Floating Video Popup Player on Homepage
                        if (uiState.isFloatingVideoPopupActive &&
                            !uiState.isVideoPlayerFullscreen &&
                            playbackTransport.currentItem?.mediaType == MediaType.VIDEO
                        ) {
                            val popupPlaybackState by viewModel.playbackState.collectAsStateWithLifecycle()
                            FloatingVideoPopupOverlay(
                                viewModel = viewModel,
                                playbackState = popupPlaybackState,
                                onExpandFullscreen = { viewModel.closeFloatingVideoPopup(expandToFullscreen = true) },
                                onClose = { viewModel.closeFloatingVideoPopup(expandToFullscreen = false) }
                            )
                        }
                    }

                    // Global Modal Sheets & Dialogs (only when NOT in PiP)
                    if (!uiState.isInPipMode) {
                        if (uiState.isQueueManagerVisible) {
                            val queueVideos by viewModel.allVideos.collectAsStateWithLifecycle()
                            QueueManagerSheet(
                                activeQueue = uiState.activeQueue,
                                currentPlayingItemId = playbackTransport.currentItem?.id,
                                allVideos = queueVideos,
                                onDismiss = { viewModel.setQueueManagerVisible(false) },
                                onPlayItem = { viewModel.playQueueItem(it) },
                                onRemoveItem = { viewModel.removeItemFromActiveQueue(it) },
                                onMoveItem = { from, to -> viewModel.reorderActiveQueue(from, to) },
                                onClearQueue = { viewModel.clearActiveQueue() },
                                onOpenSaveQueueDialog = {
                                    viewModel.setQueueManagerVisible(false)
                                    viewModel.setSaveQueueDialogVisible(true)
                                }
                            )
                        }

                        if (uiState.isSaveQueueDialogVisible) {
                            SaveNamedQueueDialog(
                                onDismiss = { viewModel.setSaveQueueDialogVisible(false) },
                                onSave = { name -> viewModel.saveCurrentQueueAs(name) }
                            )
                        }

                        if (uiState.isSubtitleDialogVisible) {
                            val subtitlePlaybackState by viewModel.playbackState.collectAsStateWithLifecycle()
                            SubtitleSyncDialog(
                                config = subtitlePlaybackState.subtitleConfig,
                                availableTracks = subtitlePlaybackState.availableSubtitleTracks,
                                suggestedSubtitlePath = uiState.suggestedSubtitlePath,
                                currentSubtitleText = subtitlePlaybackState.currentSubtitleText,
                                parsedCues = viewModel.playbackManager.getParsedSubtitleCues(),
                                onExportSubtitlesSrt = {
                                    viewModel.exportCurrentSubtitlesAsSrt { msg ->
                                        android.widget.Toast.makeText(this@MainActivity, msg, android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onSeekToCueTimestamp = { posMs ->
                                    viewModel.playbackManager.seekTo(posMs)
                                },
                                onDismiss = { viewModel.setSubtitleDialogVisible(false) },
                                onSelectTrack = { trackIndex ->
                                    viewModel.playbackManager.selectSubtitleTrack(trackIndex)
                                },
                                onUpdateDelay = { delayMs ->
                                    viewModel.playbackManager.setSubtitleDelay(delayMs)
                                },
                                onUpdateTextSize = { sizeSp ->
                                    viewModel.saveLiveSubtitleStyling(textSizeSp = sizeSp)
                                },
                                onUpdateTextColor = { colorArgb ->
                                    viewModel.saveLiveSubtitleStyling(textColorArgb = colorArgb)
                                },
                                onUpdateDynamicColor = { enabled ->
                                    viewModel.playbackManager.setSubtitleDynamicTextColor(enabled)
                                },
                                onUpdateBackgroundOpacity = { opacity ->
                                    viewModel.saveLiveSubtitleStyling(bgOpacity = opacity)
                                },
                                onUpdateOutlineStroke = { enabled ->
                                    viewModel.saveLiveSubtitleStyling(outlineStroke = enabled)
                                },
                                onUpdateVerticalOffsetDp = { offsetDp ->
                                    viewModel.saveLiveSubtitleStyling(verticalOffsetDp = offsetDp)
                                },
                                onToggleDialogueSync = { enabled ->
                                    viewModel.playbackManager.setSubtitleDialogueSync(enabled)
                                },
                                onPrevDialogue = {
                                    viewModel.playbackManager.seekToAdjacentSubtitleCue(-1)
                                },
                                onNextDialogue = {
                                    viewModel.playbackManager.seekToAdjacentSubtitleCue(+1)
                                },
                                onSearchOnlineSubtitles = {
                                    viewModel.setSubtitleDialogVisible(false)
                                    viewModel.openOnlineSubtitleSearch(playbackTransport.currentItem?.title ?: "")
                                },
                                onToggleEnabled = { enabled ->
                                    viewModel.playbackManager.setSubtitleEnabled(enabled)
                                },
                                onPickSubtitleFile = {
                                    subtitlePickerLauncher.launch(arrayOf("*/*"))
                                },
                                onLoadSuggestedSubtitle = { path ->
                                    viewModel.loadSuggestedSubtitle(path)
                                }
                            )
                        }

                        if (uiState.isStreamDialogVisible) {
                            NetworkStreamDialog(
                                onDismiss = { viewModel.setStreamDialogVisible(false) },
                                onPlayStream = { title, url ->
                                    viewModel.playNetworkStream(title, url)
                                }
                            )
                        }

                        LaunchedEffect(uiState.isEqualizerDialogVisible) {
                            if (uiState.isEqualizerDialogVisible) {
                                viewModel.setEqualizerDialogVisible(true)
                            }
                        }

                        if (uiState.isGestureSettingsDialogVisible) {
                            GestureSensitivityDialog(
                                volumeSensitivity = uiState.volumeGestureSensitivity,
                                brightnessSensitivity = uiState.brightnessGestureSensitivity,
                                seekSensitivity = uiState.seekGestureSensitivity,
                                onVolumeSensitivityChanged = { viewModel.setVolumeGestureSensitivity(it) },
                                onBrightnessSensitivityChanged = { viewModel.setBrightnessGestureSensitivity(it) },
                                onSeekSensitivityChanged = { viewModel.setSeekGestureSensitivity(it) },
                                onResetDefaults = { viewModel.resetGestureSensitivity() },
                                onDismiss = { viewModel.setGestureSettingsDialogVisible(false) }
                            )
                        }

                        if (uiState.isAudioTrackDialogVisible) {
                            val trackPlaybackState by viewModel.playbackState.collectAsStateWithLifecycle()
                            AudioTrackDialog(
                                availableTracks = trackPlaybackState.availableAudioTracks,
                                swAudioEnabled = trackPlaybackState.swAudioEnabled,
                                onToggleSwAudio = { enabled ->
                                    viewModel.playbackManager.setSoftwareAudioEnabled(enabled)
                                },
                                onAddExternalAudio = { audioUri ->
                                    viewModel.playbackManager.addExternalAudioTrack(audioUri)
                                    viewModel.setAudioTrackDialogVisible(false)
                                },
                                onDismiss = { viewModel.setAudioTrackDialogVisible(false) },
                                onSelectTrack = { trackIndex ->
                                    viewModel.playbackManager.selectAudioTrack(trackIndex)
                                    viewModel.setAudioTrackDialogVisible(false)
                                }
                            )
                        }

                        val videoForDetails = uiState.selectedVideoForDetails
                        if (uiState.isVideoInfoDialogVisible && videoForDetails != null) {
                            VideoInfoDialog(
                                video = videoForDetails,
                                onDismiss = { viewModel.setVideoInfoDialogVisible(null) }
                            )
                        }

                        if (uiState.isGestureHelpDialogVisible && !uiState.isVideoPlayerFullscreen) {
                            com.kclab.kcplayer.ui.screens.GestureHelpDialog(
                                onDismiss = { viewModel.setGestureHelpDialogVisible(false) }
                            )
                        }

                        val updateInfo = uiState.availableAppUpdate
                        if (uiState.isAppUpdateDialogVisible && updateInfo != null) {
                            val updateTransferState by viewModel.appUpdateTransferState.collectAsStateWithLifecycle()
                            com.kclab.kcplayer.ui.components.InAppUpdateDialog(
                                updateInfo = updateInfo,
                                transferState = updateTransferState,
                                onStartDownload = {
                                    viewModel.downloadAndInstallAppUpdate(
                                        apkUrl = updateInfo.apkDownloadUrl,
                                        versionLabel = updateInfo.latestVersionName
                                    )
                                },
                                onCancelDownload = { viewModel.cancelAppUpdateDownload() },
                                onInstallNow = { viewModel.installReadyAppUpdate() },
                                onOpenInstallPermission = { viewModel.openInstallPermissionSettings() },
                                onDismiss = { viewModel.setAppUpdateDialogVisible(false) }
                            )
                        }
                    }
                }
            }
        }
    }

    private var isEnteringPipTransition = false

    fun enterPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            isEnteringPipTransition = true
            viewModel.setInPipMode(true)
            // Ensure video keeps playing when entering PiP/popup mode
            if (viewModel.playbackState.value.currentItem != null && !viewModel.playbackState.value.isPlaying) {
                viewModel.playbackManager.play()
            }
            val actions = buildPipActions(true)
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .setActions(actions)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                params.setAutoEnterEnabled(true)
            }

            android.util.Log.d("KCPlayerPiP", "Entering PiP mode, ensuring playback continues")
            val entered = runCatching { enterPictureInPictureMode(params.build()) }.getOrDefault(false)
            if (!entered) {
                isEnteringPipTransition = false
                viewModel.setInPipMode(false)
            }
        }
    }

    private fun updatePipParams(isPlaying: Boolean, autoEnterEnabled: Boolean = false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val actions = buildPipActions(isPlaying)
                val builder = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .setActions(actions)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    builder.setAutoEnterEnabled(autoEnterEnabled)
                }
                setPictureInPictureParams(builder.build())
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildPipActions(isPlaying: Boolean): List<RemoteAction> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return emptyList()

        val prevIntent = PendingIntent.getBroadcast(
            this,
            1,
            Intent(ACTION_PIP_PREV).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val prevAction = RemoteAction(
            Icon.createWithResource(this, R.drawable.ic_skip_prev_regular),
            "Previous",
            "Previous",
            prevIntent
        )

        val playPauseIcon = if (isPlaying) R.drawable.ic_pause_fill else R.drawable.ic_play_fill
        val playPauseTitle = if (isPlaying) "Pause" else "Play"
        val playPauseIntent = PendingIntent.getBroadcast(
            this,
            2,
            Intent(ACTION_PIP_PLAY_PAUSE).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val playPauseAction = RemoteAction(
            Icon.createWithResource(this, playPauseIcon),
            playPauseTitle,
            playPauseTitle,
            playPauseIntent
        )

        val nextIntent = PendingIntent.getBroadcast(
            this,
            3,
            Intent(ACTION_PIP_NEXT).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val nextAction = RemoteAction(
            Icon.createWithResource(this, R.drawable.ic_skip_next_regular),
            "Next",
            "Next",
            nextIntent
        )

        return listOf(prevAction, playPauseAction, nextAction)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isEnteringPipTransition = false
        android.util.Log.d("KCPlayerPiP", "onPictureInPictureModeChanged: isInPip=$isInPictureInPictureMode")
        viewModel.setInPipMode(isInPictureInPictureMode)
        if (isInPictureInPictureMode) {
            if (viewModel.playbackState.value.currentItem != null && !viewModel.playbackState.value.isPlaying) {
                viewModel.playbackManager.play()
            }
        } else {
            // User exited PiP mode. If the activity is finishing or stopped, close video player
            if (isFinishing || !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                viewModel.closeVideoPlayer(fromPip = true)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val isPlayingVideo = viewModel.playbackState.value.currentItem?.mediaType == MediaType.VIDEO &&
            viewModel.playbackState.value.isPlaying
        if (viewModel.uiState.value.isVideoPlayerFullscreen || isPlayingVideo || viewModel.uiState.value.isFloatingVideoPopupActive) {
            if (viewModel.uiState.value.autoPipEnabled) {
                enterPipMode()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isEnteringPipTransition = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            viewModel.setInPipMode(isInPictureInPictureMode)
        } else if (pausedVideoByLifecycle) {
            pausedVideoByLifecycle = false
            if (viewModel.uiState.value.isVideoPlayerFullscreen &&
                viewModel.playbackState.value.currentItem?.mediaType == MediaType.VIDEO
            ) {
                viewModel.playbackManager.play()
            }
        }
        viewModel.onUpdaterHostResumed()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(incomingIntent: Intent?) {
        val intent = incomingIntent ?: return
        if (intent.action == FloatingPopupService.ACTION_EXPAND) {
            viewModel.closeFloatingVideoPopup(expandToFullscreen = true)
            return
        }
        val directPlayStreamUrl = intent.getStringExtra(ShareReceiverActivity.EXTRA_DIRECT_PLAY_STREAM_URL)
        if (!directPlayStreamUrl.isNullOrBlank()) {
            val safeStreamUrl = com.kclab.kcplayer.downloader.ProMediaParser.validateHttpUrl(directPlayStreamUrl)
                ?: return
            val rawOriginalUrl = intent.getStringExtra(ShareReceiverActivity.EXTRA_DIRECT_PLAY_ORIGINAL_URL).orEmpty()
            val safeOriginalUrl = com.kclab.kcplayer.downloader.ProMediaParser.validateHttpUrl(rawOriginalUrl)
                ?: safeStreamUrl
            val title = intent.getStringExtra(ShareReceiverActivity.EXTRA_DIRECT_PLAY_TITLE).orEmpty()
            val rawThumb = intent.getStringExtra(ShareReceiverActivity.EXTRA_DIRECT_PLAY_THUMB).orEmpty()
            val safeThumb = com.kclab.kcplayer.downloader.ProMediaParser.validateHttpUrl(rawThumb).orEmpty()
            val durationMs = intent.getLongExtra(ShareReceiverActivity.EXTRA_DIRECT_PLAY_DURATION_MS, 0L).coerceAtLeast(0L)
            viewModel.playDirectSharedStream(
                originalUrl = safeOriginalUrl,
                resolvedStreamUrl = safeStreamUrl,
                title = title,
                thumbnailUrl = safeThumb,
                durationMs = durationMs
            )
            return
        }
        val sharedDownloaderUrl = intent.getStringExtra(ShareReceiverActivity.EXTRA_OPEN_DOWNLOADER_URL)
        if (!sharedDownloaderUrl.isNullOrBlank()) {
            val safeDownloaderUrl = com.kclab.kcplayer.downloader.ProMediaParser.validateHttpUrl(sharedDownloaderUrl)
                ?: return
            viewModel.openDownloaderWithUrl(safeDownloaderUrl)
            return
        }
        if (intent.getBooleanExtra(com.kclab.kcplayer.downloader.DownloadForegroundService.EXTRA_OPEN_DOWNLOAD_QUEUE, false)) {
            viewModel.openDownloadsQueue()
            return
        }

        val action = intent.action
        if (action == Intent.ACTION_VIEW || action == Intent.ACTION_SEND) {
            val streamUri: Uri? = when (action) {
                Intent.ACTION_VIEW -> intent.data ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                Intent.ACTION_SEND -> {
                    val extraUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                    }
                    extraUri ?: intent.data ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                }
                else -> null
            }

            if (streamUri != null) {
                // Reject external intents targeting internal private app storage files
                if (streamUri.scheme.equals("file", ignoreCase = true)) {
                    val rawPath = streamUri.path.orEmpty()
                    val canonical = runCatching { java.io.File(rawPath).canonicalPath }.getOrDefault(rawPath)
                    val appDataCanonical = runCatching { applicationInfo.dataDir?.let { java.io.File(it).canonicalPath } }.getOrNull()
                    if (com.kclab.kcplayer.player.ZipMediaStreamServer.isProtectedAppInternalPath(canonical) ||
                        (!appDataCanonical.isNullOrBlank() && canonical.startsWith(appDataCanonical))
                    ) {
                        return
                    }
                }
                // Attempt persistable permission if granted; temporary FLAG_GRANT_READ_URI_PERMISSION still works directly
                if ((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0 &&
                    streamUri.scheme.equals("content", ignoreCase = true)
                ) {
                    runCatching {
                        contentResolver.takePersistableUriPermission(
                            streamUri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                }
                viewModel.openExternalMediaUri(streamUri, intent.type)
            }
        }
    }

    private var pausedVideoByLifecycle: Boolean = false

    private fun handleBackgroundPauseIfNeeded() {
        val isPip = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode) || isEnteringPipTransition
        if (isPip || FloatingPopupService.isRunning) {
            if (viewModel.playbackState.value.currentItem != null && !viewModel.playbackState.value.isPlaying) {
                viewModel.playbackManager.play()
            }
            return
        }

        // Persist current position asynchronously before pausing
        viewModel.playbackManager.saveCurrentPosition()

        val currentItem = viewModel.playbackState.value.currentItem
        val isVideoActive = currentItem?.mediaType == MediaType.VIDEO
        val bgVideoEnabled = viewModel.uiState.value.isBackgroundVideoEnabled || viewModel.uiState.value.screenOffAudioActive

        if (isVideoActive && !bgVideoEnabled && viewModel.playbackState.value.isPlaying) {
            pausedVideoByLifecycle = true
            viewModel.playbackManager.pause()
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.setAppUiForeground(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && pausedVideoByLifecycle) {
            pausedVideoByLifecycle = false
            if (viewModel.uiState.value.isVideoPlayerFullscreen &&
                viewModel.playbackState.value.currentItem?.mediaType == MediaType.VIDEO
            ) {
                viewModel.playbackManager.play()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        // API 23 and below: pause video playback in onPause
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            handleBackgroundPauseIfNeeded()
        }
    }

    override fun onStop() {
        super.onStop()
        val isPip = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode) || isEnteringPipTransition
        if (isPip || FloatingPopupService.isRunning) {
            android.util.Log.d("KCPlayerPiP", "onStop while in PiP/FloatingPopup -> keeping playback active")
            if (viewModel.playbackState.value.currentItem != null && !viewModel.playbackState.value.isPlaying) {
                viewModel.playbackManager.play()
            }
            return
        }

        // Pause visualizer DSP & throttle background ticker while app UI is hidden
        viewModel.setAppUiForeground(false)

        // Auto-lock Private Vault whenever user leaves the app
        viewModel.lockPrivateVault()

        // If previously in PiP mode and now stopped, user dismissed the PiP window
        if (viewModel.uiState.value.isInPipMode) {
            viewModel.closeVideoPlayer(fromPip = true)
            return
        }

        // API 24+: pause video playback in onStop
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            handleBackgroundPauseIfNeeded()
        }
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        val state = viewModel.uiState.value
        if (state.isVideoPlayerFullscreen || state.isStoryViewerOpen) {
            if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) {
                val audioManager = getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
                if (audioManager != null) {
                    val direction = if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP) {
                        android.media.AudioManager.ADJUST_RAISE
                    } else {
                        android.media.AudioManager.ADJUST_LOWER
                    }
                    // Adjust volume with flags = 0 to suppress Android system volume UI slider
                    audioManager.adjustStreamVolume(
                        android.media.AudioManager.STREAM_MUSIC,
                        direction,
                        0
                    )
                    val maxVol = audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    val curVol = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
                    val normalized = (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
                    viewModel.setVolume(normalized)
                    if (state.isStoryViewerOpen && state.isStoryMuted && keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP) {
                        viewModel.toggleStoryMute()
                    }
                } else {
                    val step = if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP) 0.07f else -0.07f
                    viewModel.setVolume((state.volumePercent + step).coerceIn(0f, 2.0f))
                }
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        if (isFinishing && !FloatingPopupService.isRunning) {
            runCatching { viewModel.playbackManager.detachAllVideoOutputs() }
        }
        try {
            unregisterReceiver(pipReceiver)
        } catch (_: Exception) {}
        super.onDestroy()
    }
}

@Composable
private fun FloatingVideoPopupOverlay(
    viewModel: KCPlayerViewModel,
    playbackState: com.kclab.kcplayer.player.PlaybackState,
    onExpandFullscreen: () -> Unit,
    onClose: () -> Unit
) {
    val popupUiState by viewModel.uiState.collectAsStateWithLifecycle()
    var offsetX by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var offsetY by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var zoomScale by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    val density = androidx.compose.ui.platform.LocalDensity.current

    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 72.dp),
        contentAlignment = androidx.compose.ui.Alignment.BottomEnd
    ) {
        val maxContainerWidthDp = maxWidth.coerceAtLeast(180.dp)
        val maxContainerHeightDp = maxHeight.coerceAtLeast(110.dp)
        val maxAllowedScale = (maxContainerWidthDp.value / 228f).coerceIn(1.0f, 1.85f)

        val currentScale = zoomScale.coerceIn(0.70f, maxAllowedScale)
        val popupWidthDp = (228f * currentScale).dp.coerceIn(160.dp, maxContainerWidthDp)
        val popupHeightDp = (136f * currentScale).dp.coerceIn(96.dp, maxContainerHeightDp)

        val maxDragLeftPx = with(density) { (maxContainerWidthDp - popupWidthDp).toPx().coerceAtLeast(0f) }
        val maxDragUpPx = with(density) { (maxContainerHeightDp - popupHeightDp).toPx().coerceAtLeast(0f) }

        val clampedOffsetX = offsetX.coerceIn(-maxDragLeftPx, 0f)
        val clampedOffsetY = offsetY.coerceIn(-maxDragUpPx, 0f)

        androidx.compose.runtime.LaunchedEffect(maxDragLeftPx, maxDragUpPx) {
            offsetX = offsetX.coerceIn(-maxDragLeftPx, 0f)
            offsetY = offsetY.coerceIn(-maxDragUpPx, 0f)
        }

        androidx.compose.material3.Surface(
            shape = KCShapes.Card,
            color = androidx.compose.ui.graphics.Color(0xFF141724),
            shadowElevation = 16.dp,
            modifier = Modifier
                .offset {
                    androidx.compose.ui.unit.IntOffset(
                        clampedOffsetX.roundToInt(),
                        clampedOffsetY.roundToInt()
                    )
                }
                .size(width = popupWidthDp, height = popupHeightDp)
                .pointerInput(maxAllowedScale, maxContainerWidthDp, maxContainerHeightDp) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (zoomScale * zoom).coerceIn(0.70f, maxAllowedScale)
                        zoomScale = newScale
                        val newW = (228f * newScale).dp.coerceIn(160.dp, maxContainerWidthDp)
                        val newH = (136f * newScale).dp.coerceIn(96.dp, maxContainerHeightDp)
                        val limitLeft = (maxContainerWidthDp - newW).toPx().coerceAtLeast(0f)
                        val limitUp = (maxContainerHeightDp - newH).toPx().coerceAtLeast(0f)
                        offsetX = (offsetX + pan.x).coerceIn(-limitLeft, 0f)
                        offsetY = (offsetY + pan.y).coerceIn(-limitUp, 0f)
                    }
                }
        ) {
            androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
                com.kclab.kcplayer.ui.components.KCPlayerEngineHost(
                    playbackManager = viewModel.playbackManager,
                    activeEngine = playbackState.activeEngine,
                    aspectRatioMode = com.kclab.kcplayer.data.model.AspectRatioMode.FIT,
                    isPlaying = playbackState.isPlaying,
                    keepScreenOnEnabled = popupUiState.keepScreenOn,
                    isPipMode = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { onExpandFullscreen() }
                )

                // Top Bar with Expand, Zoom Out/In & Close
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(androidx.compose.ui.Alignment.TopCenter)
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                listOf(
                                    androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.65f),
                                    androidx.compose.ui.graphics.Color.Transparent
                                )
                            )
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    androidx.compose.foundation.layout.Row(
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(5.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.Surface(
                            shape = KCShapes.Circle,
                            color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.50f),
                            modifier = Modifier
                                .size(26.dp)
                                .clip(KCShapes.Circle)
                                .clickable { onExpandFullscreen() }
                        ) {
                            androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                                androidx.compose.material3.Icon(
                                    imageVector = AppIcons.Fullscreen,
                                    contentDescription = "Expand",
                                    tint = androidx.compose.ui.graphics.Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        // Zoom Out (-)
                        androidx.compose.material3.Surface(
                            shape = KCShapes.Circle,
                            color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.50f),
                            modifier = Modifier
                                .size(24.dp)
                                .clip(KCShapes.Circle)
                                .clickable {
                                    zoomScale = (zoomScale - 0.15f).coerceIn(0.70f, maxAllowedScale)
                                }
                        ) {
                            androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                                androidx.compose.material3.Text(
                                    text = "−",
                                    color = androidx.compose.ui.graphics.Color.White,
                                    fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp),
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold
                                )
                            }
                        }

                        // Zoom In (+)
                        androidx.compose.material3.Surface(
                            shape = KCShapes.Circle,
                            color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.50f),
                            modifier = Modifier
                                .size(24.dp)
                                .clip(KCShapes.Circle)
                                .clickable {
                                    zoomScale = (zoomScale + 0.15f).coerceIn(0.70f, maxAllowedScale)
                                }
                        ) {
                            androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                                androidx.compose.material3.Text(
                                    text = "+",
                                    color = androidx.compose.ui.graphics.Color.White,
                                    fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp),
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    androidx.compose.material3.Surface(
                        shape = KCShapes.Circle,
                        color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.50f),
                        modifier = Modifier
                            .size(26.dp)
                            .clip(KCShapes.Circle)
                            .clickable { onClose() }
                    ) {
                        androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                            androidx.compose.material3.Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = "Close Popup",
                                tint = androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                // Center KC Player Cobalt Blue Play/Pause Pill
                androidx.compose.material3.Surface(
                    shape = KCShapes.Pill,
                    color = com.kclab.kcplayer.ui.theme.KCTheme.colors.accent,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .align(androidx.compose.ui.Alignment.Center)
                        .size(width = 46.dp, height = 36.dp)
                        .clip(KCShapes.Pill)
                        .clickable { viewModel.playbackManager.togglePlayPause() }
                ) {
                    androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                        androidx.compose.material3.Icon(
                            imageVector = if (playbackState.isPlaying) {
                                AppIcons.Pause
                            } else {
                                AppIcons.PlayArrow
                            },
                            contentDescription = "Play/Pause",
                            tint = androidx.compose.ui.graphics.Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

