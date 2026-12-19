package com.kclab.kcplayer.data.model

data class NamedQueue(
    val id: String,
    val name: String,
    val items: List<QueueItem> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val isSystemOrActive: Boolean = false
)

data class QueueItem(
    val id: String,
    val queueId: String,
    val mediaId: String,
    val title: String,
    val artistOrResolution: String,
    val uri: String,
    val mediaType: MediaType,
    val durationMs: Long,
    val format: String,
    val orderIndex: Int,
    val artworkUri: String = "",
    val album: String = ""
)
