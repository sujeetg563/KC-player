package com.kclab.kcplayer.downloader

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat as AndroidMediaFormat
import android.media.MediaMuxer
import android.os.StatFs
import com.kclab.kcplayer.util.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request as OkHttpRequest
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URI
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.min

class NetworkDroppedException(message: String = "Network unavailable") : IOException(message)
class DownloadPausedException(message: String = "Paused by user") : IOException(message)
class ExpiredStreamUrlException(val httpCode: Int) : IOException("Stream URL expired (HTTP $httpCode)")
class InsufficientStorageException(val requiredBytes: Long, val availableBytes: Long) :
    IOException("Not enough free storage (${MultiThreadDownloadEngine.formatBytes(availableBytes)} free, need ${MultiThreadDownloadEngine.formatBytes(requiredBytes)})")

data class MultiThreadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long,
    val stageLabel: String,
    val activeThreads: Int,
    val partFilePath: String? = null
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Multi-Thread Chunked Download Engine:
 * - Up to 16x parallel HTTP Range connections writing to a private temporary `.part` file
 * - Exact byte-offset chunk persistence (`.part.meta`) for zero-loss pause/resume
 * - Automatic HTTP 403/410 expired CDN link refresh without losing downloaded bytes
 * - Progressive early-chunk priority for Play/Preview While Downloading
 * - Token-bucket Speed Limiter + StatFs Free Storage Check
 * - Parallel HLS `.m3u8` downloader + Native Android MediaMuxer + Subtitle/Chapter sidecars
 */
object MultiThreadDownloadEngine {

    private const val MAX_THREADS = 16
    private const val MIN_CHUNK_SIZE = 512L * 1024L // 512 KB minimum per thread
    private const val IO_BUFFER_SIZE = 64 * 1024
    private const val BROWSER_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(32, 2, TimeUnit.MINUTES))
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private data class ChunkRange(
        val index: Int,
        val start: Long,
        val end: Long,
        val current: AtomicLong
    ) {
        val completed: Boolean get() = current.get() > end
        val downloadedInChunk: Long get() = (current.get() - start).coerceIn(0L, (end - start + 1L).coerceAtLeast(0L))
    }

    fun checkFreeStorage(outputDir: File, estimatedBytes: Long): Pair<Boolean, Long> {
        if (!outputDir.exists()) outputDir.mkdirs()
        val stat = runCatching { StatFs(outputDir.absolutePath) }.getOrNull() ?: return true to Long.MAX_VALUE
        val available = stat.availableBytes
        val safetyMargin = 50L * 1024L * 1024L // 50 MB headroom
        if (estimatedBytes <= 0L) return (available > safetyMargin) to available
        return (available >= estimatedBytes + safetyMargin) to available
    }

    suspend fun downloadMediaTask(
        context: Context,
        taskId: Long,
        title: String,
        sourcePageUrl: String,
        initialVideoUrl: String,
        initialAudioUrl: String?,
        outputExt: String,
        isAdaptiveVideo: Boolean,
        isHls: Boolean,
        isAudioOnly: Boolean,
        resolutionHeight: Int,
        codecLabel: String,
        audioLanguage: String,
        subtitleUrl: String?,
        subtitleExt: String?,
        chapters: List<ProChapterItem>,
        outputDir: File,
        customHeaders: Map<String, String>,
        checkFreeSpace: Boolean,
        estimatedTotalBytes: Long,
        speedLimitMbPerSecProvider: () -> Float,
        isPausedProvider: () -> Boolean,
        isNetworkAllowedProvider: () -> Boolean,
        onProgress: (MultiThreadProgress) -> Unit
    ): File = withContext(Dispatchers.IO) {
        if (!outputDir.exists()) outputDir.mkdirs()

        if (checkFreeSpace) {
            val (hasSpace, available) = checkFreeStorage(outputDir, estimatedTotalBytes)
            if (!hasSpace) {
                throw InsufficientStorageException(estimatedTotalBytes + 50L * 1024L * 1024L, available)
            }
        }

        val safeBase = ProMediaParser.sanitizeFileName(title, 60, "KC_Media_$taskId")
        val ext = outputExt.lowercase(Locale.US).ifBlank { if (isAudioOnly) "m4a" else "mp4" }
        val finalTarget = resolveUniqueOutputFile(outputDir, safeBase, ext)

        val workDir = File(context.cacheDir, "kc_dl_work").apply { if (!exists()) mkdirs() }
        var currentVideoUrl = initialVideoUrl
        var currentAudioUrl = initialAudioUrl

        // HLS segmented playlist flow (staged in private cache .part first)
        if (isHls) {
            val hlsPart = File(workDir, "task_${taskId}_hls.ts.part")
            downloadHlsSegments(
                playlistUrl = currentVideoUrl,
                destFile = hlsPart,
                customHeaders = customHeaders,
                speedLimitMbPerSecProvider = speedLimitMbPerSecProvider,
                isPausedProvider = isPausedProvider,
                isNetworkAllowedProvider = isNetworkAllowedProvider,
                onProgress = onProgress
            )
            verifyCompletedPartFile(hlsPart, expectedMinBytes = 1024L)
            moveOrCopyAtomically(hlsPart, finalTarget)
            writePostProcessSidecars(finalTarget, subtitleUrl, subtitleExt, chapters, customHeaders)
            return@withContext finalTarget
        }

        // Single-file progressive or audio-only flow (staged in private cache .part first)
        if (!isAdaptiveVideo || currentAudioUrl.isNullOrBlank()) {
            val partFile = File(workDir, "task_${taskId}.$ext.part")
            val metaFile = File(workDir, "task_${taskId}.$ext.part.meta")

            downloadSingleTrackWithAutoRefresh(
                partFile = partFile,
                metaFile = metaFile,
                initialUrl = currentVideoUrl,
                sourcePageUrl = sourcePageUrl,
                refreshUrl = {
                    val refreshed = ProMediaParser.refreshStreamForResume(
                        sourcePageUrl = sourcePageUrl,
                        targetHeight = resolutionHeight,
                        targetCodec = codecLabel,
                        targetAudioLang = audioLanguage,
                        isAudioOnly = isAudioOnly,
                        customHeaders = customHeaders
                    )
                    refreshed?.first
                },
                customHeaders = customHeaders,
                stageLabel = "Downloading",
                prioritizeEarlyHeader = !isAudioOnly,
                speedLimitMbPerSecProvider = speedLimitMbPerSecProvider,
                isPausedProvider = isPausedProvider,
                isNetworkAllowedProvider = isNetworkAllowedProvider,
                onProgress = { p -> onProgress(p.copy(partFilePath = partFile.absolutePath)) }
            )

            verifyCompletedPartFile(partFile, expectedMinBytes = 512L)
            moveOrCopyAtomically(partFile, finalTarget)
            metaFile.delete()
            writePostProcessSidecars(finalTarget, subtitleUrl, subtitleExt, chapters, customHeaders)
            return@withContext finalTarget
        }

        // Adaptive DASH flow: 16x multi-thread video + 16x multi-thread audio -> private .part mux -> verified move
        val vidPart = File(workDir, "task_${taskId}_vid.part")
        val vidMeta = File(workDir, "task_${taskId}_vid.part.meta")
        val audPart = File(workDir, "task_${taskId}_aud.part")
        val audMeta = File(workDir, "task_${taskId}_aud.part.meta")

        downloadSingleTrackWithAutoRefresh(
            partFile = vidPart,
            metaFile = vidMeta,
            initialUrl = currentVideoUrl,
            sourcePageUrl = sourcePageUrl,
            refreshUrl = {
                val refreshed = ProMediaParser.refreshStreamForResume(
                    sourcePageUrl = sourcePageUrl,
                    targetHeight = resolutionHeight,
                    targetCodec = codecLabel,
                    targetAudioLang = audioLanguage,
                    isAudioOnly = false,
                    customHeaders = customHeaders
                )
                if (refreshed != null) {
                    currentVideoUrl = refreshed.first
                    if (!refreshed.second.isNullOrBlank()) currentAudioUrl = refreshed.second
                }
                refreshed?.first
            },
            customHeaders = customHeaders,
            stageLabel = "Downloading",
            prioritizeEarlyHeader = false,
            speedLimitMbPerSecProvider = speedLimitMbPerSecProvider,
            isPausedProvider = isPausedProvider,
            isNetworkAllowedProvider = isNetworkAllowedProvider,
            onProgress = { p ->
                val scaledTotal = max(p.totalBytes, estimatedTotalBytes)
                onProgress(p.copy(totalBytes = scaledTotal))
            }
        )

        val videoBytesDone = vidPart.length()

        val resolvedAudioUrl = currentAudioUrl
            ?: throw IllegalStateException("Missing audio stream URL for DASH download")
        downloadSingleTrackWithAutoRefresh(
            partFile = audPart,
            metaFile = audMeta,
            initialUrl = resolvedAudioUrl,
            sourcePageUrl = sourcePageUrl,
            refreshUrl = {
                val refreshed = ProMediaParser.refreshStreamForResume(
                    sourcePageUrl = sourcePageUrl,
                    targetHeight = resolutionHeight,
                    targetCodec = codecLabel,
                    targetAudioLang = audioLanguage,
                    isAudioOnly = false,
                    customHeaders = customHeaders
                )
                refreshed?.second
            },
            customHeaders = customHeaders,
            stageLabel = "Downloading",
            prioritizeEarlyHeader = false,
            speedLimitMbPerSecProvider = speedLimitMbPerSecProvider,
            isPausedProvider = isPausedProvider,
            isNetworkAllowedProvider = isNetworkAllowedProvider,
            onProgress = { p ->
                onProgress(
                    p.copy(
                        downloadedBytes = videoBytesDone + p.downloadedBytes,
                        totalBytes = videoBytesDone + max(p.totalBytes, p.downloadedBytes)
                    )
                )
            }
        )

        val audioBytesDone = audPart.length()
        val combinedSize = (videoBytesDone + audioBytesDone).coerceAtLeast(1L)
        val muxStartMs = System.currentTimeMillis()
        onProgress(
            MultiThreadProgress(
                downloadedBytes = 0L,
                totalBytes = combinedSize,
                speedBytesPerSec = 0L,
                etaSeconds = 0L,
                stageLabel = "Merging",
                activeThreads = 1
            )
        )

        val muxedFile = muxVideoAndAudio(
            workDir = workDir,
            taskId = taskId,
            videoFile = vidPart,
            audioFile = audPart,
            requestedOut = finalTarget
        ) { muxedBytes, totalMuxBytes ->
            val safeTotal = totalMuxBytes.coerceAtLeast(1L)
            val clampedDone = muxedBytes.coerceIn(0L, safeTotal)
            val elapsedMs = (System.currentTimeMillis() - muxStartMs).coerceAtLeast(1L)
            val speedBps = (clampedDone * 1000L) / elapsedMs
            val remBytes = (safeTotal - clampedDone).coerceAtLeast(0L)
            val etaSec = if (speedBps > 1024L && remBytes > 0L) remBytes / speedBps else 0L
            onProgress(
                MultiThreadProgress(
                    downloadedBytes = clampedDone,
                    totalBytes = safeTotal,
                    speedBytesPerSec = speedBps,
                    etaSeconds = etaSec,
                    stageLabel = "Merging",
                    activeThreads = 1
                )
            )
        }
        runCatching { vidPart.delete() }
        runCatching { vidMeta.delete() }
        runCatching { audPart.delete() }
        runCatching { audMeta.delete() }

        writePostProcessSidecars(muxedFile, subtitleUrl, subtitleExt, chapters, customHeaders)
        muxedFile
    }

    private suspend fun downloadSingleTrackWithAutoRefresh(
        partFile: File,
        metaFile: File,
        initialUrl: String,
        sourcePageUrl: String,
        refreshUrl: suspend () -> String?,
        customHeaders: Map<String, String>,
        stageLabel: String,
        prioritizeEarlyHeader: Boolean,
        speedLimitMbPerSecProvider: () -> Float,
        isPausedProvider: () -> Boolean,
        isNetworkAllowedProvider: () -> Boolean,
        onProgress: (MultiThreadProgress) -> Unit
    ) {
        var activeUrl = initialUrl
        var refreshAttempts = 0
        while (true) {
            try {
                downloadChunkedOrResumable(
                    url = activeUrl,
                    partFile = partFile,
                    metaFile = metaFile,
                    customHeaders = customHeaders,
                    stageLabel = stageLabel,
                    prioritizeEarlyHeader = prioritizeEarlyHeader,
                    speedLimitMbPerSecProvider = speedLimitMbPerSecProvider,
                    isPausedProvider = isPausedProvider,
                    isNetworkAllowedProvider = isNetworkAllowedProvider,
                    onProgress = onProgress
                )
                return
            } catch (expired: ExpiredStreamUrlException) {
                if (refreshAttempts >= 2 || sourcePageUrl.isBlank()) throw expired
                refreshAttempts++
                AppLogger.log("INFO", "MultiThreadDL", "HTTP ${expired.httpCode} expired URL; refreshing stream #$refreshAttempts")
                val fresh = refreshUrl()
                if (fresh.isNullOrBlank()) throw expired
                activeUrl = fresh
            }
        }
    }

    private suspend fun downloadChunkedOrResumable(
        url: String,
        partFile: File,
        metaFile: File,
        customHeaders: Map<String, String>,
        stageLabel: String,
        prioritizeEarlyHeader: Boolean,
        speedLimitMbPerSecProvider: () -> Float,
        isPausedProvider: () -> Boolean,
        isNetworkAllowedProvider: () -> Boolean,
        onProgress: (MultiThreadProgress) -> Unit
    ) {
        if (!isNetworkAllowedProvider()) throw NetworkDroppedException()
        if (isPausedProvider()) throw DownloadPausedException()

        // 1. Load existing chunk metadata if resuming, or probe server for Range & Content-Length
        val existingMeta = loadChunkMeta(metaFile)
        val totalBytes: Long
        val acceptsRanges: Boolean
        val chunks: List<ChunkRange>

        if (existingMeta != null && partFile.exists() && existingMeta.first > 0L && partFile.length() == existingMeta.first) {
            totalBytes = existingMeta.first
            acceptsRanges = existingMeta.second.size > 1
            chunks = existingMeta.second
        } else {
            val probe = probeStreamHeaders(url, customHeaders)
            totalBytes = probe.contentLength
            acceptsRanges = probe.acceptsRanges && totalBytes >= MIN_CHUNK_SIZE * 2

            if (acceptsRanges) {
                val threadCount = min(MAX_THREADS, max(1, (totalBytes / MIN_CHUNK_SIZE).toInt()))
                val chunkSize = totalBytes / threadCount
                chunks = (0 until threadCount).map { idx ->
                    val start = idx * chunkSize
                    val end = if (idx == threadCount - 1) totalBytes - 1L else (start + chunkSize - 1L)
                    ChunkRange(idx, start, end, AtomicLong(start))
                }
                RandomAccessFile(partFile, "rw").use { raf -> raf.setLength(totalBytes) }
                saveChunkMeta(metaFile, totalBytes, chunks)
            } else {
                chunks = emptyList()
            }
        }

        // Single-stream fallback (still supports byte-offset resume if server accepts Range!)
        if (!acceptsRanges || chunks.isEmpty()) {
            downloadSequentialResumable(
                url = url,
                partFile = partFile,
                knownTotalBytes = totalBytes,
                customHeaders = customHeaders,
                stageLabel = stageLabel,
                speedLimitMbPerSecProvider = speedLimitMbPerSecProvider,
                isPausedProvider = isPausedProvider,
                isNetworkAllowedProvider = isNetworkAllowedProvider,
                onProgress = onProgress
            )
            return
        }

        // 2. Parallel 16x multi-thread Range download
        val totalDownloaded = AtomicLong(chunks.sumOf { it.downloadedInChunk })
        val rateLimiter = TokenBucketRateLimiter(speedLimitMbPerSecProvider)
        val expiredFlag = AtomicBoolean(false)
        val expiredCode = AtomicLong(0L)
        val networkDroppedFlag = AtomicBoolean(false)
        val pausedFlag = AtomicBoolean(false)
        val lastReportMs = AtomicLong(System.currentTimeMillis())
        val lastReportBytes = AtomicLong(totalDownloaded.get())
        val lastMetaSaveMs = AtomicLong(System.currentTimeMillis())

        fun reportProgressIfDue(force: Boolean = false) {
            val now = System.currentTimeMillis()
            val prev = lastReportMs.get()
            if (!force && now - prev < 350L) return
            if (!lastReportMs.compareAndSet(prev, now)) return

            val currentBytes = totalDownloaded.get().coerceAtMost(totalBytes)
            val prevBytes = lastReportBytes.getAndSet(currentBytes)
            val dtMs = (now - prev).coerceAtLeast(1L)
            val speedBps = ((currentBytes - prevBytes).coerceAtLeast(0L) * 1000L) / dtMs
            val remaining = (totalBytes - currentBytes).coerceAtLeast(0L)
            val etaSec = if (speedBps > 1024L) remaining / speedBps else -1L
            val activeCount = chunks.count { !it.completed }

            onProgress(
                MultiThreadProgress(
                    downloadedBytes = currentBytes,
                    totalBytes = totalBytes,
                    speedBytesPerSec = speedBps,
                    etaSeconds = etaSec,
                    stageLabel = stageLabel,
                    activeThreads = activeCount,
                    partFilePath = partFile.absolutePath
                )
            )
            if (now - lastMetaSaveMs.get() >= 1500L) {
                lastMetaSaveMs.set(now)
                saveChunkMeta(metaFile, totalBytes, chunks)
            }
        }

        // For progressive preview: grab the first 512 KB of chunk 0 immediately so player header is intact
        if (prioritizeEarlyHeader && chunks.isNotEmpty() && !chunks[0].completed && chunks[0].current.get() == 0L) {
            val firstChunk = chunks[0]
            val headEnd = min(firstChunk.end, 512L * 1024L - 1L)
            downloadByteWindow(
                url = url,
                partFile = partFile,
                startOffset = 0L,
                endOffset = headEnd,
                chunk = firstChunk,
                customHeaders = customHeaders,
                totalDownloaded = totalDownloaded,
                rateLimiter = rateLimiter,
                isPausedProvider = isPausedProvider,
                isNetworkAllowedProvider = isNetworkAllowedProvider,
                onBytesWritten = { reportProgressIfDue() }
            )
            saveChunkMeta(metaFile, totalBytes, chunks)
        }

        try {
            coroutineScope {
                val pendingChunks = chunks.filter { !it.completed }
                pendingChunks.map { chunk ->
                    async(Dispatchers.IO) {
                        try {
                            while (!chunk.completed && currentCoroutineContext().isActive) {
                                if (pausedFlag.get() || isPausedProvider()) {
                                    pausedFlag.set(true)
                                    return@async
                                }
                                if (networkDroppedFlag.get() || !isNetworkAllowedProvider()) {
                                    networkDroppedFlag.set(true)
                                    return@async
                                }
                                if (expiredFlag.get()) return@async

                                val startOffset = chunk.current.get()
                                if (startOffset > chunk.end) break

                                downloadByteWindow(
                                    url = url,
                                    partFile = partFile,
                                    startOffset = startOffset,
                                    endOffset = chunk.end,
                                    chunk = chunk,
                                    customHeaders = customHeaders,
                                    totalDownloaded = totalDownloaded,
                                    rateLimiter = rateLimiter,
                                    isPausedProvider = { pausedFlag.get() || isPausedProvider() },
                                    isNetworkAllowedProvider = { !networkDroppedFlag.get() && isNetworkAllowedProvider() },
                                    onBytesWritten = { reportProgressIfDue() }
                                )
                            }
                        } catch (e: ExpiredStreamUrlException) {
                            expiredCode.set(e.httpCode.toLong())
                            expiredFlag.set(true)
                        } catch (_: DownloadPausedException) {
                            pausedFlag.set(true)
                        } catch (_: NetworkDroppedException) {
                            networkDroppedFlag.set(true)
                        } catch (io: IOException) {
                            if (!isNetworkAllowedProvider()) {
                                networkDroppedFlag.set(true)
                            } else {
                                throw io
                            }
                        }
                    }
                }.awaitAll()
            }
        } finally {
            saveChunkMeta(metaFile, totalBytes, chunks)
        }

        if (pausedFlag.get() || isPausedProvider()) throw DownloadPausedException()
        if (networkDroppedFlag.get() || !isNetworkAllowedProvider()) throw NetworkDroppedException()
        if (expiredFlag.get()) throw ExpiredStreamUrlException(expiredCode.get().toInt().takeIf { it > 0 } ?: 403)
        if (chunks.any { !it.completed }) {
            throw IOException("Download incomplete — one or more chunks did not finish")
        }
        if (!partFile.exists() || partFile.length() < totalBytes) {
            throw IOException("Downloaded file size verification failed")
        }
        reportProgressIfDue(force = true)
    }

    private suspend fun downloadByteWindow(
        url: String,
        partFile: File,
        startOffset: Long,
        endOffset: Long,
        chunk: ChunkRange,
        customHeaders: Map<String, String>,
        totalDownloaded: AtomicLong,
        rateLimiter: TokenBucketRateLimiter,
        isPausedProvider: () -> Boolean,
        isNetworkAllowedProvider: () -> Boolean,
        onBytesWritten: () -> Unit
    ) {
        val reqBuilder = OkHttpRequest.Builder()
            .url(url)
            .header("User-Agent", BROWSER_UA)
            .header("Range", "bytes=$startOffset-$endOffset")
        customHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

        downloadClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (resp.code == 403 || resp.code == 410) {
                throw ExpiredStreamUrlException(resp.code)
            }
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code} on chunk ${chunk.index}")
            }
            val body = resp.body ?: throw IOException("Empty chunk body")
            val input = body.byteStream()
            val buffer = ByteArray(IO_BUFFER_SIZE)
            var writePos = startOffset

            RandomAccessFile(partFile, "rw").use { raf ->
                raf.seek(writePos)
                while (currentCoroutineContext().isActive && writePos <= endOffset) {
                    if (isPausedProvider()) throw DownloadPausedException()
                    if (!isNetworkAllowedProvider()) throw NetworkDroppedException()

                    val maxToRead = min(buffer.size.toLong(), endOffset - writePos + 1L).toInt()
                    val read = input.read(buffer, 0, maxToRead)
                    if (read <= 0) break

                    raf.write(buffer, 0, read)
                    writePos += read
                    chunk.current.set(writePos)
                    totalDownloaded.addAndGet(read.toLong())
                    onBytesWritten()
                    rateLimiter.consume(read)
                }
            }
        }
    }

    private suspend fun downloadSequentialResumable(
        url: String,
        partFile: File,
        knownTotalBytes: Long,
        customHeaders: Map<String, String>,
        stageLabel: String,
        speedLimitMbPerSecProvider: () -> Float,
        isPausedProvider: () -> Boolean,
        isNetworkAllowedProvider: () -> Boolean,
        onProgress: (MultiThreadProgress) -> Unit
    ) {
        val existingLen = if (partFile.exists()) partFile.length() else 0L
        val reqBuilder = OkHttpRequest.Builder()
            .url(url)
            .header("User-Agent", BROWSER_UA)
        if (existingLen > 0L) {
            reqBuilder.header("Range", "bytes=$existingLen-")
        }
        customHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

        val rateLimiter = TokenBucketRateLimiter(speedLimitMbPerSecProvider)

        try {
            downloadClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 403 || resp.code == 410) {
                    throw ExpiredStreamUrlException(resp.code)
                }
                if (!resp.isSuccessful) {
                    throw IOException("HTTP ${resp.code}")
                }
                val isAppending = resp.code == 206 && existingLen > 0L
                val body = resp.body ?: throw IOException("Empty response body")
                val contentLen = body.contentLength()
                val totalBytes = when {
                    isAppending && contentLen > 0L -> existingLen + contentLen
                    contentLen > 0L -> contentLen
                    knownTotalBytes > 0L -> knownTotalBytes
                    else -> 0L
                }

                var downloaded = if (isAppending) existingLen else 0L
                var lastTickMs = System.currentTimeMillis()
                var lastTickBytes = downloaded
                val buffer = ByteArray(IO_BUFFER_SIZE)
                val input = body.byteStream()

                FileOutputStream(partFile, isAppending).use { output ->
                    while (currentCoroutineContext().isActive) {
                        if (isPausedProvider()) throw DownloadPausedException()
                        if (!isNetworkAllowedProvider()) throw NetworkDroppedException()

                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastTickMs >= 350L) {
                            val dtMs = (now - lastTickMs).coerceAtLeast(1L)
                            val speedBps = ((downloaded - lastTickBytes).coerceAtLeast(0L) * 1000L) / dtMs
                            val etaSec = if (totalBytes > downloaded && speedBps > 1024L) (totalBytes - downloaded) / speedBps else -1L
                            onProgress(
                                MultiThreadProgress(
                                    downloadedBytes = downloaded,
                                    totalBytes = max(totalBytes, downloaded),
                                    speedBytesPerSec = speedBps,
                                    etaSeconds = etaSec,
                                    stageLabel = stageLabel,
                                    activeThreads = 1,
                                    partFilePath = partFile.absolutePath
                                )
                            )
                            lastTickMs = now
                            lastTickBytes = downloaded
                        }
                        rateLimiter.consume(read)
                    }
                }
            }
        } catch (io: IOException) {
            if (io is DownloadPausedException || io is NetworkDroppedException || io is ExpiredStreamUrlException) throw io
            if (!isNetworkAllowedProvider()) throw NetworkDroppedException()
            throw io
        }
    }

    private suspend fun downloadHlsSegments(
        playlistUrl: String,
        destFile: File,
        customHeaders: Map<String, String>,
        speedLimitMbPerSecProvider: () -> Float,
        isPausedProvider: () -> Boolean,
        isNetworkAllowedProvider: () -> Boolean,
        onProgress: (MultiThreadProgress) -> Unit
    ) {
        if (!isNetworkAllowedProvider()) throw NetworkDroppedException()
        val reqBuilder = OkHttpRequest.Builder().url(playlistUrl).header("User-Agent", BROWSER_UA)
        customHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
        val manifest = downloadClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (resp.code == 403 || resp.code == 410) throw ExpiredStreamUrlException(resp.code)
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            resp.body?.string().orEmpty()
        }

        val baseUri = URI(playlistUrl)
        val segmentUrls = manifest.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { runCatching { baseUri.resolve(it).toString() }.getOrDefault(it) }
            .filter { ProMediaParser.validateHttpUrl(it) != null }

        if (segmentUrls.isEmpty()) throw IOException("No media segments found in HLS playlist")

        val segDir = File(destFile.parentFile, "${destFile.name}_segs").apply { if (!exists()) mkdirs() }
        val rateLimiter = TokenBucketRateLimiter(speedLimitMbPerSecProvider)
        val semaphore = Semaphore(MAX_THREADS)
        val completedCount = AtomicLong(0L)
        val bytesCount = AtomicLong(0L)
        val startMs = System.currentTimeMillis()
        val totalSegs = segmentUrls.size.toLong()

        try {
            coroutineScope {
                segmentUrls.mapIndexed { idx, segUrl ->
                    async(Dispatchers.IO) {
                        val segFile = File(segDir, "seg_${idx.toString().padStart(6, '0')}.ts")
                        if (segFile.exists() && segFile.length() > 0L) {
                            bytesCount.addAndGet(segFile.length())
                            completedCount.incrementAndGet()
                            return@async
                        }
                        semaphore.withPermit {
                            if (isPausedProvider()) throw DownloadPausedException()
                            if (!isNetworkAllowedProvider()) throw NetworkDroppedException()

                            val segReq = OkHttpRequest.Builder().url(segUrl).header("User-Agent", BROWSER_UA)
                                .apply { customHeaders.forEach { (k, v) -> header(k, v) } }
                                .build()
                            downloadClient.newCall(segReq).execute().use { resp ->
                                if (resp.code == 403 || resp.code == 410) throw ExpiredStreamUrlException(resp.code)
                                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} on HLS segment $idx")
                                val data = resp.body?.bytes() ?: ByteArray(0)
                                FileOutputStream(segFile).use { it.write(data) }
                                rateLimiter.consume(data.size)
                                val doneBytes = bytesCount.addAndGet(data.size.toLong())
                                val doneSegs = completedCount.incrementAndGet()
                                val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000.0
                                val speedBps = (doneBytes / elapsedSec).toLong()
                                val estTotal = if (doneSegs > 0) (doneBytes * totalSegs) / doneSegs else doneBytes
                                val eta = if (speedBps > 1024L && estTotal > doneBytes) (estTotal - doneBytes) / speedBps else -1L
                                onProgress(
                                    MultiThreadProgress(
                                        downloadedBytes = doneBytes,
                                        totalBytes = max(estTotal, doneBytes),
                                        speedBytesPerSec = speedBps,
                                        etaSeconds = eta,
                                        stageLabel = "Downloading",
                                        activeThreads = MAX_THREADS
                                    )
                                )
                            }
                        }
                    }
                }.awaitAll()
            }

            val totalHlsBytes = bytesCount.get().coerceAtLeast(1L)
            onProgress(
                MultiThreadProgress(
                    downloadedBytes = 0L,
                    totalBytes = totalHlsBytes,
                    speedBytesPerSec = 0L,
                    etaSeconds = 0L,
                    stageLabel = "Merging",
                    activeThreads = 1
                )
            )
            var mergedHlsBytes = 0L
            var lastMergeTickMs = 0L
            FileOutputStream(destFile).use { out ->
                for (idx in segmentUrls.indices) {
                    val segFile = File(segDir, "seg_${idx.toString().padStart(6, '0')}.ts")
                    if (segFile.exists()) {
                        segFile.inputStream().use { it.copyTo(out) }
                        mergedHlsBytes += segFile.length()
                        val now = System.currentTimeMillis()
                        if (now - lastMergeTickMs >= 45L || idx == segmentUrls.lastIndex) {
                            lastMergeTickMs = now
                            onProgress(
                                MultiThreadProgress(
                                    downloadedBytes = mergedHlsBytes.coerceIn(0L, totalHlsBytes),
                                    totalBytes = totalHlsBytes,
                                    speedBytesPerSec = 0L,
                                    etaSeconds = 0L,
                                    stageLabel = "Merging",
                                    activeThreads = 1
                                )
                            )
                        }
                    }
                }
            }
            segDir.deleteRecursively()
        } catch (e: Throwable) {
            if (e is DownloadPausedException || e is NetworkDroppedException || e is CancellationException) {
                throw e
            }
            if (!isNetworkAllowedProvider()) throw NetworkDroppedException()
            throw e
        }
    }

    private fun writePostProcessSidecars(
        mediaFile: File,
        subtitleUrl: String?,
        subtitleExt: String?,
        chapters: List<ProChapterItem>,
        customHeaders: Map<String, String>
    ) {
        if (!subtitleUrl.isNullOrBlank() && ProMediaParser.validateHttpUrl(subtitleUrl) != null) {
            runCatching {
                val ext = subtitleExt?.lowercase(Locale.US)?.takeIf { it == "srt" || it == "vtt" } ?: "vtt"
                val subFile = File(mediaFile.parentFile, "${mediaFile.nameWithoutExtension}.$ext")
                val req = OkHttpRequest.Builder().url(subtitleUrl).header("User-Agent", BROWSER_UA)
                    .apply { customHeaders.forEach { (k, v) -> header(k, v) } }
                    .build()
                downloadClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val content = resp.body?.bytes() ?: return@use
                        FileOutputStream(subFile).use { it.write(content) }
                    }
                }
            }
        }
        if (chapters.isNotEmpty()) {
            runCatching {
                val chapFile = File(mediaFile.parentFile, "${mediaFile.nameWithoutExtension}.chapters.json")
                val arr = JSONArray()
                chapters.forEach { ch ->
                    arr.put(JSONObject().apply {
                        put("title", ch.title)
                        put("startTimeSeconds", ch.startTimeSeconds)
                    })
                }
                chapFile.writeText(arr.toString(2))
            }
        }
    }

    private data class ProbeHeaderResult(val contentLength: Long, val acceptsRanges: Boolean)

    private fun probeStreamHeaders(url: String, customHeaders: Map<String, String>): ProbeHeaderResult {
        val reqBuilder = OkHttpRequest.Builder()
            .url(url)
            .header("User-Agent", BROWSER_UA)
            .header("Range", "bytes=0-0")
        customHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
        return downloadClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (resp.code == 403 || resp.code == 410) {
                throw ExpiredStreamUrlException(resp.code)
            }
            val contentRange = resp.header("Content-Range").orEmpty()
            val rangeTotal = contentRange.substringAfter("/", "").toLongOrNull() ?: 0L
            val len = rangeTotal.takeIf { it > 0L }
                ?: resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                ?: 0L
            val accepts = resp.code == 206 || resp.header("Accept-Ranges")?.contains("bytes", true) == true
            ProbeHeaderResult(len, accepts)
        }
    }

    @Synchronized
    private fun saveChunkMeta(metaFile: File, totalBytes: Long, chunks: List<ChunkRange>) {
        runCatching {
            val root = JSONObject().apply {
                put("totalBytes", totalBytes)
                val arr = JSONArray()
                chunks.forEach { c ->
                    arr.put(JSONObject().apply {
                        put("i", c.index)
                        put("s", c.start)
                        put("e", c.end)
                        put("c", c.current.get())
                    })
                }
                put("chunks", arr)
            }
            val tmp = File(metaFile.parentFile, "${metaFile.name}.tmp")
            tmp.writeText(root.toString())
            if (!tmp.renameTo(metaFile)) {
                tmp.copyTo(metaFile, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun loadChunkMeta(metaFile: File): Pair<Long, List<ChunkRange>>? {
        if (!metaFile.exists()) return null
        return runCatching {
            val root = JSONObject(metaFile.readText())
            val total = root.getLong("totalBytes")
            val arr = root.getJSONArray("chunks")
            val chunks = mutableListOf<ChunkRange>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                chunks.add(
                    ChunkRange(
                        index = obj.getInt("i"),
                        start = obj.getLong("s"),
                        end = obj.getLong("e"),
                        current = AtomicLong(obj.getLong("c"))
                    )
                )
            }
            total to chunks
        }.getOrNull()
    }

    private fun resolveUniqueOutputFile(outputDir: File, safeBase: String, ext: String): File {
        var outFile = File(outputDir, "$safeBase.$ext")
        var counter = 1
        while (outFile.exists()) {
            outFile = File(outputDir, "${safeBase}_$counter.$ext")
            counter++
        }
        val baseCanonical = outputDir.canonicalPath
        if (!outFile.canonicalPath.startsWith(baseCanonical + File.separator)) {
            throw SecurityException("Output path escaped target directory")
        }
        return outFile
    }

    private fun verifyCompletedPartFile(partFile: File, expectedMinBytes: Long = 512L) {
        if (!partFile.exists() || !partFile.isFile || partFile.length() < expectedMinBytes) {
            throw IOException("Downloaded file is empty or incomplete")
        }
    }

    private fun moveOrCopyAtomically(src: File, dst: File) {
        verifyCompletedPartFile(src, expectedMinBytes = 256L)
        if (src.renameTo(dst)) {
            if (!dst.exists() || dst.length() <= 0L) {
                runCatching { dst.delete() }
                throw IOException("Failed to verify moved file")
            }
            return
        }
        val expectedLen = src.length()
        try {
            src.inputStream().use { input ->
                FileOutputStream(dst).use { out ->
                    input.copyTo(out, IO_BUFFER_SIZE)
                    out.fd.sync()
                }
            }
            if (!dst.exists() || dst.length() < expectedLen) {
                runCatching { dst.delete() }
                throw IOException("Incomplete file write to destination folder")
            }
            runCatching { src.delete() }
        } catch (e: Throwable) {
            runCatching { if (dst.exists()) dst.delete() }
            throw e
        }
    }

    private fun muxVideoAndAudio(
        workDir: File,
        taskId: Long,
        videoFile: File,
        audioFile: File,
        requestedOut: File,
        onMuxProgress: (muxedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): File {
        val videoExtractor = MediaExtractor()
        var audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var tempMuxPart: File? = null
        var tempTranscodedAudioFile: File? = null

        try {
            val totalInputBytes = (videoFile.length() + audioFile.length()).coerceAtLeast(1L)
            onMuxProgress(0L, totalInputBytes)

            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            var videoTrackIndex = -1
            var videoFormat: AndroidMediaFormat? = null
            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                if (fmt.getString(AndroidMediaFormat.KEY_MIME).orEmpty().startsWith("video/")) {
                    videoTrackIndex = i
                    videoFormat = fmt
                    break
                }
            }

            var audioTrackIndex = -1
            var audioFormat: AndroidMediaFormat? = null
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                if (fmt.getString(AndroidMediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }

            if (videoTrackIndex < 0 || videoFormat == null) {
                throw IllegalStateException("No video track found in stream")
            }

            val videoMime = videoFormat.getString(AndroidMediaFormat.KEY_MIME).orEmpty().lowercase(Locale.US)
            var audioMime = audioFormat?.getString(AndroidMediaFormat.KEY_MIME).orEmpty().lowercase(Locale.US)

            // Container format MUST be chosen strictly from the video codec family:
            // - WEBM muxer supports ONLY VP8 / VP9 video + Opus / Vorbis audio
            // - MPEG_4 muxer supports H.264 / HEVC / MPEG-4 / AV1 (API 34+) video + AAC / AMR audio
            val isWebmVideo = videoMime.contains("vp8") || videoMime.contains("vp9")

            // If audio track codec is incompatible with the video container, transcode audio first
            if (audioTrackIndex >= 0 && audioFormat != null && !isAudioMimeCompatibleWithMuxer(audioMime, isWebmVideo)) {
                val targetAudioMime = if (isWebmVideo) {
                    AndroidMediaFormat.MIMETYPE_AUDIO_OPUS
                } else {
                    AndroidMediaFormat.MIMETYPE_AUDIO_AAC
                }
                val transcoded = runCatching {
                    transcodeAudioFileForMuxer(
                        workDir = workDir,
                        taskId = taskId,
                        sourceAudioFile = audioFile,
                        targetMime = targetAudioMime,
                        useWebmContainer = isWebmVideo
                    )
                }.getOrNull()

                if (transcoded != null && transcoded.exists() && transcoded.length() > 128L) {
                    tempTranscodedAudioFile = transcoded
                    runCatching { audioExtractor.release() }
                    audioExtractor = MediaExtractor()
                    audioExtractor.setDataSource(transcoded.absolutePath)
                    audioTrackIndex = -1
                    audioFormat = null
                    for (i in 0 until audioExtractor.trackCount) {
                        val fmt = audioExtractor.getTrackFormat(i)
                        if (fmt.getString(AndroidMediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                            audioTrackIndex = i
                            audioFormat = fmt
                            audioMime = fmt.getString(AndroidMediaFormat.KEY_MIME).orEmpty().lowercase(Locale.US)
                            break
                        }
                    }
                }
            }

            val muxExt = if (isWebmVideo) "webm" else "mp4"
            val finalOut = if (!requestedOut.name.endsWith(".$muxExt", true)) {
                resolveUniqueOutputFile(
                    outputDir = requestedOut.parentFile ?: workDir,
                    safeBase = requestedOut.nameWithoutExtension,
                    ext = muxExt
                )
            } else {
                requestedOut
            }

            val outputFormat = if (isWebmVideo) {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
            } else {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            }

            // Mux strictly into a private .part file inside app cache first — NEVER directly into Movies/Music
            val stagingFile = File(workDir, "task_${taskId}_muxed.$muxExt.part")
            if (stagingFile.exists()) stagingFile.delete()
            tempMuxPart = stagingFile

            muxer = MediaMuxer(stagingFile.absolutePath, outputFormat)
            val muxVideoTrack = addTrackSafe(muxer, videoFormat, isVideo = true)

            var muxAudioTrack = -1
            if (audioTrackIndex >= 0 && audioFormat != null) {
                try {
                    muxAudioTrack = addTrackSafe(muxer, audioFormat, isVideo = false)
                } catch (audioAddErr: Throwable) {
                    AppLogger.log("WARN", "MultiThreadDL", "Direct audio addTrack failed (${audioAddErr.message}); attempting audio transcode fallback")
                    if (tempTranscodedAudioFile == null) {
                        val targetAudioMime = if (isWebmVideo) {
                            AndroidMediaFormat.MIMETYPE_AUDIO_OPUS
                        } else {
                            AndroidMediaFormat.MIMETYPE_AUDIO_AAC
                        }
                        val transcoded = runCatching {
                            transcodeAudioFileForMuxer(
                                workDir = workDir,
                                taskId = taskId,
                                sourceAudioFile = audioFile,
                                targetMime = targetAudioMime,
                                useWebmContainer = isWebmVideo
                            )
                        }.getOrNull()
                        if (transcoded != null && transcoded.exists() && transcoded.length() > 128L) {
                            tempTranscodedAudioFile = transcoded
                            runCatching { audioExtractor.release() }
                            audioExtractor = MediaExtractor()
                            audioExtractor.setDataSource(transcoded.absolutePath)
                            audioTrackIndex = -1
                            audioFormat = null
                            for (i in 0 until audioExtractor.trackCount) {
                                val fmt = audioExtractor.getTrackFormat(i)
                                if (fmt.getString(AndroidMediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                                    audioTrackIndex = i
                                    audioFormat = fmt
                                    break
                                }
                            }
                            val transcodedAudioFmt = audioFormat
                            if (audioTrackIndex >= 0 && transcodedAudioFmt != null) {
                                muxAudioTrack = addTrackSafe(muxer, transcodedAudioFmt, isVideo = false)
                            }
                        } else {
                            throw audioAddErr
                        }
                    } else {
                        throw audioAddErr
                    }
                }
            }

            muxer.start()

            val effectiveAudioLen = (tempTranscodedAudioFile ?: audioFile).length().coerceAtLeast(0L)
            val totalMuxBytes = (videoFile.length().coerceAtLeast(0L) + effectiveAudioLen).coerceAtLeast(1L)
            var writtenBytes = 0L
            var lastProgressEmitMs = 0L

            fun emitMuxProgressIfDue(force: Boolean = false) {
                val now = System.currentTimeMillis()
                if (force || now - lastProgressEmitMs >= 35L) {
                    lastProgressEmitMs = now
                    onMuxProgress(writtenBytes.coerceIn(0L, totalMuxBytes), totalMuxBytes)
                }
            }

            val bufSize = runCatching { videoFormat.getInteger(AndroidMediaFormat.KEY_MAX_INPUT_SIZE) }
                .getOrDefault(1024 * 1024).coerceIn(256 * 1024, 4 * 1024 * 1024)
            val buffer = ByteBuffer.allocateDirect(bufSize)
            val info = MediaCodec.BufferInfo()

            var lastVideoPtsUs = -1L
            videoExtractor.selectTrack(videoTrackIndex)
            while (true) {
                val sampleSize = videoExtractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val rawPts = videoExtractor.sampleTime.coerceAtLeast(0L)
                val safePts = if (rawPts <= lastVideoPtsUs) lastVideoPtsUs + 1L else rawPts
                lastVideoPtsUs = safePts
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = safePts
                info.flags = if ((videoExtractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                muxer.writeSampleData(muxVideoTrack, buffer, info)
                writtenBytes += sampleSize
                emitMuxProgressIfDue()
                videoExtractor.advance()
            }

            if (muxAudioTrack >= 0 && audioTrackIndex >= 0) {
                var lastAudioPtsUs = -1L
                audioExtractor.selectTrack(audioTrackIndex)
                while (true) {
                    val sampleSize = audioExtractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break
                    val rawPts = audioExtractor.sampleTime.coerceAtLeast(0L)
                    val safePts = if (rawPts <= lastAudioPtsUs) lastAudioPtsUs + 1L else rawPts
                    lastAudioPtsUs = safePts
                    info.offset = 0
                    info.size = sampleSize
                    info.presentationTimeUs = safePts
                    info.flags = if ((audioExtractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                    muxer.writeSampleData(muxAudioTrack, buffer, info)
                    writtenBytes += sampleSize
                    emitMuxProgressIfDue()
                    audioExtractor.advance()
                }
            }

            writtenBytes = totalMuxBytes
            emitMuxProgressIfDue(force = true)

            muxer.stop()
            runCatching { muxer.release() }
            muxer = null

            verifyCompletedPartFile(stagingFile, expectedMinBytes = 2048L)
            moveOrCopyAtomically(stagingFile, finalOut)
            return finalOut
        } catch (e: Throwable) {
            runCatching { tempMuxPart?.delete() }
            throw e
        } finally {
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
            runCatching { if (tempMuxPart?.exists() == true) tempMuxPart?.delete() }
            runCatching { if (tempTranscodedAudioFile?.exists() == true) tempTranscodedAudioFile?.delete() }
        }
    }

    internal fun isAudioMimeCompatibleWithMuxer(audioMime: String, isWebmMuxer: Boolean): Boolean {
        val m = audioMime.lowercase(Locale.US)
        return if (isWebmMuxer) {
            m.contains("opus") || m.contains("vorbis")
        } else {
            m.contains("mp4a") || m.contains("aac") || m.contains("3gpp") || m.contains("amr")
        }
    }

    internal fun addTrackSafe(muxer: MediaMuxer, format: AndroidMediaFormat, isVideo: Boolean): Int {
        // Rewind any csd ByteBuffers in the original format before calling addTrack
        for (csdKey in listOf("csd-0", "csd-1", "csd-2")) {
            if (format.containsKey(csdKey)) {
                runCatching { format.getByteBuffer(csdKey)?.rewind() }
            }
        }
        return try {
            muxer.addTrack(format)
        } catch (firstErr: Throwable) {
            val sanitized = sanitizeFormatForMuxer(format, isVideo)
            muxer.addTrack(sanitized)
        }
    }

    internal fun sanitizeFormatForMuxer(src: AndroidMediaFormat, isVideo: Boolean): AndroidMediaFormat {
        val mime = src.getString(AndroidMediaFormat.KEY_MIME).orEmpty()
        val clean = if (isVideo) {
            val width = runCatching { src.getInteger(AndroidMediaFormat.KEY_WIDTH) }.getOrDefault(1280).coerceAtLeast(16)
            val height = runCatching { src.getInteger(AndroidMediaFormat.KEY_HEIGHT) }.getOrDefault(720).coerceAtLeast(16)
            AndroidMediaFormat.createVideoFormat(mime, width, height).apply {
                val fps = runCatching { src.getInteger(AndroidMediaFormat.KEY_FRAME_RATE) }
                    .getOrNull()
                    ?: runCatching { src.getFloat(AndroidMediaFormat.KEY_FRAME_RATE).toInt() }.getOrNull()
                    ?: 30
                setInteger(AndroidMediaFormat.KEY_FRAME_RATE, fps.coerceIn(1, 240))
                if (src.containsKey(AndroidMediaFormat.KEY_BIT_RATE)) {
                    runCatching { setInteger(AndroidMediaFormat.KEY_BIT_RATE, src.getInteger(AndroidMediaFormat.KEY_BIT_RATE)) }
                }
                if (src.containsKey(AndroidMediaFormat.KEY_ROTATION)) {
                    runCatching { setInteger(AndroidMediaFormat.KEY_ROTATION, src.getInteger(AndroidMediaFormat.KEY_ROTATION)) }
                }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                    if (src.containsKey(AndroidMediaFormat.KEY_COLOR_STANDARD)) {
                        runCatching { setInteger(AndroidMediaFormat.KEY_COLOR_STANDARD, src.getInteger(AndroidMediaFormat.KEY_COLOR_STANDARD)) }
                    }
                    if (src.containsKey(AndroidMediaFormat.KEY_COLOR_TRANSFER)) {
                        runCatching { setInteger(AndroidMediaFormat.KEY_COLOR_TRANSFER, src.getInteger(AndroidMediaFormat.KEY_COLOR_TRANSFER)) }
                    }
                    if (src.containsKey(AndroidMediaFormat.KEY_COLOR_RANGE)) {
                        runCatching { setInteger(AndroidMediaFormat.KEY_COLOR_RANGE, src.getInteger(AndroidMediaFormat.KEY_COLOR_RANGE)) }
                    }
                }
            }
        } else {
            val sampleRate = runCatching { src.getInteger(AndroidMediaFormat.KEY_SAMPLE_RATE) }.getOrDefault(44100).coerceAtLeast(8000)
            val channelCount = runCatching { src.getInteger(AndroidMediaFormat.KEY_CHANNEL_COUNT) }.getOrDefault(2).coerceIn(1, 8)
            AndroidMediaFormat.createAudioFormat(mime, sampleRate, channelCount).apply {
                val bitrate = runCatching { src.getInteger(AndroidMediaFormat.KEY_BIT_RATE) }.getOrDefault(128_000)
                setInteger(AndroidMediaFormat.KEY_BIT_RATE, bitrate)
                if (mime.contains("mp4a", ignoreCase = true) || mime.contains("aac", ignoreCase = true)) {
                    val aacProfile = runCatching { src.getInteger(AndroidMediaFormat.KEY_AAC_PROFILE) }
                        .getOrDefault( android.media.MediaCodecInfo.CodecProfileLevel.AACObjectLC )
                    setInteger(AndroidMediaFormat.KEY_AAC_PROFILE, aacProfile)
                }
            }
        }

        if (src.containsKey(AndroidMediaFormat.KEY_DURATION)) {
            runCatching { clean.setLong(AndroidMediaFormat.KEY_DURATION, src.getLong(AndroidMediaFormat.KEY_DURATION)) }
        }
        val maxInput = runCatching { src.getInteger(AndroidMediaFormat.KEY_MAX_INPUT_SIZE) }
            .getOrDefault(if (isVideo) 1024 * 1024 else 256 * 1024)
            .coerceAtLeast(64 * 1024)
        clean.setInteger(AndroidMediaFormat.KEY_MAX_INPUT_SIZE, maxInput)

        for (csdKey in listOf("csd-0", "csd-1", "csd-2")) {
            if (src.containsKey(csdKey)) {
                val buf = runCatching { src.getByteBuffer(csdKey) }.getOrNull()
                if (buf != null) {
                    val dup = buf.duplicate()
                    dup.rewind()
                    val copy = ByteBuffer.allocateDirect(dup.remaining())
                    copy.put(dup)
                    copy.flip()
                    clean.setByteBuffer(csdKey, copy)
                }
            }
        }
        return clean
    }

    /**
     * Transcodes an audio file into an MP4-compatible AAC (.m4a) or WebM-compatible Opus (.webm)
     * temporary file using Android's MediaCodec whenever source video and audio containers differ.
     */
    internal fun transcodeAudioFileForMuxer(
        workDir: File,
        taskId: Long,
        sourceAudioFile: File,
        targetMime: String,
        useWebmContainer: Boolean
    ): File {
        val ext = if (useWebmContainer) "webm" else "m4a"
        val outFile = File(workDir, "task_${taskId}_aud_transcoded.$ext.part")
        if (outFile.exists()) outFile.delete()

        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null

        try {
            extractor.setDataSource(sourceAudioFile.absolutePath)
            var trackIdx = -1
            var inFormat: AndroidMediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                if (fmt.getString(AndroidMediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    trackIdx = i
                    inFormat = fmt
                    break
                }
            }
            if (trackIdx < 0 || inFormat == null) {
                throw IllegalStateException("No audio track to transcode")
            }

            extractor.selectTrack(trackIdx)
            val sourceMime = inFormat.getString(AndroidMediaFormat.KEY_MIME).orEmpty()
            val sampleRate = runCatching { inFormat.getInteger(AndroidMediaFormat.KEY_SAMPLE_RATE) }
                .getOrDefault(if (useWebmContainer) 48000 else 44100)
            val targetSampleRate = if (useWebmContainer) 48000 else sampleRate
            val channelCount = runCatching { inFormat.getInteger(AndroidMediaFormat.KEY_CHANNEL_COUNT) }
                .getOrDefault(2).coerceIn(1, 2)

            decoder = MediaCodec.createDecoderByType(sourceMime)
            decoder.configure(inFormat, null, null, 0)
            decoder.start()

            val encFormat = AndroidMediaFormat.createAudioFormat(targetMime, targetSampleRate, channelCount).apply {
                setInteger(AndroidMediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(AndroidMediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
                if (targetMime == AndroidMediaFormat.MIMETYPE_AUDIO_AAC) {
                    setInteger(
                        AndroidMediaFormat.KEY_AAC_PROFILE,
                        android.media.MediaCodecInfo.CodecProfileLevel.AACObjectLC
                    )
                }
            }
            encoder = MediaCodec.createEncoderByType(targetMime)
            encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            val muxFormat = if (useWebmContainer) {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
            } else {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            }
            muxer = MediaMuxer(outFile.absolutePath, muxFormat)

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            var extractorDone = false
            var decoderDone = false
            var encoderDone = false
            var muxTrackIndex = -1
            var muxerStarted = false
            var lastWrittenPtsUs = -1L
            val timeoutUs = 10_000L

            while (!encoderDone) {
                if (!extractorDone) {
                    val inBufIdx = decoder.dequeueInputBuffer(timeoutUs)
                    if (inBufIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inBufIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                decoder.queueInputBuffer(inBufIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                extractorDone = true
                            } else {
                                val pts = extractor.sampleTime.coerceAtLeast(0L)
                                decoder.queueInputBuffer(inBufIdx, 0, sampleSize, pts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                var decoderOutputAvailable = !decoderDone
                while (decoderOutputAvailable) {
                    val outBufIdx = decoder.dequeueOutputBuffer(decInfo, timeoutUs)
                    if (outBufIdx >= 0) {
                        val decOutBuf = decoder.getOutputBuffer(outBufIdx)
                        val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        if (decInfo.size > 0 && decOutBuf != null) {
                            decOutBuf.position(decInfo.offset)
                            decOutBuf.limit(decInfo.offset + decInfo.size)
                            while (decOutBuf.hasRemaining()) {
                                val encInIdx = encoder.dequeueInputBuffer(timeoutUs)
                                if (encInIdx >= 0) {
                                    val encInBuf = encoder.getInputBuffer(encInIdx) ?: break
                                    val toCopy = min(decOutBuf.remaining(), encInBuf.remaining())
                                    val slice = decOutBuf.duplicate()
                                    slice.limit(slice.position() + toCopy)
                                    encInBuf.put(slice)
                                    decOutBuf.position(decOutBuf.position() + toCopy)
                                    val flags = if (isEos && !decOutBuf.hasRemaining()) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                                    encoder.queueInputBuffer(encInIdx, 0, toCopy, decInfo.presentationTimeUs.coerceAtLeast(0L), flags)
                                } else {
                                    break
                                }
                            }
                        } else if (isEos) {
                            val encInIdx = encoder.dequeueInputBuffer(timeoutUs)
                            if (encInIdx >= 0) {
                                encoder.queueInputBuffer(encInIdx, 0, 0, decInfo.presentationTimeUs.coerceAtLeast(0L), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            }
                        }
                        decoder.releaseOutputBuffer(outBufIdx, false)
                        if (isEos) {
                            decoderDone = true
                            decoderOutputAvailable = false
                        }
                    } else {
                        decoderOutputAvailable = false
                    }
                }

                var encoderOutputAvailable = true
                while (encoderOutputAvailable) {
                    val encOutIdx = encoder.dequeueOutputBuffer(encInfo, timeoutUs)
                    when {
                        encOutIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            encoderOutputAvailable = false
                        }
                        encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                muxTrackIndex = muxer.addTrack(encoder.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        encOutIdx >= 0 -> {
                            val encOutBuf = encoder.getOutputBuffer(encOutIdx)
                            if ((encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                encInfo.size = 0
                            }
                            if (encInfo.size > 0 && encOutBuf != null && muxerStarted) {
                                val rawPts = encInfo.presentationTimeUs.coerceAtLeast(0L)
                                val safePts = if (rawPts <= lastWrittenPtsUs) lastWrittenPtsUs + 1L else rawPts
                                lastWrittenPtsUs = safePts
                                encInfo.presentationTimeUs = safePts
                                encOutBuf.position(encInfo.offset)
                                encOutBuf.limit(encInfo.offset + encInfo.size)
                                muxer.writeSampleData(muxTrackIndex, encOutBuf, encInfo)
                            }
                            val isEos = (encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            encoder.releaseOutputBuffer(encOutIdx, false)
                            if (isEos) {
                                encoderDone = true
                                encoderOutputAvailable = false
                            }
                        }
                        else -> encoderOutputAvailable = false
                    }
                }
            }

            if (muxerStarted) {
                muxer.stop()
            }
            return outFile
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private class TokenBucketRateLimiter(private val limitMbPerSecProvider: () -> Float) {
        private var windowStartMs = System.currentTimeMillis()
        private var bytesInWindow = 0L

        suspend fun consume(bytes: Int) {
            val limitMb = limitMbPerSecProvider()
            if (limitMb <= 0f) return
            val maxBytesPerSec = (limitMb * 1024f * 1024f).toLong().coerceAtLeast(64L * 1024L)
            var sleepMs = 0L
            synchronized(this) {
                val now = System.currentTimeMillis()
                val elapsed = now - windowStartMs
                if (elapsed >= 1000L) {
                    windowStartMs = now
                    bytesInWindow = bytes.toLong()
                } else {
                    bytesInWindow += bytes.toLong()
                    if (bytesInWindow > maxBytesPerSec) {
                        sleepMs = (1000L - elapsed).coerceIn(10L, 500L)
                    }
                }
            }
            if (sleepMs > 0L) delay(sleepMs)
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes / (1024f * 1024f)
        return when {
            mb >= 1024f -> String.format(Locale.US, "%.2f GB", mb / 1024f)
            mb >= 1f -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%d KB", (bytes / 1024L).coerceAtLeast(1L))
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return ""
        val mb = bytesPerSec / (1024f * 1024f)
        return if (mb >= 1f) {
            String.format(Locale.US, "%.1f MB/s", mb)
        } else {
            String.format(Locale.US, "%.0f KB/s", (bytesPerSec / 1024f).coerceAtLeast(1f))
        }
    }

    fun formatEta(seconds: Long): String {
        if (seconds < 0L) return ""
        val hrs = seconds / 3600L
        val mins = (seconds % 3600L) / 60L
        val secs = seconds % 60L
        return when {
            hrs > 0 -> String.format(Locale.US, "%dh %02dm", hrs, mins)
            mins > 0 -> String.format(Locale.US, "%02d:%02d", mins, secs)
            else -> "${secs}s"
        }
    }
}
