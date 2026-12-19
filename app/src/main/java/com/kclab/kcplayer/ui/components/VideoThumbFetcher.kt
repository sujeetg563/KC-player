package com.kclab.kcplayer.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.MediaStore
import android.util.Size
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.request.Options
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Coil model representing a local video item whose thumbnail is loaded through KC Player's
 * two-lane hybrid pipeline:
 * 1. Persistent dedicated JPEG cache (`kc_thumbs_v4`) + Coil DiskCache (instant <5ms hit).
 * 2. Fast Lane (4 permits): Android 10+ `loadThumbnail`, `ThumbnailUtils`, `MediaMetadataRetriever`
 *    (auto-skipping Stagefright retries on known non-Stagefright formats like AVI/FLV/WMV/TS/VOB).
 * 3. Heavy Lane (1 isolated permit): Offscreen EGL14 `SurfaceTexture` LibVLC (HW -> SW FFmpeg)
 *    so heavy 4K 10-bit HEVC, AV1, MKV, AVI, TS videos decode reliably without stalling fast MP4s.
 */
data class VideoThumb(
    val uri: Uri,
    val filePath: String = "",
    val lastModified: Long = 0L,
    val fileSize: Long = 0L
)

class VideoThumbKeyer : Keyer<VideoThumb> {
    override fun key(data: VideoThumb, options: Options): String = buildKey(data)

    companion object {
        /**
         * Stable identity key independent of mutable playback timestamps (`dateModified` updates when
         * a video plays/resumes) so loaded thumbnails never flicker, change, or reload unnecessarily.
         */
        fun buildKey(data: VideoThumb): String {
            val canonical = data.filePath.trim().ifBlank { data.uri.toString() }
            return "vthumb_v4:$canonical:${data.fileSize}"
        }
    }
}

class VideoThumbFetcher(
    private val context: Context,
    private val data: VideoThumb,
    private val options: Options,
    private val imageLoader: ImageLoader
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()

        val cacheKey = options.diskCacheKey ?: VideoThumbKeyer.buildKey(data)

        // 1. Dedicated persistent cache + Coil DiskCache hit (instant, bypasses both lanes)
        if (options.diskCachePolicy.readEnabled) {
            val cached = ThumbnailDecodePool.readAnyDiskCache(context, imageLoader, cacheKey)
            if (cached != null) {
                ThumbnailDecodePool.clearFailure(cacheKey)
                return@withContext DrawableResult(
                    drawable = BitmapDrawable(context.resources, cached),
                    isSampled = true,
                    dataSource = DataSource.DISK
                )
            }
        }

        // 2. Transient session negative cache
        if (ThumbnailDecodePool.isFailed(cacheKey)) {
            return@withContext null
        }

        val skipStagefrightRetries = ThumbnailDecodePool.isStagefrightUnreliableExtension(
            data.filePath.ifBlank { data.uri.lastPathSegment ?: data.uri.toString() }
        )

        // 3. Fast Lane (4 permits) — never holds semaphore during slow LibVLC heavy decode!
        val fastDecoded: Bitmap? = ThumbnailDecodePool.fastDecodeSemaphore.withPermit {
            currentCoroutineContext().ensureActive()

            if (options.diskCachePolicy.readEnabled) {
                val cachedAfterWait = ThumbnailDecodePool.readAnyDiskCache(context, imageLoader, cacheKey)
                if (cachedAfterWait != null) {
                    ThumbnailDecodePool.clearFailure(cacheKey)
                    return@withPermit cachedAfterWait
                }
            }
            if (ThumbnailDecodePool.isFailed(cacheKey)) return@withPermit null

            // Step A: Android 10+ (API 29+) ContentResolver.loadThumbnail (fast OS cache probe)
            val fromSystem = loadSystemThumbnailIfSupported()
            if (fromSystem != null) {
                persistDecoded(cacheKey, fromSystem)
                return@withPermit fromSystem
            }

            if (!skipStagefrightRetries) {
                currentCoroutineContext().ensureActive()

                // Step B: Direct ThumbnailUtils (fast local files)
                val fromThumbUtils = loadViaThumbnailUtils()
                if (fromThumbUtils != null) {
                    persistDecoded(cacheKey, fromThumbUtils)
                    return@withPermit fromThumbUtils
                }

                currentCoroutineContext().ensureActive()

                // Step C: MediaMetadataRetriever (direct path -> PFD -> Context+Uri)
                val fromRetriever = extractWithMediaMetadataRetriever()
                if (fromRetriever != null) {
                    persistDecoded(cacheKey, fromRetriever)
                    return@withPermit fromRetriever
                }
            }

            null
        }

        if (fastDecoded != null) {
            return@withContext DrawableResult(
                drawable = BitmapDrawable(context.resources, fastDecoded),
                isSampled = true,
                dataSource = DataSource.DISK
            )
        }

        currentCoroutineContext().ensureActive()

        // 4. Heavy Lane (1 dedicated permit) — Offscreen LibVLC EGL14 SurfaceTexture (HW -> SW FFmpeg)
        val heavyDecoded: Bitmap? = ThumbnailDecodePool.heavyDecodeSemaphore.withPermit {
            currentCoroutineContext().ensureActive()

            if (options.diskCachePolicy.readEnabled) {
                val cachedAfterWait = ThumbnailDecodePool.readAnyDiskCache(context, imageLoader, cacheKey)
                if (cachedAfterWait != null) {
                    ThumbnailDecodePool.clearFailure(cacheKey)
                    return@withPermit cachedAfterWait
                }
            }
            if (ThumbnailDecodePool.isFailed(cacheKey)) return@withPermit null

            val fromLibVlc = extractWithLibVlcFallback()
            if (fromLibVlc != null) {
                persistDecoded(cacheKey, fromLibVlc)
                return@withPermit fromLibVlc
            }

            if (currentCoroutineContext().isActive) {
                ThumbnailDecodePool.markFailed(cacheKey)
            }
            null
        }

        if (heavyDecoded == null) return@withContext null

        DrawableResult(
            drawable = BitmapDrawable(context.resources, heavyDecoded),
            isSampled = true,
            dataSource = DataSource.DISK
        )
    }

    private fun persistDecoded(cacheKey: String, bitmap: Bitmap) {
        ThumbnailDecodePool.clearFailure(cacheKey)
        if (options.diskCachePolicy.writeEnabled) {
            ThumbnailDecodePool.writeAllDiskCaches(context, imageLoader, cacheKey, bitmap)
        }
    }

    private suspend fun loadSystemThumbnailIfSupported(): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        if (!isMediaStoreVideoUri(data.uri)) return null

        val cancelSignal = CancellationSignal()
        val completionHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
            if (cause != null) {
                runCatching { cancelSignal.cancel() }
            }
        }
        return try {
            val raw = context.contentResolver.loadThumbnail(
                data.uri,
                Size(ThumbnailDecodePool.THUMB_WIDTH, ThumbnailDecodePool.THUMB_HEIGHT),
                cancelSignal
            )
            if (raw.width > 0 && raw.height > 0) {
                ThumbnailDecodePool.scaleDownToThumb(raw)
            } else {
                runCatching { raw.recycle() }
                null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Throwable) {
            null
        } finally {
            completionHandle.dispose()
        }
    }

    private suspend fun loadViaThumbnailUtils(): Bitmap? {
        val readableFilePath = resolveReadableFilePath(data.uri, data.filePath) ?: return null
        val cancelSignal = CancellationSignal()
        val completionHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
            if (cause != null) {
                runCatching { cancelSignal.cancel() }
            }
        }
        return try {
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ThumbnailUtils.createVideoThumbnail(
                    File(readableFilePath),
                    Size(ThumbnailDecodePool.THUMB_WIDTH, ThumbnailDecodePool.THUMB_HEIGHT),
                    cancelSignal
                )
            } else {
                @Suppress("DEPRECATION")
                ThumbnailUtils.createVideoThumbnail(
                    readableFilePath,
                    MediaStore.Images.Thumbnails.MINI_KIND
                )
            }
            if (raw != null && raw.width > 0 && raw.height > 0) {
                ThumbnailDecodePool.scaleDownToThumb(raw)
            } else {
                runCatching { raw?.recycle() }
                null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Throwable) {
            null
        } finally {
            completionHandle.dispose()
        }
    }

    private suspend fun extractWithMediaMetadataRetriever(): Bitmap? {
        val uri = data.uri
        val readableFilePath = resolveReadableFilePath(uri, data.filePath)

        // 1. Direct file path first when readable. If setDataSource succeeds cleanly but returns no frame,
        // the file IS accessible and Stagefright simply lacks codec support -> go straight to Heavy Lane!
        if (readableFilePath != null) {
            val (opened, bmp) = decodeWithRetrieverSource { retriever ->
                retriever.setDataSource(readableFilePath)
            }
            if (bmp != null) return bmp
            if (opened) return null
            currentCoroutineContext().ensureActive()
        }

        // 2. Content URI via ParcelFileDescriptor (works reliably on Scoped Storage / SAF URIs)
        if (uri.scheme.equals("content", ignoreCase = true)) {
            val result = try {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    decodeWithRetrieverSource { retriever ->
                        retriever.setDataSource(pfd.fileDescriptor)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
            if (result != null) {
                if (result.second != null) return result.second
                if (result.first) return null
            }
            currentCoroutineContext().ensureActive()
        }

        // 3. Direct Context+Uri fallback
        return decodeWithRetrieverSource { retriever ->
            retriever.setDataSource(context, uri)
        }.second
    }

    private suspend fun extractWithLibVlcFallback(): Bitmap? {
        val uri = data.uri
        val readableFilePath = resolveReadableFilePath(uri, data.filePath)
        if (readableFilePath != null) {
            val bmp = KCThumbnailExtractor.extractFromFilePath(context, readableFilePath)
            if (bmp != null) return bmp
            currentCoroutineContext().ensureActive()
        }
        if (uri.scheme.equals("content", ignoreCase = true)) {
            return KCThumbnailExtractor.extractFromContentUri(context, uri)
        }
        return null
    }

    /**
     * Returns `(sourceOpenedSuccessfully, decodedBitmap)` so callers can avoid redundant
     * PFD/URI retries when Stagefright opened the file cleanly but rejected its codec.
     */
    private suspend fun decodeWithRetrieverSource(
        configureSource: (MediaMetadataRetriever) -> Unit
    ): Pair<Boolean, Bitmap?> {
        currentCoroutineContext().ensureActive()
        val retriever = MediaMetadataRetriever()
        var opened = false
        return try {
            configureSource(retriever)
            opened = true
            true to ThumbnailDecodePool.extractScaledFrame(retriever)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: OutOfMemoryError) {
            opened to null
        } catch (_: Throwable) {
            opened to null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun resolveReadableFilePath(uri: Uri, filePath: String): String? {
        if (filePath.isNotBlank() && !filePath.contains("!/")) {
            val f = File(filePath)
            if (f.exists() && f.isFile && f.canRead()) return f.absolutePath
        }
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val p = uri.path
            if (!p.isNullOrBlank()) {
                val f = File(p)
                if (f.exists() && f.isFile && f.canRead()) return f.absolutePath
            }
        }
        return null
    }

    class Factory(private val context: Context) : Fetcher.Factory<VideoThumb> {
        override fun create(
            data: VideoThumb,
            options: Options,
            imageLoader: ImageLoader
        ): Fetcher {
            return VideoThumbFetcher(
                context = ThumbnailDecodePool.resolveAppContext(context),
                data = data,
                options = options,
                imageLoader = imageLoader
            )
        }
    }

    companion object {
        fun isMediaStoreVideoUri(uri: Uri): Boolean {
            if (!uri.scheme.equals("content", ignoreCase = true)) return false
            val path = uri.path.orEmpty()
            return path.contains("/video/media/", ignoreCase = true)
        }
    }
}
