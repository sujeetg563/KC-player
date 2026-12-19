package com.kclab.kcplayer.ui.screens

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.SubPage
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.data.model.AspectRatioMode
import com.kclab.kcplayer.data.model.AudioTrackInfo
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.data.model.SubtitleTrackInfo
import com.kclab.kcplayer.player.KCPlaybackEngineController
import com.kclab.kcplayer.ui.components.AdaptivePlayerSheet
import com.kclab.kcplayer.ui.components.IosSheetDragHandle
import com.kclab.kcplayer.ui.components.LocalSheetWindowInsets
import com.kclab.kcplayer.ui.components.VideoThumbnail
import com.kclab.kcplayer.ui.components.formatTime
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.util.SilentSubjectFramingHelper
import com.kclab.kcplayer.util.VirtualShortsSmartEngine
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.videolan.libvlc.util.VLCVideoLayout

private sealed class ShortsFeedItem {
    data class VideoEntry(val mediaItem: MediaItem, val storyIndex: Int) : ShortsFeedItem()
}

private fun parseResolutionAspectRatio(resolution: String): Float? {
    val clean = resolution.trim()
    if (clean.isBlank()) return null
    val parts = clean.split('x', 'X', '×')
    if (parts.size != 2) return null
    val w = parts[0].trim().toFloatOrNull() ?: return null
    val h = parts[1].trim().toFloatOrNull() ?: return null
    if (w <= 0f || h <= 0f) return null
    return w / h
}

/**
 * Lossless Clean Q-Shot Clip Exporter (100% Clean Video & Audio Only):
 * Uses Android's MediaExtractor + MediaMuxer on Dispatchers.IO to extract startMs..endMs
 * with ZERO text, hints, bounding boxes, tracking markers, or watermarks burned into video frames.
 */
private suspend fun exportCleanQShotSegment(
    context: Context,
    video: MediaItem,
    startMs: Long,
    endMs: Long
): File? = withContext(Dispatchers.IO) {
    if (video.mimeType.startsWith("image/")) return@withContext null
    val extractor = MediaExtractor()
    var muxer: MediaMuxer? = null
    try {
        val srcFile = video.filePath.takeIf { it.isNotBlank() }?.let { File(it) }
        if (srcFile != null && srcFile.exists() && srcFile.canRead()) {
            extractor.setDataSource(srcFile.absolutePath)
        } else {
            extractor.setDataSource(context, Uri.parse(video.uri), null)
        }

        val outDir = com.kclab.kcplayer.util.KCStorageManager.getFeatureDir(
            context,
            com.kclab.kcplayer.util.KCStorageFeature.SHORTS
        )
        val safeTitle = video.title.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(36).ifBlank { "Short" }
        val outFile = File(outDir, "${safeTitle}_${startMs / 1000}s_${endMs / 1000}s.mp4")
        if (outFile.exists()) outFile.delete()

        muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val trackIndexMap = HashMap<Int, Int>()
        var maxBufferSize = 1024 * 1024

        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                extractor.selectTrack(i)
                val dstIndex = muxer.addTrack(format)
                trackIndexMap[i] = dstIndex
                if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    val sz = format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                    if (sz > maxBufferSize) maxBufferSize = sz
                }
            }
        }

        if (trackIndexMap.isEmpty()) return@withContext null

        muxer.start()
        val startUs = (startMs.coerceAtLeast(0L)) * 1000L
        val endUs = (endMs.coerceAtLeast(startMs + 1_000L)) * 1000L
        if (startUs > 0L) {
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        }

        val buffer = ByteBuffer.allocate(maxBufferSize)
        val bufferInfo = MediaCodec.BufferInfo()

        while (true) {
            val trackIndex = extractor.sampleTrackIndex
            if (trackIndex < 0) break
            val dstTrack = trackIndexMap[trackIndex]
            if (dstTrack == null) {
                extractor.advance()
                continue
            }
            val sampleTimeUs = extractor.sampleTime
            if (sampleTimeUs > endUs) break
            bufferInfo.offset = 0
            bufferInfo.size = extractor.readSampleData(buffer, 0)
            if (bufferInfo.size < 0) break
            bufferInfo.presentationTimeUs = (sampleTimeUs - startUs).coerceAtLeast(0L)
            val sampleFlags = extractor.sampleFlags
            var codecFlags = 0
            if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
            }
            if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
            }
            bufferInfo.flags = codecFlags
            muxer.writeSampleData(dstTrack, buffer, bufferInfo)
            extractor.advance()
        }

        muxer.stop()
        MediaScannerConnection.scanFile(
            context,
            arrayOf(outFile.absolutePath),
            arrayOf("video/mp4"),
            null
        )
        outFile
    } catch (_: Exception) {
        null
    } finally {
        try {
            muxer?.release()
        } catch (_: Exception) {
        }
        try {
            extractor.release()
        } catch (_: Exception) {
        }
    }
}

private suspend fun setQShotAsRingtone(context: Context, video: MediaItem): Pair<Boolean, String> =
    withContext(Dispatchers.IO) {
        try {
            if (!Settings.System.canWrite(context)) {
                return@withContext false to "WRITE_SETTINGS_REQUIRED"
            }
            val srcUri = Uri.parse(video.uri)
            val ringtoneUri = if (srcUri.scheme == "content") {
                srcUri
            } else {
                val file = File(video.filePath)
                if (!file.exists()) return@withContext false to "Source file not found"
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.TITLE, video.title)
                    put(MediaStore.MediaColumns.MIME_TYPE, "audio/mp4")
                    put(MediaStore.Audio.Media.IS_RINGTONE, true)
                }
                context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)?.also { dest ->
                    context.contentResolver.openOutputStream(dest)?.use { out ->
                        file.inputStream().use { inp -> inp.copyTo(out) }
                    }
                } ?: srcUri
            }
            RingtoneManager.setActualDefaultRingtoneUri(
                context,
                RingtoneManager.TYPE_RINGTONE,
                ringtoneUri
            )
            true to "Set \"${video.title}\" as default Ringtone"
        } catch (e: Exception) {
            false to "Unable to set ringtone: ${e.message ?: "Error"}"
        }
    }

@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
fun StoryViewerScreen(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val allVideos by viewModel.allVideos.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadWhatsAppStatuses()
        if (uiState.shortsSourceFilter != "ALL") {
            viewModel.setShortsSourceFilter("ALL")
        }
    }

    val stories = uiState.activeStories
    if (stories.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    var isLikedFilterActive by remember { mutableStateOf(false) }
    val likedVideosPool = remember(allVideos, stories, uiState.lockedVideoIds) {
        val merged = (stories + allVideos).distinctBy { it.id }
        merged.filter { it.isFavorite && !it.isHidden && it.id !in uiState.lockedVideoIds }
    }
    val activeSourceList = remember(stories, isLikedFilterActive, likedVideosPool) {
        if (isLikedFilterActive && likedVideosPool.isNotEmpty()) likedVideosPool else stories
    }
    val feedItems = remember(activeSourceList) {
        activeSourceList.mapIndexed { idx, item -> ShortsFeedItem.VideoEntry(item, idx) }
    }

    val initialStoryIdx = uiState.currentStoryIndex.coerceIn(0, (feedItems.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(
        initialPage = initialStoryIdx,
        pageCount = { feedItems.size }
    )

    // Use currentPage immediately so playback starts without waiting for spring overshoot tail
    val activePage = pagerState.currentPage.coerceIn(0, (feedItems.size - 1).coerceAtLeast(0))
    val currentFeedEntry = feedItems.getOrNull(activePage) ?: feedItems.first()
    val currentStory = remember(currentFeedEntry, allVideos) {
        allVideos.find { it.id == currentFeedEntry.mediaItem.id } ?: currentFeedEntry.mediaItem
    }

    val scannedHighlightWindows = remember { mutableStateMapOf<String, Pair<Long, Long>>() }
    val detectedAspectMap = remember { mutableStateMapOf<String, Float>() }
    var showShortQuickSettingsSheet by remember { mutableStateOf(false) }
    var isExportingQShot by remember { mutableStateOf(false) }

    val activeSlot = activePage % 2
    val preloadSlot = 1 - activeSlot
    val preloadPage = activePage + 1

    val currentStoryAspectRatio = detectedAspectMap[currentStory.id]
        ?: parseResolutionAspectRatio(currentStory.resolution)
        ?: (9f / 16f)

    val shouldPlayCompleteCurrentVideo = remember(currentStory.id, currentStory.durationMs) {
        SilentSubjectFramingHelper.shouldPlayCompleteVideo(currentStory)
    }

    val currentStoryChapters = uiState.videoChapters[currentStory.id].orEmpty()
    val currentVirtualWindow: Pair<Long, Long>? = if (shouldPlayCompleteCurrentVideo) {
        null
    } else {
        scannedHighlightWindows[currentStory.id]
            ?: VirtualShortsSmartEngine.getCachedPeakClip(currentStory, currentStoryChapters)?.window
            ?: remember(currentStory.id, currentStory.durationMs, currentStoryChapters.size) {
                VirtualShortsSmartEngine.resolveSmartClipSync(
                    video = currentStory,
                    chapters = currentStoryChapters,
                    detectedAspectRatio = currentStoryAspectRatio
                )?.window
            }
    }

    BackHandler {
        if (showShortQuickSettingsSheet) {
            showShortQuickSettingsSheet = false
        } else {
            onClose()
        }
    }

    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    var isPausedByTap by remember(activePage, currentStory.id) { mutableStateOf(false) }
    var isHolding2xSpeed by remember(activePage, currentStory.id) { mutableStateOf(false) }
    var showDoubleTapHeart by remember { mutableStateOf(false) }
    var doubleTapHeartOffset by remember { mutableStateOf(Offset.Zero) }
    var doubleTapHeartTick by remember { mutableIntStateOf(0) }
    var showCustomVolumeHud by remember { mutableStateOf(false) }
    var initialVolumeObserved by remember { mutableStateOf(false) }
    var completedPlayCount by remember(activePage) { mutableIntStateOf(0) }
    var showWatchFullVideoCapsule by remember(activePage, currentStory.id) { mutableStateOf(false) }

    // Dual ping-pong KCPlaybackEngineController pool: slot[activeSlot] plays activePage while
    // slot[preloadSlot] silently pre-rolls activePage + 1 muted & paused at its peak start!
    val slotPlayers = remember {
        List(2) {
            KCPlaybackEngineController(context).apply {
                preWarm()
            }
        }
    }
    val activePlayer = slotPlayers[activeSlot]
    val preloadPlayer = slotPlayers[preloadSlot]

    val pageLayouts = remember { mutableStateMapOf<Int, VLCVideoLayout>() }
    val slotReadyKeyMap = remember { mutableStateMapOf<Int, String>() }
    val slotLastStartedKeyMap = remember { mutableStateMapOf<Int, String>() }
    val slotPreloadedUri = remember { mutableStateMapOf<Int, String>() }
    val slotPreloadedStartMs = remember { mutableStateMapOf<Int, Long>() }

    var storyHasAudioTrack by remember { mutableStateOf(true) }
    var storyHasSubTrack by remember { mutableStateOf(false) }
    var swFallbackStoryId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.volumePercent) {
        if (!initialVolumeObserved) {
            initialVolumeObserved = true
        } else {
            showCustomVolumeHud = true
            delay(1000)
            showCustomVolumeHud = false
        }
    }

    LaunchedEffect(uiState.isStoryMuted, uiState.volumePercent, activeSlot) {
        val effectiveVol = if (uiState.isStoryMuted) 0f else uiState.volumePercent.coerceIn(0f, 1f)
        activePlayer.setVolume(effectiveVol)
        preloadPlayer.setVolume(0f)
    }

    // Immediate multi-signal peak window detection (> 2:30 videos) + prewarm next/prev clips
    LaunchedEffect(activePage, feedItems.size) {
        val storyChapters = uiState.videoChapters[currentStory.id].orEmpty()
        if (!SilentSubjectFramingHelper.shouldPlayCompleteVideo(currentStory) &&
            !scannedHighlightWindows.containsKey(currentStory.id)
        ) {
            val initialStart = currentVirtualWindow?.first ?: 0L
            val peakClip = VirtualShortsSmartEngine.detectPeakHighlightWindow(
                context = context,
                video = currentStory,
                chapters = storyChapters
            )
            if (peakClip != null) {
                scannedHighlightWindows[currentStory.id] = peakClip.window
                // If user just landed on an un-prewarmed >2:30 video and audio+visual peak differs >4s, snap to true peak
                val curPos = activePlayer.currentPositionMs()
                if (abs(peakClip.startMs - initialStart) > 4_000L &&
                    (curPos - initialStart) in -500L..4_500L
                ) {
                    activePlayer.seekTo(peakClip.startMs)
                }
            }
        }
        delay(80L)
        VirtualShortsSmartEngine.prewarmAdjacentClips(
            context = context,
            videos = feedItems.map { (it as ShortsFeedItem.VideoEntry).mediaItem },
            chaptersByVideoId = uiState.videoChapters,
            currentIndex = activePage
        )
    }

    LaunchedEffect(activePage) {
        delay(220L)
        val entry = feedItems.getOrNull(activePage) as? ShortsFeedItem.VideoEntry
        if (entry != null && entry.storyIndex != uiState.currentStoryIndex && !isLikedFilterActive) {
            viewModel.setStoryIndex(entry.storyIndex, reason = "vertical_scroll")
        }
    }

    val expectedActivePlayKey = "${activePage}_${currentStory.id}"

    // Bind callbacks cleanly for both active and preload slots
    DisposableEffect(slotPlayers, activeSlot, activePage, feedItems.size, currentVirtualWindow, currentStory.id, expectedActivePlayKey) {
        activePlayer.callbacks = object : KCPlaybackEngineController.Callbacks {
            override fun onPlayingChanged(isPlaying: Boolean) {}

            override fun onBufferingChanged(isBuffering: Boolean) {}

            override fun onTimeChanged(positionMs: Long, durationMs: Long) {}

            override fun onVideoSizeChanged(width: Int, height: Int) {
                if (width > 0 && height > 0) {
                    val ratio = width.toFloat() / height.toFloat()
                    detectedAspectMap[currentStory.id] = ratio
                    val targetMode = if (ratio <= 0.72f) AspectRatioMode.FILL else AspectRatioMode.FIT
                    activePlayer.applyAspectRatio(targetMode)
                }
            }

            override fun onFirstFrameRendered() {
                if (slotLastStartedKeyMap[activeSlot] == expectedActivePlayKey) {
                    slotReadyKeyMap[activeSlot] = expectedActivePlayKey
                }
            }

            override fun onTracksChanged(
                audioTracks: List<AudioTrackInfo>,
                subtitleTracks: List<SubtitleTrackInfo>
            ) {
                storyHasAudioTrack = audioTracks.isNotEmpty()
                storyHasSubTrack = subtitleTracks.isNotEmpty()
            }

            override fun onEndReached() {
                val restartMs = currentVirtualWindow?.first ?: 0L
                val layout = pageLayouts[activePage]
                if (completedPlayCount < 1 && uiState.shortsLoopMode != "PLAY_ONCE") {
                    completedPlayCount += 1
                    activePlayer.play(
                        uriString = currentStory.uri,
                        startPositionMs = restartMs,
                        decodeStrategy = KCPlaybackEngineController.DecodeStrategy.AUTO,
                        autoPlay = true,
                        videoLayout = layout,
                        enableEmbeddedSubtitles = false,
                        lowLatencyShortMode = true
                    )
                } else {
                    completedPlayCount = 0
                    if (feedItems.size > 1 && uiState.shortsAutoScrollNext && uiState.shortsLoopMode != "LOOP_ONE") {
                        val nextIdx = (activePage + 1) % feedItems.size
                        scope.launch {
                            pagerState.animateScrollToPage(nextIdx)
                        }
                    } else {
                        activePlayer.play(
                            uriString = currentStory.uri,
                            startPositionMs = restartMs,
                            decodeStrategy = KCPlaybackEngineController.DecodeStrategy.AUTO,
                            autoPlay = true,
                            videoLayout = layout,
                            enableEmbeddedSubtitles = false,
                            lowLatencyShortMode = true
                        )
                    }
                }
            }

            override fun onError(userMessage: String) {
                if (swFallbackStoryId != currentStory.id) {
                    swFallbackStoryId = currentStory.id
                    val resumePos = activePlayer.currentPositionMs().takeIf { it > 0L }
                        ?: (currentVirtualWindow?.first ?: 0L)
                    activePlayer.play(
                        uriString = currentStory.uri,
                        startPositionMs = resumePos,
                        decodeStrategy = KCPlaybackEngineController.DecodeStrategy.SOFTWARE,
                        autoPlay = !isPausedByTap,
                        videoLayout = pageLayouts[activePage],
                        enableEmbeddedSubtitles = false,
                        lowLatencyShortMode = true
                    )
                }
            }
        }

        val preloadEntry = (feedItems.getOrNull(preloadPage) as? ShortsFeedItem.VideoEntry)
        val preloadKey = preloadEntry?.let { "${preloadPage}_${it.mediaItem.id}" }
        preloadPlayer.callbacks = object : KCPlaybackEngineController.Callbacks {
            override fun onPlayingChanged(isPlaying: Boolean) {}
            override fun onBufferingChanged(isBuffering: Boolean) {}
            override fun onTimeChanged(positionMs: Long, durationMs: Long) {}
            override fun onVideoSizeChanged(width: Int, height: Int) {
                if (width > 0 && height > 0 && preloadEntry != null) {
                    val ratio = width.toFloat() / height.toFloat()
                    detectedAspectMap[preloadEntry.mediaItem.id] = ratio
                    val targetMode = if (ratio <= 0.72f) AspectRatioMode.FILL else AspectRatioMode.FIT
                    preloadPlayer.applyAspectRatio(targetMode)
                }
            }

            override fun onFirstFrameRendered() {
                if (preloadKey != null && slotLastStartedKeyMap[preloadSlot] == preloadKey) {
                    slotReadyKeyMap[preloadSlot] = preloadKey
                }
            }

            override fun onTracksChanged(audioTracks: List<AudioTrackInfo>, subtitleTracks: List<SubtitleTrackInfo>) {}
            override fun onEndReached() {}
            override fun onError(userMessage: String) {}
        }

        onDispose {
            activePlayer.callbacks = null
            preloadPlayer.callbacks = null
        }
    }

    // Lightweight clip-end guard & "Watch Full Video" 5s capsule trigger
    LaunchedEffect(
        activePage,
        currentStory.id,
        currentVirtualWindow,
        isPausedByTap,
        feedItems.size,
        uiState.shortsAutoScrollNext,
        uiState.shortsLoopMode
    ) {
        if (isPausedByTap) return@LaunchedEffect
        while (isActive) {
            val pos = activePlayer.currentPositionMs().coerceAtLeast(0L)
            val window = currentVirtualWindow
            val endBound = window?.second
                ?: activePlayer.durationMs().takeIf { it > 0L }
                ?: currentStory.durationMs
            val shouldShowCapsule = endBound >= 8_000L && (endBound - pos) in 1L..5_200L
            if (showWatchFullVideoCapsule != shouldShowCapsule) {
                showWatchFullVideoCapsule = shouldShowCapsule
            }

            if (window != null) {
                val (clipStart, clipEnd) = window
                if (activePlayer.isPlaying() && pos >= clipEnd) {
                    val loopMode = uiState.shortsLoopMode.uppercase()
                    val shouldAdvanceNext = when {
                        loopMode == "LOOP_ONE" -> false
                        !uiState.shortsAutoScrollNext -> false
                        else -> completedPlayCount >= 1
                    }
                    if (!shouldAdvanceNext) {
                        completedPlayCount += 1
                        activePlayer.seekTo(clipStart)
                    } else if (feedItems.size > 1) {
                        completedPlayCount = 0
                        val nextIdx = (activePage + 1) % feedItems.size
                        pagerState.animateScrollToPage(nextIdx)
                        break
                    } else {
                        activePlayer.seekTo(clipStart)
                    }
                }
            }
            delay(350L)
        }
    }

    // Lock Shorts viewer strictly to Portrait orientation while open and restore on exit
    DisposableEffect(context) {
        var ctx: Context? = context
        var activity: android.app.Activity? = null
        while (ctx is android.content.ContextWrapper) {
            if (ctx is android.app.Activity) {
                activity = ctx
                break
            }
            ctx = ctx.baseContext
        }
        val previousOrientation = activity?.requestedOrientation
            ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose {
            activity?.requestedOrientation =
                if (previousOrientation == android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                } else {
                    previousOrientation
                }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    slotPlayers.forEach { it.pause() }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (!isPausedByTap) {
                        activePlayer.resume()
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            slotPlayers.forEach { it.release() }
        }
    }

    // Record watch session duration & completion ratio on swipe/close
    DisposableEffect(activePage, currentStory.id) {
        val watchStartElapsedMs = android.os.SystemClock.elapsedRealtime()
        val trackedVideoId = currentStory.id
        val trackedFolderName = currentStory.folderName
        val clipSpanMs = currentVirtualWindow?.let { (it.second - it.first).coerceAtLeast(5_000L) }
            ?: currentStory.durationMs.coerceIn(8_000L, 150_000L)
        onDispose {
            val watchedMs = (android.os.SystemClock.elapsedRealtime() - watchStartElapsedMs).coerceAtLeast(0L)
            com.kclab.kcplayer.util.QShotPreferenceScorer.recordWatchSession(
                context = context,
                videoId = trackedVideoId,
                folderName = trackedFolderName,
                watchedDurationMs = watchedMs,
                clipWindowDurationMs = clipSpanMs,
                completedLoops = completedPlayCount
            )
        }
    }

    // Immediate zero-lag playback start + background pre-roll of next clip
    val activePageLayout = pageLayouts[activePage]
    val preloadPageLayout = pageLayouts[preloadPage]

    LaunchedEffect(expectedActivePlayKey, activePageLayout) {
        val layout = activePageLayout ?: return@LaunchedEffect
        val effectiveVol = if (uiState.isStoryMuted) 0f else uiState.volumePercent.coerceIn(0f, 1f)

        // Immediately mute & pause the alternate slot so zero old audio bleeds
        preloadPlayer.setVolume(0f)
        preloadPlayer.pause()

        completedPlayCount = 0
        isPausedByTap = false
        isHolding2xSpeed = false
        showWatchFullVideoCapsule = false
        storyHasAudioTrack = true
        storyHasSubTrack = false

        val virtualStart = currentVirtualWindow?.first ?: 0L
        val ytAspectMode = if (currentStoryAspectRatio <= 0.72f) AspectRatioMode.FILL else AspectRatioMode.FIT

        val alreadyPreloadedHere = slotPreloadedUri[activeSlot] == currentStory.uri &&
            slotLastStartedKeyMap[activeSlot] == expectedActivePlayKey &&
            activePlayer.currentUri() == currentStory.uri

        activePlayer.attachVideoLayout(layout, enableEmbeddedSubtitles = false, useTextureView = true)
        activePlayer.applyAspectRatio(ytAspectMode)
        activePlayer.setRate(1.0f)
        activePlayer.setVolume(effectiveVol)

        if (alreadyPreloadedHere) {
            val preStart = slotPreloadedStartMs[activeSlot] ?: 0L
            if (abs(virtualStart - preStart) > 3_500L) {
                activePlayer.seekTo(virtualStart)
            }
            activePlayer.resume()
        } else {
            slotReadyKeyMap.remove(activeSlot)
            slotLastStartedKeyMap[activeSlot] = expectedActivePlayKey
            slotPreloadedUri[activeSlot] = currentStory.uri
            slotPreloadedStartMs[activeSlot] = virtualStart
            activePlayer.play(
                uriString = currentStory.uri,
                startPositionMs = virtualStart,
                decodeStrategy = KCPlaybackEngineController.DecodeStrategy.AUTO,
                autoPlay = true,
                videoLayout = layout,
                enableEmbeddedSubtitles = false,
                lowLatencyShortMode = true
            )
        }

        delay(220L)
        if (slotLastStartedKeyMap[activeSlot] == expectedActivePlayKey) {
            viewModel.markStoryAsSeen(currentStory.id)
        }
    }

    // Dedicated preload effect keyed on preloadPageLayout so next clip ALWAYS pre-rolls
    // immediately even when its VLCVideoLayout mounts one frame after activePageLayout.
    LaunchedEffect(preloadPage, preloadPageLayout, expectedActivePlayKey, activeSlot) {
        val nextLayout = preloadPageLayout ?: return@LaunchedEffect
        val nextEntry = feedItems.getOrNull(preloadPage) as? ShortsFeedItem.VideoEntry ?: return@LaunchedEffect
        val activeAlreadyReady = slotReadyKeyMap[activeSlot] == expectedActivePlayKey
        // Give active decode a tiny head-start only when cold-opening
        delay(if (activeAlreadyReady) 16L else 48L)
        if (slotLastStartedKeyMap[activeSlot] != expectedActivePlayKey) return@LaunchedEffect

        val nextVideo = allVideos.find { it.id == nextEntry.mediaItem.id } ?: nextEntry.mediaItem
        val nextPlayKey = "${preloadPage}_${nextVideo.id}"
        val nextChapters = uiState.videoChapters[nextVideo.id].orEmpty()
        val nextWindow = if (SilentSubjectFramingHelper.shouldPlayCompleteVideo(nextVideo)) {
            null
        } else {
            scannedHighlightWindows[nextVideo.id]
                ?: VirtualShortsSmartEngine.getCachedPeakClip(nextVideo, nextChapters)?.window
                ?: VirtualShortsSmartEngine.resolveSmartClipSync(nextVideo, nextChapters)?.window
        }
        val nextStartMs = nextWindow?.first ?: 0L
        if (slotPreloadedUri[preloadSlot] != nextVideo.uri || slotLastStartedKeyMap[preloadSlot] != nextPlayKey) {
            val nextRatio = detectedAspectMap[nextVideo.id]
                ?: parseResolutionAspectRatio(nextVideo.resolution)
                ?: (9f / 16f)
            val nextAspectMode = if (nextRatio <= 0.72f) AspectRatioMode.FILL else AspectRatioMode.FIT
            slotReadyKeyMap.remove(preloadSlot)
            slotLastStartedKeyMap[preloadSlot] = nextPlayKey
            slotPreloadedUri[preloadSlot] = nextVideo.uri
            slotPreloadedStartMs[preloadSlot] = nextStartMs
            preloadPlayer.setVolume(0f)
            preloadPlayer.attachVideoLayout(nextLayout, enableEmbeddedSubtitles = false, useTextureView = true)
            preloadPlayer.applyAspectRatio(nextAspectMode)
            preloadPlayer.play(
                uriString = nextVideo.uri,
                startPositionMs = nextStartMs,
                decodeStrategy = KCPlaybackEngineController.DecodeStrategy.AUTO,
                autoPlay = false,
                videoLayout = nextLayout,
                enableEmbeddedSubtitles = false,
                lowLatencyShortMode = true
            )
        }
    }

    LaunchedEffect(showDoubleTapHeart, doubleTapHeartTick) {
        if (showDoubleTapHeart) {
            delay(600)
            showDoubleTapHeart = false
        }
    }

    // Auto-hide Shorts controls after configured delay; always visible when paused or quick-settings open
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsResetTick by remember { mutableIntStateOf(0) }
    fun revealShortsControls() {
        controlsVisible = true
        controlsResetTick += 1
    }
    LaunchedEffect(activePage) {
        controlsVisible = true
        controlsResetTick += 1
    }
    LaunchedEffect(isPausedByTap) {
        if (isPausedByTap) {
            controlsVisible = true
        } else {
            controlsResetTick += 1
        }
    }
    LaunchedEffect(
        controlsVisible,
        controlsResetTick,
        isPausedByTap,
        showShortQuickSettingsSheet,
        isHolding2xSpeed,
        pagerState.isScrollInProgress,
        uiState.shortsControlsAutoHideSec
    ) {
        val hideDelaySec = uiState.shortsControlsAutoHideSec
        if (controlsVisible &&
            hideDelaySec > 0 &&
            !isPausedByTap &&
            !showShortQuickSettingsSheet &&
            !isHolding2xSpeed &&
            !pagerState.isScrollInProgress
        ) {
            delay(hideDelaySec * 1000L)
            controlsVisible = false
        }
    }

    val videosById = remember(allVideos) { allVideos.associateBy { it.id } }
    val showTopLeftControls = isPausedByTap
    val showTopRightQuickSettings = controlsVisible || isPausedByTap

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("story_viewer_screen")
    ) {
        VerticalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                pagerSnapDistance = PagerSnapDistance.atMost(1),
                snapPositionalThreshold = 0.05f,
                snapAnimationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 1600f
                )
            ),
            modifier = Modifier.fillMaxSize()
        ) { pageIndex ->
            val pageEntry = feedItems[pageIndex]
            val isCurrentPage = pageIndex == activePage
            val isPreloadPage = pageIndex == preloadPage

            when (pageEntry) {
                is ShortsFeedItem.VideoEntry -> {
                    val pageVideoSnapshot = pageEntry.mediaItem
                    val pageVideo = videosById[pageVideoSnapshot.id] ?: pageVideoSnapshot
                    val pageChapters = uiState.videoChapters[pageVideo.id].orEmpty()
                    val pageShouldPlayComplete = remember(pageVideo.id, pageVideo.durationMs) {
                        SilentSubjectFramingHelper.shouldPlayCompleteVideo(pageVideo)
                    }
                    val pageVirtualWindow = if (pageShouldPlayComplete) {
                        null
                    } else {
                        scannedHighlightWindows[pageVideo.id]
                            ?: VirtualShortsSmartEngine.getCachedPeakClip(pageVideo, pageChapters)?.window
                            ?: remember(pageVideo.id, pageVideo.durationMs, pageChapters.size) {
                                VirtualShortsSmartEngine.resolveSmartClipSync(
                                    video = pageVideo,
                                    chapters = pageChapters
                                )?.window
                            }
                    }

                    val pageAspect = detectedAspectMap[pageVideo.id]
                        ?: parseResolutionAspectRatio(pageVideo.resolution)
                        ?: (9f / 16f)
                    val isVerticalShort = pageAspect <= 0.72f
                    val ytAspectMode = if (isVerticalShort) AspectRatioMode.FILL else AspectRatioMode.FIT

                    var lastShortTapTimeMs by remember(pageVideo.id) { mutableLongStateOf(0L) }
                    var lastShortTapOffset by remember(pageVideo.id) { mutableStateOf(Offset.Zero) }
                    var pendingShortSingleTapJob by remember(pageVideo.id) { mutableStateOf<Job?>(null) }

                    val pageLayoutKey = "${pageIndex}_${pageVideo.id}"
                    val pageSlot = pageIndex % 2
                    val showLiveVideoThrough = (isCurrentPage || isPreloadPage) && slotReadyKeyMap[pageSlot] == pageLayoutKey

                    val pageMediaNumericId = remember(pageVideo.id) {
                        pageVideo.id.removePrefix("local_video_").toLongOrNull()
                            ?: pageVideo.id.hashCode().toLong()
                    }
                    val customThumbUri = if (pageVideo.artworkUri.isNotBlank() && pageVideo.artworkUri != pageVideo.uri) {
                        pageVideo.artworkUri
                    } else {
                        ""
                    }
                    val parsedPageUri = remember(pageVideo.uri) { Uri.parse(pageVideo.uri) }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(pageVideo.id, pageVideo.isFavorite, isCurrentPage) {
                                if (!isCurrentPage) return@pointerInput
                                val slopPx = (viewConfiguration.touchSlop * 0.45f).coerceIn(5f, 12f)
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = true)
                                    val downPos = down.position
                                    var movedBeyondSlop = false
                                    var triggered2xHold = false

                                    val holdJob = if (uiState.shortsHold2xSpeedEnabled) {
                                        scope.launch {
                                            delay(280L)
                                            if (!movedBeyondSlop) {
                                                triggered2xHold = true
                                                pendingShortSingleTapJob?.cancel()
                                                isHolding2xSpeed = true
                                                activePlayer.setRate(2.0f)
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                        }
                                    } else {
                                        null
                                    }

                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val anyPressed = event.changes.any { it.pressed }
                                            if (!anyPressed) break
                                            val first = event.changes.firstOrNull() ?: break
                                            val dx = abs(first.position.x - downPos.x)
                                            val dy = abs(first.position.y - downPos.y)
                                            if (dx > slopPx || dy > slopPx) {
                                                movedBeyondSlop = true
                                                holdJob?.cancel()
                                                if (!controlsVisible) {
                                                    revealShortsControls()
                                                }
                                                if (!triggered2xHold) break
                                            }
                                        }
                                    } finally {
                                        holdJob?.cancel()
                                        if (triggered2xHold) {
                                            isHolding2xSpeed = false
                                            activePlayer.setRate(1.0f)
                                        }
                                    }

                                    if (!movedBeyondSlop && !triggered2xHold) {
                                        val now = System.currentTimeMillis()
                                        val deltaMs = now - lastShortTapTimeMs
                                        val dist = abs(downPos.x - lastShortTapOffset.x) + abs(downPos.y - lastShortTapOffset.y)
                                        if (uiState.shortsDoubleTapLikeEnabled && deltaMs < 220L && dist < 120f) {
                                            pendingShortSingleTapJob?.cancel()
                                            lastShortTapTimeMs = 0L
                                            if (!pageVideo.isFavorite) {
                                                viewModel.toggleFavorite(pageVideo)
                                            }
                                            com.kclab.kcplayer.util.QShotPreferenceScorer.recordPositiveAction(
                                                context = context,
                                                videoId = pageVideo.id,
                                                folderName = pageVideo.folderName
                                            )
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            doubleTapHeartOffset = downPos
                                            doubleTapHeartTick += 1
                                            showDoubleTapHeart = true
                                            revealShortsControls()
                                        } else {
                                            lastShortTapTimeMs = now
                                            lastShortTapOffset = downPos
                                            pendingShortSingleTapJob?.cancel()
                                            pendingShortSingleTapJob = scope.launch {
                                                delay(if (uiState.shortsDoubleTapLikeEnabled) 150L else 0L)
                                                val willPause = !isPausedByTap
                                                isPausedByTap = willPause
                                                revealShortsControls()
                                                if (willPause) {
                                                    activePlayer.pause()
                                                } else {
                                                    activePlayer.resume()
                                                }
                                                lastShortTapTimeMs = 0L
                                            }
                                        }
                                    }
                                }
                            }
                    ) {
                        // YouTube Shorts ambient blurred backdrop for non-9:16 (landscape / square) videos
                        if (!isVerticalShort) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                VideoThumbnail(
                                    uri = parsedPageUri,
                                    mediaId = pageMediaNumericId,
                                    filePath = pageVideo.filePath,
                                    customThumbnailUri = customThumbUri,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .blur(20.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.44f))
                                )
                            }
                        }

                        // Mount dedicated TextureView VLCVideoLayout ONLY for activePage and preloadPage (zero surface conflict!)
                        if (isCurrentPage || isPreloadPage) {
                            val assignedPlayer = if (isCurrentPage) activePlayer else preloadPlayer
                            AndroidView(
                                factory = { ctx ->
                                    VLCVideoLayout(ctx).apply {
                                        keepScreenOn = isCurrentPage && !isPausedByTap
                                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                        layoutParams = FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        pageLayouts[pageIndex] = this
                                        tag = assignedPlayer to ytAspectMode
                                        assignedPlayer.attachVideoLayout(
                                            layout = this,
                                            enableEmbeddedSubtitles = false,
                                            useTextureView = true
                                        )
                                        assignedPlayer.applyAspectRatio(ytAspectMode)
                                    }
                                },
                                update = { layout ->
                                    if (pageLayouts[pageIndex] !== layout) {
                                        pageLayouts[pageIndex] = layout
                                    }
                                    val shouldKeepOn = isCurrentPage && !isPausedByTap
                                    if (layout.keepScreenOn != shouldKeepOn) {
                                        layout.keepScreenOn = shouldKeepOn
                                    }
                                    @Suppress("UNCHECKED_CAST")
                                    val prevBinding = layout.tag as? Pair<KCPlaybackEngineController, AspectRatioMode>
                                    val nextBinding = assignedPlayer to ytAspectMode
                                    if (prevBinding?.first !== assignedPlayer) {
                                        assignedPlayer.attachVideoLayout(
                                            layout = layout,
                                            enableEmbeddedSubtitles = false,
                                            useTextureView = true
                                        )
                                        assignedPlayer.applyAspectRatio(ytAspectMode)
                                        layout.tag = nextBinding
                                    } else if (prevBinding.second != ytAspectMode) {
                                        assignedPlayer.applyAspectRatio(ytAspectMode)
                                        layout.tag = nextBinding
                                    }
                                },
                                onRelease = { layout ->
                                    if (pageLayouts[pageIndex] === layout) {
                                        pageLayouts.remove(pageIndex)
                                    }
                                    @Suppress("UNCHECKED_CAST")
                                    val prevPlayer = (layout.tag as? Pair<KCPlaybackEngineController, AspectRatioMode>)?.first
                                        ?: assignedPlayer
                                    layout.tag = null
                                    prevPlayer.detachVideoLayout(layout)
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        // Pre-first-frame cover matching exact YouTube Shorts scaling (instant zero-delay reveal on ready frame)
                        val coverAlphaAnim = remember(pageVideo.id, pageIndex) {
                            Animatable(if (showLiveVideoThrough) 0f else 1f)
                        }
                        LaunchedEffect(showLiveVideoThrough) {
                            if (showLiveVideoThrough) {
                                coverAlphaAnim.snapTo(0f)
                            } else {
                                coverAlphaAnim.snapTo(1f)
                            }
                        }
                        if (coverAlphaAnim.value > 0.01f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = coverAlphaAnim.value }
                                    .background(if (isVerticalShort) Color.Black else Color.Transparent)
                            ) {
                                VideoThumbnail(
                                    uri = parsedPageUri,
                                    mediaId = pageMediaNumericId,
                                    filePath = pageVideo.filePath,
                                    customThumbnailUri = customThumbUri,
                                    contentScale = if (isVerticalShort) ContentScale.Crop else ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        // Top & Bottom contrast scrims
                        AnimatedVisibility(
                            visible = controlsVisible || isPausedByTap,
                            enter = fadeIn(tween(160)),
                            exit = fadeOut(tween(240)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(92.dp)
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Black.copy(alpha = 0.48f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                        }

                        AnimatedVisibility(
                            visible = controlsVisible || isPausedByTap,
                            enter = fadeIn(tween(160)),
                            exit = fadeOut(tween(240)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(195.dp)
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                Color.Black.copy(alpha = 0.46f),
                                                Color.Black.copy(alpha = 0.82f)
                                            )
                                        )
                                    )
                            )
                        }

                        // Center Play icon when paused
                        AnimatedVisibility(
                            visible = isCurrentPage && isPausedByTap,
                            enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.8f),
                            exit = fadeOut(tween(140)) + scaleOut(targetScale = 1.08f),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.56f),
                                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.16f)),
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = AppIcons.PlayArrow,
                                        contentDescription = "Paused",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }

                        // Hold-anywhere 2.0x Speed Pill
                        AnimatedVisibility(
                            visible = isCurrentPage && isHolding2xSpeed,
                            enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.88f),
                            exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.92f),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 60.dp)
                        ) {
                            Surface(
                                shape = KCShapes.Pill,
                                color = Color.Black.copy(alpha = 0.68f),
                                border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.24f)),
                                shadowElevation = 4.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.FastForward,
                                        contentDescription = "2x Speed",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "2x Speed",
                                        color = Color.White,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // Double-Tap Floating Heart
                        val hasLocalizedTap = doubleTapHeartOffset != Offset.Zero
                        AnimatedVisibility(
                            visible = isCurrentPage && showDoubleTapHeart,
                            enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.45f, animationSpec = tween(210)),
                            exit = fadeOut(tween(240)) + scaleOut(targetScale = 1.42f, animationSpec = tween(240)),
                            modifier = if (hasLocalizedTap) {
                                Modifier
                                    .align(Alignment.TopStart)
                                    .offset {
                                        val halfPx = 44.dp.toPx()
                                        IntOffset(
                                            x = (doubleTapHeartOffset.x - halfPx).roundToInt(),
                                            y = (doubleTapHeartOffset.y - halfPx).roundToInt()
                                        )
                                    }
                            } else {
                                Modifier.align(Alignment.Center)
                            }
                        ) {
                            Icon(
                                imageVector = AppIcons.Favorite,
                                contentDescription = "Liked",
                                tint = Color(0xFFFF3B6B),
                                modifier = Modifier.size(88.dp)
                            )
                        }

                        // Right-Side Vertical Shorts Action Column (Fit/Fill removed — always YouTube Shorts format)
                        AnimatedVisibility(
                            visible = controlsVisible || isPausedByTap,
                            enter = fadeIn(tween(160)),
                            exit = fadeOut(tween(240)),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .displayCutoutPadding()
                                .padding(end = 12.dp, bottom = 18.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // 1. Like Button
                                ReelsActionButton(
                                    icon = if (pageVideo.isFavorite) AppIcons.Favorite else AppIcons.FavoriteBorder,
                                    label = if (pageVideo.isFavorite) "Liked" else "Like",
                                    tint = if (pageVideo.isFavorite) Color(0xFFFF4D6D) else Color.White,
                                    testTag = "story_favorite_button",
                                    onClick = {
                                        revealShortsControls()
                                        if (!pageVideo.isFavorite) {
                                            com.kclab.kcplayer.util.QShotPreferenceScorer.recordPositiveAction(
                                                context = context,
                                                videoId = pageVideo.id,
                                                folderName = pageVideo.folderName
                                            )
                                        }
                                        viewModel.toggleFavorite(pageVideo)
                                    }
                                )

                                // 2. Mute / Sound Button
                                ReelsActionButton(
                                    icon = if (uiState.isStoryMuted) AppIcons.VolumeOff else AppIcons.VolumeUp,
                                    label = if (uiState.isStoryMuted) "Muted" else "Sound",
                                    tint = Color.White,
                                    testTag = "story_mute_button",
                                    onClick = {
                                        revealShortsControls()
                                        viewModel.toggleStoryMuted()
                                    }
                                )

                                // 3. Share Button
                                ReelsActionButton(
                                    icon = AppIcons.ShareArrow,
                                    label = "Share",
                                    tint = Color.White,
                                    testTag = "story_share_button",
                                    onClick = {
                                        revealShortsControls()
                                        com.kclab.kcplayer.util.SystemPermissionHelper.shareMediaFile(
                                            context = context,
                                            rawUri = pageVideo.uri,
                                            filePath = pageVideo.filePath,
                                            title = pageVideo.title,
                                            mimeType = pageVideo.mimeType.ifBlank { "video/*" }
                                        )
                                    }
                                )

                                // 4. Compact Square Video Thumbnail -> Open Full Video Player
                                Surface(
                                    shape = KCShapes.Thumbnail,
                                    color = Color.Black.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                    shadowElevation = 4.dp,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(KCShapes.Thumbnail)
                                        .clickable {
                                            val currentPos = activePlayer.currentPositionMs().coerceAtLeast(0L)
                                            viewModel.openVideoPlayerFromStory(pageVideo, currentPos)
                                        }
                                        .testTag("qshot_bottom_right_thumbnail")
                                ) {
                                    VideoThumbnail(
                                        uri = parsedPageUri,
                                        mediaId = pageMediaNumericId,
                                        filePath = pageVideo.filePath,
                                        customThumbnailUri = customThumbUri,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }

                        // Bottom-Left Metadata
                        AnimatedVisibility(
                            visible = controlsVisible || isPausedByTap,
                            enter = fadeIn(tween(160)),
                            exit = fadeOut(tween(240)),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .navigationBarsPadding()
                                .displayCutoutPadding()
                                .padding(start = 16.dp, end = 78.dp, bottom = 18.dp)
                        ) {
                            Column {
                                val accentColor = KCTheme.colors.accent
                                val isWhatsAppClip = pageVideo.folderName.contains("WhatsApp", ignoreCase = true)

                                AnimatedVisibility(
                                    visible = isCurrentPage && showWatchFullVideoCapsule,
                                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.88f, animationSpec = tween(180)),
                                    exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.92f, animationSpec = tween(150))
                                ) {
                                    Surface(
                                        shape = KCShapes.Pill,
                                        color = accentColor.copy(alpha = 0.92f),
                                        border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.35f)),
                                        shadowElevation = 6.dp,
                                        modifier = Modifier
                                            .padding(bottom = 10.dp)
                                            .clip(KCShapes.Pill)
                                            .clickable {
                                                val currentPos = activePlayer.currentPositionMs().coerceAtLeast(0L)
                                                viewModel.openVideoPlayerFromStory(pageVideo, currentPos)
                                            }
                                            .testTag("qshot_watch_full_video_capsule")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.PlayArrow,
                                                contentDescription = "Watch Full Video",
                                                tint = Color.White,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = "Watch Full Video",
                                                color = Color.White,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                val folderLabel = pageVideo.folderName.ifBlank { "Internal Storage" }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isWhatsAppClip) Color(0xFF16A34A).copy(alpha = 0.34f) else Color.White.copy(alpha = 0.18f),
                                        border = BorderStroke(
                                            0.8.dp,
                                            if (isWhatsAppClip) Color(0xFF4ADE80).copy(alpha = 0.55f) else Color.White.copy(alpha = 0.26f)
                                        ),
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                viewModel.openFolderFromStory(folderLabel)
                                            }
                                            .testTag("story_folder_icon_circle")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            com.kclab.kcplayer.ui.components.FolderBrandIcon(
                                                folderName = folderLabel,
                                                size = 16.dp
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = KCShapes.Pill,
                                        color = if (isWhatsAppClip) Color(0xFF16A34A).copy(alpha = 0.30f) else Color.White.copy(alpha = 0.16f),
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .clip(KCShapes.Pill)
                                            .border(
                                                0.8.dp,
                                                if (isWhatsAppClip) Color(0xFF4ADE80).copy(alpha = 0.55f) else Color.White.copy(alpha = 0.22f),
                                                KCShapes.Pill
                                            )
                                            .clickable {
                                                viewModel.openFolderFromStory(folderLabel)
                                            }
                                            .testTag("story_open_folder_chip")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = folderLabel,
                                                color = Color.White,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(7.dp))

                                Text(
                                    text = pageVideo.title,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.5.sp
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (isCurrentPage && uiState.shortsShowProgressBar) {
                            AnimatedVisibility(
                                visible = controlsVisible || isPausedByTap,
                                enter = fadeIn(tween(160)),
                                exit = fadeOut(tween(240)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                            ) {
                                ShortsIsolatedProgressBar(
                                    storyPlayer = activePlayer,
                                    clipWindow = pageVirtualWindow,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }

        // Custom Shorts Volume Slider Pill
        AnimatedVisibility(
            visible = showCustomVolumeHud,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(200)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp)
        ) {
            Surface(
                shape = KCShapes.Pill,
                color = Color.Black.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (uiState.volumePercent <= 0.01f) AppIcons.VolumeOff else AppIcons.VolumeUp,
                        contentDescription = "Shorts Volume",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    com.kclab.kcplayer.ui.components.EqualizerStyleProgressBar(
                        progress = uiState.volumePercent.coerceIn(0f, 1f),
                        accentColor = Color(0xFF60A5FA),
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                        trackHeight = 5.dp,
                        showThumb = true,
                        modifier = Modifier.width(96.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${(uiState.volumePercent.coerceIn(0f, 1f) * 100).toInt()}%",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Top Bar:
        // - Top-Left: Liked Videos & Shorts Settings (appears when Shorts is paused/stopped)
        // - Top-Right: Horizontal '...' quick settings icon with ZERO background (appears with controls)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter)
        ) {
            AnimatedVisibility(
                visible = showTopLeftControls,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(240)),
                modifier = Modifier.align(Alignment.CenterStart)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Liked Videos filter button
                    Surface(
                        shape = KCShapes.Pill,
                        color = if (isLikedFilterActive) Color(0xFFE11D48).copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.45f),
                        border = BorderStroke(
                            0.8.dp,
                            if (isLikedFilterActive) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.24f)
                        ),
                        modifier = Modifier
                            .clip(KCShapes.Pill)
                            .clickable {
                                revealShortsControls()
                                if (isLikedFilterActive) {
                                    isLikedFilterActive = false
                                    scope.launch { pagerState.scrollToPage(0) }
                                } else if (likedVideosPool.isEmpty()) {
                                    Toast.makeText(
                                        context,
                                        "No liked videos yet — tap Like or double-tap any video",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    isLikedFilterActive = true
                                    scope.launch { pagerState.scrollToPage(0) }
                                }
                            }
                            .testTag("shorts_top_left_liked_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (isLikedFilterActive) AppIcons.Favorite else AppIcons.FavoriteBorder,
                                contentDescription = "Liked Videos",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (isLikedFilterActive) "Liked (${likedVideosPool.size})" else "Liked Videos",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }

                    // Shorts Settings button -> opens Shorts Settings Page
                    Surface(
                        shape = KCShapes.Pill,
                        color = Color.Black.copy(alpha = 0.45f),
                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.24f)),
                        modifier = Modifier
                            .clip(KCShapes.Pill)
                            .clickable {
                                onClose()
                                viewModel.navigateToSubPage(SubPage.SETTINGS_SHORTS)
                            }
                            .testTag("shorts_top_left_settings_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Settings,
                                contentDescription = "Shorts Settings",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Shorts Settings",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Top-Right Quick Settings '...' button WITHOUT any background
            AnimatedVisibility(
                visible = showTopRightQuickSettings,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(240)),
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                revealShortsControls()
                                showShortQuickSettingsSheet = true
                            }
                        )
                        .testTag("shorts_quick_settings_button")
                ) {
                    Icon(
                        imageVector = AppIcons.MoreHoriz,
                        contentDescription = "Shorts Quick Settings",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        // Standard Player Bottom Sheet (matches other Video/Music player bottom sheets in motion, dismiss, and surface)
        val kcColors = KCTheme.colors
        val accent = kcColors.accent
        val activeStoryVideo = (feedItems.getOrNull(activePage) as? ShortsFeedItem.VideoEntry)?.mediaItem
            ?: currentStory

        val totalVideoDurMs = activeStoryVideo.durationMs.takeIf { it > 0L }
            ?: activePlayer.durationMs().takeIf { it > 0L }
            ?: 60_000L
        val activeWindow = currentVirtualWindow ?: (0L to totalVideoDurMs)

        val sizeLabel = remember(activeStoryVideo.sizeBytes) {
            val b = activeStoryVideo.sizeBytes
            when {
                b >= 1024L * 1024L * 1024L -> String.format("%.2f GB", b / (1024f * 1024f * 1024f))
                b >= 1024L * 1024L -> String.format("%.1f MB", b / (1024f * 1024f))
                b >= 1024L -> "${b / 1024L} KB"
                b > 0L -> "$b B"
                else -> "Unknown"
            }
        }
        val trackCodecLabel = remember(activeStoryVideo.id, storyHasAudioTrack, storyHasSubTrack) {
            listOfNotNull(
                activeStoryVideo.format.takeIf { it.isNotBlank() }?.uppercase(),
                if (storyHasAudioTrack) "Audio Track" else "Silent / No Audio",
                if (storyHasSubTrack) "Subtitles Included" else "No Embedded Subs"
            ).joinToString(" • ")
        }

        AdaptivePlayerSheet(
            visible = showShortQuickSettingsSheet,
            isLandscape = isLandscape,
            onDismiss = { showShortQuickSettingsSheet = false },
            sheetColor = kcColors.surface.copy(alpha = 0.90f),
            borderColor = kcColors.border.copy(alpha = 0.60f),
            maxHeightFraction = 0.78f,
            applyBottomInsetPadding = false,
            testTag = "shorts_quick_settings_sheet"
        ) {
            val sheetInsets = LocalSheetWindowInsets.current
            val cardBg = kcColors.card.copy(alpha = if (kcColors.isLight) 0.85f else 0.78f)
            val card2Bg = kcColors.card2.copy(alpha = if (kcColors.isLight) 0.78f else 0.70f)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 20.dp + sheetInsets.bottom),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isLandscape) {
                    IosSheetDragHandle()
                }

                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Shorts Quick Settings",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = kcColors.text,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Auto-Scroll",
                            color = kcColors.muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Switch(
                            checked = uiState.shortsAutoScrollNext,
                            onCheckedChange = {
                                viewModel.setShortsAutoScrollNext(it)
                                viewModel.setShortsLoopMode(if (it) "AUTO" else "LOOP_ONE")
                            },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = accent,
                                uncheckedTrackColor = card2Bg
                            ),
                            modifier = Modifier.testTag("shorts_auto_scroll_switch")
                        )
                    }
                }

                // Quick Actions Row (Top)
                Surface(
                    shape = KCShapes.Card,
                    color = cardBg,
                    border = BorderStroke(1.dp, kcColors.border.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("qshot_quick_actions_row_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QShotQuickActionTile(
                            icon = AppIcons.Download,
                            label = if (isExportingQShot) "Saving..." else "Save Short",
                            accent = accent,
                            textColor = kcColors.text,
                            cardBg = card2Bg,
                            borderColor = kcColors.border.copy(alpha = 0.65f),
                            testTag = "qshot_action_save_clip",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (!isExportingQShot) {
                                    isExportingQShot = true
                                    com.kclab.kcplayer.util.QShotPreferenceScorer.recordPositiveAction(
                                        context = context,
                                        videoId = activeStoryVideo.id,
                                        folderName = activeStoryVideo.folderName
                                    )
                                    val startMs = activeWindow.first.coerceAtLeast(0L)
                                    val endMs = activeWindow.second.coerceAtLeast(startMs + 2_000L)
                                    scope.launch {
                                        val exported = exportCleanQShotSegment(
                                            context = context,
                                            video = activeStoryVideo,
                                            startMs = startMs,
                                            endMs = endMs
                                        )
                                        isExportingQShot = false
                                        if (exported != null) {
                                            Toast.makeText(
                                                context,
                                                "Saved clean Short to Movies/KCPlayer_QShots/${exported.name}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            Toast.makeText(
                                                context,
                                                "Unable to export Short clip",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            }
                        )

                        QShotQuickActionTile(
                            icon = AppIcons.Share,
                            label = "WA Status",
                            accent = accent,
                            textColor = kcColors.text,
                            cardBg = card2Bg,
                            borderColor = kcColors.border.copy(alpha = 0.65f),
                            testTag = "qshot_action_whatsapp_status",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (!isExportingQShot) {
                                    isExportingQShot = true
                                    com.kclab.kcplayer.util.QShotPreferenceScorer.recordPositiveAction(
                                        context = context,
                                        videoId = activeStoryVideo.id,
                                        folderName = activeStoryVideo.folderName
                                    )
                                    val startMs = activeWindow.first.coerceAtLeast(0L)
                                    val endMs = activeWindow.second.coerceAtLeast(startMs + 2_000L)
                                    scope.launch {
                                        val exported = exportCleanQShotSegment(
                                            context = context,
                                            video = activeStoryVideo,
                                            startMs = startMs,
                                            endMs = endMs
                                        )
                                        isExportingQShot = false
                                        val shareUri = if (exported != null) {
                                            runCatching {
                                                FileProvider.getUriForFile(
                                                    context,
                                                    "${context.packageName}.fileprovider",
                                                    exported
                                                )
                                            }.getOrElse { Uri.fromFile(exported) }
                                        } else {
                                            Uri.parse(activeStoryVideo.uri)
                                        }
                                        try {
                                            val waIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = if (activeStoryVideo.mimeType.startsWith("image/")) "image/*" else "video/*"
                                                `package` = "com.whatsapp"
                                                putExtra(Intent.EXTRA_STREAM, shareUri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(waIntent)
                                        } catch (_: Exception) {
                                            com.kclab.kcplayer.util.SystemPermissionHelper.shareMediaFile(
                                                context = context,
                                                rawUri = shareUri.toString(),
                                                filePath = exported?.absolutePath ?: activeStoryVideo.filePath,
                                                title = activeStoryVideo.title,
                                                mimeType = if (activeStoryVideo.mimeType.startsWith("image/")) "image/*" else "video/*"
                                            )
                                        }
                                    }
                                }
                            }
                        )

                        QShotQuickActionTile(
                            icon = AppIcons.MusicNote,
                            label = "Set Ringtone",
                            accent = accent,
                            textColor = kcColors.text,
                            cardBg = card2Bg,
                            borderColor = kcColors.border.copy(alpha = 0.65f),
                            testTag = "qshot_action_set_ringtone",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    val (ok, msg) = setQShotAsRingtone(context, activeStoryVideo)
                                    if (!ok && msg == "WRITE_SETTINGS_REQUIRED") {
                                        Toast.makeText(
                                            context,
                                            "Allow Modify System Settings to set Ringtone",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        runCatching {
                                            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                                                data = Uri.parse("package:${context.packageName}")
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(intent)
                                        }
                                    } else {
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )

                        QShotQuickActionTile(
                            icon = AppIcons.Headphones,
                            label = "Play Audio",
                            accent = accent,
                            textColor = kcColors.text,
                            cardBg = card2Bg,
                            borderColor = kcColors.border.copy(alpha = 0.65f),
                            testTag = "qshot_action_play_as_audio",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                showShortQuickSettingsSheet = false
                                onClose()
                                viewModel.playVideoAsAudio(activeStoryVideo)
                            }
                        )
                    }
                }

                // Bottom Section: Full Expanded Description & File Info (Always Full On)
                Surface(
                    shape = KCShapes.Card,
                    color = cardBg,
                    border = BorderStroke(1.dp, kcColors.border.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shorts_file_info_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Info,
                                contentDescription = "Description",
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Description",
                                color = accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.4.sp
                            )
                        }

                        Text(
                            text = activeStoryVideo.title,
                            color = kcColors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        HorizontalDivider(color = kcColors.border.copy(alpha = 0.65f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "Resolution" to activeStoryVideo.resolution.ifBlank { "HD" },
                                "Size" to sizeLabel,
                                "Duration" to formatTime(activeStoryVideo.durationMs)
                            ).forEach { (lbl, valStr) ->
                                Surface(
                                    shape = KCShapes.Card,
                                    color = card2Bg,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = valStr,
                                            color = kcColors.text,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = lbl,
                                            color = kcColors.muted,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }

                        val clipRangeText = if (currentVirtualWindow != null) {
                            "${formatTime(currentVirtualWindow.first)} – ${formatTime(currentVirtualWindow.second)} (Peak Highlight)"
                        } else {
                            "00:00 – ${formatTime(activeStoryVideo.durationMs)} (Full Video)"
                        }

                        listOf(
                            "Playback Segment" to clipRangeText,
                            "Folder" to activeStoryVideo.folderName.ifBlank { "Internal Storage" },
                            "Codec & Format" to "${activeStoryVideo.format} • $trackCodecLabel",
                            "File Name" to activeStoryVideo.fileName.ifBlank { activeStoryVideo.title },
                            "Path" to activeStoryVideo.filePath.ifBlank { activeStoryVideo.uri }
                        ).forEach { (k, v) ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = k.uppercase(),
                                    color = accent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.6.sp
                                )
                                Text(
                                    text = v,
                                    color = kcColors.text.copy(alpha = 0.90f),
                                    fontSize = 12.5.sp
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
private fun QShotQuickActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    textColor: Color,
    cardBg: Color,
    borderColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = KCShapes.Card,
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .clip(KCShapes.Card)
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.15f),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = label,
                color = textColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ShortsIsolatedProgressBar(
    storyPlayer: KCPlaybackEngineController,
    clipWindow: Pair<Long, Long>? = null,
    modifier: Modifier = Modifier
) {
    var progressFraction by remember { mutableFloatStateOf(0f) }
    var totalDurationMs by remember { mutableStateOf(0L) }
    var isDragging by remember { mutableStateOf(false) }
    val accent = KCTheme.colors.accent

    LaunchedEffect(storyPlayer, clipWindow) {
        while (isActive) {
            if (!isDragging) {
                val rawDur = storyPlayer.durationMs()
                val pos = storyPlayer.currentPositionMs()
                if (clipWindow != null) {
                    val winDur = (clipWindow.second - clipWindow.first).coerceAtLeast(1L)
                    totalDurationMs = winDur
                    progressFraction = ((pos - clipWindow.first).toDouble() / winDur.toDouble()).coerceIn(0.0, 1.0).toFloat()
                } else if (rawDur > 0L) {
                    totalDurationMs = rawDur
                    progressFraction = (pos.toDouble() / rawDur.toDouble()).coerceIn(0.0, 1.0).toFloat()
                }
            }
            delay(200L)
        }
    }

    fun seekToFraction(frac: Float) {
        val clampedFrac = frac.toDouble().coerceIn(0.0, 1.0)
        if (clipWindow != null) {
            val winDur = (clipWindow.second - clipWindow.first).coerceAtLeast(1L)
            storyPlayer.seekTo(clipWindow.first + (clampedFrac * winDur.toDouble()).toLong())
        } else {
            val dur = storyPlayer.durationMs()
            if (dur > 0L) {
                storyPlayer.seekTo((clampedFrac * dur.toDouble()).toLong())
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = isDragging && totalDurationMs > 0L,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(140))
        ) {
            Surface(
                shape = KCShapes.Pill,
                color = Color.Black.copy(alpha = 0.78f),
                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f)),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Text(
                    text = "${formatTime((progressFraction.toDouble() * totalDurationMs.toDouble()).toLong())} / ${formatTime(totalDurationMs)}",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .pointerInput(storyPlayer, clipWindow) {
                    detectTapGestures { offset ->
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val frac = (offset.x / width).coerceIn(0f, 1f)
                        progressFraction = frac
                        seekToFraction(frac)
                    }
                }
                .pointerInput(storyPlayer, clipWindow) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            progressFraction = (offset.x / width).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            progressFraction = (change.position.x / width).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            seekToFraction(progressFraction)
                            isDragging = false
                        },
                        onDragCancel = {
                            isDragging = false
                        }
                    )
                }
                .testTag("story_seekable_progress_bar"),
            contentAlignment = Alignment.BottomStart
        ) {
            val barHeight = if (isDragging) 5.dp else 2.5.dp
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.24f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction)
                        .height(barHeight)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
        }
    }
}

@Composable
private fun ReelsActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable { onClick() }
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier.size(42.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(27.dp)
            )
        }
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.72f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 4f
                )
            ),
            maxLines = 1
        )
    }
}
