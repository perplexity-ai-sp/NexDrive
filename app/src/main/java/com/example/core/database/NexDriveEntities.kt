package com.example.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "local_files",
  indices = [Index(value = ["parentPath"]), Index(value = ["name"]), Index(value = ["category"])],
)
data class LocalFileEntity(
  @PrimaryKey val id: String,
  val name: String,
  val uriOrPath: String,
  val parentPath: String,
  val isDirectory: Boolean,
  val sizeBytes: Long,
  val lastModifiedMillis: Long,
  val mimeType: String,
  val extension: String,
  val category: String,
  val source: String,
  val isHidden: Boolean,
  val indexedAtMillis: Long,
)

@Entity(
  tableName = "cloud_files",
  indices = [Index(value = ["folderId"]), Index(value = ["name"])],
)
data class CloudFileEntity(
  @PrimaryKey val id: String,
  val folderId: String,
  val telegramChatId: Long,
  val telegramMessageId: Long,
  val name: String,
  val sizeBytes: Long,
  val mimeType: String,
  val category: String,
  val sha256: String?,
  val updatedAtMillis: Long,
)

@Entity(
  tableName = "cloud_folders",
  indices = [Index(value = ["parentId"])],
)
data class CloudFolderEntity(
  @PrimaryKey val id: String,
  val parentId: String?,
  val name: String,
  val colorHex: Long,
  val iconKey: String,
  val driveTag: String,
  val itemCount: Int,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
  @PrimaryKey val itemId: String,
  val name: String,
  val uriOrPath: String,
  val parentUriOrPath: String,
  val isDirectory: Boolean,
  val sizeBytes: Long,
  val mimeType: String,
  val category: String,
  val source: String,
  val addedAtMillis: Long,
)

@Entity(tableName = "recent_files")
data class RecentFileEntity(
  @PrimaryKey val itemId: String,
  val name: String,
  val uriOrPath: String,
  val parentUriOrPath: String,
  val isDirectory: Boolean,
  val sizeBytes: Long,
  val mimeType: String,
  val category: String,
  val source: String,
  val accessedAtMillis: Long,
)

@Entity(
  tableName = "transfer_tasks",
  indices = [Index(value = ["status"]), Index(value = ["createdAtMillis"])],
)
data class TransferTaskEntity(
  @PrimaryKey val id: String,
  val direction: String, // UPLOAD | DOWNLOAD
  val fileName: String,
  val localUriOrPath: String,
  val cloudFolderId: String?,
  val totalBytes: Long,
  val transferredBytes: Long,
  val status: String, // QUEUED | RUNNING | PAUSED | COMPLETED | FAILED | CANCELLED
  val failureReason: String?,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
)

@Entity(tableName = "backup_configurations")
data class BackupConfigurationEntity(
  @PrimaryKey val id: String,
  val folderUri: String,
  val folderDisplayName: String,
  val enabled: Boolean,
  val wifiOnly: Boolean,
  val chargingOnly: Boolean,
  val frequency: String, // MANUAL | DAILY | WEEKLY
  val excludedExtensionsCsv: String,
  val maxConcurrentTransfers: Int,
  val updatedAtMillis: Long,
)

@Entity(tableName = "backup_history")
data class BackupHistoryEntity(
  @PrimaryKey val id: String,
  val configurationId: String,
  val startedAtMillis: Long,
  val finishedAtMillis: Long?,
  val uploadedCount: Int,
  val failedCount: Int,
  val status: String,
  val summary: String,
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
  @PrimaryKey val query: String,
  val searchedAtMillis: Long,
)

@Entity(tableName = "file_metadata")
data class FileMetadataEntity(
  @PrimaryKey val itemId: String,
  val sha256: String?,
  val widthPx: Int?,
  val heightPx: Int?,
  val durationMillis: Long?,
  val encryptedWithAesGcm: Boolean,
  val lastScannedMillis: Long,
)

@Entity(tableName = "trash_items")
data class TrashItemEntity(
  @PrimaryKey val id: String,
  val originalName: String,
  val originalPath: String,
  val trashFilePath: String,
  val sizeBytes: Long,
  val mimeType: String,
  val deletedAtMillis: Long,
)

@Entity(tableName = "sync_states")
data class SyncStateEntity(
  @PrimaryKey val driveKey: String,
  val lastSyncMillis: Long,
  val status: String, // IDLE | SYNCING | CONFLICT | ERROR
  val pendingCount: Int,
  val lastError: String?,
)
