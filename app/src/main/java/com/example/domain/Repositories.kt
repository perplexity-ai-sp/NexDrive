package com.example.domain

import android.net.Uri
import com.nexdrive.telegram.tdlib.TdApiCredentials
import com.nexdrive.telegram.tdlib.TdAuthorizationState
import com.nexdrive.telegram.tdlib.TdChannelInfo
import com.nexdrive.telegram.tdlib.TdChatSummary
import com.nexdrive.telegram.tdlib.TdConnectionState
import com.nexdrive.telegram.tdlib.TdLibDiagnostics
import com.nexdrive.telegram.tdlib.TdLogicalDriveType
import com.nexdrive.telegram.tdlib.TdOperationResult
import java.io.File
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
  suspend fun setAppLockEnabled(enabled: Boolean)
  suspend fun setBiometricUnlockEnabled(enabled: Boolean)
  suspend fun setActiveCloudDrive(driveType: TdLogicalDriveType)
  suspend fun setPrivateChannel(chatId: Long, title: String)
  suspend fun clearPrivateChannel()
  suspend fun syncTelegramAccount(userId: Long): Boolean
  suspend fun addSafRoot(root: SafRootInfo)
  suspend fun removeSafRoot(uriString: String)
}

interface StorageRepository {
  fun observeDeviceOverview(): Flow<DeviceStorageOverview>
  fun observeRecentFiles(limit: Int = 12): Flow<List<FileNode>>
  fun observeFavorites(): Flow<List<FileNode>>
  fun observeRecentActivities(limit: Int = 10): Flow<List<ActivityRecord>>
  fun observeRecycleBinCount(): Flow<Int>
  fun observeTrashItems(): Flow<List<TrashItemNode>>
  fun observeAllLocalFiles(): Flow<List<FileNode>>

  suspend fun refreshStorageIndex()
  suspend fun listDirectory(
    directoryUriOrPath: String?,
    showHidden: Boolean,
  ): Result<List<FileNode>>
  suspend fun createFolder(parentUriOrPath: String?, folderName: String): Result<FileNode>
  suspend fun createFile(
    parentUriOrPath: String?,
    fileName: String,
    initialContent: String = "",
  ): Result<FileNode>
  suspend fun renameItem(file: FileNode, newName: String): Result<FileNode>
  suspend fun copyItems(items: List<FileNode>, destinationParentUriOrPath: String?): Result<Int>
  suspend fun moveItems(items: List<FileNode>, destinationParentUriOrPath: String?): Result<Int>
  suspend fun deleteItems(items: List<FileNode>, moveToTrash: Boolean = true): Result<Int>
  suspend fun computeSha256(file: FileNode): Result<String>
  suspend fun findLargeFiles(minSizeBytes: Long): Result<List<FileNode>>
  suspend fun findDuplicateFiles(): Result<List<DuplicateGroup>>
  suspend fun findEmptyFolders(): Result<List<FileNode>>
  suspend fun compressToZip(items: List<FileNode>, archiveName: String): Result<FileNode>
  suspend fun inspectZipArchive(file: FileNode): Result<List<ZipEntryInfo>>
  suspend fun extractZipArchive(file: FileNode, destinationFolderName: String): Result<FileNode>
  suspend fun readTextPreview(file: FileNode, maxBytes: Int = 65_536): Result<String>
  suspend fun encryptFileWithPassphrase(file: FileNode, passphrase: CharArray): Result<FileNode>
  suspend fun decryptFileWithPassphrase(file: FileNode, passphrase: CharArray): Result<FileNode>
  suspend fun restoreTrashItem(itemId: String): Result<Unit>
  suspend fun deleteTrashItemForever(itemId: String): Result<Unit>
  suspend fun emptyTrash(): Result<Unit>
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
  fun observeCloudFolders(driveType: TdLogicalDriveType? = null): Flow<List<CloudFolderNode>>
  fun observeCloudFiles(folderId: String? = null): Flow<List<CloudFileItem>>
  fun observeSyncState(driveType: TdLogicalDriveType): Flow<CloudSyncInfo>
  fun observeTransfers(): Flow<List<TransferTaskItem>>

  suspend fun loadSavedCredentials(): TdApiCredentials?
  suspend fun initializeTdLib()
  suspend fun reconnectTdLib(): TdOperationResult<Unit>
  fun clearRecoverableAuthError()
  suspend fun saveCredentials(apiId: Int, apiHash: String): TdOperationResult<Unit>
  suspend fun submitPhoneNumber(phone: String): TdOperationResult<Unit>
  suspend fun submitEmailAddress(email: String): TdOperationResult<Unit>
  suspend fun submitEmailCode(code: String): TdOperationResult<Unit>
  suspend fun submitCode(code: String): TdOperationResult<Unit>
  suspend fun submitPassword(password: String): TdOperationResult<Unit>
  suspend fun registerUser(firstName: String, lastName: String = ""): TdOperationResult<Unit>
  suspend fun logout(): TdOperationResult<Unit>

  suspend fun createCloudFolder(
    name: String,
    parentId: String?,
    colorHex: Long,
    iconKey: String,
    driveType: TdLogicalDriveType,
  ): Result<CloudFolderNode>

  suspend fun renameCloudFolder(folderId: String, newName: String): Result<Unit>
  suspend fun deleteCloudFolder(folderId: String): Result<Unit>
  suspend fun createPrivateChannel(
    title: String,
    description: String = "NexDrive Private Cloud Storage",
  ): TdOperationResult<TdChannelInfo>
  suspend fun listPrivateChannels(): TdOperationResult<List<TdChannelInfo>>
  suspend fun listAvailableConversations(): TdOperationResult<List<TdChatSummary>>
  suspend fun triggerManualSync(driveType: TdLogicalDriveType): TdOperationResult<Unit>
  suspend fun toggleCloudFavorite(cloudFile: CloudFileItem)
  fun cloudThumbnailFileFor(chatId: Long, messageId: Long): File
  suspend fun uploadContentUris(
    uris: List<Uri>,
    folderId: String,
    driveType: TdLogicalDriveType,
  ): TdOperationResult<Int>
  suspend fun queueUploadToCloud(
    localFile: FileNode,
    folderId: String,
    driveType: TdLogicalDriveType,
  ): TdOperationResult<String>
  suspend fun queueDownloadFromCloud(
    cloudFile: CloudFileItem,
    destinationPath: String,
  ): TdOperationResult<String>
  suspend fun deleteCloudFile(fileId: String): Result<Unit>
  suspend fun pauseTransferTask(taskId: String)
  suspend fun resumeTransferTask(taskId: String): TdOperationResult<Unit>
  suspend fun retryTransferTask(taskId: String): TdOperationResult<Unit>
  suspend fun cancelTransferTask(taskId: String)
  suspend fun dismissTransferTask(taskId: String)
  suspend fun clearFinishedTransfers()
}

interface BackupRepository {
  fun observeConfigurations(): Flow<List<BackupConfiguration>>
  fun observeHistory(): Flow<List<BackupHistoryItem>>

  suspend fun saveConfiguration(
    folderUri: String,
    folderDisplayName: String,
    wifiOnly: Boolean,
    chargingOnly: Boolean,
    frequency: BackupFrequency,
    excludedExtensionsCsv: String,
    maxConcurrentTransfers: Int,
  ): Result<BackupConfiguration>

  suspend fun setConfigurationEnabled(configId: String, enabled: Boolean)
  suspend fun deleteConfiguration(configId: String)
  suspend fun runBackupNow(configId: String): Result<BackupHistoryItem>
}

interface SearchRepository {
  fun observeRecentSearches(): Flow<List<String>>
  fun searchFiles(query: String, scope: SearchScope): Flow<List<FileNode>>
  suspend fun recordSearchQuery(query: String)
  suspend fun clearSearchHistory()
}
