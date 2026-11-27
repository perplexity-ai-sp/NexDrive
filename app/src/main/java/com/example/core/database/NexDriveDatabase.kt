package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

@Database(
  entities = [
    LocalFileEntity::class,
    CloudFileEntity::class,
    CloudFolderEntity::class,
    FavoriteEntity::class,
    RecentFileEntity::class,
    TransferTaskEntity::class,
    BackupConfigurationEntity::class,
    BackupHistoryEntity::class,
    SearchHistoryEntity::class,
    FileMetadataEntity::class,
    TrashItemEntity::class,
    SyncStateEntity::class,
  ],
  version = 1,
  exportSchema = false,
)
abstract class NexDriveDatabase : RoomDatabase() {
  abstract fun localFileDao(): LocalFileDao
  abstract fun cloudIndexDao(): CloudIndexDao
  abstract fun favoriteDao(): FavoriteDao
  abstract fun recentFileDao(): RecentFileDao
  abstract fun transferTaskDao(): TransferTaskDao
  abstract fun backupDao(): BackupDao
  abstract fun searchHistoryDao(): SearchHistoryDao
  abstract fun metadataAndTrashDao(): MetadataAndTrashDao

  companion object {
    @Volatile
    private var instance: NexDriveDatabase? = null

    /**
     * Reserved migration registry so schema upgrades preserve user metadata cleanly.
     */
    val MIGRATIONS: Array<Migration> = emptyArray()

    fun getInstance(context: Context): NexDriveDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                NexDriveDatabase::class.java,
                "nexdrive.db",
              )
              .addMigrations(*MIGRATIONS)
              .build()
              .also { instance = it }
        }
    }
  }
}
