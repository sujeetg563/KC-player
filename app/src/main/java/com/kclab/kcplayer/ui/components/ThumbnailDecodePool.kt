package com.kclab.kcplayer.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.os.Build
import coil.ImageLoader
import coil.annotation.ExperimentalCoilApi
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore

/**
 * Shared two-lane coordination pool and dedicated persistent JPEG cache for KC Player video & ZIP thumbnails:
 *
 * - **Fast Lane ([fastDecodeSemaphore], 4 permits):** OS `loadThumbnail`, `ThumbnailUtils`,
 *   `MediaMetadataRetriever`, ZIP cover images, and O(1) STORED ZIP slices (10–80ms).
 * - **Heavy Lane ([heavyDecodeSemaphore], 1 permit):** Offscreen LibVLC HW/SW decoding and
 *   DEFLATED ZIP extraction/streaming — completely isolated so heavy 4K/MKV/ZIPs NEVER stall fast MP4s.
 * - **Dedicated Persistent JPEG Cache (`cacheDir/kc_thumbs_v4`):** Isolated from Coil's general
 *   image cache so expensive heavy/ZIP thumbnails survive browsing and load in <5ms forever.
 */
internal object ThumbnailDecodePool {

    const val THUMB_WIDTH = 320
    const val THUMB_HEIGHT = 180
    const val MAX_FAST_DECODES = 4
    const val MAX_HEAVY_DECODES = 1

    const val PERSISTENT_CACHE_DIR_NAME = "kc_thumbs_v4"
    const val ZIP_TEMP_DIR_NAME = "kc_zip_thumb_tmp"

    private const val MAX_PERSISTENT_CACHE_BYTES = 64L * 1024L * 1024L
    private const val MAX_NEGATIVE_CACHE_ENTRIES = 4096
    private const val JPEG_CACHE_QUALITY = 84
    private const val NEGATIVE_CACHE_TTL_MS = 15_000L
    private const val PRUNE_EVERY_N_WRITES = 64
    private const val TOUCH_INTERVAL_MS = 24L * 60L * 60L * 1000L

    val fastDecodeSemaphore = Semaphore(MAX_FAST_DECODES)
    val heavyDecodeSemaphore = Semaphore(MAX_HEAVY_DECODES)
    val decodeSemaphore: Semaphore get() = fastDecodeSemaphore

    private val STAGEFRIGHT_UNRELIABLE_EXTENSIONS = setOf(
        "avi", "flv", "wmv", "ts", "m2ts", "mts", "vob",
        "mpg", "mpeg", "ogv", "rmvb", "rm", "divx", "asf", "f4v", "mxf"
    )

    private data class FailureRecord(val count: Int, val timestampMs: Long)
    private val failedSessionKeys = ConcurrentHashMap<String, FailureRecord>()
    private val writeCounter = AtomicInteger(0)

    fun isStagefrightUnreliableExtension(pathOrName: String?): Boolean {
        if (pathOrName.isNullOrBlank()) return false
        val leaf = pathOrName.substringAfterLast('/').substringAfterLast('\\')
        val ext = leaf.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in STAGEFRIGHT_UNRELIABLE_EXTENSIONS
    }

    fun isFailed(key: String): Boolean {
        val record = failedSessionKeys[key] ?: return false
        if (record.count < 2) return false
        val age = System.currentTimeMillis() - record.timestampMs
        if (age > NEGATIVE_CACHE_TTL_MS) {
            failedSessionKeys.remove(key)
            return false
        }
        return true
    }

    fun markFailed(key: String) {
        if (failedSessionKeys.size >= MAX_NEGATIVE_CACHE_ENTRIES) {
            failedSessionKeys.clear()
        }
        val prev = failedSessionKeys[key]?.count ?: 0
        failedSessionKeys[key] = FailureRecord(count = prev + 1, timestampMs = System.currentTimeMillis())
    }

    fun clearFailure(key: String) {
        failedSessionKeys.remove(key)
    }

    fun clearSessionFailures() {
        failedSessionKeys.clear()
    }

    fun persistentCacheDir(context: Context): File =
        File(resolveAppContext(context).cacheDir, PERSISTENT_CACHE_DIR_NAME)

    fun zipTempDir(context: Context): File =
        File(resolveAppContext(context).cacheDir, ZIP_TEMP_DIR_NAME)

    fun clearPersistentCache(context: Context) {
        runCatching { persistentCacheDir(context).deleteRecursively() }
        runCatching { zipTempDir(context).deleteRecursively() }
    }

    fun cleanupStaleTempDir(context: Context) {
        runCatching {
            val dir = zipTempDir(context)
            if (dir.exists()) {
                dir.listFiles()?.forEach { runCatching { it.delete() } }
            }
        }
    }

    private fun hashKeyToFileName(cacheKey: String): String {
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            val digest = md.digest(cacheKey.toByteArray(Charsets.UTF_8))
            val sb = StringBuilder(digest.size * 2 + 4)
            for (b in digest) {
                val v = b.toInt() and 0xFF
                sb.append(HEX_CHARS[v ushr 4])
                sb.append(HEX_CHARS[v and 0x0F])
            }
            sb.append(".jpg")
            sb.toString()
        }.getOrElse {
            "k_${cacheKey.hashCode().toUInt().toString(16)}.jpg"
        }
    }

    fun readPersistentThumb(context: Context, diskKey: String): Bitmap? {
        return runCatching {
            val file = File(persistentCacheDir(context), hashKeyToFileName(diskKey))
            if (!file.exists() || !file.isFile || file.length() <= 0L) return@runCatching null
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, opts)
                ?.takeIf { it.width > 0 && it.height > 0 }
            if (bmp != null) {
                val now = System.currentTimeMillis()
                if (now - file.lastModified() > TOUCH_INTERVAL_MS) {
                    runCatching { file.setLastModified(now) }
                }
            } else {
                // Corrupt file — clean up so it can be re-decoded
                runCatching { file.delete() }
            }
            bmp
        }.getOrNull()
    }

    fun writePersistentThumb(context: Context, diskKey: String, bitmap: Bitmap) {
        runCatching {
            val dir = persistentCacheDir(context)
            if (!dir.exists()) dir.mkdirs()
            val fileName = hashKeyToFileName(diskKey)
            val target = File(dir, fileName)
            val tmp = File(dir, ".$fileName.${Thread.currentThread().id}.tmp")

            val safeBmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.RGB_565, false)
                    ?: bitmap.copy(Bitmap.Config.ARGB_8888, false)
                    ?: return
            } else {
                bitmap
            }
            val shouldRecycleCopy = safeBmp !== bitmap
            try {
                var ok = false
                BufferedOutputStream(FileOutputStream(tmp), 16384).use { out ->
                    ok = safeBmp.compress(Bitmap.CompressFormat.JPEG, JPEG_CACHE_QUALITY, out)
                    out.flush()
                }
                if (ok && tmp.length() > 0L) {
                    if (!tmp.renameTo(target)) {
                        runCatching {
                            target.delete()
                            tmp.renameTo(target)
                        }
                    }
                } else {
                    runCatching { tmp.delete() }
                }
            } finally {
                if (tmp.exists()) runCatching { tmp.delete() }
                if (shouldRecycleCopy) runCatching { safeBmp.recycle() }
            }

            if (writeCounter.incrementAndGet() % PRUNE_EVERY_N_WRITES == 0) {
                prunePersistentCacheIfNeeded(dir)
            }
        }
    }

    private fun prunePersistentCacheIfNeeded(dir: File) {
        runCatching {
            val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".jpg") } ?: return
            var total = 0L
            for (f in files) total += f.length()
            if (total <= MAX_PERSISTENT_CACHE_BYTES) return

            val targetBytes = (MAX_PERSISTENT_CACHE_BYTES * 3L) / 4L
            files.sortBy { it.lastModified() }
            for (f in files) {
                if (total <= targetBytes) break
                val len = f.length()
                if (f.delete()) {
                    total -= len
                }
            }
        }
    }

    fun readAnyDiskCache(
        context: Context,
        imageLoader: ImageLoader,
        diskKey: String
    ): Bitmap? {
        readPersistentThumb(context, diskKey)?.let { return it }
        val fromCoil = readBitmapFromDiskCache(imageLoader, diskKey)
        if (fromCoil != null) {
            // Backfill dedicated persistent cache so Coil eviction never loses it
            writePersistentThumb(context, diskKey, fromCoil)
        }
        return fromCoil
    }

    fun writeAllDiskCaches(
        context: Context,
        imageLoader: ImageLoader,
        diskKey: String,
        bitmap: Bitmap
    ) {
        writePersistentThumb(context, diskKey, bitmap)
        writeBitmapToDiskCache(imageLoader, diskKey, bitmap)
    }

    fun ensureSoftwareBitmap(src: Bitmap): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && src.config == Bitmap.Config.HARDWARE) {
            val copy = runCatching { src.copy(Bitmap.Config.RGB_565, false) }.getOrNull()
                ?: runCatching { src.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
            if (copy != null) {
                runCatching { src.recycle() }
                return copy
            }
        }
        return src
    }

    /**
     * Fast 16-point luma probe (< 0.05ms) to detect pitch-black studio intro frames so we can try
     * the next timestamp and display a real visible video scene.
     */
    fun isMostlyBlackFrame(bitmap: Bitmap): Boolean {
        val soft = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
            return false
        } else {
            bitmap
        }
        val w = soft.width
        val h = soft.height
        if (w < 8 || h < 8) return false
        return runCatching {
            var brightSamples = 0
            for (gy in 1..4) {
                val y = (h * gy) / 5
                for (gx in 1..4) {
                    val x = (w * gx) / 5
                    val pixel = soft.getPixel(x, y)
                    val luma = (Color.red(pixel) * 299 + Color.green(pixel) * 587 + Color.blue(pixel) * 114) / 1000
                    if (luma > 14) {
                        brightSamples++
                        if (brightSamples >= 2) return@runCatching false
                    }
                }
            }
            true
        }.getOrDefault(false)
    }

    @OptIn(ExperimentalCoilApi::class)
    fun readBitmapFromDiskCache(
        imageLoader: ImageLoader,
        diskKey: String
    ): Bitmap? {
        val diskCache = imageLoader.diskCache ?: return null
        return runCatching {
            diskCache.openSnapshot(diskKey)?.use { snapshot ->
                val file = snapshot.data.toFile()
                if (!file.exists() || file.length() <= 0L) return@use null
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                    ?.takeIf { it.width > 0 && it.height > 0 }
            }
        }.getOrNull()
    }

    @OptIn(ExperimentalCoilApi::class)
    fun writeBitmapToDiskCache(
        imageLoader: ImageLoader,
        diskKey: String,
        bitmap: Bitmap
    ) {
        val diskCache = imageLoader.diskCache ?: return
        runCatching {
            val safeBmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.RGB_565, false)
                    ?: bitmap.copy(Bitmap.Config.ARGB_8888, false)
                    ?: return
            } else {
                bitmap
            }
            val shouldRecycleCopy = safeBmp !== bitmap
            try {
                val editor = diskCache.openEditor(diskKey) ?: return
                var committed = false
                try {
                    BufferedOutputStream(editor.data.toFile().outputStream(), 16384).use { out ->
                        val ok = safeBmp.compress(Bitmap.CompressFormat.JPEG, JPEG_CACHE_QUALITY, out)
                        out.flush()
                        if (ok) {
                            editor.commit()
                            committed = true
                        }
                    }
                } finally {
                    if (!committed) {
                        runCatching { editor.abort() }
                    }
                }
            } finally {
                if (shouldRecycleCopy) runCatching { safeBmp.recycle() }
            }
        }
    }

    /**
     * Extracts a single scaled (~320x180) video frame from an already-configured [MediaMetadataRetriever].
     * Uses smart timestamps that skip black intro frames without seeking hours deep into multi-GB movies.
     * Caller MUST release [retriever] in a `finally` block.
     */
    suspend fun extractScaledFrame(
        retriever: MediaMetadataRetriever,
        reqWidth: Int = THUMB_WIDTH,
        reqHeight: Int = THUMB_HEIGHT
    ): Bitmap? {
        currentCoroutineContext().ensureActive()

        val durationMs = runCatching {
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        }.getOrDefault(0L)

        val candidatePositionsUs = buildList {
            if (durationMs > 25_000L) {
                add(minOf(durationMs / 10L, 15_000L).coerceAtLeast(3_000L) * 1000L)
                add(2_000_000L)
                add(0L)
                add(minOf(durationMs / 4L, 45_000L) * 1000L)
            } else if (durationMs > 3_000L) {
                add(1_500_000L)
                add((durationMs * 1000L) / 2L)
                add(0L)
            } else {
                add(1_000_000L)
                add(0L)
            }
        }.distinct()

        var backupBlackFrame: Bitmap? = null
        for (posUs in candidatePositionsUs) {
            currentCoroutineContext().ensureActive()
            val frame = decodeFrameAt(
                retriever = retriever,
                timeUs = posUs,
                option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                reqWidth = reqWidth,
                reqHeight = reqHeight
            )
            if (frame != null) {
                if (!isMostlyBlackFrame(frame)) {
                    runCatching { backupBlackFrame?.recycle() }
                    return frame
                }
                if (backupBlackFrame == null) {
                    backupBlackFrame = frame
                } else {
                    runCatching { frame.recycle() }
                }
            }
        }
        if (backupBlackFrame != null) return backupBlackFrame

        currentCoroutineContext().ensureActive()
        return decodeFrameAt(
            retriever = retriever,
            timeUs = 0L,
            option = MediaMetadataRetriever.OPTION_CLOSEST,
            reqWidth = reqWidth,
            reqHeight = reqHeight
        ) ?: decodeFrameAt(
            retriever = retriever,
            timeUs = -1L,
            option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            reqWidth = reqWidth,
            reqHeight = reqHeight
        )
    }

    private fun decodeFrameAt(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        option: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Bitmap? {
        var raw: Bitmap? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && timeUs >= 0L) {
            raw = try {
                val params = MediaMetadataRetriever.BitmapParams().apply {
                    preferredConfig = Bitmap.Config.RGB_565
                }
                retriever.getScaledFrameAtTime(timeUs, option, reqWidth, reqHeight, params)
            } catch (_: OutOfMemoryError) {
                null
            } catch (_: Throwable) {
                null
            }
        }
        if (raw == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && timeUs >= 0L) {
            raw = try {
                retriever.getScaledFrameAtTime(timeUs, option, reqWidth, reqHeight)
            } catch (_: OutOfMemoryError) {
                null
            } catch (_: Throwable) {
                null
            }
        }
        if (raw == null) {
            raw = try {
                if (timeUs < 0L) retriever.frameAtTime else retriever.getFrameAtTime(timeUs, option)
            } catch (_: OutOfMemoryError) {
                null
            } catch (_: Throwable) {
                null
            }
        }
        val bmp = raw ?: return null

        if (bmp.width <= 0 || bmp.height <= 0) {
            runCatching { bmp.recycle() }
            return null
        }

        return scaleDownToThumb(ensureSoftwareBitmap(bmp), reqWidth, reqHeight)
    }

    fun scaleDownToThumb(
        src: Bitmap,
        maxWidth: Int = THUMB_WIDTH,
        maxHeight: Int = THUMB_HEIGHT
    ): Bitmap {
        val softSrc = ensureSoftwareBitmap(src)
        if (softSrc.width <= maxWidth && softSrc.height <= maxHeight) return softSrc
        val ratio = minOf(
            maxWidth.toFloat() / softSrc.width.toFloat(),
            maxHeight.toFloat() / softSrc.height.toFloat()
        ).coerceAtMost(1f)
        val targetW = (softSrc.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (softSrc.height * ratio).toInt().coerceAtLeast(1)
        return try {
            val scaled = Bitmap.createScaledBitmap(softSrc, targetW, targetH, true)
            if (scaled !== softSrc) softSrc.recycle()
            scaled
        } catch (_: OutOfMemoryError) {
            softSrc
        }
    }

    fun resolveAppContext(context: Context): Context = context.applicationContext ?: context

    private val HEX_CHARS = "0123456789abcdef".toCharArray()
}
