package com.kclab.kcplayer.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
    @Query("SELECT * FROM media_items WHERE isHidden = 0 ORDER BY dateAdded DESC")
    fun getAllMedia(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE mediaType = 'VIDEO' AND isHidden = 0 ORDER BY dateAdded DESC")
    fun getAllVideos(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE mediaType = 'VIDEO'")
    suspend fun getAllVideosOnce(): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE mediaType = 'AUDIO' AND isHidden = 0 ORDER BY title ASC")
    fun getAllAudios(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE mediaType = 'AUDIO'")
    suspend fun getAllAudiosOnce(): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE mediaType = 'AUDIO' AND isFavorite = 1 AND isHidden = 0 ORDER BY title ASC")
    fun getFavoriteAudios(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE mediaType = 'VIDEO' AND isFavorite = 1 AND isHidden = 0 ORDER BY title ASC")
    fun getFavoriteVideos(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE mediaType = 'VIDEO' AND lastPositionMs > 5000 AND isWatched = 0 AND isHidden = 0 ORDER BY dateModified DESC")
    fun getContinueWatchingVideos(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE mediaType = 'VIDEO' AND isHidden = 1 ORDER BY dateAdded DESC")
    fun getHiddenVideos(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE id = :id")
    suspend fun getMediaById(id: String): MediaItemEntity?

    @Query("SELECT * FROM media_items WHERE uri = :uri LIMIT 1")
    suspend fun getMediaByUri(uri: String): MediaItemEntity?

    @Query("SELECT * FROM media_items WHERE filePath = :filePath LIMIT 1")
    suspend fun getMediaByFilePath(filePath: String): MediaItemEntity?

    @Query("DELETE FROM media_items WHERE filePath = :filePath AND id != :keepId")
    suspend fun deleteDuplicatesByFilePath(filePath: String, keepId: String)

    @Query("DELETE FROM media_items WHERE filePath = :filePath")
    suspend fun deleteMediaByFilePath(filePath: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedia(item: MediaItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<MediaItemEntity>)

    @Query("UPDATE media_items SET lastPositionMs = :position, isWatched = :isWatched, dateModified = :timestamp WHERE id = :id")
    suspend fun updateLastPosition(id: String, position: Long, isWatched: Boolean, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE media_items SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun updateFavorite(id: String, isFavorite: Boolean)

    @Query("UPDATE media_items SET artworkUri = :artworkUri WHERE id = :id")
    suspend fun updateArtwork(id: String, artworkUri: String)

    @Query("UPDATE media_items SET title = :title, artist = :artist, album = :album WHERE id = :id")
    suspend fun updateMediaTags(id: String, title: String, artist: String, album: String)

    @Query("UPDATE media_items SET title = :newTitle WHERE id = :id")
    suspend fun renameMedia(id: String, newTitle: String)

    @Query("UPDATE media_items SET lastPositionMs = 0, isWatched = 0 WHERE id = :id")
    suspend fun resetProgress(id: String)

    @Query("UPDATE media_items SET lastPositionMs = 0, isWatched = 0")
    suspend fun resetAllProgress()

    @Query("UPDATE media_items SET isHidden = :isHidden WHERE id = :id")
    suspend fun updateHidden(id: String, isHidden: Boolean)

    @Query("UPDATE media_items SET isHidden = :isHidden, uri = :uri, filePath = :filePath WHERE id = :id")
    suspend fun updateHiddenAndPath(id: String, isHidden: Boolean, uri: String, filePath: String)

    @Query("DELETE FROM media_items WHERE id = :id")
    suspend fun deleteMedia(id: String)

    @Query("DELETE FROM media_items WHERE id IN (:ids)")
    suspend fun deleteMediaByIdsChunk(ids: List<String>)

    @Transaction
    suspend fun syncScannedVideos(
        discovered: List<MediaItemEntity>,
        idsToPrune: List<String>
    ) {
        deleteSampleVideos()
        deleteIsolatedStatusesRows()
        if (discovered.isNotEmpty()) {
            insertAll(discovered)
        }
        if (idsToPrune.isNotEmpty()) {
            // Chunk to stay safely below SQLite's 999 bind-variable limit on older Android versions
            idsToPrune.chunked(400).forEach { chunk ->
                deleteMediaByIdsChunk(chunk)
            }
        }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordHistory(history: PlaybackHistoryEntity)

    @Query("SELECT * FROM playback_history ORDER BY lastPlayedTimestamp DESC LIMIT 30")
    fun getRecentHistory(): Flow<List<PlaybackHistoryEntity>>

    @Query(
        """
        SELECT m.* FROM media_items m
        INNER JOIN playback_history h ON m.id = h.mediaId
        WHERE m.mediaType = 'VIDEO' AND m.isHidden = 0
        ORDER BY h.lastPlayedTimestamp DESC
        LIMIT 100
        """
    )
    fun getVideoPlaybackHistory(): Flow<List<MediaItemEntity>>

    @Query("DELETE FROM playback_history WHERE mediaId = :mediaId")
    suspend fun deleteHistoryForMedia(mediaId: String)

    @Query("DELETE FROM playback_history")
    suspend fun clearHistory()

    @Query("SELECT COUNT(*) FROM media_items WHERE mediaType = 'VIDEO'")
    suspend fun getVideoCount(): Int

    @Query("DELETE FROM media_items WHERE id LIKE 'sample_%'")
    suspend fun deleteSampleVideos()

    @Query("DELETE FROM media_items WHERE folderName = '.Statuses' OR folderName = 'Statuses' OR filePath LIKE '%/.Statuses/%' OR filePath LIKE '%\\.Statuses\\%'")
    suspend fun deleteIsolatedStatusesRows()

    @Query("SELECT * FROM video_chapters ORDER BY positionMs ASC")
    suspend fun getAllVideoChaptersOnce(): List<VideoChapterEntity>

    @Query("SELECT * FROM video_chapters WHERE videoId = :videoId ORDER BY positionMs ASC")
    suspend fun getChaptersForVideoOnce(videoId: String): List<VideoChapterEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideoChapter(chapter: VideoChapterEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideoChapters(chapters: List<VideoChapterEntity>)

    @Query("DELETE FROM video_chapters WHERE videoId = :videoId")
    suspend fun deleteChaptersForVideo(videoId: String)

    @Query("DELETE FROM video_chapters WHERE id = :chapterId")
    suspend fun deleteVideoChapterById(chapterId: String)
}

