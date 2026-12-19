package com.kclab.kcplayer.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StreamDao {
    @Query("SELECT * FROM saved_streams ORDER BY dateAdded DESC")
    fun getAllStreams(): Flow<List<SavedStreamEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStream(stream: SavedStreamEntity)

    @Query("DELETE FROM saved_streams WHERE id = :id")
    suspend fun deleteStream(id: String)
}
