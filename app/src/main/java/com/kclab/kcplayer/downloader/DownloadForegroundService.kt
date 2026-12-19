package com.kclab.kcplayer.downloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Environment
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.kclab.kcplayer.DownloadItem
import com.kclab.kcplayer.DownloadStatusType
import com.kclab.kcplayer.MainActivity
import com.kclab.kcplayer.R
import com.kclab.kcplayer.util.AppLogger
import com.kclab.kcplayer.util.CloudAndBackupManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class ProDownloadRequest(
    val taskId: Long,
    val sourcePageUrl: String,
    val title: String,
    val thumbnailUrl: String = "",
    val qualityLabel: String = "",
    val codecLabel: String = "",
    val fps: Int = 0,
    val resolutionHeight: Int = 0,
    val videoUrl: String = "",
    val audioUrl: String? = null,
    val audioLanguage: String = "Original",
    val outputExt: String = "mp4",
    val isAdaptiveVideo: Boolean = false,
    val isProgressive: Boolean = true,
    val isHls: Boolean = false,
    val isAudioOnly: Boolean = false,
    val estimatedTotalBytes: Long = 0L,
    val subtitleUrl: String? = null,
    val subtitleExt: String? = null,
    val chapters: List<ProChapterItem> = emptyList(),
    val playlistFolderName: String = "",
    val dedupKey: String = ""
)

object DownloadProgressHub {
    private const val HISTORY_PREFS = "kc_download_history_v1"
    private const val KEY_COMPLETED_JSON = "completed_items_json"

    private val idGenerator = AtomicLong(System.currentTimeMillis())
    private val _tasks = MutableStateFlow<List<DownloadItem>>(emptyList())
    val tasks: StateFlow<List<DownloadItem>> = _tasks.asStateFlow()

    private val _completedFileTick = MutableStateFlow(0L)
    val completedFileTick: StateFlow<Long> = _completedFileTick.asStateFlow()

    private val requestStore = ConcurrentHashMap<Long, ProDownloadRequest>()
    private val hubLock = Any()
    @Volatile
    private var historyInitialized = false

    fun nextTaskId(): Long = idGenerator.incrementAndGet()

    fun resolveDedupKey(req: ProDownloadRequest): String {
        if (req.dedupKey.isNotBlank()) return req.dedupKey
        return ProMediaParser.buildDownloadDedupKey(
            sourcePageUrl = req.sourcePageUrl.ifBlank { req.videoUrl },
            isAudioOnly = req.isAudioOnly,
            resolutionHeight = req.resolutionHeight,
            qualityLabel = req.qualityLabel,
            outputExt = req.outputExt
        )
    }

    fun initHistory(context: Context) {
        if (historyInitialized) return
        synchronized(hubLock) {
            if (historyInitialized) return
            historyInitialized = true
            runCatching {
                val raw = context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
                    .getString(KEY_COMPLETED_JSON, "").orEmpty()
                if (raw.isBlank()) return@runCatching
                val arr = JSONArray(raw)
                val restored = mutableListOf<DownloadItem>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val path = obj.optString("filePath", "")
                    if (path.isBlank() || !File(path).exists() || File(path).length() <= 0L) continue
                    val id = obj.optLong("id", nextTaskId())
                    val fLen = File(path).length()
                    restored.add(
                        DownloadItem(
                            id = id,
                            title = obj.optString("title", File(path).name),
                            url = obj.optString("url", ""),
                            progressPercent = 100f,
                            downloadedBytes = fLen,
                            totalBytes = fLen,
                            sizeText = MultiThreadDownloadEngine.formatBytes(fLen),
                            status = DownloadStatusType.COMPLETED.label,
                            statusType = DownloadStatusType.COMPLETED,
                            filePath = path,
                            qualityLabel = obj.optString("qualityLabel", ""),
                            codecLabel = obj.optString("codecLabel", ""),
                            fps = obj.optInt("fps", 0),
                            thumbnailUrl = obj.optString("thumbnailUrl", ""),
                            isAudioOnly = obj.optBoolean("isAudioOnly", false),
                            playlistFolderName = obj.optString("playlistFolderName", ""),
                            dedupKey = obj.optString("dedupKey", "")
                        )
                    )
                }
                if (restored.isNotEmpty()) {
                    val existingIds = _tasks.value.map { it.id }.toSet()
                    val merged = _tasks.value + restored.filter { it.id !in existingIds }
                    _tasks.value = merged
                }
            }
        }
    }

    fun persistCompletedHistory(context: Context) {
        runCatching {
            val completed = _tasks.value
                .filter { it.statusType == DownloadStatusType.COMPLETED && it.filePath.isNotBlank() }
                .take(150)
            val arr = JSONArray()
            completed.forEach { item ->
                arr.put(JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("url", item.url)
                    put("filePath", item.filePath)
                    put("qualityLabel", item.qualityLabel)
                    put("codecLabel", item.codecLabel)
                    put("fps", item.fps)
                    put("thumbnailUrl", item.thumbnailUrl)
                    put("isAudioOnly", item.isAudioOnly)
                    put("playlistFolderName", item.playlistFolderName)
                    put("dedupKey", item.dedupKey)
                })
            }
            context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_COMPLETED_JSON, arr.toString())
                .apply()
        }
    }

    fun clearCompletedHistory(context: Context) {
        synchronized(hubLock) {
            _tasks.value = _tasks.value.filterNot { it.statusType == DownloadStatusType.COMPLETED }
        }
        persistCompletedHistory(context)
    }

    /**
     * Checks whether a canonical media + format item is already queued, active, paused, or completed.
     * Never matches ERROR tasks (those can be retried/re-enqueued cleanly).
     */
    fun findDuplicate(dedupKey: String): DownloadItem? {
        if (dedupKey.isBlank()) return null
        return _tasks.value.firstOrNull { item ->
            item.dedupKey == dedupKey && item.statusType != DownloadStatusType.ERROR
        }
    }

    /**
     * Atomically reserves a request if it is not a duplicate. Removes any prior ERROR entry
     * with the same dedupKey so failed retries never produce duplicate cards.
     */
    fun tryReserveRequest(req: ProDownloadRequest): Boolean {
        val key = resolveDedupKey(req)
        synchronized(hubLock) {
            if (key.isNotBlank()) {
                val dup = _tasks.value.firstOrNull {
                    it.dedupKey == key && it.statusType != DownloadStatusType.ERROR
                }
                if (dup != null) return false

                // Clear stale ERROR entries for the same canonical key before re-adding
                val staleErrors = _tasks.value.filter { it.dedupKey == key && it.statusType == DownloadStatusType.ERROR }
                if (staleErrors.isNotEmpty()) {
                    staleErrors.forEach { requestStore.remove(it.id) }
                    _tasks.value = _tasks.value.filterNot { it.dedupKey == key && it.statusType == DownloadStatusType.ERROR }
                }
            }
            val normalizedReq = if (req.dedupKey.isBlank()) req.copy(dedupKey = key) else req
            requestStore[normalizedReq.taskId] = normalizedReq
            val placeholder = DownloadItem(
                id = normalizedReq.taskId,
                title = normalizedReq.title.ifBlank { "KC Media Download" },
                url = normalizedReq.sourcePageUrl,
                progressPercent = 0f,
                downloadedBytes = 0L,
                totalBytes = normalizedReq.estimatedTotalBytes,
                sizeText = if (normalizedReq.estimatedTotalBytes > 0L) {
                    "0 MB / ${MultiThreadDownloadEngine.formatBytes(normalizedReq.estimatedTotalBytes)}"
                } else {
                    "Queued"
                },
                status = DownloadStatusType.QUEUED.label,
                statusType = DownloadStatusType.QUEUED,
                qualityLabel = normalizedReq.qualityLabel,
                codecLabel = normalizedReq.codecLabel,
                fps = normalizedReq.fps,
                thumbnailUrl = normalizedReq.thumbnailUrl,
                isProgressive = normalizedReq.isProgressive,
                isAudioOnly = normalizedReq.isAudioOnly,
                playlistFolderName = normalizedReq.playlistFolderName,
                dedupKey = key
            )
            upsertTaskLocked(placeholder)
            return true
        }
    }

    fun storeRequest(req: ProDownloadRequest) {
        requestStore[req.taskId] = req
    }

    fun getRequest(taskId: Long): ProDownloadRequest? = requestStore[taskId]

    fun removeRequest(taskId: Long) {
        requestStore.remove(taskId)
    }

    private fun upsertTaskLocked(item: DownloadItem) {
        val current = _tasks.value.toMutableList()
        val idx = current.indexOfFirst { it.id == item.id }
        if (idx >= 0) current[idx] = item else current.add(0, item)
        _tasks.value = current
    }

    fun upsertTask(item: DownloadItem) {
        synchronized(hubLock) {
            upsertTaskLocked(item)
        }
    }

    fun updateTask(id: Long, transform: (DownloadItem) -> DownloadItem) {
        synchronized(hubLock) {
            _tasks.value = _tasks.value.map { if (it.id == id) transform(it) else it }
        }
    }

    fun removeTask(id: Long) {
        synchronized(hubLock) {
            requestStore.remove(id)
            _tasks.value = _tasks.value.filterNot { it.id == id }
        }
    }

    fun notifyMediaSaved() {
        _completedFileTick.value = System.currentTimeMillis()
    }
}

/**
 * Multi-Thread Foreground Download Service:
 * - User-configurable Max Simultaneous Downloads (1 to 5 files at once)
 * - 16x multi-thread HTTP Range chunking into private `.part` files with exact byte-offset pause/resume
 * - Zero-loss Network Drop auto-pause ("Paused • Waiting for network") & auto-resume on reconnect
 * - Post-download HD artwork embedding + matched cover cache + MediaScannerConnection refresh
 * - Interactive Notification Bar: Media Title, Determinate Progress Bar (%), Downloaded/Total + MB/s,
 *   Pause / Resume and Cancel buttons.
 */
class DownloadForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val userPausedIds: MutableSet<Long> = Collections.newSetFromMap(ConcurrentHashMap())
    private val networkPausedIds: MutableSet<Long> = Collections.newSetFromMap(ConcurrentHashMap())
    private val pendingQueue = ArrayDeque<Long>()
    private val queueLock = Any()

    private lateinit var notificationManager: NotificationManager
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var lastNotificationTaskId: Long = -1L

    companion object {
        const val CHANNEL_ID = "kc_player_downloads_pro"
        const val ACTION_START = "com.kclab.kcplayer.action.START_DOWNLOAD"
        const val ACTION_PAUSE = "com.kclab.kcplayer.action.PAUSE_DOWNLOAD"
        const val ACTION_RESUME = "com.kclab.kcplayer.action.RESUME_DOWNLOAD"
        const val ACTION_CANCEL = "com.kclab.kcplayer.action.CANCEL_DOWNLOAD"
        const val ACTION_RETRY = "com.kclab.kcplayer.action.RETRY_DOWNLOAD"
        const val ACTION_REFRESH_CONCURRENCY = "com.kclab.kcplayer.action.REFRESH_CONCURRENCY"

        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_OPEN_DOWNLOAD_QUEUE = "com.kclab.kcplayer.EXTRA_OPEN_DOWNLOAD_QUEUE"
        private const val FG_NOTIF_ID = 4100

        /**
         * Primary entry point for the Video Downloader, Playlists, and Cloud 1-tap Queue.
         * Returns -1L if the canonical media + format is already queued, active, or completed.
         */
        fun enqueueProDownload(context: Context, request: ProDownloadRequest): Long {
            DownloadProgressHub.initHistory(context.applicationContext)
            if (!DownloadProgressHub.tryReserveRequest(request)) {
                return -1L
            }
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TASK_ID, request.taskId)
            }
            startServiceSafe(context, intent)
            return request.taskId
        }

        /**
         * Backward-compatible entry point used by ShareReceiverActivity and legacy callers.
         */
        fun enqueueDownload(
            context: Context,
            url: String,
            title: String,
            qualityId: String,
            option: ResolvedQualityOption? = null
        ): Long {
            val taskId = DownloadProgressHub.nextTaskId()
            val req = ProDownloadRequest(
                taskId = taskId,
                sourcePageUrl = url,
                title = title.ifBlank { "KC Media" },
                qualityLabel = option?.label ?: qualityId,
                codecLabel = option?.outputExt?.uppercase() ?: "",
                fps = option?.fps ?: 0,
                resolutionHeight = option?.resolutionHeight ?: 0,
                videoUrl = option?.videoUrl.orEmpty(),
                audioUrl = option?.audioUrl,
                outputExt = option?.outputExt ?: "mp4",
                isAdaptiveVideo = option?.isVideoOnly == true,
                isProgressive = option?.isVideoOnly != true,
                isAudioOnly = option?.isAudioOnly == true,
                estimatedTotalBytes = option?.estimatedSizeBytes ?: 0L
            )
            return enqueueProDownload(context, req)
        }

        fun pauseDownload(context: Context, taskId: Long) {
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_PAUSE
                putExtra(EXTRA_TASK_ID, taskId)
            }
            runCatching { context.startService(intent) }
        }

        fun resumeDownload(context: Context, taskId: Long) {
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_RESUME
                putExtra(EXTRA_TASK_ID, taskId)
            }
            startServiceSafe(context, intent)
        }

        fun retryDownload(context: Context, taskId: Long) {
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_RETRY
                putExtra(EXTRA_TASK_ID, taskId)
            }
            startServiceSafe(context, intent)
        }

        fun cancelDownload(context: Context, taskId: Long) {
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_TASK_ID, taskId)
            }
            runCatching { context.startService(intent) }
        }

        fun notifySettingsChanged(context: Context) {
            if (DownloadProgressHub.tasks.value.any { it.statusType.isActiveOrPending }) {
                val intent = Intent(context, DownloadForegroundService::class.java).apply {
                    action = ACTION_REFRESH_CONCURRENCY
                }
                runCatching { context.startService(intent) }
            }
        }

        private fun startServiceSafe(context: Context, intent: Intent) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure { err ->
                AppLogger.log("ERROR", "DownloadService", "startForegroundService failed: ${err.message}")
                runCatching { context.startService(intent) }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ensureChannel()
        registerNetworkMonitor()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)

        when (action) {
            ACTION_START -> {
                val req = DownloadProgressHub.getRequest(taskId)
                if (req == null) {
                    ensureForegroundStarted(taskId, "KC Player Download")
                    checkStopSelf()
                    return START_NOT_STICKY
                }
                ensureForegroundStarted(req.taskId, req.title)
                val initialItem = DownloadItem(
                    id = req.taskId,
                    title = req.title.ifBlank { "KC Media Download" },
                    url = req.sourcePageUrl,
                    progressPercent = 0f,
                    downloadedBytes = 0L,
                    totalBytes = req.estimatedTotalBytes,
                    sizeText = if (req.estimatedTotalBytes > 0L) "0 MB / ${MultiThreadDownloadEngine.formatBytes(req.estimatedTotalBytes)}" else "Queued",
                    status = DownloadStatusType.QUEUED.label,
                    statusType = DownloadStatusType.QUEUED,
                    qualityLabel = req.qualityLabel,
                    codecLabel = req.codecLabel,
                    fps = req.fps,
                    thumbnailUrl = req.thumbnailUrl,
                    isProgressive = req.isProgressive,
                    isAudioOnly = req.isAudioOnly,
                    playlistFolderName = req.playlistFolderName,
                    dedupKey = DownloadProgressHub.resolveDedupKey(req)
                )
                DownloadProgressHub.upsertTask(initialItem)
                userPausedIds.remove(taskId)
                networkPausedIds.remove(taskId)
                synchronized(queueLock) {
                    if (!pendingQueue.contains(taskId)) pendingQueue.addLast(taskId)
                }
                scheduleNextDownloads()
            }

            ACTION_PAUSE -> {
                if (taskId > 0L) {
                    userPausedIds.add(taskId)
                    networkPausedIds.remove(taskId)
                    synchronized(queueLock) { pendingQueue.remove(taskId) }
                    activeJobs[taskId]?.cancel()
                    DownloadProgressHub.updateTask(taskId) {
                        it.copy(
                            status = DownloadStatusType.PAUSED.label,
                            statusType = DownloadStatusType.PAUSED,
                            speedBytesPerSec = 0L,
                            speedText = "",
                            etaText = ""
                        )
                    }
                    updateNotificationForTask(taskId)
                    scheduleNextDownloads()
                }
            }

            ACTION_RESUME, ACTION_RETRY -> {
                if (taskId > 0L) {
                    val existing = DownloadProgressHub.tasks.value.firstOrNull { it.id == taskId }
                    if (existing != null) {
                        ensureForegroundStarted(taskId, existing.title)
                        userPausedIds.remove(taskId)
                        networkPausedIds.remove(taskId)
                        DownloadProgressHub.updateTask(taskId) {
                            it.copy(
                                status = DownloadStatusType.QUEUED.label,
                                statusType = DownloadStatusType.QUEUED,
                                speedText = "Resuming..."
                            )
                        }
                        synchronized(queueLock) {
                            if (!pendingQueue.contains(taskId)) pendingQueue.addFirst(taskId)
                        }
                        scheduleNextDownloads()
                    }
                }
            }

            ACTION_CANCEL -> {
                if (taskId > 0L) {
                    userPausedIds.remove(taskId)
                    networkPausedIds.remove(taskId)
                    synchronized(queueLock) { pendingQueue.remove(taskId) }
                    activeJobs.remove(taskId)?.cancel()
                    cleanupPartFilesForTask(taskId)
                    DownloadProgressHub.removeTask(taskId)
                    notificationManager.cancel(notificationIdFor(taskId))
                    scheduleNextDownloads()
                    checkStopSelf()
                }
            }

            ACTION_REFRESH_CONCURRENCY -> {
                scheduleNextDownloads()
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureForegroundStarted(taskId: Long, title: String) {
        lastNotificationTaskId = taskId
        val notif = buildDownloadNotification(
            taskId = taskId,
            title = title.ifBlank { "KC Player Download" },
            contentText = "Preparing multi-thread download...",
            progressPercent = 0,
            indeterminate = true,
            isPaused = false,
            isNetworkPaused = false
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(FG_NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(FG_NOTIF_ID, notif)
            }
        }.onFailure { err ->
            AppLogger.log("WARN", "DownloadService", "startForeground rejected by OS: ${err.message}")
        }
    }

    private fun getMaxSimultaneous(): Int {
        val prefs = getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
        return prefs.getInt("download_max_concurrent", 3).coerceIn(1, 5)
    }

    private fun getSpeedLimitMbPerSec(): Float {
        val prefs = getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
        return prefs.getFloat("download_speed_limit_mb", 0f).coerceAtLeast(0f)
    }

    private fun isWifiOnlyEnabled(): Boolean {
        return getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
            .getBoolean("download_wifi_only", false)
    }

    private fun isPreStorageCheckEnabled(): Boolean {
        return getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
            .getBoolean("download_check_storage", true)
    }

    private fun isNetworkAllowedNow(): Boolean {
        val cm = connectivityManager ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) return false
        if (isWifiOnlyEnabled() && !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            return false
        }
        return true
    }

    private fun registerNetworkMonitor() {
        val cm = connectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (isNetworkAllowedNow()) {
                    resumeNetworkPausedTasks()
                }
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                if (isNetworkAllowedNow()) {
                    resumeNetworkPausedTasks()
                } else {
                    pauseRunningTasksForNetwork()
                }
            }

            override fun onLost(network: Network) {
                if (!isNetworkAllowedNow()) {
                    pauseRunningTasksForNetwork()
                }
            }
        }
        networkCallback = callback
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, callback)
        }
    }

    private fun pauseRunningTasksForNetwork() {
        val runningIds = activeJobs.keys.toList()
        runningIds.forEach { id ->
            if (!userPausedIds.contains(id)) {
                networkPausedIds.add(id)
                DownloadProgressHub.updateTask(id) {
                    it.copy(
                        status = DownloadStatusType.PAUSED_NETWORK.label,
                        statusType = DownloadStatusType.PAUSED_NETWORK,
                        speedBytesPerSec = 0L,
                        speedText = "",
                        etaText = ""
                    )
                }
                updateNotificationForTask(id)
            }
        }
    }

    private fun resumeNetworkPausedTasks() {
        val toResume = networkPausedIds.toList()
        if (toResume.isEmpty()) return
        toResume.forEach { id ->
            if (!userPausedIds.contains(id)) {
                networkPausedIds.remove(id)
                DownloadProgressHub.updateTask(id) {
                    it.copy(
                        status = DownloadStatusType.QUEUED.label,
                        statusType = DownloadStatusType.QUEUED,
                        speedText = "Network restored • Resuming..."
                    )
                }
                synchronized(queueLock) {
                    if (!pendingQueue.contains(id)) pendingQueue.addLast(id)
                }
            }
        }
        scheduleNextDownloads()
    }

    private fun scheduleNextDownloads() {
        val maxSlots = getMaxSimultaneous()
        while (true) {
            val nextId = synchronized(queueLock) {
                if (activeJobs.size >= maxSlots || pendingQueue.isEmpty()) null
                else pendingQueue.removeFirst()
            } ?: break

            if (userPausedIds.contains(nextId)) continue

            if (!isNetworkAllowedNow()) {
                networkPausedIds.add(nextId)
                DownloadProgressHub.updateTask(nextId) {
                    it.copy(
                        status = DownloadStatusType.PAUSED_NETWORK.label,
                        statusType = DownloadStatusType.PAUSED_NETWORK,
                        speedBytesPerSec = 0L,
                        speedText = "",
                        etaText = ""
                    )
                }
                updateNotificationForTask(nextId)
                continue
            }

            val req = DownloadProgressHub.getRequest(nextId) ?: continue
            launchWorkerForRequest(req)
        }
        checkStopSelf()
    }

    private fun launchWorkerForRequest(initialReq: ProDownloadRequest) {
        val taskId = initialReq.taskId
        val job = serviceScope.launch {
            try {
                var req = initialReq
                val prefs = getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
                val customHeadersMap = parseCustomHeaders(prefs.getString("network_custom_headers", "").orEmpty())
                    .toMutableMap()
                // Inject authenticated Cloud Storage headers (WebDAV / Google Drive) transparently
                val cloudHeaders = CloudAndBackupManager.resolveHeadersForUrl(applicationContext, req.videoUrl.ifBlank { req.sourcePageUrl })
                customHeadersMap.putAll(cloudHeaders)

                // If playlist item or shared URL wasn't pre-resolved to direct stream URLs yet, resolve dynamically now
                if (req.videoUrl.isBlank()) {
                    DownloadProgressHub.updateTask(taskId) {
                        it.copy(
                            status = "Inspecting streams...",
                            statusType = DownloadStatusType.DOWNLOADING
                        )
                    }
                    val parsed = ProMediaParser.inspectUrl(req.sourcePageUrl, customHeadersMap)
                    if (parsed.errorMessage != null && parsed.videoStreams.isEmpty() && parsed.audioTracks.isEmpty()) {
                        throw IllegalStateException(parsed.errorMessage)
                    }
                    val pickedVideo = if (!req.isAudioOnly) {
                        if (req.resolutionHeight > 0) {
                            parsed.videoStreams.firstOrNull { it.resolutionHeight == req.resolutionHeight }
                                ?: parsed.videoStreams
                                    .filter { it.resolutionHeight in 1..req.resolutionHeight }
                                    .maxByOrNull { it.resolutionHeight }
                                ?: parsed.videoStreams.firstOrNull()
                        } else {
                            parsed.videoStreams.firstOrNull()
                        }
                    } else null

                    val preferredExt = req.outputExt.lowercase(Locale.US).takeIf { req.isAudioOnly && it.isNotBlank() }
                    val pickedAudio = parsed.audioTracks.firstOrNull {
                        (preferredExt == null || it.outputExt.equals(preferredExt, true)) &&
                            req.audioLanguage.isNotBlank() &&
                            it.language.equals(req.audioLanguage, true)
                    } ?: parsed.audioTracks.firstOrNull {
                        preferredExt != null && it.outputExt.equals(preferredExt, true)
                    } ?: parsed.audioTracks.firstOrNull {
                        req.audioLanguage.isNotBlank() && it.language.equals(req.audioLanguage, true)
                    } ?: parsed.audioTracks.firstOrNull()

                    if (pickedVideo != null) {
                        val compatibleAudioTrack = ProMediaParser.resolveCompatibleAudioTrack(
                            video = pickedVideo,
                            requestedAudio = pickedAudio,
                            allAudioTracks = parsed.audioTracks
                        )
                        val pairedAudioUrl = ProMediaParser.resolveCompatibleAudioUrl(
                            video = pickedVideo,
                            requestedAudio = pickedAudio,
                            allAudioTracks = parsed.audioTracks
                        )
                        val estTotal = if (!pickedVideo.isProgressive && compatibleAudioTrack != null && compatibleAudioTrack.sizeBytes > 0L) {
                            pickedVideo.videoSizeBytes + compatibleAudioTrack.sizeBytes
                        } else {
                            pickedVideo.totalSizeBytes
                        }
                        req = req.copy(
                            title = parsed.title.ifBlank { req.title },
                            thumbnailUrl = parsed.thumbnailUrl.ifBlank { req.thumbnailUrl },
                            qualityLabel = pickedVideo.label,
                            codecLabel = pickedVideo.codec,
                            fps = pickedVideo.fps,
                            resolutionHeight = pickedVideo.resolutionHeight,
                            videoUrl = pickedVideo.videoUrl,
                            audioUrl = pairedAudioUrl,
                            audioLanguage = compatibleAudioTrack?.language ?: req.audioLanguage,
                            outputExt = pickedVideo.containerExt,
                            isAdaptiveVideo = !pickedVideo.isProgressive && !pickedVideo.isHls,
                            isProgressive = pickedVideo.isProgressive,
                            isHls = pickedVideo.isHls,
                            estimatedTotalBytes = estTotal,
                            chapters = if (req.chapters.isEmpty()) parsed.chapters else req.chapters
                        )
                    } else if (pickedAudio != null) {
                        req = req.copy(
                            title = parsed.title.ifBlank { req.title },
                            thumbnailUrl = parsed.thumbnailUrl.ifBlank { req.thumbnailUrl },
                            qualityLabel = pickedAudio.label,
                            codecLabel = pickedAudio.codec,
                            videoUrl = pickedAudio.url,
                            outputExt = pickedAudio.outputExt,
                            isAdaptiveVideo = false,
                            isProgressive = true,
                            isAudioOnly = true,
                            estimatedTotalBytes = pickedAudio.sizeBytes
                        )
                    } else {
                        throw IllegalStateException("No real stream available for this link")
                    }
                    DownloadProgressHub.storeRequest(req)
                }

                val outDir = resolveOutputDirectory(req, prefs.getString("download_path", "").orEmpty())

                DownloadProgressHub.updateTask(taskId) {
                    it.copy(
                        title = req.title,
                        thumbnailUrl = req.thumbnailUrl,
                        qualityLabel = req.qualityLabel,
                        codecLabel = req.codecLabel,
                        fps = req.fps,
                        isProgressive = req.isProgressive,
                        isAudioOnly = req.isAudioOnly,
                        status = DownloadStatusType.DOWNLOADING.label,
                        statusType = DownloadStatusType.DOWNLOADING
                    )
                }

                var lastNotifMs = 0L
                val savedFile = MultiThreadDownloadEngine.downloadMediaTask(
                    context = applicationContext,
                    taskId = taskId,
                    title = req.title,
                    sourcePageUrl = req.sourcePageUrl,
                    initialVideoUrl = req.videoUrl,
                    initialAudioUrl = req.audioUrl,
                    outputExt = req.outputExt,
                    isAdaptiveVideo = req.isAdaptiveVideo,
                    isHls = req.isHls,
                    isAudioOnly = req.isAudioOnly,
                    resolutionHeight = req.resolutionHeight,
                    codecLabel = req.codecLabel,
                    audioLanguage = req.audioLanguage,
                    subtitleUrl = req.subtitleUrl,
                    subtitleExt = req.subtitleExt,
                    chapters = req.chapters,
                    outputDir = outDir,
                    customHeaders = customHeadersMap,
                    checkFreeSpace = isPreStorageCheckEnabled(),
                    estimatedTotalBytes = req.estimatedTotalBytes,
                    speedLimitMbPerSecProvider = { getSpeedLimitMbPerSec() },
                    isPausedProvider = { userPausedIds.contains(taskId) },
                    isNetworkAllowedProvider = { isNetworkAllowedNow() }
                ) { progress ->
                    val statusType = if (progress.stageLabel.equals("Merging", ignoreCase = true)) {
                        DownloadStatusType.MERGING
                    } else {
                        DownloadStatusType.DOWNLOADING
                    }
                    val dlText = MultiThreadDownloadEngine.formatBytes(progress.downloadedBytes)
                    val totText = if (progress.totalBytes > 0L) MultiThreadDownloadEngine.formatBytes(progress.totalBytes) else ""
                    val sizeCombined = if (totText.isNotBlank()) "$dlText / $totText" else dlText
                    val speedStr = MultiThreadDownloadEngine.formatSpeed(progress.speedBytesPerSec)
                    val etaStr = MultiThreadDownloadEngine.formatEta(progress.etaSeconds)

                    DownloadProgressHub.updateTask(taskId) {
                        it.copy(
                            progressPercent = (progress.progressFraction * 100f).coerceIn(0f, 100f),
                            downloadedBytes = progress.downloadedBytes,
                            totalBytes = progress.totalBytes,
                            speedBytesPerSec = progress.speedBytesPerSec,
                            speedText = speedStr,
                            etaText = etaStr,
                            sizeText = sizeCombined,
                            status = statusType.label,
                            statusType = statusType,
                            partFilePath = progress.partFilePath ?: it.partFilePath,
                            activeThreads = progress.activeThreads
                        )
                    }

                    val now = System.currentTimeMillis()
                    val notifInterval = if (statusType == DownloadStatusType.MERGING) 180L else 450L
                    if (now - lastNotifMs >= notifInterval || progress.progressFraction >= 1f) {
                        lastNotifMs = now
                        updateNotificationForTask(taskId)
                    }
                }

                // Register chapters directly in KC Player's chapter store if included
                if (req.chapters.isNotEmpty()) {
                    persistChaptersForSavedFile(savedFile, req.chapters)
                }

                // Embed HD cover artwork metadata + save matched private cover cache before MediaStore scan
                val cachedCoverUri = runCatching {
                    DownloadArtworkHelper.embedAndCacheArtwork(
                        context = applicationContext,
                        mediaFile = savedFile,
                        thumbnailUrl = req.thumbnailUrl,
                        title = req.title,
                        isAudioOnly = req.isAudioOnly
                    )
                }.getOrDefault("")

                val finalLen = savedFile.length()
                val finalSizeStr = MultiThreadDownloadEngine.formatBytes(finalLen)
                DownloadProgressHub.updateTask(taskId) {
                    it.copy(
                        title = savedFile.name,
                        progressPercent = 100f,
                        downloadedBytes = finalLen,
                        totalBytes = finalLen,
                        speedBytesPerSec = 0L,
                        speedText = "",
                        etaText = "",
                        sizeText = finalSizeStr,
                        status = DownloadStatusType.COMPLETED.label,
                        statusType = DownloadStatusType.COMPLETED,
                        filePath = savedFile.absolutePath,
                        partFilePath = "",
                        thumbnailUrl = cachedCoverUri.ifBlank { req.thumbnailUrl }
                    )
                }
                DownloadProgressHub.persistCompletedHistory(applicationContext)

                val scanMime = resolveMimeTypeForFile(savedFile, req.isAudioOnly)
                val scanCallbackFired = AtomicBoolean(false)
                MediaScannerConnection.scanFile(
                    applicationContext,
                    arrayOf(savedFile.absolutePath),
                    arrayOf(scanMime)
                ) { _, _ ->
                    if (scanCallbackFired.compareAndSet(false, true)) {
                        DownloadProgressHub.notifyMediaSaved()
                    }
                }
                // Safety fallback refresh if OEM MediaScanner delays invoking callback
                serviceScope.launch {
                    delay(1800L)
                    if (scanCallbackFired.compareAndSet(false, true)) {
                        DownloadProgressHub.notifyMediaSaved()
                    }
                }

                notificationManager.cancel(notificationIdFor(taskId))
                postCompletionNotification(
                    taskId = taskId,
                    title = savedFile.name,
                    subtitle = "Completed • $finalSizeStr • ${outDir.name}",
                    isError = false
                )
            } catch (_: DownloadPausedException) {
                DownloadProgressHub.updateTask(taskId) {
                    it.copy(
                        status = DownloadStatusType.PAUSED.label,
                        statusType = DownloadStatusType.PAUSED,
                        speedBytesPerSec = 0L,
                        speedText = "",
                        etaText = ""
                    )
                }
                updateNotificationForTask(taskId)
            } catch (_: NetworkDroppedException) {
                // Zero-loss: keep exact byte offsets & auto-resume when network returns
                if (!userPausedIds.contains(taskId)) {
                    networkPausedIds.add(taskId)
                    DownloadProgressHub.updateTask(taskId) {
                        it.copy(
                            status = DownloadStatusType.PAUSED_NETWORK.label,
                            statusType = DownloadStatusType.PAUSED_NETWORK,
                            speedBytesPerSec = 0L,
                            speedText = "",
                            etaText = ""
                        )
                    }
                    updateNotificationForTask(taskId)
                }
            } catch (_: CancellationException) {
                if (userPausedIds.contains(taskId)) {
                    DownloadProgressHub.updateTask(taskId) {
                        it.copy(
                            status = DownloadStatusType.PAUSED.label,
                            statusType = DownloadStatusType.PAUSED,
                            speedBytesPerSec = 0L,
                            speedText = "",
                            etaText = ""
                        )
                    }
                    updateNotificationForTask(taskId)
                }
            } catch (e: Throwable) {
                val msg = e.message?.trim().orEmpty().take(160).ifBlank { "Download failed" }
                AppLogger.log("ERROR", "DownloadService", "Task $taskId error: $msg")
                // Preserve partial file if enough bytes exist so the user can still play half-downloaded media
                val existingTask = DownloadProgressHub.tasks.value.firstOrNull { it.id == taskId }
                val existingPart = existingTask?.partFilePath?.takeIf { it.isNotBlank() }?.let { File(it) }
                val keepPartial = existingPart != null && existingPart.exists() && existingPart.length() >= 32 * 1024L
                if (!keepPartial) {
                    cleanupPartFilesForTask(taskId)
                }
                DownloadProgressHub.updateTask(taskId) {
                    it.copy(
                        status = msg,
                        statusType = DownloadStatusType.ERROR,
                        speedBytesPerSec = 0L,
                        speedText = "",
                        etaText = "",
                        partFilePath = if (keepPartial) it.partFilePath else ""
                    )
                }
                notificationManager.cancel(notificationIdFor(taskId))
                postCompletionNotification(taskId, initialReq.title, msg, isError = true)
            } finally {
                activeJobs.remove(taskId)
                scheduleNextDownloads()
            }
        }
        activeJobs[taskId] = job
    }

    private fun resolveOutputDirectory(req: ProDownloadRequest, configuredPath: String): File {
        val feature = if (req.isAudioOnly) {
            com.kclab.kcplayer.util.KCStorageFeature.AUDIO_DOWNLOADS
        } else {
            com.kclab.kcplayer.util.KCStorageFeature.VIDEO_DOWNLOADS
        }
        val featureDir = com.kclab.kcplayer.util.KCStorageManager.getFeatureDir(this, feature)
        val customBase = configuredPath.trim().takeIf { it.isNotBlank() }?.let { File(it) }
        val baseDir = when {
            featureDir.exists() && featureDir.canWrite() -> featureDir
            customBase != null && (customBase.exists() || customBase.mkdirs()) && customBase.canWrite() -> customBase
            else -> featureDir
        }
        if (!baseDir.exists()) runCatching { baseDir.mkdirs() }

        return if (req.playlistFolderName.isNotBlank()) {
            val safePlaylist = ProMediaParser.sanitizeFileName(req.playlistFolderName, 48, "Playlist")
            File(baseDir, safePlaylist).apply { if (!exists()) mkdirs() }
        } else {
            baseDir
        }
    }

    private fun persistChaptersForSavedFile(savedFile: File, chapters: List<ProChapterItem>) {
        runCatching {
            val prefs = getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
            val key = "video_chapters_${savedFile.absolutePath.hashCode()}"
            val arr = JSONArray()
            chapters.forEach { ch ->
                arr.put("${ch.title}::${ch.startTimeSeconds * 1000L}")
            }
            prefs.edit().putString(key, arr.toString()).apply()
        }
    }

    private fun parseCustomHeaders(raw: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        raw.lines().forEach { line ->
            val colon = line.indexOf(':')
            if (colon > 0) {
                val k = line.substring(0, colon).trim()
                val v = line.substring(colon + 1).trim()
                if (k.isNotBlank() && v.isNotBlank()) map[k] = v
            }
        }
        return map
    }

    private fun cleanupPartFilesForTask(taskId: Long) {
        runCatching {
            val workDir = File(cacheDir, "kc_dl_work")
            if (workDir.exists()) {
                workDir.listFiles()?.forEach { f ->
                    if (f.name.startsWith("task_${taskId}")) {
                        f.deleteRecursively()
                    }
                }
            }
        }
    }

    private fun resolveMimeTypeForFile(file: File, isAudioOnly: Boolean): String {
        return when (file.extension.lowercase(Locale.US)) {
            "mp4", "m4v" -> "video/mp4"
            "webm" -> if (isAudioOnly) "audio/webm" else "video/webm"
            "mkv" -> "video/x-matroska"
            "mov" -> "video/quicktime"
            "ts" -> "video/mp2t"
            "mp3" -> "audio/mpeg"
            "m4a", "aac" -> "audio/mp4"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "ogg", "opus" -> "audio/ogg"
            else -> if (isAudioOnly) "audio/*" else "video/*"
        }
    }

    private fun updateNotificationForTask(taskId: Long) {
        val task = DownloadProgressHub.tasks.value.firstOrNull { it.id == taskId } ?: return
        val isPaused = task.statusType == DownloadStatusType.PAUSED
        val isNetPaused = task.statusType == DownloadStatusType.PAUSED_NETWORK
        val pct = task.progressPercent.toInt().coerceIn(0, 100)

        val contentLine = when {
            isNetPaused -> "Paused • Waiting for network • ${task.sizeText}"
            isPaused -> "Paused • ${task.sizeText} ($pct%)"
            task.statusType == DownloadStatusType.MERGING -> "Merging audio & video ($pct%) • ${task.sizeText}"
            else -> listOf(task.sizeText, task.speedText, task.etaText.takeIf { it.isNotBlank() }?.let { "$it left" })
                .filterNotNull()
                .filter { it.isNotBlank() }
                .joinToString(" • ")
                .ifBlank { "${pct}%" }
        }

        val notif = buildDownloadNotification(
            taskId = taskId,
            title = task.title,
            contentText = contentLine,
            progressPercent = pct,
            indeterminate = task.totalBytes <= 0L && task.statusType == DownloadStatusType.DOWNLOADING,
            isPaused = isPaused,
            isNetworkPaused = isNetPaused
        )

        if (taskId == lastNotificationTaskId || lastNotificationTaskId == -1L) {
            lastNotificationTaskId = taskId
            notificationManager.notify(FG_NOTIF_ID, notif)
        } else {
            notificationManager.notify(notificationIdFor(taskId), notif)
        }
    }

    private fun buildDownloadNotification(
        taskId: Long,
        title: String,
        contentText: String,
        progressPercent: Int,
        indeterminate: Boolean,
        isPaused: Boolean,
        isNetworkPaused: Boolean
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_DOWNLOAD_QUEUE, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleAction = if (isPaused || isNetworkPaused) ACTION_RESUME else ACTION_PAUSE
        val toggleLabel = if (isPaused || isNetworkPaused) "Resume" else "Pause"
        val togglePending = PendingIntent.getService(
            this,
            notificationIdFor(taskId) * 2,
            Intent(this, DownloadForegroundService::class.java).apply {
                action = toggleAction
                putExtra(EXTRA_TASK_ID, taskId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelPending = PendingIntent.getService(
            this,
            notificationIdFor(taskId) * 2 + 1,
            Intent(this, DownloadForegroundService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_TASK_ID, taskId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val subBadge = when {
            isNetworkPaused -> "Offline • Waiting"
            isPaused -> "Paused • $progressPercent%"
            else -> "$progressPercent%"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(contentText)
            .setSubText(subBadge)
            .setOnlyAlertOnce(true)
            .setOngoing(!isPaused)
            .setProgress(100, progressPercent, indeterminate)
            .setContentIntent(openIntent)
            .addAction(0, toggleLabel, togglePending)
            .addAction(0, "Cancel", cancelPending)
            .build()
    }

    private fun postCompletionNotification(
        taskId: Long,
        title: String,
        subtitle: String,
        isError: Boolean
    ) {
        val openIntent = PendingIntent.getActivity(
            this,
            notificationIdFor(taskId),
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_DOWNLOAD_QUEUE, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setAutoCancel(true)
            .setOngoing(false)
            .setContentIntent(openIntent)
            .build()
        notificationManager.notify(notificationIdFor(taskId) + 10000, notif)
        if (isError) {
            notificationManager.cancel(notificationIdFor(taskId))
        }
    }

    private fun checkStopSelf() {
        val hasPending = synchronized(queueLock) { pendingQueue.isNotEmpty() }
        if (activeJobs.isEmpty() && !hasPending && networkPausedIds.isEmpty()) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun notificationIdFor(taskId: Long): Int = (4200 + (taskId % 10000L)).toInt()

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "KC Player Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Live multi-thread download progress and controls"
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15+ enforces a strict 6-hour foreground limit on dataSync services.
        // Gracefully pause running jobs and stop foreground before the OS throws RemoteServiceException.
        AppLogger.log("WARN", "DownloadService", "Foreground dataSync timeout reached; pausing active downloads cleanly")
        val activeIds = activeJobs.keys.toList()
        activeIds.forEach { id ->
            userPausedIds.add(id)
            activeJobs.remove(id)?.cancel()
            DownloadProgressHub.updateTask(id) {
                it.copy(
                    status = DownloadStatusType.PAUSED.label,
                    statusType = DownloadStatusType.PAUSED,
                    speedBytesPerSec = 0L,
                    speedText = "Paused (Tap Resume)",
                    etaText = ""
                )
            }
            runCatching { updateNotificationForTask(id) }
        }
        synchronized(queueLock) { pendingQueue.clear() }
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH) }
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        networkCallback?.let { cb ->
            runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
        }
        serviceScope.cancel()
    }
}
