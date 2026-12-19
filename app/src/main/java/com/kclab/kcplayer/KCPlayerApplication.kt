package com.kclab.kcplayer

import android.app.Application
import android.content.ComponentCallbacks2
import android.os.StrictMode
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.kclab.kcplayer.data.local.KCPlayerDatabase
import com.kclab.kcplayer.data.repository.MediaRepository
import com.kclab.kcplayer.data.repository.QueueRepository
import com.kclab.kcplayer.downloader.YouTubeExtractorEngine
import com.kclab.kcplayer.player.KCPlaybackManager
import com.kclab.kcplayer.ui.components.ThumbnailLoader
import com.kclab.kcplayer.ui.components.VideoThumbFetcher
import com.kclab.kcplayer.ui.components.VideoThumbKeyer
import com.kclab.kcplayer.ui.components.ZipThumbFetcher
import com.kclab.kcplayer.ui.components.ZipThumbKeyer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KCPlayerApplication : Application(), ImageLoaderFactory {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val database by lazy { KCPlayerDatabase.getDatabase(this) }
    val mediaRepository by lazy { MediaRepository(this, database.mediaDao()) }
    val queueRepository by lazy { QueueRepository(database.queueDao()) }
    val playbackManager by lazy { KCPlaybackManager(this, applicationScope) }

    override fun newImageLoader(): ImageLoader {
        val activityManager = getSystemService(android.app.ActivityManager::class.java)
        val isLowRam = activityManager?.isLowRamDevice == true
        val memCachePercent = if (isLowRam) 0.12 else 0.18
        return ImageLoader.Builder(this)
            .components {
                // Exact priority order: ZipThumb -> VideoThumb -> VideoFrameDecoder
                add(ZipThumbKeyer())
                add(VideoThumbKeyer())
                add(ZipThumbFetcher.Factory(this@KCPlayerApplication))
                add(VideoThumbFetcher.Factory(this@KCPlayerApplication))
                add(VideoFrameDecoder.Factory())
            }
            .crossfade(false)
            .allowHardware(true)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(memCachePercent)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("thumbs"))
                    .maxSizeBytes(100L * 1024L * 1024L)
                    .build()
            }
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        runCatching {
            val devNull = android.system.Os.open("/dev/null", android.system.OsConstants.O_WRONLY, 0)
            try {
                android.system.Os.dup2(devNull, android.system.OsConstants.STDOUT_FILENO)
                android.system.Os.dup2(devNull, android.system.OsConstants.STDERR_FILENO)
            } finally {
                runCatching { android.system.Os.close(devNull) }
            }
        }
        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads()
                    .detectDiskWrites()
                    .detectNetwork()
                    .penaltyLog()
                    .build()
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder()
                    .detectLeakedClosableObjects()
                    .detectActivityLeaks()
                    .penaltyLog()
                    .build()
            )
        }
        ThumbnailLoader.bindApplication(this)
        com.kclab.kcplayer.util.AppLogger.installGlobalCrashHandler(this)
        applicationScope.launch(Dispatchers.IO) {
            runCatching {
                YouTubeExtractorEngine.ensureInitialized()
                com.kclab.kcplayer.util.AppLogger.log("INFO", "YouTubeExtractor", "Initialized NewPipeExtractor + Native MediaMuxer engine")
            }.onFailure { err ->
                com.kclab.kcplayer.util.AppLogger.log("ERROR", "YouTubeExtractor", "Extractor init error: ${err.message}")
            }
            try {
                mediaRepository.warmUpFromRoom()
                mediaRepository.scanAllLocalMedia()
            } catch (_: Exception) {}
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            ThumbnailLoader.trimMemoryCache()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        ThumbnailLoader.trimMemoryCache()
    }
}
