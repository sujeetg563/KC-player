package com.kclab.kcplayer.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.kclab.kcplayer.data.model.PlaybackRepeatMode
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.kclab.kcplayer.AudioAlbumArtStyle
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.R
import com.kclab.kcplayer.data.model.QueueItem
import com.kclab.kcplayer.data.model.VisualizerStyle
import com.kclab.kcplayer.player.PlaybackState
import androidx.compose.runtime.rememberCoroutineScope
import com.kclab.kcplayer.player.VisualizerFrame
import com.kclab.kcplayer.ui.beatbuddy.BeatBuddyCharacter
import com.kclab.kcplayer.ui.beatbuddy.BeatBuddyStageCard
import com.kclab.kcplayer.ui.components.ScallopFlowerShape
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.components.VisualEqualizerAndDspPanel
import com.kclab.kcplayer.ui.components.formatTime
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.util.PlayerDataStore
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@Composable
fun AudioPlayerScreen(
    viewModel: KCPlayerViewModel,
    playbackState: PlaybackState,
    visualizerStyle: VisualizerStyle,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val themeColors = KCTheme.colors
    val coroutineScope = rememberCoroutineScope()

    val beatBuddyEnabled by remember(context) {
        PlayerDataStore.beatBuddyEnabledFlow(context)
    }.collectAsState(initial = false)
    val beatBuddyCharKey by remember(context) {
        PlayerDataStore.beatBuddyCharacterFlow(context)
    }.collectAsState(initial = BeatBuddyCharacter.DOG.key)
    val beatBuddyCharacter = remember(beatBuddyCharKey) {
        BeatBuddyCharacter.fromKey(beatBuddyCharKey)
    }
    val beatBuddyTheme = remember(beatBuddyCharacter) {
        beatBuddyCharacter.theme()
    }

    // Strict foreground lifecycle gate so background playback runs ONLY audio (0% visualizer/GL overhead)
    val lifecycleOwner = LocalLifecycleOwner.current
    var isScreenResumed by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isScreenResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isScreenResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val favoriteAudios by viewModel.favoriteAudios.collectAsState()
    val allAudios by viewModel.allAudios.collectAsState()
    val allVideos by viewModel.allVideos.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val currentItem = playbackState.currentItem
    val isVideoAsAudio = currentItem?.id?.startsWith("audio_vid_") == true ||
        currentItem?.uri?.contains("/video/", ignoreCase = true) == true
    val matchedMedia = remember(currentItem?.mediaId, allAudios, allVideos) {
        val id = currentItem?.mediaId ?: ""
        allAudios.firstOrNull { it.id == id } ?: allVideos.firstOrNull { it.id == id }
    }
    val audioTechInfoText = remember(matchedMedia, currentItem) {
        val bytes = matchedMedia?.sizeBytes ?: 0L
        val sizeStr = when {
            bytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024f * 1024f))
            bytes >= 1024L -> String.format(java.util.Locale.US, "%d KB", bytes / 1024L)
            else -> null
        }
        val fmt = (matchedMedia?.format ?: currentItem?.format ?: "MP3").uppercase().ifBlank { "MP3" }
        val hz = if (fmt == "FLAC" || fmt == "WAV") "48.0 kHz" else "44.1 kHz"
        if (sizeStr != null) "$sizeStr • $hz • $fmt" else "$hz • $fmt"
    }
    val isCurrentFavorite = currentItem?.let { item ->
        favoriteAudios.any { it.id == item.mediaId || it.uri == item.uri }
    } ?: false

    val showLyricsOverlay = uiState.isLyricsEnabled
    var showEditLyricsDialog by remember { mutableStateOf(false) }
    var showAudioDspSheet by remember { mutableStateOf(false) }
    var showAudioQuickSettingsSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    BackHandler(enabled = showAudioDspSheet || showAudioQuickSettingsSheet || showSpeedSheet || showSleepTimerSheet || showEditLyricsDialog || uiState.isOnlineLyricsDialogVisible) {
        showAudioDspSheet = false
        showAudioQuickSettingsSheet = false
        showSpeedSheet = false
        showSleepTimerSheet = false
        showEditLyricsDialog = false
        if (uiState.isOnlineLyricsDialogVisible) viewModel.closeOnlineLyricsDialog()
    }
    val currentMediaId = currentItem?.mediaId ?: ""
    val currentLyricsText = remember(currentMediaId, currentItem?.title, currentItem?.artistOrResolution, uiState.customLyrics) {
        viewModel.getLyricsForSong(
            mediaId = currentMediaId,
            title = currentItem?.title ?: "Track",
            artist = currentItem?.artistOrResolution ?: "Unknown Artist"
        )
    }

    LaunchedEffect(currentMediaId, showLyricsOverlay) {
        if (currentMediaId.isNotBlank() && currentItem != null) {
            viewModel.autoFetchLyricsIfNeeded(
                mediaId = currentMediaId,
                title = currentItem.title,
                artist = currentItem.artistOrResolution
            )
        }
    }

    var swipeDownTotal by remember { mutableFloatStateOf(0f) }
    val swipeDownModifier = Modifier.pointerInput(onBack) {
        detectVerticalDragGestures(
            onDragStart = { swipeDownTotal = 0f },
            onDragEnd = {
                if (swipeDownTotal > 65f) {
                    onBack()
                }
                swipeDownTotal = 0f
            },
            onDragCancel = { swipeDownTotal = 0f },
            onVerticalDrag = { change, dragAmount ->
                if (dragAmount > 0f || swipeDownTotal > 0f) {
                    change.consume()
                    swipeDownTotal += dragAmount
                }
            }
        )
    }

    val activeQueue = remember(playbackState.activeQueue, uiState.activeQueue) {
        playbackState.activeQueue.ifEmpty { uiState.activeQueue }
    }
    val currentQueueIndex = remember(activeQueue, currentItem?.id, currentItem?.mediaId) {
        if (currentItem == null) -1
        else activeQueue.indexOfFirst { it.id == currentItem.id || it.mediaId == currentItem.mediaId }
    }
    val previousQueueItem = remember(activeQueue, currentQueueIndex) {
        if (currentQueueIndex > 0) activeQueue[currentQueueIndex - 1] else null
    }
    val nextQueueItem = remember(activeQueue, currentQueueIndex) {
        if (currentQueueIndex in 0 until activeQueue.lastIndex) activeQueue[currentQueueIndex + 1] else null
    }

    val coverArtworkUri = currentItem?.artworkUri.orEmpty()
    val showBlurredBg = uiState.showBlurredCoverBg && coverArtworkUri.isNotBlank()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(themeColors.bg)
            .then(swipeDownModifier)
            .testTag("audio_player_screen")
    ) {
        if (showBlurredBg) {
            val supportsHardwareBlur = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(coverArtworkUri)
                    .crossfade(true)
                    .size(if (supportsHardwareBlur) 480 else 120)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.18f
                        scaleY = 1.18f
                        alpha = when {
                            supportsHardwareBlur && themeColors.isLight -> 0.50f
                            supportsHardwareBlur -> 0.56f
                            themeColors.isLight -> 0.28f
                            else -> 0.34f
                        }
                    }
                    .then(if (supportsHardwareBlur) Modifier.blur(32.dp) else Modifier)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = if (themeColors.isLight) {
                                listOf(
                                    themeColors.bg.copy(alpha = if (supportsHardwareBlur) 0.62f else 0.76f),
                                    themeColors.bg.copy(alpha = if (supportsHardwareBlur) 0.48f else 0.68f),
                                    themeColors.bg.copy(alpha = if (supportsHardwareBlur) 0.78f else 0.88f)
                                )
                            } else {
                                listOf(
                                    Color.Black.copy(alpha = if (supportsHardwareBlur) 0.56f else 0.72f),
                                    Color.Black.copy(alpha = if (supportsHardwareBlur) 0.44f else 0.64f),
                                    Color.Black.copy(alpha = if (supportsHardwareBlur) 0.78f else 0.88f)
                                )
                            }
                        )
                    )
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            val isWide = maxWidth > 600.dp

            if (isWide) {
                // Landscape / Tablet Split KC Player Now Playing Layout
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 14.dp, end = 24.dp, top = 14.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        ArtworkWithVisualizer(
                            currentItem = currentItem,
                            previousItem = previousQueueItem,
                            nextItem = nextQueueItem,
                            isPlaying = playbackState.isPlaying,
                            isScreenResumed = isScreenResumed,
                            audioSessionId = playbackState.audioSessionId,
                            positionMs = playbackState.positionMs,
                            durationMs = playbackState.durationMs,
                            visualizerFrameFlow = viewModel.visualizerFrame,
                            visualizerStyle = visualizerStyle,
                            albumArtStyle = uiState.audioAlbumArtStyle,
                            showLyricsOverlay = showLyricsOverlay,
                            lyricsText = currentLyricsText,
                            beatBuddyEnabled = beatBuddyEnabled,
                            beatBuddyCharacter = beatBuddyCharacter,
                            onSelectBeatBuddyCharacter = { selected ->
                                coroutineScope.launch {
                                    PlayerDataStore.saveBeatBuddyCharacter(context, selected.key)
                                }
                            },
                            onToggleLyrics = { viewModel.setLyricsEnabled(!showLyricsOverlay) },
                            onEditLyrics = { showEditLyricsDialog = true },
                            onSearchOnlineLyrics = {
                                viewModel.setLyricsEnabled(true)
                                viewModel.openOnlineLyricsSearch(
                                    title = currentItem?.title ?: "",
                                    artist = currentItem?.artistOrResolution ?: ""
                                )
                            },
                            onSeekTo = { viewModel.playbackManager.seekTo(it) },
                            onNext = { viewModel.playbackManager.playNext() },
                            onPrevious = { viewModel.playbackManager.playPrevious() },
                            onSelectVisualizerStyle = { viewModel.setVisualizerStyle(it) },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 6.dp)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1.08f)
                            .fillMaxHeight()
                            .padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AudioTopBar(
                            equalizerEnabled = playbackState.equalizerEnabled,
                            isVideoAsAudio = isVideoAsAudio,
                            isLyricsMode = showLyricsOverlay && !beatBuddyEnabled,
                            onSearchOnlineLyrics = {
                                viewModel.setLyricsEnabled(true)
                                viewModel.openOnlineLyricsSearch(
                                    title = currentItem?.title ?: "",
                                    artist = currentItem?.artistOrResolution ?: ""
                                )
                            },
                            onEditLyrics = { showEditLyricsDialog = true },
                            onSwitchToVideo = { viewModel.switchCurrentAudioToVideoMode() },
                            onBack = onBack,
                            onOpenEqualizer = { showAudioDspSheet = true },
                            onOpenQueue = { viewModel.setQueueManagerVisible(true) },
                            onOpenQuickSettings = { showAudioQuickSettingsSheet = true }
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 480.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (!beatBuddyEnabled) {
                                val anyAudioFxActive = playbackState.equalizerEnabled ||
                                    playbackState.bassBoostStrength > 0 ||
                                    playbackState.surround3DEnabled ||
                                    playbackState.slowReverbEnabled ||
                                    playbackState.karaokeEnabled ||
                                    playbackState.voiceChangerPreset != com.kclab.kcplayer.data.model.VoiceChangerPreset.NORMAL ||
                                    playbackState.headphoneChannelEffect != com.kclab.kcplayer.data.model.HeadphoneChannelEffect.NORMAL ||
                                    playbackState.stereoWidening > 0.02f ||
                                    playbackState.loudnessNormalizationEnabled ||
                                    playbackState.downmixToMono
                                KCQuickActionRow(
                                    isFavorite = isCurrentFavorite,
                                    showLyrics = showLyricsOverlay,
                                    playbackSpeed = playbackState.playbackSpeed,
                                    equalizerEnabled = anyAudioFxActive,
                                    onToggleFavorite = {
                                        currentItem?.let {
                                            viewModel.toggleFavoriteById(it.mediaId, isCurrentFavorite)
                                        }
                                    },
                                    onToggleLyrics = { viewModel.setLyricsEnabled(!showLyricsOverlay) },
                                    onOpenSpeed = { showSpeedSheet = true },
                                    onOpenEqualizer = { showAudioDspSheet = true }
                                )
                            }

                            AudioMetadataSection(
                                title = currentItem?.title ?: "No track selected",
                                artist = currentItem?.artistOrResolution ?: "Unknown Artist",
                                album = currentItem?.album ?: "",
                                techInfoText = audioTechInfoText,
                                isSubtleTransparent = beatBuddyEnabled
                            )

                            Spacer(modifier = Modifier.height(2.dp))

                            AudioProgressSection(
                                positionMs = playbackState.positionMs,
                                durationMs = playbackState.durationMs,
                                isPlaying = playbackState.isPlaying,
                                energy = if (playbackState.isPlaying) 0.45f else 0f,
                                abRepeatStartMs = playbackState.abRepeatStartMs,
                                abRepeatEndMs = playbackState.abRepeatEndMs,
                                accentOverride = if (beatBuddyEnabled) beatBuddyTheme.primaryAccent else null,
                                onToggleAbRepeat = {
                                    val a = playbackState.abRepeatStartMs
                                    val b = playbackState.abRepeatEndMs
                                    when {
                                        a == null -> viewModel.playbackManager.setAbRepeatPointA()
                                        b == null -> {
                                            if (playbackState.positionMs > a + 1_000L) {
                                                viewModel.playbackManager.setAbRepeatPointB()
                                            }
                                        }
                                        else -> viewModel.playbackManager.clearAbRepeat()
                                    }
                                },
                                onClearAbRepeat = { viewModel.playbackManager.clearAbRepeat() },
                                onSeek = { viewModel.playbackManager.seekTo(it) }
                            )

                            AudioControlsSection(
                                isPlaying = playbackState.isPlaying,
                                isShuffle = playbackState.isShuffle,
                                repeatMode = playbackState.repeatMode,
                                hasPrevious = playbackState.hasPrevious,
                                hasNext = playbackState.hasNext,
                                accentOverride = if (beatBuddyEnabled) beatBuddyTheme.primaryAccent else null,
                                onAccentOverride = if (beatBuddyEnabled) beatBuddyTheme.onAccent else null,
                                playButtonCornerDp = if (beatBuddyEnabled) beatBuddyTheme.playButtonCornerDp else null,
                                onToggleShuffle = { viewModel.playbackManager.toggleShuffle() },
                                onTogglePlayPause = { viewModel.playbackManager.togglePlayPause() },
                                onPrevious = { viewModel.playbackManager.playPrevious() },
                                onNext = { viewModel.playbackManager.playNext() },
                                onToggleRepeat = { viewModel.playbackManager.toggleRepeatMode() }
                            )
                        }
                    }
                }
            } else {
                // Phone Portrait Responsive Now Playing Layout
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = if (beatBuddyEnabled) 4.dp else 8.dp, bottom = if (beatBuddyEnabled) 10.dp else 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 16.dp)) {
                        AudioTopBar(
                            equalizerEnabled = playbackState.equalizerEnabled,
                            isVideoAsAudio = isVideoAsAudio,
                            isLyricsMode = showLyricsOverlay && !beatBuddyEnabled,
                            onSearchOnlineLyrics = {
                                viewModel.setLyricsEnabled(true)
                                viewModel.openOnlineLyricsSearch(
                                    title = currentItem?.title ?: "",
                                    artist = currentItem?.artistOrResolution ?: ""
                                )
                            },
                            onEditLyrics = { showEditLyricsDialog = true },
                            onSwitchToVideo = { viewModel.switchCurrentAudioToVideoMode() },
                            onBack = onBack,
                            onOpenEqualizer = { showAudioDspSheet = true },
                            onOpenQueue = { viewModel.setQueueManagerVisible(true) },
                            onOpenQuickSettings = { showAudioQuickSettingsSheet = true }
                        )
                    }

                    // Responsive Album Artwork, Synced Lyrics, or Large Interactive BeatBuddy Game Stage
                    ArtworkWithVisualizer(
                        currentItem = currentItem,
                        previousItem = previousQueueItem,
                        nextItem = nextQueueItem,
                        isPlaying = playbackState.isPlaying,
                        isScreenResumed = isScreenResumed,
                        audioSessionId = playbackState.audioSessionId,
                        positionMs = playbackState.positionMs,
                        durationMs = playbackState.durationMs,
                        visualizerFrameFlow = viewModel.visualizerFrame,
                        visualizerStyle = visualizerStyle,
                        albumArtStyle = uiState.audioAlbumArtStyle,
                        showLyricsOverlay = showLyricsOverlay,
                        lyricsText = currentLyricsText,
                        beatBuddyEnabled = beatBuddyEnabled,
                        beatBuddyCharacter = beatBuddyCharacter,
                        onSelectBeatBuddyCharacter = { selected ->
                            coroutineScope.launch {
                                PlayerDataStore.saveBeatBuddyCharacter(context, selected.key)
                            }
                        },
                        onToggleLyrics = { viewModel.setLyricsEnabled(!showLyricsOverlay) },
                        onEditLyrics = { showEditLyricsDialog = true },
                        onSearchOnlineLyrics = {
                            viewModel.setLyricsEnabled(true)
                            viewModel.openOnlineLyricsSearch(
                                title = currentItem?.title ?: "",
                                artist = currentItem?.artistOrResolution ?: ""
                            )
                        },
                        onSeekTo = { viewModel.playbackManager.seekTo(it) },
                        onNext = { viewModel.playbackManager.playNext() },
                        onPrevious = { viewModel.playbackManager.playPrevious() },
                        onSelectVisualizerStyle = { viewModel.setVisualizerStyle(it) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(vertical = if (beatBuddyEnabled) 2.dp else 4.dp)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 520.dp)
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Album Art Shortcut Bar (hidden completely in BeatBuddy mode)
                        if (!beatBuddyEnabled) {
                            KCQuickActionRow(
                                isFavorite = isCurrentFavorite,
                                showLyrics = showLyricsOverlay,
                                playbackSpeed = playbackState.playbackSpeed,
                                equalizerEnabled = playbackState.equalizerEnabled || playbackState.bassBoostStrength > 0,
                                onToggleFavorite = {
                                    currentItem?.let {
                                        viewModel.toggleFavoriteById(it.mediaId, isCurrentFavorite)
                                    }
                                },
                                onToggleLyrics = { viewModel.setLyricsEnabled(!showLyricsOverlay) },
                                onOpenSpeed = { showSpeedSheet = true },
                                onOpenEqualizer = { showAudioDspSheet = true }
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        } else {
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        AudioMetadataSection(
                            title = currentItem?.title ?: "No track selected",
                            artist = currentItem?.artistOrResolution ?: "Unknown Artist",
                            album = currentItem?.album ?: "",
                            techInfoText = audioTechInfoText,
                            isSubtleTransparent = beatBuddyEnabled
                        )

                        Spacer(modifier = Modifier.height(if (beatBuddyEnabled) 14.dp else 18.dp))

                        AudioProgressSection(
                            positionMs = playbackState.positionMs,
                            durationMs = playbackState.durationMs,
                            isPlaying = playbackState.isPlaying,
                            energy = if (playbackState.isPlaying) 0.45f else 0f,
                            abRepeatStartMs = playbackState.abRepeatStartMs,
                            abRepeatEndMs = playbackState.abRepeatEndMs,
                            accentOverride = if (beatBuddyEnabled) beatBuddyTheme.primaryAccent else null,
                            onToggleAbRepeat = {
                                val a = playbackState.abRepeatStartMs
                                val b = playbackState.abRepeatEndMs
                                when {
                                    a == null -> viewModel.playbackManager.setAbRepeatPointA()
                                    b == null -> {
                                        if (playbackState.positionMs > a + 1_000L) {
                                            viewModel.playbackManager.setAbRepeatPointB()
                                        }
                                    }
                                    else -> viewModel.playbackManager.clearAbRepeat()
                                }
                            },
                            onClearAbRepeat = { viewModel.playbackManager.clearAbRepeat() },
                            onSeek = { viewModel.playbackManager.seekTo(it) }
                        )

                        Spacer(modifier = Modifier.height(if (beatBuddyEnabled) 14.dp else 18.dp))

                        AudioControlsSection(
                            isPlaying = playbackState.isPlaying,
                            isShuffle = playbackState.isShuffle,
                            repeatMode = playbackState.repeatMode,
                            hasPrevious = playbackState.hasPrevious,
                            hasNext = playbackState.hasNext,
                            accentOverride = if (beatBuddyEnabled) beatBuddyTheme.primaryAccent else null,
                            onAccentOverride = if (beatBuddyEnabled) beatBuddyTheme.onAccent else null,
                            playButtonCornerDp = if (beatBuddyEnabled) beatBuddyTheme.playButtonCornerDp else null,
                            onToggleShuffle = { viewModel.playbackManager.toggleShuffle() },
                            onTogglePlayPause = { viewModel.playbackManager.togglePlayPause() },
                            onPrevious = { viewModel.playbackManager.playPrevious() },
                            onNext = { viewModel.playbackManager.playNext() },
                            onToggleRepeat = { viewModel.playbackManager.toggleRepeatMode() }
                        )

                        Spacer(modifier = Modifier.height(if (beatBuddyEnabled) 8.dp else 10.dp))
                    }
                }
            }
        }

        // In-player Visual Equalizer & Complete Audio DSP Adaptive Sheet (Portrait bottom / Landscape right-edge)
        val isAudioLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        com.kclab.kcplayer.ui.components.AdaptivePlayerSheet(
            visible = showAudioDspSheet,
            isLandscape = isAudioLandscape,
            onDismiss = { showAudioDspSheet = false },
            testTag = "audio_player_dsp_sheet",
            sheetColor = themeColors.card,
            borderColor = themeColors.border,
            contentColor = themeColors.text
        ) {
            if (!isAudioLandscape) {
                com.kclab.kcplayer.ui.components.UnifiedBottomSheetDragHandle(
                    color = themeColors.muted.copy(alpha = 0.35f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = AppIcons.Equalizer,
                        contentDescription = null,
                        tint = themeColors.text,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Equalizer & Audio DSP",
                        color = themeColors.text,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            androidx.compose.material3.HorizontalDivider(color = themeColors.border)
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                VisualEqualizerAndDspPanel(
                    playbackState = playbackState,
                    viewModel = viewModel,
                    accentColor = themeColors.accent,
                    cardBg = themeColors.card2,
                    cardAltBg = themeColors.bg,
                    borderColor = themeColors.border,
                    textColor = themeColors.text,
                    mutedColor = themeColors.muted,
                    onOpenSystemEq = { viewModel.openSystemEqualizer(context) },
                    showEqualizerCard = true,
                    showFullDspControls = true,
                    showAudioTracks = true
                )
            }
        }

        // Playback Speed Unified Adaptive Player Sheet
        com.kclab.kcplayer.ui.components.AdaptivePlayerSheet(
            visible = showSpeedSheet,
            isLandscape = isAudioLandscape,
            onDismiss = { showSpeedSheet = false },
            testTag = "audio_speed_sheet",
            sheetColor = themeColors.card,
            borderColor = themeColors.border,
            contentColor = themeColors.text
        ) {
            if (!isAudioLandscape) {
                com.kclab.kcplayer.ui.components.UnifiedBottomSheetDragHandle(
                    color = themeColors.muted.copy(alpha = 0.35f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Playback Speed",
                        color = themeColors.text,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Current: ${String.format(java.util.Locale.US, "%.2gx", playbackState.playbackSpeed)}",
                        color = themeColors.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            androidx.compose.material3.HorizontalDivider(color = themeColors.border)
            Spacer(modifier = Modifier.height(8.dp))
            val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                speeds.forEach { spd ->
                    val selected = kotlin.math.abs(playbackState.playbackSpeed - spd) < 0.05f
                    val speedIcon = when {
                        spd <= 0.5f -> AppIcons.FastRewind
                        spd < 1.0f -> AppIcons.Replay10
                        spd == 1.0f -> AppIcons.PlayArrow
                        spd <= 1.25f -> AppIcons.Speed
                        spd <= 1.5f -> AppIcons.Forward10
                        spd <= 1.75f -> AppIcons.FastForward
                        else -> AppIcons.SkipNext
                    }
                    Surface(
                        shape = KCShapes.Card,
                        color = if (selected) themeColors.accent.copy(alpha = 0.14f) else themeColors.card2,
                        border = BorderStroke(
                            1.dp,
                            if (selected) themeColors.accent.copy(alpha = 0.5f) else themeColors.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(KCShapes.Card)
                            .clickable {
                                viewModel.playbackManager.setPlaybackSpeed(spd)
                                showSpeedSheet = false
                            }
                            .testTag("audio_speed_option_${spd}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = speedIcon,
                                contentDescription = null,
                                tint = if (selected) themeColors.accent else themeColors.text,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "${spd}x" + if (spd == 1.0f) " (Normal)" else "",
                                color = if (selected) themeColors.accent else themeColors.text,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Icon(
                                    imageVector = AppIcons.Check,
                                    contentDescription = "Selected",
                                    tint = themeColors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Sleep Timer Unified Adaptive Player Sheet
        val timerActive = uiState.activeSleepTimerMinutes > 0 || uiState.sleepTimerEndOfFile
        val minuteOptions = listOf(15 to "15 minutes", 30 to "30 minutes", 45 to "45 minutes", 60 to "60 minutes")
        val sleepSubtitleText = when {
            uiState.sleepTimerEndOfFile -> "Active: Stop at end of current file"
            uiState.activeSleepTimerMinutes > 0 -> "Active: ${uiState.activeSleepTimerMinutes} min"
            else -> "Pause playback automatically"
        }
        com.kclab.kcplayer.ui.components.AdaptivePlayerSheet(
            visible = showSleepTimerSheet,
            isLandscape = isAudioLandscape,
            onDismiss = { showSleepTimerSheet = false },
            testTag = "audio_sleep_timer_sheet",
            sheetColor = themeColors.card,
            borderColor = themeColors.border,
            contentColor = themeColors.text
        ) {
            if (!isAudioLandscape) {
                com.kclab.kcplayer.ui.components.UnifiedBottomSheetDragHandle(
                    color = themeColors.muted.copy(alpha = 0.35f)
                )
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Sleep Timer",
                    color = themeColors.text,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp
                )
                Text(
                    text = sleepSubtitleText,
                    color = if (timerActive) themeColors.accent else themeColors.muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            androidx.compose.material3.HorizontalDivider(color = themeColors.border)
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val offSelected = !timerActive
                Surface(
                    shape = KCShapes.Card,
                    color = if (offSelected) themeColors.accent.copy(alpha = 0.14f) else themeColors.card2,
                    border = BorderStroke(
                        1.dp,
                        if (offSelected) themeColors.accent.copy(alpha = 0.5f) else themeColors.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(KCShapes.Card)
                        .clickable {
                            viewModel.setSleepTimer(0)
                            showSleepTimerSheet = false
                        }
                        .testTag("audio_sleep_off")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = null,
                            tint = if (timerActive) themeColors.iosRed else themeColors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Off",
                            color = if (timerActive) themeColors.iosRed else themeColors.accent,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (offSelected) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = "Selected",
                                tint = themeColors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                minuteOptions.forEach { (mins, label) ->
                    val selected = !uiState.sleepTimerEndOfFile && uiState.activeSleepTimerMinutes == mins
                    val minIcon = when (mins) {
                        15 -> AppIcons.Timer
                        30 -> AppIcons.History
                        45 -> AppIcons.DarkMode
                        else -> AppIcons.Speed
                    }
                    Surface(
                        shape = KCShapes.Card,
                        color = if (selected) themeColors.accent.copy(alpha = 0.14f) else themeColors.card2,
                        border = BorderStroke(
                            1.dp,
                            if (selected) themeColors.accent.copy(alpha = 0.5f) else themeColors.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(KCShapes.Card)
                            .clickable {
                                viewModel.setSleepTimer(mins)
                                showSleepTimerSheet = false
                            }
                            .testTag("audio_sleep_${mins}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = minIcon,
                                contentDescription = null,
                                tint = if (selected) themeColors.accent else themeColors.text,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = label,
                                color = if (selected) themeColors.accent else themeColors.text,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Icon(
                                    imageVector = AppIcons.Check,
                                    contentDescription = "Selected",
                                    tint = themeColors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                val eofSelected = uiState.sleepTimerEndOfFile
                Surface(
                    shape = KCShapes.Card,
                    color = if (eofSelected) themeColors.accent.copy(alpha = 0.14f) else themeColors.card2,
                    border = BorderStroke(
                        1.dp,
                        if (eofSelected) themeColors.accent.copy(alpha = 0.5f) else themeColors.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(KCShapes.Card)
                        .clickable {
                            viewModel.setSleepTimerEndOfFile(true)
                            showSleepTimerSheet = false
                        }
                        .testTag("audio_sleep_eof")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.SkipNext,
                            contentDescription = null,
                            tint = if (eofSelected) themeColors.accent else themeColors.text,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "End of current file",
                            color = if (eofSelected) themeColors.accent else themeColors.text,
                            fontWeight = if (eofSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (eofSelected) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = "Selected",
                                tint = themeColors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Enhanced Audio Quick Settings Sheet (Portrait: Bottom Sheet / Landscape: Right Half-Screen Sheet)
        com.kclab.kcplayer.ui.components.AdaptivePlayerSheet(
            visible = showAudioQuickSettingsSheet,
            isLandscape = isAudioLandscape,
            onDismiss = { showAudioQuickSettingsSheet = false },
            testTag = "audio_quick_settings_sheet",
            sheetColor = themeColors.card,
            borderColor = themeColors.border,
            contentColor = themeColors.text
        ) {
            if (!isAudioLandscape) {
                com.kclab.kcplayer.ui.components.UnifiedBottomSheetDragHandle(
                    color = themeColors.muted.copy(alpha = 0.35f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Audio Quick Settings",
                    color = themeColors.text,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            androidx.compose.material3.HorizontalDivider(color = themeColors.border)
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // BeatBuddy 3D Mode + Character Picker
                Surface(
                    shape = KCShapes.Card,
                    color = themeColors.card2,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (beatBuddyEnabled) themeColors.accent.copy(alpha = 0.55f) else themeColors.border
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = AppIcons.AutoAwesome,
                                    contentDescription = "BeatBuddy 3D",
                                    tint = if (beatBuddyEnabled) themeColors.accent else themeColors.text,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "BeatBuddy 3D",
                                        color = themeColors.text,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = if (beatBuddyEnabled) {
                                            "Active · ${beatBuddyCharacter.displayName}"
                                        } else {
                                            "Off · Standard Album Art"
                                        },
                                        color = themeColors.muted,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            Surface(
                                shape = KCShapes.Pill,
                                color = if (beatBuddyEnabled) themeColors.accent else themeColors.card,
                                border = BorderStroke(
                                    1.dp,
                                    if (beatBuddyEnabled) themeColors.accent else themeColors.border
                                ),
                                modifier = Modifier
                                    .clip(KCShapes.Pill)
                                    .clickable {
                                        val nextEnabled = !beatBuddyEnabled
                                        if (nextEnabled) {
                                            viewModel.setLyricsEnabled(false)
                                        }
                                        coroutineScope.launch {
                                            PlayerDataStore.saveBeatBuddyEnabled(context, nextEnabled)
                                        }
                                    }
                                    .testTag("quick_settings_beatbuddy_toggle")
                            ) {
                                Text(
                                    text = if (beatBuddyEnabled) "ON" else "OFF",
                                    color = if (beatBuddyEnabled) themeColors.onAccent else themeColors.text,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BeatBuddyCharacter.entries.forEach { char ->
                                val isCharSelected = beatBuddyEnabled && beatBuddyCharacter == char
                                Surface(
                                    shape = KCShapes.Pill,
                                    color = if (isCharSelected) themeColors.accent else themeColors.card,
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (isCharSelected) themeColors.accent else themeColors.border
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(KCShapes.Pill)
                                        .clickable {
                                            viewModel.setLyricsEnabled(false)
                                            coroutineScope.launch {
                                                PlayerDataStore.saveBeatBuddyCharacter(context, char.key)
                                                if (!beatBuddyEnabled) {
                                                    PlayerDataStore.saveBeatBuddyEnabled(context, true)
                                                }
                                            }
                                        }
                                        .testTag("quick_settings_beatbuddy_char_${char.key}")
                                ) {
                                    Text(
                                        text = char.displayName,
                                        color = if (isCharSelected) themeColors.onAccent else themeColors.text,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Visualizer & Blurred Cover Background Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val visActive = visualizerStyle != VisualizerStyle.NONE
                    Surface(
                        shape = KCShapes.Card,
                        color = if (visActive) themeColors.accent else themeColors.card2,
                        modifier = Modifier
                            .weight(1f)
                            .clip(KCShapes.Card)
                            .clickable {
                                val all = VisualizerStyle.selectableStyles
                                val currentNormalized = visualizerStyle.normalized()
                                val nextIdx = (all.indexOf(currentNormalized) + 1) % all.size
                                viewModel.setVisualizerStyle(all[nextIdx])
                            }
                            .testTag("quick_settings_visualizer_button")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.BarChart,
                                contentDescription = "Visualizer",
                                tint = if (visActive) themeColors.onAccent else themeColors.text,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Visualizer",
                                color = if (visActive) themeColors.onAccent else themeColors.text,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = visualizerStyle.displayName,
                                color = if (visActive) themeColors.onAccent.copy(alpha = 0.85f) else themeColors.muted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val blurActive = uiState.showBlurredCoverBg
                    Surface(
                        shape = KCShapes.Card,
                        color = if (blurActive) themeColors.accent else themeColors.card2,
                        modifier = Modifier
                            .weight(1f)
                            .clip(KCShapes.Card)
                            .clickable {
                                viewModel.setShowBlurredCoverBg(!blurActive)
                            }
                            .testTag("quick_settings_blurred_bg_toggle")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Palette,
                                contentDescription = "Blurred Background",
                                tint = if (blurActive) themeColors.onAccent else themeColors.text,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Blurred BG",
                                color = if (blurActive) themeColors.onAccent else themeColors.text,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (blurActive) "On" else "Off",
                                color = if (blurActive) themeColors.onAccent.copy(alpha = 0.85f) else themeColors.muted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Album Art Style Picker (Disc Style + 3 other styles)
                Surface(
                    shape = KCShapes.Card,
                    color = themeColors.card2,
                    border = BorderStroke(1.dp, themeColors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Album,
                                contentDescription = "Album Art Style",
                                tint = themeColors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Album Art Style",
                                color = themeColors.text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        AudioAlbumArtStyle.entries.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { style ->
                                    val isSelected = uiState.audioAlbumArtStyle == style
                                    Surface(
                                        shape = KCShapes.Pill,
                                        color = if (isSelected) themeColors.accent else themeColors.card,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) themeColors.accent else themeColors.border
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .clip(KCShapes.Pill)
                                            .clickable { viewModel.setAudioAlbumArtStyle(style) }
                                            .testTag("quick_settings_art_style_${style.key.lowercase()}")
                                    ) {
                                        Text(
                                            text = style.label,
                                            color = if (isSelected) themeColors.onAccent else themeColors.text,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 9.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick Audio Effects & Tools Grid (2 rows x 3 cols)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        Triple("3D Audio", AppIcons.Headphones, playbackState.surround3DEnabled) to {
                            viewModel.playbackManager.setSurround3D(!playbackState.surround3DEnabled)
                        },
                        Triple("Slow+Reverb", AppIcons.Speed, playbackState.slowReverbEnabled) to {
                            viewModel.playbackManager.setSlowReverb(!playbackState.slowReverbEnabled)
                        },
                        Triple(
                            "Equalizer",
                            AppIcons.Equalizer,
                            playbackState.equalizerEnabled ||
                                playbackState.bassBoostStrength > 0 ||
                                playbackState.volumeBoost > 1.01f ||
                                playbackState.karaokeEnabled ||
                                playbackState.loudnessNormalizationEnabled ||
                                playbackState.downmixToMono ||
                                playbackState.voiceChangerPreset != com.kclab.kcplayer.data.model.VoiceChangerPreset.NORMAL ||
                                playbackState.headphoneChannelEffect != com.kclab.kcplayer.data.model.HeadphoneChannelEffect.NORMAL
                        ) to {
                            showAudioQuickSettingsSheet = false
                            showAudioDspSheet = true
                        }
                    ).forEach { (meta, action) ->
                        val (label, icon, active) = meta
                        Surface(
                            shape = KCShapes.Card,
                            color = if (active) themeColors.accent else themeColors.card2,
                            modifier = Modifier
                                .weight(1f)
                                .clip(KCShapes.Card)
                                .clickable { action() }
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (active) themeColors.onAccent else themeColors.text,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = label,
                                    color = if (active) themeColors.onAccent else themeColors.text,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        Triple(
                            "Sleep Timer",
                            AppIcons.Timer,
                            uiState.activeSleepTimerMinutes > 0 || uiState.sleepTimerEndOfFile
                        ) to {
                            showAudioQuickSettingsSheet = false
                            showSleepTimerSheet = true
                        },
                        Triple("Share", AppIcons.Share, false) to {
                            showAudioQuickSettingsSheet = false
                            currentItem?.let { item ->
                                val matched = allAudios.find { it.id == item.mediaId }
                                com.kclab.kcplayer.util.SystemPermissionHelper.shareMediaFile(
                                    context = context,
                                    rawUri = item.uri,
                                    filePath = matched?.filePath.orEmpty(),
                                    title = item.title,
                                    mimeType = matched?.mimeType?.ifBlank { "audio/*" } ?: "audio/*"
                                )
                            }
                        },
                        Triple("Info", AppIcons.Info, false) to {
                            showAudioQuickSettingsSheet = false
                            currentItem?.let { item ->
                                val mediaItem = allAudios.find { it.id == item.mediaId }
                                    ?: com.kclab.kcplayer.data.model.MediaItem(
                                        id = item.mediaId,
                                        title = item.title,
                                        filePath = item.uri,
                                        uri = item.uri,
                                        mediaType = com.kclab.kcplayer.data.model.MediaType.AUDIO,
                                        durationMs = playbackState.durationMs
                                    )
                                viewModel.setVideoInfoDialogVisible(mediaItem)
                            }
                        }
                    ).forEach { (meta, action) ->
                        val (label, icon, active) = meta
                        Surface(
                            shape = KCShapes.Card,
                            color = if (active) themeColors.accent else themeColors.card2,
                            modifier = Modifier
                                .weight(1f)
                                .clip(KCShapes.Card)
                                .clickable { action() }
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (active) themeColors.onAccent else themeColors.text,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = label,
                                    color = if (active) themeColors.onAccent else themeColors.text,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
        // Edit Song Lyrics Unified Adaptive Player Sheet
        val editItem = currentItem
        var draftLyrics by remember(editItem?.mediaId, currentLyricsText) {
            mutableStateOf(if (editItem != null) uiState.customLyrics[editItem.mediaId] ?: "" else "")
        }
        com.kclab.kcplayer.ui.components.AdaptivePlayerSheet(
            visible = showEditLyricsDialog && editItem != null,
            isLandscape = isAudioLandscape,
            onDismiss = { showEditLyricsDialog = false },
            testTag = "audio_edit_lyrics_sheet",
            sheetColor = themeColors.card,
            borderColor = themeColors.border,
            contentColor = themeColors.text
        ) {
            if (!isAudioLandscape) {
                com.kclab.kcplayer.ui.components.UnifiedBottomSheetDragHandle(
                    color = themeColors.muted.copy(alpha = 0.35f)
                )
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Edit Song Lyrics",
                    color = themeColors.text,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp
                )
                if (editItem != null) {
                    Text(
                        text = editItem.title,
                        color = themeColors.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            androidx.compose.material3.HorizontalDivider(color = themeColors.border)
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (editItem != null) {
                    Surface(
                        shape = KCShapes.Card,
                        color = themeColors.accent.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .clickable {
                                showEditLyricsDialog = false
                                viewModel.setLyricsEnabled(true)
                                viewModel.openOnlineLyricsSearch(
                                    title = editItem.title,
                                    artist = editItem.artistOrResolution
                                )
                            }
                            .testTag("open_online_lyrics_from_edit")
                    ) {
                        Text(
                            text = "Search & Download Synced Lyrics Online (LRCLIB / Providers)",
                            color = themeColors.accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
                androidx.compose.material3.OutlinedTextField(
                    value = draftLyrics,
                    onValueChange = { draftLyrics = it },
                    placeholder = { Text("Paste .lrc synced or plain lyrics here...") },
                    minLines = 6,
                    maxLines = 12,
                    shape = KCShapes.TextField,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                androidx.compose.material3.OutlinedButton(
                    onClick = { showEditLyricsDialog = false },
                    shape = KCShapes.Pill,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Cancel", color = themeColors.text, fontWeight = FontWeight.Bold)
                }
                androidx.compose.material3.Button(
                    onClick = {
                        if (editItem != null) {
                            viewModel.saveLyricsForSong(editItem.mediaId, draftLyrics)
                        }
                        showEditLyricsDialog = false
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = themeColors.accent,
                        contentColor = themeColors.onAccent
                    ),
                    shape = KCShapes.Pill,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Save Lyrics", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Online Synced Lyrics Finder Unified Adaptive Player Sheet
        OnlineLyricsSearchDialog(
            visible = uiState.isOnlineLyricsDialogVisible,
            isLandscape = isAudioLandscape,
            queryTitle = uiState.onlineLyricsQueryTitle,
            queryArtist = uiState.onlineLyricsQueryArtist,
            isSearching = uiState.isSearchingOnlineLyrics,
            statusMessage = uiState.onlineLyricsStatusMessage,
            results = uiState.onlineLyricsResults,
            onSearch = { title, artist -> viewModel.searchOnlineLyrics(title, artist) },
            onSelectLyrics = { item ->
                viewModel.setLyricsEnabled(true)
                viewModel.downloadAndApplyOnlineLyrics(currentMediaId, item)
            },
            onDismiss = { viewModel.closeOnlineLyricsDialog() }
        )
    }
}

@Composable
private fun OnlineLyricsSearchDialog(
    visible: Boolean,
    isLandscape: Boolean,
    queryTitle: String,
    queryArtist: String,
    isSearching: Boolean,
    statusMessage: String?,
    results: List<com.kclab.kcplayer.OnlineLyricsItem>,
    onSearch: (String, String) -> Unit,
    onSelectLyrics: (com.kclab.kcplayer.OnlineLyricsItem) -> Unit,
    onDismiss: () -> Unit
) {
    val themeColors = KCTheme.colors
    var titleText by remember(queryTitle) { mutableStateOf(queryTitle) }
    var artistText by remember(queryArtist) { mutableStateOf(queryArtist) }

    com.kclab.kcplayer.ui.components.AdaptivePlayerSheet(
        visible = visible,
        isLandscape = isLandscape,
        onDismiss = onDismiss,
        testTag = "audio_online_lyrics_sheet",
        sheetColor = themeColors.card,
        borderColor = themeColors.border,
        contentColor = themeColors.text
    ) {
        if (!isLandscape) {
            com.kclab.kcplayer.ui.components.UnifiedBottomSheetDragHandle(
                color = themeColors.muted.copy(alpha = 0.35f)
            )
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Synced Lyrics Finder",
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = themeColors.text
            )
            Text(
                text = "Search LRCLIB & online synced lyric providers (.lrc)",
                fontSize = 12.sp,
                color = themeColors.muted
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        androidx.compose.material3.HorizontalDivider(color = themeColors.border)
        Spacer(modifier = Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            androidx.compose.material3.OutlinedTextField(
                value = titleText,
                onValueChange = { titleText = it },
                label = { Text("Track Title", fontSize = 11.sp) },
                singleLine = true,
                shape = KCShapes.TextField,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("online_lyrics_title_input")
            )

            androidx.compose.material3.OutlinedTextField(
                value = artistText,
                onValueChange = { artistText = it },
                label = { Text("Artist (Optional)", fontSize = 11.sp) },
                singleLine = true,
                shape = KCShapes.TextField,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("online_lyrics_artist_input")
            )

            androidx.compose.material3.Button(
                onClick = { onSearch(titleText, artistText) },
                enabled = !isSearching && titleText.isNotBlank(),
                shape = KCShapes.Pill,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = themeColors.accent,
                    contentColor = themeColors.onAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("online_lyrics_search_btn")
            ) {
                Text(
                    text = if (isSearching) "Searching Lyrics..." else "Search Synced Lyrics",
                    fontWeight = FontWeight.Bold
                )
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage,
                    color = themeColors.accent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            results.forEach { item ->
                val hasLrc = !item.syncedLyricsLrc.isNullOrBlank()
                Surface(
                    shape = KCShapes.Card,
                    color = themeColors.card2,
                    border = BorderStroke(1.dp, themeColors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KCShapes.Card)
                        .clickable { onSelectLyrics(item) }
                        .testTag("online_lyrics_item_${item.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.trackName,
                                color = themeColors.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${item.artistName} • ${item.albumName} • ${item.source}",
                                color = themeColors.muted,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = KCShapes.Pill,
                            color = if (hasLrc) themeColors.accent.copy(alpha = 0.18f) else themeColors.card
                        ) {
                            Text(
                                text = if (hasLrc) "SYNCED .LRC" else "PLAIN",
                                color = if (hasLrc) themeColors.accent else themeColors.text,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        androidx.compose.material3.OutlinedButton(
            onClick = onDismiss,
            shape = KCShapes.Pill,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Close", color = themeColors.text, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AudioTopBar(
    equalizerEnabled: Boolean = false,
    isVideoAsAudio: Boolean = false,
    isLyricsMode: Boolean = false,
    onSearchOnlineLyrics: () -> Unit = {},
    onEditLyrics: () -> Unit = {},
    onSwitchToVideo: () -> Unit = {},
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenQuickSettings: () -> Unit = {}
) {
    val themeColors = KCTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .testTag("audio_back_button")
            ) {
                Icon(
                    imageVector = AppIcons.ChevronDown,
                    contentDescription = "Minimize Player",
                    tint = themeColors.text,
                    modifier = Modifier.size(24.dp)
                )
            }
            if (isVideoAsAudio) {
                IconButton(
                    onClick = onSwitchToVideo,
                    modifier = Modifier
                        .testTag("audio_switch_to_video_button")
                ) {
                    Icon(
                        imageVector = AppIcons.VideoTab,
                        contentDescription = "Play as Video",
                        tint = themeColors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (isLyricsMode) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = KCShapes.Pill,
                    color = themeColors.card2.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, themeColors.border),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(KCShapes.Pill)
                        .clickable(onClick = onSearchOnlineLyrics)
                        .testTag("audio_online_lyrics_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Search,
                            contentDescription = "Find Lyrics",
                            tint = themeColors.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Find Lyrics",
                            color = themeColors.accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = KCShapes.Pill,
                    color = themeColors.card2.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, themeColors.border),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(KCShapes.Pill)
                        .clickable(onClick = onEditLyrics)
                        .testTag("audio_edit_lyrics_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Edit,
                            contentDescription = "Edit Lyrics",
                            tint = themeColors.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Edit",
                            color = themeColors.accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else {
            Text(
                text = "NOW PLAYING",
                fontSize = 13.sp,
                letterSpacing = 2.4.sp,
                color = themeColors.text,
                fontWeight = FontWeight.Black,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { onBack() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Music Queue in top bar
            IconButton(
                onClick = onOpenQueue,
                modifier = Modifier
                    .testTag("audio_queue_button")
            ) {
                Icon(
                    imageVector = AppIcons.QueueMusic,
                    contentDescription = "Music Queue",
                    tint = themeColors.text,
                    modifier = Modifier.size(20.dp)
                )
            }
            // Audio Quick Settings button
            IconButton(
                onClick = onOpenQuickSettings,
                modifier = Modifier
                    .testTag("audio_quick_settings_button")
            ) {
                Icon(
                    imageVector = AppIcons.MoreVert,
                    contentDescription = "Audio Quick Settings",
                    tint = themeColors.text,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private data class ParsedLrcLine(
    val timestampMs: Long?,
    val text: String
)

private val lrcLineRegex = Regex("""^\[(\d{1,3}):(\d{2})(?:\.(\d{1,3}))?]\s*(.*)$""")

private fun parseLyricsLines(rawLyrics: String): List<ParsedLrcLine> {
    return rawLyrics.lines().mapNotNull { line ->
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return@mapNotNull null
        val match = lrcLineRegex.find(trimmed)
        if (match != null) {
            val min = match.groupValues[1].toLongOrNull() ?: 0L
            val sec = match.groupValues[2].toLongOrNull() ?: 0L
            val fracRaw = match.groupValues[3]
            val ms = when (fracRaw.length) {
                1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                3 -> fracRaw.toLongOrNull() ?: 0L
                else -> 0L
            }
            val content = match.groupValues[4].ifBlank { "♪" }
            ParsedLrcLine(timestampMs = (min * 60L + sec) * 1000L + ms, text = content)
        } else {
            ParsedLrcLine(timestampMs = null, text = trimmed)
        }
    }
}

@Composable
fun ArtworkWithVisualizer(
    currentItem: QueueItem?,
    previousItem: QueueItem? = null,
    nextItem: QueueItem? = null,
    isPlaying: Boolean,
    isScreenResumed: Boolean = true,
    audioSessionId: Int = 0,
    positionMs: Long = 0L,
    durationMs: Long = 0L,
    visualizerFrameFlow: StateFlow<VisualizerFrame>,
    visualizerStyle: VisualizerStyle,
    albumArtStyle: AudioAlbumArtStyle = AudioAlbumArtStyle.ROUNDED_CARD,
    showLyricsOverlay: Boolean = false,
    lyricsText: String = "",
    beatBuddyEnabled: Boolean = false,
    beatBuddyCharacter: BeatBuddyCharacter = BeatBuddyCharacter.DOG,
    onSelectBeatBuddyCharacter: (BeatBuddyCharacter) -> Unit = {},
    onToggleLyrics: () -> Unit = {},
    onEditLyrics: () -> Unit = {},
    onSearchOnlineLyrics: () -> Unit = {},
    onSeekTo: (Long) -> Unit = {},
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSelectVisualizerStyle: (VisualizerStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    val themeColors = KCTheme.colors
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    val animatedOffsetX by animateFloatAsState(targetValue = dragOffsetX, label = "artwork_swipe")

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        if (showLyricsOverlay && !beatBuddyEnabled) {
            // LYRICS MODE: Find Lyrics & Edit pills sit cleanly ABOVE the synced lyrics stage (ONLY in lyrics mode)
            val parsedLines = remember(lyricsText, durationMs) {
                val rawParsed = parseLyricsLines(lyricsText)
                if (rawParsed.isNotEmpty() && rawParsed.all { it.timestampMs == null }) {
                    val totalDur = durationMs.takeIf { it > 0L } ?: (rawParsed.size * 3500L)
                    val step = (totalDur / rawParsed.size.coerceAtLeast(1)).coerceAtLeast(2200L)
                    rawParsed.mapIndexed { idx, line ->
                        line.copy(timestampMs = idx * step)
                    }
                } else {
                    rawParsed
                }
            }
            var frozenLineIndex by remember(lyricsText) { androidx.compose.runtime.mutableIntStateOf(0) }
            val computedIndex = remember(parsedLines, positionMs) {
                val idx = parsedLines.indexOfLast { line ->
                    line.timestampMs != null && line.timestampMs <= positionMs
                }
                if (idx >= 0) idx else 0
            }
            LaunchedEffect(computedIndex, isPlaying) {
                if (isPlaying) {
                    frozenLineIndex = computedIndex
                }
            }
            val activeLineIndex = if (isPlaying) computedIndex else frozenLineIndex

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("lyrics_only_stage"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 18.dp)
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (dragOffsetX < -80f) {
                                        onNext()
                                    } else if (dragOffsetX > 80f) {
                                        onPrevious()
                                    }
                                    dragOffsetX = 0f
                                },
                                onDragCancel = { dragOffsetX = 0f },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetX = (dragOffsetX + dragAmount).coerceIn(-200f, 200f)
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = activeLineIndex.coerceIn(0, (parsedLines.size - 1).coerceAtLeast(0)),
                        transitionSpec = {
                            (fadeIn(tween(150)) + slideInVertically(tween(150)) { it / 3 }) togetherWith
                                (fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 3 })
                        },
                        label = "synced_lyrics_3line"
                    ) { centerIdx ->
                        val prevLine = parsedLines.getOrNull(centerIdx - 1)
                        val currLine = parsedLines.getOrNull(centerIdx)
                        val nextLine = parsedLines.getOrNull(centerIdx + 1)

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            val prevText = prevLine?.text
                            if (!prevText.isNullOrBlank()) {
                                val prevTs = prevLine.timestampMs
                                Text(
                                    text = prevText,
                                    color = themeColors.text.copy(alpha = 0.42f),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 24.sp,
                                    letterSpacing = (-0.2).sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = prevTs != null) {
                                            prevTs?.let {
                                                frozenLineIndex = (centerIdx - 1).coerceAtLeast(0)
                                                onSeekTo(it)
                                            }
                                        }
                                )
                            }

                            Text(
                                text = currLine?.text ?: "♪ Instrumental / No Lyrics ♪",
                                color = themeColors.accent,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Black,
                                lineHeight = 33.sp,
                                letterSpacing = (-0.5).sp,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = currLine?.timestampMs != null) {
                                        currLine?.timestampMs?.let { onSeekTo(it) }
                                    }
                            )

                            val nextText = nextLine?.text
                            if (!nextText.isNullOrBlank()) {
                                val nextTs = nextLine.timestampMs
                                Text(
                                    text = nextText,
                                    color = themeColors.text.copy(alpha = 0.42f),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 24.sp,
                                    letterSpacing = (-0.2).sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = nextTs != null) {
                                            nextLine.timestampMs?.let {
                                                frozenLineIndex = (centerIdx + 1).coerceAtMost((parsedLines.size - 1).coerceAtLeast(0))
                                                onSeekTo(it)
                                            }
                                        }
                                )
                            }
                        }
                    }
                }
            }
        } else if (beatBuddyEnabled) {
            // BEATBUDDY GAME STAGE: Full-bleed large transparent 3D character + interactive rhythm arena
            BeatBuddyStageCard(
                character = beatBuddyCharacter,
                isPlaying = isPlaying,
                audioSessionId = audioSessionId,
                visualizerFrameFlow = visualizerFrameFlow,
                artworkUri = currentItem?.artworkUri,
                onSelectCharacter = onSelectBeatBuddyCharacter,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // ALBUM ARTWORK MODES (Disc Style + 3 distinct visual frames)
            val horizontalMargin = if (maxWidth < 360.dp) 28.dp else 44.dp
            val mainCardSize = minOf(
                (maxWidth - horizontalMargin).coerceAtLeast(140.dp),
                (maxHeight - 16.dp).coerceAtLeast(140.dp)
            ).coerceIn(140.dp, 380.dp)

            var discAngle by remember { mutableFloatStateOf(0f) }
            LaunchedEffect(isPlaying, isScreenResumed, albumArtStyle) {
                if (isPlaying && isScreenResumed &&
                    (albumArtStyle == AudioAlbumArtStyle.DISC_STYLE || albumArtStyle == AudioAlbumArtStyle.VINYL_SLEEVE)
                ) {
                    var lastNanos = 0L
                    while (true) {
                        androidx.compose.runtime.withFrameNanos { frameNanos ->
                            if (lastNanos != 0L) {
                                val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                                discAngle = (discAngle + dt * 36f) % 360f
                            }
                            lastNanos = frameNanos
                        }
                    }
                }
            }

            val swipeArtModifier = Modifier
                .graphicsLayer {
                    translationX = animatedOffsetX
                    rotationZ = (animatedOffsetX / 440f) * 4f
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (dragOffsetX < -80f) {
                                onNext()
                            } else if (dragOffsetX > 80f) {
                                onPrevious()
                            }
                            dragOffsetX = 0f
                        },
                        onDragCancel = { dragOffsetX = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragOffsetX = (dragOffsetX + dragAmount).coerceIn(-200f, 200f)
                        }
                    )
                }

            when (albumArtStyle) {
                AudioAlbumArtStyle.DISC_STYLE -> {
                    Box(
                        modifier = Modifier
                            .size(mainCardSize)
                            .then(swipeArtModifier)
                            .testTag("album_artwork_card"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .shadow(
                                    elevation = if (themeColors.isLight) 24.dp else 16.dp,
                                    shape = CircleShape,
                                    ambientColor = Color.Black.copy(alpha = 0.65f),
                                    spotColor = Color.Black.copy(alpha = 0.65f)
                                )
                                .clip(CircleShape)
                                .background(Color(0xFF13151A))
                                .graphicsLayer { rotationZ = discAngle },
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val r = size.minDimension / 2f
                                val center = Offset(size.width / 2f, size.height / 2f)
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(Color(0xFF23262F), Color(0xFF101216), Color(0xFF1A1D24)),
                                        center = center,
                                        radius = r
                                    ),
                                    radius = r,
                                    center = center
                                )
                                listOf(0.94f, 0.87f, 0.80f, 0.73f, 0.66f).forEach { frac ->
                                    drawCircle(
                                        color = Color.White.copy(alpha = 0.08f),
                                        radius = r * frac,
                                        center = center,
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                                    )
                                }
                                drawCircle(
                                    color = themeColors.accent.copy(alpha = 0.35f),
                                    radius = r * 0.985f,
                                    center = center,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                                )
                            }

                            // Rotating center label artwork
                            Box(
                                modifier = Modifier
                                    .size(mainCardSize * 0.56f)
                                    .clip(CircleShape)
                                    .background(themeColors.card2),
                                contentAlignment = Alignment.Center
                            ) {
                                AlbumCoverImageContent(
                                    currentItem = currentItem,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // Center spindle ring & hole
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(themeColors.accent.copy(alpha = 0.85f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(themeColors.bg)
                                )
                            }
                        }

                        if (visualizerStyle != VisualizerStyle.NONE && isScreenResumed) {
                            val activeVisualizerFrame by visualizerFrameFlow.collectAsStateWithLifecycle()
                            DynamicArtworkSpectrum(
                                isPlaying = isPlaying,
                                visualizerFrame = activeVisualizerFrame,
                                visualizerStyle = visualizerStyle,
                                modifier = Modifier
                                    .fillMaxWidth(0.76f)
                                    .height(84.dp)
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 14.dp)
                                    .testTag("album_art_visualizer_overlay")
                            )
                        }
                    }
                }

                AudioAlbumArtStyle.CIRCLE_ART -> {
                    Card(
                        shape = CircleShape,
                        colors = CardDefaults.cardColors(containerColor = themeColors.card2),
                        border = BorderStroke(2.5.dp, themeColors.accent.copy(alpha = 0.72f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier
                            .size(mainCardSize)
                            .then(swipeArtModifier)
                            .shadow(
                                elevation = if (themeColors.isLight) 22.dp else 14.dp,
                                shape = CircleShape,
                                ambientColor = if (themeColors.isDark) Color.Black.copy(alpha = 0.7f) else Color(0x332B304D),
                                spotColor = if (themeColors.isDark) Color.Black.copy(alpha = 0.7f) else Color(0x332B304D)
                            )
                            .clip(CircleShape)
                            .testTag("album_artwork_card")
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AlbumCoverImageContent(
                                currentItem = currentItem,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (visualizerStyle != VisualizerStyle.NONE && isScreenResumed) {
                                val activeVisualizerFrame by visualizerFrameFlow.collectAsStateWithLifecycle()
                                DynamicArtworkSpectrum(
                                    isPlaying = isPlaying,
                                    visualizerFrame = activeVisualizerFrame,
                                    visualizerStyle = visualizerStyle,
                                    modifier = Modifier
                                        .fillMaxWidth(0.76f)
                                        .height(88.dp)
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 14.dp)
                                        .testTag("album_art_visualizer_overlay")
                                )
                            }
                        }
                    }
                }

                AudioAlbumArtStyle.VINYL_SLEEVE -> {
                    val sleeveSize = minOf(mainCardSize * 0.80f, (maxWidth - 28.dp) * 0.72f)
                        .coerceIn(132.dp, 280.dp)
                    val totalSpan = minOf(maxWidth - 16.dp, sleeveSize * 1.36f)
                    Box(
                        modifier = Modifier
                            .width(totalSpan)
                            .height(sleeveSize)
                            .then(swipeArtModifier)
                            .testTag("album_artwork_card"),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        // Peeking spinning vinyl disc behind right side of cover sleeve
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(sleeveSize * 0.90f)
                                .shadow(12.dp, CircleShape)
                                .clip(CircleShape)
                                .background(Color(0xFF14161C))
                                .graphicsLayer { rotationZ = discAngle },
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val r = size.minDimension / 2f
                                val center = Offset(size.width / 2f, size.height / 2f)
                                listOf(0.92f, 0.82f, 0.72f).forEach { frac ->
                                    drawCircle(
                                        color = Color.White.copy(alpha = 0.09f),
                                        radius = r * frac,
                                        center = center,
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(sleeveSize * 0.34f)
                                    .clip(CircleShape)
                                    .background(themeColors.accent),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF14161C))
                                )
                            }
                        }

                        // Front rounded album jacket
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = themeColors.card2),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .size(sleeveSize)
                                .shadow(
                                    elevation = 18.dp,
                                    shape = RoundedCornerShape(18.dp),
                                    ambientColor = Color.Black.copy(alpha = 0.6f),
                                    spotColor = Color.Black.copy(alpha = 0.6f)
                                )
                                .clip(RoundedCornerShape(18.dp))
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                AlbumCoverImageContent(
                                    currentItem = currentItem,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (visualizerStyle != VisualizerStyle.NONE && isScreenResumed) {
                                    val activeVisualizerFrame by visualizerFrameFlow.collectAsStateWithLifecycle()
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(86.dp)
                                            .align(Alignment.BottomCenter)
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(
                                                        Color.Transparent,
                                                        Color.Black.copy(alpha = 0.36f)
                                                    )
                                                )
                                            )
                                    )
                                    DynamicArtworkSpectrum(
                                        isPlaying = isPlaying,
                                        visualizerFrame = activeVisualizerFrame,
                                        visualizerStyle = visualizerStyle,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(82.dp)
                                            .align(Alignment.BottomCenter)
                                            .padding(horizontal = 6.dp)
                                            .testTag("album_art_visualizer_overlay")
                                    )
                                }
                            }
                        }
                    }
                }

                AudioAlbumArtStyle.ROUNDED_CARD -> {
                    Card(
                        shape = KCShapes.Card,
                        colors = CardDefaults.cardColors(containerColor = themeColors.card2),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier
                            .size(mainCardSize)
                            .then(swipeArtModifier)
                            .shadow(
                                elevation = if (themeColors.isLight) 22.dp else 14.dp,
                                shape = KCShapes.Card,
                                ambientColor = if (themeColors.isDark) Color.Black.copy(alpha = 0.7f) else Color(0x332B304D),
                                spotColor = if (themeColors.isDark) Color.Black.copy(alpha = 0.7f) else Color(0x332B304D)
                            )
                            .clip(KCShapes.Card)
                            .testTag("album_artwork_card")
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AlbumCoverImageContent(
                                currentItem = currentItem,
                                modifier = Modifier.fillMaxSize()
                            )

                            // Strict foreground gate for 2D visualizer (halts when app is backgrounded)
                            if (visualizerStyle != VisualizerStyle.NONE && isScreenResumed) {
                                val activeVisualizerFrame by visualizerFrameFlow.collectAsStateWithLifecycle()
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                        .align(Alignment.BottomCenter)
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    Color.Black.copy(alpha = 0.36f)
                                                )
                                            )
                                        )
                                )
                                DynamicArtworkSpectrum(
                                    isPlaying = isPlaying,
                                    visualizerFrame = activeVisualizerFrame,
                                    visualizerStyle = visualizerStyle,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(104.dp)
                                        .align(Alignment.BottomCenter)
                                        .padding(horizontal = 6.dp)
                                        .testTag("album_art_visualizer_overlay")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumCoverImageContent(
    currentItem: QueueItem?,
    modifier: Modifier = Modifier
) {
    val artworkUri = currentItem?.artworkUri
    val isVideoAsAudio = currentItem?.id?.startsWith("audio_vid_") == true ||
        currentItem?.uri?.contains("/video/", ignoreCase = true) == true
    val hasCustomImageThumb = !artworkUri.isNullOrBlank() && artworkUri != currentItem?.uri
    if (hasCustomImageThumb) {
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(Uri.parse(artworkUri))
                .crossfade(true)
                .build(),
            contentDescription = "Album Artwork for ${currentItem?.title.orEmpty()}",
            contentScale = ContentScale.Crop,
            modifier = modifier,
            error = {
                val fallbackItem = currentItem
                if (fallbackItem != null && fallbackItem.uri.isNotBlank()) {
                    com.kclab.kcplayer.ui.components.VideoThumbnail(
                        uri = Uri.parse(fallbackItem.uri),
                        mediaId = fallbackItem.mediaId.substringAfterLast("_").toLongOrNull() ?: 0L,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    FallbackArtworkView()
                }
            }
        )
    } else if (isVideoAsAudio && currentItem != null && currentItem.uri.isNotBlank()) {
        com.kclab.kcplayer.ui.components.VideoThumbnail(
            uri = Uri.parse(currentItem.uri),
            mediaId = currentItem.mediaId.substringAfterLast("_").toLongOrNull() ?: 0L,
            customThumbnailUri = "",
            modifier = modifier
        )
    } else {
        FallbackArtworkView()
    }
}

@Composable
private fun LyricsSideEdgeVisualizer(
    isPlaying: Boolean,
    visualizerFrame: VisualizerFrame,
    visualizerStyle: VisualizerStyle,
    isLeftEdge: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = KCTheme.colors.accent
    Canvas(modifier = modifier) {
        val mags = visualizerFrame.magnitudes
        val energy = if (isPlaying) visualizerFrame.overallEnergy.coerceIn(0.08f, 1f) else 0.05f
        val barCount = 22
        val gap = 4.dp.toPx()
        val barThickness = ((size.height - gap * (barCount + 1)) / barCount).coerceAtLeast(3.dp.toPx())
        val maxBarSpan = (size.width * 0.92f).coerceAtLeast(8.dp.toPx())

        for (i in 0 until barCount) {
            val magIdx = if (isLeftEdge) {
                (i * mags.size.coerceAtLeast(1) / barCount).coerceIn(0, (mags.size - 1).coerceAtLeast(0))
            } else {
                ((barCount - 1 - i) * mags.size.coerceAtLeast(1) / barCount).coerceIn(0, (mags.size - 1).coerceAtLeast(0))
            }
            val rawAmp = if (isPlaying && mags.isNotEmpty()) mags[magIdx] else 0.08f
            val centerWeight = 1f - (kotlin.math.abs(i - barCount / 2f) / (barCount / 2f)) * 0.35f
            val smoothAmp = ((rawAmp * 0.84f + energy * 0.16f) * centerWeight).coerceIn(0.10f, 1f)
            val span = (smoothAmp * maxBarSpan).coerceIn(4.dp.toPx(), maxBarSpan)
            val y = gap + i * (barThickness + gap)
            val startX = if (isLeftEdge) 0f else (size.width - span)

            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = if (isLeftEdge) {
                        listOf(accent.copy(alpha = 0.95f), accent.copy(alpha = 0.35f))
                    } else {
                        listOf(accent.copy(alpha = 0.35f), accent.copy(alpha = 0.95f))
                    },
                    startX = startX,
                    endX = startX + span
                ),
                topLeft = Offset(startX, y),
                size = Size(span, barThickness),
                cornerRadius = CornerRadius(barThickness / 2f, barThickness / 2f)
            )
        }
    }
}

@Composable
private fun DynamicArtworkSpectrum(
    isPlaying: Boolean,
    visualizerFrame: VisualizerFrame,
    visualizerStyle: VisualizerStyle,
    modifier: Modifier = Modifier
) {
    if (visualizerStyle == VisualizerStyle.NONE) return
    val accent = KCTheme.colors.accent

    Canvas(
        modifier = modifier
    ) {
        val mags = visualizerFrame.magnitudes
        val peaks = visualizerFrame.peakMagnitudes
        val wave = visualizerFrame.waveformPoints
        val energy = if (isPlaying) visualizerFrame.overallEnergy.coerceIn(0.08f, 1f) else 0.05f

        when (visualizerStyle.normalized()) {
            VisualizerStyle.GRADIENT -> {
                // Smooth multi-stop Aurora Gradient wave anchored flush at the exact bottom of album art
                val primaryWave = androidx.compose.ui.graphics.Path()
                val secondaryWave = androidx.compose.ui.graphics.Path()
                val count = 28
                val baseH = size.height
                val maxAmp = size.height * 0.86f

                primaryWave.moveTo(0f, baseH)
                secondaryWave.moveTo(0f, baseH)
                for (i in 0..count) {
                    val fraction = i.toFloat() / count.toFloat()
                    val x = fraction * size.width
                    val magIdx = (i * mags.size / (count + 1)).coerceIn(0, (mags.size - 1).coerceAtLeast(0))
                    val amp = if (isPlaying && mags.isNotEmpty()) mags[magIdx] else 0.14f
                    val smoothH1 = ((amp * 0.72f + energy * 0.28f) * maxAmp).coerceIn(10.dp.toPx(), maxAmp)
                    val altIdx = ((count - i) * mags.size / (count + 1)).coerceIn(0, (mags.size - 1).coerceAtLeast(0))
                    val amp2 = if (isPlaying && mags.isNotEmpty()) mags[altIdx] else 0.10f
                    val smoothH2 = ((amp2 * 0.56f + energy * 0.22f) * maxAmp * 0.78f).coerceIn(8.dp.toPx(), maxAmp * 0.80f)
                    primaryWave.lineTo(x, (baseH - smoothH1).coerceAtLeast(4.dp.toPx()))
                    secondaryWave.lineTo(x, (baseH - smoothH2).coerceAtLeast(8.dp.toPx()))
                }
                primaryWave.lineTo(size.width, baseH)
                primaryWave.close()
                secondaryWave.lineTo(size.width, baseH)
                secondaryWave.close()

                drawPath(
                    path = primaryWave,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.78f),
                            Color(0xFFFF4081).copy(alpha = 0.72f),
                            Color(0xFF00E5FF).copy(alpha = 0.78f)
                        )
                    )
                )
                drawPath(
                    path = secondaryWave,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.70f),
                            Color(0xFFFFAB40).copy(alpha = 0.40f),
                            Color.Transparent
                        ),
                        startY = baseH * 0.2f,
                        endY = baseH
                    )
                )
            }

            VisualizerStyle.BARS -> {
                // Bars rising flush from the exact bottom edge of the album art
                val barCount = 26
                val totalWidth = size.width
                val gap = 4.dp.toPx()
                val barWidth = ((totalWidth - (gap * (barCount + 1))) / barCount).coerceAtLeast(3.dp.toPx())
                val maxBarHeight = size.height * 0.90f
                val bottomY = size.height

                for (i in 0 until barCount) {
                    val rawAmp = if (isPlaying && mags.isNotEmpty()) {
                        mags[(i * mags.size / barCount).coerceIn(0, mags.lastIndex)]
                    } else 0.08f
                    val smoothAmp = (rawAmp * 0.85f + energy * 0.15f).coerceIn(0.08f, 1f)
                    val minHeight = 7.dp.toPx()
                    val pillHeight = (smoothAmp * maxBarHeight).coerceIn(minHeight, maxBarHeight)
                    val x = gap + i * (barWidth + gap)
                    val topY = (bottomY - pillHeight).coerceAtLeast(2.dp.toPx())

                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.95f),
                                accent.copy(alpha = 0.50f)
                            ),
                            startY = topY,
                            endY = bottomY
                        ),
                        topLeft = Offset(x, topY),
                        size = Size(barWidth, (bottomY - topY) + barWidth * 0.5f),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }

            VisualizerStyle.SPECTRUM -> {
                // Symmetric spectrum bars rising flush from the exact bottom edge of the album art
                val halfBars = 14
                val totalBars = halfBars * 2
                val gap = 3.5.dp.toPx()
                val barWidth = ((size.width - gap * (totalBars + 1)) / totalBars).coerceAtLeast(3.dp.toPx())
                val maxH = size.height * 0.92f
                val bottomY = size.height

                for (i in 0 until totalBars) {
                    val distFromCenter = kotlin.math.abs(i - halfBars).coerceIn(0, halfBars - 1)
                    val magIdx = (distFromCenter * mags.size / halfBars).coerceIn(0, (mags.size - 1).coerceAtLeast(0))
                    val amp = if (isPlaying && mags.isNotEmpty()) mags[magIdx] else 0.08f
                    val h = (amp * maxH).coerceIn(7.dp.toPx(), maxH)
                    val x = gap + i * (barWidth + gap)
                    val topY = (bottomY - h).coerceAtLeast(2.dp.toPx())

                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(accent, accent.copy(alpha = 0.48f)),
                            startY = topY,
                            endY = bottomY
                        ),
                        topLeft = Offset(x, topY),
                        size = Size(barWidth, (bottomY - topY) + barWidth * 0.5f),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }

            VisualizerStyle.WAVEFORM -> {
                // Smooth modern dual sine-wave ribbon hugging the exact bottom edge
                val path = androidx.compose.ui.graphics.Path()
                val harmonicPath = androidx.compose.ui.graphics.Path()
                val fillPath = androidx.compose.ui.graphics.Path()
                val midY = size.height * 0.64f
                val ampScale = size.height * 0.34f
                val count = wave.size.coerceAtLeast(2)

                for (i in 0 until count) {
                    val x = (i.toFloat() / (count - 1)) * size.width
                    val sample = if (isPlaying && wave.isNotEmpty()) wave[i] else 0f
                    val y = (midY - sample * ampScale).coerceIn(4.dp.toPx(), size.height - 2.dp.toPx())
                    val hy = (midY + sample * ampScale * 0.55f).coerceIn(4.dp.toPx(), size.height - 2.dp.toPx())
                    if (i == 0) {
                        path.moveTo(x, y)
                        harmonicPath.moveTo(x, hy)
                        fillPath.moveTo(x, size.height)
                        fillPath.lineTo(x, y)
                    } else {
                        path.lineTo(x, y)
                        harmonicPath.lineTo(x, hy)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(size.width, size.height)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.34f),
                            accent.copy(alpha = 0.14f)
                        )
                    )
                )
                drawPath(
                    path = harmonicPath,
                    color = accent.copy(alpha = 0.35f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 1.6.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                )
                drawPath(
                    path = path,
                    color = accent,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 2.6.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                )
            }

            VisualizerStyle.CIRCULAR -> {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = size.minDimension * 0.24f * (0.92f + energy * 0.16f)
                val maxSpike = size.minDimension * 0.17f
                val spokeCount = 36

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.28f * energy),
                            accent.copy(alpha = 0.08f * energy),
                            Color.Transparent
                        ),
                        center = center,
                        radius = baseRadius + maxSpike
                    ),
                    center = center,
                    radius = baseRadius + maxSpike
                )

                for (i in 0 until spokeCount) {
                    val angleRad = (i.toDouble() / spokeCount) * 2.0 * Math.PI
                    val mag = if (isPlaying && mags.isNotEmpty()) mags[i % mags.size] else 0.08f
                    val spikeLen = (mag * maxSpike).coerceAtLeast(4.dp.toPx())
                    val startX = center.x + kotlin.math.cos(angleRad).toFloat() * baseRadius
                    val startY = center.y + kotlin.math.sin(angleRad).toFloat() * baseRadius
                    val endX = center.x + kotlin.math.cos(angleRad).toFloat() * (baseRadius + spikeLen)
                    val endY = center.y + kotlin.math.sin(angleRad).toFloat() * (baseRadius + spikeLen)

                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(accent, accent.copy(alpha = 0.45f)),
                            start = Offset(startX, startY),
                            end = Offset(endX, endY)
                        ),
                        start = Offset(startX, startY),
                        end = Offset(endX, endY),
                        strokeWidth = 3.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                }
            }

            VisualizerStyle.RING -> {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = size.minDimension * 0.44f
                for (ring in 0..3) {
                    val bandMag = if (isPlaying && mags.isNotEmpty()) mags[(ring * 5) % mags.size] else 0.1f
                    val radius = maxRadius * (0.35f + ring * 0.18f) * (0.85f + bandMag * 0.25f)
                    drawCircle(
                        color = accent.copy(alpha = (0.72f - ring * 0.14f).coerceAtLeast(0.15f)),
                        radius = radius,
                        center = center,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = (3.6f - ring * 0.55f).dp.toPx())
                    )
                }
            }

            VisualizerStyle.PULSE -> {
                val center = Offset(size.width / 2f, size.height / 2f)
                val bass = if (isPlaying && mags.isNotEmpty()) mags[0] else 0.1f
                val mid = if (isPlaying && mags.size > 10) mags[10] else 0.1f
                val r1 = size.minDimension * (0.22f + bass * 0.24f)
                val r2 = size.minDimension * (0.16f + mid * 0.18f)

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.44f),
                            accent.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = r1
                    ),
                    radius = r1,
                    center = center
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.58f),
                            accent.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = r2
                    ),
                    radius = r2,
                    center = center
                )
            }

            VisualizerStyle.MINIMAL -> {
                // Minimal dots anchored right at the bottom edge
                val dotCount = 24
                val gap = size.width / (dotCount + 1)
                val maxH = size.height * 0.72f
                for (i in 0 until dotCount) {
                    val amp = if (isPlaying && mags.isNotEmpty()) mags[i % mags.size] else 0.08f
                    val x = gap * (i + 1)
                    val y = size.height - (amp * maxH).coerceIn(5.dp.toPx(), maxH)
                    drawCircle(
                        color = accent.copy(alpha = if (i % 2 == 0) 0.92f else 0.55f),
                        radius = 3.dp.toPx(),
                        center = Offset(x, y)
                    )
                    drawCircle(
                        color = accent.copy(alpha = 0.28f),
                        radius = 1.75.dp.toPx(),
                        center = Offset(x, size.height - 2.dp.toPx())
                    )
                }
            }

            VisualizerStyle.NONE -> Unit
        }
    }
}

@Composable
private fun FallbackArtworkView() {
    val themeColors = KCTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        themeColors.accent.copy(alpha = if (themeColors.isDark) 0.28f else 0.16f),
                        themeColors.card
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = themeColors.card2,
            modifier = Modifier.size(104.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = AppIcons.MusicNote,
                    contentDescription = "Default Audio Artwork",
                    tint = themeColors.accent,
                    modifier = Modifier.size(48.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AudioMetadataSection(
    title: String,
    artist: String,
    album: String,
    techInfoText: String = "",
    isSubtleTransparent: Boolean = false
) {
    val themeColors = KCTheme.colors
    // Split artist & album into clean bullet segments and deduplicate case-insensitively
    // so strings like "Videos • Audio Mode" + "Videos" cleanly render as "Videos • Audio Mode".
    val displayArtistAlbum = remember(artist, album) {
        val ignored = setOf("unknown artist", "unknown album", "local audio")
        val tokens = buildList {
            listOf(artist, album).forEach { raw ->
                raw.split("•", "·", "|").forEach { piece ->
                    val cleaned = piece.trim()
                    if (cleaned.isNotEmpty() && cleaned.lowercase() !in ignored) {
                        add(cleaned)
                    }
                }
            }
        }
        val uniqueTokens = LinkedHashMap<String, String>()
        tokens.forEach { token ->
            val key = token.lowercase()
            if (!uniqueTokens.containsKey(key)) {
                uniqueTokens[key] = token
            }
        }
        if (uniqueTokens.isNotEmpty()) {
            uniqueTokens.values.joinToString(" • ")
        } else {
            artist.trim().ifBlank { "Unknown Artist" }
        }
    }

    val titleAlpha = if (isSubtleTransparent) 0.78f else 1f
    val subtitleAlpha = if (isSubtleTransparent) 0.62f else 0.88f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = if (isSubtleTransparent) 18.5.sp else 20.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.3).sp
            ),
            color = themeColors.text.copy(alpha = titleAlpha),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .basicMarquee()
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = displayArtistAlbum,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = if (isSubtleTransparent) 12.5.sp else 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.1.sp
            ),
            color = themeColors.muted.copy(alpha = subtitleAlpha),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Album Art Mode Quick-Action Row:
 * Favorite, Lyrics, Playback Speed, Equalizer.
 * Hidden automatically when BeatBuddy 3D mode is active.
 */
@Composable
private fun KCQuickActionRow(
    isFavorite: Boolean,
    showLyrics: Boolean,
    playbackSpeed: Float,
    equalizerEnabled: Boolean,
    onToggleFavorite: () -> Unit,
    onToggleLyrics: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenEqualizer: () -> Unit
) {
    val themeColors = KCTheme.colors
    val softTint = themeColors.quickAction
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onToggleFavorite()
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("audio_favorite_button")
        ) {
            Icon(
                imageVector = if (isFavorite) AppIcons.Favorite else AppIcons.FavoriteBorder,
                contentDescription = "Favorite",
                tint = if (isFavorite) themeColors.iosRed else softTint,
                modifier = Modifier.size(23.dp)
            )
        }

        IconButton(
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onToggleLyrics()
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("audio_lyrics_button")
        ) {
            Icon(
                imageVector = AppIcons.Lyrics,
                contentDescription = "Lyrics",
                tint = if (showLyrics) themeColors.accent else softTint,
                modifier = Modifier.size(23.dp)
            )
        }

        IconButton(
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onOpenSpeed()
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("audio_speed_pill")
        ) {
            Icon(
                imageVector = AppIcons.Speed,
                contentDescription = "Playback Speed",
                tint = if (kotlin.math.abs(playbackSpeed - 1.0f) > 0.05f) themeColors.accent else softTint,
                modifier = Modifier.size(23.dp)
            )
        }

        IconButton(
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onOpenEqualizer()
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("audio_equalizer_button")
        ) {
            Icon(
                imageVector = AppIcons.Equalizer,
                contentDescription = "Equalizer",
                tint = if (equalizerEnabled) themeColors.accent else softTint,
                modifier = Modifier.size(23.dp)
            )
        }
    }
}

/**
 * Exact KC Player Cobalt Blue (#3D5AFE) Seekbar with crisp white thumb & subtle soft blue glow.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AudioProgressSection(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean = false,
    energy: Float = 0f,
    abRepeatStartMs: Long? = null,
    abRepeatEndMs: Long? = null,
    accentOverride: Color? = null,
    onToggleAbRepeat: () -> Unit = {},
    onClearAbRepeat: () -> Unit = {},
    onSeek: (Long) -> Unit
) {
    val themeColors = KCTheme.colors
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val currentFraction = if (isDragging) {
        dragFraction
    } else {
        (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    }
    val displayedPositionMs = if (isDragging) (dragFraction * safeDuration).toLong() else positionMs
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val cobalt = accentOverride ?: themeColors.accent
    val inactiveTrack = themeColors.quickAction
    val abAccent = accentOverride ?: Color(0xFF00E5FF)

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        onSeek((frac * safeDuration).toLong())
                    }
                }
                .pointerInput(safeDuration) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            dragFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            onSeek((dragFraction * safeDuration).toLong())
                            isDragging = false
                        },
                        onDragCancel = { isDragging = false },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        }
                    )
                }
                .testTag("audio_progress_slider"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
            ) {
                val trackHeight = (if (isDragging) 6.dp else 4.5.dp).toPx()
                val centerY = size.height / 2f
                val thumbRadius = (if (isDragging) 10.dp else 8.dp).toPx()
                val usableWidth = (size.width - thumbRadius * 2f).coerceAtLeast(1f)
                val thumbX = thumbRadius + usableWidth * currentFraction

                // Inactive track
                drawRoundRect(
                    color = inactiveTrack.copy(alpha = 0.65f),
                    topLeft = Offset(thumbRadius, centerY - trackHeight / 2f),
                    size = Size(usableWidth, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                )

                // Active progress track with subtle soft glow
                val activeWidth = (thumbX - thumbRadius).coerceAtLeast(0f)
                if (activeWidth > 1f) {
                    drawRoundRect(
                        color = cobalt.copy(alpha = if (isDragging) 0.28f else 0.18f),
                        topLeft = Offset(thumbRadius, centerY - trackHeight * 0.9f),
                        size = Size(activeWidth, trackHeight * 2.0f),
                        cornerRadius = CornerRadius(trackHeight, trackHeight)
                    )
                    drawRoundRect(
                        color = cobalt,
                        topLeft = Offset(thumbRadius, centerY - trackHeight / 2f),
                        size = Size(activeWidth, trackHeight),
                        cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                    )
                }

                // A-B Loop highlight segment and point markers
                if (abRepeatStartMs != null) {
                    val startFrac = (abRepeatStartMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                    val startX = thumbRadius + usableWidth * startFrac
                    if (abRepeatEndMs != null && abRepeatEndMs > abRepeatStartMs) {
                        val endFrac = (abRepeatEndMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                        val endX = thumbRadius + usableWidth * endFrac
                        drawRoundRect(
                            color = abAccent.copy(alpha = 0.85f),
                            topLeft = Offset(startX, centerY - trackHeight * 0.7f),
                            size = Size((endX - startX).coerceAtLeast(2f), trackHeight * 1.4f),
                            cornerRadius = CornerRadius(trackHeight, trackHeight)
                        )
                        drawCircle(color = abAccent, radius = 4.dp.toPx(), center = Offset(endX, centerY))
                    }
                    drawCircle(color = abAccent, radius = 4.dp.toPx(), center = Offset(startX, centerY))
                }

                // Soft halo + crisp white thumb
                drawCircle(
                    color = cobalt.copy(alpha = if (isDragging) 0.32f else 0.20f),
                    radius = thumbRadius + 4.dp.toPx(),
                    center = Offset(thumbX, centerY)
                )
                drawCircle(
                    color = cobalt,
                    radius = thumbRadius + 1.2.dp.toPx(),
                    center = Offset(thumbX, centerY)
                )
                drawCircle(
                    color = Color.White,
                    radius = thumbRadius - 1.2.dp.toPx(),
                    center = Offset(thumbX, centerY)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatTime(displayedPositionMs),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                color = if (isDragging) cobalt else themeColors.muted,
                maxLines = 1
            )

            // Balanced, easy-to-tap A-B Loop pill centered cleanly between start and end timestamps
            val abLabel = when {
                abRepeatStartMs != null && abRepeatEndMs != null ->
                    "A–B ${formatTime(abRepeatStartMs)}–${formatTime(abRepeatEndMs)}"
                abRepeatStartMs != null ->
                    "A ${formatTime(abRepeatStartMs)} · Set B"
                else -> "A-B Loop"
            }
            val abActive = abRepeatStartMs != null
            Surface(
                color = if (abActive) cobalt.copy(alpha = 0.16f) else themeColors.card2.copy(alpha = 0.55f),
                shape = KCShapes.Pill,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (abActive) cobalt.copy(alpha = 0.55f) else themeColors.border.copy(alpha = 0.65f)
                ),
                modifier = Modifier
                    .clip(KCShapes.Pill)
                    .combinedClickable(
                        onClick = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            onToggleAbRepeat()
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            onClearAbRepeat()
                        }
                    )
                    .testTag("audio_ab_loop_pill")
            ) {
                Text(
                    text = abLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (abActive) cobalt else themeColors.muted.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }

            Text(
                text = formatTime(durationMs),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                color = themeColors.muted,
                maxLines = 1
            )
        }
    }
}

/**
 * Balanced, uncluttered bottom playback controls with generous >= 48dp touch targets
 * and subtle active state indicators for Shuffle and Repeat.
 */
@Composable
private fun AudioControlsSection(
    isPlaying: Boolean,
    isShuffle: Boolean,
    repeatMode: Int,
    hasPrevious: Boolean,
    hasNext: Boolean,
    accentOverride: Color? = null,
    onAccentOverride: Color? = null,
    playButtonCornerDp: Float? = null,
    onToggleShuffle: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleRepeat: () -> Unit
) {
    val themeColors = KCTheme.colors
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val activeAccent = accentOverride ?: themeColors.accent
    val activeOnAccent = onAccentOverride ?: Color.White
    val playShape = if (playButtonCornerDp != null) {
        RoundedCornerShape(playButtonCornerDp.dp)
    } else {
        CircleShape
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Shuffle
        IconButton(
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onToggleShuffle()
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("audio_shuffle_button")
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = AppIcons.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (isShuffle) activeAccent else themeColors.muted,
                    modifier = Modifier.size(22.dp)
                )
                if (isShuffle) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(activeAccent)
                    )
                }
            }
        }

        // Previous
        IconButton(
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onPrevious()
            },
            enabled = hasPrevious,
            modifier = Modifier
                .size(52.dp)
                .testTag("audio_previous_button")
        ) {
            Icon(
                imageVector = AppIcons.SkipPrevious,
                contentDescription = "Previous",
                tint = if (hasPrevious) themeColors.text else themeColors.muted.copy(alpha = 0.4f),
                modifier = Modifier.size(32.dp)
            )
        }

        // Character-Adaptive Center Play/Pause Button with clean glow
        Box(
            modifier = Modifier
                .size(66.dp)
                .shadow(
                    elevation = 16.dp,
                    shape = playShape,
                    ambientColor = activeAccent,
                    spotColor = activeAccent
                )
                .clip(playShape)
                .background(activeAccent)
                .clickable {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    onTogglePlayPause()
                }
                .testTag("audio_play_pause_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) AppIcons.Pause else AppIcons.PlayArrow,
                contentDescription = "Play/Pause",
                tint = activeOnAccent,
                modifier = Modifier.size(32.dp)
            )
        }

        // Next
        IconButton(
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onNext()
            },
            enabled = hasNext,
            modifier = Modifier
                .size(52.dp)
                .testTag("audio_next_button")
        ) {
            Icon(
                imageVector = AppIcons.SkipNext,
                contentDescription = "Next",
                tint = if (hasNext) themeColors.text else themeColors.muted.copy(alpha = 0.4f),
                modifier = Modifier.size(32.dp)
            )
        }

        // Repeat
        IconButton(
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onToggleRepeat()
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("audio_repeat_button")
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = if (repeatMode == PlaybackRepeatMode.ONE) AppIcons.RepeatOne else AppIcons.Repeat,
                    contentDescription = "Repeat",
                    tint = if (repeatMode != PlaybackRepeatMode.OFF) activeAccent else themeColors.muted,
                    modifier = Modifier.size(22.dp)
                )
                if (repeatMode != PlaybackRepeatMode.OFF) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(activeAccent)
                    )
                }
            }
        }
    }
}
