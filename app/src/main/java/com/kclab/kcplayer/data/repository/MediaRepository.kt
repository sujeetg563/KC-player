package com.kclab.kcplayer.data.repository

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.kclab.kcplayer.data.local.MediaDao
import com.kclab.kcplayer.data.local.MediaItemEntity
import com.kclab.kcplayer.data.local.PlaybackHistoryEntity
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.data.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed class DeleteMediaResult {
    data object Deleted : DeleteMediaResult()
    data class NeedsUserApproval(val intentSender: IntentSender) : DeleteMediaResult()
    data object Failed : DeleteMediaResult()
}

data class BatchDeleteMediaResult(
    val deletedIds: List<String>,
    val pendingApprovalItems: List<MediaItem> = emptyList(),
    val intentSender: IntentSender? = null,
    val needsBroadStorageAccess: Boolean = false
)

class MediaRepository(
    private val context: Context,
    private val mediaDao: MediaDao
) {
    @Volatile
    private var cachedVideosSnapshot: List<MediaItem>? = null

    @Volatile
    private var cachedAudiosSnapshot: List<MediaItem>? = null

    private val videoSnapshotFile: File
        get() = File(context.filesDir, "kc_cached_videos_snapshot_v1.json")

    private val audioSnapshotFile: File
        get() = File(context.filesDir, "kc_cached_audios_snapshot_v1.json")

    fun getInitialCachedVideos(): List<MediaItem> {
        cachedVideosSnapshot?.let { return it }
        val loaded = readSnapshotFile(videoSnapshotFile, MediaType.VIDEO)
        cachedVideosSnapshot = loaded
        return loaded
    }

    fun getInitialCachedAudios(): List<MediaItem> {
        cachedAudiosSnapshot?.let { return it }
        val loaded = readSnapshotFile(audioSnapshotFile, MediaType.AUDIO)
        cachedAudiosSnapshot = loaded
        return loaded
    }

    suspend fun warmUpFromRoom() = withContext(Dispatchers.IO) {
        runCatching {
            val roomVideos = mediaDao.getAllVideosOnce()
                .filter { !it.isHidden }
                .sortedByDescending { it.dateAdded }
                .map { it.toDomain() }
                .distinctBy { it.uri }
            if (roomVideos.isNotEmpty() || cachedVideosSnapshot.isNullOrEmpty()) {
                cachedVideosSnapshot = roomVideos
                writeSnapshotFile(videoSnapshotFile, roomVideos)
            }
            val roomAudios = mediaDao.getAllAudiosOnce()
                .filter { !it.isHidden }
                .sortedBy { it.title.lowercase() }
                .map { it.toDomain() }
                .distinctBy { it.uri }
            if (roomAudios.isNotEmpty() || cachedAudiosSnapshot.isNullOrEmpty()) {
                cachedAudiosSnapshot = roomAudios
                writeSnapshotFile(audioSnapshotFile, roomAudios)
            }
        }
    }

    private val repoIoScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )
    private var videoSnapshotJob: kotlinx.coroutines.Job? = null
    private var audioSnapshotJob: kotlinx.coroutines.Job? = null

    private fun scheduleVideoSnapshotWrite(items: List<MediaItem>) {
        videoSnapshotJob?.cancel()
        videoSnapshotJob = repoIoScope.launch {
            kotlinx.coroutines.delay(500L)
            writeSnapshotFile(videoSnapshotFile, items)
        }
    }

    private fun scheduleAudioSnapshotWrite(items: List<MediaItem>) {
        audioSnapshotJob?.cancel()
        audioSnapshotJob = repoIoScope.launch {
            kotlinx.coroutines.delay(500L)
            writeSnapshotFile(audioSnapshotFile, items)
        }
    }

    val allVideos: Flow<List<MediaItem>> = mediaDao.getAllVideos().map { entities ->
        val mapped = entities.map { it.toDomain() }.distinctBy { it.uri }
        cachedVideosSnapshot = mapped
        scheduleVideoSnapshotWrite(mapped)
        mapped
    }

    val allAudios: Flow<List<MediaItem>> = mediaDao.getAllAudios().map { entities ->
        val mapped = entities.map { it.toDomain() }.distinctBy { it.uri }
        cachedAudiosSnapshot = mapped
        scheduleAudioSnapshotWrite(mapped)
        mapped
    }

    val favoriteVideos: Flow<List<MediaItem>> = mediaDao.getFavoriteVideos().map { entities ->
        entities.map { it.toDomain() }.distinctBy { it.uri }
    }

    val favoriteAudios: Flow<List<MediaItem>> = mediaDao.getFavoriteAudios().map { entities ->
        entities.map { it.toDomain() }.distinctBy { it.uri }
    }

    val continueWatchingVideos: Flow<List<MediaItem>> = mediaDao.getContinueWatchingVideos().map { entities ->
        entities.map { it.toDomain() }.distinctBy { it.uri }
    }

    val videoHistory: Flow<List<MediaItem>> = mediaDao.getVideoPlaybackHistory().map { entities ->
        entities.map { it.toDomain() }.distinctBy { it.id }
    }

    val hiddenVideos: Flow<List<MediaItem>> = mediaDao.getHiddenVideos().map { entities ->
        entities.map { it.toDomain() }.distinctBy { it.uri }
    }

    suspend fun getMediaById(id: String): MediaItem? = withContext(Dispatchers.IO) {
        mediaDao.getMediaById(id)?.toDomain()
    }

    suspend fun recordVideoPlayed(media: MediaItem) = withContext(Dispatchers.IO) {
        if (media.isHidden || media.filePath.contains(".kc_private_vault")) return@withContext
        val entity = mediaDao.getMediaById(media.id)
        if (entity?.isHidden == true) return@withContext
        mediaDao.recordHistory(
            PlaybackHistoryEntity(
                mediaId = media.id,
                title = entity?.title ?: media.title,
                lastPositionMs = entity?.lastPositionMs ?: media.lastPositionMs,
                totalDurationMs = (entity?.durationMs ?: media.durationMs).coerceAtLeast(0L),
                lastPlayedTimestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateLastPosition(id: String, positionMs: Long, totalDurationMs: Long) = withContext(Dispatchers.IO) {
        val entity = mediaDao.getMediaById(id)
        if (entity?.isHidden == true) {
            return@withContext
        }
        val isWatched = totalDurationMs > 0 && positionMs >= (totalDurationMs * 0.92f)
        mediaDao.updateLastPosition(id, positionMs, isWatched, System.currentTimeMillis())
        entity?.let {
            mediaDao.recordHistory(
                PlaybackHistoryEntity(
                    mediaId = id,
                    title = it.title,
                    lastPositionMs = positionMs,
                    totalDurationMs = totalDurationMs,
                    lastPlayedTimestamp = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun toggleFavorite(id: String, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        mediaDao.updateFavorite(id, isFavorite)
    }

    suspend fun resetProgress(id: String) = withContext(Dispatchers.IO) {
        mediaDao.resetProgress(id)
    }

    suspend fun hideVideo(id: String) = withContext(Dispatchers.IO) {
        mediaDao.resetProgress(id)
        mediaDao.deleteHistoryForMedia(id)
        val entity = mediaDao.getMediaById(id)
        if (entity == null) {
            mediaDao.updateHidden(id, true)
            return@withContext
        }
        val vaultPrefs = context.getSharedPreferences("kc_private_vault_paths", Context.MODE_PRIVATE)
        val vaultDir = File(context.filesDir, ".kc_private_vault").apply {
            if (!exists()) mkdirs()
            val noMedia = File(this, ".nomedia")
            if (!noMedia.exists()) runCatching { noMedia.createNewFile() }
        }

        val safeEntityId = entity.id.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "media" }
        val safeFileName = entity.fileName.ifBlank { "${safeEntityId}.mp4" }
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .replace("..", "_")
        val vaultFile = File(vaultDir, "vault_${safeEntityId}_$safeFileName")

        var copiedToVault = false
        try {
            val srcFile = if (entity.filePath.isNotBlank()) File(entity.filePath) else null
            if (srcFile != null && srcFile.exists() && srcFile.canRead()) {
                copiedToVault = com.kclab.kcplayer.util.VideoLockManager.encryptFileToFile(context, srcFile, vaultFile)
            } else {
                context.contentResolver.openInputStream(Uri.parse(entity.uri))?.use { input ->
                    copiedToVault = com.kclab.kcplayer.util.VideoLockManager.encryptStreamToFile(context, input, vaultFile)
                }
            }
        } catch (_: Exception) {}

        // Resolve original file path from MediaStore if entity.filePath is blank
        var resolvedOrigPath = entity.filePath
        if (resolvedOrigPath.isBlank() && entity.uri.startsWith("content://")) {
            try {
                context.contentResolver.query(
                    Uri.parse(entity.uri),
                    arrayOf(MediaStore.MediaColumns.DATA),
                    null,
                    null,
                    null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                        if (idx != -1) {
                            resolvedOrigPath = c.getString(idx) ?: ""
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        if (copiedToVault) {
            // Save original location & folder so it can be restored back to its original folder later
            vaultPrefs.edit()
                .putString("orig_path_$id", resolvedOrigPath)
                .putString("orig_folder_$id", entity.folderName)
                .putString("orig_uri_$id", entity.uri)
                .putString("vault_path_$id", vaultFile.absolutePath)
                .apply()

            // Remove from device Gallery / MediaStore so it disappears from external Gallery apps
            try {
                if (entity.uri.startsWith("content://")) {
                    context.contentResolver.delete(Uri.parse(entity.uri), null, null)
                }
            } catch (_: Exception) {}
            try {
                if (resolvedOrigPath.isNotBlank()) {
                    val origFile = File(resolvedOrigPath)
                    if (origFile.exists()) {
                        origFile.delete()
                    }
                    android.media.MediaScannerConnection.scanFile(
                        context,
                        arrayOf(resolvedOrigPath),
                        null,
                        null
                    )
                }
            } catch (_: Exception) {}

            val newUri = Uri.fromFile(vaultFile).toString()
            mediaDao.updateHiddenAndPath(id, true, newUri, vaultFile.absolutePath)
        } else {
            mediaDao.updateHidden(id, true)
        }
    }

    suspend fun unhideVideo(id: String) = withContext(Dispatchers.IO) {
        val entity = mediaDao.getMediaById(id)
        val vaultPrefs = context.getSharedPreferences("kc_private_vault_paths", Context.MODE_PRIVATE)
        val origPath = vaultPrefs.getString("orig_path_$id", null)
        val origFolder = vaultPrefs.getString("orig_folder_$id", entity?.folderName)
        val origUri = vaultPrefs.getString("orig_uri_$id", null)
        val vaultPath = vaultPrefs.getString("vault_path_$id", entity?.filePath)

        val vaultFile = if (!vaultPath.isNullOrBlank()) File(vaultPath) else null
        if (entity != null && vaultFile != null && vaultFile.exists()) {
            val fallbackFolderDir = com.kclab.kcplayer.util.KCStorageManager.getFeatureDir(
                context,
                com.kclab.kcplayer.util.KCStorageFeature.RESTORED
            )

            val safeRestoreName = entity.fileName.ifBlank { "${entity.title}.mp4" }
                .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                .replace("..", "_")
                .trim('.', ' ')
                .ifBlank { "restored_video.mp4" }

            val targetFile = if (!origPath.isNullOrBlank()) {
                val orig = File(origPath)
                val parent = orig.parentFile
                if (parent != null && (parent.exists() || runCatching { parent.mkdirs() }.getOrDefault(false))) {
                    orig
                } else {
                    File(fallbackFolderDir, safeRestoreName)
                }
            } else {
                File(fallbackFolderDir, safeRestoreName)
            }

            val restoredFile = try {
                val ok = com.kclab.kcplayer.util.VideoLockManager.decryptFileToFile(context, vaultFile, targetFile)
                if (ok) targetFile else null
            } catch (_: Exception) {
                null
            } ?: try {
                val fallback = File(fallbackFolderDir, safeRestoreName)
                val ok = com.kclab.kcplayer.util.VideoLockManager.decryptFileToFile(context, vaultFile, fallback)
                if (ok) fallback else null
            } catch (_: Exception) {
                null
            }

            if (restoredFile != null && restoredFile.exists()) {
                runCatching { vaultFile.delete() }
                vaultPrefs.edit()
                    .remove("orig_path_$id")
                    .remove("orig_folder_$id")
                    .remove("orig_uri_$id")
                    .remove("vault_path_$id")
                    .apply()

                val restoredUri = Uri.fromFile(restoredFile).toString()
                val restoredFolderName = origFolder?.takeIf { it.isNotBlank() }
                    ?: restoredFile.parentFile?.name
                    ?: entity.folderName
                mediaDao.deleteDuplicatesByFilePath(restoredFile.absolutePath, id)
                mediaDao.insertAll(
                    listOf(
                        entity.copy(
                            isHidden = false,
                            uri = restoredUri,
                            filePath = restoredFile.absolutePath,
                            folderName = restoredFolderName
                        )
                    )
                )

                // Notify Android MediaScanner so the video immediately reappears in the device Gallery
                try {
                    android.media.MediaScannerConnection.scanFile(
                        context,
                        arrayOf(restoredFile.absolutePath),
                        arrayOf(entity.mimeType.ifBlank { "video/mp4" })
                    ) { scannedPath, scannedUri ->
                        if (scannedUri != null && !scannedPath.isNullOrBlank()) {
                            val newMediaId = scannedUri.lastPathSegment?.toLongOrNull()?.let { "local_video_$it" }
                            if (newMediaId != null && newMediaId != id) {
                                repoIoScope.launch {
                                    runCatching {
                                        mediaDao.deleteMedia(id)
                                        mediaDao.deleteDuplicatesByFilePath(scannedPath, newMediaId)
                                        mediaDao.insertAll(
                                            listOf(
                                                entity.copy(
                                                    id = newMediaId,
                                                    isHidden = false,
                                                    uri = scannedUri.toString(),
                                                    filePath = scannedPath,
                                                    folderName = restoredFolderName
                                                )
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {}
                return@withContext
            }
        }

        if (!origUri.isNullOrBlank() && !origPath.isNullOrBlank()) {
            mediaDao.deleteDuplicatesByFilePath(origPath, id)
            mediaDao.updateHiddenAndPath(id, false, origUri, origPath)
        } else {
            mediaDao.updateHidden(id, false)
        }
    }

    private fun resolveMediaStoreContentUri(item: MediaItem): Uri? {
        val parsed = runCatching { Uri.parse(item.uri) }.getOrNull()
        if (parsed != null && parsed.scheme == "content") return parsed
        val numericId = item.id.removePrefix("local_video_").removePrefix("local_audio_").toLongOrNull()
        if (numericId != null) {
            val base = if (item.mediaType == MediaType.AUDIO) {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
            return ContentUris.withAppendedId(base, numericId)
        }
        if (item.filePath.isNotBlank()) {
            val base = if (item.mediaType == MediaType.AUDIO) {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
            runCatching {
                context.contentResolver.query(
                    base,
                    arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.DATA} = ?",
                    arrayOf(item.filePath),
                    null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val id = c.getLong(0)
                        return ContentUris.withAppendedId(base, id)
                    }
                }
            }
        }
        return null
    }

    suspend fun deleteBatchMediaSystemLevel(items: List<MediaItem>): BatchDeleteMediaResult = withContext(Dispatchers.IO) {
        val deletedIds = mutableListOf<String>()
        val pendingItems = mutableListOf<MediaItem>()
        val pendingUris = mutableListOf<Uri>()
        var fallbackIntentSender: IntentSender? = null
        var needsBroadStorage = false

        for (item in items) {
            runCatching {
                if (com.kclab.kcplayer.util.VideoLockManager.isVideoLocked(context, item.id, item.filePath)) {
                    com.kclab.kcplayer.util.VideoLockManager.unlockVideo(context, item)
                }
            }

            val contentUri = resolveMediaStoreContentUri(item)
            var deletedPhysically = false

            if (item.filePath.isNotBlank()) {
                val file = File(item.filePath)
                if (file.exists()) {
                    deletedPhysically = runCatching { file.delete() }.getOrDefault(false)
                    if (deletedPhysically) {
                        runCatching {
                            MediaScannerConnection.scanFile(context, arrayOf(item.filePath), null, null)
                        }
                    }
                } else {
                    deletedPhysically = true
                }
            }

            var deletedViaResolver = false
            var requiredApprovalForThisItem = false
            if (contentUri != null) {
                try {
                    val rows = context.contentResolver.delete(contentUri, null, null)
                    if (rows > 0) {
                        deletedViaResolver = true
                    }
                } catch (sec: SecurityException) {
                    if (!deletedPhysically) {
                        requiredApprovalForThisItem = true
                        pendingItems.add(item)
                        pendingUris.add(contentUri)
                        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q &&
                            sec is android.app.RecoverableSecurityException &&
                            fallbackIntentSender == null
                        ) {
                            fallbackIntentSender = sec.userAction.actionIntent.intentSender
                        }
                    }
                } catch (_: Exception) {}
            }

            if (deletedPhysically || deletedViaResolver) {
                mediaDao.deleteMedia(item.id)
                deletedIds.add(item.id)
            } else if (!requiredApprovalForThisItem) {
                if (contentUri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    pendingItems.add(item)
                    pendingUris.add(contentUri)
                } else {
                    needsBroadStorage = true
                }
            }
        }

        val batchSender = if (pendingUris.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                MediaStore.createDeleteRequest(context.contentResolver, pendingUris).intentSender
            }.getOrNull() ?: fallbackIntentSender
        } else {
            fallbackIntentSender
        }

        BatchDeleteMediaResult(
            deletedIds = deletedIds,
            pendingApprovalItems = pendingItems,
            intentSender = batchSender,
            needsBroadStorageAccess = needsBroadStorage && batchSender == null
        )
    }

    suspend fun deleteMediaSystemLevel(item: MediaItem): DeleteMediaResult = withContext(Dispatchers.IO) {
        val batch = deleteBatchMediaSystemLevel(listOf(item))
        when {
            batch.deletedIds.contains(item.id) -> DeleteMediaResult.Deleted
            batch.intentSender != null -> DeleteMediaResult.NeedsUserApproval(batch.intentSender)
            else -> DeleteMediaResult.Failed
        }
    }

    suspend fun removeMediaRecordOnly(mediaId: String) = withContext(Dispatchers.IO) {
        mediaDao.deleteMedia(mediaId)
    }

    suspend fun deleteVideo(item: MediaItem): Boolean = withContext(Dispatchers.IO) {
        deleteMediaSystemLevel(item) is DeleteMediaResult.Deleted
    }

    suspend fun setCustomArtwork(mediaId: String, customUri: String) = withContext(Dispatchers.IO) {
        context.getSharedPreferences("kc_custom_artwork", Context.MODE_PRIVATE)
            .edit().putString("art_$mediaId", customUri).apply()
        mediaDao.updateArtwork(mediaId, customUri)
    }

    suspend fun removeCustomArtwork(mediaId: String) = withContext(Dispatchers.IO) {
        context.getSharedPreferences("kc_custom_artwork", Context.MODE_PRIVATE)
            .edit().remove("art_$mediaId").apply()
        mediaDao.updateArtwork(mediaId, "")
    }

    suspend fun restoreEmbeddedArtwork(mediaId: String, originalArtworkUri: String) = withContext(Dispatchers.IO) {
        context.getSharedPreferences("kc_custom_artwork", Context.MODE_PRIVATE)
            .edit().remove("art_$mediaId").apply()
        mediaDao.updateArtwork(mediaId, originalArtworkUri)
    }

    suspend fun updateMediaTags(mediaId: String, title: String, artist: String, album: String) = withContext(Dispatchers.IO) {
        context.getSharedPreferences("kc_custom_tags", Context.MODE_PRIVATE).edit()
            .putString("title_$mediaId", title)
            .putString("artist_$mediaId", artist)
            .putString("album_$mediaId", album)
            .apply()
        mediaDao.updateMediaTags(mediaId, title, artist, album)
    }

    suspend fun renameMedia(mediaId: String, newTitle: String) = withContext(Dispatchers.IO) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return@withContext
        val sanitizedName = trimmed.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        val entity = mediaDao.getMediaById(mediaId)

        context.getSharedPreferences("kc_custom_tags", Context.MODE_PRIVATE).edit()
            .putString("title_$mediaId", trimmed)
            .apply()
        mediaDao.renameMedia(mediaId, trimmed)

        if (entity != null && sanitizedName.isNotEmpty()) {
            val oldFile = if (entity.filePath.isNotBlank()) File(entity.filePath) else null
            val ext = oldFile?.extension?.takeIf { it.isNotBlank() }
                ?: entity.fileName.substringAfterLast(".", "").takeIf { it.isNotBlank() }
                ?: if (entity.mediaType == MediaType.AUDIO.name) "mp3" else "mp4"
            val newDisplayName = "$sanitizedName.$ext"

            var newPath = entity.filePath
            val parentDir = oldFile?.parentFile
            if (oldFile != null && oldFile.exists() && parentDir != null) {
                val targetFile = File(parentDir, newDisplayName)
                if (targetFile.absolutePath != oldFile.absolutePath && !targetFile.exists()) {
                    val renamedOnDisk = runCatching { oldFile.renameTo(targetFile) }.getOrDefault(false)
                    if (renamedOnDisk) {
                        newPath = targetFile.absolutePath
                        runCatching {
                            MediaScannerConnection.scanFile(
                                context,
                                arrayOf(oldFile.absolutePath, targetFile.absolutePath),
                                null,
                                null
                            )
                        }
                        mediaDao.insertAll(
                            listOf(
                                entity.copy(
                                    title = trimmed,
                                    fileName = newDisplayName,
                                    filePath = newPath
                                )
                            )
                        )
                    }
                }
            }

            if (entity.uri.startsWith("content://")) {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, newDisplayName)
                        put(MediaStore.MediaColumns.TITLE, trimmed)
                    }
                    context.contentResolver.update(Uri.parse(entity.uri), values, null, null)
                }
            }
        }
    }

    suspend fun clearAllHistoryAndProgress() = withContext(Dispatchers.IO) {
        mediaDao.clearHistory()
        mediaDao.resetAllProgress()
    }

    suspend fun scanDeviceVideos(): Int = withContext(Dispatchers.IO) {
        val contentResolver: ContentResolver = context.contentResolver
        val discoveredItems = mutableListOf<MediaItemEntity>()
        val validIds = mutableListOf<String>()

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.DATA)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.DATE_MODIFIED)
            add(MediaStore.Video.Media.MIME_TYPE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.BUCKET_ID)
                add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                add(MediaStore.Video.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val supportedExtensions = setOf(
            "mp4", "mkv", "avi", "mov", "webm", "3gp", "flv", "ts", "m2ts", "mts", "m4v",
            "mpeg", "mpg", "ogv", "ogg", "wmv", "vob", "divx", "xvid", "rm", "rmvb",
            "asf", "f4v", "dv", "mxf", "h264", "h265", "hevc", "av1", "vp9", "vp8"
        )

        try {
            contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val dateAddedCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                val dateModifiedCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
                val bucketIdCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
                } else -1
                val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                } else -1
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else -1

                val existingVideos = mediaDao.getAllVideosOnce()
                val existingById = existingVideos.associateBy { it.id }
                val existingByPath = existingVideos.filter { it.filePath.isNotBlank() }.associateBy { it.filePath }
                val artPrefs = context.getSharedPreferences("kc_custom_artwork", Context.MODE_PRIVATE)
                val tagPrefs = context.getSharedPreferences("kc_custom_tags", Context.MODE_PRIVATE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val rawName = cursor.getString(nameCol) ?: "Video_$id"
                    val path = if (dataCol != -1) cursor.getString(dataCol) ?: "" else ""
                    val relPath = if (relPathCol != -1) cursor.getString(relPathCol) ?: "" else ""
                    val bucketId = if (bucketIdCol != -1) cursor.getString(bucketIdCol)?.trim() ?: "" else ""
                    val rawBucket = if (bucketCol != -1) cursor.getString(bucketCol)?.trim() ?: "" else ""
                    val duration = if (durationCol != -1) cursor.getLong(durationCol) else 0L
                    val size = if (sizeCol != -1) cursor.getLong(sizeCol) else 0L
                    val width = if (widthCol != -1) cursor.getInt(widthCol) else 0
                    val height = if (heightCol != -1) cursor.getInt(heightCol) else 0
                    val dateAdded = if (dateAddedCol != -1) cursor.getLong(dateAddedCol) * 1000L else System.currentTimeMillis()
                    val dateModified = if (dateModifiedCol != -1) cursor.getLong(dateModifiedCol) * 1000L else System.currentTimeMillis()
                    val mime = if (mimeCol != -1) cursor.getString(mimeCol) ?: "video/mp4" else "video/mp4"

                    // Strictly isolate WhatsApp .Statuses from device video folders
                    if (path.contains("/.Statuses", ignoreCase = true) ||
                        path.contains("\\.Statuses", ignoreCase = true) ||
                        relPath.contains(".Statuses", ignoreCase = true) ||
                        rawBucket.equals(".Statuses", ignoreCase = true)
                    ) {
                        continue
                    }

                    if (isIncompleteOrTempMediaFile(rawName, path, size)) {
                        continue
                    }

                    val ext = rawName.substringAfterLast(".", "").lowercase()
                    if (ext.isNotEmpty() && !supportedExtensions.contains(ext) && !mime.startsWith("video/")) {
                        continue
                    }

                    val pathFolder = path.takeIf { it.isNotBlank() }?.let { File(it).parentFile?.name?.trim() }.orEmpty()
                    val relFolder = relPath.trimEnd('/', '\\')
                        .substringAfterLast('/', "")
                        .substringAfterLast('\\', "")
                        .trim()
                    val folderName = when {
                        rawBucket.isNotBlank() && !rawBucket.equals("0", ignoreCase = true) -> rawBucket
                        pathFolder.isNotBlank() && !pathFolder.equals("0", ignoreCase = true) -> pathFolder
                        relFolder.isNotBlank() && !relFolder.equals("0", ignoreCase = true) -> relFolder
                        bucketId.isNotBlank() -> "Folder_$bucketId"
                        else -> "Internal Storage"
                    }

                    val resolution = if (width > 0 && height > 0) {
                        "${width}x${height}"
                    } else {
                        "HD"
                    }

                    val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id).toString()
                    val mediaId = "local_video_$id"
                    validIds.add(mediaId)

                    val existing = existingById[mediaId]
                        ?: (if (path.isNotBlank()) existingByPath[path] else null)
                    if (existing != null && existing.id != mediaId && path.isNotBlank()) {
                        mediaDao.deleteDuplicatesByFilePath(path, mediaId)
                    }
                    val customVideoArt = artPrefs.getString("art_$mediaId", null)
                        ?: path.takeIf { it.isNotBlank() }?.let { artPrefs.getString("path_art_$it", null) }
                    val finalVideoArtwork = if (!customVideoArt.isNullOrBlank()) customVideoArt else (existing?.artworkUri ?: "")
                    val customVideoTitle = tagPrefs.getString("title_$mediaId", null)

                    discoveredItems.add(
                        MediaItemEntity(
                            id = mediaId,
                            title = if (!customVideoTitle.isNullOrBlank()) customVideoTitle else rawName.substringBeforeLast("."),
                            fileName = rawName,
                            filePath = path,
                            folderName = folderName,
                            uri = contentUri,
                            mediaType = MediaType.VIDEO.name,
                            durationMs = duration,
                            sizeBytes = size,
                            dateAdded = dateAdded,
                            dateModified = dateModified,
                            resolution = resolution,
                            format = if (ext.isNotBlank()) ext.uppercase() else "MP4",
                            mimeType = mime,
                            lastPositionMs = existing?.lastPositionMs ?: 0L,
                            isFavorite = existing?.isFavorite ?: false,
                            isWatched = existing?.isWatched ?: false,
                            isHidden = if (existing?.id == mediaId) existing.isHidden else false,
                            artist = "",
                            album = "",
                            artworkUri = finalVideoArtwork
                        )
                    )
                }
            }
        } catch (_: Exception) {}

        val existingVideosAfterMediaStore = runCatching { mediaDao.getAllVideosOnce() }.getOrDefault(emptyList())
        val existingByPathAll = existingVideosAfterMediaStore.filter { it.filePath.isNotBlank() }.associateBy { it.filePath }
        val discoveredPaths = discoveredItems.mapNotNull { it.filePath.takeIf { p -> p.isNotBlank() } }.toMutableSet()

        // Supplementary direct filesystem scan when MANAGE_EXTERNAL_STORAGE (Environment.isExternalStorageManager()) is active
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || android.os.Environment.isExternalStorageManager()) {
            runCatching {
                val rootDir = android.os.Environment.getExternalStorageDirectory()
                if (rootDir != null && rootDir.exists() && rootDir.canRead()) {
                    val artPrefs = context.getSharedPreferences("kc_custom_artwork", Context.MODE_PRIVATE)
                    val tagPrefs = context.getSharedPreferences("kc_custom_tags", Context.MODE_PRIVATE)
                    scanFilesystemVideosNonBlocking(
                        rootDir = rootDir,
                        supportedExtensions = supportedExtensions,
                        alreadyDiscoveredPaths = discoveredPaths,
                        existingByPath = existingByPathAll,
                        artPrefs = artPrefs,
                        tagPrefs = tagPrefs,
                        outItems = discoveredItems
                    )
                }
            }
        }

        // Zero-extract ZIP archive media scan (lists videos directly inside .zip files as folders & playable items)
        runCatching {
            val existingByIdAll = existingVideosAfterMediaStore.associateBy { it.id }
            val zipVideos = com.kclab.kcplayer.player.ZipMediaStreamServer.scanZipArchivesForMedia(
                context = context,
                targetMediaType = MediaType.VIDEO,
                supportedExtensions = supportedExtensions,
                existingById = existingByIdAll
            )
            discoveredItems.addAll(zipVideos)
        }

        // Non-destructive atomic merge: keep existing items visible, update/insert discovered items,
        // and prune physically deleted local files in ONE single Room transaction (1 UI emission).
        val uniqueDiscovered = discoveredItems.distinctBy { it.uri.ifBlank { it.id.ifBlank { it.filePath } } }
        val discoveredIds = uniqueDiscovered.map { it.id }.toSet()
        val idsToPrune = buildList {
            for (oldItem in existingVideosAfterMediaStore) {
                if (!oldItem.isHidden && oldItem.id !in discoveredIds && oldItem.filePath.isNotBlank()) {
                    val backingFile = if (com.kclab.kcplayer.player.ZipMediaStreamServer.isZipMediaUri(oldItem.uri)) {
                        com.kclab.kcplayer.player.ZipMediaStreamServer.extractZipFilePath(oldItem.uri)?.let { File(it) }
                    } else {
                        File(oldItem.filePath)
                    }
                    if (backingFile == null || !backingFile.exists()) {
                        add(oldItem.id)
                    }
                }
            }
        }
        mediaDao.syncScannedVideos(uniqueDiscovered, idsToPrune)
        return@withContext uniqueDiscovered.size
    }


    suspend fun scanDeviceAudios(): Int = withContext(Dispatchers.IO) {
        val contentResolver: ContentResolver = context.contentResolver
        val discoveredItems = mutableListOf<MediaItemEntity>()

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.MIME_TYPE
        )

        val supportedAudioExtensions = setOf(
            "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma", "oga", "ac3", "eac3", "dts", "dtshd", "alac", "amr", "ape", "wv"
        )

        try {
            contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Audio.Media.TITLE} ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val dateAddedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val dateModifiedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)

                val existingAudiosById = mediaDao.getAllAudiosOnce().associateBy { it.id }
                val audioArtPrefs = context.getSharedPreferences("kc_custom_artwork", Context.MODE_PRIVATE)
                val audioTagPrefs = context.getSharedPreferences("kc_custom_tags", Context.MODE_PRIVATE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val rawName = cursor.getString(nameCol) ?: "Audio_$id"
                    val title = if (titleCol != -1) cursor.getString(titleCol) ?: rawName.substringBeforeLast(".") else rawName.substringBeforeLast(".")
                    val rawArtist = if (artistCol != -1) cursor.getString(artistCol) else null
                    val artist = if (rawArtist.isNullOrBlank() || rawArtist.equals("<unknown>", ignoreCase = true)) "Unknown Artist" else rawArtist
                    val rawAlbum = if (albumCol != -1) cursor.getString(albumCol) else null
                    val album = if (rawAlbum.isNullOrBlank() || rawAlbum.equals("<unknown>", ignoreCase = true)) "Unknown Album" else rawAlbum
                    val albumId = if (albumIdCol != -1) cursor.getLong(albumIdCol) else -1L
                    val path = if (dataCol != -1) cursor.getString(dataCol) ?: "" else ""
                    val duration = if (durationCol != -1) cursor.getLong(durationCol) else 0L
                    val size = if (sizeCol != -1) cursor.getLong(sizeCol) else 0L
                    val dateAdded = if (dateAddedCol != -1) cursor.getLong(dateAddedCol) * 1000L else System.currentTimeMillis()
                    val dateModified = if (dateModifiedCol != -1) cursor.getLong(dateModifiedCol) * 1000L else System.currentTimeMillis()
                    val mime = if (mimeCol != -1) cursor.getString(mimeCol) ?: "audio/mpeg" else "audio/mpeg"

                    if (isIncompleteOrTempMediaFile(rawName, path, size)) {
                        continue
                    }

                    val ext = rawName.substringAfterLast(".", "").lowercase()
                    if (ext.isNotEmpty() && !supportedAudioExtensions.contains(ext) && !mime.startsWith("audio/")) {
                        continue
                    }

                    // Exclude notification chimes or sound effects under 4 seconds
                    if (duration in 1..3999L) {
                        continue
                    }

                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString()
                    val artworkUri = if (albumId > 0) {
                        ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId).toString()
                    } else {
                        ""
                    }

                    val mediaId = "local_audio_$id"
                    val existing = existingAudiosById[mediaId]

                    val customArt = audioArtPrefs.getString("art_$mediaId", null)
                        ?: path.takeIf { it.isNotBlank() }?.let { audioArtPrefs.getString("path_art_$it", null) }
                    val finalArtworkUri = if (!customArt.isNullOrBlank()) customArt else (existing?.artworkUri?.takeIf { it.isNotBlank() } ?: artworkUri)

                    val customTitle = audioTagPrefs.getString("title_$mediaId", null)
                    val customArtist = audioTagPrefs.getString("artist_$mediaId", null)
                    val customAlbum = audioTagPrefs.getString("album_$mediaId", null)

                    var folderName = "Music"
                    if (path.isNotBlank()) {
                        val file = File(path)
                        folderName = file.parentFile?.name ?: "Music"
                    }

                    val defaultTitle = if (title.isNotBlank()) title else rawName.substringBeforeLast(".")
                    discoveredItems.add(
                        MediaItemEntity(
                            id = mediaId,
                            title = if (!customTitle.isNullOrBlank()) customTitle else defaultTitle,
                            fileName = rawName,
                            filePath = path,
                            folderName = folderName,
                            uri = contentUri,
                            mediaType = MediaType.AUDIO.name,
                            durationMs = duration,
                            sizeBytes = size,
                            dateAdded = dateAdded,
                            dateModified = dateModified,
                            resolution = "Audio",
                            format = if (ext.isNotBlank()) ext.uppercase() else "MP3",
                            mimeType = mime,
                            lastPositionMs = existing?.lastPositionMs ?: 0L,
                            isFavorite = existing?.isFavorite ?: false,
                            isWatched = existing?.isWatched ?: false,
                            isHidden = existing?.isHidden ?: false,
                            artist = if (!customArtist.isNullOrBlank()) customArtist else artist,
                            album = if (!customAlbum.isNullOrBlank()) customAlbum else album,
                            artworkUri = finalArtworkUri
                        )
                    )
                }
            }
        } catch (_: Exception) {}

        // Zero-extract ZIP archive audio scan
        runCatching {
            val existingAudioByIdAll = runCatching { mediaDao.getAllAudiosOnce() }.getOrDefault(emptyList()).associateBy { it.id }
            val zipAudios = com.kclab.kcplayer.player.ZipMediaStreamServer.scanZipArchivesForMedia(
                context = context,
                targetMediaType = MediaType.AUDIO,
                supportedExtensions = supportedAudioExtensions,
                existingById = existingAudioByIdAll
            )
            discoveredItems.addAll(zipAudios)
        }

        if (discoveredItems.isNotEmpty()) {
            mediaDao.insertAll(discoveredItems.distinctBy { it.uri.ifBlank { it.id } })
        }
        discoveredItems.size
    }

    private fun isIncompleteOrTempMediaFile(rawName: String, path: String, size: Long): Boolean {
        val lowerName = rawName.trim().lowercase()
        val lowerPath = path.trim().lowercase()
        val showHidden = context.getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
            .getBoolean("show_hidden_files", false)
        if (!showHidden && (lowerName.startsWith(".") || lowerName.startsWith(".kc_"))) return true
        if (lowerName.startsWith(".kc_")) return true
        if (lowerName.endsWith(".meta") || lowerPath.endsWith(".meta")) return true
        if (lowerPath.contains("/kc_dl_work/") || lowerPath.contains("\\kc_dl_work\\")) return true
        val effectiveSize = when {
            size > 0L -> size
            path.isNotBlank() -> runCatching { File(path).length() }.getOrDefault(0L)
            else -> 0L
        }
        if (effectiveSize <= 0L) return true
        val partialExts = listOf(".part", ".kcpart", ".tmp", ".crdownload", ".partial", ".download")
        if (partialExts.any { lowerName.endsWith(it) || lowerPath.endsWith(it) }) {
            // Allow half-downloaded video/audio files (>= 32 KB) so users can play them directly
            return effectiveSize < 32 * 1024L
        }
        return false
    }

    suspend fun scanAllLocalMedia(): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val videoCount = scanDeviceVideos()
        val audioCount = scanDeviceAudios()
        Pair(videoCount, audioCount)
    }

    suspend fun importFromUri(uri: Uri, explicitMimeType: String? = null): MediaItem = withContext(Dispatchers.IO) {
        try {
            if (uri.scheme.equals("content", ignoreCase = true)) {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        } catch (_: Exception) {}

        var displayName = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringBefore('?')
            ?.takeIf { it.isNotBlank() }
            ?: "External Media"
        var sizeBytes = 0L

        if (uri.scheme.equals("content", ignoreCase = true)) {
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx != -1) {
                            cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                        }
                        if (sizeIdx != -1 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                        }
                    }
                }
            } catch (_: Exception) {}
        } else if (uri.scheme.equals("file", ignoreCase = true)) {
            val f = uri.path?.let { File(it) }
            if (f != null && f.exists()) {
                displayName = f.name.ifBlank { displayName }
                sizeBytes = f.length().coerceAtLeast(0L)
            }
        }

        val resolvedMime = explicitMimeType?.takeIf { it.isNotBlank() && it != "*/*" }
            ?: runCatching { context.contentResolver.getType(uri) }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: ""
        val extLower = displayName.substringAfterLast(".", "").lowercase()
        val audioExts = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma", "oga", "amr", "alac", "ape", "ac3", "eac3", "dts", "mid", "midi")
        val isAudio = resolvedMime.startsWith("audio/", ignoreCase = true) ||
            (!resolvedMime.startsWith("video/", ignoreCase = true) && extLower in audioExts)

        val finalExt = extLower.ifBlank { if (isAudio) "mp3" else "mp4" }.uppercase()
        val finalMime = resolvedMime.ifBlank { if (isAudio) "audio/*" else "video/*" }
        val cleanTitle = displayName.substringBeforeLast(".").ifBlank { displayName }
        val existingByUri = runCatching { mediaDao.getMediaByUri(uri.toString()) }.getOrNull()
        if (existingByUri != null) {
            return@withContext existingByUri.toDomain()
        }

        val id = "external_${UUID.randomUUID()}"
        val item = MediaItem(
            id = id,
            title = cleanTitle,
            fileName = displayName,
            filePath = if (uri.scheme.equals("file", ignoreCase = true)) uri.path.orEmpty() else "",
            folderName = if (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) "Network Stream" else "External",
            uri = uri.toString(),
            mediaType = if (isAudio) MediaType.AUDIO else MediaType.VIDEO,
            durationMs = 0L,
            sizeBytes = sizeBytes,
            dateAdded = System.currentTimeMillis(),
            dateModified = System.currentTimeMillis(),
            resolution = if (isAudio) "Audio" else "HD",
            format = finalExt,
            mimeType = finalMime,
            artist = if (isAudio) "External Audio" else ""
        )
        item
    }

    suspend fun findSidecarSubtitle(videoPath: String): String? = withContext(Dispatchers.IO) {
        if (videoPath.isBlank()) return@withContext null
        try {
            val videoFile = File(videoPath)
            val parent = videoFile.parentFile ?: return@withContext null
            val baseName = videoFile.nameWithoutExtension

            val possibleExtensions = listOf("srt", "vtt", "ass", "ssa", "sub")
            for (ext in possibleExtensions) {
                val subFile = File(parent, "$baseName.$ext")
                if (subFile.exists() && subFile.canRead()) {
                    return@withContext Uri.fromFile(subFile).toString()
                }
            }
        } catch (_: Exception) {}
        null
    }
    private fun scanFilesystemVideosNonBlocking(
        rootDir: File,
        supportedExtensions: Set<String>,
        alreadyDiscoveredPaths: MutableSet<String>,
        existingByPath: Map<String, MediaItemEntity>,
        artPrefs: android.content.SharedPreferences,
        tagPrefs: android.content.SharedPreferences,
        outItems: MutableList<MediaItemEntity>
    ) {
        val includeHidden = context.getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
            .getBoolean("show_hidden_files", false)
        val ignoredDirNames = setOf(
            "android", ".statuses", "statuses", ".thumbnails", ".trash", ".kc_private_vault", "kc_dl_work"
        )
        val partialSuffixes = listOf(".part", ".kcpart", ".tmp", ".crdownload", ".partial", ".download")
        val queue = ArrayDeque<Pair<File, Int>>()
        queue.add(rootDir to 0)
        var visitedDirs = 0
        while (queue.isNotEmpty() && visitedDirs < 450) {
            val (dir, depth) = queue.removeFirst()
            visitedDirs++
            val children = dir.listFiles() ?: continue
            for (child in children) {
                val name = child.name
                if (!includeHidden && name.startsWith(".")) continue
                if (name.startsWith(".kc_")) continue
                if (child.isDirectory) {
                    if (depth < 4 && name.lowercase() !in ignoredDirNames) {
                        queue.addLast(child to (depth + 1))
                    }
                } else if (child.isFile) {
                    val absPath = child.absolutePath
                    if (absPath in alreadyDiscoveredPaths) continue
                    val lowerName = name.lowercase()
                    val strippedName = partialSuffixes.firstOrNull { lowerName.endsWith(it) }
                        ?.let { lowerName.removeSuffix(it) } ?: lowerName
                    val ext = strippedName.substringAfterLast('.', "").lowercase()
                    if (ext !in supportedExtensions) continue
                    val len = child.length()
                    if (isIncompleteOrTempMediaFile(name, absPath, len)) continue
                    alreadyDiscoveredPaths.add(absPath)

                    val existing = existingByPath[absPath]
                    val mediaId = existing?.id ?: "local_file_${absPath.hashCode().toUInt().toString(16)}"
                    val uriStr = existing?.uri?.takeIf { it.isNotBlank() } ?: Uri.fromFile(child).toString()
                    val folderName = child.parentFile?.name?.takeIf { it.isNotBlank() && it != "0" } ?: "Internal Storage"
                    val lastMod = child.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
                    val customArt = artPrefs.getString("art_$mediaId", null)
                        ?: artPrefs.getString("path_art_$absPath", null)
                    val finalArtwork = if (!customArt.isNullOrBlank()) customArt else (existing?.artworkUri ?: "")
                    val customTitle = tagPrefs.getString("title_$mediaId", null)

                    outItems.add(
                        MediaItemEntity(
                            id = mediaId,
                            title = if (!customTitle.isNullOrBlank()) customTitle else name.substringBeforeLast("."),
                            fileName = name,
                            filePath = absPath,
                            folderName = folderName,
                            uri = uriStr,
                            mediaType = MediaType.VIDEO.name,
                            durationMs = existing?.durationMs ?: 0L,
                            sizeBytes = len,
                            dateAdded = existing?.dateAdded ?: lastMod,
                            dateModified = lastMod,
                            resolution = existing?.resolution?.ifBlank { "HD" } ?: "HD",
                            format = ext.uppercase(),
                            mimeType = "video/$ext",
                            lastPositionMs = existing?.lastPositionMs ?: 0L,
                            isFavorite = existing?.isFavorite ?: false,
                            isWatched = existing?.isWatched ?: false,
                            isHidden = existing?.isHidden ?: false,
                            artist = "",
                            album = "",
                            artworkUri = finalArtwork
                        )
                    )
                }
            }
        }
    }

    private fun writeSnapshotFile(targetFile: File, items: List<MediaItem>) {
        runCatching {
            val arr = org.json.JSONArray()
            for (item in items) {
                val obj = org.json.JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("fileName", item.fileName)
                    put("filePath", item.filePath)
                    put("folderName", item.folderName)
                    put("uri", item.uri.ifBlank { "kcmedia://${item.id}" })
                    put("mediaType", item.mediaType.name)
                    put("durationMs", item.durationMs)
                    put("sizeBytes", item.sizeBytes)
                    put("dateAdded", item.dateAdded)
                    put("dateModified", item.dateModified)
                    put("resolution", item.resolution)
                    put("format", item.format)
                    put("mimeType", item.mimeType)
                    put("lastPositionMs", item.lastPositionMs)
                    put("isFavorite", item.isFavorite)
                    put("isWatched", item.isWatched)
                    put("isHidden", item.isHidden)
                    put("artist", item.artist)
                    put("album", item.album)
                    put("artworkUri", item.artworkUri)
                }
                arr.put(obj)
            }
            val tmpFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
            tmpFile.writeText(arr.toString(), Charsets.UTF_8)
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }
        }
    }

    private fun readSnapshotFile(sourceFile: File, defaultType: MediaType): List<MediaItem> {
        if (!sourceFile.exists() || sourceFile.length() <= 2L) return emptyList()
        return runCatching {
            val raw = sourceFile.readText(Charsets.UTF_8)
            val arr = org.json.JSONArray(raw)
            val list = ArrayList<MediaItem>(arr.length())
            val seenUris = HashSet<String>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "")
                if (id.isBlank()) continue
                val uri = obj.optString("uri", "").ifBlank { "kcmedia://$id" }
                if (!seenUris.add(uri)) continue
                val typeStr = obj.optString("mediaType", defaultType.name)
                val type = runCatching { MediaType.valueOf(typeStr) }.getOrDefault(defaultType)
                list.add(
                    MediaItem(
                        id = id,
                        title = obj.optString("title", ""),
                        fileName = obj.optString("fileName", ""),
                        filePath = obj.optString("filePath", ""),
                        folderName = obj.optString("folderName", "Internal Storage"),
                        uri = uri,
                        mediaType = type,
                        durationMs = obj.optLong("durationMs", 0L),
                        sizeBytes = obj.optLong("sizeBytes", 0L),
                        dateAdded = obj.optLong("dateAdded", 0L),
                        dateModified = obj.optLong("dateModified", 0L),
                        resolution = obj.optString("resolution", "HD"),
                        format = obj.optString("format", "MP4"),
                        mimeType = obj.optString("mimeType", "video/mp4"),
                        lastPositionMs = obj.optLong("lastPositionMs", 0L),
                        isFavorite = obj.optBoolean("isFavorite", false),
                        isWatched = obj.optBoolean("isWatched", false),
                        isHidden = obj.optBoolean("isHidden", false),
                        artist = obj.optString("artist", ""),
                        album = obj.optString("album", ""),
                        artworkUri = obj.optString("artworkUri", "")
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }
}

private fun MediaItemEntity.toDomain() = MediaItem(
    id = id,
    title = title,
    fileName = fileName,
    filePath = filePath,
    folderName = folderName,
    uri = uri.ifBlank { "kcmedia://$id" },
    mediaType = try { MediaType.valueOf(mediaType) } catch (_: Exception) { MediaType.VIDEO },
    durationMs = durationMs,
    sizeBytes = sizeBytes,
    dateAdded = dateAdded,
    dateModified = dateModified,
    resolution = resolution,
    format = format,
    mimeType = mimeType,
    lastPositionMs = lastPositionMs,
    isFavorite = isFavorite,
    isWatched = isWatched,
    isHidden = isHidden,
    artist = artist,
    album = album,
    artworkUri = artworkUri
)

private fun MediaItem.toEntity() = MediaItemEntity(
    id = id,
    title = title,
    fileName = fileName,
    filePath = filePath,
    folderName = folderName,
    uri = uri.ifBlank { "kcmedia://$id" },
    mediaType = mediaType.name,
    durationMs = durationMs,
    sizeBytes = sizeBytes,
    dateAdded = dateAdded,
    dateModified = dateModified,
    resolution = resolution,
    format = format,
    mimeType = mimeType,
    lastPositionMs = lastPositionMs,
    isFavorite = isFavorite,
    isWatched = isWatched,
    isHidden = isHidden,
    artist = artist,
    album = album,
    artworkUri = artworkUri
)
