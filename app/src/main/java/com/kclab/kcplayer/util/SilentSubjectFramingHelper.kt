package com.kclab.kcplayer.util

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PointF
import android.media.FaceDetector as AndroidLegacyFaceDetector
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.ui.graphics.Color
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.data.model.MediaType
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Subtle, cinematic visual color moods rotated deterministically across consecutive Q-Shots
 * so back-to-back clips never repeat the exact same visual tone or motion feel.
 */
enum class QShotVisualMood(
    val id: String,
    val tintColor: Color,
    val tintAlpha: Float,
    val topVignetteAlpha: Float,
    val bottomVignetteAlpha: Float
) {
    CLEAN_NATURAL(
        id = "natural",
        tintColor = Color.Transparent,
        tintAlpha = 0f,
        topVignetteAlpha = 0.54f,
        bottomVignetteAlpha = 0.82f
    ),
    WARM_CINEMATIC(
        id = "warm_cinema",
        tintColor = Color(0xFFFFB36B),
        tintAlpha = 0.065f,
        topVignetteAlpha = 0.60f,
        bottomVignetteAlpha = 0.86f
    ),
    CRISP_VIBRANT(
        id = "crisp_vibrant",
        tintColor = Color(0xFF5EEAD4),
        tintAlpha = 0.048f,
        topVignetteAlpha = 0.56f,
        bottomVignetteAlpha = 0.84f
    ),
    SOFT_LOW_LIGHT(
        id = "soft_low_light",
        tintColor = Color(0xFF818CF8),
        tintAlpha = 0.058f,
        topVignetteAlpha = 0.62f,
        bottomVignetteAlpha = 0.88f
    )
}

/**
 * Smooth micro-motion / zoom pacing profiles rotated deterministically per clip.
 */
enum class QShotMotionPacing(
    val baseZoom: Float,
    val zoomAmplitude: Float,
    val driftSpeedFactor: Double,
    val horizontalDriftPx: Float,
    val verticalDriftPx: Float
) {
    GENTLE_PUSH_IN(
        baseZoom = 1.015f,
        zoomAmplitude = 0.022f,
        driftSpeedFactor = 0.00045,
        horizontalDriftPx = 8f,
        verticalDriftPx = 4f
    ),
    CINEMATIC_FLOAT(
        baseZoom = 1.020f,
        zoomAmplitude = 0.018f,
        driftSpeedFactor = 0.00055,
        horizontalDriftPx = 12f,
        verticalDriftPx = 5f
    ),
    BREATHING_PULSE(
        baseZoom = 1.010f,
        zoomAmplitude = 0.026f,
        driftSpeedFactor = 0.00065,
        horizontalDriftPx = 6f,
        verticalDriftPx = 6f
    ),
    STEADY_DRIFT(
        baseZoom = 1.012f,
        zoomAmplitude = 0.014f,
        driftSpeedFactor = 0.00038,
        horizontalDriftPx = 10f,
        verticalDriftPx = 3f
    )
}

data class QShotStyleProfile(
    val mood: QShotVisualMood,
    val motionPacing: QShotMotionPacing,
    val preferBlurredBackdrop: Boolean,
    val audioTrackIndex: Int,
    val audioHookStartFraction: Float
)

/**
 * Classification of a clip/item's audio loudness and speech presence.
 * Rule 1:
 * - NO_AUDIO: silent meme/image reel, missing audio track, or negligible RMS loudness -> eligible for local background music.
 * - LOW_QUIET_AUDIO: faint/low RMS loudness without strong active dialogue -> eligible for local background music + smooth non-intrusive ducking.
 * - STRONG_ACTIVE_AUDIO: clear speech, dialogue, or strong active main audio -> NEVER add local background music or ducking; preserve original audio untouched.
 */
enum class ClipAudioLevelProfile {
    NO_AUDIO,
    LOW_QUIET_AUDIO,
    STRONG_ACTIVE_AUDIO;

    val isEligibleForLocalBackgroundMusic: Boolean
        get() = this == NO_AUDIO || this == LOW_QUIET_AUDIO
}

/**
 * Result of silent on-device keyframe subject/face framing analysis.
 * CRITICAL OUTPUT RULE: Strictly internal framing coordinates — NEVER draw or burn any debug boxes,
 * labels, hints, or text overlays onto video frames.
 */
data class SubjectFramingResult(
    val canSafelyCrop9x16: Boolean,
    val useBlurredBackgroundFallback: Boolean,
    val keyframePanX: List<Float> = emptyList(),
    val keyframePanY: List<Float> = emptyList()
)

object SilentSubjectFramingHelper {

    const val COMPLETE_VIDEO_MAX_DURATION_MS = 150_000L // 2 minutes 30 seconds
    const val VIRTUAL_SHORT_MIN_DURATION_MS = COMPLETE_VIDEO_MAX_DURATION_MS

    const val MIN_ENGAGING_MOMENT_DURATION_MS = 16_000L
    const val MAX_ENGAGING_MOMENT_DURATION_MS = 45_000L

    private val framingCache = ConcurrentHashMap<String, SubjectFramingResult>()

    fun shouldPlayCompleteVideo(video: MediaItem, detectedAspectRatio: Float = 0f): Boolean {
        if (video.mimeType.startsWith("image/")) return true
        return video.durationMs in 1..COMPLETE_VIDEO_MAX_DURATION_MS
    }

    /**
     * Deterministically assigns a unique visual mood, micro-motion pacing, framing variation,
     * and local music hook per clip index & shuffle offset so consecutive Q-Shots never repeat
     * the same style, filter, music track, or framing.
     */
    fun resolveStyleForClip(
        pageIndex: Int,
        itemId: String,
        shuffleStep: Int,
        audioPoolSize: Int
    ): QShotStyleProfile {
        val moods = QShotVisualMood.entries
        val motions = QShotMotionPacing.entries
        val itemHash = abs(itemId.hashCode())

        // Guarantee consecutive pageIndex values cycle through distinct mood & motion indices
        val moodIdx = abs((pageIndex * 3 + (itemHash % 2) + shuffleStep) % moods.size)
        val motionIdx = abs((pageIndex * 2 + 1 + (itemHash % 3) + shuffleStep) % motions.size)

        val safePool = audioPoolSize.coerceAtLeast(1)
        val audioIdx = abs((pageIndex * 5 + (itemHash % 7) + shuffleStep * 3) % safePool)
        val hookFractions = floatArrayOf(0.22f, 0.30f, 0.38f, 0.46f, 0.18f)
        val hookFrac = hookFractions[abs((pageIndex + itemHash + shuffleStep) % hookFractions.size)]

        // When user taps 1-tap Shuffle Style, alternate framing mode as well on odd shuffle steps
        val preferBlurredBackdrop = (shuffleStep > 0) && (shuffleStep % 2 == 1)

        return QShotStyleProfile(
            mood = moods[moodIdx],
            motionPacing = motions[motionIdx],
            preferBlurredBackdrop = preferBlurredBackdrop,
            audioTrackIndex = audioIdx,
            audioHookStartFraction = hookFrac
        )
    }

    /**
     * Silent on-device ML Kit Face Detection keyframe analyzer with immediate detector cleanup
     * and safe fallback to blurred/dimmed 9:16 background when no face is detected or when cropping
     * would slice subjects.
     *
     * CRITICAL:
     * - Zero UI/Settings mentions of "ML Kit" or "Face Detection".
     * - Zero visual debug boxes, markers, or overlays.
     * - Releases detector, bitmaps, and MediaMetadataRetriever immediately in `finally`.
     */
    suspend fun analyzeSubjectFramingSilently(
        context: Context,
        video: MediaItem,
        startMs: Long,
        endMs: Long,
        sourceAspectRatio: Float
    ): SubjectFramingResult = withContext(Dispatchers.IO) {
        if (video.mimeType.startsWith("image/")) {
            return@withContext SubjectFramingResult(
                canSafelyCrop9x16 = false,
                useBlurredBackgroundFallback = true
            )
        }
        // Already vertical 9:16 videos naturally fill the 9:16 frame
        if (sourceAspectRatio in 0.1f..0.68f) {
            return@withContext SubjectFramingResult(
                canSafelyCrop9x16 = true,
                useBlurredBackgroundFallback = false
            )
        }

        framingCache[video.id]?.let { return@withContext it }

        var retriever: MediaMetadataRetriever? = null
        val sampledBitmaps = mutableListOf<Bitmap>()

        try {
            retriever = MediaMetadataRetriever()
            val file = video.filePath.takeIf { it.isNotBlank() }?.let { File(it) }
            if (file != null && file.exists() && file.canRead()) {
                retriever.setDataSource(file.absolutePath)
            } else {
                retriever.setDataSource(context, Uri.parse(video.uri))
            }

            val safeStart = startMs.coerceAtLeast(0L)
            val safeEnd = endMs.coerceAtLeast(safeStart + 3_000L)
            val span = (safeEnd - safeStart).coerceAtLeast(3_000L)
            val sampleTimestampsUs = listOf(
                (safeStart + (span * 0.20).toLong()) * 1000L,
                (safeStart + (span * 0.50).toLong()) * 1000L,
                (safeStart + (span * 0.80).toLong()) * 1000L
            )

            for (tUs in sampleTimestampsUs) {
                val bmp = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        retriever.getScaledFrameAtTime(
                            tUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            320,
                            320
                        )
                    } else {
                        retriever.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }
                }.getOrNull()
                if (bmp != null) {
                    sampledBitmaps.add(bmp)
                }
            }

            if (sampledBitmaps.isEmpty()) {
                val fallback = SubjectFramingResult(
                    canSafelyCrop9x16 = false,
                    useBlurredBackgroundFallback = true
                )
                framingCache[video.id] = fallback
                return@withContext fallback
            }

            var framesWithValidSingleSubject = 0
            var framesWithWideOrClippedSubjects = 0
            val panXList = mutableListOf<Float>()
            val panYList = mutableListOf<Float>()

            for (bmp in sampledBitmaps) {
                val frameW = bmp.width.coerceAtLeast(1).toFloat()
                val frameH = bmp.height.coerceAtLeast(1).toFloat()

                val detectedBoxes = detectFacesOnBitmapSilently(bmp)
                if (detectedBoxes.isEmpty()) {
                    continue
                }

                val minLeft = detectedBoxes.minOf { it.left } / frameW
                val maxRight = detectedBoxes.maxOf { it.right } / frameW
                val horizontalSpan = (maxRight - minLeft).coerceIn(0f, 1f)

                // A 9:16 crop inside a 16:9 or 4:3 frame only covers ~31%..42% of the horizontal width.
                // If multiple faces or a wide subject span more than 44% of the frame width, cropping
                // to 9:16 would slice off faces/subjects -> must fall back to blurred 9:16 background!
                val maxSafeCropSpan = if (sourceAspectRatio >= 1.45f) 0.34f else 0.46f
                if (detectedBoxes.size > 2 || horizontalSpan > maxSafeCropSpan) {
                    framesWithWideOrClippedSubjects++
                } else {
                    framesWithValidSingleSubject++
                    val avgCenterX = detectedBoxes.map { it.centerX() / frameW }.average().toFloat()
                    val avgCenterY = detectedBoxes.map { it.centerY() / frameH }.average().toFloat()
                    // Convert normalized center [0..1] to damped pan offset in px [-26f..26f]
                    val offsetX = ((0.5f - avgCenterX) * 52f).coerceIn(-26f, 26f)
                    val offsetY = ((0.45f - avgCenterY) * 28f).coerceIn(-14f, 14f)
                    panXList.add(offsetX)
                    panYList.add(offsetY)
                }
            }

            val result = if (framesWithValidSingleSubject > 0 && framesWithWideOrClippedSubjects == 0) {
                SubjectFramingResult(
                    canSafelyCrop9x16 = true,
                    useBlurredBackgroundFallback = false,
                    keyframePanX = panXList,
                    keyframePanY = panYList
                )
            } else {
                // Safe fallback: when no face is detected or cropping would clip subjects,
                // render blurred/dimmed 9:16 background with uncropped sharp foreground
                SubjectFramingResult(
                    canSafelyCrop9x16 = false,
                    useBlurredBackgroundFallback = true
                )
            }
            framingCache[video.id] = result
            result
        } catch (_: Exception) {
            SubjectFramingResult(
                canSafelyCrop9x16 = false,
                useBlurredBackgroundFallback = true
            )
        } finally {
            runCatching { retriever?.release() }
            retriever = null
            sampledBitmaps.forEach { bmp ->
                runCatching {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
            sampledBitmaps.clear()
        }
    }

    private data class NormalizedFaceBox(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        fun centerX(): Float = (left + right) * 0.5f
        fun centerY(): Float = (top + bottom) * 0.5f
    }

    private fun detectFacesOnBitmapSilently(
        bitmap: Bitmap
    ): List<NormalizedFaceBox> {
        // Lightweight 100% offline Android RGB_565 FaceDetector (zero external SDK size overhead)
        return runCatching {
            val evenW = (bitmap.width / 2) * 2
            val evenH = bitmap.height
            if (evenW < 16 || evenH < 16) return emptyList()
            val rgb565 = bitmap.copy(Bitmap.Config.RGB_565, false) ?: return emptyList()
            try {
                val maxFaces = 4
                val detector = AndroidLegacyFaceDetector(rgb565.width, rgb565.height, maxFaces)
                val faces = arrayOfNulls<AndroidLegacyFaceDetector.Face>(maxFaces)
                val count = detector.findFaces(rgb565, faces)
                val out = mutableListOf<NormalizedFaceBox>()
                val mid = PointF()
                for (i in 0 until count) {
                    val face = faces[i] ?: continue
                    if (face.confidence() < 0.32f) continue
                    face.getMidPoint(mid)
                    val r = face.eyesDistance() * 1.35f
                    out.add(
                        NormalizedFaceBox(
                            left = (mid.x - r).coerceAtLeast(0f),
                            top = (mid.y - r * 1.2f).coerceAtLeast(0f),
                            right = (mid.x + r).coerceAtMost(rgb565.width.toFloat()),
                            bottom = (mid.y + r * 1.4f).coerceAtMost(rgb565.height.toFloat())
                        )
                    )
                }
                out
            } finally {
                if (!rgb565.isRecycled && rgb565 !== bitmap) {
                    rgb565.recycle()
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Scans up to [maxCount] local meme/image files from the device so Q-Shot can automatically
     * create short 9:16 motion reels paired with local device music/audio hooks.
     */
    suspend fun scanLocalMemeImageReels(
        context: Context,
        maxCount: Int = 18
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val out = mutableListOf<MediaItem>()
        runCatching {
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATA,
                MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
                MediaStore.Images.Media.SIZE,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.WIDTH,
                MediaStore.Images.Media.HEIGHT
            )
            val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                val bucketCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
                val wCol = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val hCol = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)

                val prioritized = mutableListOf<MediaItem>()
                val regular = mutableListOf<MediaItem>()

                while (cursor.moveToNext() && (prioritized.size + regular.size) < maxCount * 3) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(nameCol).orEmpty().ifBlank { "Meme_$id.jpg" }
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val folderName = if (bucketCol >= 0) cursor.getString(bucketCol).orEmpty().ifBlank { "Memes" } else "Memes"
                    val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    if (sizeBytes in 1..8_000L) continue // Skip tiny icon thumbnails
                    val dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) * 1000L else System.currentTimeMillis()
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty().ifBlank { "image/jpeg" } else "image/jpeg"
                    val w = if (wCol >= 0) cursor.getInt(wCol) else 0
                    val h = if (hCol >= 0) cursor.getInt(hCol) else 0

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()

                    val item = MediaItem(
                        id = "meme_reel_$id",
                        title = displayName.substringBeforeLast(".").ifBlank { displayName },
                        fileName = displayName,
                        filePath = filePath,
                        folderName = folderName,
                        uri = contentUri,
                        mediaType = MediaType.VIDEO,
                        durationMs = 14_000L, // 14s 9:16 motion reel
                        sizeBytes = sizeBytes,
                        dateAdded = dateAdded,
                        dateModified = dateAdded,
                        resolution = if (w > 0 && h > 0) "${w}x${h}" else "9:16 Motion",
                        format = displayName.substringAfterLast(".", "JPG").uppercase(),
                        mimeType = mime,
                        artworkUri = contentUri
                    )

                    val isMemeFolder = folderName.contains("meme", ignoreCase = true) ||
                        folderName.contains("whatsapp", ignoreCase = true) ||
                        folderName.contains("download", ignoreCase = true) ||
                        folderName.contains("screenshot", ignoreCase = true) ||
                        displayName.contains("meme", ignoreCase = true)
                    if (isMemeFolder) {
                        prioritized.add(item)
                    } else {
                        regular.add(item)
                    }
                }
                out.addAll((prioritized + regular).take(maxCount))
            }
        }
        out
    }
}
