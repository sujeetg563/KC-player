package com.kclab.kcplayer.util

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import android.util.LruCache
import androidx.compose.runtime.Immutable
import coil.imageLoader
import coil.request.ImageRequest
import com.kclab.kcplayer.VideoChapterItem
import com.kclab.kcplayer.data.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Smart Virtual Short clip window computed for a long-form video (> 2:30 / 150s).
 *
 * Selects the genuine audio + visual peak moment of the video via multi-signal probing
 * (decoded PCM RMS loudness + compressed frame energy + video motion/GOP complexity spikes),
 * with IDR keyframe alignment for zero-lag start in [com.kclab.kcplayer.ui.screens.StoryViewerScreen].
 */
@Immutable
data class SmartShortClip(
    val videoId: String,
    val startMs: Long,
    val endMs: Long,
    val highlightLabel: String,
    val sourceReason: String
) {
    val window: Pair<Long, Long>
        get() = startMs to endMs
}

object VirtualShortsSmartEngine {
    internal const val MIN_CLIP_MS = 18_000L
    internal const val MAX_CLIP_MS = 42_000L
    private const val DEFAULT_CHAPTER_CLIP_MS = 30_000L

    private val clipCache = LruCache<String, SmartShortClip>(250)
    private val keyframeAlignedCache = LruCache<String, Pair<Long, Long>>(250)
    private val peakDetectedCache = LruCache<String, SmartShortClip>(250)

    private fun cacheKey(video: MediaItem, chapterCount: Int): String =
        "${video.id}_${video.durationMs}_$chapterCount"

    fun getCachedPeakClip(video: MediaItem, chapters: List<VideoChapterItem> = emptyList()): SmartShortClip? {
        if (SilentSubjectFramingHelper.shouldPlayCompleteVideo(video)) return null
        return peakDetectedCache.get(cacheKey(video, chapters.size))
    }

    /**
     * Synchronously resolves a cached peak clip first, falling back to saved chapters or an interior
     * hook window for videos strictly longer than 2m30s (150s).
     * Returns `null` when the video is <= 2:30 and must play completely from 00:00 to end.
     */
    fun resolveSmartClipSync(
        video: MediaItem,
        chapters: List<VideoChapterItem> = emptyList(),
        detectedAspectRatio: Float = 0f
    ): SmartShortClip? {
        if (video.mimeType.startsWith("image/")) return null
        if (SilentSubjectFramingHelper.shouldPlayCompleteVideo(video, detectedAspectRatio)) {
            return null
        }

        val key = cacheKey(video, chapters.size)
        peakDetectedCache.get(key)?.let { return it }
        clipCache.get(key)?.let { return it }

        val durationMs = video.durationMs.coerceAtLeast(MIN_CLIP_MS)
        val seed = abs(video.id.hashCode() * 73 xor (video.title.hashCode() * 37) xor (durationMs.toInt() * 31))

        val usableChapters = chapters
            .filter { it.positionMs in 0L until (durationMs - MIN_CLIP_MS).coerceAtLeast(1L) }
            .sortedBy { it.positionMs }

        if (usableChapters.isNotEmpty()) {
            val interiorChapters = usableChapters.filter {
                it.positionMs >= (durationMs * 0.12).toLong().coerceAtLeast(8_000L) &&
                    it.positionMs <= (durationMs * 0.84).toLong()
            }
            val pool = interiorChapters.ifEmpty { usableChapters }
            val chosen = pool[seed % pool.size]
            val nextChapterStart = usableChapters
                .firstOrNull { it.positionMs > chosen.positionMs + MIN_CLIP_MS }
                ?.positionMs

            val naturalSpan = if (nextChapterStart != null) {
                (nextChapterStart - chosen.positionMs).coerceIn(MIN_CLIP_MS, MAX_CLIP_MS)
            } else {
                DEFAULT_CHAPTER_CLIP_MS.coerceAtMost((durationMs - chosen.positionMs).coerceAtLeast(MIN_CLIP_MS))
            }
            val startMs = chosen.positionMs.coerceIn(0L, (durationMs - MIN_CLIP_MS).coerceAtLeast(0L))
            val endMs = (startMs + naturalSpan).coerceAtMost(durationMs)
            val label = chosen.title.trim().takeIf { it.isNotBlank() } ?: "Chapter Peak"
            val result = SmartShortClip(
                videoId = video.id,
                startMs = startMs,
                endMs = endMs,
                highlightLabel = label,
                sourceReason = "CHAPTER"
            )
            clipCache.put(key, result)
            return result
        }

        // Initial interior estimate while genuine audio+visual peak scanner completes on IO
        val primeLengths = longArrayOf(22_000L, 26_000L, 30_000L, 34_000L, 38_000L)
        val targetLenMs = primeLengths[seed % primeLengths.size]
            .coerceIn(MIN_CLIP_MS, MAX_CLIP_MS)
            .coerceAtMost((durationMs * 0.45).toLong().coerceAtLeast(MIN_CLIP_MS))

        val introFloorMs = (durationMs * 0.16).toLong().coerceAtLeast(12_000L)
        val outroCeilingMs = (durationMs * 0.84).toLong().coerceAtLeast(introFloorMs + targetLenMs)
        val goldenRatio = if (seed % 2 == 0) 0.42 else 0.58
        val rawStartMs = (durationMs * goldenRatio).toLong()
        val maxStartMs = (outroCeilingMs - targetLenMs).coerceAtLeast(introFloorMs)
            .coerceAtMost((durationMs - targetLenMs).coerceAtLeast(0L))
        val clampedStartMs = rawStartMs.coerceIn(introFloorMs.coerceAtMost(maxStartMs), maxStartMs)
        val clampedEndMs = (clampedStartMs + targetLenMs).coerceAtMost(durationMs)

        val result = SmartShortClip(
            videoId = video.id,
            startMs = clampedStartMs,
            endMs = clampedEndMs,
            highlightLabel = "Peak Highlight",
            sourceReason = "ESTIMATE"
        )
        clipCache.put(key, result)
        return result
    }

    /**
     * Pure-function scoring helper (also unit-tested) that finds the contiguous peak segment index
     * across normalized audio & video activity samples so virtual Shorts consistently target the climax/peak part.
     */
    internal fun selectBestPeakWindowFromScores(
        probeTimesMs: LongArray,
        audioScores: DoubleArray,
        videoScores: DoubleArray,
        totalDurationMs: Long
    ): Pair<Long, Long>? {
        val count = minOf(probeTimesMs.size, audioScores.size, videoScores.size)
        if (count < 3 || totalDurationMs <= 0L) return null

        val maxAudio = audioScores.take(count).maxOrNull()?.takeIf { it > 0.0 } ?: 1.0
        val maxVideo = videoScores.take(count).maxOrNull()?.takeIf { it > 0.0 } ?: 1.0

        val combined = DoubleArray(count) { i ->
            val aNorm = (audioScores[i] / maxAudio).coerceIn(0.0, 1.0)
            val vNorm = (videoScores[i] / maxVideo).coerceIn(0.0, 1.0)
            val localDelta = if (i > 0) abs((audioScores[i] - audioScores[i - 1]) / maxAudio) else 0.0
            (aNorm * 0.62) + (vNorm * 0.28) + (localDelta.coerceIn(0.0, 0.5) * 0.20)
        }

        // Smooth over a 3-bucket neighborhood to locate true sustained peak rather than a single 10ms click
        var bestAnchorIdx = 1.coerceAtMost(count - 1)
        var bestClusterScore = Double.NEGATIVE_INFINITY
        for (i in 0 until count) {
            val prev = if (i > 0) combined[i - 1] * 0.55 else combined[i] * 0.35
            val curr = combined[i]
            val next = if (i + 1 < count) combined[i + 1] * 0.75 else combined[i] * 0.35
            val cluster = prev + curr + next
            if (cluster > bestClusterScore) {
                bestClusterScore = cluster
                bestAnchorIdx = i
            }
        }

        // Back up slightly to catch the build-up right before the peak climax
        val startIdx = if (bestAnchorIdx > 0 && combined[bestAnchorIdx - 1] >= combined[bestAnchorIdx] * 0.55) {
            bestAnchorIdx - 1
        } else {
            bestAnchorIdx
        }
        val rawStartMs = probeTimesMs[startIdx].coerceAtLeast(8_000L)

        // Dynamically extend window through the high-energy plateau within [18s..42s]
        val clusterThreshold = combined[bestAnchorIdx] * 0.48
        var endMs = (rawStartMs + MIN_CLIP_MS).coerceAtMost(totalDurationMs)
        var lowRun = 0
        for (j in (startIdx + 1) until count) {
            val t = probeTimesMs[j]
            val span = t - rawStartMs
            if (span < MIN_CLIP_MS) continue
            if (span >= MAX_CLIP_MS) {
                endMs = (rawStartMs + MAX_CLIP_MS).coerceAtMost(totalDurationMs)
                break
            }
            if (combined[j] < clusterThreshold) {
                lowRun++
                if (lowRun >= 2) {
                    endMs = t.coerceIn(rawStartMs + MIN_CLIP_MS, rawStartMs + MAX_CLIP_MS)
                    break
                }
            } else {
                lowRun = 0
                endMs = t.coerceIn(rawStartMs + MIN_CLIP_MS, rawStartMs + MAX_CLIP_MS)
            }
        }

        val desiredLen = (endMs - rawStartMs).coerceIn(MIN_CLIP_MS, MAX_CLIP_MS)
        val safeStart = rawStartMs.coerceIn(
            8_000L.coerceAtMost((totalDurationMs - desiredLen).coerceAtLeast(0L)),
            (totalDurationMs - desiredLen).coerceAtLeast(0L)
        )
        val safeEnd = (safeStart + desiredLen).coerceAtMost(totalDurationMs)
        return safeStart to safeEnd
    }

    /**
     * Multi-Signal Audio RMS + Visual Motion Peak Detector for videos > 2m30s (150s).
     * Decodes tiny PCM audio bursts across 24 candidate positions (fast, bounded <= 220ms)
     * plus video frame byte spikes, aligns start to nearest IDR keyframe, and caches result.
     */
    suspend fun detectPeakHighlightWindow(
        context: Context,
        video: MediaItem,
        chapters: List<VideoChapterItem> = emptyList(),
        detectedAspectRatio: Float = 0f
    ): SmartShortClip? = withContext(Dispatchers.IO) {
        if (video.mimeType.startsWith("image/")) return@withContext null
        if (SilentSubjectFramingHelper.shouldPlayCompleteVideo(video, detectedAspectRatio)) {
            return@withContext null
        }

        val key = cacheKey(video, chapters.size)
        peakDetectedCache.get(key)?.let { return@withContext it }

        val durationMs = video.durationMs.coerceAtLeast(SilentSubjectFramingHelper.COMPLETE_VIDEO_MAX_DURATION_MS)
        val probeCount = 24
        val earliestStartMs = (durationMs * 0.12).toLong().coerceAtLeast(10_000L)
        val latestEndMs = (durationMs * 0.88).toLong().coerceAtLeast(earliestStartMs + MIN_CLIP_MS)
        val spanMs = (latestEndMs - earliestStartMs).coerceAtLeast(probeCount.toLong())
        val stepMs = (spanMs / probeCount).coerceAtLeast(1_000L)

        val probeTimesMs = LongArray(probeCount) { idx ->
            (earliestStartMs + idx * stepMs).coerceAtMost((latestEndMs - 500L).coerceAtLeast(earliestStartMs))
        }
        val audioScores = DoubleArray(probeCount)
        val videoScores = DoubleArray(probeCount)

        val extractor = MediaExtractor()
        var audioDecoder: MediaCodec? = null
        try {
            val file = video.filePath.takeIf { it.isNotBlank() }?.let { File(it) }
            if (file != null && file.exists() && file.canRead()) {
                extractor.setDataSource(file.absolutePath)
            } else {
                extractor.setDataSource(context, Uri.parse(video.uri), null)
            }

            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            var videoTrackIndex = -1
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (audioTrackIndex < 0 && mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                } else if (videoTrackIndex < 0 && mime.startsWith("video/")) {
                    videoTrackIndex = i
                }
            }

            val sampleBuf = ByteBuffer.allocate(32 * 1024)
            val deadlineElapsedMs = SystemClock.elapsedRealtime() + 260L

            // Pass 1: Audio peak energy (prefer real PCM RMS decode when codec available, else packet sizes)
            if (audioTrackIndex >= 0 && audioFormat != null) {
                extractor.selectTrack(audioTrackIndex)
                val audioMime = audioFormat.getString(MediaFormat.KEY_MIME).orEmpty()
                audioDecoder = runCatching {
                    MediaCodec.createDecoderByType(audioMime).apply {
                        configure(audioFormat, null, null, 0)
                        start()
                    }
                }.getOrNull()

                val bufferInfo = MediaCodec.BufferInfo()
                for (idx in 0 until probeCount) {
                    val probeMs = probeTimesMs[idx]
                    extractor.seekTo(probeMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

                    if (audioDecoder != null && SystemClock.elapsedRealtime() < deadlineElapsedMs) {
                        var sumSquares = 0.0
                        var sampleCount = 0
                        var fedPackets = 0
                        runCatching { audioDecoder.flush() }

                        while (fedPackets < 4) {
                            val inIdx = audioDecoder.dequeueInputBuffer(2_500L)
                            if (inIdx >= 0) {
                                val inBuf = audioDecoder.getInputBuffer(inIdx)
                                if (inBuf != null) {
                                    inBuf.clear()
                                    val bytesRead = extractor.readSampleData(inBuf, 0)
                                    if (bytesRead <= 0) {
                                        audioDecoder.queueInputBuffer(inIdx, 0, 0, 0L, 0)
                                        break
                                    }
                                    val ptsUs = extractor.sampleTime.coerceAtLeast(0L)
                                    audioDecoder.queueInputBuffer(inIdx, 0, bytesRead, ptsUs, 0)
                                    fedPackets++
                                    if (!extractor.advance()) break
                                }
                            } else {
                                break
                            }
                        }

                        var outputTries = 0
                        while (outputTries < 6) {
                            outputTries++
                            val outIdx = audioDecoder.dequeueOutputBuffer(bufferInfo, 2_500L)
                            if (outIdx >= 0) {
                                val outBuf = audioDecoder.getOutputBuffer(outIdx)
                                if (outBuf != null && bufferInfo.size >= 2) {
                                    outBuf.position(bufferInfo.offset)
                                    outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                    val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                    val n = shortBuf.remaining()
                                    for (s in 0 until n step 2) {
                                        val v = shortBuf.get(s).toDouble() / 32768.0
                                        sumSquares += v * v
                                        sampleCount++
                                    }
                                }
                                audioDecoder.releaseOutputBuffer(outIdx, false)
                            } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                                break
                            }
                        }

                        audioScores[idx] = if (sampleCount > 0) {
                            sqrt(sumSquares / sampleCount.toDouble())
                        } else {
                            0.0
                        }
                    }

                    // Fallback / reinforcement via compressed frame burst if PCM yielded 0
                    if (audioScores[idx] <= 0.0) {
                        extractor.seekTo(probeMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                        var bytesSum = 0L
                        var frames = 0
                        var minB = Long.MAX_VALUE
                        var maxB = 0L
                        while (frames < 8) {
                            sampleBuf.clear()
                            val n = extractor.readSampleData(sampleBuf, 0)
                            if (n < 0) break
                            val sz = n.toLong()
                            bytesSum += sz
                            if (sz < minB) minB = sz
                            if (sz > maxB) maxB = sz
                            frames++
                            if (!extractor.advance()) break
                        }
                        val avgB = if (frames > 0) bytesSum.toDouble() / frames.toDouble() else 0.0
                        val varB = if (frames > 1 && maxB >= minB) (maxB - minB).toDouble() else 0.0
                        audioScores[idx] = avgB + varB * 1.4
                    }
                }
                extractor.unselectTrack(audioTrackIndex)
            }

            // Pass 2: Fast video motion/complexity packet energy scan
            if (videoTrackIndex >= 0) {
                extractor.selectTrack(videoTrackIndex)
                for (idx in 0 until probeCount) {
                    extractor.seekTo(probeTimesMs[idx] * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    var vidBytes = 0L
                    var vidFrames = 0
                    while (vidFrames < 5) {
                        sampleBuf.clear()
                        val n = extractor.readSampleData(sampleBuf, 0)
                        if (n < 0) break
                        vidBytes += n.toLong()
                        vidFrames++
                        if (!extractor.advance()) break
                    }
                    videoScores[idx] = if (vidFrames > 0) vidBytes.toDouble() / vidFrames.toDouble() else 0.0
                }
            }

            val rawPair = selectBestPeakWindowFromScores(
                probeTimesMs = probeTimesMs,
                audioScores = audioScores,
                videoScores = videoScores,
                totalDurationMs = durationMs
            )

            val bestWindow = if (rawPair != null) {
                alignClipStartToKeyframe(
                    context = context,
                    video = video,
                    rawStartMs = rawPair.first,
                    rawEndMs = rawPair.second
                )
            } else {
                resolveSmartClipSync(video, chapters, detectedAspectRatio)?.window
            }

            if (bestWindow != null) {
                val clip = SmartShortClip(
                    videoId = video.id,
                    startMs = bestWindow.first,
                    endMs = bestWindow.second,
                    highlightLabel = "Peak Moment",
                    sourceReason = "AUDIO_VISUAL_PEAK"
                )
                peakDetectedCache.put(key, clip)
                clipCache.put(key, clip)
                return@withContext clip
            }
        } catch (_: Throwable) {
            // Fall through to chapter / heuristic estimate
        } finally {
            runCatching { audioDecoder?.stop() }
            runCatching { audioDecoder?.release() }
            runCatching { extractor.release() }
        }

        resolveSmartClipSync(video, chapters, detectedAspectRatio)
    }

    /**
     * Snaps a highlight window's start timestamp to the closest IDR keyframe via [MediaExtractor]
     * on [Dispatchers.IO] so LibVLC begins decoding visible frames instantaneously with zero seek lag.
     */
    suspend fun alignClipStartToKeyframe(
        context: Context,
        video: MediaItem,
        rawStartMs: Long,
        rawEndMs: Long
    ): Pair<Long, Long> = withContext(Dispatchers.IO) {
        if (video.mimeType.startsWith("image/") || rawStartMs <= 1_500L) {
            return@withContext rawStartMs to rawEndMs
        }
        val cacheId = "${video.id}_${rawStartMs}_$rawEndMs"
        keyframeAlignedCache.get(cacheId)?.let { return@withContext it }

        val extractor = MediaExtractor()
        try {
            val file = video.filePath.takeIf { it.isNotBlank() }?.let { File(it) }
            if (file != null && file.exists() && file.canRead()) {
                extractor.setDataSource(file.absolutePath)
            } else {
                extractor.setDataSource(context, Uri.parse(video.uri), null)
            }

            var videoTrackIndex = -1
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/")) {
                    videoTrackIndex = i
                    break
                }
            }
            if (videoTrackIndex < 0) return@withContext rawStartMs to rawEndMs

            extractor.selectTrack(videoTrackIndex)
            extractor.seekTo(rawStartMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val syncTimeUs = extractor.sampleTime
            if (syncTimeUs > 0L) {
                val alignedStartMs = (syncTimeUs / 1000L)
                    .coerceIn(0L, (video.durationMs - MIN_CLIP_MS).coerceAtLeast(0L))
                val span = (rawEndMs - rawStartMs).coerceIn(MIN_CLIP_MS, MAX_CLIP_MS)
                val alignedEndMs = (alignedStartMs + span).coerceAtMost(video.durationMs.coerceAtLeast(alignedStartMs + MIN_CLIP_MS))
                val pair = alignedStartMs to alignedEndMs
                keyframeAlignedCache.put(cacheId, pair)
                return@withContext pair
            }
            rawStartMs to rawEndMs
        } catch (_: Exception) {
            rawStartMs to rawEndMs
        } finally {
            runCatching { extractor.release() }
        }
    }

    /**
     * Pre-warms adjacent Shorts pages (`currentIndex + 1`, `currentIndex + 2`, `currentIndex - 1`):
     * - Detects genuine audio/visual peak windows for long videos (> 2:30) and caches IDR-aligned offsets.
     * - Prefetches Coil thumbnails into memory/disk cache so swiping feels instantaneous.
     */
    suspend fun prewarmAdjacentClips(
        context: Context,
        videos: List<MediaItem>,
        chaptersByVideoId: Map<String, List<VideoChapterItem>>,
        currentIndex: Int
    ) = withContext(Dispatchers.IO) {
        if (videos.isEmpty()) return@withContext
        val indicesToWarm = listOf(currentIndex + 1, currentIndex + 2, currentIndex - 1)
            .filter { it in videos.indices }
            .distinct()

        val imageLoader = context.imageLoader
        indicesToWarm.forEach { idx ->
            val video = videos[idx]
            val chapters = chaptersByVideoId[video.id].orEmpty()
            if (!SilentSubjectFramingHelper.shouldPlayCompleteVideo(video)) {
                detectPeakHighlightWindow(context, video, chapters)
            }
            runCatching {
                val thumbData: Any = when {
                    video.artworkUri.isNotBlank() && video.artworkUri != video.uri -> Uri.parse(video.artworkUri)
                    video.mimeType.startsWith("image/") -> Uri.parse(video.uri)
                    video.filePath.isNotBlank() -> File(video.filePath)
                    else -> Uri.parse(video.uri)
                }
                val request = ImageRequest.Builder(context)
                    .data(thumbData)
                    .size(540, 960)
                    .build()
                imageLoader.enqueue(request)
            }
        }
    }
}
