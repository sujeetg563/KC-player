package com.kclab.kcplayer.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface QueueDao {
    @Query("SELECT * FROM named_queues ORDER BY createdAt DESC")
    fun getAllQueues(): Flow<List<NamedQueueEntity>>

    @Query("SELECT * FROM named_queues WHERE id = :queueId")
    suspend fun getQueueById(queueId: String): NamedQueueEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQueue(queue: NamedQueueEntity)

    @Query("DELETE FROM named_queues WHERE id = :queueId")
    suspend fun deleteQueue(queueId: String)

    @Query("SELECT * FROM queue_items WHERE queueId = :queueId ORDER BY orderIndex ASC")
    fun getItemsForQueue(queueId: String): Flow<List<QueueItemEntity>>

    @Query("SELECT * FROM queue_items WHERE queueId = :queueId ORDER BY orderIndex ASC")
    suspend fun getItemsForQueueSync(queueId: String): List<QueueItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQueueItem(item: QueueItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQueueItems(items: List<QueueItemEntity>)

    @Query("DELETE FROM queue_items WHERE id = :itemId")
    suspend fun deleteQueueItem(itemId: String)

    @Query("DELETE FROM queue_items WHERE queueId = :queueId")
    suspend fun clearQueueItems(queueId: String)

    @Transaction
    suspend fun replaceQueueItems(queueId: String, items: List<QueueItemEntity>) {
        clearQueueItems(queueId)
        insertQueueItems(items)
    }
}
