package com.kclab.kcplayer.ui.screens

import com.kclab.kcplayer.ui.theme.AppIcons

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.view.LayoutInflater
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import com.kclab.kcplayer.R
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.data.model.ActivePlaybackEngine
import com.kclab.kcplayer.data.model.AspectRatioMode
import com.kclab.kcplayer.data.model.DecoderMode
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.data.model.MediaType
import com.kclab.kcplayer.data.model.PlaybackEngineMode
import com.kclab.kcplayer.data.model.PlaybackRepeatMode
import com.kclab.kcplayer.data.model.QueueItem
import com.kclab.kcplayer.ui.components.KCPlayerEngineHost
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.data.model.VideoColorRange
import com.kclab.kcplayer.data.model.VideoColorSpace
import com.kclab.kcplayer.data.model.VideoEnhancerPreset
import com.kclab.kcplayer.player.PlaybackState
import com.kclab.kcplayer.ui.components.GestureOverlay
import com.kclab.kcplayer.ui.components.IosIcons
import com.kclab.kcplayer.ui.components.ScallopFlowerShape
import com.kclab.kcplayer.ui.components.VisualEqualizerAndDspPanel
import com.kclab.kcplayer.ui.components.formatTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import com.kclab.kcplayer.OnlineSubtitleItem
import com.kclab.kcplayer.ui.components.VideoThumbnail

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoPlayerScreen(
    viewModel: KCPlayerViewModel,
    playbackState: PlaybackState,
    isLocked: Boolean,
    brightness: Float,
    volume: Float,
    isInPipMode: Boolean = false,
    onEnterPip: () -> Unit = {},
    onBack: () -> Unit
) = com.kclab.kcplayer.ui.theme.KCCinemaDarkTheme {
    BackHandler(enabled = !isInPipMode) {
        if (isLocked) {
            viewModel.toggleScreenLock()
        } else {
            onBack()
        }
    }

    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.syncVolumeFromSystem()
    }

    val allVideos by viewModel.allVideos.collectAsState()

    var controlsVisible by remember { mutableStateOf(true) }
    var speedMenuExpanded by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var showVideoQueueSheet by remember { mutableStateOf(false) }
    var isVrMode by remember { mutableStateOf(false) }
    var vrPanX by remember { mutableFloatStateOf(0f) }
    var vrPanY by remember { mutableFloatStateOf(0f) }
    var showEnhancerDialog by remember { mutableStateOf(false) }
    var showChaptersDialog by remember { mutableStateOf(false) }
    var showQuickAddChapterDialog by remember { mutableStateOf(false) }
    var showManualResizeDialog by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showAudioDspSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showGoToTimestampDialog by remember { mutableStateOf(false) }
    var loopingChapterId by remember { mutableStateOf<String?>(null) }
    var zoomPanModeActive by remember { mutableStateOf(false) }
    var zoomOnlyModeActive by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var bookmarkLabelDraft by remember { mutableStateOf("") }
    var subtitlePreviewText by remember { mutableStateOf<String?>(null) }

    var dismissedIntroForVideoId by remember { mutableStateOf("") }
    var autoHiddenIntroForVideoId by remember { mutableStateOf("") }
    var dismissedOutroForVideoId by remember { mutableStateOf("") }

    LaunchedEffect(playbackState.currentItem?.mediaId) {
        val mediaId = playbackState.currentItem?.mediaId
        if (!mediaId.isNullOrBlank()) {
            viewModel.syncBookmarksForVideo(mediaId)
        }
    }

    // 4-Second Swipe Seek Undo state ("Go to 03:19")
    var swipeUndoPosMs by remember { mutableStateOf<Long?>(null) }
    var swipeUndoTick by remember { mutableStateOf(0) }
    LaunchedEffect(swipeUndoTick) {
        if (swipeUndoPosMs != null) {
            delay(4_000L)
            swipeUndoPosMs = null
        }
    }

    // Dynamic shortcut priority order & Landscape Title visibility persisted via DataStore
    val showTitleInLandscape by com.kclab.kcplayer.util.PlayerDataStore
        .showTitleInLandscapeFlow(context)
        .collectAsState(initial = true)
    val persistedShortcutOrder by com.kclab.kcplayer.util.PlayerDataStore
        .shortcutOrderFlow(context)
        .collectAsState(initial = com.kclab.kcplayer.util.PlayerDataStore.defaultShortcutOrder)
    var shortcutPriorityOrder by remember {
        mutableStateOf(com.kclab.kcplayer.util.PlayerDataStore.defaultShortcutOrder)
    }
    LaunchedEffect(persistedShortcutOrder) {
        shortcutPriorityOrder = persistedShortcutOrder
    }

    fun promoteShortcutToFirst(id: String) {
        if (id == "LOCK" || id == "MIRROR" || id == "SYNC" || id == "ENHANCER") return
        val rest = shortcutPriorityOrder.filterNot { it == "LOCK" || it == id }
        val updated = listOf(id) + rest
        shortcutPriorityOrder = updated
        scope.launch {
            com.kclab.kcplayer.util.PlayerDataStore.saveShortcutOrder(context, updated)
        }
    }

    // 3-Mode Rotation: 0 = System Auto-Rotate, 1 = Portrait Lock, 2 = Landscape Lock
    var rotationModeIndex by remember { mutableStateOf(0) }

    // Apply global PlayerOrientationMode setting when rotationModeIndex == 0 and not in VR mode
    LaunchedEffect(uiState.playerOrientationMode, playbackState.videoWidth, playbackState.videoHeight, isVrMode, rotationModeIndex) {
        if (isVrMode || rotationModeIndex != 0) return@LaunchedEffect
        val targetOrientation = when (uiState.playerOrientationMode) {
            com.kclab.kcplayer.data.model.PlayerOrientationMode.AUTO_SENSOR ->
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            com.kclab.kcplayer.data.model.PlayerOrientationMode.FORCE_LANDSCAPE ->
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            com.kclab.kcplayer.data.model.PlayerOrientationMode.FORCE_PORTRAIT ->
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            com.kclab.kcplayer.data.model.PlayerOrientationMode.MATCH_VIDEO_ASPECT -> {
                val vw = playbackState.videoWidth
                val vh = playbackState.videoHeight
                if (vw > 0 && vh > 0) {
                    if (vh > vw) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
        }
        activity?.requestedOrientation = targetOrientation
    }

    BackHandler(
        enabled = !isInPipMode && (
            showVideoQueueSheet || isVrMode || moreMenuExpanded || showEnhancerDialog ||
                showEqualizerSheet || showAudioDspSheet || showSleepTimerSheet || speedMenuExpanded ||
                showManualResizeDialog || showChaptersDialog || showQuickAddChapterDialog ||
                showGoToTimestampDialog || showBookmarksSheet || subtitlePreviewText != null
            )
    ) {
        showVideoQueueSheet = false
        isVrMode = false
        moreMenuExpanded = false
        showEnhancerDialog = false
        showEqualizerSheet = false
        showAudioDspSheet = false
        showSleepTimerSheet = false
        speedMenuExpanded = false
        showManualResizeDialog = false
        showChaptersDialog = false
        showQuickAddChapterDialog = false
        showGoToTimestampDialog = false
        showBookmarksSheet = false
        subtitlePreviewText = null
    }

    var lastNonZeroVolume by remember { mutableFloatStateOf(if (volume > 0.02f) volume else 0.8f) }
    LaunchedEffect(volume) {
        if (volume > 0.02f) {
            lastNonZeroVolume = volume
        }
    }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderDragFraction by remember { mutableFloatStateOf(0f) }
    var isUserTouchingControls by remember { mutableStateOf(false) }
    var lastInteractionTimeMs by remember { mutableStateOf(System.currentTimeMillis()) }

    var centerStatusText by remember { mutableStateOf<String?>(null) }
    var centerStatusTick by remember { mutableStateOf(0) }

    fun showCenterStatus(message: String) {
        centerStatusText = message
        centerStatusTick++
    }

    LaunchedEffect(centerStatusTick) {
        if (centerStatusText != null) {
            delay(1400L)
            centerStatusText = null
        }
    }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val accentBlue = com.kclab.kcplayer.ui.theme.KCTheme.colors.accent
    val blueAccent = accentBlue

    val currentMediaId = playbackState.currentItem?.mediaId ?: ""
    var chaptersHiddenByShortcut by remember(currentMediaId) { mutableStateOf(false) }
    val currentVideoChapters = remember(playbackState.embeddedChapters, uiState.videoChapters, currentMediaId) {
        (playbackState.embeddedChapters + uiState.videoChapters[currentMediaId].orEmpty())
            .distinctBy { it.positionMs / 1000L }
            .sortedBy { it.positionMs }
    }

    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = com.kclab.kcplayer.util.SystemPermissionHelper.OpenDocumentFromGeneralStorage()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}
            viewModel.playbackManager.loadExternalSubtitle(uri)
            showCenterStatus("Subtitle Loaded")
        }
    }

    val isTranslucentToolOpen = moreMenuExpanded || showVideoQueueSheet || showManualResizeDialog ||
        showEnhancerDialog || showEqualizerSheet || showAudioDspSheet || speedMenuExpanded ||
        showSleepTimerSheet || showChaptersDialog || showQuickAddChapterDialog ||
        showGoToTimestampDialog || showBookmarksSheet ||
        subtitlePreviewText != null || uiState.isSubtitleDialogVisible ||
        uiState.isAudioTrackDialogVisible || uiState.isOnlineSubtitleDialogVisible ||
        uiState.isVideoInfoDialogVisible

    val isAnyOverlayActive = isTranslucentToolOpen || isDraggingSlider || isUserTouchingControls

    // Enforce Single-Chapter Loop when enabled from Chapters List
    LaunchedEffect(playbackState.positionMs, loopingChapterId, currentVideoChapters) {
        val targetId = loopingChapterId ?: return@LaunchedEffect
        val idx = currentVideoChapters.indexOfFirst { it.id == targetId }
        if (idx < 0) {
            loopingChapterId = null
            return@LaunchedEffect
        }
        val startMs = currentVideoChapters[idx].positionMs
        val endMs = currentVideoChapters.getOrNull(idx + 1)?.positionMs ?: playbackState.durationMs
        if (endMs > startMs + 500L && playbackState.positionMs >= endMs - 250L) {
            viewModel.playbackManager.seekTo(startMs)
        }
    }

    var autoHideResetTick by remember { mutableStateOf(0) }

    LaunchedEffect(
        moreMenuExpanded,
        showVideoQueueSheet,
        speedMenuExpanded,
        showEnhancerDialog,
        showChaptersDialog,
        showQuickAddChapterDialog,
        showGoToTimestampDialog,
        showEqualizerSheet,
        showAudioDspSheet,
        showSleepTimerSheet,
        showManualResizeDialog,
        showBookmarksSheet,
        subtitlePreviewText,
        isDraggingSlider,
        isUserTouchingControls,
        uiState.isSubtitleDialogVisible,
        uiState.isAudioTrackDialogVisible,
        uiState.isOnlineSubtitleDialogVisible,
        uiState.isVideoInfoDialogVisible
    ) {
        lastInteractionTimeMs = System.currentTimeMillis()
        autoHideResetTick++
        if (isTranslucentToolOpen) {
            // Auto-hide ALL player HUD controls, shortcut bar & title whenever ANY bottom sheet/overlay is open
            controlsVisible = false
        } else if (isAnyOverlayActive && !isLocked) {
            controlsVisible = true
        }
    }

    // Auto-hide controls after 3s (unlocked AND locked Slide-to-Unlock overlay)
    LaunchedEffect(controlsVisible, playbackState.isPlaying, isLocked, isAnyOverlayActive, lastInteractionTimeMs, autoHideResetTick) {
        if (isLocked) {
            if (controlsVisible) {
                delay(3000L)
                val elapsed = System.currentTimeMillis() - lastInteractionTimeMs
                if (elapsed >= 2900L && isLocked) {
                    controlsVisible = false
                }
            }
            return@LaunchedEffect
        }
        if (isTranslucentToolOpen) {
            controlsVisible = false
            return@LaunchedEffect
        }
        if (isAnyOverlayActive) {
            controlsVisible = true
            return@LaunchedEffect
        }
        if (controlsVisible) {
            delay(3000L)
            val elapsed = System.currentTimeMillis() - lastInteractionTimeMs
            if (elapsed >= 2900L && !isAnyOverlayActive && !isLocked && !isUserTouchingControls) {
                controlsVisible = false
            }
        }
    }

    // System bars management:
    // - Portrait: always show status bar by default (show/hide status bar toggle applies ONLY in landscape).
    // - Landscape: apply user's Show/Hide status bar toggle when controls are visible, hide system bars when controls auto-hide.
    LaunchedEffect(controlsVisible, isInPipMode, isLandscape, uiState.showStatusBarInVideoPlayer) {
        val window = activity?.window
        if (window != null && !isInPipMode) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (!isLandscape) {
                // Portrait: always show status bar by default (toggle applies ONLY to landscape)
                controller.show(WindowInsetsCompat.Type.statusBars())
                if (controlsVisible) {
                    controller.show(WindowInsetsCompat.Type.navigationBars())
                } else {
                    controller.hide(WindowInsetsCompat.Type.navigationBars())
                }
            } else {
                // Landscape: Show/Hide status bar toggle strictly controls status bar visibility
                if (uiState.showStatusBarInVideoPlayer) {
                    controller.show(WindowInsetsCompat.Type.statusBars())
                } else {
                    controller.hide(WindowInsetsCompat.Type.statusBars())
                }
                if (controlsVisible) {
                    controller.show(WindowInsetsCompat.Type.navigationBars())
                } else {
                    controller.hide(WindowInsetsCompat.Type.navigationBars())
                }
            }
        }
    }

    DisposableEffect(Unit) {
        val title = playbackState.currentItem?.title ?: "Video"
        Log.d("KCPlayer", "Video player OPENED: $title")
        activity?.window?.let { win ->
            val params = win.attributes
            params.screenBrightness = brightness.coerceIn(0.01f, 1.0f)
            win.attributes = params
        }
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.window?.let { win ->
                val params = win.attributes
                params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                win.attributes = params
                val controller = WindowCompat.getInsetsController(win, win.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    if (isInPipMode) {
        KCPlayerEngineHost(
            playbackManager = viewModel.playbackManager,
            activeEngine = playbackState.activeEngine,
            aspectRatioMode = AspectRatioMode.FIT,
            enhancer = playbackState.videoEnhancer,
            isPlaying = playbackState.isPlaying,
            keepScreenOnEnabled = uiState.keepScreenOn,
            isPipMode = true,
            modifier = Modifier.fillMaxSize()
        )
        return@KCCinemaDarkTheme
    }

    val enhancer = playbackState.videoEnhancer

    fun closeAllMenus() {
        moreMenuExpanded = false
        showVideoQueueSheet = false
        showEnhancerDialog = false
        showEqualizerSheet = false
        showAudioDspSheet = false
        showSleepTimerSheet = false
        speedMenuExpanded = false
        showManualResizeDialog = false
        showChaptersDialog = false
        showQuickAddChapterDialog = false
        showGoToTimestampDialog = false
        showBookmarksSheet = false
        subtitlePreviewText = null
        viewModel.setSubtitleDialogVisible(false)
        viewModel.setAudioTrackDialogVisible(false)
    }

    @Composable
    fun VideoViewportBox(modifier: Modifier) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = modifier.background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            val viewportHalfW = (constraints.maxWidth * 0.5f).coerceAtLeast(240f)
            val viewportHalfH = (constraints.maxHeight * 0.5f).coerceAtLeast(180f)
            KCPlayerEngineHost(
                playbackManager = viewModel.playbackManager,
                activeEngine = playbackState.activeEngine,
                aspectRatioMode = playbackState.aspectRatioMode,
                enhancer = enhancer,
                isPlaying = playbackState.isPlaying,
                keepScreenOnEnabled = uiState.keepScreenOn,
                isPipMode = false,
                isVrMode = isVrMode,
                vrPanX = vrPanX,
                vrPanY = vrPanY,
                onVrPanDelta = { dx, dy ->
                    vrPanX += dx
                    vrPanY += dy
                },
                modifier = Modifier.fillMaxSize()
            )

            // Live Video Enhancer optical grading overlay (safe on all Android versions & hardware surfaces — never blanks video)
            if (enhancer.isEnabled) {
                val warmColdOverlay = when {
                    enhancer.warmth > 0.03f -> Color(0xFFFF8A00).copy(alpha = (enhancer.warmth * 0.16f).coerceIn(0f, 0.24f))
                    enhancer.warmth < -0.03f -> Color(0xFF38BDF8).copy(alpha = (-enhancer.warmth * 0.16f).coerceIn(0f, 0.24f))
                    enhancer.dolbyVisionEnabled -> Color(0xFF6366F1).copy(alpha = 0.05f)
                    else -> Color.Transparent
                }
                val brightnessOverlay = when {
                    enhancer.brightness > 0.02f -> Color.White.copy(alpha = (enhancer.brightness * 0.20f).coerceIn(0f, 0.28f))
                    enhancer.brightness < -0.02f -> Color.Black.copy(alpha = (-enhancer.brightness * 0.42f).coerceIn(0f, 0.52f))
                    else -> Color.Transparent
                }
                val vibranceBoostAlpha = ((enhancer.saturation - 1f) * 0.10f + enhancer.sharpness * 0.04f).coerceIn(0f, 0.14f)
                if (warmColdOverlay != Color.Transparent) {
                    Box(modifier = Modifier.fillMaxSize().background(warmColdOverlay))
                }
                if (brightnessOverlay != Color.Transparent) {
                    Box(modifier = Modifier.fillMaxSize().background(brightnessOverlay))
                }
                if (vibranceBoostAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xFFFFD699).copy(alpha = vibranceBoostAlpha * 0.55f),
                                        Color.Transparent,
                                        Color(0xFF4F8CFF).copy(alpha = vibranceBoostAlpha * 0.45f)
                                    )
                                )
                            )
                    )
                }
                if (enhancer.hdrEnabled || enhancer.contrast > 1.03f || enhancer.saturation > 1.05f) {
                    val contrastBoost = ((enhancer.contrast - 1f) * 0.18f + if (enhancer.hdrEnabled) 0.07f else 0f).coerceIn(0.03f, 0.24f)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color(0xFF0A1D42).copy(alpha = contrastBoost)
                                    )
                                )
                            )
                    )
                }
            }

            // Software Brightness Dimmer Overlay
            val dimAlpha = ((1f - brightness) * 0.72f).coerceIn(0f, 0.72f)
            if (dimAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = dimAlpha))
                )
            }

            // Buffering Spinner
            if (playbackState.isBuffering && playbackState.playbackError == null) {
                CircularProgressIndicator(
                    color = blueAccent,
                    modifier = Modifier.size(48.dp)
                )
            }

            // Playback Error Overlay is rendered in the root overlay Box above GestureOverlay so Close/Retry buttons receive all touch events.

            // Full-Screen Gesture Overlay (Translucent Center HUDs + Double-Tap Unlock)
            if (!isLocked) {
                GestureOverlay(
                    isLocked = false,
                    isPlaying = playbackState.isPlaying,
                    currentVolume = volume,
                    currentBrightness = brightness,
                    currentPositionMs = playbackState.positionMs,
                    totalDurationMs = playbackState.durationMs,
                    volumeSensitivity = uiState.volumeGestureSensitivity,
                    brightnessSensitivity = uiState.brightnessGestureSensitivity,
                    seekSensitivity = uiState.seekGestureSensitivity,
                    swipeGesturesEnabled = uiState.swipeGesturesEnabled,
                    leftVerticalAction = uiState.leftVerticalSwipeAction,
                    rightVerticalAction = uiState.rightVerticalSwipeAction,
                    doubleTapSeekSeconds = uiState.doubleTapSeekSeconds,
                    longPressSpeed = uiState.longPressSpeed,
                    maxVolumeBoostFactor = playbackState.maxVolumeBoostFactor,
                    onVolumeChanged = { newV ->
                        viewModel.setVolume(newV)
                    },
                    onBrightnessChanged = { newB ->
                        viewModel.setBrightness(newB)
                        activity?.window?.let { win ->
                            val params = win.attributes
                            params.screenBrightness = newB.coerceIn(0.01f, 1.0f)
                            win.attributes = params
                        }
                    },
                    onSeek = { targetMs ->
                        viewModel.playbackManager.setUserSeeking(false)
                        viewModel.playbackManager.seekTo(targetMs)
                    },
                    onSeekScrub = { scrubMs ->
                        viewModel.playbackManager.setUserSeeking(true)
                        viewModel.playbackManager.seekScrub(scrubMs)
                    },
                    onSwipeSeekFinished = { prevMs, _ ->
                        viewModel.playbackManager.setUserSeeking(false)
                        swipeUndoPosMs = prevMs
                        swipeUndoTick++
                    },
                    onTogglePlayPause = {
                        viewModel.playbackManager.togglePlayPause()
                    },
                    onToggleControls = {
                        closeAllMenus()
                        val nextVisible = !controlsVisible
                        controlsVisible = nextVisible
                        if (nextVisible) {
                            lastInteractionTimeMs = System.currentTimeMillis()
                            autoHideResetTick++
                        }
                    },
                    onTempSpeedChange = { spd ->
                        viewModel.playbackManager.setTemporarySpeed(spd)
                        showCenterStatus("${spd}x Speed")
                    },
                    onRestoreSpeed = {
                        viewModel.playbackManager.restoreTemporarySpeed()
                    },
                    onPinchZoom = { zoomFactor ->
                        val liveEnhancer = viewModel.playbackManager.playbackState.value.videoEnhancer
                        val newZoom = (liveEnhancer.zoomScale * zoomFactor).coerceIn(0.5f, 4.0f)
                        viewModel.playbackManager.setCustomVideoScale(
                            liveEnhancer.scaleXFactor,
                            liveEnhancer.scaleYFactor,
                            newZoom
                        )
                        showCenterStatus("Zoom ${(newZoom * 100).roundToInt()}%")
                    },
                    isZoomedOrPanMode = zoomPanModeActive || enhancer.zoomScale > 1.02f,
                    onPanDrag = { dx, dy ->
                        val liveEnhancer = viewModel.playbackManager.playbackState.value.videoEnhancer
                        if (zoomPanModeActive || liveEnhancer.zoomScale > 1.02f) {
                            viewModel.playbackManager.addVideoPanDelta(
                                dx = dx,
                                dy = dy,
                                maxPanX = viewportHalfW,
                                maxPanY = viewportHalfH,
                                allowUnzoomedPan = zoomPanModeActive
                            )
                        }
                    }
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }
            } else {
                GestureOverlay(
                    isLocked = true,
                    isPlaying = playbackState.isPlaying,
                    currentVolume = volume,
                    currentBrightness = brightness,
                    currentPositionMs = playbackState.positionMs,
                    totalDurationMs = playbackState.durationMs,
                    onVolumeChanged = {},
                    onBrightnessChanged = {},
                    onSeek = {},
                    onTogglePlayPause = {},
                    onToggleControls = {
                        closeAllMenus()
                        val nextVisible = !controlsVisible
                        controlsVisible = nextVisible
                        if (nextVisible) {
                            lastInteractionTimeMs = System.currentTimeMillis()
                            autoHideResetTick++
                        }
                    }
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }
    }

    // ==================== UNIFIED FULLSCREEN VIDEO LAYOUT (PORTRAIT & LANDSCAPE) ====================
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("video_player_screen")
    ) {
        // Fullscreen video viewport in both Portrait and Landscape
        VideoViewportBox(modifier = Modifier.fillMaxSize())

        // 1. Minimal Top-Corner Battery %, Clock Time & Active Decoder Badge Indicator
        com.kclab.kcplayer.ui.components.HiddenHudBatteryClockIndicator(
            visible = (!controlsVisible || uiState.osdShowDecoderBadge) && !isLocked && !isTranslucentToolOpen && !isAnyOverlayActive,
            showClock = uiState.osdShowClock,
            showBattery = uiState.osdShowBattery,
            showDecoderBadge = uiState.osdShowDecoderBadge,
            decoderBadgeLabel = playbackState.activeEngine.label,
            modifier = Modifier.align(Alignment.TopEnd)
        )

        // Optional Resume Prompt Pill ("Ask" Resume Mode)
        if (!isTranslucentToolOpen) {
            uiState.pendingResumePromptPosMs?.let { resumePosMs ->
            Surface(
                shape = KCShapes.Pill,
                color = Color(0xEB151822),
                border = BorderStroke(1.dp, blueAccent.copy(alpha = 0.55f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp, start = 16.dp, end = 16.dp)
                    .testTag("resume_playback_prompt_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Resume from ${formatTime(resumePosMs)}?",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = KCShapes.Pill,
                        color = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(KCShapes.Pill)
                            .clickable { viewModel.confirmPendingResumePrompt(resume = false) }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(
                                text = "Start Over",
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Surface(
                        shape = KCShapes.Pill,
                        color = blueAccent,
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(KCShapes.Pill)
                            .clickable { viewModel.confirmPendingResumePrompt(resume = true) }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(
                                text = "Resume",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
        }

        // 5. Bottom Slide-to-Unlock Touch Lock Mode Overlay When Locked
        com.kclab.kcplayer.ui.components.BottomSlideToUnlockOverlay(
            visible = isLocked && controlsVisible,
            title = playbackState.currentItem?.title ?: "Playing Video",
            positionMs = playbackState.positionMs,
            durationMs = playbackState.durationMs,
            accentColor = accentBlue,
            isLandscape = isLandscape,
            onUnlock = {
                if (isLocked) viewModel.toggleScreenLock()
                controlsVisible = true
                lastInteractionTimeMs = System.currentTimeMillis()
                autoHideResetTick++
            },
            onInteraction = {
                lastInteractionTimeMs = System.currentTimeMillis()
                autoHideResetTick++
            }
        )

        // Text-Only Center Toast Overlay (No icon, no background, no border)
        AnimatedVisibility(
            visible = centerStatusText != null,
            enter = fadeIn(tween(110)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val statusTxt = centerStatusText.orEmpty()
            Text(
                text = statusTxt,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = androidx.compose.ui.text.TextStyle(
                    shadow = androidx.compose.ui.graphics.Shadow(
                        color = Color.Black.copy(alpha = 0.88f),
                        offset = androidx.compose.ui.geometry.Offset(0f, 2f),
                        blurRadius = 8f
                    )
                ),
                modifier = Modifier
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .testTag("center_status_pill")
            )
        }

        // 3b. Floating 4-Second Swipe Seek Undo Pill ("Go to 03:19")
        com.kclab.kcplayer.ui.components.SwipeSeekUndoPill(
            previousPositionMs = if (!isLocked && !isTranslucentToolOpen) swipeUndoPosMs else null,
            accentColor = accentBlue,
            onUndoClick = {
                swipeUndoPosMs?.let { prev ->
                    viewModel.playbackManager.seekTo(prev)
                    showCenterStatus("Restored ${formatTime(prev)}")
                }
                swipeUndoPosMs = null
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (controlsVisible) (if (isLandscape) 124.dp else 156.dp) else 34.dp)
        )

        // 3b-2. Opt-In AI Intro & Outro Detection + Skip Intro / Skip Outro Capsule
        val totalDurMs = playbackState.durationMs
        val posMs = playbackState.positionMs
        val currentFolderName = remember(currentMediaId, allVideos, playbackState.currentItem?.uri) {
            allVideos.firstOrNull { it.id == currentMediaId }?.folderName?.takeIf { it.isNotBlank() }
                ?: runCatching {
                    val uri = Uri.parse(playbackState.currentItem?.uri.orEmpty())
                    val segs = uri.pathSegments
                    if (segs.size >= 2) segs[segs.size - 2] else ""
                }.getOrDefault("")
        }
        val cueSnapshot = remember(currentMediaId, playbackState.subtitleCueCount) {
            viewModel.playbackManager.getParsedSubtitleCues()
        }

        val introSegment: Pair<Long, Long>? = remember(
            currentVideoChapters,
            totalDurMs,
            currentMediaId,
            cueSnapshot,
            uiState.learnedFolderIntroSkips,
            currentFolderName
        ) {
            if (totalDurMs < 45_000L) return@remember null

            fun isMusicOrCreditCue(txt: String): Boolean {
                val lower = txt.lowercase()
                return lower.contains("♪") ||
                    lower.contains("♫") ||
                    lower.contains("[music") ||
                    lower.contains("(music") ||
                    lower.contains("[intro") ||
                    lower.contains("[opening") ||
                    lower.contains("[theme") ||
                    lower.contains("[credits") ||
                    lower.contains("directed by") ||
                    lower.contains("produced by") ||
                    lower.contains("starring")
            }

            // 1. Explicit Embedded / Sidecar / Saved Chapter Check (Intro / Opening / OP / Recap)
            val chapterIntroIdx = currentVideoChapters.indexOfFirst { ch ->
                val t = ch.title.lowercase().trim()
                t.contains("intro") ||
                    t.contains("opening") ||
                    t == "op" ||
                    t.startsWith("op ") ||
                    t.contains("recap") ||
                    t.contains("prologue") ||
                    t.contains("theme song") ||
                    t.contains("title sequence")
            }
            if (chapterIntroIdx >= 0) {
                val start = currentVideoChapters[chapterIntroIdx].positionMs.coerceAtLeast(0L)
                val nextPos = currentVideoChapters.getOrNull(chapterIntroIdx + 1)?.positionMs
                val end = (nextPos ?: (start + 90_000L)).coerceAtMost((totalDurMs - 10_000L).coerceAtLeast(start))
                if (end > start + 5_000L && end <= totalDurMs * 0.45f) {
                    return@remember start to end
                }
            }

            // 2. Per-folder learned manual intro skip pattern (series / multi-episode folders)
            if (totalDurMs in 480_000L..4_500_000L && currentFolderName.isNotBlank()) {
                val learned = uiState.learnedFolderIntroSkips[currentFolderName]
                if (learned != null &&
                    learned.second > learned.first + 5_000L &&
                    learned.second < totalDurMs * 0.45f
                ) {
                    return@remember learned
                }
            }

            // 3. Verified Subtitle Timing / Instrumental Cue Analysis
            if (cueSnapshot.size >= 2) {
                val sortedCues = cueSnapshot.sortedBy { it.startMs }
                val maxSearchEnd = when {
                    totalDurMs < 480_000L -> 35_000L
                    totalDurMs <= 4_500_000L -> 180_000L
                    else -> 240_000L
                }
                val musicIntroCues = sortedCues.filter { it.startMs in 0L..maxSearchEnd && isMusicOrCreditCue(it.text) }
                val firstSpokenCue = sortedCues.firstOrNull { !isMusicOrCreditCue(it.text) }
                val minGapBeforeVocals = if (totalDurMs < 480_000L) 8_000L else 18_000L

                if (musicIntroCues.isNotEmpty()) {
                    val introStart = maxOf(musicIntroCues.first().startMs, 4_000L)
                    val musicEnd = musicIntroCues.maxOf { it.endMs }
                    val targetEnd = if (firstSpokenCue != null && firstSpokenCue.startMs >= musicEnd - 1_500L && firstSpokenCue.startMs <= maxSearchEnd + 15_000L) {
                        firstSpokenCue.startMs
                    } else {
                        musicEnd
                    }
                    if (targetEnd > introStart + 5_000L && targetEnd <= totalDurMs - 10_000L) {
                        return@remember introStart to targetEnd
                    }
                } else if (firstSpokenCue != null && firstSpokenCue.startMs in minGapBeforeVocals..maxSearchEnd) {
                    val introStart = 5_000L
                    if (firstSpokenCue.startMs > introStart + 5_000L && firstSpokenCue.startMs <= totalDurMs - 10_000L) {
                        return@remember introStart to firstSpokenCue.startMs
                    }
                }
            }
            null
        }
        val outroSegment: Pair<Long, Long>? = remember(
            currentVideoChapters,
            cueSnapshot,
            totalDurMs,
            currentMediaId
        ) {
            if (totalDurMs < 120_000L) return@remember null
            val chapterOutroIdx = currentVideoChapters.indexOfFirst { ch ->
                val t = ch.title.lowercase().trim()
                t.contains("outro") ||
                    t.contains("ending") ||
                    t.contains("credit") ||
                    t == "ed" ||
                    t.startsWith("ed ") ||
                    t.contains("next episode")
            }
            if (chapterOutroIdx >= 0) {
                val start = currentVideoChapters[chapterOutroIdx].positionMs
                val end = (totalDurMs - 1_000L).coerceAtLeast(start + 5_000L)
                if (end > start + 4_000L && start >= totalDurMs / 2) return@remember start to end
            }
            if (cueSnapshot.size >= 4 && totalDurMs >= 480_000L) {
                val lastDialogue = cueSnapshot
                    .filter { !it.text.lowercase().let { l -> l.contains("[music") || l.contains("♪") || l.contains("credits") } }
                    .maxByOrNull { it.endMs }
                if (lastDialogue != null &&
                    lastDialogue.endMs >= (totalDurMs * 0.72f).toLong() &&
                    (totalDurMs - lastDialogue.endMs) >= 20_000L
                ) {
                    val end = (totalDurMs - 1_500L).coerceAtLeast(lastDialogue.endMs + 5_000L)
                    return@remember lastDialogue.endMs to end
                }
            }
            null
        }

        val isInIntroWindowRaw = introSegment != null &&
            posMs in introSegment.first..introSegment.second &&
            dismissedIntroForVideoId != currentMediaId &&
            autoHiddenIntroForVideoId != currentMediaId
        LaunchedEffect(isInIntroWindowRaw, currentMediaId) {
            if (isInIntroWindowRaw && currentMediaId.isNotBlank()) {
                delay(5_000L)
                autoHiddenIntroForVideoId = currentMediaId
            }
        }
        val isInIntroWindow = isInIntroWindowRaw && autoHiddenIntroForVideoId != currentMediaId
        val isInOutroWindow = !isInIntroWindow &&
            outroSegment != null &&
            posMs in outroSegment.first..outroSegment.second &&
            dismissedOutroForVideoId != currentMediaId &&
            autoHiddenIntroForVideoId != "outro_$currentMediaId"
        LaunchedEffect(isInOutroWindow, currentMediaId) {
            if (isInOutroWindow && currentMediaId.isNotBlank()) {
                delay(5_000L)
                autoHiddenIntroForVideoId = "outro_$currentMediaId"
            }
        }

        AnimatedVisibility(
            visible = (isInIntroWindow || isInOutroWindow) && !isLocked && !isTranslucentToolOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(
                    end = if (isLandscape) 24.dp else 16.dp,
                    bottom = if (controlsVisible) (if (isLandscape) 124.dp else 156.dp) else 34.dp
                )
        ) {
            Surface(
                shape = KCShapes.Pill,
                color = Color(0xE612151F),
                border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.85f)),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .height(44.dp)
                    .testTag("skip_intro_outro_capsule")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(start = 12.dp, end = 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxHeight()
                            .clip(KCShapes.Pill)
                            .clickable {
                                if (isInIntroWindow && introSegment != null) {
                                    viewModel.playbackManager.seekTo(introSegment.second)
                                    viewModel.recordLearnedIntroSkip(currentFolderName, introSegment.first, introSegment.second)
                                    dismissedIntroForVideoId = currentMediaId
                                    showCenterStatus("Intro Skipped • ${formatTime(introSegment.second)}")
                                } else if (isInOutroWindow && outroSegment != null) {
                                    dismissedOutroForVideoId = currentMediaId
                                    if (playbackState.hasNext) {
                                        viewModel.playbackManager.playNext()
                                        showCenterStatus("Skipped Outro • Next Video")
                                    } else {
                                        viewModel.playbackManager.seekTo(outroSegment.second)
                                        showCenterStatus("Outro Skipped")
                                    }
                                }
                            }
                            .padding(horizontal = 4.dp)
                            .testTag("skip_intro_outro_action_btn")
                    ) {
                        Icon(
                            imageVector = AppIcons.SkipNext,
                            contentDescription = if (isInIntroWindow) "Skip Intro" else "Skip Outro",
                            tint = accentBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isInIntroWindow) "Skip Intro" else if (playbackState.hasNext) "Next Episode" else "Skip Outro",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    IconButton(
                        onClick = {
                            if (isInIntroWindow) {
                                dismissedIntroForVideoId = currentMediaId
                            } else if (isInOutroWindow) {
                                dismissedOutroForVideoId = currentMediaId
                            }
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .testTag("dismiss_skip_intro_outro_btn")
                    ) {
                        Icon(
                            imageVector = AppIcons.Clear,
                            contentDescription = "Dismiss Skip",
                            tint = Color.White.copy(alpha = 0.80f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // 3c. Center-Right Stream Download Button (if online)
        val currentUriStr = playbackState.currentItem?.uri.orEmpty()
        val isOnlineStream = currentUriStr.startsWith("http://", ignoreCase = true) ||
            currentUriStr.startsWith("https://", ignoreCase = true)
        AnimatedVisibility(
            visible = controlsVisible && !isLocked && !isTranslucentToolOpen && !isAnyOverlayActive,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                com.kclab.kcplayer.ui.components.StreamLeftCenterDownloadButton(
                    visible = isOnlineStream,
                    onDownloadClick = {
                        viewModel.downloadCurrentStreamFromVideoPlayer()
                        showCenterStatus("Downloading Video")
                    }
                )
            }
        }

        // Quick Exit VR Pill when VR SBS Viewport is Active
        if (isVrMode && !isLocked && !isTranslucentToolOpen) {
            Surface(
                shape = KCShapes.Pill,
                color = Color(0xE614141C),
                border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.75f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 12.dp)
                    .clip(KCShapes.Pill)
                    .clickable {
                        isVrMode = false
                        vrPanX = 0f
                        vrPanY = 0f
                        showCenterStatus("VR Mode Off")
                    }
                    .testTag("vr_exit_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.VrView,
                        contentDescription = "Exit VR",
                        tint = accentBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "360° VR SBS • Tap to Exit",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        // Overlaid Top & Bottom Controls (Auto-hidden whenever Resize, Video Enhancer, or Equalizer is open)
        AnimatedVisibility(
            visible = controlsVisible && !isLocked && !isTranslucentToolOpen,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {

                // Build Dynamic Priority Shortcuts Map (supports 1st-position promotion + long-press reset)
                val isLongVideoForChapters = playbackState.durationMs >= 3_600_000L || currentVideoChapters.isNotEmpty()
                val subActive = playbackState.subtitleConfig.isEnabled
                val speedActive = kotlin.math.abs(playbackState.playbackSpeed - 1.0f) > 0.04f
                val loopActive = playbackState.repeatMode != PlaybackRepeatMode.OFF
                val syncActive = playbackState.subtitleConfig.delayMs != 0L
                val eqActive = playbackState.equalizerEnabled
                val dspActive = playbackState.surround3DEnabled ||
                    playbackState.slowReverbEnabled ||
                    playbackState.voiceChangerPreset != com.kclab.kcplayer.data.model.VoiceChangerPreset.NORMAL ||
                    playbackState.headphoneChannelEffect != com.kclab.kcplayer.data.model.HeadphoneChannelEffect.NORMAL ||
                    playbackState.karaokeEnabled ||
                    playbackState.bassBoostStrength > 0 ||
                    kotlin.math.abs(playbackState.volumeBoost - 1.0f) > 0.02f ||
                    playbackState.stereoWidening > 0.02f ||
                    kotlin.math.abs(playbackState.channelBalance) > 0.02f ||
                    playbackState.audioSyncOffsetMs != 0 ||
                    playbackState.downmixToMono ||
                    playbackState.loudnessNormalizationEnabled ||
                    playbackState.audioPassthroughEnabled
                val mirrorActive = playbackState.videoEnhancer.isMirrored
                val enhancerActive = playbackState.videoEnhancer.isEnabled
                val loopIcon = if (playbackState.repeatMode == PlaybackRepeatMode.ONE) {
                    AppIcons.RepeatOne
                } else {
                    AppIcons.Repeat
                }

                val shortcutDefinitions = mapOf(
                    "SUBTITLE" to com.kclab.kcplayer.ui.components.PlayerShortcutItem(
                        id = "SUBTITLE",
                        icon = if (subActive || syncActive) AppIcons.SubtitlesFill else AppIcons.Subtitles,
                        contentDescription = "Subtitles & Sync",
                        isActive = subActive || syncActive,
                        testTag = "subtitle_button",
                        onClick = {
                            promoteShortcutToFirst("SUBTITLE")
                            controlsVisible = false
                            viewModel.setSubtitleDialogVisible(true)
                        },
                        onLongClickReset = {
                            viewModel.setSubtitleDialogVisible(false)
                            viewModel.playbackManager.setSubtitleEnabled(false)
                            viewModel.playbackManager.setSubtitleDelay(0L)
                            showCenterStatus("Subtitles Disabled")
                        }
                    ),
                    "AUDIO" to com.kclab.kcplayer.ui.components.PlayerShortcutItem(
                        id = "AUDIO",
                        icon = AppIcons.Audiotrack,
                        contentDescription = "Audio Track",
                        isActive = playbackState.availableAudioTracks.size > 1 &&
                            playbackState.availableAudioTracks.any { it.isSelected && it.index > 0 },
                        testTag = "audio_tracks_button",
                        onClick = {
                            promoteShortcutToFirst("AUDIO")
                            controlsVisible = false
                            viewModel.setAudioTrackDialogVisible(true)
                        },
                        onLongClickReset = {
                            viewModel.setAudioTrackDialogVisible(false)
                            if (playbackState.availableAudioTracks.isNotEmpty()) {
                                viewModel.playbackManager.selectAudioTrack(playbackState.availableAudioTracks.first().index)
                            }
                            showCenterStatus("Default Audio Track")
                        }
                    ),
                    "SCREENSHOT" to com.kclab.kcplayer.ui.components.PlayerShortcutItem(
                        id = "SCREENSHOT",
                        icon = AppIcons.PhotoCamera,
                        contentDescription = "Screenshot",
                        isActive = false,
                        testTag = "screenshot_button",
                        onClick = {
                            promoteShortcutToFirst("SCREENSHOT")
                            captureVideoScreenshot(context, activity, playbackState, scope)
                            showCenterStatus("Saved to Pictures/KC Player")
                        },
                        onLongClickReset = {
                            captureVideoScreenshot(context, activity, playbackState, scope)
                            showCenterStatus("Saved to Pictures/KC Player")
                        }
                    ),
                    "SPEED" to com.kclab.kcplayer.ui.components.PlayerShortcutItem(
                        id = "SPEED",
                        icon = if (speedActive) AppIcons.SpeedFill else AppIcons.Speed,
                        contentDescription = "Playback Speed",
                        isActive = speedActive,
                        testTag = "speed_button",
                        onClick = {
                            promoteShortcutToFirst("SPEED")
                            controlsVisible = false
                            speedMenuExpanded = true
                        },
                        onLongClickReset = {
                            speedMenuExpanded = false
                            viewModel.playbackManager.setPlaybackSpeed(1.0f)
                            showCenterStatus("Speed 1.0x (Reset)")
                        }
                    ),
                    "BG_AUDIO" to com.kclab.kcplayer.ui.components.PlayerShortcutItem(
                        id = "BG_AUDIO",
                        icon = AppIcons.Headphones,
                        contentDescription = "Background Audio",
                        isActive = uiState.isBackgroundVideoEnabled,
                        testTag = "video_background_play_button",
                        onClick = {
                            promoteShortcutToFirst("BG_AUDIO")
                            viewModel.switchCurrentVideoToBackgroundAudio()
                        },
                        onLongClickReset = {
                            if (uiState.isBackgroundVideoEnabled) {
                                viewModel.setBackgroundVideoEnabled(false)
                            }
                            showCenterStatus("Background Audio Disabled")
                        }
                    ),
                    "PIP" to com.kclab.kcplayer.ui.components.PlayerShortcutItem(
                        id = "PIP",
                        icon = AppIcons.Pip,
                        contentDescription = "Picture in Picture",
                        isActive = false,
                        testTag = "pip_button",
                        onClick = {
                            promoteShortcutToFirst("PIP")
                            onEnterPip()
                        },
                        onLongClickReset = {
                            onEnterPip()
                        }
                    ),
                    "LOOP" to com.kclab.kcplayer.ui.components.PlayerShortcutItem(
                        id = "LOOP",
                        icon = loopIcon,
                        contentDescription = "Loop Repeat",
                        isActive = loopActive,
                        testTag = "video_repeat_button",
                        onClick = {
                            promoteShortcutToFirst("LOOP")
                            viewModel.playbackManager.toggleRepeatMode()
                            val nextMode = viewModel.playbackManager.playbackState.value.repeatMode
                            val modeName = when (nextMode) {
                                PlaybackRepeatMode.ONE -> "Loop: Current Video"
                                PlaybackRepeatMode.ALL -> "Loop: Playlist"
                                else -> "Loop: Off"
                            }
                            showCenterStatus(modeName)
                        },
                        onLongClickReset = {
                            viewModel.playbackManager.setRepeatMode(PlaybackRepeatMode.OFF)
                            viewModel.playbackManager.clearAbRepeat()
                            loopingChapterId = null
                            showCenterStatus("Loop Disabled")
                        }
                    ),
                    "LOOP_AB" to com.kclab.kcplayer.ui.components.PlayerShortcutItem(
                        id = "LOOP_AB",
                        icon = AppIcons.AllInclusive,
                        contentDescription = "A-B Loop Repeat",
                        isActive = playbackState.abRepeatStartMs != null,
                        testTag = "video_ab_loop_button",
                        onClick = {
                            promoteShortcutToFirst("LOOP_AB")
                            val pointA = playbackState.abRepeatStartMs
                            val pointB = playbackState.abRepeatEndMs
                            when {
                                pointA == null -> {
                                    viewModel.playbackManager.setAbRepeatPointA()
                                    showCenterStatus("A-B Loop: Point A set (${formatTime(playbackState.positionMs)})")
                                }
                                pointB == null -> {
                                    if (playbackState.positionMs > pointA + 1_000L) {
                                        viewModel.playbackManager.setAbRepeatPointB()
                                        showCenterStatus("A-B Loop: ${formatTime(pointA)} – ${formatTime(playbackState.positionMs)}")
                                    } else {
                                        showCenterStatus("Seek past Point A to set Point B")
                                    }
                                }
                                else -> {
                                    viewModel.playbackManager.clearAbRepeat()
                                    showCenterStatus("A-B Loop Off")
                                }
                            }
                        },
                        onLongClickReset = {
                            viewModel.playbackManager.clearAbRepeat()
                            showCenterStatus("A-B Loop Disabled")
                        }
                    ),
                    "SLEEP" to com.kclab.kcplayer.ui.components.PlayerShortcutItem(
                        id = "SLEEP",
                        icon = AppIcons.Timer,
                        contentDescription = "Sleep Timer",
                        isActive = uiState.activeSleepTimerMinutes > 0 || uiState.sleepTimerEndOfFile,
                        testTag = "video_sleep_timer_button",
                        onClick = {
                            promoteShortcutToFirst("SLEEP")
                            controlsVisible = false
                            showSleepTimerSheet = true
                        },
                        onLongClickReset = {
                            showSleepTimerSheet = false
                            viewModel.setSleepTimer(0)
                            showCenterStatus("Sleep Timer Disabled")
                        }
                    ),
                    "EQUALIZER" to com.kclab.kcplayer.ui.components.PlayerShortcutItem(
                        id = "EQUALIZER",
                        icon = AppIcons.Equalizer,
                        contentDescription = "Equalizer",
                        isActive = eqActive,
                        testTag = "eq_button",
                        onClick = {
                            promoteShortcutToFirst("EQUALIZER")
                            controlsVisible = false
                            showEqualizerSheet = true
                        },
                        onLongClickReset = {
                            showEqualizerSheet = false
                            viewModel.playbackManager.setEqualizerPreset("Flat")
                            viewModel.playbackManager.setEqualizerEnabled(false)
                            showCenterStatus("Equalizer Disabled")
                        }
                    ),
                    "AUDIO_DSP" to com.kclab.kcplayer.ui.components.PlayerShortcutItem(
                        id = "AUDIO_DSP",
                        icon = AppIcons.AudioDsp,
                        contentDescription = "Audio DSP",
                        isActive = dspActive,
                        testTag = "audio_dsp_shortcut_button",
                        onClick = {
                            promoteShortcutToFirst("AUDIO_DSP")
                            controlsVisible = false
                            showAudioDspSheet = true
                        },
                        onLongClickReset = {
                            showAudioDspSheet = false
                            viewModel.playbackManager.resetAllMusicDspEffects()
                            viewModel.playbackManager.setChannelBalance(0f)
                            viewModel.playbackManager.setAudioSyncOffsetMs(0)
                            showCenterStatus("Audio DSP Reset")
                        }
                    ),
                    "BOOKMARKS" to com.kclab.kcplayer.ui.components.PlayerShortcutItem(
                        id = "BOOKMARKS",
                        icon = AppIcons.BookmarkAdd,
                        contentDescription = if (isLongVideoForChapters) "Video Chapters" else "Timestamp Bookmarks",
                        isActive = if (isLongVideoForChapters) {
                            currentVideoChapters.isNotEmpty() && !chaptersHiddenByShortcut
                        } else {
                            playbackState.bookmarks.isNotEmpty() && !chaptersHiddenByShortcut
                        },
                        testTag = "bookmarks_shortcut_button",
                        onClick = {
                            promoteShortcutToFirst("BOOKMARKS")
                            chaptersHiddenByShortcut = false
                            controlsVisible = false
                            if (isLongVideoForChapters) {
                                showChaptersDialog = true
                            } else {
                                showBookmarksSheet = true
                            }
                        },
                        onLongClickReset = {
                            showChaptersDialog = false
                            showBookmarksSheet = false
                            showQuickAddChapterDialog = false
                            loopingChapterId = null
                            chaptersHiddenByShortcut = true
                            if (isLongVideoForChapters) {
                                showCenterStatus("Chapters Hidden")
                            } else {
                                showCenterStatus("Bookmarks Hidden")
                            }
                        }
                    )
                )

                // Active shortcuts first, then user's dynamic priority order (Lock & Flip removed from bar)
                val effectiveOrder = (shortcutPriorityOrder + com.kclab.kcplayer.util.PlayerDataStore.defaultShortcutOrder).distinct()
                val baseShortcuts = effectiveOrder.mapNotNull { id -> shortcutDefinitions[id] }
                val (activeShortcuts, inactiveShortcuts) = baseShortcuts.partition { it.isActive }
                val orderedShortcuts = activeShortcuts + inactiveShortcuts

                // 1. TOP OVERLAY BAR: GRADIENT SCRIM + 1-LINE TOP BAR + CONTINUOUS RIGHT-SWIPE SHORTCUT ROW
                Column(
                    horizontalAlignment = Alignment.Start,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.82f),
                                    Color.Black.copy(alpha = 0.46f),
                                    Color.Transparent
                                )
                            )
                        )
                        .statusBarsPadding()
                        .then(
                            if (isLandscape) {
                                val cutoutDensity = androidx.compose.ui.platform.LocalDensity.current
                                val cutoutLayoutDir = androidx.compose.ui.platform.LocalLayoutDirection.current
                                val cutoutInsets = androidx.compose.foundation.layout.WindowInsets.displayCutout
                                val startCutoutDp = with(cutoutDensity) {
                                    (cutoutInsets.getLeft(this, cutoutLayoutDir) - 10.dp.roundToPx()).coerceAtLeast(0).toDp()
                                }
                                val endCutoutDp = with(cutoutDensity) {
                                    (cutoutInsets.getRight(this, cutoutLayoutDir) - 10.dp.roundToPx()).coerceAtLeast(0).toDp()
                                }
                                Modifier.padding(start = startCutoutDp, end = endCutoutDp)
                            } else {
                                Modifier
                            }
                        )
                        .padding(top = 2.dp, bottom = if (isLandscape) 6.dp else 10.dp)
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                    val anyPressed = event.changes.any { it.pressed }
                                    isUserTouchingControls = anyPressed
                                    lastInteractionTimeMs = System.currentTimeMillis()
                                }
                            }
                        }
                ) {
                    VideoPlayerTopBar(
                        title = playbackState.currentItem?.title ?: "Playing Video",
                        isLandscape = isLandscape,
                        showTitle = !isLandscape || showTitleInLandscape,
                        isEnhancerActive = enhancerActive,
                        accentColor = accentBlue,
                        onOpenEnhancer = {
                            controlsVisible = false
                            showEnhancerDialog = true
                        },
                        onOpenVideoQueue = {
                            controlsVisible = false
                            showVideoQueueSheet = true
                        },
                        onOpenQuickSettings = {
                            controlsVisible = false
                            moreMenuExpanded = true
                        },
                        onBack = onBack
                    )

                    com.kclab.kcplayer.ui.components.SmartPriorityShortcutRow(
                        shortcuts = orderedShortcuts,
                        accentColor = accentBlue,
                        isLandscape = isLandscape,
                        onScrollInteraction = {
                            lastInteractionTimeMs = System.currentTimeMillis()
                            autoHideResetTick++
                        }
                    )
                }

                // 3. BOTTOM OVERLAY CONTROLS: SPLIT-TIMESTAMP SEEKBAR WITH GREEN CUT MARKERS + SWAPPED TRANSPORT ROW
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.52f),
                                    Color.Black.copy(alpha = 0.88f)
                                )
                            )
                        )
                        .navigationBarsPadding()
                        .then(
                            if (isLandscape) {
                                Modifier.windowInsetsPadding(
                                    androidx.compose.foundation.layout.WindowInsets.displayCutout
                                        .only(androidx.compose.foundation.layout.WindowInsetsSides.Horizontal)
                                )
                            } else {
                                Modifier
                            }
                        )
                        .padding(
                            horizontal = if (isLandscape) 16.dp else 6.dp,
                            vertical = if (isLandscape) 4.dp else 8.dp
                        )
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                    val anyPressed = event.changes.any { it.pressed }
                                    isUserTouchingControls = anyPressed
                                    lastInteractionTimeMs = System.currentTimeMillis()
                                }
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Split Timestamps + Segmented Cut Seekbar + Active Chapter/Bookmark Capsule
                    val seekbarMarkers = remember(chaptersHiddenByShortcut, currentVideoChapters, playbackState.bookmarks, currentMediaId) {
                        if (chaptersHiddenByShortcut) {
                            emptyList()
                        } else {
                            val bookmarkItems = playbackState.bookmarks.map { bm ->
                                com.kclab.kcplayer.VideoChapterItem(
                                    id = bm.id,
                                    videoId = currentMediaId,
                                    title = bm.label,
                                    positionMs = bm.positionMs
                                )
                            }
                            (currentVideoChapters + bookmarkItems)
                                .distinctBy { it.positionMs / 1000L }
                                .sortedBy { it.positionMs }
                        }
                    }
                    com.kclab.kcplayer.ui.components.ChapterSeekbarWithCutMarkers(
                        playbackState = playbackState,
                        chapters = seekbarMarkers,
                        loopingChapterId = if (isLongVideoForChapters) loopingChapterId else null,
                        accentColor = accentBlue,
                        isLandscape = isLandscape,
                        isDraggingSlider = isDraggingSlider,
                        sliderDragFraction = sliderDragFraction,
                        onSliderChange = { frac ->
                            isDraggingSlider = true
                            sliderDragFraction = frac
                            viewModel.playbackManager.setUserSeeking(true)
                        },
                        onSliderChangeFinished = {
                            val targetMs = (sliderDragFraction.toDouble().coerceIn(0.0, 1.0) * playbackState.durationMs.coerceAtLeast(1L).toDouble()).toLong()
                            viewModel.playbackManager.setUserSeeking(false)
                            viewModel.playbackManager.seekTo(targetMs)
                            isDraggingSlider = false
                        },
                        onLeftTimestampClick = {
                            showGoToTimestampDialog = true
                        },
                        onRightTimestampClick = {
                            if (isLongVideoForChapters) {
                                showChaptersDialog = true
                            } else {
                                showBookmarksSheet = true
                            }
                        },
                        onActiveChapterClick = {
                            if (currentVideoChapters.isNotEmpty() || isLongVideoForChapters) {
                                showChaptersDialog = true
                            } else {
                                showBookmarksSheet = true
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(if (isLandscape) 0.dp else 2.dp))

                    // Swapped Bottom Controls: Rotation (Bottom-Left) — Previous — Play/Pause (Long-press Locks Screen) — Next — Resize (Bottom-Right)
                    VideoPlayerTransportRow(
                        playbackState = playbackState,
                        accentBlue = accentBlue,
                        isLandscape = isLandscape,
                        rotationModeIndex = rotationModeIndex,
                        onPlayPause = { viewModel.playbackManager.togglePlayPause() },
                        onLockScreen = {
                            closeAllMenus()
                            if (!isLocked) viewModel.toggleScreenLock()
                            controlsVisible = true
                            lastInteractionTimeMs = System.currentTimeMillis()
                            autoHideResetTick++
                        },
                        onPrevious = {
                            viewModel.playbackManager.playPrevious()
                            showCenterStatus("Previous Video")
                        },
                        onNext = {
                            viewModel.playbackManager.playNext()
                            showCenterStatus("Next Video")
                        },
                        onToggleRotation = {
                            rotationModeIndex = (rotationModeIndex + 1) % 3
                            when (rotationModeIndex) {
                                0 -> {
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                    showCenterStatus("Rotation: Auto")
                                }
                                1 -> {
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                    showCenterStatus("Rotation: Portrait Lock")
                                }
                                else -> {
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    showCenterStatus("Rotation: Landscape Lock")
                                }
                            }
                        },
                        onResizeVideo = {
                            val modes = listOf(
                                AspectRatioMode.FIT,
                                AspectRatioMode.FILL,
                                AspectRatioMode.SIXTEEN_NINE,
                                AspectRatioMode.FOUR_THREE,
                                AspectRatioMode.STRETCH,
                                AspectRatioMode.ORIGINAL
                            )
                            val currentIdx = modes.indexOf(playbackState.aspectRatioMode).coerceAtLeast(0)
                            val nextMode = modes[(currentIdx + 1) % modes.size]
                            zoomPanModeActive = false
                            zoomOnlyModeActive = false
                            viewModel.playbackManager.resetVideoZoomAndPan()
                            viewModel.playbackManager.setAspectRatio(nextMode)
                            showCenterStatus(nextMode.displayName)
                        },
                        onLongPressResizeVideo = {
                            controlsVisible = false
                            showManualResizeDialog = true
                        }
                    )
                }
            }
        }

        // Interactive Clickable & Swipeable Live Subtitle Overlay (positioned ABOVE HUD controls so taps & swipes always register)
        if (playbackState.subtitleConfig.isEnabled && playbackState.currentSubtitleText.isNotBlank()) {
            val subCfg = playbackState.subtitleConfig
            val subTextColor = if (subCfg.useDynamicTextColor) blueAccent else Color(subCfg.textColorArgb)
            val subOpacity = subCfg.backgroundOpacity.coerceIn(0f, 1f)
            val subBgColor = Color.Black.copy(alpha = subOpacity)
            val activeSubtitleLine = playbackState.currentSubtitleText
            val latestSubtitleState = androidx.compose.runtime.rememberUpdatedState(activeSubtitleLine)
            var subtitleDragOffsetX by remember { mutableFloatStateOf(0f) }
            var subtitleExtraBottomDp by remember { mutableFloatStateOf(0f) }

            val hudBaseBottomDp = if (controlsVisible && !isLocked && !isTranslucentToolOpen) {
                if (isLandscape) 132f else 164f
            } else {
                36f
            }
            val undoPillLiftDp = if (swipeUndoPosMs != null && !isLocked && !isTranslucentToolOpen) 48f else 0f
            val effectiveBottomDp = (hudBaseBottomDp + undoPillLiftDp + subCfg.verticalPositionOffsetDp + subtitleExtraBottomDp).coerceIn(12f, 280f)

            Surface(
                shape = MaterialTheme.shapes.small,
                color = subBgColor,
                border = if (subOpacity >= 0.05f) BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f)) else null,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(
                        start = 20.dp,
                        end = 20.dp,
                        bottom = effectiveBottomDp.dp
                    )
                    .graphicsLayer {
                        translationX = subtitleDragOffsetX
                    }
                    .pointerInput(isLocked) {
                        if (isLocked) return@pointerInput
                        val swipeThresholdPx = 32.dp.toPx()
                        val tapSlopPx = 18.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            var totalDx = 0f
                            var totalDy = 0f
                            var didPinch = false
                            var didHorizontalSwipe = false
                            var didVerticalDrag = false
                            var longPressTriggered = false
                            var currentSize = viewModel.playbackManager.playbackState.value.subtitleConfig.textSizeSp

                            val longPressJob = scope.launch {
                                delay(420L)
                                if (!didPinch && !didHorizontalSwipe && !didVerticalDrag &&
                                    kotlin.math.abs(totalDx) < tapSlopPx && kotlin.math.abs(totalDy) < tapSlopPx
                                ) {
                                    longPressTriggered = true
                                    subtitlePreviewText = latestSubtitleState.value
                                }
                            }

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedChanges = event.changes.filter { it.pressed }
                                if (pressedChanges.isEmpty()) break

                                if (pressedChanges.size >= 2) {
                                    longPressJob.cancel()
                                    val zoom = event.calculateZoom()
                                    if (kotlin.math.abs(zoom - 1f) > 0.01f) {
                                        didPinch = true
                                        currentSize = (currentSize * zoom).coerceIn(12f, 36f)
                                        viewModel.playbackManager.setSubtitleTextSize(currentSize)
                                        showCenterStatus("Subtitle ${currentSize.roundToInt()}sp")
                                        event.changes.forEach { it.consume() }
                                    }
                                } else if (!didPinch && !longPressTriggered) {
                                    val change = pressedChanges.first()
                                    val delta = change.positionChange()
                                    totalDx += delta.x
                                    totalDy += delta.y
                                    change.consume()

                                    if (kotlin.math.abs(totalDx) > tapSlopPx || kotlin.math.abs(totalDy) > tapSlopPx) {
                                        longPressJob.cancel()
                                    }

                                    if (!didVerticalDrag && kotlin.math.abs(totalDx) > kotlin.math.abs(totalDy) * 1.15f && kotlin.math.abs(totalDx) > 10f) {
                                        didHorizontalSwipe = true
                                        subtitleDragOffsetX = (totalDx * 0.65f).coerceIn(-160f, 160f)
                                    } else if (!didHorizontalSwipe && kotlin.math.abs(totalDy) > kotlin.math.abs(totalDx) * 1.3f && kotlin.math.abs(totalDy) > 14f) {
                                        didVerticalDrag = true
                                        subtitleExtraBottomDp = (subtitleExtraBottomDp - (delta.y / density)).coerceIn(-24f, 140f)
                                    }
                                }
                            }
                            longPressJob.cancel()
                            subtitleDragOffsetX = 0f

                            if (didHorizontalSwipe && kotlin.math.abs(totalDx) >= swipeThresholdPx && !didPinch && !longPressTriggered) {
                                // Swipe Left (totalDx < 0) -> Next Subtitle, Swipe Right (totalDx > 0) -> Previous Subtitle
                                val direction = if (totalDx < 0f) +1 else -1
                                val targetMs = viewModel.playbackManager.seekToAdjacentSubtitleCue(direction)
                                if (targetMs != null) {
                                    showCenterStatus("${if (direction > 0) "Next" else "Prev"} Subtitle • ${formatTime(targetMs)}")
                                } else {
                                    showCenterStatus(if (direction > 0) "No Next Subtitle" else "No Previous Subtitle")
                                }
                            } else if (!didPinch && !didHorizontalSwipe && !didVerticalDrag && !longPressTriggered &&
                                kotlin.math.abs(totalDx) < tapSlopPx && kotlin.math.abs(totalDy) < tapSlopPx
                            ) {
                                controlsVisible = false
                                viewModel.setSubtitleDialogVisible(true)
                            }
                        }
                    }
                    .testTag("live_subtitle_overlay")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "‹",
                        color = Color.White.copy(alpha = 0.50f),
                        fontSize = (subCfg.textSizeSp * 0.9f).sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clickable {
                                val targetMs = viewModel.playbackManager.seekToAdjacentSubtitleCue(-1)
                                if (targetMs != null) {
                                    showCenterStatus("Prev Subtitle • ${formatTime(targetMs)}")
                                }
                            }
                            .padding(horizontal = 4.dp)
                    )
                    Text(
                        text = activeSubtitleLine,
                        color = subTextColor,
                        fontSize = subCfg.textSizeSp.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        style = androidx.compose.ui.text.TextStyle(
                            shadow = if (subCfg.outlineStrokeEnabled) {
                                androidx.compose.ui.graphics.Shadow(
                                    color = Color.Black,
                                    offset = androidx.compose.ui.geometry.Offset(2f, 2f),
                                    blurRadius = 6f
                                )
                            } else null
                        ),
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "›",
                        color = Color.White.copy(alpha = 0.50f),
                        fontSize = (subCfg.textSizeSp * 0.9f).sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clickable {
                                val targetMs = viewModel.playbackManager.seekToAdjacentSubtitleCue(+1)
                                if (targetMs != null) {
                                    showCenterStatus("Next Subtitle • ${formatTime(targetMs)}")
                                }
                            }
                            .padding(horizontal = 4.dp)
                    )
                }
            }
        }

        // Single Subtitle Bottom Sheet is hosted via MainActivity (`uiState.isSubtitleDialogVisible`).
        // Removed duplicate floating center dialog and secondary track action menu.

        // Adaptive Playback Speed Picker Sheet (Portrait bottom / Landscape right-edge, cinema dark glass)
        val speedSheetColors = com.kclab.kcplayer.ui.theme.KCTheme.colors
        val translucentSheetBg = speedSheetColors.surface.copy(alpha = 0.86f)
        val translucentSheetBorder = speedSheetColors.border.copy(alpha = 0.60f)
        com.kclab.kcplayer.ui.components.AdaptivePlayerSheet(
            visible = speedMenuExpanded,
            isLandscape = isLandscape,
            onDismiss = { speedMenuExpanded = false },
            fixedPortraitHeightFraction = 0.50f,
            sheetColor = translucentSheetBg,
            borderColor = translucentSheetBorder,
            testTag = "video_player_speed_sheet"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Speed: ${String.format("%.2f", playbackState.playbackSpeed)}×",
                    fontWeight = FontWeight.Black,
                    fontSize = 17.sp,
                    color = speedSheetColors.text
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Reset 1.0×",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentBlue,
                        modifier = Modifier
                            .clip(KCShapes.Pill)
                            .clickable {
                                viewModel.playbackManager.setPlaybackSpeed(1.0f)
                                showCenterStatus("Speed: 1.0×")
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                    value = playbackState.playbackSpeed.coerceIn(0.25f, 4.0f),
                    onValueChange = { raw ->
                        val rounded = (kotlin.math.round(raw * 20f) / 20f).coerceIn(0.25f, 4.0f)
                        viewModel.playbackManager.setPlaybackSpeed(rounded)
                        showCenterStatus("Speed: ${String.format("%.2f", rounded)}×")
                    },
                    valueRange = 0.25f..4.0f,
                    accentColor = accentBlue,
                    inactiveTrackColor = speedSheetColors.muted.copy(alpha = 0.25f),
                    modifier = Modifier.testTag("speed_slider")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                        val isSelected = kotlin.math.abs(playbackState.playbackSpeed - spd) < 0.04f
                        Surface(
                            shape = KCShapes.Pill,
                            color = if (isSelected) accentBlue else speedSheetColors.card2,
                            modifier = Modifier
                                .weight(1f)
                                .clip(KCShapes.Pill)
                                .clickable {
                                    viewModel.playbackManager.setPlaybackSpeed(spd)
                                    showCenterStatus("Speed: ${spd}×")
                                }
                        ) {
                            Text(
                                text = "${spd}×",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isSelected) Color.White else speedSheetColors.text,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        }

        // Video Queue Sheet: Scoped to active queue (All / Folder / Playlist)
        VideoPlayerQueueOverlay(
            visible = showVideoQueueSheet,
            isLandscape = isLandscape,
            queueItems = playbackState.activeQueue.ifEmpty {
                allVideos.mapIndexed { idx, v ->
                    QueueItem(
                        id = v.id,
                        queueId = "fallback",
                        mediaId = v.id,
                        title = v.title,
                        artistOrResolution = v.resolution,
                        uri = v.uri,
                        mediaType = v.mediaType,
                        durationMs = v.durationMs,
                        artworkUri = v.artworkUri,
                        format = v.format,
                        orderIndex = idx
                    )
                }
            },
            queueSourceLabel = playbackState.queueSourceLabel,
            allVideos = allVideos,
            currentMediaId = currentMediaId,
            onSelectQueueItem = { queueItem ->
                showVideoQueueSheet = false
                viewModel.playQueueItem(queueItem)
            },
            onDismiss = { showVideoQueueSheet = false }
        )

        // Quick Settings Adaptive Sheet (Portrait bottom / Landscape right-edge)
        VideoPlayerQuickSettingsSheet(
            visible = moreMenuExpanded,
            isLandscape = isLandscape,
            context = context,
            uiState = uiState,
            playbackState = playbackState,
            viewModel = viewModel,
            scope = scope,
            lastNonZeroVolume = lastNonZeroVolume,
            accentBlue = accentBlue,
            isVrMode = isVrMode,
            onToggleVr = {
                val nextVr = !isVrMode
                isVrMode = nextVr
                vrPanX = 0f
                vrPanY = 0f
                if (nextVr) {
                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
                showCenterStatus(if (nextVr) "VR 360° SBS On" else "VR Mode Off")
            },
            onOpenEnhancer = {
                moreMenuExpanded = false
                promoteShortcutToFirst("ENHANCER")
                showEnhancerDialog = true
            },
            onToggleMirror = {
                val nextMirror = !playbackState.videoEnhancer.isMirrored
                viewModel.updateVideoEnhancer(playbackState.videoEnhancer.copy(isMirrored = nextMirror))
                if (nextMirror) promoteShortcutToFirst("MIRROR")
                showCenterStatus(if (nextMirror) "Mirror On" else "Mirror Off")
            },
            isPanZoomMode = zoomPanModeActive,
            isZoomOnlyMode = zoomOnlyModeActive,
            onTogglePanZoomMode = {
                val next = !zoomPanModeActive
                zoomPanModeActive = next
                if (next) {
                    zoomOnlyModeActive = false
                    if (playbackState.videoEnhancer.zoomScale <= 1.02f) {
                        viewModel.playbackManager.setCustomVideoScale(
                            playbackState.videoEnhancer.scaleXFactor,
                            playbackState.videoEnhancer.scaleYFactor,
                            1.25f
                        )
                    }
                    showCenterStatus("Pan & Zoom On")
                } else {
                    viewModel.playbackManager.resetVideoZoomAndPan()
                    viewModel.playbackManager.setCustomVideoScale(1f, 1f, 1f)
                    showCenterStatus("Pan & Zoom Off")
                }
            },
            onToggleZoomOnlyMode = {
                val next = !zoomOnlyModeActive
                zoomOnlyModeActive = next
                if (next) {
                    zoomPanModeActive = false
                    viewModel.playbackManager.resetVideoZoomAndPan()
                    viewModel.playbackManager.setCustomVideoScale(
                        playbackState.videoEnhancer.scaleXFactor,
                        playbackState.videoEnhancer.scaleYFactor,
                        1.35f
                    )
                    showCenterStatus("Zoom On")
                } else {
                    viewModel.playbackManager.resetVideoZoomAndPan()
                    viewModel.playbackManager.setCustomVideoScale(1f, 1f, 1f)
                    showCenterStatus("Zoom Off")
                }
            },
            showTitleInLandscape = showTitleInLandscape,
            onSetShowTitleInLandscape = { enabled ->
                scope.launch {
                    com.kclab.kcplayer.util.PlayerDataStore.saveShowTitleInLandscape(context, enabled)
                }
            },
            onShowCenterStatus = { showCenterStatus(it) },
            onDismiss = { moreMenuExpanded = false }
        )

        // Smooth Semi-Transparent Frosted Video Enhancer Bottom Sheet (HUD auto-hidden)
        VideoEnhancerBottomSheet(
            visible = showEnhancerDialog,
            isLandscape = isLandscape,
            playbackState = playbackState,
            viewModel = viewModel,
            onDismiss = { showEnhancerDialog = false }
        )

        // Adaptive 5-Band Equalizer Sheet (Portrait fixed 50% / Landscape right-edge, cinema dark glass)
        com.kclab.kcplayer.ui.components.AdaptivePlayerSheet(
            visible = showEqualizerSheet,
            isLandscape = isLandscape,
            onDismiss = { showEqualizerSheet = false },
            fixedPortraitHeightFraction = 0.50f,
            sheetColor = translucentSheetBg,
            borderColor = translucentSheetBorder,
            testTag = "video_player_equalizer_sheet"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Equalizer",
                    color = speedSheetColors.text,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = speedSheetColors.card2,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppIcons.Equalizer,
                                contentDescription = "Equalizer",
                                tint = accentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                VisualEqualizerAndDspPanel(
                    playbackState = playbackState,
                    viewModel = viewModel,
                    accentColor = accentBlue,
                    cardBg = speedSheetColors.card.copy(alpha = 0.92f),
                    cardAltBg = speedSheetColors.card2.copy(alpha = 0.92f),
                    borderColor = speedSheetColors.border,
                    textColor = speedSheetColors.text,
                    mutedColor = speedSheetColors.muted,
                    onOpenSystemEq = {
                        showEqualizerSheet = false
                        viewModel.openSystemEqualizer(context)
                    },
                    showEqualizerCard = true,
                    showFullDspControls = false,
                    showAudioTracks = false
                )
            }
        }

        // Adaptive Audio DSP Sheet (Portrait fixed 50% / Landscape right-edge, cinema dark glass)
        com.kclab.kcplayer.ui.components.AdaptivePlayerSheet(
            visible = showAudioDspSheet,
            isLandscape = isLandscape,
            onDismiss = { showAudioDspSheet = false },
            fixedPortraitHeightFraction = 0.50f,
            sheetColor = translucentSheetBg,
            borderColor = translucentSheetBorder,
            testTag = "video_player_audio_dsp_sheet"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Audio DSP",
                    color = speedSheetColors.text,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                VisualEqualizerAndDspPanel(
                    playbackState = playbackState,
                    viewModel = viewModel,
                    accentColor = accentBlue,
                    cardBg = speedSheetColors.card.copy(alpha = 0.92f),
                    cardAltBg = speedSheetColors.card2.copy(alpha = 0.92f),
                    borderColor = speedSheetColors.border,
                    textColor = speedSheetColors.text,
                    mutedColor = speedSheetColors.muted,
                    onOpenSystemEq = {
                        showAudioDspSheet = false
                        viewModel.openSystemEqualizer(context)
                    },
                    showEqualizerCard = false,
                    showFullDspControls = true,
                    showAudioTracks = false
                )
            }
        }

        // Interactive Corner Resize Handle Overlay (Bottom-right drag handle + Fit/Fill/100%/16:9 + Reset + Done)
        com.kclab.kcplayer.ui.components.InteractiveCornerResizeOverlay(
            visible = showManualResizeDialog,
            playbackState = playbackState,
            accentColor = accentBlue,
            onScaleChanged = { sx, sy, zoom ->
                viewModel.playbackManager.setCustomVideoScale(sx, sy, zoom)
            },
            onSelectAspectRatio = { mode ->
                viewModel.playbackManager.setAspectRatio(mode)
                showCenterStatus(mode.displayName)
            },
            onReset = {
                viewModel.playbackManager.setCustomVideoScale(1.0f, 1.0f, 1.0f)
                viewModel.playbackManager.setAspectRatio(AspectRatioMode.FIT)
                showCenterStatus("Zoom 100%")
            },
            onDone = {
                showManualResizeDialog = false
            }
        )

        // Chapters List Sheet (Opened by Tapping Right Seekbar Timestamp; slides from Right Side in Landscape)
        com.kclab.kcplayer.ui.components.ChaptersListBottomSheet(
            visible = showChaptersDialog,
            isLandscape = isLandscape,
            videoTitle = playbackState.currentItem?.title ?: "Video",
            currentPositionMs = playbackState.positionMs,
            chapters = currentVideoChapters,
            loopingChapterId = loopingChapterId,
            accentColor = accentBlue,
            onSeekToChapter = { posMs ->
                viewModel.playbackManager.seekTo(posMs)
                showChaptersDialog = false
            },
            onAddCurrentChapter = {
                showChaptersDialog = false
                showQuickAddChapterDialog = true
            },
            onEditChapter = { chapterId, newTitle ->
                if (currentMediaId.isNotBlank()) {
                    viewModel.updateVideoChapter(currentMediaId, chapterId, newTitle)
                    showCenterStatus("Chapter Updated")
                }
            },
            onDeleteChapter = { chapterId ->
                if (currentMediaId.isNotBlank()) {
                    if (loopingChapterId == chapterId) loopingChapterId = null
                    viewModel.removeVideoChapter(currentMediaId, chapterId)
                }
            },
            onToggleChapterLoop = { chapterId ->
                loopingChapterId = if (loopingChapterId == chapterId) {
                    showCenterStatus("Chapter Loop Off")
                    null
                } else {
                    showCenterStatus("Looping Chapter")
                    chapterId
                }
            },
            onDismiss = { showChaptersDialog = false }
        )

        // Timestamp Bookmarks Adaptive Sheet (Portrait fixed 50% / Landscape right-edge, translucent glass)
        com.kclab.kcplayer.ui.components.AdaptivePlayerSheet(
            visible = showBookmarksSheet,
            isLandscape = isLandscape,
            onDismiss = { showBookmarksSheet = false },
            fixedPortraitHeightFraction = 0.50f,
            sheetColor = translucentSheetBg,
            borderColor = translucentSheetBorder,
            testTag = "video_bookmarks_sheet"
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.BookmarkAdd,
                            contentDescription = null,
                            tint = accentBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Timestamp Bookmarks",
                            color = speedSheetColors.text,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp
                        )
                    }
                }

                        // Save Current Timestamp Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = bookmarkLabelDraft,
                                onValueChange = { bookmarkLabelDraft = it },
                                placeholder = {
                                    Text(
                                        text = "Label (optional)",
                                        color = speedSheetColors.muted,
                                        fontSize = 12.5.sp
                                    )
                                },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = speedSheetColors.text,
                                    unfocusedTextColor = speedSheetColors.text,
                                    focusedBorderColor = accentBlue,
                                    unfocusedBorderColor = speedSheetColors.border,
                                    cursorColor = accentBlue
                                ),
                                shape = KCShapes.TextField,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("bookmark_label_input")
                            )
                            Button(
                                onClick = {
                                    val pos = playbackState.positionMs
                                    val vidId = currentMediaId
                                    if (vidId.isNotBlank()) {
                                        viewModel.addTimestampBookmark(vidId, pos, bookmarkLabelDraft.ifBlank { null })
                                    } else {
                                        viewModel.playbackManager.addBookmark(bookmarkLabelDraft.ifBlank { null })
                                    }
                                    bookmarkLabelDraft = ""
                                    showCenterStatus("Bookmarked ${formatTime(pos)}")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accentBlue),
                                shape = KCShapes.Pill,
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("add_bookmark_button")
                            ) {
                                Icon(
                                    imageVector = AppIcons.Add,
                                    contentDescription = "Save Bookmark",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = formatTime(playbackState.positionMs),
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.5.sp
                                )
                            }
                        }

                        if (playbackState.bookmarks.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 22.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No bookmarks saved yet. Tap + to mark this moment.",
                                    color = speedSheetColors.muted,
                                    fontSize = 12.5.sp
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentPadding = PaddingValues(bottom = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(playbackState.bookmarks, key = { _, b -> b.id }) { _, bm ->
                                    Surface(
                                        shape = KCShapes.Card,
                                        color = speedSheetColors.card,
                                        border = BorderStroke(1.dp, speedSheetColors.border),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(KCShapes.Card)
                                            .clickable {
                                                viewModel.playbackManager.seekTo(bm.positionMs)
                                                showBookmarksSheet = false
                                                showCenterStatus("Jumped to ${formatTime(bm.positionMs)}")
                                            }
                                            .testTag("bookmark_item_${bm.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Surface(
                                                    shape = KCShapes.Pill,
                                                    color = accentBlue.copy(alpha = 0.22f)
                                                ) {
                                                    Text(
                                                        text = formatTime(bm.positionMs),
                                                        color = accentBlue,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 12.sp,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                                Text(
                                                    text = bm.label,
                                                    color = speedSheetColors.text,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    if (currentMediaId.isNotBlank()) {
                                                        viewModel.removeTimestampBookmark(currentMediaId, bm.id)
                                                    } else {
                                                        viewModel.playbackManager.removeBookmark(bm.id)
                                                    }
                                                },
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .testTag("delete_bookmark_${bm.id}")
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.Delete,
                                                    contentDescription = "Delete Bookmark",
                                                    tint = speedSheetColors.muted,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
        }

        // Sleep Timer Adaptive Sheet (Portrait fixed 50% / Landscape right-edge, scrollable, no handle or close button)
        run {
            val timerActive = uiState.activeSleepTimerMinutes > 0 || uiState.sleepTimerEndOfFile
            val subtitleText = when {
                uiState.sleepTimerEndOfFile -> "Active: Stop at end of current file"
                uiState.activeSleepTimerMinutes > 0 -> "Active: ${uiState.activeSleepTimerMinutes} min remaining"
                else -> "Pause video playback automatically"
            }
            val sleepOptions = listOf(
                Triple("Off", !timerActive) {
                    viewModel.setSleepTimer(0)
                    showCenterStatus("Sleep Timer Off")
                },
                Triple("15 minutes", !uiState.sleepTimerEndOfFile && uiState.activeSleepTimerMinutes == 15) {
                    viewModel.setSleepTimer(15)
                    showCenterStatus("Sleep Timer: 15 min")
                },
                Triple("30 minutes", !uiState.sleepTimerEndOfFile && uiState.activeSleepTimerMinutes == 30) {
                    viewModel.setSleepTimer(30)
                    showCenterStatus("Sleep Timer: 30 min")
                },
                Triple("45 minutes", !uiState.sleepTimerEndOfFile && uiState.activeSleepTimerMinutes == 45) {
                    viewModel.setSleepTimer(45)
                    showCenterStatus("Sleep Timer: 45 min")
                },
                Triple("60 minutes", !uiState.sleepTimerEndOfFile && uiState.activeSleepTimerMinutes == 60) {
                    viewModel.setSleepTimer(60)
                    showCenterStatus("Sleep Timer: 60 min")
                },
                Triple("End of current file", uiState.sleepTimerEndOfFile) {
                    viewModel.setSleepTimerEndOfFile(true)
                    showCenterStatus("Sleep Timer: End of current file")
                }
            )
            com.kclab.kcplayer.ui.components.AdaptivePlayerSheet(
                visible = showSleepTimerSheet,
                isLandscape = isLandscape,
                onDismiss = { showSleepTimerSheet = false },
                fixedPortraitHeightFraction = 0.50f,
                sheetColor = translucentSheetBg,
                borderColor = translucentSheetBorder,
                testTag = "video_sleep_timer_sheet"
            ) {
                Text(
                    text = "Sleep Timer",
                    color = speedSheetColors.text,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitleText,
                    color = speedSheetColors.muted,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sleepOptions.forEach { (label, isSelected, onPick) ->
                        Surface(
                            shape = KCShapes.Card,
                            color = if (isSelected) accentBlue.copy(alpha = 0.20f) else speedSheetColors.card2.copy(alpha = 0.72f),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) accentBlue.copy(alpha = 0.65f) else speedSheetColors.border.copy(alpha = 0.50f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KCShapes.Card)
                                .clickable {
                                    onPick()
                                    showSleepTimerSheet = false
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSelected) accentBlue else speedSheetColors.text,
                                    fontSize = 14.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = AppIcons.Check,
                                        contentDescription = "Selected",
                                        tint = accentBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Press-and-hold subtitle preview
        if (subtitlePreviewText != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable { subtitlePreviewText = null },
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = KCShapes.Dialog,
                    color = Color(0xFF14151D).copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 460.dp)
                        .padding(horizontal = 20.dp)
                        .clip(KCShapes.Dialog)
                        .clickable(enabled = false) {}
                        .testTag("subtitle_preview_card")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Subtitles,
                                    contentDescription = "Subtitle Preview",
                                    tint = accentBlue,
                                    modifier = Modifier.size(19.dp)
                                )
                                Text(
                                    text = "Subtitle Preview",
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.5.sp
                                )
                            }
                            IconButton(
                                onClick = { subtitlePreviewText = null },
                                modifier = Modifier
                                    .size(38.dp)
                                    .testTag("close_subtitle_preview_card")
                            ) {
                                Icon(
                                    imageVector = AppIcons.Close,
                                    contentDescription = "Close Subtitle Preview",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Surface(
                            shape = KCShapes.Card,
                            color = Color.White.copy(alpha = 0.06f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Original",
                                    color = Color.White.copy(alpha = 0.55f),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = subtitlePreviewText.orEmpty(),
                                    color = Color.White.copy(alpha = 0.90f),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                    }
                }
            }
        }

        // Playback Error Overlay (rendered ABOVE GestureOverlay so Close & Retry buttons always respond immediately)
        playbackState.playbackError?.let { errorMsg ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = KCShapes.Dialog,
                    colors = CardDefaults.cardColors(containerColor = Color(0xEC161822)),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .padding(horizontal = 24.dp)
                        .clip(KCShapes.Dialog)
                        .testTag("playback_error_card")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.ErrorOutline,
                            contentDescription = "Playback Error",
                            tint = Color(0xFFEF5350),
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = errorMsg,
                            color = Color.White,
                            fontSize = 13.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.playbackManager.clearPlaybackError()
                                    viewModel.playbackManager.pause()
                                    onBack()
                                },
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                                shape = KCShapes.Pill,
                                modifier = Modifier.testTag("playback_error_close_button")
                            ) {
                                Text("Close", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = {
                                    viewModel.playbackManager.clearPlaybackError()
                                    viewModel.playbackManager.setEngineMode(playbackState.engineMode, reloadIfPlaying = true)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accentBlue),
                                shape = KCShapes.Pill,
                                modifier = Modifier.testTag("playback_error_retry_button")
                            ) {
                                Text("Retry", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // Interactive Step-by-Step Fullscreen Gesture Walkthrough Overlay
        if (uiState.isGestureHelpDialogVisible && !isInPipMode) {
            com.kclab.kcplayer.ui.components.VideoGestureTutorialOverlay(
                visible = true,
                accentColor = accentBlue,
                isLandscape = isLandscape,
                onDismiss = { viewModel.setGestureHelpDialogVisible(false) }
            )
        }
    }

    // Go to Timestamp Dialog (Opened by Tapping Left/Starting Seekbar Timestamp)
    if (showGoToTimestampDialog) {
        com.kclab.kcplayer.ui.components.GoToTimestampDialog(
            currentPositionMs = playbackState.positionMs,
            durationMs = playbackState.durationMs,
            accentColor = accentBlue,
            onSeekToPosition = { targetMs ->
                viewModel.playbackManager.seekTo(targetMs)
                showCenterStatus("Seeked to ${formatTime(targetMs)}")
            },
            onDismiss = { showGoToTimestampDialog = false }
        )
    }

    if (showQuickAddChapterDialog) {
        com.kclab.kcplayer.ui.components.QuickAddChapterDialog(
            currentPositionMs = playbackState.positionMs,
            nextChapterNumber = currentVideoChapters.size + 1,
            accentColor = accentBlue,
            onSaveBulkChaptersText = { bulkText ->
                if (currentMediaId.isNotBlank()) {
                    val added = viewModel.parseAndAddChaptersFromText(currentMediaId, bulkText)
                    if (added > 0) {
                        showCenterStatus("Added $added chapters")
                    } else {
                        viewModel.addVideoChapter(currentMediaId, bulkText, playbackState.positionMs)
                        showCenterStatus("Added • $bulkText")
                    }
                }
            },
            onSaveChapter = { title, posMs ->
                if (currentMediaId.isNotBlank()) {
                    viewModel.addVideoChapter(currentMediaId, title, posMs)
                    showCenterStatus("Added • $title")
                }
            },
            onDismiss = { showQuickAddChapterDialog = false }
        )
    }

    // Online Subtitles Search & Download Dialog (OpenSubtitles)
    if (uiState.isOnlineSubtitleDialogVisible) {
        OnlineSubtitleSearchDialog(
            uiState = uiState,
            viewModel = viewModel,
            onDismiss = { viewModel.closeOnlineSubtitleDialog() }
        )
    }
}





