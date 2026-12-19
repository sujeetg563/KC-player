package com.kclab.kcplayer.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MediaItemEntity::class,
        NamedQueueEntity::class,
        QueueItemEntity::class,
        PlaybackHistoryEntity::class,
        SavedStreamEntity::class,
        VideoChapterEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class KCPlayerDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao
    abstract fun queueDao(): QueueDao
    abstract fun streamDao(): StreamDao

    companion object {
        @Volatile
        private var INSTANCE: KCPlayerDatabase? = null

        /**
         * Non-destructive migration v5 -> v6:
         * Adds query performance indexes on media_items and playback_history while preserving
         * 100% of existing watch progress, favorites, queues, streams, and chapters.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_items_mediaType_isHidden` " +
                        "ON `media_items` (`mediaType`, `isHidden`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_items_filePath` " +
                        "ON `media_items` (`filePath`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_items_uri` " +
                        "ON `media_items` (`uri`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_playback_history_lastPlayedTimestamp` " +
                        "ON `playback_history` (`lastPlayedTimestamp`)"
                )
            }
        }

        fun getDatabase(context: Context): KCPlayerDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    KCPlayerDatabase::class.java,
                    "kc_player_database"
                )
                    .addMigrations(MIGRATION_5_6)
                    // Only allow destructive fallback from pre-production dev schemas 1..4.
                    // Version 5+ upgrades MUST always use explicit non-destructive Migrations.
                    .fallbackToDestructiveMigrationFrom(false, 1, 2, 3, 4)
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
