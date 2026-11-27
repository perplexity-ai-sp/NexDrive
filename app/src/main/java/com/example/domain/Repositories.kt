package com.example.domain

import android.net.Uri
import com.nexdrive.telegram.tdlib.TdApiCredentials
import com.nexdrive.telegram.tdlib.TdAuthorizationState
import com.nexdrive.telegram.tdlib.TdConnectionState
import com.nexdrive.telegram.tdlib.TdLibDiagnostics
import com.nexdrive.telegram.tdlib.TdOperationResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface PreferencesRepository {
  val preferences: Flow<UserPreferences>
  val safRoots: Flow<List<SafRootInfo>>

  suspend fun setThemeMode(mode: AppThemeMode)
  suspend fun setDynamicColor(enabled: Boolean)
  suspend fun setLanguage(language: AppLanguage)
  suspend fun setDefaultViewMode(mode: ViewLayoutMode)
  suspend fun setShowHiddenFiles(show: Boolean)
  suspend fun setSort(field: SortField, direction: SortDirection)
  suspend fun addSafRoot(root: SafRootInfo)
  suspend fun removeSafRoot(uriString: String)
}

interface StorageRepository {
  fun observeDeviceOverview(): Flow<DeviceStorageOverview>
  fun observeRecentFiles(limit: Int = 12): Flow<List<FileNode>>
  fun observeFavorites(): Flow<List<FileNode>>
  fun observeRecentActivities(limit: Int = 10): Flow<List<ActivityRecord>>
  fun observeRecycleBinCount(): Flow<Int>

  suspend fun refreshStorageIndex()
  suspend fun listDirectory(
    directoryUriOrPath: String?,
    showHidden: Boolean,
  ): Result<List<FileNode>>
  suspend fun createFolder(parentUriOrPath: String?, folderName: String): Result<FileNode>
  suspend fun importMediaUri(targetDirPath: String?, sourceUri: Uri): Result<FileNode>
  suspend fun toggleFavorite(file: FileNode)
  suspend fun recordRecentAccess(file: FileNode)
  suspend fun clearAppCache(): Long
}

interface CloudRepository {
  val authorizationState: StateFlow<TdAuthorizationState>
  val connectionState: StateFlow<TdConnectionState>
  val diagnostics: StateFlow<TdLibDiagnostics>

  fun observeCloudSummary(): Flow<CloudSummary>
  fun observeCloudFolders(): Flow<List<CloudFolderNode>>
  fun observeCloudFiles(folderId: String? = null): Flow<List<CloudFileItem>>
  suspend fun loadSavedCredentials(): TdApiCredentials?
  suspend fun initializeTdLib()
  suspend fun saveCredentials(apiId: Int, apiHash: String): TdOperationResult<Unit>
  suspend fun submitPhoneNumber(phone: String): TdOperationResult<Unit>
  suspend fun submitCode(code: String): TdOperationResult<Unit>
  suspend fun submitPassword(password: String): TdOperationResult<Unit>
  suspend fun logout(): TdOperationResult<Unit>
}

interface SearchRepository {
  fun observeRecentSearches(): Flow<List<String>>
  fun searchFiles(query: String, scope: SearchScope): Flow<List<FileNode>>
  suspend fun recordSearchQuery(query: String)
  suspend fun clearSearchHistory()
}
