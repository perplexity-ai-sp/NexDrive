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

  @Query("SELECT * FROM cloud_folders WHERE driveTag = :driveTag ORDER BY name ASC")
  fun observeFoldersByDrive(driveTag: String): Flow<List<CloudFolderEntity>>

  @Query("SELECT * FROM cloud_folders WHERE id = :id LIMIT 1")
  suspend fun getFolderById(id: String): CloudFolderEntity?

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

  @Query(
    """
    SELECT * FROM cloud_folders
    WHERE (:query = '' OR name LIKE '%' || :query || '%')
    ORDER BY name ASC
    """,
  )
  fun searchFolders(query: String): Flow<List<CloudFolderEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertFolders(folders: List<CloudFolderEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertFolder(folder: CloudFolderEntity)

  @Query("UPDATE cloud_folders SET name = :newName, updatedAtMillis = :updatedAtMillis WHERE id = :id")
  suspend fun renameFolder(id: String, newName: String, updatedAtMillis: Long)

  @Query("DELETE FROM cloud_folders WHERE id = :id OR parentId = :id")
  suspend fun deleteFolderTree(id: String)

  @Query("DELETE FROM cloud_files WHERE folderId = :folderId")
  suspend fun deleteFilesInFolder(folderId: String)

  @Query("SELECT * FROM cloud_files WHERE id = :id LIMIT 1")
  suspend fun getFileById(id: String): CloudFileEntity?

  @Query("SELECT COUNT(*) FROM cloud_files WHERE folderId = :folderId")
  suspend fun countFilesInFolder(folderId: String): Int

  @Query("UPDATE cloud_folders SET itemCount = :count, updatedAtMillis = :updatedAtMillis WHERE id = :folderId")
  suspend fun updateFolderItemCount(folderId: String, count: Int, updatedAtMillis: Long)

  @Query(
    """
    UPDATE cloud_files
    SET telegramChatId = :chatId, telegramMessageId = :newMessageId, updatedAtMillis = :updatedAtMillis
    WHERE id = :id
    """,
  )
  suspend fun updateFileMessageRef(id: String, chatId: Long, newMessageId: Long, updatedAtMillis: Long)

  @Query("DELETE FROM cloud_files WHERE id = :id")
  suspend fun deleteFile(id: String)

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

  @Query("DELETE FROM recent_files WHERE itemId = :itemId")
  suspend fun remove(itemId: String)
}

@Dao
interface TransferTaskDao {
  @Query("SELECT * FROM transfer_tasks ORDER BY updatedAtMillis DESC LIMIT :limit")
  fun observeRecentTransfers(limit: Int): Flow<List<TransferTaskEntity>>

  @Query("SELECT * FROM transfer_tasks WHERE id = :id LIMIT 1")
  suspend fun getTaskById(id: String): TransferTaskEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(task: TransferTaskEntity)

  @Query(
    """
    UPDATE transfer_tasks
    SET status = :status, transferredBytes = :transferredBytes, failureReason = :failureReason, updatedAtMillis = :updatedAtMillis
    WHERE id = :id
    """,
  )
  suspend fun updateStatus(
    id: String,
    status: String,
    transferredBytes: Long,
    failureReason: String?,
    updatedAtMillis: Long,
  )

  @Query("DELETE FROM transfer_tasks WHERE id = :id")
  suspend fun deleteTask(id: String)

  @Query("DELETE FROM transfer_tasks WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
  suspend fun clearFinishedTasks()
}

@Dao
interface BackupDao {
  @Query("SELECT * FROM backup_configurations ORDER BY updatedAtMillis DESC")
  fun observeConfigurations(): Flow<List<BackupConfigurationEntity>>

  @Query("SELECT * FROM backup_configurations WHERE id = :id LIMIT 1")
  suspend fun getConfigurationById(id: String): BackupConfigurationEntity?

  @Query("SELECT * FROM backup_history ORDER BY startedAtMillis DESC LIMIT :limit")
  fun observeHistory(limit: Int): Flow<List<BackupHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertConfiguration(config: BackupConfigurationEntity)

  @Query("DELETE FROM backup_configurations WHERE id = :id")
  suspend fun deleteConfiguration(id: String)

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

  @Query("SELECT * FROM file_metadata WHERE encryptedWithAesGcm = 1 ORDER BY lastScannedMillis DESC")
  fun observeEncryptedMetadata(): Flow<List<FileMetadataEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTrashItem(item: TrashItemEntity)

  @Query("SELECT * FROM trash_items WHERE id = :id LIMIT 1")
  suspend fun getTrashItemById(id: String): TrashItemEntity?

  @Query("DELETE FROM trash_items WHERE id = :id")
  suspend fun deleteTrashItemById(id: String)

  @Query("DELETE FROM trash_items")
  suspend fun clearAllTrash()

  @Query("SELECT * FROM sync_states")
  fun observeSyncStates(): Flow<List<SyncStateEntity>>

  @Query("SELECT * FROM sync_states WHERE driveKey = :driveKey LIMIT 1")
  fun observeSyncState(driveKey: String): Flow<SyncStateEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSyncState(state: SyncStateEntity)
}
