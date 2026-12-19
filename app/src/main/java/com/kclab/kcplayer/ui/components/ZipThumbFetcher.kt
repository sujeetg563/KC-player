package com.kclab.kcplayer.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.request.Options
import com.kclab.kcplayer.player.ZipMediaStreamServer
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Coil model representing either:
 * - A `.zip` archive card (`allowArchiveFallback == true` or `entryName == null`): prioritizes embedded
 *   cover images, then tries the hint entry + up to 3 candidate videos (including nested `.zip` archives
 *   up to depth 3), else archive icon.
 * - A specific entry inside a `.zip` or nested `.zip` (`entryName = "inner.zip!/clip.mp4"`): decodes
 *   that entry via Fast Lane (`ZipEntryMediaDataSource` + Stagefright) -> Heavy Lane (bounded temp
 *   extract for DEFLATED `moov`-at-end MP4/MKV <= 100 MB, or LibVLC EGL14 over `ZipMediaStreamServer`).
 */
data class ZipThumb(
    val file: File,
    val entryName: String? = null,
    val lastModified: Long = 0L,
    val allowArchiveFallback: Boolean = false
)

class ZipThumbKeyer : Keyer<ZipThumb> {
    override fun key(data: ZipThumb, options: Options): String = buildKey(data)

    companion object {
        fun buildKey(data: ZipThumb): String {
            val entryPart = data.entryName ?: "*"
            val modeSuffix = if (data.allowArchiveFallback) ":arch" else ""
            return "zip_thumb_v4:${data.file.absolutePath}:$entryPart$modeSuffix"
        }
    }
}

class ZipThumbFetcher(
    private val context: Context,
    private val data: ZipThumb,
    private val options: Options,
    private val imageLoader: ImageLoader
) : Fetcher {

    private data class CandidateVideo(
        val entryChain: String,
        val isStored: Boolean,
        val sizeBytes: Long
    )

    private data class ArchiveScanResult(
        val imageBitmap: Bitmap?,
        val candidateVideos: List<CandidateVideo>
    )

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()

        val file = data.file
        val ext = file.extension.lowercase(Locale.US)
        if (ext != "zip") return@withContext null

        val cacheKey = options.diskCacheKey ?: ZipThumbKeyer.buildKey(data)

        // 1. Dedicated persistent cache + Coil DiskCache hit (instant, zero extraction)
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

        if (!file.exists() || !file.isFile || !file.canRead()) {
            return@withContext null
        }

        val heavyVideoCandidates = mutableListOf<String>()

        // 3. Fast Lane (4 permits) — images, O(1) STORED slices, faststart DEFLATED entries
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

            val entryName = data.entryName?.takeIf { it.isNotBlank() }

            if (!data.allowArchiveFallback && entryName != null) {
                val leafExt = entryExtension(entryName)
                when {
                    leafExt in IMAGE_EXTENSIONS -> {
                        val img = decodeImageEntryByChain(file, entryName)
                        if (img != null) {
                            persistDecoded(cacheKey, img)
                            return@withPermit img
                        }
                    }
                    leafExt == "zip" -> {
                        val scan = scanArchiveForCoverAndVideos(file, nestedZipChain = entryName, depth = 0)
                        if (scan.imageBitmap != null) {
                            persistDecoded(cacheKey, scan.imageBitmap)
                            return@withPermit scan.imageBitmap
                        }
                        for (cand in scan.candidateVideos.take(MAX_ARCHIVE_VIDEO_RETRIES)) {
                            currentCoroutineContext().ensureActive()
                            val fastFrame = decodeVideoEntryFastLane(file, cand.entryChain)
                            if (fastFrame != null) {
                                persistDecoded(cacheKey, fastFrame)
                                return@withPermit fastFrame
                            }
                            heavyVideoCandidates.add(cand.entryChain)
                        }
                    }
                    leafExt in VIDEO_EXTENSIONS -> {
                        val fastFrame = decodeVideoEntryFastLane(file, entryName)
                        if (fastFrame != null) {
                            persistDecoded(cacheKey, fastFrame)
                            return@withPermit fastFrame
                        }
                        heavyVideoCandidates.add(entryName)
                    }
                }
            } else {
                // Archive folder card mode: check fast embedded images first, then hint + up to 3 videos
                val nestedRoot = if (entryName != null && entryExtension(entryName) == "zip") {
                    entryName
                } else {
                    null
                }
                val scan = scanArchiveForCoverAndVideos(file, nestedZipChain = nestedRoot, depth = 0)
                if (scan.imageBitmap != null) {
                    persistDecoded(cacheKey, scan.imageBitmap)
                    return@withPermit scan.imageBitmap
                }

                val orderedCandidates = buildList {
                    if (entryName != null && entryExtension(entryName) in VIDEO_EXTENSIONS) {
                        add(entryName)
                    }
                    for (cand in scan.candidateVideos) {
                        if (cand.entryChain !in this) {
                            add(cand.entryChain)
                        }
                        if (size >= MAX_ARCHIVE_VIDEO_RETRIES) break
                    }
                }

                for (videoChain in orderedCandidates) {
                    currentCoroutineContext().ensureActive()
                    val fastFrame = decodeVideoEntryFastLane(file, videoChain)
                    if (fastFrame != null) {
                        persistDecoded(cacheKey, fastFrame)
                        return@withPermit fastFrame
                    }
                    heavyVideoCandidates.add(videoChain)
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

        if (heavyVideoCandidates.isEmpty()) {
            if (currentCoroutineContext().isActive) {
                ThumbnailDecodePool.markFailed(cacheKey)
            }
            return@withContext null
        }

        currentCoroutineContext().ensureActive()

        // 4. Heavy Lane (1 isolated permit) — DEFLATED temp-extract + LibVLC EGL14 fallback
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

            for (videoChain in heavyVideoCandidates) {
                currentCoroutineContext().ensureActive()
                val frame = decodeVideoEntryHeavyLane(file, videoChain)
                if (frame != null) {
                    persistDecoded(cacheKey, frame)
                    return@withPermit frame
                }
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

    private fun entryExtension(entryName: String): String {
        val leafName = entryName.substringAfterLast(ZipMediaStreamServer.NESTED_DELIMITER)
            .substringAfterLast('/')
        return leafName.substringAfterLast('.', "").lowercase(Locale.US)
    }

    private suspend fun scanArchiveForCoverAndVideos(
        file: File,
        nestedZipChain: String?,
        depth: Int
    ): ArchiveScanResult {
        val foundVideos = mutableListOf<CandidateVideo>()
        val nestedZipChains = mutableListOf<String>()

        val slice = if (nestedZipChain.isNullOrBlank()) {
            ZipMediaStreamServer.StoredSliceLocation(dataOffset = 0L, size = file.length())
        } else {
            ZipMediaStreamServer.resolveStoredEntrySlice(file, nestedZipChain)
        }

        if (slice != null && slice.size >= 22L) {
            val imageBitmap = try {
                RandomAccessFile(file, "r").use { raf ->
                    val entries = ZipMediaStreamServer.listEntriesInSlice(
                        raf = raf,
                        sliceStart = slice.dataOffset,
                        sliceLen = slice.size,
                        maxEntries = MAX_ENTRIES_TO_SCAN
                    )
                    for (entry in entries) {
                        currentCoroutineContext().ensureActive()
                        val name = entry.name
                        if (name.isBlank() || name.endsWith("/")) continue
                        if (name.startsWith("__MACOSX/", ignoreCase = true) || name.contains("/.")) continue
                        val fileName = name.substringAfterLast('/')
                        if (fileName.isBlank() || fileName.startsWith(".")) continue
                        val entryExt = fileName.substringAfterLast('.', "").lowercase(Locale.US)
                        val fullChain = if (nestedZipChain.isNullOrBlank()) {
                            name
                        } else {
                            "$nestedZipChain${ZipMediaStreamServer.NESTED_DELIMITER}$name"
                        }

                        if (entryExt in IMAGE_EXTENSIONS && entry.compressedSize <= 32L * 1024L * 1024L) {
                            val decodedImg = decodeImageEntryByChain(file, fullChain)
                            if (decodedImg != null) return@use decodedImg
                        } else if (entryExt in VIDEO_EXTENSIONS && foundVideos.size < 16) {
                            foundVideos.add(
                                CandidateVideo(
                                    entryChain = fullChain,
                                    isStored = entry.method == ZipEntry.STORED,
                                    sizeBytes = entry.uncompressedSize.coerceAtLeast(0L)
                                )
                            )
                        } else if (entryExt == "zip" &&
                            entry.method == ZipEntry.STORED &&
                            depth < MAX_NESTED_ZIP_DEPTH &&
                            nestedZipChains.size < 4
                        ) {
                            nestedZipChains.add(fullChain)
                        }
                    }
                    null
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }

            if (imageBitmap != null) {
                return ArchiveScanResult(imageBitmap = imageBitmap, candidateVideos = emptyList())
            }
        }

        // Prioritize STORED videos (instant O(1) seek) and smaller DEFLATED videos first
        foundVideos.sortWith(
            compareByDescending<CandidateVideo> { it.isStored }
                .thenBy { if (it.sizeBytes > 0L) it.sizeBytes else Long.MAX_VALUE }
        )

        if (foundVideos.isEmpty() && depth < MAX_NESTED_ZIP_DEPTH) {
            for (nested in nestedZipChains) {
                currentCoroutineContext().ensureActive()
                val sub = scanArchiveForCoverAndVideos(file, nested, depth + 1)
                if (sub.imageBitmap != null) return sub
                if (sub.candidateVideos.isNotEmpty()) {
                    foundVideos.addAll(sub.candidateVideos)
                    break
                }
            }
        }

        return ArchiveScanResult(imageBitmap = null, candidateVideos = foundVideos)
    }

    private suspend fun decodeImageEntryByChain(file: File, entryChain: String): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ZipMediaStreamServer.openEntryStream(file, entryChain)?.use { opened ->
                BitmapFactory.decodeStream(opened.inputStream, null, bounds)
            } ?: return null
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            currentCoroutineContext().ensureActive()

            val sampleSize = calculateInSampleSize(
                srcWidth = bounds.outWidth,
                srcHeight = bounds.outHeight,
                reqWidth = ThumbnailDecodePool.THUMB_WIDTH,
                reqHeight = ThumbnailDecodePool.THUMB_HEIGHT
            )
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = ZipMediaStreamServer.openEntryStream(file, entryChain)?.use { opened ->
                BitmapFactory.decodeStream(opened.inputStream, null, decodeOpts)
            }
            if (decoded != null && decoded.width > 0 && decoded.height > 0) {
                ThumbnailDecodePool.scaleDownToThumb(decoded)
            } else {
                null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Fast Lane Tier 1: Direct random-access [ZipEntryMediaDataSource] + `MediaMetadataRetriever`.
     * Handles STORED entries (any size, including ZIP64 & nested STORED zips) and faststart DEFLATED MP4s.
     */
    private suspend fun decodeVideoEntryFastLane(file: File, entryName: String): Bitmap? {
        currentCoroutineContext().ensureActive()
        if (ThumbnailDecodePool.isStagefrightUnreliableExtension(entryName)) {
            return null
        }

        val dataSource = ZipEntryMediaDataSource.open(file, entryName) ?: return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(dataSource)
            ThumbnailDecodePool.extractScaledFrame(retriever)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
            runCatching { dataSource.close() }
        }
    }

    /**
     * Heavy Lane Tier 2:
     * - Tier 2A (DEFLATED entries <= 100 MB): Extracts once to a short-lived temp file so Stagefright
     *   or LibVLC has instant random access to end-of-file `moov` atoms, then immediately deletes it
     *   (the resulting JPEG is permanently cached in `kc_thumbs_v4`).
     * - Tier 2B (STORED non-MP4/HEVC/AVI/TS or huge DEFLATED > 100 MB): Decodes via LibVLC EGL14
     *   over loopback `ZipMediaStreamServer`.
     */
    private suspend fun decodeVideoEntryHeavyLane(file: File, entryName: String): Bitmap? {
        currentCoroutineContext().ensureActive()

        val isStoredChain = ZipMediaStreamServer.resolveStoredEntrySlice(file, entryName) != null

        // Tier 2A: Bounded one-time temp extraction for DEFLATED entries (fixes moov-at-end MP4 & compressed MKV/AVI!)
        if (!isStoredChain) {
            val fromTemp = decodeDeflatedViaTempFile(file, entryName)
            if (fromTemp != null) return fromTemp
            currentCoroutineContext().ensureActive()
        }

        // Tier 2B: Loopback ZipMediaStreamServer + upgraded LibVLC EGL14 SurfaceTexture extractor
        val kczipUri = ZipMediaStreamServer.buildZipMediaUri(file.absolutePath, entryName)
        val httpUrl = ZipMediaStreamServer.resolveToHttpUrl(kczipUri) ?: return null
        return KCThumbnailExtractor.extractFromHttpUrl(context, httpUrl)
    }

    private suspend fun decodeDeflatedViaTempFile(file: File, entryName: String): Bitmap? {
        val opened = ZipMediaStreamServer.openEntryStream(file, entryName) ?: return null
        val expectedSize = opened.uncompressedSize
        if (expectedSize > MAX_TEMP_EXTRACT_BYTES) {
            runCatching { opened.close() }
            return null
        }

        val tempDir = ThumbnailDecodePool.zipTempDir(context)
        if (!tempDir.exists()) tempDir.mkdirs()

        val usableSpace = runCatching { tempDir.usableSpace }.getOrDefault(0L)
        val requiredHeadroom = (if (expectedSize > 0L) expectedSize else MAX_TEMP_EXTRACT_BYTES) + MIN_FREE_CACHE_HEADROOM_BYTES
        if (usableSpace < requiredHeadroom) {
            runCatching { opened.close() }
            return null
        }

        val ext = entryExtension(entryName).ifBlank { "mp4" }
        val tempFile = File(tempDir, "zt_${tempFileSeq.incrementAndGet()}_${System.nanoTime()}.$ext")
        return try {
            var written = 0L
            var exceededLimit = false
            opened.use { streamHolder ->
                BufferedOutputStream(FileOutputStream(tempFile), 65536).use { out ->
                    val buf = ByteArray(65536)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val r = streamHolder.inputStream.read(buf)
                        if (r <= 0) break
                        written += r
                        if (written > MAX_TEMP_EXTRACT_BYTES) {
                            exceededLimit = true
                            break
                        }
                        out.write(buf, 0, r)
                    }
                    out.flush()
                }
            }
            if (exceededLimit || written <= 0L) return null

            currentCoroutineContext().ensureActive()

            // First try MediaMetadataRetriever on the extracted local file (instant moov seek!)
            if (!ThumbnailDecodePool.isStagefrightUnreliableExtension(entryName)) {
                val retriever = MediaMetadataRetriever()
                val mmrFrame = try {
                    retriever.setDataSource(tempFile.absolutePath)
                    ThumbnailDecodePool.extractScaledFrame(retriever)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                } finally {
                    runCatching { retriever.release() }
                }
                if (mmrFrame != null) return mmrFrame
            }

            currentCoroutineContext().ensureActive()

            // Fallback to LibVLC directly on the extracted local file (fast random seek, no HTTP overhead)
            KCThumbnailExtractor.extractFromFilePath(context, tempFile.absolutePath)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { opened.close() }
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
    }

    private fun calculateInSampleSize(
        srcWidth: Int,
        srcHeight: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        var inSampleSize = 1
        if (srcHeight > reqHeight || srcWidth > reqWidth) {
            val halfHeight = srcHeight / 2
            val halfWidth = srcWidth / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    class Factory(private val context: Context) : Fetcher.Factory<ZipThumb> {
        override fun create(
            data: ZipThumb,
            options: Options,
            imageLoader: ImageLoader
        ): Fetcher = ZipThumbFetcher(
            context = ThumbnailDecodePool.resolveAppContext(context),
            data = data,
            options = options,
            imageLoader = imageLoader
        )
    }

    companion object {
        private const val MAX_ENTRIES_TO_SCAN = 1500
        private const val MAX_NESTED_ZIP_DEPTH = 3
        private const val MAX_ARCHIVE_VIDEO_RETRIES = 3
        private const val MAX_TEMP_EXTRACT_BYTES = 100L * 1024L * 1024L
        private const val MIN_FREE_CACHE_HEADROOM_BYTES = 64L * 1024L * 1024L
        private val tempFileSeq = AtomicLong(0L)

        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
        private val VIDEO_EXTENSIONS = setOf(
            "mp4", "m4v", "mkv", "mov", "3gp", "webm", "avi",
            "flv", "wmv", "ts", "m2ts", "mts", "mpg", "mpeg", "vob", "ogv", "rmvb", "divx"
        )
    }
}
