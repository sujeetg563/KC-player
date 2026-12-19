package com.kclab.kcplayer.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import java.io.File

/**
 * Per-feature storage buckets rooted by default under `/storage/emulated/0/KC Player/<subFolder>`.
 * Each feature stores and resolves its own independent custom location so changing one feature's
 * folder never affects another feature.
 *
 * NOTE: Status Saver intentionally keeps its own dedicated storage location (`KC Player Status`)
 * and does NOT use this manager.
 */
enum class KCStorageFeature(
    val prefKey: String,
    val defaultSubFolder: String,
    val displayLabel: String
) {
    VIDEO_DOWNLOADS("storage_dir_video_downloads", "Videos", "Video Downloads"),
    AUDIO_DOWNLOADS("storage_dir_audio_downloads", "Audio", "Audio Downloads"),
    MP4_TO_MP3("storage_dir_mp4_to_mp3", "MP4 to MP3", "MP4 to MP3"),
    AUDIO_SPLITTER("storage_dir_audio_splitter", "Audio Splitter", "Audio Splitter"),
    SHORTS("storage_dir_shorts", "Shorts", "Shorts"),
    SUBTITLES("storage_dir_subtitles", "Subtitles", "Subtitles"),
    SCREEN_CAPTURE("storage_dir_screen_capture", "Screen Capture", "Screen Capture"),
    THUMBNAILS("storage_dir_thumbnails", "Thumbnails", "Thumbnails"),
    RESTORED("storage_dir_restored", "Restored", "Restored Media"),
    CHAPTERS_META("storage_dir_chapters_meta", ".chapters", "Chapters Data")
}

object KCStorageManager {

    private const val PREFS_NAME = "kc_feature_storage_prefs"
    const val ROOT_FOLDER_NAME = "KC Player"

    /**
     * Returns true when direct writes to `/storage/emulated/0/KC Player` are permitted
     * (Android 10 and below, or All Files Access granted on Android 11+).
     */
    fun hasPublicStorageWriteAccess(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
            runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
    }

    private fun isDirectoryActuallyWritable(context: Context?, dir: File): Boolean {
        val isAppPrivateDir = context?.let { ctx ->
            val appExtPath = ctx.getExternalFilesDir(null)?.absolutePath
            val appIntPath = ctx.filesDir.absolutePath
            (appExtPath != null && dir.absolutePath.startsWith(appExtPath)) ||
                dir.absolutePath.startsWith(appIntPath)
        } ?: false

        if (!isAppPrivateDir && !hasPublicStorageWriteAccess()) {
            return false
        }
        return runCatching {
            if (!dir.exists() && !dir.mkdirs()) return@runCatching false
            if (!dir.isDirectory || !dir.canWrite()) return@runCatching false
            true
        }.getOrDefault(false)
    }

    /**
     * Returns `/storage/emulated/0/KC Player` (external storage root + "KC Player").
     */
    fun getRootDir(): File {
        val extRoot = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
            ?: File("/storage/emulated/0")
        return File(extRoot, ROOT_FOLDER_NAME).apply {
            if (hasPublicStorageWriteAccess() && !exists()) runCatching { mkdirs() }
        }
    }

    /**
     * Default folder for a specific feature under `/storage/emulated/0/KC Player/<subFolder>`.
     */
    fun getDefaultFeatureDir(feature: KCStorageFeature): File {
        return File(getRootDir(), feature.defaultSubFolder).apply {
            if (hasPublicStorageWriteAccess() && !exists()) runCatching { mkdirs() }
        }
    }

    /**
     * Resolves the active output directory for [feature], using the user's per-feature custom
     * directory if configured and writable, otherwise `/storage/emulated/0/KC Player/<subFolder>`,
     * with a safe fallback to app-specific external storage if All Files Access isn't granted on Android 11+.
     */
    fun getFeatureDir(context: Context?, feature: KCStorageFeature): File {
        val customPath = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.getString(feature.prefKey, null)
            ?.trim()
            .orEmpty()

        if (customPath.isNotBlank()) {
            val customDir = File(customPath)
            if (isDirectoryActuallyWritable(context, customDir)) {
                return customDir
            }
        }

        val defaultDir = getDefaultFeatureDir(feature)
        if (isDirectoryActuallyWritable(context, defaultDir)) {
            return defaultDir
        }

        // Graceful fallback when MANAGE_EXTERNAL_STORAGE is not yet granted on Android 11+
        val appFallback = context?.getExternalFilesDir(ROOT_FOLDER_NAME)?.let {
            File(it, feature.defaultSubFolder)
        } ?: context?.filesDir?.let {
            File(File(it, ROOT_FOLDER_NAME), feature.defaultSubFolder)
        } ?: defaultDir
        if (!appFallback.exists()) runCatching { appFallback.mkdirs() }
        return appFallback
    }

    fun getFeaturePathDisplay(context: Context?, feature: KCStorageFeature): String {
        val customPath = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.getString(feature.prefKey, null)
            ?.trim()
            .orEmpty()
        return if (customPath.isNotBlank()) customPath else getDefaultFeatureDir(feature).absolutePath
    }

    fun setFeatureDirPath(context: Context, feature: KCStorageFeature, path: String) {
        val clean = path.trim()
        if (clean.isBlank()) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(feature.prefKey, clean)
            .apply()
        runCatching { File(clean).mkdirs() }
    }

    fun setFeatureDirFromTreeUri(context: Context, feature: KCStorageFeature, treeUri: Uri): String {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        val resolvedPath = resolveTreeUriToPath(treeUri, feature)
        setFeatureDirPath(context, feature, resolvedPath)
        return resolvedPath
    }

    fun resetFeatureDir(context: Context, feature: KCStorageFeature): String {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(feature.prefKey)
            .apply()
        return getDefaultFeatureDir(feature).absolutePath
    }

    fun resolveTreeUriToPath(treeUri: Uri, fallbackFeature: KCStorageFeature): String {
        val extRoot = runCatching { Environment.getExternalStorageDirectory().absolutePath }
            .getOrDefault("/storage/emulated/0")
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        if (docId.startsWith("primary:")) {
            val rel = docId.removePrefix("primary:").trimStart('/')
            return if (rel.isBlank()) extRoot else "$extRoot/$rel"
        }
        val lastSeg = treeUri.lastPathSegment?.substringAfter(':')?.trimStart('/').orEmpty()
        if (lastSeg.isNotBlank()) {
            return "$extRoot/$lastSeg"
        }
        return getDefaultFeatureDir(fallbackFeature).absolutePath
    }
}
