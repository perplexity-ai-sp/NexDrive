package com.example.domain

import androidx.compose.runtime.Immutable
import com.nexdrive.telegram.tdlib.TdLogicalDriveType

enum class FileCategory {
  IMAGES,
  VIDEOS,
  AUDIO,
  DOCUMENTS,
  APK,
  ARCHIVES,
  OTHER,
}

enum class FileSource {
  LOCAL_WORKSPACE,
  LOCAL_SAF,
  TELEGRAM_CLOUD,
}

enum class AppThemeMode {
  SYSTEM,
  LIGHT,
  DARK,
}

enum class AppLanguage(val tag: String?) {
  SYSTEM(null),
  ENGLISH("en"),
  BENGALI("bn"),
}

enum class ViewLayoutMode {
  LIST,
  GRID,
}

enum class SortField {
  NAME,
  DATE,
  SIZE,
  TYPE,
}

enum class SortDirection {
  ASC,
  DESC,
}

enum class SearchScope {
  ALL,
  LOCAL,
  CLOUD,
}

@Immutable
data class DeviceStorageOverview(
  val totalBytes: Long,
  val usedBytes: Long,
  val availableBytes: Long,
  val appCacheBytes: Long,
  val indexedLocalBytes: Long,
  val categoryCounts: Map<FileCategory, CategoryStats>,
) {
  val usedFraction: Float
    get() = if (totalBytes > 0L) (usedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
}

@Immutable
data class CategoryStats(
  val category: FileCategory,
  val fileCount: Int,
  val totalBytes: Long,
)

@Immutable
data class FileNode(
  val id: String,
  val name: String,
  val uriOrPath: String,
  val parentUriOrPath: String,
  val isDirectory: Boolean,
  val sizeBytes: Long,
  val lastModifiedMillis: Long,
  val mimeType: String,
  val extension: String,
  val category: FileCategory,
  val source: FileSource,
  val isHidden: Boolean,
  val isFavorite: Boolean = false,
)

data class SafRootInfo(
  val uriString: String,
  val displayName: String,
  val addedAtMillis: Long,
)

data class BreadcrumbNode(
  val title: String,
  val uriOrPath: String,
)

data class CloudSummary(
  val totalCloudFiles: Int,
  val totalCloudFolders: Int,
  val isNativeBinaryPresent: Boolean,
  val isAuthenticated: Boolean,
)

@Immutable
data class CloudFolderNode(
  val id: String,
  val parentId: String?,
  val name: String,
  val colorHex: Long,
  val iconKey: String,
  val driveTag: String = "SAVED_MESSAGES",
  val itemCount: Int,
  val updatedAtMillis: Long,
)

@Immutable
data class CloudFileItem(
  val id: String,
  val folderId: String,
  val name: String,
  val sizeBytes: Long,
  val mimeType: String,
  val category: FileCategory,
  val updatedAtMillis: Long,
  val isFavorite: Boolean,
  val telegramChatId: Long = 0L,
  val telegramMessageId: Long = 0L,
)

enum class CloudSyncStatus {
  IDLE,
  SYNCING,
  CONFLICT,
  ERROR,
  AWAITING_TDLIB,
}

data class CloudSyncInfo(
  val driveTag: String,
  val lastSyncMillis: Long,
  val status: CloudSyncStatus,
  val pendingCount: Int,
  val lastError: String?,
)

enum class TransferDirection {
  UPLOAD,
  DOWNLOAD,
}

enum class TransferStatus {
  QUEUED,
  RUNNING,
  PAUSED,
  COMPLETED,
  FAILED,
  CANCELLED,
}

@Immutable
data class TransferTaskItem(
  val id: String,
  val direction: TransferDirection,
  val fileName: String,
  val localUriOrPath: String,
  val cloudFolderId: String?,
  val totalBytes: Long,
  val transferredBytes: Long,
  val status: TransferStatus,
  val failureReason: String?,
  val updatedAtMillis: Long,
) {
  val progressFraction: Float
    get() = if (totalBytes > 0L) (transferredBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
}

enum class BackupFrequency {
  MANUAL,
  DAILY,
  WEEKLY,
}

data class BackupConfiguration(
  val id: String,
  val folderUri: String,
  val folderDisplayName: String,
  val enabled: Boolean,
  val wifiOnly: Boolean,
  val chargingOnly: Boolean,
  val frequency: BackupFrequency,
  val excludedExtensionsCsv: String,
  val maxConcurrentTransfers: Int,
  val updatedAtMillis: Long,
)

data class BackupHistoryItem(
  val id: String,
  val configurationId: String,
  val startedAtMillis: Long,
  val finishedAtMillis: Long?,
  val uploadedCount: Int,
  val failedCount: Int,
  val status: String,
  val summary: String,
)

data class DuplicateGroup(
  val sha256: String,
  val sizeBytes: Long,
  val files: List<FileNode>,
) {
  val reclaimableBytes: Long
    get() = if (files.size > 1) sizeBytes * (files.size - 1) else 0L
}

data class ZipEntryInfo(
  val entryName: String,
  val sizeBytes: Long,
  val compressedBytes: Long,
  val isDirectory: Boolean,
)

enum class SearchSizeFilter {
  ANY,
  UNDER_1MB,
  BETWEEN_1_50MB,
  OVER_50MB,
}

@Immutable
data class ActivityRecord(
  val id: String,
  val title: String,
  val subtitle: String,
  val timestampMillis: Long,
  val isCloudEvent: Boolean,
)

data class TrashItemNode(
  val id: String,
  val originalName: String,
  val originalPath: String,
  val trashFilePath: String,
  val sizeBytes: Long,
  val mimeType: String,
  val deletedAtMillis: Long,
)

data class UserPreferences(
  val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
  val dynamicColorEnabled: Boolean = false,
  val language: AppLanguage = AppLanguage.SYSTEM,
  val defaultViewMode: ViewLayoutMode = ViewLayoutMode.LIST,
  val showHiddenFiles: Boolean = false,
  val sortField: SortField = SortField.NAME,
  val sortDirection: SortDirection = SortDirection.ASC,
  val appLockEnabled: Boolean = false,
  val biometricUnlockEnabled: Boolean = true,
  val activeCloudDrive: TdLogicalDriveType = TdLogicalDriveType.SAVED_MESSAGES,
  val privateChannelChatId: Long = 0L,
  val privateChannelTitle: String = "",
)

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Empty(val reason: String? = null) : UiState<Nothing>
  data class PermissionRequired(val message: String? = null) : UiState<Nothing>
  data class Error(val message: String) : UiState<Nothing>
}
