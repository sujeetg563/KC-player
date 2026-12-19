package com.kclab.kcplayer.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetFileDescriptor
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.MediaStore
import android.view.Gravity
import android.view.Surface
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.kclab.kcplayer.data.model.AspectRatioMode
import com.kclab.kcplayer.data.model.AudioTrackInfo
import com.kclab.kcplayer.data.model.SubtitleTrackInfo
import com.kclab.kcplayer.util.AppLogger
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IVLCVout
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.io.IOException
import java.lang.ref.WeakReference
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Unified, ANR-free, lifecycle-safe LibVLC playback engine (`org.videolan.android:libvlc-all`).
 *
 * Key guarantees for huge files (1 GB+ / 10+ hours):
 * 1. **Zero Main-Thread Blocking on Back / Stop / Release / Open:**
 *    - `vlcVout.detachViews()` ALWAYS executes FIRST on the Main Thread before stopping LibVLC,
 *      preventing native Android surface/vout deadlocks.
 *    - Blocking native calls (`MediaPlayer.stop()`, `MediaPlayer.release()`, `LibVLC.release()`,
 *      `createMedia()` disk/ContentResolver queries, and `MediaPlayer.time` seeks) are serialized
 *      on a dedicated single-threaded worker (`kc-vlc-worker`).
 *    - A monotonic `playbackGeneration` token discards stale play/event/seek work instantly when
 *      the user presses Back or switches videos mid-load.
 * 2. **Zero Main-Thread Native Lock Contention:**
 *    - `currentPositionMs()`, `durationMs()`, and `isPlaying()` read lock-free `@Volatile` mirrors
 *      updated from LibVLC events, so UI polling and position saving on Back never block.
 * 3. **Bounded Memory & Single Release:**
 *    - Uses tightly bounded LibVLC caching flags (`--file-caching=500`, `--no-mkv-preload-local-dir`,
 *      `--drop-late-frames`, `--skip-frames`) so 10+ hour files never bloat memory.
 *    - `release()` is strictly idempotent via `AtomicBoolean.compareAndSet(false, true)`.
 */
class KCPlaybackEngineController(
    private val context: Context
) {
    enum class DecodeStrategy {
        AUTO,
        HARDWARE,
        SOFTWARE
    }

    interface Callbacks {
        fun onPlayingChanged(isPlaying: Boolean)
        fun onBufferingChanged(isBuffering: Boolean)
        fun onTimeChanged(positionMs: Long, durationMs: Long)
        fun onVideoSizeChanged(width: Int, height: Int)
        fun onTracksChanged(
            audioTracks: List<AudioTrackInfo>,
            subtitleTracks: List<SubtitleTrackInfo>
        )
        fun onChaptersChanged(chapters: List<com.kclab.kcplayer.VideoChapterItem>) {}
        fun onFirstFrameRendered() {}
        fun onEffectiveDecoderChanged(isHardware: Boolean) {}
        fun onEndReached()
        fun onError(userMessage: String)
    }

    private data class ProbedVideoSpec(
        val width: Int,
        val height: Int,
        val mime: String,
        val fps: Float,
        val profile: Int = -1,
        val isUncertainCodec: Boolean = false,
        val isHdrOr10Bit: Boolean = false
    ) {
        val isUhdOrHeavy: Boolean
            get() = maxOf(width, height) >= 2560 || (width.toLong() * height.toLong()) >= 2_500_000L
    }

    private data class PendingPlayRequest(
        val generation: Long,
        val uriString: String,
        val startPositionMs: Long,
        val decodeStrategy: DecodeStrategy,
        val autoPlay: Boolean,
        val httpHeaders: Map<String, String>,
        val enableEmbeddedSubtitles: Boolean,
        val isVideo: Boolean,
        val uhdSwTier: Int = 1,
        val forceHeavyUhdProfile: Boolean = false,
        val lowLatencyShortMode: Boolean = false,
        val accelerateSmoothVideo: Boolean = false
    )

    @Volatile
    var callbacks: Callbacks? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val vlcWorker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "kc-vlc-worker").apply { isDaemon = true }
    }

    private val playbackGeneration = AtomicLong(0L)
    private val releasedFlag = AtomicBoolean(false)
    private val coalescedSeekMs = AtomicLong(-1L)

    @Volatile
    private var libVlc: LibVLC? = null
    @Volatile
    private var mediaPlayer: MediaPlayer? = null
    private var activePfd: ParcelFileDescriptor? = null
    private var activeAfd: AssetFileDescriptor? = null
    private var attachedLayoutRef: WeakReference<VLCVideoLayout>? = null
    private var pendingLayoutRef: WeakReference<VLCVideoLayout>? = null
    private var pendingAttachListener: View.OnAttachStateChangeListener? = null
    private var pendingPlayRequest: PendingPlayRequest? = null
    private var lastActivePlayRequest: PendingPlayRequest? = null
    @Volatile
    private var hasRetriedResilientFallback: Boolean = false
    private var pendingPlayFallbackRunnable: Runnable? = null
    @Volatile
    private var surfacesCreated: Boolean = false
    @Volatile
    private var activeEqualizer: MediaPlayer.Equalizer? = null

    @Volatile
    private var pendingSeekMs: Long = 0L
    @Volatile
    private var pendingAutoPlay: Boolean = true
    @Volatile
    private var currentVolume0To1: Float = 1.0f
    @Volatile
    private var currentVolumeBoost: Float = 1.0f
    @Volatile
    private var currentSpeed: Float = 1.0f
    @Volatile
    private var currentAspectRatio: AspectRatioMode = AspectRatioMode.FIT
    @Volatile
    private var currentAudioDelayMs: Long = 0L
    @Volatile
    private var currentSpuDelayMs: Long = 0L
    @Volatile
    private var softwareAudioEnabled: Boolean = false
    @Volatile
    private var activeDspConfig: AudioDspConfig = AudioDspConfig()
    @Volatile
    private var lastAppliedStructuralSig: String = AudioDspConfig().structuralFilterSignature()
    @Volatile
    private var currentItemIsVideo: Boolean = false
    @Volatile
    private var lastPublishedChaptersKey: String = ""
    @Volatile
    private var lastAppliedDisplayRefreshHz: Float = 0f

    // Lock-free mirrors so Main Thread never blocks on native LibVLC mutexes
    @Volatile
    private var lastKnownPositionMs: Long = 0L
    @Volatile
    private var lastKnownDurationMs: Long = 0L
    @Volatile
    private var lastKnownPlaying: Boolean = false
    @Volatile
    private var lastTimeDispatchElapsedMs: Long = 0L
    @Volatile
    private var lastReportedBuffering: Boolean? = null
    @Volatile
    private var voutReadyForGen: Long = -1L
    @Volatile
    private var playingReadyForGen: Long = -1L
    @Volatile
    private var firstFrameDispatchedForGen: Long = -1L
    @Volatile
    private var activeLowLatencyShortMode: Boolean = false

    // Adaptive 4K / UHD playback health & auto-SW fallback state
    @Volatile
    private var activePlaybackIsHeavyUhd: Boolean = false
    @Volatile
    private var activePlaybackIsSoftware: Boolean = false
    @Volatile
    private var activePlaybackUsedUhdSwProfile: Boolean = false
    @Volatile
    private var activeUhdSwTier: Int = 1
    @Volatile
    private var accelerateSmoothVideoEnabled: Boolean = false
    @Volatile
    private var activePlaybackAccelerated: Boolean = false
    @Volatile
    private var voutWindowCappedForUhd: Boolean = false
    @Volatile
    private var hasAutoFallbackSwForGen: Long = -1L
    @Volatile
    private var hasEscalatedUhdSwTierForGen: Long = -1L
    @Volatile
    private var uhdStatsBaselineWallMs: Long = 0L
    @Volatile
    private var uhdStatsBaselineDecoded: Int = 0
    @Volatile
    private var uhdStatsBaselineDisplayed: Int = 0
    @Volatile
    private var uhdStatsBaselineLost: Int = 0
    private var uhdWatchdogEarlyRunnable: Runnable? = null
    private var uhdWatchdogBaselineRunnable: Runnable? = null
    private var uhdWatchdogStatsRunnable: Runnable? = null

    @Volatile
    private var nativeLinkFailed: Boolean = false

    @Volatile
    var isLoaded: Boolean = false
        private set

    private val isReleased: Boolean
        get() = releasedFlag.get()

    fun setAccelerateSmoothVideo(enabled: Boolean) {
        accelerateSmoothVideoEnabled = enabled
    }

    fun supportedAbisSummary(): String = Build.SUPPORTED_ABIS.joinToString(", ")

    fun hasCompatibleBundledAbi(): Boolean {
        val abis = Build.SUPPORTED_ABIS
        return abis.any {
            it == "arm64-v8a" || it == "armeabi-v7a" || it == "x86_64" || it == "x86"
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun postToWorker(task: () -> Unit) {
        if (vlcWorker.isShutdown) return
        runCatching {
            vlcWorker.execute {
                try {
                    task()
                } catch (t: Throwable) {
                    AppLogger.log("WARN", "PlaybackEngine", "Worker task failed: ${t.message}")
                }
            }
        }
    }

    private fun ensureInitializedSync(): Boolean {
        if (isReleased || nativeLinkFailed) return false
        if (libVlc != null && mediaPlayer != null) return true

        synchronized(this) {
            if (isReleased || nativeLinkFailed) return false
            if (libVlc != null && mediaPlayer != null) return true

            return try {
                val options = arrayListOf(
                    "--quiet",
                    "--no-mkv-preload-local-dir",
                    "--file-caching=600",
                    "--network-caching=1800",
                    "--live-caching=600",
                    "--avcodec-threads=0",
                    "--drop-late-frames",
                    "--no-snapshot-preview",
                    "--audio-time-stretch"
                )
                val vlc = LibVLC(context.applicationContext, options)
                restoreStandardStreamsToDevNull()
                val mp = MediaPlayer(vlc)
                restoreStandardStreamsToDevNull()
                mp.setEventListener(vlcEventListener)
                libVlc = vlc
                mediaPlayer = mp
                true
            } catch (e: UnsatisfiedLinkError) {
                nativeLinkFailed = true
                AppLogger.log("WARN", "PlaybackEngine", "Bundled decoder unavailable for ABI [${supportedAbisSummary()}]: ${e.message}")
                false
            } catch (e: SecurityException) {
                AppLogger.log("WARN", "PlaybackEngine", "Security error initializing playback engine: ${e.message}")
                false
            } catch (t: Throwable) {
                AppLogger.log("WARN", "PlaybackEngine", "Playback engine initialization failed: ${t.message}")
                false
            }
        }
    }

    /**
     * LibVLC's native `std_logger` redirects process-wide STDOUT/STDERR (fds 1 & 2) into a pipe
     * logged at `ANDROID_LOG_ERROR` under tag `VLC-std`. On Android emulators/devices whose GLES
     * driver writes routine shader lines (`s_glBindAttribLocation`) to `stderr`, this turns
     * harmless driver output into `E/VLC-std` errors. Restoring fds 1 & 2 to `/dev/null` (Android's
     * standard Zygote default) stops the `E/VLC-std` spam and closes the logger pipe cleanly on EOF
     * without affecting `android.util.Log` or LibVLC playback.
     */
    private fun restoreStandardStreamsToDevNull() {
        runCatching {
            val devNull = android.system.Os.open("/dev/null", android.system.OsConstants.O_WRONLY, 0)
            try {
                android.system.Os.dup2(devNull, android.system.OsConstants.STDOUT_FILENO)
                android.system.Os.dup2(devNull, android.system.OsConstants.STDERR_FILENO)
            } finally {
                runCatching { android.system.Os.close(devNull) }
            }
        }
    }

    /**
     * IMPORTANT: Lazily initialized so referencing `MediaPlayer.EventListener` never triggers
     * `MediaPlayer` / `libvlcjni.so` static loading during app startup.
     *
     * LibVLC invokes EventListener on its internal native event thread while holding native locks.
     * Never call MediaPlayer methods synchronously inside this callback — extract only primitive
     * event fields, update volatile mirrors, and dispatch to `mainHandler`.
     */
    private val vlcEventListener: MediaPlayer.EventListener by lazy {
        MediaPlayer.EventListener { event ->
            if (isReleased) return@EventListener
            val gen = playbackGeneration.get()
            val eventType = event.type
            val bufferingPct = if (eventType == MediaPlayer.Event.Buffering) event.buffering else 0f
            val eventTimeMs = if (eventType == MediaPlayer.Event.TimeChanged) event.timeChanged else -1L
            val eventPosition = if (eventType == MediaPlayer.Event.PositionChanged) event.positionChanged else -1f
            val eventLengthMs = if (eventType == MediaPlayer.Event.LengthChanged) event.lengthChanged else -1L
            val eventVoutCount = if (eventType == MediaPlayer.Event.Vout) event.voutCount else 0

            when (eventType) {
                MediaPlayer.Event.TimeChanged -> {
                    if (eventTimeMs >= 0L) lastKnownPositionMs = eventTimeMs
                    val needsFirstFrame = currentItemIsVideo &&
                        firstFrameDispatchedForGen != gen &&
                        voutReadyForGen == gen
                    val now = SystemClock.elapsedRealtime()
                    if (!needsFirstFrame && now - lastTimeDispatchElapsedMs < 500L) return@EventListener
                    lastTimeDispatchElapsedMs = now
                }
                MediaPlayer.Event.LengthChanged -> if (eventLengthMs > 0L) lastKnownDurationMs = eventLengthMs
                MediaPlayer.Event.PositionChanged -> {
                    val dur = lastKnownDurationMs
                    if (eventPosition >= 0f && dur > 0L) {
                        lastKnownPositionMs = (eventPosition.toDouble().coerceIn(0.0, 1.0) * dur.toDouble()).toLong()
                    }
                    val needsFirstFrame = currentItemIsVideo &&
                        firstFrameDispatchedForGen != gen &&
                        voutReadyForGen == gen
                    val now = SystemClock.elapsedRealtime()
                    if (!needsFirstFrame && now - lastTimeDispatchElapsedMs < 500L) return@EventListener
                    lastTimeDispatchElapsedMs = now
                }
                MediaPlayer.Event.Buffering -> {
                    val isBuf = bufferingPct < 99.5f
                    if (lastReportedBuffering == isBuf) return@EventListener
                    lastReportedBuffering = isBuf
                }
                MediaPlayer.Event.Vout -> {
                    if (currentItemIsVideo && eventVoutCount > 0) {
                        voutReadyForGen = gen
                    }
                }
                MediaPlayer.Event.Playing -> {
                    playingReadyForGen = gen
                    lastKnownPlaying = pendingAutoPlay
                    lastReportedBuffering = false
                }
                MediaPlayer.Event.Paused,
                MediaPlayer.Event.Stopped,
                MediaPlayer.Event.EndReached,
                MediaPlayer.Event.EncounteredError -> {
                    lastKnownPlaying = false
                    lastReportedBuffering = false
                }
            }

            mainHandler.post {
                if (isReleased || gen != playbackGeneration.get()) return@post
                handleVlcEventOnMainThread(
                    gen = gen,
                    eventType = eventType,
                    bufferingPct = bufferingPct,
                    eventTimeMs = eventTimeMs,
                    eventPosition = eventPosition,
                    eventLengthMs = eventLengthMs,
                    eventVoutCount = eventVoutCount
                )
            }
        }
    }

    private fun handleVlcEventOnMainThread(
        gen: Long,
        eventType: Int,
        bufferingPct: Float,
        eventTimeMs: Long,
        eventPosition: Float,
        eventLengthMs: Long,
        eventVoutCount: Int
    ) {
        if (isReleased || gen != playbackGeneration.get()) return
        when (eventType) {
            MediaPlayer.Event.Opening -> {
                callbacks?.onBufferingChanged(true)
            }
            MediaPlayer.Event.Buffering -> {
                val buffering = bufferingPct < 99.5f
                callbacks?.onBufferingChanged(buffering)
            }
            MediaPlayer.Event.Vout -> {
                if (currentItemIsVideo && eventVoutCount > 0) {
                    voutReadyForGen = gen
                    applyAspectRatio(currentAspectRatio)
                    if (activePlaybackUsedUhdSwProfile || activePlaybackAccelerated) {
                        mediaPlayer?.let { mp ->
                            val capPx = if (activePlaybackUsedUhdSwProfile) {
                                uhdBufferCapForTier(activeUhdSwTier)
                            } else if (activePlaybackIsHeavyUhd) {
                                960
                            } else {
                                1080
                            }
                            applyCappedUhdVoutWindowIfNeeded(mp, maxEdgeCapPx = capPx)
                        }
                    }
                    queryVideoMetadataOnWorker(gen)
                    if (playingReadyForGen == gen) {
                        scheduleFirstFrameReadyCheck(gen)
                    }
                }
            }
            MediaPlayer.Event.Playing -> {
                playingReadyForGen = gen
                val seekTarget = pendingSeekMs
                if (seekTarget > 0L) {
                    pendingSeekMs = 0L
                }
                val shouldAutoPlay = pendingAutoPlay
                postToWorker {
                    if (isReleased || gen != playbackGeneration.get()) return@postToWorker
                    val mp = mediaPlayer ?: return@postToWorker
                    if (seekTarget > 0L) {
                        runCatching { mp.time = seekTarget }
                        lastKnownPositionMs = seekTarget
                    }
                    runCatching { mp.rate = currentSpeed.coerceIn(0.25f, 4.0f) }
                    applyEffectiveVolume(mp)
                    if (currentAudioDelayMs != 0L) {
                        runCatching { mp.audioDelay = currentAudioDelayMs * 1000L }
                    }
                    if (currentSpuDelayMs != 0L) {
                        runCatching { mp.spuDelay = currentSpuDelayMs * 1000L }
                    }
                    activeEqualizer?.let { eq -> runCatching { mp.setEqualizer(eq) } }
                    if (!shouldAutoPlay) {
                        runCatching { mp.pause() }
                    }
                    val dur = runCatching { mp.length }.getOrDefault(0L).coerceAtLeast(0L)
                    if (dur > 0L) lastKnownDurationMs = dur
                }
                callbacks?.onBufferingChanged(false)
                callbacks?.onPlayingChanged(shouldAutoPlay)
                if (currentItemIsVideo && voutReadyForGen == gen) {
                    scheduleFirstFrameReadyCheck(gen)
                }
                if (currentItemIsVideo && shouldAutoPlay) {
                    scheduleUhdHealthWatchdog(gen)
                }
                queryVideoMetadataOnWorker(gen)
                publishTracksAsync(gen)
            }
            MediaPlayer.Event.Paused -> {
                cancelUhdWatchdog()
                lastKnownPlaying = false
                callbacks?.onBufferingChanged(false)
                callbacks?.onPlayingChanged(false)
            }
            MediaPlayer.Event.Stopped -> {
                cancelUhdWatchdog()
                lastKnownPlaying = false
                callbacks?.onBufferingChanged(false)
                callbacks?.onPlayingChanged(false)
            }
            MediaPlayer.Event.TimeChanged,
            MediaPlayer.Event.PositionChanged,
            MediaPlayer.Event.LengthChanged -> {
                val resolvedDur = when {
                    eventType == MediaPlayer.Event.LengthChanged && eventLengthMs > 0L -> eventLengthMs
                    lastKnownDurationMs > 0L -> lastKnownDurationMs
                    else -> 0L
                }
                if (resolvedDur > 0L) lastKnownDurationMs = resolvedDur

                val resolvedPos = when {
                    eventType == MediaPlayer.Event.TimeChanged && eventTimeMs >= 0L -> eventTimeMs
                    eventType == MediaPlayer.Event.PositionChanged && eventPosition >= 0f && resolvedDur > 0L ->
                        (eventPosition.toDouble().coerceIn(0.0, 1.0) * resolvedDur.toDouble()).toLong()
                    else -> lastKnownPositionMs
                }.coerceAtLeast(0L)
                lastKnownPositionMs = resolvedPos

                if (currentItemIsVideo &&
                    voutReadyForGen == gen &&
                    firstFrameDispatchedForGen != gen &&
                    (eventType == MediaPlayer.Event.TimeChanged || eventType == MediaPlayer.Event.PositionChanged)
                ) {
                    dispatchFirstFrameRenderedOnMain(gen)
                }

                callbacks?.onTimeChanged(resolvedPos, resolvedDur)
                if (eventType == MediaPlayer.Event.LengthChanged && currentItemIsVideo) {
                    publishChaptersAsync(gen)
                }
            }
            MediaPlayer.Event.ESAdded,
            MediaPlayer.Event.ESDeleted,
            MediaPlayer.Event.ESSelected -> {
                publishTracksAsync(gen)
                if (currentItemIsVideo) {
                    publishChaptersAsync(gen)
                }
            }
            MediaPlayer.Event.EndReached -> {
                cancelUhdWatchdog()
                lastKnownPlaying = false
                callbacks?.onBufferingChanged(false)
                callbacks?.onPlayingChanged(false)
                callbacks?.onEndReached()
            }
            MediaPlayer.Event.EncounteredError -> {
                cancelUhdWatchdog()
                val failedReq = lastActivePlayRequest
                if (failedReq != null && !hasRetriedResilientFallback && gen == playbackGeneration.get()) {
                    hasRetriedResilientFallback = true
                    val retryReq = failedReq.copy(
                        decodeStrategy = DecodeStrategy.SOFTWARE,
                        startPositionMs = lastKnownPositionMs.coerceAtLeast(0L),
                        forceHeavyUhdProfile = failedReq.forceHeavyUhdProfile || activePlaybackIsHeavyUhd
                    )
                    AppLogger.log("INFO", "PlaybackEngine", "Retrying broken/partial media with resilient software demuxer: ${failedReq.uriString}")
                    dispatchMediaPlayToWorker(retryReq, forceAvformatResilient = true)
                    return
                }
                lastKnownPlaying = false
                callbacks?.onBufferingChanged(false)
                callbacks?.onPlayingChanged(false)
                callbacks?.onError("Unable to play this media file. The format or source may be unsupported.")
            }
        }
    }

    private fun dispatchFirstFrameRenderedOnMain(gen: Long) {
        if (isReleased || gen != playbackGeneration.get()) return
        if (firstFrameDispatchedForGen == gen) return
        firstFrameDispatchedForGen = gen
        callbacks?.onFirstFrameRendered()
    }

    private fun scheduleFirstFrameReadyCheck(gen: Long) {
        if (firstFrameDispatchedForGen == gen) return
        if (activeLowLatencyShortMode) {
            if (!isReleased && gen == playbackGeneration.get() && voutReadyForGen == gen) {
                dispatchFirstFrameRenderedOnMain(gen)
            }
            return
        }
        mainHandler.postDelayed({
            if (!isReleased && gen == playbackGeneration.get() && voutReadyForGen == gen) {
                dispatchFirstFrameRenderedOnMain(gen)
            }
        }, 48L)
    }

    private fun queryVideoMetadataOnWorker(gen: Long) {
        if (!currentItemIsVideo) return
        postToWorker {
            if (isReleased || gen != playbackGeneration.get()) return@postToWorker
            val mp = mediaPlayer ?: return@postToWorker
            val track = runCatching { mp.currentVideoTrack }.getOrNull()
            if (track != null && track.width > 0 && track.height > 0) {
                val w = track.width
                val h = track.height
                val fps = if (track.frameRateDen > 0 && track.frameRateNum > 0) {
                    track.frameRateNum.toFloat() / track.frameRateDen.toFloat()
                } else {
                    0f
                }
                val discoveredHeavyUhd = maxOf(w, h) >= 2560 || (w.toLong() * h.toLong()) >= 2_500_000L
                if (discoveredHeavyUhd && !activePlaybackIsHeavyUhd) {
                    activePlaybackIsHeavyUhd = true
                    mainHandler.post {
                        if (isReleased || gen != playbackGeneration.get()) return@post
                        if (activePlaybackAccelerated && (!activePlaybackIsSoftware || activeUhdSwTier < 2)) {
                            val reqStrategy = lastActivePlayRequest?.decodeStrategy ?: DecodeStrategy.AUTO
                            if (reqStrategy != DecodeStrategy.HARDWARE) {
                                triggerAdaptiveUhdSwRestart(gen = gen, targetTier = 2, reason = "Accelerate 4K stream ${w}x${h}")
                            } else {
                                mediaPlayer?.let { mp -> applyCappedUhdVoutWindowIfNeeded(mp, maxEdgeCapPx = 960) }
                            }
                        } else if (activePlaybackIsSoftware && !activePlaybackUsedUhdSwProfile) {
                            // Unprobed/streamed 4K video started in full-quality SW profile: switch smoothly to UHD SW Stage 1
                            triggerAdaptiveUhdSwRestart(gen = gen, targetTier = 1, reason = "discovered ${w}x${h} stream in SW mode")
                        } else if (!activePlaybackIsSoftware && lastKnownPlaying) {
                            scheduleUhdHealthWatchdog(gen)
                        }
                    }
                }
                mainHandler.post {
                    if (!isReleased && gen == playbackGeneration.get()) {
                        callbacks?.onVideoSizeChanged(w, h)
                        if (fps in 20f..125f) {
                            applySeamlessDisplayRefreshRate(fps)
                        }
                    }
                }
            }
            publishChaptersOnWorker(gen, mp)
        }
    }

    private fun cancelUhdWatchdog() {
        uhdWatchdogEarlyRunnable?.let { mainHandler.removeCallbacks(it) }
        uhdWatchdogEarlyRunnable = null
        uhdWatchdogBaselineRunnable?.let { mainHandler.removeCallbacks(it) }
        uhdWatchdogBaselineRunnable = null
        uhdWatchdogStatsRunnable?.let { mainHandler.removeCallbacks(it) }
        uhdWatchdogStatsRunnable = null
    }

    private fun uhdBufferCapForTier(tier: Int): Int = when {
        tier >= 3 -> 720
        tier == 2 -> 960
        else -> 1280
    }

    private fun readMediaStatsOnWorker(mp: MediaPlayer): Triple<Int, Int, Int>? {
        val mediaRef = runCatching { mp.media }.getOrNull() ?: return null
        val stats = try {
            runCatching { mediaRef.stats }.getOrNull()
        } finally {
            runCatching { mediaRef.release() }
        } ?: return null
        return Triple(stats.decodedVideo, stats.displayedPictures, stats.lostPictures)
    }

    private fun scheduleUhdHealthWatchdog(gen: Long) {
        if (isReleased || !currentItemIsVideo || gen != playbackGeneration.get()) return
        val req = lastActivePlayRequest ?: return
        val canAutoFallbackFromHw = !activePlaybackIsSoftware &&
            req.decodeStrategy == DecodeStrategy.AUTO &&
            hasAutoFallbackSwForGen != gen
        val canEscalateUhdSw = activePlaybackIsSoftware &&
            activePlaybackIsHeavyUhd &&
            activeUhdSwTier in 1..2 &&
            hasEscalatedUhdSwTierForGen != gen
        if (!canAutoFallbackFromHw && !canEscalateUhdSw) return

        cancelUhdWatchdog()

        if (canAutoFallbackFromHw) {
            val earlyCheck = Runnable {
                uhdWatchdogEarlyRunnable = null
                if (isReleased || gen != playbackGeneration.get() || !lastKnownPlaying) return@Runnable
                if (!activePlaybackIsHeavyUhd || activePlaybackIsSoftware) return@Runnable
                if (firstFrameDispatchedForGen != gen || voutReadyForGen != gen) {
                    triggerAdaptiveUhdSwRestart(gen = gen, targetTier = 1, reason = "4K HW stalled before first frame")
                }
            }
            uhdWatchdogEarlyRunnable = earlyCheck
            mainHandler.postDelayed(earlyCheck, 1800L)
        }

        // Capture a clean delta baseline after initial seek/warmup so opaque HW stalls & low-FPS slideshows are measured accurately
        val baselineCapture = Runnable {
            uhdWatchdogBaselineRunnable = null
            if (isReleased || gen != playbackGeneration.get() || !lastKnownPlaying) return@Runnable
            if (!activePlaybackIsHeavyUhd) return@Runnable
            postToWorker {
                if (isReleased || gen != playbackGeneration.get() || !lastKnownPlaying) return@postToWorker
                val mp = mediaPlayer ?: return@postToWorker
                val triple = readMediaStatsOnWorker(mp) ?: return@postToWorker
                uhdStatsBaselineWallMs = SystemClock.elapsedRealtime()
                uhdStatsBaselineDecoded = triple.first
                uhdStatsBaselineDisplayed = triple.second
                uhdStatsBaselineLost = triple.third
            }
        }
        uhdWatchdogBaselineRunnable = baselineCapture
        mainHandler.postDelayed(baselineCapture, 1000L)

        val statsCheck = Runnable {
            uhdWatchdogStatsRunnable = null
            if (isReleased || gen != playbackGeneration.get() || !lastKnownPlaying) return@Runnable
            if (!activePlaybackIsHeavyUhd) return@Runnable
            postToWorker {
                if (isReleased || gen != playbackGeneration.get() || !lastKnownPlaying) return@postToWorker
                val mp = mediaPlayer ?: return@postToWorker
                val current = readMediaStatsOnWorker(mp) ?: return@postToWorker
                val nowMs = SystemClock.elapsedRealtime()
                val elapsedSec = if (uhdStatsBaselineWallMs > 0L) {
                    ((nowMs - uhdStatsBaselineWallMs).coerceAtLeast(800L)) / 1000.0
                } else {
                    2.2
                }
                val deltaDecoded = (current.first - uhdStatsBaselineDecoded).coerceAtLeast(0)
                val deltaDisplayed = (current.second - uhdStatsBaselineDisplayed).coerceAtLeast(0)
                val deltaLost = (current.third - uhdStatsBaselineLost).coerceAtLeast(0)
                val effectiveFps = maxOf(deltaDecoded, deltaDisplayed).toDouble() / elapsedSec

                if (!activePlaybackIsSoftware && req.decodeStrategy == DecodeStrategy.AUTO && hasAutoFallbackSwForGen != gen) {
                    val hwChoking = (deltaDecoded <= 1 && deltaDisplayed <= 1) ||
                        deltaLost >= 6 ||
                        (deltaDisplayed > 0 && deltaLost * 3 >= deltaDisplayed) ||
                        (deltaDecoded > 0 && effectiveFps < 11.5)
                    if (hwChoking) {
                        mainHandler.post {
                            triggerAdaptiveUhdSwRestart(
                                gen = gen,
                                targetTier = 1,
                                reason = "4K HW stuttering (dDec=$deltaDecoded, dDisp=$deltaDisplayed, dLost=$deltaLost, fps=${"%.1f".format(effectiveFps)})"
                            )
                        }
                    }
                } else if (activePlaybackIsSoftware && activeUhdSwTier == 1 && hasEscalatedUhdSwTierForGen != gen) {
                    val swTier1Choking = (deltaDecoded == 0 && deltaDisplayed == 0) ||
                        deltaLost >= 10 ||
                        (deltaDisplayed > 0 && deltaLost * 2 >= deltaDisplayed) ||
                        (deltaDecoded > 0 && effectiveFps < 13.0)
                    if (swTier1Choking) {
                        mainHandler.post {
                            triggerAdaptiveUhdSwRestart(
                                gen = gen,
                                targetTier = 2,
                                reason = "4K SW Tier 1 low fps/drops (dDec=$deltaDecoded, dDisp=$deltaDisplayed, dLost=$deltaLost, fps=${"%.1f".format(effectiveFps)})"
                            )
                        }
                    }
                } else if (activePlaybackIsSoftware && activeUhdSwTier == 2 && hasEscalatedUhdSwTierForGen != gen) {
                    val swTier2Choking = (deltaDecoded == 0 && deltaDisplayed == 0) ||
                        deltaLost >= 12 ||
                        (deltaDisplayed > 0 && deltaLost * 2 >= deltaDisplayed) ||
                        (deltaDecoded > 0 && effectiveFps < 10.5)
                    if (swTier2Choking) {
                        mainHandler.post {
                            triggerAdaptiveUhdSwRestart(
                                gen = gen,
                                targetTier = 3,
                                reason = "4K SW Tier 2 low fps/drops (dDec=$deltaDecoded, dDisp=$deltaDisplayed, dLost=$deltaLost, fps=${"%.1f".format(effectiveFps)})"
                            )
                        }
                    }
                }
            }
        }
        uhdWatchdogStatsRunnable = statsCheck
        mainHandler.postDelayed(statsCheck, if (activePlaybackIsSoftware) 3400L else 3200L)
    }

    private fun triggerAdaptiveUhdSwRestart(gen: Long, targetTier: Int, reason: String) {
        if (isReleased || gen != playbackGeneration.get()) return
        val baseReq = lastActivePlayRequest ?: return
        val clampedTier = targetTier.coerceIn(1, 3)
        if (clampedTier == 1) {
            if (hasAutoFallbackSwForGen == gen && activePlaybackUsedUhdSwProfile) return
            hasAutoFallbackSwForGen = gen
        } else {
            if (hasEscalatedUhdSwTierForGen == gen && activeUhdSwTier >= clampedTier) return
            hasEscalatedUhdSwTierForGen = gen
        }
        cancelUhdWatchdog()
        val resumePos = lastKnownPositionMs.coerceAtLeast(0L)
        val newGen = playbackGeneration.incrementAndGet()
        uhdStatsBaselineWallMs = 0L
        if (clampedTier == 1) {
            hasAutoFallbackSwForGen = newGen
        } else {
            hasAutoFallbackSwForGen = newGen
            if (clampedTier >= 3) {
                hasEscalatedUhdSwTierForGen = newGen
            }
        }
        val upgradedReq = baseReq.copy(
            generation = newGen,
            startPositionMs = resumePos,
            decodeStrategy = DecodeStrategy.SOFTWARE,
            autoPlay = true,
            uhdSwTier = clampedTier,
            forceHeavyUhdProfile = true
        )
        lastActivePlayRequest = upgradedReq
        voutReadyForGen = -1L
        playingReadyForGen = -1L
        firstFrameDispatchedForGen = -1L
        AppLogger.log("INFO", "PlaybackEngine", "Auto-switching to smooth 4K SW Tier $clampedTier at ${resumePos}ms ($reason)")
        dispatchMediaPlayToWorker(upgradedReq)
    }

    private tailrec fun findActivity(ctx: Context?): Activity? = when (ctx) {
        is Activity -> ctx
        is ContextWrapper -> findActivity(ctx.baseContext)
        else -> null
    }

    private fun applySeamlessDisplayRefreshRate(videoFps: Float) {
        if (kotlin.math.abs(videoFps - lastAppliedDisplayRefreshHz) < 0.25f) return
        val layout = attachedLayoutRef?.get() ?: desiredLayoutRef?.get() ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val surfaceView = findSurfaceViewRecursive(layout)
                val surface = surfaceView?.holder?.surface
                if (surface != null && surface.isValid) {
                    surface.setFrameRate(
                        videoFps,
                        Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE
                    )
                    lastAppliedDisplayRefreshHz = videoFps
                }
            }
        }
    }

    private fun resetDisplayRefreshRate() {
        if (lastAppliedDisplayRefreshHz <= 0f) return
        lastAppliedDisplayRefreshHz = 0f
        val layout = attachedLayoutRef?.get() ?: desiredLayoutRef?.get() ?: return
        val activity = findActivity(layout.context) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val lp = activity.window.attributes
                if (lp.preferredDisplayModeId != 0) {
                    lp.preferredDisplayModeId = 0
                    activity.window.attributes = lp
                }
            }
        }
    }

    private fun findSurfaceViewRecursive(view: View?): SurfaceView? {
        if (view == null) return null
        if (view is SurfaceView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findSurfaceViewRecursive(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private fun clearPendingLayoutAttachListener() {
        val listener = pendingAttachListener
        val view = pendingLayoutRef?.get()
        if (listener != null && view != null) {
            runCatching { view.removeOnAttachStateChangeListener(listener) }
        }
        pendingAttachListener = null
        pendingLayoutRef = null
    }

    private fun cancelPendingPlayFallback() {
        pendingPlayFallbackRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingPlayFallbackRunnable = null
    }

    @Volatile
    private var desiredLayoutRef: WeakReference<VLCVideoLayout>? = null
    @Volatile
    private var desiredEmbeddedSubtitles: Boolean = true
    @Volatile
    private var desiredUseTextureView: Boolean = true
    @Volatile
    private var attachedUseTextureView: Boolean = true

    fun preWarm() {
        if (isReleased || nativeLinkFailed || mediaPlayer != null) return
        postToWorker {
            if (!isReleased && ensureInitializedSync()) {
                mainHandler.post {
                    if (isReleased) return@post
                    val layout = desiredLayoutRef?.get()
                    if (layout != null && currentItemIsVideo) {
                        attachVideoLayoutOnMain(layout, desiredEmbeddedSubtitles, desiredUseTextureView)
                    } else if (!currentItemIsVideo) {
                        flushPendingVideoPlayIfAny()
                    }
                }
            }
        }
    }

    fun attachVideoLayout(
        layout: VLCVideoLayout?,
        enableEmbeddedSubtitles: Boolean = true,
        useTextureView: Boolean = true
    ) {
        if (isReleased || layout == null) return
        restoreStandardStreamsToDevNull()
        runOnMain {
            if (isReleased) return@runOnMain
            desiredLayoutRef = WeakReference(layout)
            desiredEmbeddedSubtitles = enableEmbeddedSubtitles
            desiredUseTextureView = useTextureView
            if (mediaPlayer == null) {
                // Initialize LibVLC on worker first, then attach once ready on main thread
                preWarm()
                return@runOnMain
            }
            attachVideoLayoutOnMain(layout, enableEmbeddedSubtitles, useTextureView)
        }
    }

    private val vlcVoutCallback: IVLCVout.Callback by lazy {
        object : IVLCVout.Callback {
            override fun onSurfacesCreated(vlcVout: IVLCVout) {
                surfacesCreated = true
                runOnMain {
                    if (!isReleased) {
                        syncVideoViewportLayout()
                        applyAspectRatio(currentAspectRatio)
                        if (activePlaybackUsedUhdSwProfile || activePlaybackAccelerated) {
                            mediaPlayer?.let { mp ->
                                val capPx = if (activePlaybackUsedUhdSwProfile) {
                                    uhdBufferCapForTier(activeUhdSwTier)
                                } else if (activePlaybackIsHeavyUhd) {
                                    960
                                } else {
                                    1080
                                }
                                applyCappedUhdVoutWindowIfNeeded(mp, maxEdgeCapPx = capPx)
                            }
                        }
                        flushPendingVideoPlayIfAny()
                    }
                }
            }

            override fun onSurfacesDestroyed(vlcVout: IVLCVout) {
                surfacesCreated = false
            }
        }
    }

    private fun isSurfaceLive(layout: VLCVideoLayout?): Boolean {
        if (layout == null || !layout.isAttachedToWindow) return false
        if (surfacesCreated) return true
        return if (attachedUseTextureView) {
            findTextureViewRecursive(layout)?.isAvailable == true
        } else {
            findSurfaceViewRecursive(layout)?.holder?.surface?.isValid == true
        }
    }

    private fun attachVideoLayoutOnMain(
        layout: VLCVideoLayout,
        enableEmbeddedSubtitles: Boolean,
        useTextureView: Boolean
    ) {
        if (isReleased) return
        val mp = mediaPlayer ?: return
        val previous = attachedLayoutRef?.get()
        if (previous === layout &&
            attachedUseTextureView == useTextureView &&
            runCatching { mp.vlcVout.areViewsAttached() }.getOrDefault(false)
        ) {
            if (isSurfaceLive(layout)) {
                flushPendingVideoPlayIfAny()
            } else if (pendingPlayRequest != null) {
                scheduleSurfaceReadyPoll(layout)
            }
            return
        }

        clearPendingLayoutAttachListener()

        if (!layout.isAttachedToWindow) {
            pendingLayoutRef = WeakReference(layout)
            val listener = object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    v.removeOnAttachStateChangeListener(this)
                    if (pendingAttachListener === this) {
                        pendingAttachListener = null
                        pendingLayoutRef = null
                    }
                    if (!isReleased) {
                        attachViewsInternal(layout, enableEmbeddedSubtitles, useTextureView)
                    }
                }

                override fun onViewDetachedFromWindow(v: View) = Unit
            }
            pendingAttachListener = listener
            layout.addOnAttachStateChangeListener(listener)
            return
        }

        attachViewsInternal(layout, enableEmbeddedSubtitles, useTextureView)
    }

    private fun scheduleSurfaceReadyPoll(layout: VLCVideoLayout) {
        fun pollSurfaceReady(attempt: Int) {
            if (isReleased || pendingPlayRequest == null || attachedLayoutRef?.get() !== layout) return
            if (isSurfaceLive(layout)) {
                flushPendingVideoPlayIfAny()
            } else if (attempt < 15 && layout.isAttachedToWindow) {
                layout.postDelayed({ pollSurfaceReady(attempt + 1) }, 40L)
            } else if (layout.isAttachedToWindow && runCatching { mediaPlayer?.vlcVout?.areViewsAttached() == true }.getOrDefault(false)) {
                // Surface is attached even if availability callback was missed; start playback instead of stalling
                flushPendingVideoPlayIfAny()
            }
        }
        layout.postDelayed({ pollSurfaceReady(0) }, 35L)
    }

    private fun attachViewsInternal(
        layout: VLCVideoLayout,
        enableEmbeddedSubtitles: Boolean,
        useTextureView: Boolean
    ) {
        if (isReleased || !layout.isAttachedToWindow) return
        val mp = mediaPlayer ?: return

        val previous = attachedLayoutRef?.get()
        if (previous === layout &&
            attachedUseTextureView == useTextureView &&
            runCatching { mp.vlcVout.areViewsAttached() }.getOrDefault(false)
        ) {
            if (isSurfaceLive(layout)) {
                flushPendingVideoPlayIfAny()
            } else if (pendingPlayRequest != null) {
                scheduleSurfaceReadyPoll(layout)
            }
            return
        }

        detachVideoOutputInline()

        // Register IVLCVout callback BEFORE attachViews so we never miss onSurfacesCreated.
        runCatching {
            mp.vlcVout.removeCallback(vlcVoutCallback)
            mp.vlcVout.addCallback(vlcVoutCallback)
        }

        var actualTexture = useTextureView
        val attached = try {
            mp.attachViews(layout, null, enableEmbeddedSubtitles, useTextureView)
            true
        } catch (t: Throwable) {
            AppLogger.log("WARN", "PlaybackEngine", "Surface attach (texture=$useTextureView) failed, retrying fallback: ${t.message}")
            actualTexture = !useTextureView
            try {
                mp.attachViews(layout, null, enableEmbeddedSubtitles, actualTexture)
                true
            } catch (fallbackErr: Throwable) {
                AppLogger.log("WARN", "PlaybackEngine", "Failed to attach video layout: ${fallbackErr.message}")
                false
            }
        }

        if (attached) {
            attachedLayoutRef = WeakReference(layout)
            attachedUseTextureView = actualTexture
            applyAspectRatio(currentAspectRatio)
            if (isSurfaceLive(layout)) {
                flushPendingVideoPlayIfAny()
            } else if (pendingPlayRequest != null) {
                scheduleSurfaceReadyPoll(layout)
            }
        } else {
            runCatching { mp.vlcVout.removeCallback(vlcVoutCallback) }
        }
    }

    private fun flushPendingVideoPlayIfAny() {
        val pending = pendingPlayRequest ?: return
        pendingPlayRequest = null
        cancelPendingPlayFallback()
        if (pending.generation == playbackGeneration.get()) {
            dispatchMediaPlayToWorker(pending)
        }
    }

    fun detachVideoLayout(layout: VLCVideoLayout?) {
        runOnMain {
            if (layout != null && desiredLayoutRef?.get() === layout) {
                desiredLayoutRef = null
            }
            if (layout != null && pendingLayoutRef?.get() === layout) {
                clearPendingLayoutAttachListener()
            }
            if (layout != null && attachedLayoutRef?.get() !== layout) {
                return@runOnMain
            }
            detachVideoOutputInline()
        }
    }

    private fun detachVideoOutputInline() {
        clearPendingLayoutAttachListener()
        attachedLayoutRef = null
        surfacesCreated = false
        runCatching {
            val mp = mediaPlayer ?: return
            runCatching { mp.vlcVout.removeCallback(vlcVoutCallback) }
            if (mp.vlcVout.areViewsAttached()) {
                mp.detachViews()
            }
        }
    }

    fun detachVideoOutput() {
        runOnMain {
            desiredLayoutRef = null
            detachVideoOutputInline()
        }
    }

    fun findAttachedTextureView(): TextureView? {
        val layout = attachedLayoutRef?.get() ?: return null
        return findTextureViewRecursive(layout)
    }

    private fun findTextureViewRecursive(view: View): TextureView? {
        if (view is TextureView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findTextureViewRecursive(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    fun currentUri(): String? = lastActivePlayRequest?.uriString

    fun play(
        uriString: String,
        startPositionMs: Long = 0L,
        decodeStrategy: DecodeStrategy = DecodeStrategy.AUTO,
        autoPlay: Boolean = true,
        videoLayout: VLCVideoLayout? = attachedLayoutRef?.get() ?: desiredLayoutRef?.get(),
        httpHeaders: Map<String, String> = emptyMap(),
        enableEmbeddedSubtitles: Boolean = true,
        isVideo: Boolean = true,
        lowLatencyShortMode: Boolean = false,
        accelerateSmoothVideo: Boolean = accelerateSmoothVideoEnabled
    ): Boolean {
        if (isReleased || nativeLinkFailed) return false

        val gen = playbackGeneration.incrementAndGet()
        cancelPendingPlayFallback()
        cancelUhdWatchdog()
        pendingPlayRequest = null
        currentItemIsVideo = isVideo
        activeLowLatencyShortMode = lowLatencyShortMode
        activePlaybackIsHeavyUhd = false
        activePlaybackIsSoftware = decodeStrategy == DecodeStrategy.SOFTWARE
        activePlaybackUsedUhdSwProfile = false
        activePlaybackAccelerated = accelerateSmoothVideo && isVideo
        activeUhdSwTier = if (accelerateSmoothVideo) 2 else 1
        hasAutoFallbackSwForGen = -1L
        hasEscalatedUhdSwTierForGen = -1L
        uhdStatsBaselineWallMs = 0L
        lastKnownPositionMs = startPositionMs.coerceAtLeast(0L)
        lastKnownDurationMs = 0L
        lastKnownPlaying = false
        voutReadyForGen = -1L
        playingReadyForGen = -1L
        firstFrameDispatchedForGen = -1L
        lastPublishedChaptersKey = ""
        coalescedSeekMs.set(-1L)

        val request = PendingPlayRequest(
            generation = gen,
            uriString = uriString,
            startPositionMs = startPositionMs,
            decodeStrategy = decodeStrategy,
            autoPlay = autoPlay,
            httpHeaders = httpHeaders,
            enableEmbeddedSubtitles = enableEmbeddedSubtitles,
            isVideo = isVideo,
            uhdSwTier = if (accelerateSmoothVideo) 2 else 1,
            lowLatencyShortMode = lowLatencyShortMode,
            accelerateSmoothVideo = accelerateSmoothVideo
        )
        lastActivePlayRequest = request
        hasRetriedResilientFallback = false

        if (!isVideo) {
            // Audio playback: detach stale video surface on Main Thread, then open/play on worker
            detachVideoOutput()
            dispatchMediaPlayToWorker(request)
            return true
        }

        // Video playback: record pending request BEFORE attempting attach so attachViewsInternal can flush it immediately
        pendingPlayRequest = request

        if (videoLayout != null) {
            attachVideoLayout(
                layout = videoLayout,
                enableEmbeddedSubtitles = enableEmbeddedSubtitles,
                useTextureView = desiredUseTextureView
            )
        } else if (mediaPlayer == null) {
            preWarm()
        }

        val mp = mediaPlayer
        val attachedLayout = attachedLayoutRef?.get()
        val layoutReady = mp != null &&
            isSurfaceLive(attachedLayout) &&
            runCatching { mp.vlcVout.areViewsAttached() }.getOrDefault(false)

        if (layoutReady) {
            flushPendingVideoPlayIfAny()
            return true
        }

        // Self-rescheduling safety fallback so cold-start LibVLC init or delayed surface creation NEVER stalls single-click playback
        schedulePendingPlayFallback(request, attempt = 0)
        return true
    }

    private fun schedulePendingPlayFallback(request: PendingPlayRequest, attempt: Int) {
        cancelPendingPlayFallback()
        val delayMs = if (attempt == 0) 350L else 250L
        val fallback = Runnable {
            val req = pendingPlayRequest ?: return@Runnable
            if (req.generation != playbackGeneration.get() || isReleased) return@Runnable

            val mp = mediaPlayer
            if (mp == null) {
                // Native LibVLC still warming up on cold start — keep polling rather than dropping the click
                if (attempt < 14) {
                    preWarm()
                    schedulePendingPlayFallback(req, attempt + 1)
                } else {
                    pendingPlayRequest = null
                    pendingPlayFallbackRunnable = null
                    dispatchMediaPlayToWorker(req)
                }
                return@Runnable
            }

            val waitingLayout = desiredLayoutRef?.get()
            if (waitingLayout != null && waitingLayout.isAttachedToWindow) {
                val alreadyAttached = attachedLayoutRef?.get() === waitingLayout &&
                    attachedUseTextureView == desiredUseTextureView &&
                    runCatching { mp.vlcVout.areViewsAttached() }.getOrDefault(false)
                if (!alreadyAttached) {
                    attachVideoLayoutOnMain(waitingLayout, req.enableEmbeddedSubtitles, desiredUseTextureView)
                    if (pendingPlayRequest != null && attempt < 10) {
                        schedulePendingPlayFallback(req, attempt + 1)
                    }
                    return@Runnable
                }
                // Already attached: flush immediately instead of waiting forever for a missed callback
                flushPendingVideoPlayIfAny()
                return@Runnable
            }

            // Waiting for Compose AndroidView to mount VLCVideoLayout on the next frame
            if (attempt < 4) {
                schedulePendingPlayFallback(req, attempt + 1)
                return@Runnable
            }

            pendingPlayRequest = null
            pendingPlayFallbackRunnable = null
            dispatchMediaPlayToWorker(req)
        }
        pendingPlayFallbackRunnable = fallback
        mainHandler.postDelayed(fallback, delayMs)
    }

    private fun dispatchMediaPlayToWorker(
        request: PendingPlayRequest,
        forceAvformatResilient: Boolean = false
    ) {
        postToWorker {
            if (isReleased || request.generation != playbackGeneration.get()) return@postToWorker
            if (!ensureInitializedSync()) {
                mainHandler.post {
                    if (!isReleased && request.generation == playbackGeneration.get()) {
                        callbacks?.onBufferingChanged(false)
                        callbacks?.onPlayingChanged(false)
                        callbacks?.onError("Playback engine unavailable on this device.")
                    }
                }
                return@postToWorker
            }

            // Stop any previous media cleanly on the worker before binding the new Media
            stopNativePlayerOnWorker()

            if (isReleased || request.generation != playbackGeneration.get()) return@postToWorker
            val started = startMediaPlaybackOnWorker(request, forceAvformatResilient)
            if (!started) {
                mainHandler.post {
                    if (!isReleased && request.generation == playbackGeneration.get()) {
                        callbacks?.onBufferingChanged(false)
                        callbacks?.onPlayingChanged(false)
                        callbacks?.onError("Unable to open this media file. Please verify the file or format.")
                    }
                }
            }
        }
    }

    private fun startMediaPlaybackOnWorker(
        request: PendingPlayRequest,
        forceAvformatResilient: Boolean = false
    ): Boolean {
        if (isReleased || request.generation != playbackGeneration.get()) return false
        val vlc = libVlc ?: return false
        val mp = mediaPlayer ?: return false

        var media: Media? = null
        return try {
            media = createMedia(vlc, request.uriString) ?: return false
            if (isReleased || request.generation != playbackGeneration.get()) {
                runCatching { media.release() }
                closeActiveDescriptors()
                return false
            }

            val lowerUri = request.uriString.lowercase()
            val isNetworkStream = lowerUri.startsWith("http://") ||
                lowerUri.startsWith("https://") ||
                lowerUri.startsWith("rtsp://") ||
                lowerUri.startsWith("rtmp://") ||
                lowerUri.startsWith("mms://")
            val looksPartial = lowerUri.endsWith(".part") || lowerUri.endsWith(".kcpart") ||
                lowerUri.endsWith(".tmp") || lowerUri.endsWith(".crdownload") ||
                lowerUri.endsWith(".partial") || lowerUri.endsWith(".download")
            val isZipStream = ZipMediaStreamServer.isZipMediaUri(request.uriString)

            // Fast worker-side stream probe for local videos (skipped in lowLatencyShortMode to avoid open stall;
            // queryVideoMetadataOnWorker + adaptive UHD watchdog handle 4K dynamically after instant first frame).
            val probedSpec = if (request.isVideo && !request.lowLatencyShortMode && !isNetworkStream && !isZipStream) {
                probeVideoSpecOnWorker(request.uriString)
            } else {
                null
            }
            val useAccelerate = request.isVideo && (request.accelerateSmoothVideo || accelerateSmoothVideoEnabled)
            val isHeavyUhdVideo = request.forceHeavyUhdProfile || (probedSpec?.isUhdOrHeavy == true)
            val autoNeedsSwForUhd = request.isVideo &&
                request.decodeStrategy == DecodeStrategy.AUTO &&
                isHeavyUhdVideo &&
                (useAccelerate || (probedSpec != null && !isHardwareDecoderSupported(probedSpec)))

            val effectiveDecodeStrategy = if (autoNeedsSwForUhd) {
                AppLogger.log(
                    "INFO",
                    "PlaybackEngine",
                    if (useAccelerate) {
                        "Accelerate Smooth 4K active for ${probedSpec?.width ?: 0}x${probedSpec?.height ?: 0}; using optimized SW tier."
                    } else {
                        "Device HW codec does not support ${probedSpec?.width}x${probedSpec?.height} (${probedSpec?.mime.orEmpty().ifBlank { "unknown" }}); switching to smooth 4K SW mode."
                    }
                )
                DecodeStrategy.SOFTWARE
            } else {
                request.decodeStrategy
            }

            if (request.isVideo) {
                when (effectiveDecodeStrategy) {
                    DecodeStrategy.AUTO -> media.setHWDecoderEnabled(true, false)
                    DecodeStrategy.HARDWARE -> media.setHWDecoderEnabled(true, true)
                    DecodeStrategy.SOFTWARE -> media.setHWDecoderEnabled(false, false)
                }
            }

            val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
            val usingSoftwareVideo = request.isVideo && effectiveDecodeStrategy == DecodeStrategy.SOFTWARE
            val useUhdSwProfile = usingSoftwareVideo && (isHeavyUhdVideo || useAccelerate)
            val uhdTier = if (useAccelerate) maxOf(request.uhdSwTier, 2).coerceIn(1, 3) else request.uhdSwTier.coerceIn(1, 3)

            activePlaybackIsHeavyUhd = isHeavyUhdVideo
            activePlaybackIsSoftware = usingSoftwareVideo
            activePlaybackUsedUhdSwProfile = useUhdSwProfile
            activePlaybackAccelerated = useAccelerate
            activeUhdSwTier = uhdTier

            if (request.isVideo) {
                val effectiveIsHw = !usingSoftwareVideo
                mainHandler.post {
                    if (!isReleased && request.generation == playbackGeneration.get()) {
                        callbacks?.onEffectiveDecoderChanged(isHardware = effectiveIsHw)
                    }
                }
            }

            val fileCacheMs = when {
                forceAvformatResilient || looksPartial -> 1600
                useUhdSwProfile -> 2400
                request.lowLatencyShortMode -> 60
                usingSoftwareVideo -> 900
                else -> 600
            }
            val networkCacheMs = when {
                isNetworkStream -> 2200
                request.lowLatencyShortMode -> 300
                isZipStream -> 700
                else -> 800
            }
            media.addOption(":file-caching=$fileCacheMs")
            media.addOption(":network-caching=$networkCacheMs")
            media.addOption(":live-caching=${if (request.lowLatencyShortMode) 80 else 600}")
            media.addOption(":drop-late-frames")
            if (request.lowLatencyShortMode || useAccelerate) {
                media.addOption(":avcodec-fast")
            }
            val usedDirectStartTime = request.lowLatencyShortMode && request.isVideo && request.startPositionMs >= 500L
            if (usedDirectStartTime) {
                val startSec = String.format(java.util.Locale.US, "%.2f", request.startPositionMs / 1000.0)
                media.addOption(":start-time=$startSec")
            }

            if (usingSoftwareVideo) {
                if (useUhdSwProfile) {
                    // 3-Tier Adaptive 4K/UHD & Accelerate software profile:
                    // - Skips heavy in-loop deblocking (`skiploopfilter=4`) & non-reference B-frame work while allowing
                    //   VLC to skip late frames cleanly so video stays synced and fluid without freezing.
                    // - Caps output SurfaceHolder buffer via hardware scaler (`1280px` Tier 1, `960px` Tier 2, `720px` Tier 3)
                    //   to eliminate software scaling & pixel-copy bottlenecks on low-end GPUs.
                    val threadsForTier = if (uhdTier >= 3) 4 else cpuCores.coerceIn(4, 6)
                    val skipFrameForTier = if (uhdTier >= 2) 2 else 1
                    val skipIdctForTier = when {
                        uhdTier >= 3 -> 3
                        uhdTier == 2 -> 2
                        else -> 1
                    }
                    media.addOption(":avcodec-hw=none")
                    media.addOption(":avcodec-threads=$threadsForTier")
                    media.addOption(":avcodec-fast")
                    media.addOption(":avcodec-hurry-up")
                    media.addOption(":avcodec-skiploopfilter=4")
                    media.addOption(":avcodec-skip-frame=$skipFrameForTier")
                    media.addOption(":avcodec-skip-idct=$skipIdctForTier")
                    media.addOption(":skip-frames")
                    media.addOption(":swscale-mode=0")
                    applyCappedUhdVoutWindowIfNeeded(mp, maxEdgeCapPx = uhdBufferCapForTier(uhdTier))
                } else {
                    // Standard SD/720p/1080p software profile: preserve 100% full visual quality with zero frame/filter skipping
                    media.addOption(":avcodec-threads=${cpuCores.coerceIn(2, 6)}")
                    media.addOption(":avcodec-skiploopfilter=0")
                    media.addOption(":avcodec-skip-frame=0")
                    media.addOption(":avcodec-skip-idct=0")
                    media.addOption(":no-skip-frames")
                    restoreFullVoutWindowIfNeeded(mp)
                }
            } else {
                media.addOption(":avcodec-threads=0")
                if (request.isVideo) {
                    if (useAccelerate) {
                        media.addOption(":avcodec-hurry-up")
                        media.addOption(":avcodec-skiploopfilter=3")
                        media.addOption(":skip-frames")
                        media.addOption(":swscale-mode=0")
                        applyCappedUhdVoutWindowIfNeeded(mp, maxEdgeCapPx = if (isHeavyUhdVideo) 960 else 1080)
                    } else {
                        restoreFullVoutWindowIfNeeded(mp)
                    }
                }
            }

            if (softwareAudioEnabled) {
                // Force software audio decoding (AC3/EAC3/DTS/TrueHD/HE-AAC via FFmpeg) and disable HW passthrough
                media.addOption(":aout=opensles")
                media.addOption(":no-spdif")
            }
            if (forceAvformatResilient || looksPartial) {
                media.addOption(":avcodec-corrupt")
                media.addOption(":avcodec-error-resilience=1")
                media.addOption(":avi-index=1")
                media.addOption(":demux=avformat,any")
                if (!useUhdSwProfile) {
                    media.addOption(":avcodec-fast")
                    media.addOption(":avcodec-skiploopfilter=3")
                    media.addOption(":avcodec-skip-frame=1")
                    media.addOption(":no-skip-frames")
                }
                if (request.isVideo && forceAvformatResilient) {
                    media.setHWDecoderEnabled(false, false)
                }
            }

            request.httpHeaders.entries.forEach { (key, value) ->
                if (key.equals("User-Agent", ignoreCase = true) && value.isNotBlank()) {
                    media.addOption(":http-user-agent=$value")
                } else if (key.equals("Referer", ignoreCase = true) && value.isNotBlank()) {
                    media.addOption(":http-referrer=$value")
                }
            }

            val dspSnapshot = activeDspConfig
            AudioDspEngine.buildVlcMediaAudioOptions(dspSnapshot).forEach { opt ->
                media.addOption(opt)
            }
            lastAppliedStructuralSig = dspSnapshot.structuralFilterSignature()

            pendingSeekMs = if (usedDirectStartTime) 0L else request.startPositionMs.coerceAtLeast(0L)
            pendingAutoPlay = request.autoPlay
            mp.media = media
            // MediaPlayer retains its own native reference; release our local wrapper immediately.
            media.release()
            media = null

            if (isReleased || request.generation != playbackGeneration.get()) {
                runCatching { mp.media = null }
                closeActiveDescriptors()
                return false
            }

            isLoaded = true
            mp.play()
            runCatching { mp.rate = currentSpeed.coerceIn(0.25f, 4.0f) }
            applyEffectiveVolume(mp)
            runCatching { mp.setAudioDigitalOutputEnabled(dspSnapshot.audioPassthroughEnabled) }
            applyCompositeEqualizerOnWorker(mp, dspSnapshot)
            if (request.isVideo) {
                applyAspectRatioOnWorker(mp, currentAspectRatio)
            }
            true
        } catch (e: IOException) {
            runCatching { media?.release() }
            closeActiveDescriptors()
            isLoaded = false
            AppLogger.log("WARN", "PlaybackEngine", "I/O error opening media: ${e.message}")
            false
        } catch (e: SecurityException) {
            runCatching { media?.release() }
            closeActiveDescriptors()
            isLoaded = false
            AppLogger.log("WARN", "PlaybackEngine", "Permission error opening media: ${e.message}")
            false
        } catch (t: OutOfMemoryError) {
            runCatching { media?.release() }
            closeActiveDescriptors()
            isLoaded = false
            AppLogger.log("WARN", "PlaybackEngine", "Out of memory opening media: ${t.message}")
            false
        } catch (t: Throwable) {
            runCatching { media?.release() }
            closeActiveDescriptors()
            isLoaded = false
            AppLogger.log("WARN", "PlaybackEngine", "Error starting playback: ${t.message}")
            false
        }
    }

    private fun probeVideoSpecOnWorker(uriString: String): ProbedVideoSpec? {
        val extractor = MediaExtractor()
        try {
            val trimmed = uriString.trim()
            val uri = Uri.parse(trimmed)
            when {
                trimmed.startsWith("content://", ignoreCase = true) -> {
                    extractor.setDataSource(context, uri, null)
                }
                trimmed.startsWith("file://", ignoreCase = true) -> {
                    val path = uri.path ?: return null
                    extractor.setDataSource(path)
                }
                trimmed.startsWith("/") && File(trimmed).exists() -> {
                    extractor.setDataSource(trimmed)
                }
                else -> return null
            }
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    val w = if (format.containsKey(MediaFormat.KEY_WIDTH)) format.getInteger(MediaFormat.KEY_WIDTH) else 0
                    val h = if (format.containsKey(MediaFormat.KEY_HEIGHT)) format.getInteger(MediaFormat.KEY_HEIGHT) else 0
                    val fps = runCatching {
                        if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                            format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat()
                        } else {
                            0f
                        }
                    }.getOrElse {
                        runCatching { format.getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrDefault(0f)
                    }
                    val profile = runCatching {
                        if (format.containsKey(MediaFormat.KEY_PROFILE)) {
                            format.getInteger(MediaFormat.KEY_PROFILE)
                        } else {
                            -1
                        }
                    }.getOrDefault(-1)
                    val isHdrTransfer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        val transfer = runCatching {
                            if (format.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) {
                                format.getInteger(MediaFormat.KEY_COLOR_TRANSFER)
                            } else {
                                0
                            }
                        }.getOrDefault(0)
                        transfer == MediaFormat.COLOR_TRANSFER_ST2084 ||
                            transfer == MediaFormat.COLOR_TRANSFER_HLG ||
                            format.containsKey(MediaFormat.KEY_HDR_STATIC_INFO)
                    } else {
                        false
                    }
                    val isTenBitProfile = when {
                        mime.equals("video/hevc", ignoreCase = true) ->
                            profile == android.media.MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 ||
                                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                                    profile == android.media.MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10) ||
                                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                                    profile == android.media.MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus)
                        mime.equals("video/avc", ignoreCase = true) ->
                            profile == android.media.MediaCodecInfo.CodecProfileLevel.AVCProfileHigh10
                        else -> false
                    }
                    if (w > 0 && h > 0) {
                        return ProbedVideoSpec(
                            width = w,
                            height = h,
                            mime = mime,
                            fps = fps,
                            profile = profile,
                            isUncertainCodec = false,
                            isHdrOr10Bit = isHdrTransfer || isTenBitProfile
                        )
                    }
                }
            }
        } catch (_: Throwable) {
            // Fall through to MediaMetadataRetriever fallback for containers MediaExtractor doesn't parse (e.g. MKV/AVI/MOV/FLV)
        } finally {
            runCatching { extractor.release() }
        }

        val mmr = MediaMetadataRetriever()
        return try {
            val trimmed = uriString.trim()
            val uri = Uri.parse(trimmed)
            when {
                trimmed.startsWith("content://", ignoreCase = true) -> mmr.setDataSource(context, uri)
                trimmed.startsWith("file://", ignoreCase = true) -> mmr.setDataSource(uri.path ?: return null)
                trimmed.startsWith("/") && File(trimmed).exists() -> mmr.setDataSource(trimmed)
                else -> return null
            }
            val w = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val captureFps = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull() ?: 30f
            if (w > 0 && h > 0) {
                ProbedVideoSpec(
                    width = w,
                    height = h,
                    mime = "",
                    fps = captureFps,
                    profile = -1,
                    isUncertainCodec = true,
                    isHdrOr10Bit = false
                )
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { mmr.release() }
        }
    }

    private fun isHardwareDecoderSupported(spec: ProbedVideoSpec): Boolean {
        if (spec.width <= 0 || spec.height <= 0) return true
        return runCatching {
            val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            val w = maxOf(spec.width, spec.height)
            val h = minOf(spec.width, spec.height)
            val targetFps = spec.fps.takeIf { it in 10f..120f }?.toDouble() ?: 30.0
            if (spec.isUncertainCodec || spec.mime.isBlank()) {
                if (!spec.isUhdOrHeavy) return@runCatching true
                // Container codec unknown (e.g., 4K MKV/WebM/MOV): only trust HW if chip supports both HEVC & AVC at this 4K size/rate
                return@runCatching deviceSupportsHwCodec(codecs, "video/hevc", w, h, targetFps, -1, false) &&
                    deviceSupportsHwCodec(codecs, "video/avc", w, h, targetFps, -1, false)
            }
            deviceSupportsHwCodec(codecs, spec.mime, w, h, targetFps, spec.profile, spec.isHdrOr10Bit)
        }.getOrDefault(true)
    }

    private fun deviceSupportsHwCodec(
        codecs: Array<android.media.MediaCodecInfo>,
        mime: String,
        width: Int,
        height: Int,
        targetFps: Double,
        requiredProfile: Int,
        requireTenBit: Boolean
    ): Boolean {
        return codecs.any { info ->
            if (info.isEncoder) return@any false
            val isHw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                info.isHardwareAccelerated && !info.isSoftwareOnly
            } else {
                val name = info.name.lowercase()
                !name.startsWith("omx.google.") &&
                    !name.startsWith("c2.android.") &&
                    !name.contains("sw") &&
                    !name.contains("ffmpeg")
            }
            if (!isHw) return@any false
            val supportsMime = info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
            if (!supportsMime) return@any false
            val codecCaps = runCatching { info.getCapabilitiesForType(mime) }.getOrNull() ?: return@any false
            val videoCaps = codecCaps.videoCapabilities ?: return@any false
            if (!videoCaps.isSizeSupported(width, height)) return@any false
            val rateSupported = if (targetFps >= 45.0) {
                videoCaps.areSizeAndRateSupported(width, height, targetFps)
            } else {
                videoCaps.areSizeAndRateSupported(width, height, targetFps) ||
                    videoCaps.areSizeAndRateSupported(width, height, 24.0)
            }
            if (!rateSupported) return@any false
            // Verify CTS-benchmarked achievable frame rate when declared by the device (catches OEM chips that exaggerate XML limits)
            val achievableRange = runCatching { videoCaps.getAchievableFrameRatesFor(width, height) }.getOrNull()
            if (achievableRange != null && achievableRange.upper < (targetFps * 0.78)) {
                return@any false
            }
            val profileLevels = codecCaps.profileLevels
            if (requiredProfile > 0 && profileLevels?.isNotEmpty() == true) {
                val profileSupported = profileLevels.any { it.profile == requiredProfile }
                if (!profileSupported) return@any false
            }
            if (requireTenBit && profileLevels?.isNotEmpty() == true) {
                val supports10Bit = when {
                    mime.equals("video/hevc", ignoreCase = true) -> profileLevels.any { pl ->
                        pl.profile == android.media.MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 ||
                            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                                pl.profile == android.media.MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10) ||
                            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                                pl.profile == android.media.MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus)
                    }
                    mime.equals("video/avc", ignoreCase = true) -> profileLevels.any {
                        it.profile == android.media.MediaCodecInfo.CodecProfileLevel.AVCProfileHigh10
                    }
                    else -> true
                }
                if (!supports10Bit) return@any false
            }
            true
        }
    }

    private fun applyCappedUhdVoutWindowIfNeeded(mp: MediaPlayer, maxEdgeCapPx: Int = 1280) {
        if (attachedUseTextureView) return
        val layout = attachedLayoutRef?.get() ?: desiredLayoutRef?.get() ?: return
        runOnMain {
            if (isReleased || attachedUseTextureView) return@runOnMain
            val viewW = layout.width.takeIf { it > 0 } ?: context.resources.displayMetrics.widthPixels
            val viewH = layout.height.takeIf { it > 0 } ?: context.resources.displayMetrics.heightPixels
            val maxEdge = maxOf(viewW, viewH)
            if (maxEdge > maxEdgeCapPx) {
                val scale = maxEdgeCapPx.toFloat() / maxEdge.toFloat()
                val capW = ((viewW * scale).toInt() and 1.inv()).coerceAtLeast(320)
                val capH = ((viewH * scale).toInt() and 1.inv()).coerceAtLeast(320)
                voutWindowCappedForUhd = true
                // Hardware-scaled SurfaceHolder buffer avoids full-resolution software pixel writes
                runCatching { findSurfaceViewRecursive(layout)?.holder?.setFixedSize(capW, capH) }
                runCatching { mp.vlcVout.setWindowSize(capW, capH) }
            }
        }
    }

    private fun restoreFullVoutWindowIfNeeded(mp: MediaPlayer) {
        if (!voutWindowCappedForUhd) return
        val layout = attachedLayoutRef?.get() ?: desiredLayoutRef?.get() ?: return
        runOnMain {
            if (isReleased) return@runOnMain
            val viewW = layout.width.takeIf { it > 0 } ?: context.resources.displayMetrics.widthPixels
            val viewH = layout.height.takeIf { it > 0 } ?: context.resources.displayMetrics.heightPixels
            voutWindowCappedForUhd = false
            runCatching { findSurfaceViewRecursive(layout)?.holder?.setSizeFromLayout() }
            if (viewW > 0 && viewH > 0) {
                runCatching { mp.vlcVout.setWindowSize(viewW, viewH) }
            }
        }
    }

    private fun resolveReadableLocalPath(uri: Uri): String? {
        if (!"content".equals(uri.scheme, ignoreCase = true)) return null
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null
            )?.use { cursor ->
                val colIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                if (colIdx >= 0 && cursor.moveToFirst()) {
                    val path = cursor.getString(colIdx)
                    if (!path.isNullOrBlank()) {
                        val file = File(path)
                        if (file.exists() && file.isFile && file.canRead()) {
                            return@runCatching path
                        }
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun createMedia(vlc: LibVLC, uriString: String): Media? {
        closeActiveDescriptors()
        val trimmed = uriString.trim()
        if (trimmed.isEmpty()) return null

        val uri = Uri.parse(trimmed)
        return when {
            ZipMediaStreamServer.isZipMediaUri(trimmed) -> {
                val httpUrl = ZipMediaStreamServer.resolveToHttpUrl(trimmed) ?: return null
                Media(vlc, Uri.parse(httpUrl)).apply {
                    addOption(":network-caching=700")
                }
            }
            trimmed.startsWith("content://", ignoreCase = true) -> {
                val directPath = resolveReadableLocalPath(uri)
                if (directPath != null) {
                    return Media(vlc, directPath)
                }
                val afd = runCatching { context.contentResolver.openAssetFileDescriptor(uri, "r") }.getOrNull()
                if (afd != null) {
                    activeAfd = afd
                    return Media(vlc, afd)
                }
                val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
                activePfd = pfd
                Media(vlc, pfd.fileDescriptor)
            }
            trimmed.startsWith("file://", ignoreCase = true) -> {
                val filePath = uri.path
                if (!filePath.isNullOrBlank() && File(filePath).exists()) {
                    Media(vlc, filePath)
                } else {
                    Media(vlc, uri)
                }
            }
            trimmed.startsWith("/") && File(trimmed).exists() -> {
                Media(vlc, trimmed)
            }
            else -> {
                Media(vlc, uri)
            }
        }
    }

    private fun closeActiveDescriptors() {
        val afd = activeAfd
        activeAfd = null
        runCatching { afd?.close() }

        val pfd = activePfd
        activePfd = null
        runCatching { pfd?.close() }
    }

    fun resume() {
        if (isReleased) return
        val pending = pendingPlayRequest
        if (pending != null) {
            pendingPlayRequest = pending.copy(autoPlay = true)
            pendingAutoPlay = true
            lastKnownPlaying = true
            return
        }
        if (!isLoaded) return
        pendingAutoPlay = true
        lastKnownPlaying = true
        val gen = playbackGeneration.get()
        postToWorker {
            if (isReleased || gen != playbackGeneration.get() || !isLoaded) return@postToWorker
            runCatching { mediaPlayer?.play() }
        }
    }

    fun pause() {
        if (isReleased) return
        val pending = pendingPlayRequest
        if (pending != null) {
            pendingPlayRequest = pending.copy(autoPlay = false)
            pendingAutoPlay = false
            return
        }
        if (!isLoaded) return
        pendingAutoPlay = false
        lastKnownPlaying = false
        val gen = playbackGeneration.get()
        postToWorker {
            if (isReleased || gen != playbackGeneration.get() || !isLoaded) return@postToWorker
            runCatching { mediaPlayer?.pause() }
        }
    }

    fun isPlaying(): Boolean {
        if (isReleased || !isLoaded) return false
        return lastKnownPlaying
    }

    fun seekTo(positionMs: Long) {
        if (isReleased) return
        val target = positionMs.coerceAtLeast(0L)
        val pending = pendingPlayRequest
        if (pending != null) {
            pendingPlayRequest = pending.copy(startPositionMs = target)
            pendingSeekMs = target
            lastKnownPositionMs = target
            return
        }
        if (!isLoaded) return

        val knownDur = lastKnownDurationMs
        val clamped = if (knownDur > 0L) target.coerceIn(0L, knownDur) else target
        lastKnownPositionMs = clamped

        // Coalesce rapid scrub/seek requests so 10+ hour timelines never back up native seeks
        val hadPendingSeek = coalescedSeekMs.getAndSet(clamped) >= 0L
        if (hadPendingSeek) return

        val gen = playbackGeneration.get()
        postToWorker {
            val seekVal = coalescedSeekMs.getAndSet(-1L)
            if (seekVal < 0L || isReleased || gen != playbackGeneration.get() || !isLoaded) return@postToWorker
            val mp = mediaPlayer ?: return@postToWorker
            val dur = runCatching { mp.length }.getOrDefault(lastKnownDurationMs).coerceAtLeast(0L)
            if (dur > 0L) lastKnownDurationMs = dur
            if (dur <= 0L) {
                pendingSeekMs = seekVal
                return@postToWorker
            }
            val safeTarget = seekVal.coerceIn(0L, dur)
            pendingSeekMs = 0L
            val applied = runCatching {
                mp.time = safeTarget
                true
            }.getOrDefault(false)
            if (!applied) {
                val ratio = (safeTarget.toDouble() / dur.toDouble()).coerceIn(0.0, 1.0).toFloat()
                runCatching { mp.position = ratio }
            }
            lastKnownPositionMs = safeTarget
        }
    }

    fun currentPositionMs(): Long {
        if (isReleased) return lastKnownPositionMs.coerceAtLeast(0L)
        if (!isLoaded) return pendingSeekMs.coerceAtLeast(lastKnownPositionMs).coerceAtLeast(0L)
        return lastKnownPositionMs.coerceAtLeast(0L)
    }

    fun durationMs(): Long {
        if (isReleased || !isLoaded) return 0L
        return lastKnownDurationMs.coerceAtLeast(0L)
    }

    fun setRate(speed: Float) {
        currentSpeed = speed.coerceIn(0.25f, 4.0f)
        if (isReleased || !isLoaded) return
        val gen = playbackGeneration.get()
        postToWorker {
            if (isReleased || gen != playbackGeneration.get() || !isLoaded) return@postToWorker
            runCatching { mediaPlayer?.rate = currentSpeed }
        }
    }

    fun setVolume(volume0To1: Float) {
        currentVolume0To1 = volume0To1.coerceIn(0f, 1f)
        if (isReleased || !isLoaded) return
        val gen = playbackGeneration.get()
        postToWorker {
            if (isReleased || gen != playbackGeneration.get() || !isLoaded) return@postToWorker
            mediaPlayer?.let { applyEffectiveVolume(it) }
        }
    }

    fun setVolumeBoost(boostFactor: Float) {
        currentVolumeBoost = boostFactor.coerceIn(1.0f, 2.0f)
        if (isReleased || !isLoaded) return
        val gen = playbackGeneration.get()
        postToWorker {
            if (isReleased || gen != playbackGeneration.get() || !isLoaded) return@postToWorker
            mediaPlayer?.let { applyEffectiveVolume(it) }
        }
    }

    private fun applyEffectiveVolume(mp: MediaPlayer) {
        val vlcVolume = (currentVolume0To1 * currentVolumeBoost * 100f).toInt().coerceIn(0, 200)
        runCatching { mp.volume = vlcVolume }
    }

    fun setAudioDelayMs(offsetMs: Long) {
        currentAudioDelayMs = offsetMs.coerceIn(-5_000L, 5_000L)
        if (isReleased || !isLoaded) return
        val gen = playbackGeneration.get()
        postToWorker {
            if (isReleased || gen != playbackGeneration.get() || !isLoaded) return@postToWorker
            runCatching { mediaPlayer?.audioDelay = currentAudioDelayMs * 1000L }
        }
    }

    fun setSpuDelayMs(delayMs: Long) {
        currentSpuDelayMs = delayMs.coerceIn(-60_000L, 60_000L)
        if (isReleased || !isLoaded) return
        val gen = playbackGeneration.get()
        postToWorker {
            if (isReleased || gen != playbackGeneration.get() || !isLoaded) return@postToWorker
            runCatching { mediaPlayer?.spuDelay = currentSpuDelayMs * 1000L }
        }
    }

    fun applyDspConfig(config: AudioDspConfig, allowSmoothReload: Boolean = true) {
        activeDspConfig = config
        if (isReleased) return
        val newSig = config.structuralFilterSignature()
        val activeReq = lastActivePlayRequest
        if (allowSmoothReload && isLoaded && activeReq != null && newSig != lastAppliedStructuralSig) {
            lastAppliedStructuralSig = newSig
            val resumePos = currentPositionMs().coerceAtLeast(0L)
            val wasPlaying = isPlaying()
            val updatedReq = activeReq.copy(
                generation = playbackGeneration.incrementAndGet(),
                startPositionMs = resumePos,
                autoPlay = wasPlaying
            )
            lastActivePlayRequest = updatedReq
            dispatchMediaPlayToWorker(updatedReq)
            return
        }
        val gen = playbackGeneration.get()
        postToWorker {
            if (isReleased || gen != playbackGeneration.get()) return@postToWorker
            val mp = mediaPlayer ?: return@postToWorker
            runCatching { mp.setAudioDigitalOutputEnabled(config.audioPassthroughEnabled) }
            applyCompositeEqualizerOnWorker(mp, config)
        }
    }

    private fun applyCompositeEqualizerOnWorker(mp: MediaPlayer, config: AudioDspConfig) {
        runCatching {
            if (!config.hasAnyAcousticEqEffect) {
                if (activeEqualizer != null) {
                    mp.setEqualizer(null)
                    activeEqualizer = null
                }
                return
            }
            val eq = activeEqualizer ?: MediaPlayer.Equalizer.create()
            val bandCount = MediaPlayer.Equalizer.getBandCount()
            val tenBandDb = AudioDspEngine.computeComposite10BandEqDb(config)
            eq.preAmp = AudioDspEngine.computeEqualizerPreAmpDb(tenBandDb.toList())
            for (i in 0 until bandCount) {
                val db = if (i < tenBandDb.size) tenBandDb[i] else 0f
                eq.setAmp(i, db.coerceIn(-20f, 20f))
            }
            activeEqualizer = eq
            mp.setEqualizer(eq)
        }
    }

    fun applyEqualizer(enabled: Boolean, bandsMb: Map<Int, Int>, bassBoostStrength: Int) {
        val updated = activeDspConfig.copy(
            equalizerEnabled = enabled,
            bandLevels = HashMap(bandsMb),
            bassBoostStrength = bassBoostStrength.coerceIn(0, 1000)
        )
        activeDspConfig = updated
        if (isReleased) return
        postToWorker {
            if (isReleased) return@postToWorker
            val mp = mediaPlayer ?: return@postToWorker
            applyCompositeEqualizerOnWorker(mp, updated)
        }
    }

    fun syncVideoViewportLayout() {
        if (isReleased || !currentItemIsVideo) return
        val layout = attachedLayoutRef?.get() ?: desiredLayoutRef?.get() ?: return
        runOnMain {
            if (isReleased || !currentItemIsVideo) return@runOnMain
            val w = layout.width
            val h = layout.height
            if (w <= 0 || h <= 0) return@runOnMain
            enforceCenteredChildLayoutParams(layout)
            val mp = mediaPlayer ?: return@runOnMain
            runCatching {
                if (mp.vlcVout.areViewsAttached() && !voutWindowCappedForUhd) {
                    mp.vlcVout.setWindowSize(w, h)
                }
                mp.updateVideoSurfaces()
            }
        }
    }

    private fun enforceCenteredChildLayoutParams(view: ViewGroup) {
        for (i in 0 until view.childCount) {
            val child = view.getChildAt(i)
            val lp = child.layoutParams as? FrameLayout.LayoutParams
            if (lp != null && lp.gravity != Gravity.CENTER) {
                lp.gravity = Gravity.CENTER
                child.layoutParams = lp
            }
            if (child is ViewGroup) {
                enforceCenteredChildLayoutParams(child)
            }
        }
    }

    fun applyAspectRatio(mode: AspectRatioMode) {
        currentAspectRatio = mode
        if (isReleased || !currentItemIsVideo) return
        postToWorker {
            if (isReleased || !currentItemIsVideo) return@postToWorker
            val mp = mediaPlayer ?: return@postToWorker
            applyAspectRatioOnWorker(mp, mode)
        }
    }

    private fun applyAspectRatioOnWorker(mp: MediaPlayer, mode: AspectRatioMode) {
        runCatching {
            mp.aspectRatio = null
            mp.scale = 0f
            mp.videoScale = when (mode) {
                AspectRatioMode.FIT -> MediaPlayer.ScaleType.SURFACE_BEST_FIT
                AspectRatioMode.FILL -> MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
                AspectRatioMode.STRETCH -> MediaPlayer.ScaleType.SURFACE_FILL
                AspectRatioMode.SIXTEEN_NINE -> MediaPlayer.ScaleType.SURFACE_16_9
                AspectRatioMode.FOUR_THREE -> MediaPlayer.ScaleType.SURFACE_4_3
                AspectRatioMode.ORIGINAL -> MediaPlayer.ScaleType.SURFACE_ORIGINAL
            }
        }
        syncVideoViewportLayout()
    }

    fun selectAudioTrack(trackId: Int) {
        if (isReleased || !isLoaded) return
        val gen = playbackGeneration.get()
        postToWorker {
            if (isReleased || gen != playbackGeneration.get() || !isLoaded) return@postToWorker
            runCatching { mediaPlayer?.audioTrack = trackId }
            publishTracksOnWorker(gen)
        }
    }

    fun setSoftwareAudioEnabled(enabled: Boolean) {
        if (softwareAudioEnabled == enabled) return
        softwareAudioEnabled = enabled
        val activeReq = lastActivePlayRequest ?: return
        if (isReleased || !isLoaded) return
        val resumePos = currentPositionMs().coerceAtLeast(0L)
        val wasPlaying = isPlaying()
        val updatedReq = activeReq.copy(
            generation = playbackGeneration.incrementAndGet(),
            startPositionMs = resumePos,
            autoPlay = wasPlaying
        )
        lastActivePlayRequest = updatedReq
        dispatchMediaPlayToWorker(updatedReq)
    }

    fun addExternalAudioTrack(uri: Uri, onComplete: ((Boolean) -> Unit)? = null) {
        if (isReleased || !isLoaded) {
            onComplete?.invoke(false)
            return
        }
        val gen = playbackGeneration.get()
        postToWorker {
            if (isReleased || gen != playbackGeneration.get() || !isLoaded) {
                mainHandler.post { onComplete?.invoke(false) }
                return@postToWorker
            }
            val mp = mediaPlayer
            if (mp == null) {
                mainHandler.post { onComplete?.invoke(false) }
                return@postToWorker
            }
            val resolvedUri = resolveExternalAudioUriOnWorker(uri)
            val attached = if (resolvedUri != null) {
                runCatching {
                    mp.addSlave(org.videolan.libvlc.interfaces.IMedia.Slave.Type.Audio, resolvedUri, true)
                }.getOrDefault(false)
            } else {
                false
            }
            if (attached) {
                // Allow LibVLC brief time to register the external audio slave before refreshing track list
                runCatching { Thread.sleep(350L) }
                if (!isReleased && gen == playbackGeneration.get()) {
                    publishTracksOnWorker(gen)
                }
            }
            mainHandler.post { onComplete?.invoke(attached) }
        }
    }

    private fun resolveExternalAudioUriOnWorker(uri: Uri): Uri? {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path
            if (!path.isNullOrBlank() && File(path).canRead()) return uri
        }
        return runCatching {
            val extDir = File(context.cacheDir, "kc_ext_audio")
            if (!extDir.exists()) extDir.mkdirs()
            // Clean previous external audio copies to keep cache tiny
            extDir.listFiles()?.forEach { runCatching { it.delete() } }

            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            val guessedExt = when {
                mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
                mime.contains("mp4") || mime.contains("aac") || mime.contains("m4a") -> "m4a"
                mime.contains("ogg") || mime.contains("opus") -> "ogg"
                mime.contains("flac") -> "flac"
                mime.contains("wav") -> "wav"
                mime.contains("ac3") -> "ac3"
                mime.contains("eac3") -> "eac3"
                mime.contains("matroska") || mime.contains("mka") -> "mka"
                else -> "audio"
            }
            val outFile = File(extDir, "ext_track_${System.currentTimeMillis()}.$guessedExt")
            context.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().buffered(32768).use { output ->
                    input.copyTo(output)
                }
            } ?: return@runCatching null
            if (outFile.length() > 0L) Uri.fromFile(outFile) else null
        }.getOrNull() ?: uri
    }

    fun selectSubtitleTrack(trackId: Int) {
        if (isReleased || !isLoaded) return
        val gen = playbackGeneration.get()
        postToWorker {
            if (isReleased || gen != playbackGeneration.get() || !isLoaded) return@postToWorker
            runCatching { mediaPlayer?.spuTrack = trackId }
            publishTracksOnWorker(gen)
        }
    }

    fun disableEmbeddedSubtitles() {
        if (isReleased || !isLoaded) return
        val gen = playbackGeneration.get()
        postToWorker {
            if (isReleased || gen != playbackGeneration.get() || !isLoaded) return@postToWorker
            runCatching {
                val mp = mediaPlayer ?: return@postToWorker
                if (mp.spuTrack != -1) {
                    mp.spuTrack = -1
                }
            }
        }
    }

    private fun publishTracksAsync(gen: Long) {
        postToWorker {
            if (isReleased || gen != playbackGeneration.get()) return@postToWorker
            publishTracksOnWorker(gen)
        }
    }

    private fun publishTracksOnWorker(gen: Long) {
        val mp = mediaPlayer ?: return
        val activeAudioId = runCatching { mp.audioTrack }.getOrDefault(-1)
        val activeSpuId = runCatching { mp.spuTrack }.getOrDefault(-1)

        val audioTracks = runCatching {
            mp.audioTracks
                ?.filter { it.id >= 0 }
                ?.mapIndexed { idx, desc ->
                    AudioTrackInfo(
                        id = "audio_${desc.id}",
                        name = desc.name?.takeIf { it.isNotBlank() } ?: "Audio Track ${idx + 1}",
                        language = "",
                        channels = "",
                        codec = "",
                        index = idx,
                        isSelected = desc.id == activeAudioId,
                        trackId = desc.id,
                        groupIndex = idx,
                        trackIndexInGroup = 0
                    )
                }.orEmpty()
        }.getOrDefault(emptyList())

        val subtitleTracks = runCatching {
            mp.spuTracks
                ?.filter { it.id >= 0 }
                ?.mapIndexed { idx, desc ->
                    SubtitleTrackInfo(
                        id = "sub_${desc.id}",
                        name = desc.name?.takeIf { it.isNotBlank() } ?: "Subtitle ${idx + 1}",
                        language = "",
                        index = idx,
                        isSelected = desc.id == activeSpuId,
                        isExternal = false,
                        trackId = desc.id,
                        groupIndex = idx,
                        trackIndexInGroup = 0
                    )
                }.orEmpty()
        }.getOrDefault(emptyList())

        mainHandler.post {
            if (!isReleased && gen == playbackGeneration.get()) {
                callbacks?.onTracksChanged(audioTracks, subtitleTracks)
            }
        }
    }

    private fun publishChaptersAsync(gen: Long) {
        postToWorker {
            if (isReleased || gen != playbackGeneration.get()) return@postToWorker
            val mp = mediaPlayer ?: return@postToWorker
            publishChaptersOnWorker(gen, mp)
        }
    }

    private fun publishChaptersOnWorker(gen: Long, mp: MediaPlayer) {
        if (!currentItemIsVideo) return
        val extracted = runCatching {
            val raw: Array<MediaPlayer.Chapter> = mp.getChapters(-1)
                ?: mp.getChapters(0)
                ?: return@runCatching emptyList<com.kclab.kcplayer.VideoChapterItem>()
            raw.mapIndexed { idx, ch ->
                val offsetMs = ch.timeOffset.coerceAtLeast(0L)
                val label = ch.name?.trim()?.takeIf { it.isNotEmpty() } ?: "Chapter ${idx + 1}"
                com.kclab.kcplayer.VideoChapterItem(
                    id = "embedded_ch_${idx}_$offsetMs",
                    videoId = "",
                    title = label,
                    positionMs = offsetMs,
                    isEmbedded = true
                )
            }.sortedBy { it.positionMs }
        }.getOrDefault(emptyList())

        val signature = extracted.joinToString("|") { "${it.positionMs}:${it.title}" }
        if (signature != lastPublishedChaptersKey) {
            lastPublishedChaptersKey = signature
            mainHandler.post {
                if (!isReleased && gen == playbackGeneration.get()) {
                    callbacks?.onChaptersChanged(extracted)
                }
            }
        }
    }

    private fun stopNativePlayerOnWorker() {
        val mp = mediaPlayer
        runCatching {
            if (mp != null) {
                mp.stop()
                mp.media = null
            }
        }
        closeActiveDescriptors()
    }

    /**
     * Non-blocking stop for instant Back navigation on 1GB+ / 10+ hour videos:
     * 1. Invalidates active generation & pending callbacks immediately.
     * 2. Detaches `VLCVideoLayout` surface FIRST on Main Thread (eliminating vout deadlock).
     * 3. Runs blocking native `mp.stop()` + `mp.media = null` + FD close on `kc-vlc-worker`.
     */
    fun stop() {
        playbackGeneration.incrementAndGet()
        isLoaded = false
        lastKnownPlaying = false
        voutReadyForGen = -1L
        playingReadyForGen = -1L
        firstFrameDispatchedForGen = -1L
        pendingSeekMs = 0L
        coalescedSeekMs.set(-1L)
        pendingPlayRequest = null
        lastPublishedChaptersKey = ""
        cancelPendingPlayFallback()
        cancelUhdWatchdog()

        // Restore default display refresh rate and detach video output FIRST before native stop
        resetDisplayRefreshRate()
        detachVideoOutput()

        postToWorker {
            stopNativePlayerOnWorker()
        }
    }

    /**
     * Idempotent single-shot release. Detaches views on Main Thread immediately, removes listeners,
     * then tears down native MediaPlayer & LibVLC cleanly on `kc-vlc-worker` so UI never freezes.
     */
    fun release() {
        if (!releasedFlag.compareAndSet(false, true)) return

        playbackGeneration.incrementAndGet()
        isLoaded = false
        lastKnownPlaying = false
        pendingSeekMs = 0L
        coalescedSeekMs.set(-1L)
        pendingPlayRequest = null
        cancelPendingPlayFallback()
        cancelUhdWatchdog()
        callbacks = null
        mainHandler.removeCallbacksAndMessages(null)
        resetDisplayRefreshRate()
        detachVideoOutput()
        activeEqualizer = null

        val mp = mediaPlayer
        mediaPlayer = null
        val vlc = libVlc
        libVlc = null

        val releaseTask = Runnable {
            runCatching {
                mp?.setEventListener(null)
                mp?.setEqualizer(null)
                mp?.stop()
                mp?.media = null
                mp?.release()
            }
            runCatching { vlc?.release() }
            closeActiveDescriptors()
        }

        if (!vlcWorker.isShutdown) {
            runCatching {
                vlcWorker.execute(releaseTask)
                vlcWorker.shutdown()
            }.onFailure {
                releaseTask.run()
            }
        } else {
            releaseTask.run()
        }
    }
}
