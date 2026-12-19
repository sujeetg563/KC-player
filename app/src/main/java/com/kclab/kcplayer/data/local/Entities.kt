package com.kclab.kcplayer.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "media_items",
    indices = [
        Index(name = "index_media_items_mediaType_isHidden", value = ["mediaType", "isHidden"]),
        Index(name = "index_media_items_filePath", value = ["filePath"]),
        Index(name = "index_media_items_uri", value = ["uri"])
    ]
)
data class MediaItemEntity(
    @PrimaryKey val id: String,
    val title: String,
    val fileName: String,
    val filePath: String,
    val folderName: String,
    val uri: String,
    val mediaType: String, // VIDEO, AUDIO
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAdded: Long,
    val dateModified: Long,
    val resolution: String,
    val format: String,
    val mimeType: String,
    val lastPositionMs: Long = 0L,
    val isFavorite: Boolean = false,
    val isWatched: Boolean = false,
    val isHidden: Boolean = false,
    val artist: String = "",
    val album: String = "",
    val artworkUri: String = ""
)

@Entity(tableName = "named_queues")
data class NamedQueueEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val isSystemOrActive: Boolean
)

@Entity(
    tableName = "queue_items",
    indices = [Index(value = ["queueId"]), Index(value = ["queueId", "orderIndex"])]
)
data class QueueItemEntity(
    @PrimaryKey val id: String,
    val queueId: String,
    val mediaId: String,
    val title: String,
    val artistOrResolution: String,
    val uri: String,
    val mediaType: String,
    val durationMs: Long,
    val format: String,
    val orderIndex: Int,
    val artworkUri: String = "",
    val album: String = ""
)

@Entity(
    tableName = "playback_history",
    indices = [Index(name = "index_playback_history_lastPlayedTimestamp", value = ["lastPlayedTimestamp"])]
)
data class PlaybackHistoryEntity(
    @PrimaryKey val mediaId: String,
    val title: String,
    val lastPositionMs: Long,
    val totalDurationMs: Long,
    val lastPlayedTimestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_streams")
data class SavedStreamEntity(
    @PrimaryKey val id: String,
    val title: String,
    val url: String,
    val streamType: String,
    val dateAdded: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "video_chapters",
    indices = [Index(value = ["videoId"]), Index(value = ["videoId", "positionMs"])]
)
data class VideoChapterEntity(
    @PrimaryKey val id: String,
    val videoId: String,
    val title: String,
    val positionMs: Long
)

