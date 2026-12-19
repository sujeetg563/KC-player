package com.kclab.kcplayer.data.repository

import com.kclab.kcplayer.data.local.NamedQueueEntity
import com.kclab.kcplayer.data.local.QueueDao
import com.kclab.kcplayer.data.local.QueueItemEntity
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.data.model.MediaType
import com.kclab.kcplayer.data.model.NamedQueue
import com.kclab.kcplayer.data.model.QueueItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class QueueRepository(
    private val queueDao: QueueDao
) {
    val allQueues: Flow<List<NamedQueue>> = queueDao.getAllQueues().map { queueEntities ->
        queueEntities.map { q ->
            NamedQueue(
                id = q.id,
                name = q.name,
                createdAt = q.createdAt,
                isSystemOrActive = q.isSystemOrActive
            )
        }
    }.flowOn(Dispatchers.IO)

    fun getQueueWithItems(queueId: String): Flow<List<QueueItem>> {
        return queueDao.getItemsForQueue(queueId).map { entities ->
            entities.map { it.toDomain() }
        }.flowOn(Dispatchers.IO)
    }

    suspend fun getQueueItemsSync(queueId: String): List<QueueItem> = withContext(Dispatchers.IO) {
        queueDao.getItemsForQueueSync(queueId).map { it.toDomain() }
    }

    suspend fun initializeDefaultQueuesIfEmpty(sampleMedia: List<MediaItem>) = withContext(Dispatchers.IO) {
        val existing = queueDao.getQueueById("queue_cinema_1")
        if (existing == null && sampleMedia.isNotEmpty()) {
            // Create 1: Ultra-Res Cinema Marathon
            val videoItems = sampleMedia.filter { it.mediaType == MediaType.VIDEO }
            createQueue(
                id = "queue_cinema_1",
                name = "Ultra-Res Cinema Marathon",
                items = videoItems
            )

            // Create 2: Night Session Hi-Fi Audio
            val audioItems = sampleMedia.filter { it.mediaType == MediaType.AUDIO }
            createQueue(
                id = "queue_audio_1",
                name = "Night Session Hi-Fi Audio",
                items = audioItems
            )

            // Create 3: Default Active Queue
            createQueue(
                id = "active_default_queue",
                name = "Now Playing (Default)",
                items = sampleMedia.take(4),
                isSystemOrActive = true
            )
        }
    }

    suspend fun createQueue(
        id: String = UUID.randomUUID().toString(),
        name: String,
        items: List<MediaItem> = emptyList(),
        isSystemOrActive: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        queueDao.insertQueue(
            NamedQueueEntity(
                id = id,
                name = name,
                createdAt = System.currentTimeMillis(),
                isSystemOrActive = isSystemOrActive
            )
        )
        if (items.isNotEmpty()) {
            val entities = items.mapIndexed { index, media ->
                QueueItemEntity(
                    id = UUID.randomUUID().toString(),
                    queueId = id,
                    mediaId = media.id,
                    title = media.title,
                    artistOrResolution = if (media.resolution.isNotBlank()) media.resolution else "${media.folderName} • ${media.format}",
                    uri = media.uri,
                    mediaType = media.mediaType.name,
                    durationMs = media.durationMs,
                    format = media.format,
                    orderIndex = index,
                    artworkUri = media.artworkUri,
                    album = media.album
                )
            }
            queueDao.insertQueueItems(entities)
        }
        id
    }

    suspend fun addItemToQueue(queueId: String, media: MediaItem) = withContext(Dispatchers.IO) {
        val existingItems = queueDao.getItemsForQueueSync(queueId)
        val nextIndex = existingItems.size
        queueDao.insertQueueItem(
            QueueItemEntity(
                id = UUID.randomUUID().toString(),
                queueId = queueId,
                mediaId = media.id,
                title = media.title,
                artistOrResolution = if (media.resolution.isNotBlank()) media.resolution else if (media.artist.isNotBlank()) media.artist else "${media.folderName} • ${media.format}",
                uri = media.uri,
                mediaType = media.mediaType.name,
                durationMs = media.durationMs,
                format = media.format,
                orderIndex = nextIndex,
                artworkUri = media.artworkUri,
                album = media.album
            )
        )
    }

    suspend fun removeItemFromQueue(itemId: String) = withContext(Dispatchers.IO) {
        queueDao.deleteQueueItem(itemId)
    }

    suspend fun clearQueue(queueId: String) = withContext(Dispatchers.IO) {
        queueDao.clearQueueItems(queueId)
    }

    suspend fun deleteQueue(queueId: String) = withContext(Dispatchers.IO) {
        queueDao.clearQueueItems(queueId)
        queueDao.deleteQueue(queueId)
    }

    suspend fun reorderQueue(queueId: String, newOrderedItems: List<QueueItem>) = withContext(Dispatchers.IO) {
        val updated = newOrderedItems.mapIndexed { index, item ->
            QueueItemEntity(
                id = item.id,
                queueId = queueId,
                mediaId = item.mediaId,
                title = item.title,
                artistOrResolution = item.artistOrResolution,
                uri = item.uri,
                mediaType = item.mediaType.name,
                durationMs = item.durationMs,
                format = item.format,
                orderIndex = index,
                artworkUri = item.artworkUri,
                album = item.album
            )
        }
        queueDao.replaceQueueItems(queueId, updated)
    }

    suspend fun saveQueueSnapshot(name: String, items: List<QueueItem>): String = withContext(Dispatchers.IO) {
        val newQueueId = UUID.randomUUID().toString()
        queueDao.insertQueue(
            NamedQueueEntity(
                id = newQueueId,
                name = name,
                createdAt = System.currentTimeMillis(),
                isSystemOrActive = false
            )
        )
        val entities = items.mapIndexed { index, item ->
            QueueItemEntity(
                id = UUID.randomUUID().toString(),
                queueId = newQueueId,
                mediaId = item.mediaId,
                title = item.title,
                artistOrResolution = item.artistOrResolution,
                uri = item.uri,
                mediaType = item.mediaType.name,
                durationMs = item.durationMs,
                format = item.format,
                orderIndex = index,
                artworkUri = item.artworkUri,
                album = item.album
            )
        }
        queueDao.insertQueueItems(entities)
        newQueueId
    }
}

private fun QueueItemEntity.toDomain() = QueueItem(
    id = id,
    queueId = queueId,
    mediaId = mediaId,
    title = title,
    artistOrResolution = artistOrResolution,
    uri = uri,
    mediaType = try { MediaType.valueOf(mediaType) } catch (_: Exception) { MediaType.VIDEO },
    durationMs = durationMs,
    format = format,
    orderIndex = orderIndex,
    artworkUri = artworkUri,
    album = album
)
