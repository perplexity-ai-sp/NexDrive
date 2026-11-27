package com.example.domain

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

data class CategoryStats(
  val category: FileCategory,
  val fileCount: Int,
  val totalBytes: Long,
)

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

data class CloudFolderNode(
  val id: String,
  val parentId: String?,
  val name: String,
  val colorHex: Long,
  val iconKey: String,
  val itemCount: Int,
  val updatedAtMillis: Long,
)

data class CloudFileItem(
  val id: String,
  val folderId: String,
  val name: String,
  val sizeBytes: Long,
  val mimeType: String,
  val category: FileCategory,
  val updatedAtMillis: Long,
  val isFavorite: Boolean,
)

data class ActivityRecord(
  val id: String,
  val title: String,
  val subtitle: String,
  val timestampMillis: Long,
  val isCloudEvent: Boolean,
)

data class UserPreferences(
  val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
  val dynamicColorEnabled: Boolean = false,
  val language: AppLanguage = AppLanguage.SYSTEM,
  val defaultViewMode: ViewLayoutMode = ViewLayoutMode.LIST,
  val showHiddenFiles: Boolean = false,
  val sortField: SortField = SortField.NAME,
  val sortDirection: SortDirection = SortDirection.ASC,
)

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Empty(val reason: String? = null) : UiState<Nothing>
  data class PermissionRequired(val message: String? = null) : UiState<Nothing>
  data class Error(val message: String) : UiState<Nothing>
}
