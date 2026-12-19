package com.kclab.kcplayer.downloader

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat as AndroidMediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import com.kclab.kcplayer.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request as OkHttpRequest
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ResolvedQualityOption(
    val id: String,
    val label: String,
    val badge: String,
    val resolutionHeight: Int,
    val isVideoOnly: Boolean,
    val isAudioOnly: Boolean = false,
    val videoUrl: String,
    val audioUrl: String? = null,
    val outputExt: String = "mp4",
    val estimatedSizeBytes: Long = 0L,
    val estimatedSizeText: String = "",
    val fps: Int = 30
)

data class ExtractedMediaMetadata(
    val originalUrl: String,
    val title: String,
    val uploader: String = "",
    val thumbnailUrl: String = "",
    val durationSeconds: Long = 0L,
    val isYouTube: Boolean = false,
    val needsWebViewFallback: Boolean = false,
    val errorMessage: String? = null,
    val qualityOptions: List<ResolvedQualityOption> = emptyList()
)

private class OkHttpNewPipeDownloader(
    private val client: OkHttpClient
) : Downloader() {

    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val reqBody = when {
            dataToSend != null -> dataToSend.toRequestBody(null)
            httpMethod.equals("POST", ignoreCase = true) || httpMethod.equals("PUT", ignoreCase = true) ->
                ByteArray(0).toRequestBody(null)
            else -> null
        }

        val builder = OkHttpRequest.Builder()
            .url(url)
            .method(httpMethod, reqBody)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            )

        headers.forEach { (key, values) ->
            builder.removeHeader(key)
            values.forEach { value ->
                builder.addHeader(key, value)
            }
        }

        client.newCall(builder.build()).execute().use { resp ->
            if (resp.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", url)
            }
            val bodyStr = resp.body?.string() ?: ""
            val latestUrl = resp.request.url.toString()
            return Response(
                resp.code,
                resp.message,
                resp.headers.toMultimap(),
                bodyStr,
                latestUrl
            )
        }
    }
}

object YouTubeExtractorEngine {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    @Volatile
    private var initialized = false

    @Synchronized
    fun ensureInitialized() {
        if (!initialized) {
            NewPipe.init(OkHttpNewPipeDownloader(httpClient), Localization.DEFAULT)
            initialized = true
        }
    }

    fun isYouTubeUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.contains("youtube.com/") ||
            lower.contains("youtu.be/") ||
            lower.contains("youtube-nocookie.com/") ||
            lower.contains("m.youtube.com/") ||
            lower.contains("music.youtube.com/")
    }

    fun isSocialMediaUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return isYouTubeUrl(lower) ||
            lower.contains("instagram.com/") ||
            lower.contains("facebook.com/") ||
            lower.contains("fb.watch") ||
            lower.contains("twitter.com/") ||
            lower.contains("x.com/") ||
            lower.contains("tiktok.com/") ||
            lower.contains("vimeo.com/")
    }

    fun normalizeUrl(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return ""
        val match = Regex("""https?://[^\s<>"'\])]+""", RegexOption.IGNORE_CASE).find(trimmed)
        if (match != null) {
            return validateHttpCandidate(match.value).orEmpty()
        }
        // Reject explicit non-HTTP(S) schemes such as file://, content://, javascript:, data:, ftp://
        if (trimmed.contains("://") || Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*:""").containsMatchIn(trimmed)) {
            return ""
        }
        if (trimmed.any { it.isWhitespace() } || !trimmed.contains(".")) return ""
        return validateHttpCandidate("https://$trimmed").orEmpty()
    }

    private fun validateHttpCandidate(candidate: String): String? {
        return runCatching {
            val uri = java.net.URI(candidate)
            val scheme = uri.scheme?.lowercase(Locale.US)
            if ((scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()) {
                candidate
            } else {
                null
            }
        }.getOrNull()
    }

    suspend fun extractMetadata(rawUrl: String): ExtractedMediaMetadata = withContext(Dispatchers.IO) {
        val url = normalizeUrl(rawUrl)
        if (url.isBlank()) {
            return@withContext ExtractedMediaMetadata(
                originalUrl = rawUrl,
                title = "Invalid Link",
                errorMessage = "No URL found"
            )
        }

        if (isYouTubeUrl(url)) {
            return@withContext extractYouTubeMetadata(url)
        }

        return@withContext extractWebOrDirectMetadata(url)
    }

    private fun extractYouTubeMetadata(url: String): ExtractedMediaMetadata {
        return try {
            ensureInitialized()
            val streamInfo = StreamInfo.getInfo(ServiceList.YouTube, url)
            val title = streamInfo.name?.trim().orEmpty().ifBlank { "YouTube Video" }
            val uploader = streamInfo.uploaderName?.trim().orEmpty()
            val thumbUrl = streamInfo.thumbnails
                ?.maxByOrNull { it.width * it.height }
                ?.url
                .orEmpty()
            val durationSec = streamInfo.duration.coerceAtLeast(0L)

            val audioStreams = streamInfo.audioStreams.orEmpty()
                .filter { it.isUrl && it.content.isNotBlank() }

            val bestM4aAudio: AudioStream? = audioStreams
                .filter {
                    it.format == MediaFormat.M4A ||
                        (it.codec?.contains("mp4a", ignoreCase = true) == true)
                }
                .maxByOrNull { it.averageBitrate }
                ?: audioStreams.maxByOrNull { it.averageBitrate }

            val bestWebmAudio: AudioStream? = audioStreams
                .filter {
                    it.format == MediaFormat.WEBMA ||
                        it.format == MediaFormat.WEBMA_OPUS ||
                        (it.codec?.contains("opus", ignoreCase = true) == true)
                }
                .maxByOrNull { it.averageBitrate }

            // Inspect BOTH combined videoStreams AND adaptive DASH videoOnlyStreams!
            val combinedStreams = streamInfo.videoStreams.orEmpty()
                .filter { it.isUrl && it.content.isNotBlank() }
            val adaptiveStreams = streamInfo.videoOnlyStreams.orEmpty()
                .filter { it.isUrl && it.content.isNotBlank() }

            val allVideoCandidates = combinedStreams + adaptiveStreams
            val groupedByHeight = mutableMapOf<Int, MutableList<VideoStream>>()
            for (vs in allVideoCandidates) {
                val h = parseResolutionHeight(vs.getResolution())
                if (h > 0) {
                    groupedByHeight.getOrPut(h) { mutableListOf() }.add(vs)
                }
            }

            val options = mutableListOf<ResolvedQualityOption>()
            val sortedHeights = groupedByHeight.keys.sortedDescending()

            for (height in sortedHeights) {
                val candidates = groupedByHeight[height].orEmpty()
                val chosen = pickBestVideoStreamForAndroid(candidates, preferCombined = height <= 360)
                    ?: continue

                val isAdaptiveVideoOnly = chosen.isVideoOnly
                val isWebmVideo = chosen.format == MediaFormat.WEBM ||
                    (chosen.codec?.contains("vp", ignoreCase = true) == true)

                val pairedAudio: AudioStream? = if (isAdaptiveVideoOnly) {
                    if (isWebmVideo) (bestWebmAudio ?: bestM4aAudio) else bestM4aAudio
                } else {
                    null
                }

                // Skip adaptive video-only if no compatible audio is available
                if (isAdaptiveVideoOnly && pairedAudio == null) continue

                val outputExt = if (isAdaptiveVideoOnly && isWebmVideo && bestWebmAudio != null) "webm" else "mp4"
                val vidBytes = estimateStreamBytes(
                    contentLength = chosen.itagItem?.contentLength ?: -1L,
                    bitrateBps = chosen.bitrate.toLong(),
                    fallbackBitrateBps = fallbackVideoBitrateBps(height),
                    durationSec = durationSec
                )
                val audBytes = if (isAdaptiveVideoOnly && pairedAudio != null) {
                    estimateStreamBytes(
                        contentLength = pairedAudio.itagItem?.contentLength ?: -1L,
                        bitrateBps = pairedAudio.averageBitrate.toLong() * 1000L,
                        fallbackBitrateBps = 128_000L,
                        durationSec = durationSec
                    )
                } else 0L

                val totalBytes = vidBytes + audBytes
                val (label, badge) = resolutionDisplayLabels(height)

                options.add(
                    ResolvedQualityOption(
                        id = "${height}P",
                        label = label,
                        badge = badge,
                        resolutionHeight = height,
                        isVideoOnly = isAdaptiveVideoOnly,
                        isAudioOnly = false,
                        videoUrl = chosen.content,
                        audioUrl = pairedAudio?.content,
                        outputExt = outputExt,
                        estimatedSizeBytes = totalBytes,
                        estimatedSizeText = formatEstimatedSize(totalBytes),
                        fps = chosen.fps
                    )
                )
            }

            // Add Audio M4A option
            val audioChoice = bestM4aAudio ?: bestWebmAudio
            if (audioChoice != null) {
                val audioBytes = estimateStreamBytes(
                    contentLength = audioChoice.itagItem?.contentLength ?: -1L,
                    bitrateBps = audioChoice.averageBitrate.toLong() * 1000L,
                    fallbackBitrateBps = 128_000L,
                    durationSec = durationSec
                )
                val audioExt = if (audioChoice.format == MediaFormat.M4A) "m4a" else "webm"
                options.add(
                    ResolvedQualityOption(
                        id = "AUDIO_MP3",
                        label = "Audio ${audioExt.uppercase(Locale.US)}",
                        badge = "Audio",
                        resolutionHeight = 0,
                        isVideoOnly = false,
                        isAudioOnly = true,
                        videoUrl = audioChoice.content,
                        audioUrl = null,
                        outputExt = audioExt,
                        estimatedSizeBytes = audioBytes,
                        estimatedSizeText = formatEstimatedSize(audioBytes),
                        fps = 0
                    )
                )
            }

            AppLogger.log(
                "INFO",
                "YouTubeExtractor",
                "Extracted '$title': ${combinedStreams.size} combined + ${adaptiveStreams.size} adaptive -> ${options.size} options [${options.joinToString { it.label }}]"
            )

            ExtractedMediaMetadata(
                originalUrl = url,
                title = title,
                uploader = uploader,
                thumbnailUrl = thumbUrl,
                durationSeconds = durationSec,
                isYouTube = true,
                qualityOptions = options
            )
        } catch (e: Exception) {
            val msg = e.message?.trim().orEmpty().ifBlank { "Failed to extract YouTube streams" }
            AppLogger.log("ERROR", "YouTubeExtractor", "YouTube extract error: $msg")
            ExtractedMediaMetadata(
                originalUrl = url,
                title = "YouTube Video",
                isYouTube = true,
                errorMessage = msg
            )
        }
    }

    private fun extractWebOrDirectMetadata(url: String): ExtractedMediaMetadata {
        val lower = url.lowercase(Locale.US)
        val isDirectMediaExt = listOf(".mp4", ".mkv", ".webm", ".m4a", ".mp3", ".m3u8", ".mov", ".avi")
            .any { lower.substringBefore("?").endsWith(it) }

        val guessedName = Uri.parse(url).lastPathSegment
            ?.substringBefore("?")
            ?.takeIf { it.isNotBlank() && it.length > 2 }
            ?: "KC_Media"

        if (isDirectMediaExt) {
            val contentLen = runCatching {
                val headReq = OkHttpRequest.Builder()
                    .url(url)
                    .head()
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) KCPlayer/1.0")
                    .build()
                httpClient.newCall(headReq).execute().use { it.header("Content-Length")?.toLongOrNull() ?: 0L }
            }.getOrDefault(0L)
            val ext = lower.substringBefore("?").substringAfterLast(".", "mp4").take(5)
            return ExtractedMediaMetadata(
                originalUrl = url,
                title = guessedName,
                isYouTube = false,
                qualityOptions = listOf(
                    ResolvedQualityOption(
                        id = "BEST_MP4",
                        label = "Direct ${ext.uppercase(Locale.US)}",
                        badge = ext.uppercase(Locale.US),
                        resolutionHeight = 1080,
                        isVideoOnly = false,
                        videoUrl = url,
                        outputExt = ext,
                        estimatedSizeBytes = contentLen,
                        estimatedSizeText = formatEstimatedSize(contentLen)
                    )
                )
            )
        }

        // Fetch webpage HTML for OpenGraph video/title/image metadata (X, Instagram, FB, web pages)
        return try {
            val req = OkHttpRequest.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                )
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
                if (contentType.startsWith("video/") || contentType.startsWith("audio/")) {
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: 0L
                    val isAudio = contentType.startsWith("audio/")
                    val ext = if (isAudio) "m4a" else "mp4"
                    return ExtractedMediaMetadata(
                        originalUrl = url,
                        title = guessedName,
                        qualityOptions = listOf(
                            ResolvedQualityOption(
                                id = if (isAudio) "AUDIO_MP3" else "BEST_MP4",
                                label = if (isAudio) "Audio M4A" else "HD MP4",
                                badge = ext.uppercase(Locale.US),
                                resolutionHeight = if (isAudio) 0 else 720,
                                isVideoOnly = false,
                                isAudioOnly = isAudio,
                                videoUrl = url,
                                outputExt = ext,
                                estimatedSizeBytes = len,
                                estimatedSizeText = formatEstimatedSize(len)
                            )
                        )
                    )
                }

                val html = resp.body?.string().orEmpty()
                val ogTitle = extractMetaContent(html, "og:title")
                    ?: extractHtmlTitle(html)
                    ?: guessedName
                val ogImage = extractMetaContent(html, "og:image")
                    ?: extractMetaContent(html, "twitter:image")
                    ?: ""
                val ogVideo = extractMetaContent(html, "og:video:secure_url")
                    ?: extractMetaContent(html, "og:video:url")
                    ?: extractMetaContent(html, "og:video")
                    ?: extractJsonMp4Url(html)

                if (!ogVideo.isNullOrBlank()) {
                    ExtractedMediaMetadata(
                        originalUrl = url,
                        title = ogTitle,
                        thumbnailUrl = ogImage,
                        qualityOptions = listOf(
                            ResolvedQualityOption(
                                id = "BEST_MP4",
                                label = "HD MP4",
                                badge = "MP4",
                                resolutionHeight = 720,
                                isVideoOnly = false,
                                videoUrl = ogVideo,
                                outputExt = "mp4",
                                estimatedSizeText = "Auto"
                            )
                        )
                    )
                } else {
                    ExtractedMediaMetadata(
                        originalUrl = url,
                        title = ogTitle,
                        thumbnailUrl = ogImage,
                        needsWebViewFallback = true,
                        errorMessage = "Login or browser extractor required for this social link"
                    )
                }
            }
        } catch (e: Exception) {
            ExtractedMediaMetadata(
                originalUrl = url,
                title = guessedName,
                needsWebViewFallback = isSocialMediaUrl(url),
                errorMessage = e.message ?: "Unable to parse link"
            )
        }
    }

    private fun pickBestVideoStreamForAndroid(
        candidates: List<VideoStream>,
        preferCombined: Boolean
    ): VideoStream? {
        if (candidates.isEmpty()) return null
        val av1SupportedByMuxer = Build.VERSION.SDK_INT >= 34
        val pool = if (!av1SupportedByMuxer) {
            val nonAv1 = candidates.filterNot {
                it.isVideoOnly && it.codec.orEmpty().lowercase(Locale.US).startsWith("av01")
            }
            nonAv1.ifEmpty { candidates }
        } else {
            candidates
        }
        return pool.maxWithOrNull(
            compareBy<VideoStream>(
                // 1. Prefer H.264 / HEVC / VP9 so Android MediaMuxer supports the stream across all API levels
                { stream ->
                    val codec = stream.codec.orEmpty().lowercase(Locale.US)
                    when {
                        stream.format == MediaFormat.MPEG_4 && codec.startsWith("avc") -> 400
                        stream.format == MediaFormat.MPEG_4 && (codec.startsWith("hev") || codec.startsWith("hvc")) -> 340
                        stream.format == MediaFormat.WEBM && codec.contains("vp9") -> 310
                        stream.format == MediaFormat.WEBM -> 260
                        stream.format == MediaFormat.MPEG_4 && codec.startsWith("av01") ->
                            if (av1SupportedByMuxer) 240 else 60
                        stream.format == MediaFormat.MPEG_4 -> 220
                        else -> 100
                    }
                },
                // 2. For <=360p, combined streams avoid separate download+mux step
                { stream -> if (preferCombined && !stream.isVideoOnly) 50 else 0 },
                // 3. Higher fps / higher bitrate
                { stream -> stream.fps },
                { stream -> stream.bitrate }
            )
        )
    }

    private fun parseResolutionHeight(res: String?): Int {
        if (res.isNullOrBlank()) return 0
        val match = Regex("""(\d{3,4})""").find(res) ?: return 0
        return match.groupValues[1].toIntOrNull() ?: 0
    }

    private fun resolutionDisplayLabels(height: Int): Pair<String, String> = when {
        height >= 2160 -> "2160p 4K" to "4K"
        height >= 1440 -> "1440p 2K" to "2K"
        height >= 1080 -> "1080p FHD" to "FHD"
        height >= 720 -> "720p HD" to "HD"
        height >= 480 -> "480p SD" to "SD"
        height >= 360 -> "360p" to "360p"
        height >= 240 -> "240p" to "240p"
        else -> "${height}p" to "${height}p"
    }

    private fun fallbackVideoBitrateBps(height: Int): Long = when {
        height >= 2160 -> 14_000_000L
        height >= 1440 -> 8_000_000L
        height >= 1080 -> 3_800_000L
        height >= 720 -> 1_800_000L
        height >= 480 -> 900_000L
        height >= 360 -> 500_000L
        height >= 240 -> 280_000L
        else -> 160_000L
    }

    private fun estimateStreamBytes(
        contentLength: Long,
        bitrateBps: Long,
        fallbackBitrateBps: Long,
        durationSec: Long
    ): Long {
        if (contentLength > 0L) return contentLength
        if (durationSec <= 0L) return 0L
        val effectiveBps = if (bitrateBps > 0L) bitrateBps else fallbackBitrateBps
        return (effectiveBps * durationSec) / 8L
    }

    fun formatEstimatedSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024f * 1024f)
        return when {
            mb >= 1024f -> String.format(Locale.US, "%.2f GB", mb / 1024f)
            mb >= 1f -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%d KB", (bytes / 1024L).coerceAtLeast(1L))
        }
    }

    /**
     * Downloads the selected option (combined OR adaptive video + audio) and muxes
     * adaptive streams into a single clean .mp4 / .webm using Android's native MediaMuxer.
     */
    suspend fun downloadAndMux(
        context: Context,
        title: String,
        option: ResolvedQualityOption,
        outputDir: File,
        customHeaders: String = "",
        onProgress: (progress: Float, speedText: String, sizeText: String, status: String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        if (!outputDir.exists()) outputDir.mkdirs()

        val sanitizedBase = title
            .replace(Regex("""[^\w\s.\-]"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(64)
            .ifBlank { "KC_Media_${System.currentTimeMillis()}" }

        val suffix = if (option.isAudioOnly) "Audio" else option.label.replace(" ", "_")
        val targetExt = option.outputExt.ifBlank { if (option.isAudioOnly) "m4a" else "mp4" }
        var outFile = File(outputDir, "${sanitizedBase}_$suffix.$targetExt")
        var counter = 1
        while (outFile.exists()) {
            outFile = File(outputDir, "${sanitizedBase}_${suffix}_$counter.$targetExt")
            counter++
        }

        if (!option.isVideoOnly || option.audioUrl.isNullOrBlank()) {
            // Single-file direct download (combined progressive <=360p, audio-only M4A, or direct MP4)
            downloadStreamToFile(
                url = option.videoUrl,
                destFile = outFile,
                customHeaders = customHeaders,
                progressStart = 0f,
                progressEnd = 0.99f,
                stageLabel = if (option.isAudioOnly) "Downloading Audio" else "Downloading ${option.label}",
                onProgress = onProgress
            )
            return@withContext outFile
        }

        // Adaptive DASH flow: download video-only + M4A/WebM audio, then mux natively via MediaMuxer
        val stamp = System.currentTimeMillis()
        val tempVid = File(context.cacheDir, "kc_tmp_vid_$stamp.part")
        val tempAud = File(context.cacheDir, "kc_tmp_aud_$stamp.part")

        try {
            downloadStreamToFile(
                url = option.videoUrl,
                destFile = tempVid,
                customHeaders = customHeaders,
                progressStart = 0f,
                progressEnd = 0.68f,
                stageLabel = "Downloading ${option.label} video",
                onProgress = onProgress
            )

            downloadStreamToFile(
                url = option.audioUrl,
                destFile = tempAud,
                customHeaders = customHeaders,
                progressStart = 0.68f,
                progressEnd = 0.90f,
                stageLabel = "Downloading audio track",
                onProgress = onProgress
            )

            onProgress(0f, "", "Merging ${option.label}...", "Merging")
            val finalFile = muxVideoAndAudio(context.cacheDir, stamp, tempVid, tempAud, outFile) { muxDone, muxTotal ->
                val frac = if (muxTotal > 0L) (muxDone.toFloat() / muxTotal.toFloat()).coerceIn(0f, 1f) else 0f
                val dlMb = muxDone / (1024f * 1024f)
                val totMb = muxTotal / (1024f * 1024f)
                val sizeLbl = String.format(Locale.US, "%.1f / %.1f MB", dlMb, totMb)
                onProgress(frac, "", sizeLbl, "Merging")
            }
            return@withContext finalFile
        } catch (e: Throwable) {
            if (outFile.exists()) outFile.delete()
            throw e
        } finally {
            runCatching { if (tempVid.exists()) tempVid.delete() }
            runCatching { if (tempAud.exists()) tempAud.delete() }
        }
    }

    private suspend fun downloadStreamToFile(
        url: String,
        destFile: File,
        customHeaders: String,
        progressStart: Float,
        progressEnd: Float,
        stageLabel: String,
        onProgress: (progress: Float, speedText: String, sizeText: String, status: String) -> Unit
    ) {
        val reqBuilder = OkHttpRequest.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            )
        if (customHeaders.isNotBlank()) {
            customHeaders.lines().forEach { line ->
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val k = line.substring(0, colon).trim()
                    val v = line.substring(colon + 1).trim()
                    if (k.isNotBlank()) reqBuilder.header(k, v)
                }
            }
        }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code} downloading stream")
            }
            val body = resp.body ?: throw IllegalStateException("Empty response body")
            val totalBytes = body.contentLength()
            val input = body.byteStream()
            val buffer = ByteArray(64 * 1024)
            var downloaded = 0L
            var lastTickMs = System.currentTimeMillis()
            var lastTickBytes = 0L

            FileOutputStream(destFile).use { output ->
                while (currentCoroutineContext().isActive) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    downloaded += read

                    val now = System.currentTimeMillis()
                    if (now - lastTickMs >= 300L) {
                        val dtSec = ((now - lastTickMs).coerceAtLeast(1L)) / 1000f
                        val deltaBytes = (downloaded - lastTickBytes).coerceAtLeast(0L)
                        val mbPerSec = (deltaBytes / (1024f * 1024f)) / dtSec
                        val localFraction = if (totalBytes > 0L) {
                            (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else 0.5f
                        val overallProgress = progressStart + (progressEnd - progressStart) * localFraction

                        val dlMb = downloaded / (1024f * 1024f)
                        val sizeLbl = if (totalBytes > 0L) {
                            String.format(Locale.US, "%.1f / %.1f MB", dlMb, totalBytes / (1024f * 1024f))
                        } else {
                            String.format(Locale.US, "%.1f MB", dlMb)
                        }
                        val speedLbl = if (mbPerSec >= 1f) {
                            String.format(Locale.US, "%.1f MB/s", mbPerSec)
                        } else {
                            String.format(Locale.US, "%.0f KB/s", mbPerSec * 1024f)
                        }

                        onProgress(overallProgress, speedLbl, sizeLbl, stageLabel)
                        lastTickMs = now
                        lastTickBytes = downloaded
                    }
                }
            }
        }
    }

    /**
     * Native Android MediaMuxer that cleanly combines separate adaptive DASH video + audio tracks
     * into a single playable .mp4 (or .webm for VP9/Opus) with zero FFmpeg binary overhead.
     */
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
                val mime = fmt.getString(AndroidMediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    videoTrackIndex = i
                    videoFormat = fmt
                    break
                }
            }

            var audioTrackIndex = -1
            var audioFormat: AndroidMediaFormat? = null
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                val mime = fmt.getString(AndroidMediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }

            if (videoTrackIndex < 0 || videoFormat == null) {
                throw IllegalStateException("No video track found in adaptive stream")
            }

            val videoMime = videoFormat.getString(AndroidMediaFormat.KEY_MIME).orEmpty().lowercase(Locale.US)
            var audioMime = audioFormat?.getString(AndroidMediaFormat.KEY_MIME).orEmpty().lowercase(Locale.US)

            val isWebmVideo = videoMime.contains("vp8") || videoMime.contains("vp9")

            if (audioTrackIndex >= 0 && audioFormat != null &&
                !MultiThreadDownloadEngine.isAudioMimeCompatibleWithMuxer(audioMime, isWebmVideo)
            ) {
                val targetAudioMime = if (isWebmVideo) {
                    AndroidMediaFormat.MIMETYPE_AUDIO_OPUS
                } else {
                    AndroidMediaFormat.MIMETYPE_AUDIO_AAC
                }
                val transcoded = runCatching {
                    MultiThreadDownloadEngine.transcodeAudioFileForMuxer(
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

            val finalOut = if (isWebmVideo && !requestedOut.name.endsWith(".webm", true)) {
                File(requestedOut.parentFile, requestedOut.nameWithoutExtension + ".webm")
            } else if (!isWebmVideo && !requestedOut.name.endsWith(".mp4", true)) {
                File(requestedOut.parentFile, requestedOut.nameWithoutExtension + ".mp4")
            } else {
                requestedOut
            }

            val outputFormat = if (isWebmVideo) {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
            } else {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            }

            muxer = MediaMuxer(finalOut.absolutePath, outputFormat)
            val muxVideoTrack = MultiThreadDownloadEngine.addTrackSafe(muxer, videoFormat, isVideo = true)
            var muxAudioTrack = -1
            val resolvedAudioFmt = audioFormat
            if (audioTrackIndex >= 0 && resolvedAudioFmt != null) {
                muxAudioTrack = MultiThreadDownloadEngine.addTrackSafe(muxer, resolvedAudioFmt, isVideo = false)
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

            val maxBufSize = runCatching {
                videoFormat.getInteger(AndroidMediaFormat.KEY_MAX_INPUT_SIZE)
            }.getOrDefault(1024 * 1024).coerceIn(256 * 1024, 4 * 1024 * 1024)
            val buffer = ByteBuffer.allocateDirect(maxBufSize)
            val bufferInfo = MediaCodec.BufferInfo()

            // Copy Video Samples
            var lastVideoPtsUs = -1L
            videoExtractor.selectTrack(videoTrackIndex)
            while (true) {
                val sampleSize = videoExtractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val rawPts = videoExtractor.sampleTime.coerceAtLeast(0L)
                val safePts = if (rawPts <= lastVideoPtsUs) lastVideoPtsUs + 1L else rawPts
                lastVideoPtsUs = safePts
                bufferInfo.offset = 0
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = safePts
                bufferInfo.flags = mapSampleFlags(videoExtractor.sampleFlags)
                muxer.writeSampleData(muxVideoTrack, buffer, bufferInfo)
                writtenBytes += sampleSize
                emitMuxProgressIfDue()
                videoExtractor.advance()
            }

            // Copy Audio Samples
            if (muxAudioTrack >= 0 && audioTrackIndex >= 0) {
                var lastAudioPtsUs = -1L
                audioExtractor.selectTrack(audioTrackIndex)
                while (true) {
                    val sampleSize = audioExtractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break
                    val rawPts = audioExtractor.sampleTime.coerceAtLeast(0L)
                    val safePts = if (rawPts <= lastAudioPtsUs) lastAudioPtsUs + 1L else rawPts
                    lastAudioPtsUs = safePts
                    bufferInfo.offset = 0
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = safePts
                    bufferInfo.flags = mapSampleFlags(audioExtractor.sampleFlags)
                    muxer.writeSampleData(muxAudioTrack, buffer, bufferInfo)
                    writtenBytes += sampleSize
                    emitMuxProgressIfDue()
                    audioExtractor.advance()
                }
            }

            writtenBytes = totalMuxBytes
            emitMuxProgressIfDue(force = true)

            muxer.stop()
            AppLogger.log("INFO", "YouTubeExtractor", "MediaMuxer finished: ${finalOut.name} (${finalOut.length()} bytes)")
            return finalOut
        } finally {
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
            runCatching { if (tempTranscodedAudioFile?.exists() == true) tempTranscodedAudioFile?.delete() }
        }
    }

    private fun mapSampleFlags(extractorFlags: Int): Int {
        var flags = 0
        if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        return flags
    }

    private fun extractMetaContent(html: String, propertyName: String): String? {
        val pattern1 = Regex(
            """<meta[^>]+(?:property|name)=["']${Regex.escape(propertyName)}["'][^>]+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        val pattern2 = Regex(
            """<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["']${Regex.escape(propertyName)}["']""",
            RegexOption.IGNORE_CASE
        )
        val raw = pattern1.find(html)?.groupValues?.getOrNull(1)
            ?: pattern2.find(html)?.groupValues?.getOrNull(1)
            ?: return null
        return decodeHtmlEntities(raw).takeIf { it.isNotBlank() }
    }

    private fun extractHtmlTitle(html: String): String? {
        val m = Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE).find(html) ?: return null
        return decodeHtmlEntities(m.groupValues[1]).trim().takeIf { it.isNotBlank() }
    }

    private fun extractJsonMp4Url(html: String): String? {
        val m = Regex("""https?://[^"'\s\\]+\.mp4[^"'\s\\]*""", RegexOption.IGNORE_CASE).find(html)
            ?: return null
        return m.value.replace("\\u0026", "&").replace("\\/", "/")
    }

    private fun decodeHtmlEntities(text: String): String {
        return text
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()
    }
}
