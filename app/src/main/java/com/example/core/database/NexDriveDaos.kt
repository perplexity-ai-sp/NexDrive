package com.example.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalFileDao {
  @Query("SELECT * FROM local_files ORDER BY lastModifiedMillis DESC")
  fun observeAll(): Flow<List<LocalFileEntity>>

  @Query(
    """
    SELECT * FROM local_files
    WHERE (:query = '' OR name LIKE '%' || :query || '%' OR extension LIKE '%' || :query || '%')
    ORDER BY lastModifiedMillis DESC
    LIMIT 100
    """,
  )
  fun search(query: String): Flow<List<LocalFileEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(items: List<LocalFileEntity>)

  @Query("DELETE FROM local_files WHERE source = :source")
  suspend fun deleteBySource(source: String)

  @Query("DELETE FROM local_files")
  suspend fun clearAll()
}

@Dao
interface CloudIndexDao {
  @Query("SELECT * FROM cloud_folders ORDER BY name ASC")
  fun observeFolders(): Flow<List<CloudFolderEntity>>

  @Query("SELECT COUNT(*) FROM cloud_folders")
  fun observeFolderCount(): Flow<Int>

  @Query("SELECT * FROM cloud_files ORDER BY updatedAtMillis DESC")
  fun observeAllFiles(): Flow<List<CloudFileEntity>>

  @Query("SELECT * FROM cloud_files WHERE folderId = :folderId ORDER BY updatedAtMillis DESC")
  fun observeFilesInFolder(folderId: String): Flow<List<CloudFileEntity>>

  @Query("SELECT COUNT(*) FROM cloud_files")
  fun observeFileCount(): Flow<Int>

  @Query(
    """
    SELECT * FROM cloud_files
    WHERE (:query = '' OR name LIKE '%' || :query || '%')
    ORDER BY updatedAtMillis DESC
    LIMIT 100
    """,
  )
  fun searchFiles(query: String): Flow<List<CloudFileEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertFolders(folders: List<CloudFolderEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertFiles(files: List<CloudFileEntity>)
}

@Dao
interface FavoriteDao {
  @Query("SELECT * FROM favorites ORDER BY addedAtMillis DESC")
  fun observeAll(): Flow<List<FavoriteEntity>>

  @Query("SELECT itemId FROM favorites")
  fun observeFavoriteIds(): Flow<List<String>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: FavoriteEntity)

  @Query("DELETE FROM favorites WHERE itemId = :itemId")
  suspend fun remove(itemId: String)

  @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE itemId = :itemId)")
  suspend fun isFavorite(itemId: String): Boolean
}

@Dao
interface RecentFileDao {
  @Query("SELECT * FROM recent_files ORDER BY accessedAtMillis DESC LIMIT :limit")
  fun observeRecent(limit: Int): Flow<List<RecentFileEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: RecentFileEntity)
}

@Dao
interface TransferTaskDao {
  @Query("SELECT * FROM transfer_tasks ORDER BY updatedAtMillis DESC LIMIT :limit")
  fun observeRecentTransfers(limit: Int): Flow<List<TransferTaskEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(task: TransferTaskEntity)
}

@Dao
interface BackupDao {
  @Query("SELECT * FROM backup_configurations ORDER BY updatedAtMillis DESC")
  fun observeConfigurations(): Flow<List<BackupConfigurationEntity>>

  @Query("SELECT * FROM backup_history ORDER BY startedAtMillis DESC LIMIT :limit")
  fun observeHistory(limit: Int): Flow<List<BackupHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertConfiguration(config: BackupConfigurationEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertHistory(entry: BackupHistoryEntity)
}

@Dao
interface SearchHistoryDao {
  @Query("SELECT query FROM search_history ORDER BY searchedAtMillis DESC LIMIT 12")
  fun observeRecentQueries(): Flow<List<String>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertQuery(entry: SearchHistoryEntity)

  @Query("DELETE FROM search_history")
  suspend fun clearAll()
}

@Dao
interface MetadataAndTrashDao {
  @Query("SELECT COUNT(*) FROM trash_items")
  fun observeTrashCount(): Flow<Int>

  @Query("SELECT * FROM trash_items ORDER BY deletedAtMillis DESC")
  fun observeTrashItems(): Flow<List<TrashItemEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertMetadata(metadata: FileMetadataEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTrashItem(item: TrashItemEntity)

  @Query("SELECT * FROM sync_states")
  fun observeSyncStates(): Flow<List<SyncStateEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSyncState(state: SyncStateEntity)
}
