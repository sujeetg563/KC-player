package com.kclab.kcplayer.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState as PlatformPlaybackState
import android.os.Build
import android.os.IBinder
import com.kclab.kcplayer.KCPlayerApplication
import com.kclab.kcplayer.MainActivity
import com.kclab.kcplayer.R
import com.kclab.kcplayer.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import kotlin.math.abs

class KCPlaybackService : Service() {
    companion object {
        private const val CHANNEL_ID = "kc_playback_media_channel"
        private const val NOTIFICATION_ID = 1001

        const val ACTION_PLAY_PAUSE = "com.kclab.kcplayer.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.kclab.kcplayer.ACTION_NEXT"
        const val ACTION_PREV = "com.kclab.kcplayer.ACTION_PREV"
        const val ACTION_STOP = "com.kclab.kcplayer.ACTION_STOP"
        const val ACTION_REFRESH = "com.kclab.kcplayer.ACTION_REFRESH"

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        private var activeInstanceRef: WeakReference<KCPlaybackService>? = null

        /**
         * Safe in-process refresh that works even when the app is in the background
         * (avoids Android 12+ BackgroundServiceStartNotAllowedException).
         */
        fun requestRefresh() {
            activeInstanceRef?.get()?.refreshFromCurrentState()
        }
    }

    @Volatile
    private var isServiceDestroyed = false

    private var isForegroundStarted = false
    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null
    private var artworkLoadJob: Job? = null

    private var cachedArtKey: String = ""
    private var cachedArtBitmap: Bitmap? = null

    private data class NotificationRenderKey(
        val itemId: String,
        val title: String,
        val artist: String,
        val artworkUri: String,
        val isPlaying: Boolean,
        val isBuffering: Boolean,
        val durationMs: Long,
        val hasNext: Boolean,
        val hasPrevious: Boolean,
        val playbackSpeed: Float
    )

    private var lastRenderKey: NotificationRenderKey? = null
    private var lastReportedPositionMs: Long = -1L
    private var lastPositionReportWallMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        isServiceDestroyed = false
        isRunning = true
        activeInstanceRef = WeakReference(this)
        super.onCreate()

        ensureMediaNotificationChannel()
        setupMediaSession()
        // Immediately enter foreground on creation to satisfy Android foreground service SLA
        val initialState = (application as? KCPlayerApplication)?.playbackManager?.playbackState?.value
        syncMediaSessionState(initialState)
        startForegroundSafe(buildPlaybackNotification(initialState))
        startObservingPlaybackState()
        runCatching { com.kclab.kcplayer.widget.KCPlayerWidgetProvider.refreshAllWidgets(this) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (isServiceDestroyed) return START_NOT_STICKY
        val manager = (application as? KCPlayerApplication)?.playbackManager

        when (intent?.action) {
            ACTION_PLAY_PAUSE -> runCatching { manager?.togglePlayPause() }
            ACTION_NEXT -> runCatching { manager?.playNext() }
            ACTION_PREV -> runCatching { manager?.playPrevious() }
            ACTION_STOP -> {
                runCatching { manager?.stop() }
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
        }

        val currentState = manager?.playbackState?.value
        if (intent == null && currentState?.currentItem == null) {
            stopForegroundAndSelf()
            return START_NOT_STICKY
        }

        ensureMediaNotificationChannel()
        syncMediaSessionState(currentState)
        val notification = buildPlaybackNotification(currentState)
        if (!isForegroundStarted) {
            startForegroundSafe(notification)
        } else {
            notifySafe(notification)
        }
        maybeLoadArtworkAsync(currentState)
        return START_NOT_STICKY
    }

    private fun setupMediaSession() {
        runCatching {
            val session = MediaSession(this, "KCPlayerMediaSession")
            session.setSessionActivity(createContentPendingIntent())
            session.setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    (application as? KCPlayerApplication)?.playbackManager?.play()
                }

                override fun onPause() {
                    (application as? KCPlayerApplication)?.playbackManager?.pause()
                }

                override fun onSkipToNext() {
                    (application as? KCPlayerApplication)?.playbackManager?.playNext()
                }

                override fun onSkipToPrevious() {
                    (application as? KCPlayerApplication)?.playbackManager?.playPrevious()
                }

                override fun onSeekTo(pos: Long) {
                    (application as? KCPlayerApplication)?.playbackManager?.seekTo(pos)
                }

                override fun onStop() {
                    (application as? KCPlayerApplication)?.playbackManager?.stop()
                    stopForegroundAndSelf()
                }
            })
            session.isActive = true
            mediaSession = session
        }.onFailure { e ->
            AppLogger.log("WARN", "PlaybackService", "MediaSession init failed: ${e.message}")
        }
    }

    private fun startObservingPlaybackState() {
        val manager = (application as? KCPlayerApplication)?.playbackManager ?: return
        stateObserverJob?.cancel()
        stateObserverJob = serviceScope.launch {
            manager.playbackState.collectLatest { state ->
                if (isServiceDestroyed) return@collectLatest
                if (state.currentItem == null) {
                    // Playback explicitly cleared; stop cleanly so no empty ghost notification remains
                    stopForegroundAndSelf()
                    return@collectLatest
                }

                val key = NotificationRenderKey(
                    itemId = state.currentItem.mediaId.ifBlank { state.currentItem.id },
                    title = state.currentItem.title,
                    artist = state.currentItem.artistOrResolution,
                    artworkUri = state.currentItem.artworkUri,
                    isPlaying = state.isPlaying,
                    isBuffering = state.isBuffering,
                    durationMs = state.durationMs,
                    hasNext = state.hasNext,
                    hasPrevious = state.hasPrevious,
                    playbackSpeed = state.playbackSpeed
                )

                val keyChanged = key != lastRenderKey
                val nowWall = System.currentTimeMillis()
                val positionJumped = lastReportedPositionMs >= 0L &&
                    abs(state.positionMs - lastReportedPositionMs) > 2_500L &&
                    (nowWall - lastPositionReportWallMs) > 600L
                val periodicSyncDue = state.isPlaying && (nowWall - lastPositionReportWallMs) >= 5_000L

                if (keyChanged) {
                    lastRenderKey = key
                    lastReportedPositionMs = state.positionMs
                    lastPositionReportWallMs = nowWall
                    syncMediaSessionState(state)
                    val notification = buildPlaybackNotification(state)
                    if (!isForegroundStarted) {
                        startForegroundSafe(notification)
                    } else {
                        notifySafe(notification)
                    }
                    maybeLoadArtworkAsync(state)
                } else if (positionJumped || periodicSyncDue) {
                    // Sync MediaSession seekbar position without flickering the notification itself
                    lastReportedPositionMs = state.positionMs
                    lastPositionReportWallMs = nowWall
                    syncMediaSessionPlaybackStateOnly(state)
                }
            }
        }
    }

    private fun refreshFromCurrentState() {
        if (isServiceDestroyed) return
        serviceScope.launch {
            if (isServiceDestroyed) return@launch
            val state = (application as? KCPlayerApplication)?.playbackManager?.playbackState?.value
            if (state?.currentItem == null) return@launch
            lastRenderKey = null
            syncMediaSessionState(state)
            val notification = buildPlaybackNotification(state)
            if (!isForegroundStarted) {
                startForegroundSafe(notification)
            } else {
                notifySafe(notification)
            }
            maybeLoadArtworkAsync(state)
        }
    }

    private fun maybeLoadArtworkAsync(state: PlaybackState?) {
        val item = state?.currentItem ?: return
        val artKey = "${item.mediaId.ifBlank { item.id }}|${item.artworkUri}"
        if (artKey == cachedArtKey && cachedArtBitmap != null) return

        val manager = (application as? KCPlayerApplication)?.playbackManager ?: return
        artworkLoadJob?.cancel()
        artworkLoadJob = serviceScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                runCatching { manager.getNotificationArtworkBitmap() }.getOrNull()
            }
            if (isServiceDestroyed) return@launch
            val latestItem = manager.playbackState.value.currentItem ?: return@launch
            val latestKey = "${latestItem.mediaId.ifBlank { latestItem.id }}|${latestItem.artworkUri}"
            if (latestKey != artKey) return@launch

            cachedArtKey = artKey
            cachedArtBitmap = bitmap
            val latestState = manager.playbackState.value
            syncMediaSessionState(latestState)
            notifySafe(buildPlaybackNotification(latestState))
        }
    }

    private fun syncMediaSessionState(state: PlaybackState?) {
        val session = mediaSession ?: return
        val item = state?.currentItem
        val title = item?.title?.takeIf { it.isNotBlank() } ?: "KC Player"
        val artist = item?.artistOrResolution?.takeIf { it.isNotBlank() }
            ?: if (state?.isPlaying == true) "Playing" else "Paused"
        val durationMs = (state?.durationMs ?: item?.durationMs ?: 0L).coerceAtLeast(0L)
        val artKey = item?.let { "${it.mediaId.ifBlank { it.id }}|${it.artworkUri}" }.orEmpty()
        val artBitmap = if (artKey.isNotBlank() && artKey == cachedArtKey) cachedArtBitmap else null

        runCatching {
            val metadataBuilder = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, artist)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
            if (artBitmap != null && !artBitmap.isRecycled) {
                metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artBitmap)
                metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_ART, artBitmap)
            }
            session.setMetadata(metadataBuilder.build())
            if (!session.isActive) {
                session.isActive = true
            }
        }
        syncMediaSessionPlaybackStateOnly(state)
    }

    private fun syncMediaSessionPlaybackStateOnly(state: PlaybackState?) {
        val session = mediaSession ?: return
        val isPlaying = state?.isPlaying == true
        val isBuffering = state?.isBuffering == true && !isPlaying
        val positionMs = (state?.positionMs ?: 0L).coerceAtLeast(0L)
        val speed = if (isPlaying) (state?.playbackSpeed ?: 1.0f).coerceAtLeast(0.25f) else 0f

        val platformState = when {
            isPlaying -> PlatformPlaybackState.STATE_PLAYING
            isBuffering -> PlatformPlaybackState.STATE_BUFFERING
            else -> PlatformPlaybackState.STATE_PAUSED
        }

        val actions = PlatformPlaybackState.ACTION_PLAY or
            PlatformPlaybackState.ACTION_PAUSE or
            PlatformPlaybackState.ACTION_PLAY_PAUSE or
            PlatformPlaybackState.ACTION_SKIP_TO_NEXT or
            PlatformPlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlatformPlaybackState.ACTION_SEEK_TO or
            PlatformPlaybackState.ACTION_STOP

        runCatching {
            val pbState = PlatformPlaybackState.Builder()
                .setActions(actions)
                .setState(platformState, positionMs, speed)
                .build()
            session.setPlaybackState(pbState)
        }
    }

    private fun startForegroundSafe(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForegroundStarted = true
        } catch (e: Exception) {
            AppLogger.log("WARN", "PlaybackService", "Foreground notification guard: ${e.message}")
            notifySafe(notification)
            if (!isForegroundStarted) {
                runCatching { stopSelf() }
            }
        }
    }

    private fun notifySafe(notification: Notification) {
        try {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            nm.notify(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            AppLogger.log("WARN", "PlaybackService", "Notification update guard: ${e.message}")
        }
    }

    private fun createContentPendingIntent(): PendingIntent {
        return PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun buildPlaybackNotification(state: PlaybackState?): Notification {
        val currentTitle = state?.currentItem?.title?.takeIf { it.isNotBlank() } ?: "KC Player"
        val currentArtist = state?.currentItem?.artistOrResolution?.takeIf { it.isNotBlank() }
            ?: if (state?.isPlaying == true) "Playing" else "Paused"
        val isPlaying = state?.isPlaying == true
        val isActive = state?.currentItem != null

        val launchIntent = createContentPendingIntent()
        val prevIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, KCPlaybackService::class.java).apply { action = ACTION_PREV },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val playPauseIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, KCPlaybackService::class.java).apply { action = ACTION_PLAY_PAUSE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val nextIntent = PendingIntent.getService(
            this,
            4,
            Intent(this, KCPlaybackService::class.java).apply { action = ACTION_NEXT },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            5,
            Intent(this, KCPlaybackService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val mediaStyle = Notification.MediaStyle()
            .setShowActionsInCompactView(0, 1, 2)
        mediaSession?.sessionToken?.let { token ->
            mediaStyle.setMediaSession(token)
        }

        builder
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(currentTitle)
            .setContentText(currentArtist)
            .setContentIntent(launchIntent)
            .setOngoing(isPlaying || isActive)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setStyle(mediaStyle)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_skip_prev_regular),
                    "Previous",
                    prevIntent
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(
                        this,
                        if (isPlaying) R.drawable.ic_pause_fill else R.drawable.ic_play_fill
                    ),
                    if (isPlaying) "Pause" else "Play",
                    playPauseIntent
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_skip_next_regular),
                    "Next",
                    nextIntent
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_close_regular),
                    "Close",
                    stopIntent
                ).build()
            )

        val artKey = state?.currentItem?.let { "${it.mediaId.ifBlank { it.id }}|${it.artworkUri}" }.orEmpty()
        val artBitmap = if (artKey.isNotBlank() && artKey == cachedArtKey) cachedArtBitmap else null
        if (artBitmap != null && !artBitmap.isRecycled) {
            builder.setLargeIcon(artBitmap)
        }

        return builder.build()
    }

    private fun ensureMediaNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val nm = getSystemService(NotificationManager::class.java) ?: return
                val existing = nm.getNotificationChannel(CHANNEL_ID)
                if (existing == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "KC Player Media Playback",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Media controls for ongoing audio and background playback"
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                        setShowBadge(false)
                        setSound(null, null)
                        enableVibration(false)
                    }
                    nm.createNotificationChannel(channel)
                }
            } catch (_: Exception) {}
        }
    }

    private fun stopForegroundAndSelf() {
        isForegroundStarted = false
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val state = (application as? KCPlayerApplication)?.playbackManager?.playbackState?.value
        if (state == null || state.currentItem == null || !state.isPlaying) {
            stopForegroundAndSelf()
        }
    }

    override fun onDestroy() {
        isServiceDestroyed = true
        isRunning = false
        isForegroundStarted = false
        if (activeInstanceRef?.get() === this) {
            activeInstanceRef = null
        }
        stateObserverJob?.cancel()
        artworkLoadJob?.cancel()
        serviceScope.cancel()
        runCatching {
            mediaSession?.isActive = false
            mediaSession?.release()
            mediaSession = null
        }
        cachedArtBitmap = null
        cachedArtKey = ""
        runCatching { com.kclab.kcplayer.widget.KCPlayerWidgetProvider.refreshAllWidgets(this) }
        super.onDestroy()
    }
}
