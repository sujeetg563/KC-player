package com.kclab.kcplayer.util

import android.content.Context
import com.kclab.kcplayer.data.model.MediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.abs

/**
 * Lightweight On-Device Preference Scorer for Q-Shot (100% Local, Zero Network Calls).
 *
 * Tracks:
 * - Watch completion ratio (`completionSum / viewCount`)
 * - Immediate skips (< 2.5s watch time before swiping away)
 * - Replays, likes, and Q-Shot exports/saves
 * - Folder affinity bonus
 *
 * Used to rank and prioritize better Q-Shots and surface the user's most-watched/best-performing
 * videos first while preserving randomized variety. Includes a 1-tap `resetAllLearningData` control.
 */
object QShotPreferenceScorer {

    private const val PREFS_NAME = "kc_qshot_preference_learning"
    private const val KEY_VIDEO_SCORES_JSON = "video_scores_v1"
    private const val KEY_FOLDER_SCORES_JSON = "folder_scores_v1"
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Any()

    data class VideoEngagementStat(
        val views: Int = 0,
        val completionRatioSum: Float = 0f,
        val immediateSkips: Int = 0,
        val replaysAndExports: Int = 0,
        val lastWatchedAtMs: Long = 0L
    ) {
        val averageCompletion: Float
            get() = if (views > 0) (completionRatioSum / views.toFloat()).coerceIn(0f, 1.5f) else 0.5f

        fun computeScore(): Float {
            val baseCompletionBoost = averageCompletion * 45f
            val replayExportBoost = (replaysAndExports.coerceAtMost(15)) * 14f
            val skipPenalty = (immediateSkips.coerceAtMost(15)) * 12f
            val viewMaturityBoost = (views.coerceAtMost(10)) * 3.5f
            return (50f + baseCompletionBoost + replayExportBoost + viewMaturityBoost - skipPenalty)
                .coerceIn(5f, 250f)
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun recordWatchSession(
        context: Context,
        videoId: String,
        folderName: String,
        watchedDurationMs: Long,
        clipWindowDurationMs: Long,
        completedLoops: Int
    ) {
        if (videoId.isBlank()) return
        val appCtx = context.applicationContext
        ioScope.launch {
            synchronized(writeLock) {
                val safeClipDur = clipWindowDurationMs.coerceAtLeast(5_000L)
                val completionRatio = (watchedDurationMs.toFloat() / safeClipDur.toFloat()).coerceIn(0f, 1.5f)
                val isImmediateSkip = watchedDurationMs in 150L..2_400L && completedLoops == 0

                val currentStat = loadVideoStat(appCtx, videoId)
                val updated = currentStat.copy(
                    views = currentStat.views + 1,
                    completionRatioSum = currentStat.completionRatioSum + completionRatio,
                    immediateSkips = currentStat.immediateSkips + (if (isImmediateSkip) 1 else 0),
                    replaysAndExports = currentStat.replaysAndExports + completedLoops.coerceAtLeast(0),
                    lastWatchedAtMs = System.currentTimeMillis()
                )
                saveVideoStat(appCtx, videoId, updated)

                if (folderName.isNotBlank()) {
                    val delta = when {
                        completedLoops >= 1 || completionRatio >= 0.80f -> 4.0f
                        isImmediateSkip -> -2.5f
                        else -> (completionRatio - 0.4f) * 2.0f
                    }
                    adjustFolderAffinity(appCtx, folderName, delta)
                }
            }
        }
    }

    fun recordPositiveAction(
        context: Context,
        videoId: String,
        folderName: String,
        weight: Int = 2
    ) {
        if (videoId.isBlank()) return
        val appCtx = context.applicationContext
        ioScope.launch {
            synchronized(writeLock) {
                val currentStat = loadVideoStat(appCtx, videoId)
                val updated = currentStat.copy(
                    replaysAndExports = currentStat.replaysAndExports + weight.coerceAtLeast(1),
                    lastWatchedAtMs = System.currentTimeMillis()
                )
                saveVideoStat(appCtx, videoId, updated)
                if (folderName.isNotBlank()) {
                    adjustFolderAffinity(appCtx, folderName, weight * 3.0f)
                }
            }
        }
    }

    fun rankVideosForQShotFeed(
        context: Context,
        videos: List<MediaItem>,
        randomizeJitter: Boolean = true
    ): List<MediaItem> {
        if (videos.size <= 1) return videos
        val allStats = loadAllVideoStats(context)
        val folderScores = loadAllFolderScores(context)
        val sessionSeed = (System.currentTimeMillis() / 1000L).toInt()

        return videos.sortedByDescending { item ->
            val statScore = allStats[item.id]?.computeScore() ?: 50f
            val folderBonus = (folderScores[item.folderName] ?: 0f).coerceIn(-20f, 40f)
            val favoriteBonus = if (item.isFavorite) 24f else 0f
            val playCountBonus = ((allStats[item.id]?.views ?: 0).coerceAtMost(20)) * 2.5f
            // Small randomized jitter so auto-randomize stays fresh while surfacing top-scored videos first
            val jitter = if (randomizeJitter) {
                val h = abs((item.id.hashCode() * 31) xor sessionSeed) % 28
                h.toFloat()
            } else {
                0f
            }
            statScore + folderBonus + favoriteBonus + playCountBonus + jitter
        }
    }

    fun getTrackedItemsCount(context: Context): Int {
        return loadAllVideoStats(context).size
    }

    fun resetAllLearningData(context: Context) {
        prefs(context).edit()
            .remove(KEY_VIDEO_SCORES_JSON)
            .remove(KEY_FOLDER_SCORES_JSON)
            .apply()
    }

    private fun loadVideoStat(context: Context, videoId: String): VideoEngagementStat {
        return loadAllVideoStats(context)[videoId] ?: VideoEngagementStat()
    }

    private fun loadAllVideoStats(context: Context): Map<String, VideoEngagementStat> {
        val raw = prefs(context).getString(KEY_VIDEO_SCORES_JSON, null) ?: return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val map = HashMap<String, VideoEngagementStat>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val obj = root.optJSONObject(k) ?: continue
                map[k] = VideoEngagementStat(
                    views = obj.optInt("v", 0),
                    completionRatioSum = obj.optDouble("c", 0.0).toFloat(),
                    immediateSkips = obj.optInt("s", 0),
                    replaysAndExports = obj.optInt("r", 0),
                    lastWatchedAtMs = obj.optLong("t", 0L)
                )
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun saveVideoStat(context: Context, videoId: String, stat: VideoEngagementStat) {
        runCatching {
            val raw = prefs(context).getString(KEY_VIDEO_SCORES_JSON, null)
            val root = if (!raw.isNullOrBlank()) JSONObject(raw) else JSONObject()
            val obj = JSONObject().apply {
                put("v", stat.views)
                put("c", stat.completionRatioSum.toDouble())
                put("s", stat.immediateSkips)
                put("r", stat.replaysAndExports)
                put("t", stat.lastWatchedAtMs)
            }
            root.put(videoId, obj)
            prefs(context).edit().putString(KEY_VIDEO_SCORES_JSON, root.toString()).apply()
        }
    }

    private fun loadAllFolderScores(context: Context): Map<String, Float> {
        val raw = prefs(context).getString(KEY_FOLDER_SCORES_JSON, null) ?: return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val map = HashMap<String, Float>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = root.optDouble(k, 0.0).toFloat()
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun adjustFolderAffinity(context: Context, folderName: String, delta: Float) {
        runCatching {
            val raw = prefs(context).getString(KEY_FOLDER_SCORES_JSON, null)
            val root = if (!raw.isNullOrBlank()) JSONObject(raw) else JSONObject()
            val current = root.optDouble(folderName, 0.0).toFloat()
            val next = (current + delta).coerceIn(-25f, 50f)
            root.put(folderName, next.toDouble())
            prefs(context).edit().putString(KEY_FOLDER_SCORES_JSON, root.toString()).apply()
        }
    }
}
