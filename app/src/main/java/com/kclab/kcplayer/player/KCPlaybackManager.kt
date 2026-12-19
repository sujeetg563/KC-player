package com.kclab.kcplayer.player

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.view.TextureView
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.kclab.kcplayer.data.model.ActivePlaybackEngine
import com.kclab.kcplayer.data.model.AspectRatioMode
import com.kclab.kcplayer.data.model.AudioFocusBehavior
import com.kclab.kcplayer.data.model.AudioOutputRoute
import com.kclab.kcplayer.data.model.AudioTrackInfo
import com.kclab.kcplayer.data.model.DecoderMode
import com.kclab.kcplayer.data.model.HeadphoneChannelEffect
import com.kclab.kcplayer.data.model.MediaType
import com.kclab.kcplayer.data.model.PlaybackEngineMode
import com.kclab.kcplayer.data.model.PlaybackRepeatMode
import com.kclab.kcplayer.data.model.QueueItem
import com.kclab.kcplayer.data.model.QueueSourceType
import com.kclab.kcplayer.data.model.SubtitleConfig
import com.kclab.kcplayer.data.model.SubtitleTrackInfo
import com.kclab.kcplayer.data.model.VideoBookmark
import com.kclab.kcplayer.data.model.VideoEnhancerConfig
import com.kclab.kcplayer.data.model.VideoEnhancerPreset
import com.kclab.kcplayer.data.model.VoiceChangerPreset
import com.kclab.kcplayer.util.AppLogger
import com.kclab.kcplayer.widget.KCPlayerWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.videolan.libvlc.util.VLCVideoLayout
import java.lang.ref.WeakReference
import java.nio.charset.Charset

@Immutable
data class PlaybackProgressState(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

@Immutable
data class PlaybackTransportState(
    val currentItem: QueueItem? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val repeatMode: Int = PlaybackRepeatMode.OFF,
    val isShuffle: Boolean = false
)

@Immutable
data class PlaybackState(
    val currentItem: QueueItem? = null,
    val activeQueue: List<QueueItem> = emptyList(),
    val queueSourceType: QueueSourceType = QueueSourceType.ALL,
    val queueSourceLabel: String = "All Library",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val volume: Float = 1.0f,
    val volumeBoost: Float = 1.0f,
    val repeatMode: Int = PlaybackRepeatMode.OFF,
    val isShuffle: Boolean = false,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val engineMode: PlaybackEngineMode = PlaybackEngineMode.AUTO,
    val activeEngine: ActivePlaybackEngine = ActivePlaybackEngine.HW,
    val videoEnhancer: VideoEnhancerConfig = VideoEnhancerConfig(),
    val abRepeatStartMs: Long? = null,
    val abRepeatEndMs: Long? = null,
    val bookmarks: List<VideoBookmark> = emptyList(),
    val embeddedChapters: List<com.kclab.kcplayer.VideoChapterItem> = emptyList(),
    val subtitleConfig: SubtitleConfig = SubtitleConfig(),
    val audioSessionId: Int = 0,
    val isHardwareAccelerated: Boolean = true,
    val accelerateSmoothVideo: Boolean = false,
    val isTemporarySpeedActive: Boolean = false,
    val equalizerEnabled: Boolean = false,
    val equalizerPreset: String = "Flat",
    val bassBoostStrength: Int = 0,
    val virtualizerStrength: Int = 0,
    val bandLevels: Map<Int, Int> = mapOf(0 to 0, 1 to 0, 2 to 0, 3 to 0, 4 to 0),
    val channelBalance: Float = 0f,
    val downmixToMono: Boolean = false,
    val stereoWidening: Float = 0f,
    val surround3DEnabled: Boolean = false,
    val surround3DStrength: Float = 0.65f,
    val slowReverbEnabled: Boolean = false,
    val reverbWetMix: Float = 0.42f,
    val voiceChangerPreset: VoiceChangerPreset = VoiceChangerPreset.NORMAL,
    val headphoneChannelEffect: HeadphoneChannelEffect = HeadphoneChannelEffect.NORMAL,
    val karaokeEnabled: Boolean = false,
    val karaokeStrength: Float = 0.85f,
    val audioPassthroughEnabled: Boolean = false,
    val swAudioEnabled: Boolean = false,
    val loudnessNormalizationEnabled: Boolean = false,
    val audioSyncOffsetMs: Int = 0,
    val preferredAudioRoute: AudioOutputRoute = AudioOutputRoute.AUTO,
    val exclusiveAudioOutput: Boolean = false,
    val playbackError: String? = null,
    val availableAudioTracks: List<AudioTrackInfo> = emptyList(),
    val availableSubtitleTracks: List<SubtitleTrackInfo> = emptyList(),
    val currentSubtitleText: String = "",
    val subtitleCueCount: Int = 0,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val currentQueueIndex: Int = -1,
    val queueSize: Int = 0,
    val playerRevision: Int = 0,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val maxVolumeBoostFactor: Float = 2.0f
)

data class ParsedSubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

class KCPlaybackManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    var playerRevision: Int = 0
        private set

    private val libVlcController = KCPlaybackEngineController(context)
    private var activeVideoLayoutRef: WeakReference<VLCVideoLayout>? = null
    private var hasFallenBackToSwForCurrentItem: Boolean = false
    private var preferredAudioLanguagePref: String = "Auto"
    private var preferredSubtitleLanguagePref: String = "Auto"
    private var isExternalSubtitleActive: Boolean = false
    val visualizerAnalyzer = AudioVisualizerAnalyzer(context, scope)

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    /** Fast-ticking 250ms progress flow collected ONLY by progress bars/rings. */
    val playbackProgress: StateFlow<PlaybackProgressState> = _playbackState
        .map { state ->
            PlaybackProgressState(
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                bufferedPositionMs = state.bufferedPositionMs
            )
        }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, PlaybackProgressState())

    /** Low-frequency transport & metadata flow that NEVER emits on 250ms progress ticks. */
    val playbackTransport: StateFlow<PlaybackTransportState> = _playbackState
        .map { state ->
            PlaybackTransportState(
                currentItem = state.currentItem,
                isPlaying = state.isPlaying,
                isBuffering = state.isBuffering,
                hasPrevious = state.hasPrevious,
                hasNext = state.hasNext,
                playbackSpeed = state.playbackSpeed,
                repeatMode = state.repeatMode,
                isShuffle = state.isShuffle
            )
        }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, PlaybackTransportState())

    private var activeQueue: List<QueueItem> = emptyList()
    private var currentQueueIndex = -1
    private var progressJob: Job? = null
    @Volatile
    private var isUiForeground: Boolean = true

    fun setUiForeground(foreground: Boolean) {
        if (isUiForeground == foreground) return
        isUiForeground = foreground
        runCatching { visualizerAnalyzer.setUiVisible(foreground) }
    }
    private var pendingStopServiceJob: Job? = null
    private var lastSavedPositionMs = 0L
    private var isBackgroundVideoEnabled: Boolean = false
    private var speedBeforeTemp: Float? = null
    @Volatile private var isSeeking = false
    @Volatile private var isUserScrubbing = false
    private var lastScrubSeekTime = 0L
    private var activeExternalCues: List<ParsedSubtitleCue> = emptyList()
    private val capturedEmbeddedCues = mutableListOf<ParsedSubtitleCue>()
    private var dialogueSyncFastActive: Boolean = false
    private var activeExternalSubtitleName: String = ""
    private var customHttpHeaders: Map<String, String> = emptyMap()
    private var proxyHostPort: String = ""
    @Volatile private var isReleased: Boolean = false
    @Volatile private var cachedArtworkKey: String = ""
    @Volatile private var cachedArtworkUriStr: String = ""
    @Volatile private var cachedArtworkBytes: ByteArray? = null
    private var autoPauseOnHeadphoneUnplugPref: Boolean = true
    private var audioFocusBehaviorPref: AudioFocusBehavior = AudioFocusBehavior.PAUSE
    private var isAudioDucked: Boolean = false
    private var audioFocusRequestObj: Any? = null
    private var noisyReceiverRegistered: Boolean = false
    private val audioDspEngine = AudioDspEngine()
    private var autoPan8DJob: Job? = null
    @Volatile
    private var dynamicAutoPanPhase: Float = 0f

    var onTrackCompleted: ((QueueItem) -> Unit)? = null
    var onPositionUpdated: ((QueueItem, Long) -> Unit)? = null
    var shouldStopAtEndOfCurrentFile: (() -> Boolean)? = null

    private val becomingNoisyReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && autoPauseOnHeadphoneUnplugPref) {
                pause()
            }
        }
    }

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                isAudioDucked = false
                restoreUnduckedVolume()
                pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (audioFocusBehaviorPref == AudioFocusBehavior.DUCK) {
                    isAudioDucked = true
                    val ducked = (_playbackState.value.volume * 0.25f).coerceIn(0f, 1f)
                    libVlcController.setVolume(ducked)
                } else {
                    pause()
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (isAudioDucked) {
                    isAudioDucked = false
                    restoreUnduckedVolume()
                }
            }
        }
    }

    init {
        runCatching {
            val filter = android.content.IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            ContextCompat.registerReceiver(
                context,
                becomingNoisyReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            noisyReceiverRegistered = true
        }
        setupLibVlcCallbacks()
    }

    private fun setupLibVlcCallbacks() {
        libVlcController.callbacks = object : KCPlaybackEngineController.Callbacks {
            override fun onPlayingChanged(isPlaying: Boolean) {
                if (isReleased) return
                _playbackState.value = _playbackState.value.copy(
                    isPlaying = isPlaying,
                    playbackError = if (isPlaying) null else _playbackState.value.playbackError
                )
                val current = _playbackState.value.currentItem
                val isAudioPlaying = isPlaying && current?.mediaType == MediaType.AUDIO
                if (isPlaying) {
                    requestManagedAudioFocus()
                    startProgressTicker()
                } else {
                    stopProgressTicker()
                    saveCurrentPosition()
                }
                runCatching { visualizerAnalyzer.onPlaybackStateChanged(isAudioPlaying, currentPositionMs()) }
                runCatching { KCPlayerWidgetProvider.refreshAllWidgets(context) }
                notifyPlaybackServiceUpdate()
            }

            override fun onBufferingChanged(isBuffering: Boolean) {
                if (isReleased) return
                _playbackState.value = _playbackState.value.copy(isBuffering = isBuffering)
            }

            override fun onTimeChanged(positionMs: Long, durationMs: Long) {
                if (isReleased) return
                val cur = _playbackState.value
                val curDur = if (durationMs > 0L) durationMs else cur.durationMs
                val nextPos = if (isUserScrubbing || isSeeking) cur.positionMs else positionMs
                if (curDur == cur.durationMs && kotlin.math.abs(nextPos - cur.positionMs) < 400L) return
                _playbackState.value = cur.copy(
                    positionMs = nextPos,
                    durationMs = curDur
                )
            }

            override fun onVideoSizeChanged(width: Int, height: Int) {
                if (isReleased) return
                _playbackState.value = _playbackState.value.copy(
                    videoWidth = width,
                    videoHeight = height
                )
            }

            override fun onTracksChanged(
                audioTracks: List<AudioTrackInfo>,
                subtitleTracks: List<SubtitleTrackInfo>
            ) {
                if (isReleased) return
                val mergedSubs = buildList {
                    if (activeExternalCues.isNotEmpty() && activeExternalSubtitleName.isNotBlank()) {
                        add(
                            SubtitleTrackInfo(
                                id = "ext_sub_0",
                                name = activeExternalSubtitleName,
                                language = "External",
                                index = 0,
                                isSelected = isExternalSubtitleActive && _playbackState.value.subtitleConfig.isEnabled,
                                isExternal = true,
                                trackId = -100
                            )
                        )
                    }
                    val offset = size
                    subtitleTracks.forEachIndexed { idx, sub ->
                        add(
                            sub.copy(
                                index = idx + offset,
                                isSelected = !isExternalSubtitleActive && _playbackState.value.subtitleConfig.isEnabled && sub.isSelected
                            )
                        )
                    }
                }
                _playbackState.value = _playbackState.value.copy(
                    availableAudioTracks = audioTracks,
                    availableSubtitleTracks = mergedSubs
                )
                val hasActiveEmbeddedSub = subtitleTracks.any { it.isSelected }
                if (hasActiveEmbeddedSub && (!_playbackState.value.subtitleConfig.isEnabled || isExternalSubtitleActive)) {
                    libVlcController.disableEmbeddedSubtitles()
                }
            }

            override fun onChaptersChanged(chapters: List<com.kclab.kcplayer.VideoChapterItem>) {
                if (isReleased) return
                val currentMediaId = _playbackState.value.currentItem?.mediaId ?: ""
                _playbackState.value = _playbackState.value.copy(
                    embeddedChapters = chapters.map { it.copy(videoId = currentMediaId, isEmbedded = true) }
                )
            }

            override fun onEffectiveDecoderChanged(isHardware: Boolean) {
                if (isReleased) return
                val nextEngine = if (isHardware) ActivePlaybackEngine.HW else ActivePlaybackEngine.SW
                val cur = _playbackState.value
                if (cur.activeEngine != nextEngine || cur.isHardwareAccelerated != isHardware) {
                    _playbackState.value = cur.copy(
                        activeEngine = nextEngine,
                        isHardwareAccelerated = isHardware
                    )
                }
            }

            override fun onEndReached() {
                if (isReleased) return
                stopProgressTicker()
                val finishedItem = _playbackState.value.currentItem
                if (finishedItem != null) {
                    onTrackCompleted?.invoke(finishedItem)
                }
                if (shouldStopAtEndOfCurrentFile?.invoke() == true) {
                    _playbackState.value = _playbackState.value.copy(isPlaying = false, isBuffering = false)
                    notifyPlaybackServiceUpdate()
                    return
                }
                when (_playbackState.value.repeatMode) {
                    PlaybackRepeatMode.ONE -> {
                        if (finishedItem != null) {
                            startPlaybackInternal(
                                item = finishedItem,
                                startPositionMs = 0L,
                                autoPlay = true,
                                decodeStrategy = resolveDecodeStrategy(_playbackState.value.engineMode)
                            )
                        }
                    }
                    else -> {
                        if (_playbackState.value.hasNext || _playbackState.value.repeatMode == PlaybackRepeatMode.ALL) {
                            playNext()
                        } else {
                            _playbackState.value = _playbackState.value.copy(isPlaying = false, isBuffering = false)
                            notifyPlaybackServiceUpdate()
                        }
                    }
                }
            }

            override fun onError(userMessage: String) {
                if (isReleased) return
                val failedItem = _playbackState.value.currentItem
                val resumePos = currentPositionMs()
                val currentStrategy = resolveDecodeStrategy(_playbackState.value.engineMode)
                // Automatic fallback from Hardware to Software decoding when HW fails
                if (failedItem != null &&
                    !hasFallenBackToSwForCurrentItem &&
                    currentStrategy != KCPlaybackEngineController.DecodeStrategy.SOFTWARE
                ) {
                    hasFallenBackToSwForCurrentItem = true
                    AppLogger.log("WARN", "PlaybackEngine", "Hardware decoding failed at ${resumePos}ms; falling back to Software decoding")
                    val started = startPlaybackInternal(
                        item = failedItem,
                        startPositionMs = resumePos,
                        autoPlay = true,
                        decodeStrategy = KCPlaybackEngineController.DecodeStrategy.SOFTWARE
                    )
                    if (started) return
                }
                _playbackState.value = _playbackState.value.copy(
                    isPlaying = false,
                    isBuffering = false,
                    playbackError = userMessage
                )
                notifyPlaybackServiceUpdate()
            }
        }
        // Pre-warm native LibVLC asynchronously on its background worker so the first single-tap video plays instantly
        libVlcController.preWarm()
    }

    private fun restoreUnduckedVolume() {
        val vol = _playbackState.value.volume.coerceIn(0f, 1f)
        libVlcController.setVolume(vol)
    }

    private fun requestManagedAudioFocus() {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                val req = android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setWillPauseWhenDucked(audioFocusBehaviorPref == AudioFocusBehavior.PAUSE)
                    .setOnAudioFocusChangeListener(audioFocusChangeListener)
                    .build()
                audioFocusRequestObj = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    audioFocusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
            }
        }
    }

    private fun abandonManagedAudioFocus() {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                (audioFocusRequestObj as? android.media.AudioFocusRequest)?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(audioFocusChangeListener)
            }
        }
    }

    fun attachVideoLayout(layout: VLCVideoLayout, useTextureView: Boolean = true) {
        activeVideoLayoutRef = WeakReference(layout)
        val enableEmbeddedSubs = _playbackState.value.subtitleConfig.isEnabled && !isExternalSubtitleActive
        libVlcController.attachVideoLayout(
            layout = layout,
            enableEmbeddedSubtitles = enableEmbeddedSubs,
            useTextureView = useTextureView
        )
    }

    fun detachVideoLayout(layout: VLCVideoLayout) {
        if (activeVideoLayoutRef?.get() === layout) {
            activeVideoLayoutRef = null
        }
        libVlcController.detachVideoLayout(layout)
    }

    fun detachVideoOutput() {
        activeVideoLayoutRef = null
        libVlcController.detachVideoOutput()
    }

    fun findAttachedTextureView(): TextureView? = libVlcController.findAttachedTextureView()

    private fun resolveDecodeStrategy(mode: PlaybackEngineMode): KCPlaybackEngineController.DecodeStrategy {
        return when (mode) {
            PlaybackEngineMode.AUTO -> KCPlaybackEngineController.DecodeStrategy.AUTO
            PlaybackEngineMode.HW -> KCPlaybackEngineController.DecodeStrategy.HARDWARE
            PlaybackEngineMode.SW, PlaybackEngineMode.SW_PRO -> KCPlaybackEngineController.DecodeStrategy.SOFTWARE
        }
    }

    private fun startPlaybackInternal(
        item: QueueItem,
        startPositionMs: Long,
        autoPlay: Boolean,
        decodeStrategy: KCPlaybackEngineController.DecodeStrategy
    ): Boolean {
        if (isReleased) return false
        val videoUri = Uri.parse(item.uri)
        runCatching {
            if (videoUri.scheme == "content") {
                context.contentResolver.takePersistableUriPermission(
                    videoUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }

        val cloudHeaders = com.kclab.kcplayer.util.CloudAndBackupManager.resolveHeadersForUrl(context, item.uri)
        val mergedHeaders = LinkedHashMap<String, String>(customHttpHeaders).apply { putAll(cloudHeaders) }
        val isVideoItem = item.mediaType == MediaType.VIDEO
        val enableEmbeddedSubs = isVideoItem && _playbackState.value.subtitleConfig.isEnabled && !isExternalSubtitleActive

        // Sync DSP config BEFORE play() so LibVLC media options include :audio-filter / :stereo-mode / :no-audio-time-stretch
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = false)

        val started = libVlcController.play(
            uriString = item.uri,
            startPositionMs = startPositionMs,
            decodeStrategy = decodeStrategy,
            autoPlay = autoPlay,
            videoLayout = if (isVideoItem) activeVideoLayoutRef?.get() else null,
            httpHeaders = mergedHeaders,
            enableEmbeddedSubtitles = enableEmbeddedSubs,
            isVideo = isVideoItem,
            accelerateSmoothVideo = _playbackState.value.accelerateSmoothVideo
        )

        if (!started) {
            _playbackState.value = _playbackState.value.copy(
                isPlaying = false,
                isBuffering = false,
                playbackError = "Unable to open this media file. Please verify the file or format."
            )
            return false
        }

        libVlcController.setVolume(_playbackState.value.volume)
        libVlcController.setVolumeBoost(_playbackState.value.volumeBoost)
        libVlcController.setAudioDelayMs(_playbackState.value.audioSyncOffsetMs.toLong())
        if (isVideoItem) {
            libVlcController.setSpuDelayMs(_playbackState.value.subtitleConfig.delayMs)
        }
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = false)
        applyEffectivePlaybackParameters()
        if (isVideoItem) {
            libVlcController.applyAspectRatio(_playbackState.value.aspectRatioMode)
        }
        if (autoPlay) {
            requestManagedAudioFocus()
        }

        val isHw = decodeStrategy != KCPlaybackEngineController.DecodeStrategy.SOFTWARE
        playerRevision++
        _playbackState.value = _playbackState.value.copy(
            currentItem = item,
            activeEngine = if (isHw) ActivePlaybackEngine.HW else ActivePlaybackEngine.SW,
            isHardwareAccelerated = isHw,
            isPlaying = autoPlay,
            isBuffering = true,
            positionMs = startPositionMs.coerceAtLeast(0L),
            durationMs = item.durationMs.coerceAtLeast(0L),
            playbackError = null,
            abRepeatStartMs = null,
            abRepeatEndMs = null,
            embeddedChapters = emptyList(),
            playerRevision = playerRevision
        )
        startProgressTicker()
        startForegroundPlaybackServiceIfNeeded()
        runCatching { KCPlayerWidgetProvider.refreshAllWidgets(context) }
        if (item.mediaType == MediaType.AUDIO && autoPlay) {
            runCatching { visualizerAnalyzer.onPlaybackStateChanged(true, startPositionMs) }
        }
        return true
    }

    private fun startForegroundPlaybackServiceIfNeeded() {
        pendingStopServiceJob?.cancel()
        pendingStopServiceJob = null
        if (KCPlaybackService.isRunning) {
            KCPlaybackService.requestRefresh()
            return
        }
        runCatching {
            val serviceIntent = Intent(context, KCPlaybackService::class.java)
            ContextCompat.startForegroundService(context, serviceIntent)
        }.onFailure {
            runCatching { context.startService(Intent(context, KCPlaybackService::class.java)) }
        }
    }

    private fun notifyPlaybackServiceUpdate() {
        if (KCPlaybackService.isRunning) {
            KCPlaybackService.requestRefresh()
        } else if (_playbackState.value.currentItem != null && _playbackState.value.isPlaying) {
            startForegroundPlaybackServiceIfNeeded()
        }
    }

    fun getParsedSubtitleCues(): List<ParsedSubtitleCue> {
        return if (activeExternalCues.isNotEmpty()) activeExternalCues else capturedEmbeddedCues.toList()
    }

    fun setBackgroundVideoEnabled(enabled: Boolean) {
        isBackgroundVideoEnabled = enabled
    }

    fun setTemporarySpeed(tempSpeed: Float) {
        if (speedBeforeTemp == null) {
            speedBeforeTemp = _playbackState.value.playbackSpeed
        }
        libVlcController.setRate(tempSpeed)
        _playbackState.value = _playbackState.value.copy(
            playbackSpeed = tempSpeed,
            isTemporarySpeedActive = true
        )
    }

    fun restoreTemporarySpeed() {
        speedBeforeTemp?.let { original ->
            _playbackState.value = _playbackState.value.copy(
                playbackSpeed = original,
                isTemporarySpeedActive = false
            )
            applyEffectivePlaybackParameters()
        }
        speedBeforeTemp = null
    }

    fun stop() {
        if (isReleased) return
        stopProgressTicker()
        runCatching { libVlcController.stop() }
        abandonManagedAudioFocus()
        _playbackState.value = _playbackState.value.copy(
            currentItem = null,
            isPlaying = false,
            isBuffering = false,
            positionMs = 0L,
            durationMs = 0L,
            bufferedPositionMs = 0L,
            abRepeatStartMs = null,
            abRepeatEndMs = null,
            embeddedChapters = emptyList()
        )
        runCatching { visualizerAnalyzer.onPlaybackStateChanged(false, 0L) }
        // Run widget broadcast & service teardown asynchronously so Back navigation never stalls,
        // and guard stopService so a rapid restart never gets killed by a stale stop() coroutine.
        pendingStopServiceJob?.cancel()
        pendingStopServiceJob = scope.launch(Dispatchers.IO) {
            runCatching { KCPlayerWidgetProvider.refreshAllWidgets(context) }
            if (_playbackState.value.currentItem == null) {
                runCatching { context.stopService(Intent(context, KCPlaybackService::class.java)) }
            }
        }
    }

    fun stopVideoPlayback(skipPositionSave: Boolean = false) {
        if (isReleased) return
        if (!skipPositionSave) {
            runCatching { saveCurrentPosition() }
        }
        val current = _playbackState.value.currentItem
        if (current == null || current.mediaType == MediaType.VIDEO) {
            stop()
        }
    }

    fun detachAllVideoOutputs() {
        activeVideoLayoutRef = null
        runCatching { libVlcController.detachVideoOutput() }
    }

    fun initAudioEffects(audioSessionId: Int) {
        if (isReleased) return
        _playbackState.value = _playbackState.value.copy(audioSessionId = audioSessionId)
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = false)
    }

    private fun buildAudioDspConfig(st: PlaybackState = _playbackState.value): AudioDspConfig {
        return AudioDspConfig(
            equalizerEnabled = st.equalizerEnabled,
            bandLevels = st.bandLevels,
            bassBoostStrength = st.bassBoostStrength,
            virtualizerStrength = st.virtualizerStrength,
            surround3DEnabled = st.surround3DEnabled,
            surround3DStrength = st.surround3DStrength,
            slowReverbEnabled = st.slowReverbEnabled,
            reverbWetMix = st.reverbWetMix,
            voiceChangerPreset = st.voiceChangerPreset,
            headphoneChannelEffect = st.headphoneChannelEffect,
            karaokeEnabled = st.karaokeEnabled,
            karaokeStrength = st.karaokeStrength,
            channelBalance = st.channelBalance,
            stereoWidening = st.stereoWidening,
            downmixToMono = st.downmixToMono,
            loudnessNormalizationEnabled = st.loudnessNormalizationEnabled,
            audioPassthroughEnabled = st.audioPassthroughEnabled,
            volumeBoost = st.volumeBoost,
            dynamicAutoPanPhase = dynamicAutoPanPhase
        )
    }

    private fun syncAllDspToEngine(reloadAudioFiltersIfNeeded: Boolean = true) {
        if (isReleased) return
        val st = _playbackState.value
        val cfg = buildAudioDspConfig(st)
        audioDspEngine.applyAndroidAudioEffects(st.audioSessionId, cfg)
        libVlcController.applyDspConfig(cfg, allowSmoothReload = reloadAudioFiltersIfNeeded)
    }

    private fun updateAutoPan8DLoop(effect: HeadphoneChannelEffect) {
        autoPan8DJob?.cancel()
        autoPan8DJob = null
        if (effect != HeadphoneChannelEffect.AUTO_PAN_8D || isReleased) {
            dynamicAutoPanPhase = 0f
            return
        }
        autoPan8DJob = scope.launch {
            var angleRad = 0.0
            while (!isReleased && _playbackState.value.headphoneChannelEffect == HeadphoneChannelEffect.AUTO_PAN_8D) {
                if (_playbackState.value.isPlaying) {
                    angleRad = (angleRad + 0.22) % (Math.PI * 2.0)
                    dynamicAutoPanPhase = kotlin.math.sin(angleRad).toFloat()
                    val st = _playbackState.value
                    audioDspEngine.applyAndroidAudioEffects(st.audioSessionId, buildAudioDspConfig(st))
                }
                delay(180L)
            }
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        _playbackState.value = _playbackState.value.copy(equalizerEnabled = enabled)
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = false)
    }

    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _playbackState.value = _playbackState.value.copy(bassBoostStrength = clamped)
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = false)
    }

    fun setVirtualizer(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _playbackState.value = _playbackState.value.copy(virtualizerStrength = clamped)
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = false)
    }

    fun setEqualizerBandLevel(band: Int, levelMb: Int) {
        val clamped = levelMb.coerceIn(-1500, 1500)
        val updated = _playbackState.value.bandLevels.toMutableMap()
        updated[band] = clamped
        _playbackState.value = _playbackState.value.copy(
            bandLevels = updated,
            equalizerPreset = "Custom"
        )
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = false)
    }

    fun setEqualizerBandsAndPreset(presetName: String, bands: Map<Int, Int>) {
        _playbackState.value = _playbackState.value.copy(
            equalizerPreset = EqualizerPresetCatalog.normalizePresetName(presetName),
            bandLevels = bands,
            equalizerEnabled = true
        )
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = false)
    }

    fun setEqualizerPreset(presetName: String) {
        val normalized = EqualizerPresetCatalog.normalizePresetName(presetName)
        val presetBands = EqualizerPresetCatalog.bandsForPreset(normalized)
        setEqualizerBandsAndPreset(normalized, presetBands)
    }

    fun setChannelBalance(balance: Float) {
        val clamped = balance.coerceIn(-1f, 1f)
        _playbackState.value = _playbackState.value.copy(channelBalance = clamped)
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = true)
    }

    fun setDownmixToMono(enabled: Boolean) {
        _playbackState.value = _playbackState.value.copy(downmixToMono = enabled)
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = true)
    }

    fun setStereoWidening(amount: Float) {
        val clamped = amount.coerceIn(0f, 1f)
        _playbackState.value = _playbackState.value.copy(
            stereoWidening = clamped,
            virtualizerStrength = (clamped * 1000f).toInt().coerceIn(0, 1000)
        )
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = true)
    }

    private fun applyEffectivePlaybackParameters() {
        val st = _playbackState.value
        if (st.isTemporarySpeedActive) return
        var speed = st.playbackSpeed
        if (st.slowReverbEnabled) {
            speed *= 0.86f
        }
        if (st.voiceChangerPreset != VoiceChangerPreset.NORMAL) {
            speed *= st.voiceChangerPreset.speedFactor
        }
        if (dialogueSyncFastActive && st.subtitleConfig.dialogueSyncEnabled && st.currentItem?.mediaType == MediaType.VIDEO) {
            speed *= 1.35f
        }
        val finalSpeed = speed.coerceIn(0.25f, 4.0f)
        libVlcController.setRate(finalSpeed)
    }

    fun setSurround3D(enabled: Boolean, strength: Float = _playbackState.value.surround3DStrength) {
        val clamped = strength.coerceIn(0f, 1f)
        val nextVirt = if (enabled) {
            (clamped * 900f).toInt().coerceIn(0, 1000)
        } else if (_playbackState.value.stereoWidening <= 0.01f) {
            0
        } else {
            _playbackState.value.virtualizerStrength
        }
        _playbackState.value = _playbackState.value.copy(
            surround3DEnabled = enabled,
            surround3DStrength = clamped,
            virtualizerStrength = nextVirt
        )
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = true)
    }

    fun setSlowReverb(enabled: Boolean, wetMix: Float = _playbackState.value.reverbWetMix) {
        val clamped = wetMix.coerceIn(0.05f, 0.85f)
        _playbackState.value = _playbackState.value.copy(
            slowReverbEnabled = enabled,
            reverbWetMix = clamped
        )
        applyEffectivePlaybackParameters()
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = true)
    }

    fun setVoiceChangerPreset(preset: VoiceChangerPreset) {
        _playbackState.value = _playbackState.value.copy(voiceChangerPreset = preset)
        applyEffectivePlaybackParameters()
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = true)
    }

    fun setHeadphoneChannelEffect(effect: HeadphoneChannelEffect) {
        _playbackState.value = _playbackState.value.copy(headphoneChannelEffect = effect)
        updateAutoPan8DLoop(effect)
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = true)
    }

    fun setKaraokeMode(enabled: Boolean, strength: Float = _playbackState.value.karaokeStrength) {
        val clamped = strength.coerceIn(0f, 1f)
        _playbackState.value = _playbackState.value.copy(
            karaokeEnabled = enabled,
            karaokeStrength = clamped
        )
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = false)
    }

    fun resetAllMusicDspEffects() {
        autoPan8DJob?.cancel()
        autoPan8DJob = null
        dynamicAutoPanPhase = 0f
        libVlcController.setVolumeBoost(1.0f)
        libVlcController.setAudioDelayMs(0L)
        _playbackState.value = _playbackState.value.copy(
            equalizerEnabled = false,
            equalizerPreset = "Flat",
            bandLevels = EqualizerPresetCatalog.bandsForPreset("Flat"),
            surround3DEnabled = false,
            slowReverbEnabled = false,
            voiceChangerPreset = VoiceChangerPreset.NORMAL,
            headphoneChannelEffect = HeadphoneChannelEffect.NORMAL,
            karaokeEnabled = false,
            channelBalance = 0f,
            stereoWidening = 0f,
            downmixToMono = false,
            bassBoostStrength = 0,
            virtualizerStrength = 0,
            volumeBoost = 1.0f,
            loudnessNormalizationEnabled = false,
            audioPassthroughEnabled = false,
            audioSyncOffsetMs = 0
        )
        applyEffectivePlaybackParameters()
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = true)
    }

    fun setAudioPassthrough(enabled: Boolean) {
        _playbackState.value = _playbackState.value.copy(audioPassthroughEnabled = enabled)
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = true)
    }

    fun setLoudnessNormalization(enabled: Boolean) {
        _playbackState.value = _playbackState.value.copy(loudnessNormalizationEnabled = enabled)
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = true)
    }

    fun setAudioSyncOffsetMs(offsetMs: Int) {
        val clamped = offsetMs.coerceIn(-5000, 5000)
        libVlcController.setAudioDelayMs(clamped.toLong())
        _playbackState.value = _playbackState.value.copy(audioSyncOffsetMs = clamped)
    }

    fun setPreferredAudioRoute(route: AudioOutputRoute, exclusive: Boolean = _playbackState.value.exclusiveAudioOutput) {
        _playbackState.value = _playbackState.value.copy(
            preferredAudioRoute = route,
            exclusiveAudioOutput = exclusive
        )
    }

    fun currentPositionMs(): Long {
        if (libVlcController.isLoaded) {
            return libVlcController.currentPositionMs().coerceAtLeast(0L)
        }
        return _playbackState.value.positionMs.coerceAtLeast(0L)
    }

    private fun effectiveDurationActive(): Long {
        if (libVlcController.isLoaded) {
            val dur = libVlcController.durationMs()
            if (dur > 0L) return dur
        }
        return _playbackState.value.currentItem?.durationMs?.coerceAtLeast(0L)
            ?: _playbackState.value.durationMs.coerceAtLeast(0L)
    }

    fun setQueue(
        queue: List<QueueItem>,
        startIndex: Int = 0,
        autoPlay: Boolean = true,
        sourceType: QueueSourceType = QueueSourceType.ALL,
        sourceLabel: String = sourceType.label
    ) {
        if (queue.isEmpty()) {
            activeQueue = emptyList()
            currentQueueIndex = -1
            _playbackState.value = _playbackState.value.copy(
                activeQueue = emptyList(),
                queueSourceType = sourceType,
                queueSourceLabel = sourceLabel
            )
            updateQueueNavigationState()
            return
        }
        activeQueue = queue
        currentQueueIndex = startIndex.coerceIn(0, queue.size - 1)
        _playbackState.value = _playbackState.value.copy(
            activeQueue = queue,
            queueSourceType = sourceType,
            queueSourceLabel = sourceLabel
        )
        updateQueueNavigationState()
        playItem(activeQueue[currentQueueIndex], autoPlay = autoPlay)
    }

    fun getActiveQueue(): List<QueueItem> = activeQueue

    fun switchCurrentVideoToAudioMode(): Boolean {
        if (isReleased) return false
        val current = _playbackState.value.currentItem ?: return false
        val existingSafeThumb = existingImageUriOrEmpty(current.artworkUri, current.uri)
            ?: findCachedThumbUriIfPresent(current.mediaId.ifBlank { current.id })
            ?: ""
        val convertedCurrent = current.copy(
            id = if (current.id.startsWith("audio_vid_")) current.id else "audio_vid_${current.mediaId}",
            mediaType = MediaType.AUDIO,
            artworkUri = existingSafeThumb
        )
        if (!libVlcController.isPlaying()) {
            libVlcController.resume()
        }
        activeQueue = activeQueue.map { q ->
            if (q.mediaId == current.mediaId || q.id == current.id) convertedCurrent else q
        }
        _playbackState.value = _playbackState.value.copy(
            currentItem = convertedCurrent,
            activeQueue = activeQueue,
            isPlaying = true
        )
        runCatching { visualizerAnalyzer.onPlaybackStateChanged(true, currentPositionMs()) }
        scope.launch(Dispatchers.IO) {
            val extracted = extractAndCacheArtworkInternal(
                uriString = current.uri,
                mediaId = current.mediaId.ifBlank { current.id },
                existingArtworkUri = existingSafeThumb,
                forceVideoFrame = true
            )
            if (extracted != null && !isReleased) {
                val (artUriStr, artBytes) = extracted
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    applyExtractedArtworkToActiveItem(convertedCurrent, artUriStr, artBytes)
                }
            }
        }
        startForegroundPlaybackServiceIfNeeded()
        notifyPlaybackServiceUpdate()
        runCatching { KCPlayerWidgetProvider.refreshAllWidgets(context) }
        return true
    }

    fun switchCurrentAudioToVideoMode(): Boolean {
        val current = _playbackState.value.currentItem ?: return false
        val restoredId = if (current.id.startsWith("audio_vid_")) {
            current.id.removePrefix("audio_vid_")
        } else {
            current.id
        }
        val convertedCurrent = current.copy(
            id = restoredId,
            mediaType = MediaType.VIDEO
        )
        if (!libVlcController.isPlaying()) {
            libVlcController.resume()
        }
        activeQueue = activeQueue.map { q ->
            if (q.mediaId == current.mediaId || q.id == current.id) convertedCurrent else q
        }
        _playbackState.value = _playbackState.value.copy(
            currentItem = convertedCurrent,
            activeQueue = activeQueue,
            isPlaying = true
        )
        runCatching { visualizerAnalyzer.onPlaybackStateChanged(false, 0L) }
        runCatching { KCPlayerWidgetProvider.refreshAllWidgets(context) }
        notifyPlaybackServiceUpdate()
        return true
    }

    fun playItem(item: QueueItem, autoPlay: Boolean = true, startPositionMs: Long = 0L) {
        val existingIdx = activeQueue.indexOfFirst { it.mediaId == item.mediaId || it.id == item.id }
        if (existingIdx != -1) {
            currentQueueIndex = existingIdx
        } else {
            activeQueue = listOf(item) + activeQueue
            currentQueueIndex = 0
        }
        updateQueueNavigationState()

        hasFallenBackToSwForCurrentItem = false
        val previousMediaId = _playbackState.value.currentItem?.mediaId
        if (previousMediaId != null && previousMediaId != item.mediaId) {
            activeExternalCues = emptyList()
            activeExternalSubtitleName = ""
            isExternalSubtitleActive = false
            _playbackState.value = _playbackState.value.copy(
                playbackError = null,
                currentSubtitleText = "",
                embeddedChapters = emptyList(),
                subtitleConfig = _playbackState.value.subtitleConfig.copy(customSubtitleUri = null)
            )
        } else {
            _playbackState.value = _playbackState.value.copy(
                playbackError = null,
                embeddedChapters = emptyList()
            )
        }

        loadSidecarChaptersAsync(item)

        val itemKey = item.mediaId.ifBlank { item.id }
        val safeImageArtUri = existingImageUriOrEmpty(item.artworkUri, item.uri)
            ?: cachedArtworkUriStr.takeIf { cachedArtworkKey == itemKey && it.isNotBlank() }
            ?: ""
        val initialArtworkBytes: ByteArray? = if (cachedArtworkKey == itemKey) cachedArtworkBytes else null
        if (cachedArtworkKey != itemKey) {
            cachedArtworkKey = ""
            cachedArtworkUriStr = ""
            cachedArtworkBytes = null
        }

        val decodeStrategy = if (item.mediaType == MediaType.VIDEO) {
            resolveDecodeStrategy(_playbackState.value.engineMode)
        } else {
            KCPlaybackEngineController.DecodeStrategy.AUTO
        }

        startPlaybackInternal(
            item = item,
            startPositionMs = startPositionMs,
            autoPlay = autoPlay,
            decodeStrategy = decodeStrategy
        )

        val isMusic = item.mediaType == MediaType.AUDIO
        val isLocalArtworkEligible = !item.uri.startsWith("http://", ignoreCase = true) &&
            !item.uri.startsWith("https://", ignoreCase = true) &&
            !item.uri.startsWith("rtsp://", ignoreCase = true)
        val isVideoAsAudioItem = item.id.startsWith("audio_vid_") ||
            (isMusic && existingImageUriOrEmpty(item.artworkUri, item.uri).isNullOrBlank())
        if (isMusic && initialArtworkBytes == null && isLocalArtworkEligible) {
            scope.launch(Dispatchers.IO) {
                try {
                    val extracted = extractAndCacheArtworkInternal(
                        uriString = item.uri,
                        mediaId = itemKey,
                        existingArtworkUri = safeImageArtUri,
                        forceVideoFrame = isVideoAsAudioItem
                    )
                    if (extracted != null && !isReleased) {
                        val (artUriStr, artBytes) = extracted
                        kotlinx.coroutines.withContext(Dispatchers.Main) {
                            applyExtractedArtworkToActiveItem(item, artUriStr, artBytes)
                        }
                    }
                } catch (_: Exception) {}
            }
        }
    }

    fun getNotificationArtworkBitmap(): Bitmap? {
        val current = _playbackState.value.currentItem ?: return null
        val key = current.mediaId.ifBlank { current.id }
        val bytes = if (cachedArtworkKey == key) cachedArtworkBytes else null
        val resolvedBytes = bytes ?: (existingImageUriOrEmpty(current.artworkUri, current.uri)
            ?: findCachedThumbUriIfPresent(key))?.let { loadBytesIfLocalImageUri(it) }
        return if (resolvedBytes != null && resolvedBytes.isNotEmpty()) {
            runCatching { BitmapFactory.decodeByteArray(resolvedBytes, 0, resolvedBytes.size) }.getOrNull()
        } else {
            null
        }
    }

    fun prepareVideoAudioThumbnailUri(
        uriString: String,
        mediaId: String,
        existingArtworkUri: String = ""
    ): String {
        val cleanExisting = existingImageUriOrEmpty(existingArtworkUri, uriString)
        if (!cleanExisting.isNullOrBlank()) {
            val bytes = loadBytesIfLocalImageUri(cleanExisting)
            if (bytes != null) {
                cachedArtworkKey = mediaId.ifBlank { uriString }
                cachedArtworkUriStr = cleanExisting
                cachedArtworkBytes = bytes
                return cleanExisting
            }
        }
        val extracted = extractAndCacheArtworkInternal(
            uriString = uriString,
            mediaId = mediaId,
            existingArtworkUri = "",
            forceVideoFrame = true
        )
        if (extracted != null) {
            cachedArtworkKey = mediaId.ifBlank { uriString }
            cachedArtworkUriStr = extracted.first
            cachedArtworkBytes = extracted.second
            return extracted.first
        }
        return ""
    }

    private fun existingImageUriOrEmpty(artworkUri: String?, mediaUri: String?): String? {
        val art = artworkUri?.trim().orEmpty()
        if (art.isBlank()) return null
        if (!mediaUri.isNullOrBlank() && art == mediaUri) return null
        val lower = art.lowercase()
        val videoExts = listOf(".mp4", ".mkv", ".avi", ".mov", ".webm", ".3gp", ".flv", ".ts", ".m4v", ".vob", ".rmvb")
        if (videoExts.any { lower.endsWith(it) } || lower.contains("/video/media/")) return null
        return art
    }

    private fun thumbCacheFileForId(mediaId: String): java.io.File {
        val thumbsDir = java.io.File(context.cacheDir, "thumbs")
        if (!thumbsDir.exists()) thumbsDir.mkdirs()
        val safeId = mediaId.ifBlank { "media" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return java.io.File(thumbsDir, "thumb_$safeId.jpg")
    }

    private fun findCachedThumbUriIfPresent(mediaId: String): String? {
        return runCatching {
            val f = thumbCacheFileForId(mediaId)
            if (f.exists() && f.length() > 0L) Uri.fromFile(f).toString() else null
        }.getOrNull()
    }

    private fun loadBytesIfLocalImageUri(uriStr: String): ByteArray? {
        return runCatching {
            val parsed = Uri.parse(uriStr)
            when (parsed.scheme?.lowercase()) {
                "file" -> {
                    val f = java.io.File(parsed.path ?: return null)
                    if (f.exists() && f.length() in 1L..524_288L) f.readBytes()
                    else if (f.exists() && f.length() > 524_288L) compressFileToNotificationJpeg(f)
                    else null
                }
                "content" -> {
                    context.contentResolver.openInputStream(parsed)?.use { inp ->
                        val raw = inp.readBytes()
                        if (raw.size <= 524_288) raw else scaleJpegBytesForNotification(raw)
                    }
                }
                else -> {
                    val f = java.io.File(uriStr)
                    if (f.exists() && f.length() > 0L) compressFileToNotificationJpeg(f) else null
                }
            }
        }.getOrNull()
    }

    private fun calculateNotificationSampleSize(srcW: Int, srcH: Int, maxSide: Int): Int {
        var sample = 1
        while ((srcW / (sample * 2)) >= maxSide || (srcH / (sample * 2)) >= maxSide) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    private fun compressFileToNotificationJpeg(file: java.io.File): ByteArray? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateNotificationSampleSize(bounds.outWidth, bounds.outHeight, 512)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            try {
                scaleAndCompressBitmap(bmp)
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }.getOrNull()
    }

    private fun scaleJpegBytesForNotification(raw: ByteArray): ByteArray? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateNotificationSampleSize(bounds.outWidth, bounds.outHeight, 512)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size, opts) ?: return raw
            try {
                scaleAndCompressBitmap(bmp)
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }.getOrNull()
    }

    private fun scaleAndCompressBitmap(bmp: Bitmap): ByteArray {
        val maxSide = 512
        val scaled = if (bmp.width > maxSide || bmp.height > maxSide) {
            val ratio = minOf(maxSide.toFloat() / bmp.width.coerceAtLeast(1), maxSide.toFloat() / bmp.height.coerceAtLeast(1))
            val w = (bmp.width * ratio).toInt().coerceAtLeast(1)
            val h = (bmp.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bmp, w, h, true)
        } else {
            bmp
        }
        val bos = java.io.ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 84, bos)
        if (scaled !== bmp && !scaled.isRecycled) scaled.recycle()
        return bos.toByteArray()
    }

    private fun extractAndCacheArtworkInternal(
        uriString: String,
        mediaId: String,
        existingArtworkUri: String,
        forceVideoFrame: Boolean
    ): Pair<String, ByteArray>? {
        if (uriString.isBlank() || uriString.startsWith("http", ignoreCase = true) || uriString.startsWith("rtsp://", ignoreCase = true)) {
            return null
        }
        val key = mediaId.ifBlank { uriString }
        val cacheFile = thumbCacheFileForId(key)
        if (cacheFile.exists() && cacheFile.length() > 0L) {
            val bytes = runCatching { cacheFile.readBytes() }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                return Uri.fromFile(cacheFile).toString() to bytes
            }
        }
        if (!forceVideoFrame && existingArtworkUri.isNotBlank()) {
            val existingBytes = loadBytesIfLocalImageUri(existingArtworkUri)
            if (existingBytes != null && existingBytes.isNotEmpty()) {
                return existingArtworkUri to existingBytes
            }
        }

        val retriever = android.media.MediaMetadataRetriever()
        return try {
            val parsedUri = Uri.parse(uriString)
            if (parsedUri.scheme == "content" || parsedUri.scheme == "android.resource") {
                retriever.setDataSource(context, parsedUri)
            } else {
                retriever.setDataSource(parsedUri.path ?: uriString)
            }
            val embedded = if (!forceVideoFrame) retriever.embeddedPicture else null
            val bytes: ByteArray? = if (embedded != null && embedded.isNotEmpty()) {
                scaleJpegBytesForNotification(embedded) ?: embedded
            } else {
                val frame = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        retriever.getScaledFrameAtTime(
                            1_000_000L,
                            android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            320,
                            180
                        ) ?: retriever.getScaledFrameAtTime(
                            0L,
                            android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            320,
                            180
                        )
                    } else {
                        retriever.getFrameAtTime(1_000_000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            ?: retriever.getFrameAtTime(0L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }
                }.getOrNull()
                if (frame != null) {
                    scaleAndCompressBitmap(frame).also { runCatching { frame.recycle() } }
                } else null
            }
            if (bytes != null && bytes.isNotEmpty()) {
                runCatching { cacheFile.writeBytes(bytes) }
                Uri.fromFile(cacheFile).toString() to bytes
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun applyExtractedArtworkToActiveItem(item: QueueItem, artUriStr: String, artBytes: ByteArray) {
        if (isReleased) return
        val key = item.mediaId.ifBlank { item.id }
        val active = _playbackState.value.currentItem ?: return
        if (active.id != item.id && active.mediaId != item.mediaId) return

        cachedArtworkKey = key
        cachedArtworkUriStr = artUriStr
        cachedArtworkBytes = artBytes
        updateCurrentItemArtwork(item, artUriStr)
        runCatching { KCPlayerWidgetProvider.refreshAllWidgets(context) }
        notifyPlaybackServiceUpdate()
    }

    private fun loadSidecarChaptersAsync(item: QueueItem) {
        scope.launch(Dispatchers.IO) {
            try {
                val parsedUri = Uri.parse(item.uri)
                val path = parsedUri.path ?: return@launch
                val mediaFile = java.io.File(path)
                val parent = mediaFile.parentFile ?: return@launch
                val chapFile = java.io.File(parent, "${mediaFile.nameWithoutExtension}.chapters.json")
                if (!chapFile.exists() || !chapFile.canRead()) return@launch
                val arr = org.json.JSONArray(chapFile.readText())
                val list = mutableListOf<com.kclab.kcplayer.VideoChapterItem>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val pos = obj.optLong("startTimeMs", obj.optLong("positionMs", -1L))
                    val title = obj.optString("title", "Chapter ${i + 1}")
                    if (pos >= 0L) {
                        list.add(
                            com.kclab.kcplayer.VideoChapterItem(
                                id = "sc_ch_${i}_$pos",
                                videoId = item.mediaId,
                                title = title.ifBlank { "Chapter ${i + 1}" },
                                positionMs = pos
                            )
                        )
                    }
                }
                if (list.isNotEmpty() && !isReleased) {
                    kotlinx.coroutines.withContext(Dispatchers.Main) {
                        val active = _playbackState.value.currentItem
                        if (active?.mediaId == item.mediaId || active?.id == item.id) {
                            val merged = (_playbackState.value.embeddedChapters + list)
                                .distinctBy { it.positionMs / 1000L }
                                .sortedBy { it.positionMs }
                            _playbackState.value = _playbackState.value.copy(embeddedChapters = merged)
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    fun updateCurrentItemArtwork(item: QueueItem, newArtworkUri: String) {
        if (_playbackState.value.currentItem?.id == item.id || _playbackState.value.currentItem?.mediaId == item.mediaId) {
            val updated = _playbackState.value.currentItem?.copy(artworkUri = newArtworkUri) ?: item.copy(artworkUri = newArtworkUri)
            _playbackState.value = _playbackState.value.copy(
                currentItem = updated,
                activeQueue = activeQueue.map {
                    if (it.id == item.id || it.mediaId == item.mediaId) it.copy(artworkUri = newArtworkUri) else it
                }
            )
            activeQueue = _playbackState.value.activeQueue
        }
    }

    private fun updateQueueNavigationState() {
        val size = activeQueue.size
        val idx = currentQueueIndex
        val repeatMode = _playbackState.value.repeatMode
        val isShuffle = _playbackState.value.isShuffle

        val hasPrev = when {
            size <= 1 -> false
            isShuffle -> true
            repeatMode != PlaybackRepeatMode.OFF -> true
            else -> idx > 0
        }

        val hasNext = when {
            size <= 1 -> false
            isShuffle -> true
            repeatMode != PlaybackRepeatMode.OFF -> true
            else -> idx < size - 1
        }

        _playbackState.value = _playbackState.value.copy(
            hasPrevious = hasPrev,
            hasNext = hasNext,
            currentQueueIndex = idx,
            queueSize = size,
            activeQueue = activeQueue
        )
    }

    fun togglePlayPause() {
        if (isReleased) return
        if (!libVlcController.isLoaded) {
            val current = _playbackState.value.currentItem ?: return
            playItem(current, autoPlay = true, startPositionMs = _playbackState.value.positionMs)
            return
        }
        if (libVlcController.isPlaying()) {
            libVlcController.pause()
        } else {
            libVlcController.resume()
        }
    }

    fun play() {
        if (isReleased) return
        if (!libVlcController.isLoaded) {
            val current = _playbackState.value.currentItem ?: return
            playItem(current, autoPlay = true, startPositionMs = _playbackState.value.positionMs)
            return
        }
        libVlcController.resume()
    }

    fun pause() {
        if (isReleased) return
        libVlcController.pause()
    }

    fun setUserSeeking(seeking: Boolean) {
        isUserScrubbing = seeking
        if (!seeking) {
            isSeeking = false
        }
    }

    fun seekScrub(positionMs: Long) {
        if (isReleased) return
        val maxDur = effectiveDurationActive()
        val clamped = if (maxDur > 0L) positionMs.coerceIn(0L, maxDur) else positionMs.coerceAtLeast(0L)
        _playbackState.value = _playbackState.value.copy(positionMs = clamped)
        val now = System.currentTimeMillis()
        if (now - lastScrubSeekTime < 80L) return
        lastScrubSeekTime = now
        isSeeking = true
        libVlcController.seekTo(clamped)
    }

    fun seekExact(positionMs: Long) {
        if (isReleased) return
        val maxDur = effectiveDurationActive()
        val clamped = if (maxDur > 0L) positionMs.coerceIn(0L, maxDur) else positionMs.coerceAtLeast(0L)
        libVlcController.seekTo(clamped)
        _playbackState.value = _playbackState.value.copy(
            positionMs = clamped,
            playbackError = null
        )
        isSeeking = false
    }

    fun seekTo(positionMs: Long) {
        seekExact(positionMs)
    }

    fun seekForward(ms: Long = 10000L) {
        val current = currentPositionMs()
        seekTo(current + ms)
    }

    fun seekRewind(ms: Long = 10000L) {
        val current = currentPositionMs()
        seekTo((current - ms).coerceAtLeast(0L))
    }

    fun stepFrame(forward: Boolean) {
        if (isReleased || !libVlcController.isLoaded) return
        libVlcController.pause()
        val frameDurationMs = 33L
        val current = currentPositionMs()
        val maxDur = effectiveDurationActive()
        val target = if (forward) {
            if (maxDur > 0L) (current + frameDurationMs).coerceAtMost(maxDur) else current + frameDurationMs
        } else {
            (current - frameDurationMs).coerceAtLeast(0L)
        }
        libVlcController.seekTo(target)
        _playbackState.value = _playbackState.value.copy(positionMs = target, isPlaying = false)
    }

    fun rotateVideo90() {
        val current = _playbackState.value.videoEnhancer
        val next = (current.rotationDegrees + 90) % 360
        _playbackState.value = _playbackState.value.copy(
            videoEnhancer = current.copy(rotationDegrees = next)
        )
    }

    fun setVideoRotation(degrees: Int) {
        val norm = ((degrees % 360) + 360) % 360
        val current = _playbackState.value.videoEnhancer
        _playbackState.value = _playbackState.value.copy(
            videoEnhancer = current.copy(rotationDegrees = norm)
        )
    }

    fun applyTrackLanguagePreferences(audioLang: String, subtitleLang: String) {
        preferredAudioLanguagePref = audioLang
        preferredSubtitleLanguagePref = subtitleLang
        val subOff = subtitleLang.equals("Off", ignoreCase = true)
        if (subOff) {
            libVlcController.disableEmbeddedSubtitles()
            _playbackState.value = _playbackState.value.copy(
                subtitleConfig = _playbackState.value.subtitleConfig.copy(isEnabled = false),
                currentSubtitleText = ""
            )
        } else if (!subtitleLang.equals("Auto", ignoreCase = true)) {
            _playbackState.value = _playbackState.value.copy(
                subtitleConfig = _playbackState.value.subtitleConfig.copy(isEnabled = true)
            )
            val norm = subtitleLang.trim().lowercase()
            _playbackState.value.availableSubtitleTracks
                .firstOrNull { !it.isExternal && it.name.lowercase().contains(norm) }
                ?.let { libVlcController.selectSubtitleTrack(it.trackId) }
        }
        if (!audioLang.equals("Auto", ignoreCase = true) && audioLang.isNotBlank()) {
            val normAudio = audioLang.trim().lowercase()
            _playbackState.value.availableAudioTracks
                .firstOrNull { it.name.lowercase().contains(normAudio) }
                ?.let { libVlcController.selectAudioTrack(it.trackId) }
        }
    }

    fun setAutoPauseOnHeadphoneUnplug(enabled: Boolean) {
        autoPauseOnHeadphoneUnplugPref = enabled
    }

    fun setAudioFocusBehavior(behavior: AudioFocusBehavior) {
        audioFocusBehaviorPref = behavior
        isAudioDucked = false
        restoreUnduckedVolume()
        if (_playbackState.value.isPlaying) {
            requestManagedAudioFocus()
        }
    }

    fun setMaxVolumeBoostPercent(percent: Int) {
        val factor = (percent.coerceIn(100, 200) / 100f).coerceIn(1.0f, 2.0f)
        _playbackState.value = _playbackState.value.copy(maxVolumeBoostFactor = factor)
        if (_playbackState.value.volumeBoost > factor) {
            setVolumeBoost(factor)
        }
    }

    fun updateNetworkProConfig(headersRaw: String, proxyRaw: String) {
        proxyHostPort = proxyRaw.trim()
        val parsed = mutableMapOf<String, String>()
        headersRaw.lines().forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                val k = line.substring(0, idx).trim()
                val v = line.substring(idx + 1).trim()
                if (k.isNotBlank()) parsed[k] = v
            }
        }
        customHttpHeaders = parsed
    }

    fun playNext() {
        if (activeQueue.isEmpty()) return
        val repeatMode = _playbackState.value.repeatMode

        if (repeatMode == PlaybackRepeatMode.ONE) {
            seekTo(0L)
            play()
            return
        }

        if (_playbackState.value.isShuffle) {
            val candidates = activeQueue.indices.filter { it != currentQueueIndex }
            val nextIndex = if (candidates.isNotEmpty()) candidates.random() else currentQueueIndex
            currentQueueIndex = nextIndex
            updateQueueNavigationState()
            playItem(activeQueue[nextIndex])
            return
        }

        if (currentQueueIndex < activeQueue.size - 1) {
            currentQueueIndex++
            updateQueueNavigationState()
            playItem(activeQueue[currentQueueIndex])
        } else if (repeatMode == PlaybackRepeatMode.ALL) {
            currentQueueIndex = 0
            updateQueueNavigationState()
            playItem(activeQueue[0])
        }
    }

    fun playPrevious() {
        if (activeQueue.isEmpty()) return

        if (currentPositionMs() > 3000L) {
            seekTo(0L)
            return
        }

        val repeatMode = _playbackState.value.repeatMode
        if (repeatMode == PlaybackRepeatMode.ONE) {
            seekTo(0L)
            return
        }

        if (_playbackState.value.isShuffle) {
            val candidates = activeQueue.indices.filter { it != currentQueueIndex }
            val prevIndex = if (candidates.isNotEmpty()) candidates.random() else currentQueueIndex
            currentQueueIndex = prevIndex
            updateQueueNavigationState()
            playItem(activeQueue[prevIndex])
            return
        }

        if (currentQueueIndex > 0) {
            currentQueueIndex--
            updateQueueNavigationState()
            playItem(activeQueue[currentQueueIndex])
        } else if (repeatMode == PlaybackRepeatMode.ALL) {
            currentQueueIndex = activeQueue.size - 1
            updateQueueNavigationState()
            playItem(activeQueue[currentQueueIndex])
        } else {
            seekTo(0L)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        _playbackState.value = _playbackState.value.copy(playbackSpeed = clamped)
        applyEffectivePlaybackParameters()
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1.0f)
        libVlcController.setVolume(clamped)
        _playbackState.value = _playbackState.value.copy(volume = clamped)
    }

    fun setVolumeBoost(boost: Float) {
        val maxBoost = _playbackState.value.maxVolumeBoostFactor.coerceIn(1.0f, 2.0f)
        val clamped = boost.coerceIn(1.0f, maxBoost)
        libVlcController.setVolumeBoost(clamped)
        _playbackState.value = _playbackState.value.copy(volumeBoost = clamped)
        syncAllDspToEngine(reloadAudioFiltersIfNeeded = false)
    }

    fun setAspectRatio(mode: AspectRatioMode) {
        _playbackState.value = _playbackState.value.copy(aspectRatioMode = mode)
        libVlcController.applyAspectRatio(mode)
    }

    fun setEngineMode(mode: PlaybackEngineMode, reloadIfPlaying: Boolean = true) {
        val normalizedMode = if (mode == PlaybackEngineMode.SW_PRO) PlaybackEngineMode.SW else mode
        val mappedDecoder = when (normalizedMode) {
            PlaybackEngineMode.AUTO -> DecoderMode.AUTO
            PlaybackEngineMode.HW -> DecoderMode.HW
            PlaybackEngineMode.SW, PlaybackEngineMode.SW_PRO -> DecoderMode.SW
        }
        val currentItem = _playbackState.value.currentItem
        val savedPosition = currentPositionMs()
        val savedPlayWhenReady = libVlcController.isPlaying() || _playbackState.value.isPlaying
        val strategy = resolveDecodeStrategy(normalizedMode)
        val isHw = strategy != KCPlaybackEngineController.DecodeStrategy.SOFTWARE

        _playbackState.value = _playbackState.value.copy(
            engineMode = normalizedMode,
            activeEngine = if (isHw) ActivePlaybackEngine.HW else ActivePlaybackEngine.SW,
            decoderMode = mappedDecoder,
            isHardwareAccelerated = isHw,
            playbackError = null
        )

        if (reloadIfPlaying && currentItem != null && currentItem.mediaType == MediaType.VIDEO) {
            hasFallenBackToSwForCurrentItem = (strategy == KCPlaybackEngineController.DecodeStrategy.SOFTWARE)
            startPlaybackInternal(
                item = currentItem,
                startPositionMs = savedPosition.coerceAtLeast(0L),
                autoPlay = savedPlayWhenReady,
                decodeStrategy = strategy
            )
        }
    }

    fun setAccelerateSmoothVideo(enabled: Boolean, reloadIfPlaying: Boolean = true) {
        if (_playbackState.value.accelerateSmoothVideo == enabled && !reloadIfPlaying) return
        val currentItem = _playbackState.value.currentItem
        val savedPosition = currentPositionMs()
        val savedPlayWhenReady = libVlcController.isPlaying() || _playbackState.value.isPlaying
        libVlcController.setAccelerateSmoothVideo(enabled)
        _playbackState.value = _playbackState.value.copy(
            accelerateSmoothVideo = enabled,
            playbackError = null
        )
        if (reloadIfPlaying && currentItem != null && currentItem.mediaType == MediaType.VIDEO) {
            val strategy = resolveDecodeStrategy(_playbackState.value.engineMode)
            hasFallenBackToSwForCurrentItem = (strategy == KCPlaybackEngineController.DecodeStrategy.SOFTWARE)
            startPlaybackInternal(
                item = currentItem,
                startPositionMs = savedPosition.coerceAtLeast(0L),
                autoPlay = savedPlayWhenReady,
                decodeStrategy = strategy
            )
        }
    }

    fun clearPlaybackError() {
        _playbackState.value = _playbackState.value.copy(playbackError = null, isBuffering = false)
    }

    fun setDecoderMode(mode: DecoderMode, reloadIfPlaying: Boolean = true) {
        val targetEngine = when (mode) {
            DecoderMode.AUTO -> PlaybackEngineMode.AUTO
            DecoderMode.HW, DecoderMode.HARDWARE, DecoderMode.HW_PLUS -> PlaybackEngineMode.HW
            DecoderMode.SW, DecoderMode.SOFTWARE, DecoderMode.SW_PRO -> PlaybackEngineMode.SW
        }
        setEngineMode(targetEngine, reloadIfPlaying = reloadIfPlaying)
    }

    fun cycleDecoderMode(): DecoderMode {
        val nextEngine = when (_playbackState.value.engineMode) {
            PlaybackEngineMode.AUTO -> PlaybackEngineMode.HW
            PlaybackEngineMode.HW -> PlaybackEngineMode.SW
            PlaybackEngineMode.SW, PlaybackEngineMode.SW_PRO -> PlaybackEngineMode.AUTO
        }
        setEngineMode(nextEngine, reloadIfPlaying = true)
        return _playbackState.value.decoderMode
    }

    fun updateVideoEnhancer(config: VideoEnhancerConfig) {
        _playbackState.value = _playbackState.value.copy(videoEnhancer = config)
    }

    fun setVideoEnhancerEnabled(enabled: Boolean) {
        val updated = _playbackState.value.videoEnhancer.copy(isEnabled = enabled)
        _playbackState.value = _playbackState.value.copy(videoEnhancer = updated)
    }

    fun applyVideoEnhancerPreset(preset: VideoEnhancerPreset) {
        val current = _playbackState.value.videoEnhancer
        val updated = current.copy(
            isEnabled = true,
            preset = preset,
            brightness = preset.brightness,
            contrast = preset.contrast,
            saturation = preset.saturation,
            sharpness = preset.sharpness,
            warmth = preset.warmth
        )
        _playbackState.value = _playbackState.value.copy(videoEnhancer = updated)
    }

    fun toggleVideoMirror() {
        val current = _playbackState.value.videoEnhancer
        _playbackState.value = _playbackState.value.copy(
            videoEnhancer = current.copy(isMirrored = !current.isMirrored)
        )
    }

    fun setVideoZoom(zoom: Float) {
        val clamped = zoom.coerceIn(0.5f, 4.0f)
        val current = _playbackState.value.videoEnhancer
        _playbackState.value = _playbackState.value.copy(
            videoEnhancer = current.copy(
                zoomScale = clamped,
                panOffsetX = if (clamped <= 1.02f) 0f else current.panOffsetX,
                panOffsetY = if (clamped <= 1.02f) 0f else current.panOffsetY
            )
        )
    }

    fun setCustomVideoScale(scaleX: Float, scaleY: Float, zoom: Float = _playbackState.value.videoEnhancer.zoomScale) {
        val clampedZoom = zoom.coerceIn(0.5f, 4.0f)
        val current = _playbackState.value.videoEnhancer
        _playbackState.value = _playbackState.value.copy(
            videoEnhancer = current.copy(
                scaleXFactor = scaleX.coerceIn(0.5f, 2.0f),
                scaleYFactor = scaleY.coerceIn(0.5f, 2.0f),
                zoomScale = clampedZoom,
                panOffsetX = if (clampedZoom <= 1.02f) 0f else current.panOffsetX,
                panOffsetY = if (clampedZoom <= 1.02f) 0f else current.panOffsetY
            )
        )
    }

    fun syncVideoViewportLayout() {
        libVlcController.syncVideoViewportLayout()
    }

    fun addVideoPanDelta(
        dx: Float,
        dy: Float,
        maxPanX: Float = 600f,
        maxPanY: Float = 450f,
        allowUnzoomedPan: Boolean = false
    ) {
        val current = _playbackState.value.videoEnhancer
        val excessZoom = (current.zoomScale - 1f)
        if (excessZoom <= 0.02f && !allowUnzoomedPan) {
            if (current.panOffsetX != 0f || current.panOffsetY != 0f) {
                _playbackState.value = _playbackState.value.copy(
                    videoEnhancer = current.copy(panOffsetX = 0f, panOffsetY = 0f)
                )
            }
            return
        }
        val effectiveFactor = if (excessZoom > 0.02f) excessZoom else 0.25f
        val limX = (maxPanX * effectiveFactor).coerceAtLeast(if (allowUnzoomedPan) 120f else 0f)
        val limY = (maxPanY * effectiveFactor).coerceAtLeast(if (allowUnzoomedPan) 100f else 0f)
        _playbackState.value = _playbackState.value.copy(
            videoEnhancer = current.copy(
                panOffsetX = (current.panOffsetX + dx).coerceIn(-limX, limX),
                panOffsetY = (current.panOffsetY + dy).coerceIn(-limY, limY)
            )
        )
    }

    fun resetVideoZoomAndPan() {
        val current = _playbackState.value.videoEnhancer
        _playbackState.value = _playbackState.value.copy(
            videoEnhancer = current.copy(
                zoomScale = 1.0f,
                scaleXFactor = 1.0f,
                scaleYFactor = 1.0f,
                panOffsetX = 0f,
                panOffsetY = 0f
            )
        )
    }

    fun setAbRepeatPointA() {
        val pos = currentPositionMs()
        _playbackState.value = _playbackState.value.copy(
            abRepeatStartMs = pos,
            abRepeatEndMs = null
        )
    }

    fun setAbRepeatPointB() {
        val pos = currentPositionMs()
        val start = _playbackState.value.abRepeatStartMs ?: 0L
        if (pos > start + 500L) {
            _playbackState.value = _playbackState.value.copy(abRepeatEndMs = pos)
        }
    }

    fun clearAbRepeat() {
        _playbackState.value = _playbackState.value.copy(
            abRepeatStartMs = null,
            abRepeatEndMs = null
        )
    }

    fun addBookmark(customLabel: String? = null): VideoBookmark {
        val pos = currentPositionMs()
        val index = _playbackState.value.bookmarks.size + 1
        val bookmark = VideoBookmark(
            id = "bm_${System.currentTimeMillis()}",
            positionMs = pos,
            label = customLabel ?: "Scene #$index"
        )
        _playbackState.value = _playbackState.value.copy(
            bookmarks = (_playbackState.value.bookmarks + bookmark).sortedBy { it.positionMs }
        )
        return bookmark
    }

    fun removeBookmark(id: String) {
        _playbackState.value = _playbackState.value.copy(
            bookmarks = _playbackState.value.bookmarks.filterNot { it.id == id }
        )
    }

    fun setBookmarks(bookmarks: List<VideoBookmark>) {
        _playbackState.value = _playbackState.value.copy(
            bookmarks = bookmarks.sortedBy { it.positionMs }
        )
    }

    fun setSubtitleDelay(delayMs: Long) {
        libVlcController.setSpuDelayMs(delayMs)
        val updated = _playbackState.value.subtitleConfig.copy(delayMs = delayMs)
        val pos = currentPositionMs()
        val updatedCueText = if (updated.isEnabled && isExternalSubtitleActive && activeExternalCues.isNotEmpty()) {
            val effectivePos = (pos - delayMs).coerceAtLeast(0L)
            activeExternalCues.firstOrNull { effectivePos in it.startMs..it.endMs }?.text ?: ""
        } else {
            _playbackState.value.currentSubtitleText
        }
        _playbackState.value = _playbackState.value.copy(
            subtitleConfig = updated,
            currentSubtitleText = updatedCueText
        )
    }

    fun adjustSubtitleDelayBy(deltaMs: Long) {
        val nextDelay = _playbackState.value.subtitleConfig.delayMs + deltaMs
        setSubtitleDelay(nextDelay)
    }

    fun setSubtitleTextSize(sizeSp: Float) {
        val updated = _playbackState.value.subtitleConfig.copy(textSizeSp = sizeSp.coerceIn(10f, 44f))
        _playbackState.value = _playbackState.value.copy(subtitleConfig = updated)
    }

    fun setSubtitleTextColor(colorArgb: Long) {
        val updated = _playbackState.value.subtitleConfig.copy(
            textColorArgb = colorArgb,
            useDynamicTextColor = false
        )
        _playbackState.value = _playbackState.value.copy(subtitleConfig = updated)
    }

    fun setSubtitleDynamicTextColor(enabled: Boolean) {
        val updated = _playbackState.value.subtitleConfig.copy(useDynamicTextColor = enabled)
        _playbackState.value = _playbackState.value.copy(subtitleConfig = updated)
    }

    fun setSubtitleBackgroundOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0f, 1f)
        val alphaByte = (clamped * 255f).toInt().coerceIn(0, 255).toLong()
        val bgArgb = (alphaByte shl 24) or 0x000000L
        val updated = _playbackState.value.subtitleConfig.copy(
            backgroundOpacity = clamped,
            backgroundColorArgb = bgArgb
        )
        _playbackState.value = _playbackState.value.copy(subtitleConfig = updated)
    }

    fun setSubtitleOutlineStroke(enabled: Boolean) {
        val updated = _playbackState.value.subtitleConfig.copy(outlineStrokeEnabled = enabled)
        _playbackState.value = _playbackState.value.copy(subtitleConfig = updated)
    }

    fun setSubtitleVerticalOffsetDp(offsetDp: Float) {
        val clamped = offsetDp.coerceIn(-24f, 140f)
        val updated = _playbackState.value.subtitleConfig.copy(verticalPositionOffsetDp = clamped)
        _playbackState.value = _playbackState.value.copy(subtitleConfig = updated)
    }

    fun setSubtitleDialogueSync(enabled: Boolean) {
        val updated = _playbackState.value.subtitleConfig.copy(dialogueSyncEnabled = enabled)
        _playbackState.value = _playbackState.value.copy(subtitleConfig = updated)
        if (!enabled && dialogueSyncFastActive) {
            dialogueSyncFastActive = false
            applyEffectivePlaybackParameters()
        }
    }

    fun seekToAdjacentSubtitleCue(direction: Int): Long? {
        val cues = if (activeExternalCues.isNotEmpty()) activeExternalCues else capturedEmbeddedCues
        val pos = currentPositionMs()
        val delayMs = _playbackState.value.subtitleConfig.delayMs
        val dur = effectiveDurationActive().coerceAtLeast(1L)

        val targetPos: Long = if (cues.isNotEmpty()) {
            val effectivePos = (pos - delayMs).coerceAtLeast(0L)
            if (direction < 0) {
                val prevCue = cues.lastOrNull { it.startMs < effectivePos - 650L }
                ((prevCue?.startMs ?: 0L) + delayMs).coerceIn(0L, dur)
            } else {
                val nextCue = cues.firstOrNull { it.startMs > effectivePos + 450L }
                if (nextCue != null) {
                    (nextCue.startMs + delayMs).coerceIn(0L, dur)
                } else {
                    (pos + 4000L).coerceIn(0L, dur)
                }
            }
        } else {
            val step = if (direction < 0) -4000L else 4000L
            (pos + step).coerceIn(0L, dur)
        }

        val matchedCueText: String? = if (cues.isNotEmpty()) {
            val effectiveTarget = (targetPos - delayMs).coerceAtLeast(0L)
            cues.firstOrNull { effectiveTarget in it.startMs..it.endMs }?.text
                ?: cues.minByOrNull { kotlin.math.abs(it.startMs - effectiveTarget) }?.takeIf {
                    kotlin.math.abs(it.startMs - effectiveTarget) <= 450L
                }?.text
        } else null

        seekTo(targetPos)
        if (!matchedCueText.isNullOrBlank() && _playbackState.value.subtitleConfig.isEnabled) {
            _playbackState.value = _playbackState.value.copy(currentSubtitleText = matchedCueText)
        }
        return targetPos
    }

    fun setSubtitleEnabled(enabled: Boolean) {
        val updated = _playbackState.value.subtitleConfig.copy(isEnabled = enabled)
        _playbackState.value = _playbackState.value.copy(
            subtitleConfig = updated,
            currentSubtitleText = if (!enabled) "" else _playbackState.value.currentSubtitleText
        )
        if (!enabled || isExternalSubtitleActive) {
            libVlcController.disableEmbeddedSubtitles()
        } else {
            val firstEmbedded = _playbackState.value.availableSubtitleTracks.firstOrNull { !it.isExternal }
            if (firstEmbedded != null) {
                libVlcController.selectSubtitleTrack(firstEmbedded.trackId)
            }
        }
    }

    fun loadExternalSubtitle(subtitleUri: Uri) {
        runCatching {
            if (subtitleUri.scheme == "content") {
                context.contentResolver.takePersistableUriPermission(
                    subtitleUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        scope.launch(Dispatchers.IO) {
            val cues = parseSubtitleFile(subtitleUri)
            val fileName = subtitleUri.lastPathSegment?.substringAfterLast("/") ?: "External Subtitle.srt"
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                activeExternalCues = cues
                activeExternalSubtitleName = fileName
                isExternalSubtitleActive = true
                val updated = _playbackState.value.subtitleConfig.copy(
                    customSubtitleUri = subtitleUri.toString(),
                    isEnabled = true,
                    selectedSubtitleTrackIndex = 0
                )
                val pos = currentPositionMs()
                val effectivePos = pos - updated.delayMs
                val matchingCue = cues.firstOrNull { effectivePos in it.startMs..it.endMs }?.text ?: ""
                val extTrack = SubtitleTrackInfo(
                    id = "ext_sub_0",
                    name = fileName,
                    language = "Active",
                    index = 0,
                    isSelected = true,
                    isExternal = true,
                    trackId = -100
                )
                val mergedTracks = listOf(extTrack) + _playbackState.value.availableSubtitleTracks.filterNot { it.isExternal }.mapIndexed { idx, it ->
                    it.copy(isSelected = false, index = idx + 1)
                }
                _playbackState.value = _playbackState.value.copy(
                    subtitleConfig = updated,
                    availableSubtitleTracks = mergedTracks,
                    currentSubtitleText = matchingCue,
                    subtitleCueCount = cues.size
                )
                if (cues.isNotEmpty()) {
                    libVlcController.disableEmbeddedSubtitles()
                }
            }
        }
    }

    fun setSubtitleCharset(charset: String) {
        val updated = _playbackState.value.subtitleConfig.copy(encodingCharset = charset)
        _playbackState.value = _playbackState.value.copy(subtitleConfig = updated)
        val existingUri = updated.customSubtitleUri
        if (!existingUri.isNullOrBlank()) {
            loadExternalSubtitle(Uri.parse(existingUri))
        }
    }

    private fun parseSubtitleFile(uri: Uri): List<ParsedSubtitleCue> {
        val rawBytes = try {
            if (uri.scheme == "file") {
                java.io.File(uri.path ?: "").readBytes()
            } else {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
            }
        } catch (_: Exception) {
            ByteArray(0)
        }
        if (rawBytes.isEmpty()) return emptyList()

        val configuredCharset = _playbackState.value.subtitleConfig.encodingCharset
        val charset: Charset = when (configuredCharset) {
            "UTF-8" -> Charsets.UTF_8
            "UTF-16" -> Charsets.UTF_16
            "ISO-8859-1" -> Charsets.ISO_8859_1
            "Windows-1252" -> runCatching { Charset.forName("windows-1252") }.getOrDefault(Charsets.ISO_8859_1)
            "Windows-1256" -> runCatching { Charset.forName("windows-1256") }.getOrDefault(Charsets.UTF_8)
            else -> {
                when {
                    rawBytes.size >= 2 && rawBytes[0] == 0xFE.toByte() && rawBytes[1] == 0xFF.toByte() -> Charsets.UTF_16BE
                    rawBytes.size >= 2 && rawBytes[0] == 0xFF.toByte() && rawBytes[1] == 0xFE.toByte() -> Charsets.UTF_16LE
                    else -> Charsets.UTF_8
                }
            }
        }
        val rawText = String(rawBytes, charset).removePrefix("\uFEFF")
        if (rawText.isBlank()) return emptyList()

        val cues = mutableListOf<ParsedSubtitleCue>()
        val normalizedText = rawText.replace("\r\n", "\n")

        if (normalizedText.contains("[Events]", ignoreCase = true) || normalizedText.contains("Dialogue:", ignoreCase = true)) {
            val assRegex = Regex("""Dialogue:\s*[^,]*,(\d+):(\d{2}):(\d{2})[.:](\d{2,3}),(\d+):(\d{2}):(\d{2})[.:](\d{2,3}),[^,]*,[^,]*,[^,]*,[^,]*,[^,]*,[^,]*,(.*)""")
            for (line in normalizedText.lines()) {
                val m = assRegex.find(line.trim()) ?: continue
                val startMs = parseAssTimestamp(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4])
                val endMs = parseAssTimestamp(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8])
                val cleaned = m.groupValues[9]
                    .replace(Regex("""\{[^}]*\}"""), "")
                    .replace("\\N", "\n")
                    .replace("\\n", "\n")
                    .replace("\\h", " ")
                    .trim()
                if (cleaned.isNotEmpty() && endMs > startMs) {
                    cues.add(ParsedSubtitleCue(startMs = startMs, endMs = endMs, text = cleaned))
                }
            }
            if (cues.isNotEmpty()) return cues.sortedBy { it.startMs }
        }

        val timeRegex = Regex("""(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})""")
        val blocks = normalizedText.split(Regex("\n\\s*\n"))
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue
            val timeLineIdx = lines.indexOfFirst { timeRegex.containsMatchIn(it) }
            if (timeLineIdx == -1) continue
            val match = timeRegex.find(lines[timeLineIdx]) ?: continue
            val startMs = parseSrtTimestamp(
                match.groupValues[1],
                match.groupValues[2],
                match.groupValues[3],
                match.groupValues[4]
            )
            val endMs = parseSrtTimestamp(
                match.groupValues[5],
                match.groupValues[6],
                match.groupValues[7],
                match.groupValues[8]
            )
            val textLines = lines.drop(timeLineIdx + 1)
                .map { it.replace(Regex("<[^>]*>"), "").trim() }
                .filter { it.isNotEmpty() }
            if (textLines.isNotEmpty() && endMs > startMs) {
                cues.add(ParsedSubtitleCue(startMs = startMs, endMs = endMs, text = textLines.joinToString("\n")))
            }
        }
        return cues.sortedBy { it.startMs }
    }

    private fun parseAssTimestamp(h: String, m: String, s: String, cs: String): Long {
        val hours = h.toLongOrNull() ?: 0L
        val mins = m.toLongOrNull() ?: 0L
        val secs = s.toLongOrNull() ?: 0L
        val millis = when (cs.length) {
            1 -> (cs.toLongOrNull() ?: 0L) * 100L
            2 -> (cs.toLongOrNull() ?: 0L) * 10L
            else -> cs.take(3).toLongOrNull() ?: 0L
        }
        return (hours * 3600L + mins * 60L + secs) * 1000L + millis
    }

    private fun parseSrtTimestamp(h: String, m: String, s: String, ms: String): Long {
        val hours = h.toLongOrNull() ?: 0L
        val mins = m.toLongOrNull() ?: 0L
        val secs = s.toLongOrNull() ?: 0L
        val millis = when (ms.length) {
            1 -> (ms.toLongOrNull() ?: 0L) * 100L
            2 -> (ms.toLongOrNull() ?: 0L) * 10L
            else -> ms.take(3).toLongOrNull() ?: 0L
        }
        return (hours * 3600L + mins * 60L + secs) * 1000L + millis
    }

    fun selectAudioTrack(trackIndex: Int) {
        val target = _playbackState.value.availableAudioTracks.firstOrNull { it.index == trackIndex }
        val trackId = target?.trackId ?: trackIndex
        libVlcController.selectAudioTrack(trackId)
    }

    fun setSoftwareAudioEnabled(enabled: Boolean) {
        _playbackState.value = _playbackState.value.copy(
            swAudioEnabled = enabled,
            audioPassthroughEnabled = if (enabled) false else _playbackState.value.audioPassthroughEnabled
        )
        libVlcController.setSoftwareAudioEnabled(enabled)
    }

    fun addExternalAudioTrack(uri: Uri, onComplete: ((Boolean) -> Unit)? = null) {
        libVlcController.addExternalAudioTrack(uri, onComplete)
    }

    fun selectSubtitleTrack(trackIndex: Int) {
        if (trackIndex < 0) {
            libVlcController.disableEmbeddedSubtitles()
            setSubtitleEnabled(false)
            return
        }
        val target = _playbackState.value.availableSubtitleTracks.firstOrNull { it.index == trackIndex }
        if (target?.isExternal == true) {
            isExternalSubtitleActive = true
            val pos = currentPositionMs()
            val delay = _playbackState.value.subtitleConfig.delayMs
            val cueText = activeExternalCues.firstOrNull { (pos - delay).coerceAtLeast(0L) in it.startMs..it.endMs }?.text ?: ""
            _playbackState.value = _playbackState.value.copy(
                subtitleConfig = _playbackState.value.subtitleConfig.copy(isEnabled = true, selectedSubtitleTrackIndex = trackIndex),
                currentSubtitleText = cueText
            )
            libVlcController.disableEmbeddedSubtitles()
            return
        }

        isExternalSubtitleActive = false
        _playbackState.value = _playbackState.value.copy(
            subtitleConfig = _playbackState.value.subtitleConfig.copy(isEnabled = true, selectedSubtitleTrackIndex = trackIndex),
            currentSubtitleText = ""
        )
        val trackId = target?.trackId ?: trackIndex
        libVlcController.selectSubtitleTrack(trackId)
    }

    fun setRepeatMode(mode: Int) {
        val validMode = when (mode) {
            PlaybackRepeatMode.ONE, PlaybackRepeatMode.ALL -> mode
            else -> PlaybackRepeatMode.OFF
        }
        _playbackState.value = _playbackState.value.copy(repeatMode = validMode)
        updateQueueNavigationState()
    }

    fun toggleRepeatMode() {
        val next = when (_playbackState.value.repeatMode) {
            PlaybackRepeatMode.OFF -> PlaybackRepeatMode.ALL
            PlaybackRepeatMode.ALL -> PlaybackRepeatMode.ONE
            else -> PlaybackRepeatMode.OFF
        }
        setRepeatMode(next)
    }

    fun toggleShuffle() {
        val next = !_playbackState.value.isShuffle
        _playbackState.value = _playbackState.value.copy(isShuffle = next)
        updateQueueNavigationState()
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            var tickCount = 0
            while (isActive) {
                val pos = currentPositionMs()
                val dur = effectiveDurationActive()

                val subCfg = _playbackState.value.subtitleConfig
                val activeCueText = if (subCfg.isEnabled && isExternalSubtitleActive && activeExternalCues.isNotEmpty()) {
                    val effectivePos = (pos - subCfg.delayMs).coerceAtLeast(0L)
                    activeExternalCues.firstOrNull { effectivePos in it.startMs..it.endMs }?.text ?: ""
                } else if (!subCfg.isEnabled) {
                    ""
                } else {
                    _playbackState.value.currentSubtitleText
                }

                if (subCfg.dialogueSyncEnabled && _playbackState.value.currentItem?.mediaType == MediaType.VIDEO) {
                    val shouldBoost = if (activeExternalCues.isNotEmpty()) {
                        val effectivePos = (pos - subCfg.delayMs).coerceAtLeast(0L)
                        val inDialogue = activeExternalCues.any { effectivePos in (it.startMs - 250L)..(it.endMs + 250L) }
                        val nextCue = activeExternalCues.firstOrNull { it.startMs > effectivePos + 250L }
                        !inDialogue && nextCue != null && (nextCue.startMs - effectivePos) > 2200L
                    } else {
                        activeCueText.isBlank()
                    }
                    if (shouldBoost != dialogueSyncFastActive) {
                        dialogueSyncFastActive = shouldBoost
                        applyEffectivePlaybackParameters()
                    }
                } else if (dialogueSyncFastActive) {
                    dialogueSyncFastActive = false
                    applyEffectivePlaybackParameters()
                }

                val loopStart = _playbackState.value.abRepeatStartMs
                val loopEnd = _playbackState.value.abRepeatEndMs
                val scrubbingActive = isUserScrubbing || isSeeking
                if (!scrubbingActive && loopStart != null && loopEnd != null && loopEnd > loopStart && pos >= loopEnd) {
                    seekTo(loopStart)
                    _playbackState.value = _playbackState.value.copy(
                        positionMs = loopStart,
                        durationMs = dur,
                        currentSubtitleText = activeCueText
                    )
                } else {
                    val cur = _playbackState.value
                    val displayedPos = if (scrubbingActive) cur.positionMs else pos
                    if (displayedPos != cur.positionMs || dur != cur.durationMs || activeCueText != cur.currentSubtitleText) {
                        _playbackState.value = cur.copy(
                            positionMs = displayedPos,
                            durationMs = dur,
                            currentSubtitleText = activeCueText
                        )
                    }
                }

                tickCount++
                val hasActiveAbLoop = loopStart != null && loopEnd != null && loopEnd > loopStart
                val tickDelayMs = if (isUiForeground || hasActiveAbLoop) 500L else 2000L
                val saveEveryTicks = if (tickDelayMs >= 2000L) 4 else 8
                if (tickCount >= saveEveryTicks) {
                    tickCount = 0
                    saveCurrentPosition()
                }
                delay(tickDelayMs)
            }
        }
    }

    fun saveCurrentPosition() {
        val pos = currentPositionMs()
        val current = _playbackState.value.currentItem ?: return
        if (kotlin.math.abs(pos - lastSavedPositionMs) > 1000L) {
            lastSavedPositionMs = pos
            onPositionUpdated?.invoke(current, pos)
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    fun release() {
        if (isReleased) return
        synchronized(this) {
            if (isReleased) return
            isReleased = true
        }
        if (noisyReceiverRegistered) {
            runCatching { context.unregisterReceiver(becomingNoisyReceiver) }
            noisyReceiverRegistered = false
        }
        abandonManagedAudioFocus()
        runCatching { saveCurrentPosition() }
        stopProgressTicker()
        autoPan8DJob?.cancel()
        autoPan8DJob = null
        onTrackCompleted = null
        onPositionUpdated = null
        shouldStopAtEndOfCurrentFile = null
        activeVideoLayoutRef = null
        runCatching { audioDspEngine.release() }
        runCatching { visualizerAnalyzer.release() }
        runCatching { libVlcController.release() }
    }
}
