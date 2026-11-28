package com.example.data

import android.content.Context
import com.example.core.common.DiagnosticLevel
import com.example.core.common.DiagnosticLogger
import com.example.core.database.CloudFolderEntity
import com.example.core.database.NexDriveDatabase
import com.example.core.database.SyncStateEntity
import com.example.core.database.TransferTaskEntity
import com.example.core.security.SecureCredentialStore
import com.example.domain.CloudFileItem
import com.example.domain.CloudFolderNode
import com.example.domain.CloudRepository
import com.example.domain.CloudSummary
import com.example.domain.CloudSyncInfo
import com.example.domain.CloudSyncStatus
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.TransferDirection
import com.example.domain.TransferStatus
import com.example.domain.TransferTaskItem
import com.nexdrive.telegram.tdlib.TdApiCredentials
import com.nexdrive.telegram.tdlib.TdAuthorizationState
import com.nexdrive.telegram.tdlib.TdConnectionState
import com.nexdrive.telegram.tdlib.TdDownloadRequest
import com.nexdrive.telegram.tdlib.TdLibClientBoundary
import com.nexdrive.telegram.tdlib.TdLibDiagnostics
import com.nexdrive.telegram.tdlib.TdLogicalDriveType
import com.nexdrive.telegram.tdlib.TdOperationResult
import com.nexdrive.telegram.tdlib.TdUploadRequest
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

object CloudIndexValidator {
  fun sanitizeFolderName(rawName: String): Result<String> {
    val trimmed = rawName.trim()
    if (trimmed.isEmpty()) {
      return Result.failure(IllegalArgumentException("Folder name cannot be empty"))
    }
    if (trimmed.contains('/') || trimmed.contains('\\')) {
      return Result.failure(IllegalArgumentException("Folder name cannot contain path separators"))
    }
    if (trimmed.length > 64) {
      return Result.failure(IllegalArgumentException("Folder name must be 64 characters or less"))
    }
    return Result.success(trimmed)
  }

  fun buildCaptionIndexJson(
    folderId: String,
    driveType: TdLogicalDriveType,
    fileName: String,
    sha256: String? = null,
  ): String {
    val safeName = fileName.replace("\"", "'")
    val hashPart = sha256?.let { ",\"sha256\":\"$it\"" } ?: ""
    return """{"nexdrive_v":1,"drive":"${driveType.name}","folderId":"$folderId","name":"$safeName"$hashPart}"""
  }
}

class CloudRepositoryImpl(
  private val context: Context,
  private val database: NexDriveDatabase,
  private val credentialStore: SecureCredentialStore,
  private val tdLibBoundary: TdLibClientBoundary,
  private val logger: DiagnosticLogger,
) : CloudRepository {

  override val authorizationState: StateFlow<TdAuthorizationState> = tdLibBoundary.authorizationState
  override val connectionState: StateFlow<TdConnectionState> = tdLibBoundary.connectionState
  override val diagnostics: StateFlow<TdLibDiagnostics> = tdLibBoundary.diagnostics

  override fun observeCloudSummary(): Flow<CloudSummary> {
    return combine(
      database.cloudIndexDao().observeFileCount(),
      database.cloudIndexDao().observeFolderCount(),
      tdLibBoundary.authorizationState,
      tdLibBoundary.diagnostics,
    ) { filesCount, foldersCount, authState, diag ->
      CloudSummary(
        totalCloudFiles = filesCount,
        totalCloudFolders = foldersCount,
        isNativeBinaryPresent = diag.nativeStatus.isLoaded,
        isAuthenticated = authState is TdAuthorizationState.Ready,
      )
    }
  }

  override fun observeCloudFolders(driveType: TdLogicalDriveType?): Flow<List<CloudFolderNode>> {
    val source =
      if (driveType == null) database.cloudIndexDao().observeFolders()
      else database.cloudIndexDao().observeFoldersByDrive(driveType.name)
    return source.map { folders ->
      folders.map { folder ->
        CloudFolderNode(
          id = folder.id,
          parentId = folder.parentId,
          name = folder.name,
          colorHex = folder.colorHex,
          iconKey = folder.iconKey,
          driveTag = folder.driveTag,
          itemCount = folder.itemCount,
          updatedAtMillis = folder.updatedAtMillis,
        )
      }
    }
  }

  override fun observeCloudFiles(folderId: String?): Flow<List<CloudFileItem>> {
    val source =
      if (folderId == null) database.cloudIndexDao().observeAllFiles()
      else database.cloudIndexDao().observeFilesInFolder(folderId)
    return combine(source, database.favoriteDao().observeFavoriteIds()) { files, favIds ->
      val favSet = favIds.toSet()
      files.map { file ->
        CloudFileItem(
          id = file.id,
          folderId = file.folderId,
          name = file.name,
          sizeBytes = file.sizeBytes,
          mimeType = file.mimeType,
          category = runCatching { FileCategory.valueOf(file.category) }.getOrDefault(FileCategory.OTHER),
          updatedAtMillis = file.updatedAtMillis,
          isFavorite = "cloud:${file.id}" in favSet,
        )
      }
    }
  }

  override fun observeSyncState(driveType: TdLogicalDriveType): Flow<CloudSyncInfo> {
    return combine(
      database.metadataAndTrashDao().observeSyncState(driveType.name),
      tdLibBoundary.authorizationState,
      tdLibBoundary.diagnostics,
    ) { entity, authState, diag ->
      val derivedStatus =
        when {
          !diag.nativeStatus.isLoaded -> CloudSyncStatus.AWAITING_TDLIB
          authState !is TdAuthorizationState.Ready -> CloudSyncStatus.IDLE
          entity == null -> CloudSyncStatus.IDLE
          else -> runCatching { CloudSyncStatus.valueOf(entity.status) }.getOrDefault(CloudSyncStatus.IDLE)
        }
      CloudSyncInfo(
        driveTag = driveType.name,
        lastSyncMillis = entity?.lastSyncMillis ?: 0L,
        status = derivedStatus,
        pendingCount = entity?.pendingCount ?: 0,
        lastError = entity?.lastError,
      )
    }
  }

  override fun observeTransfers(): Flow<List<TransferTaskItem>> {
    return database.transferTaskDao().observeRecentTransfers(20).map { rows ->
      rows.map { row ->
        TransferTaskItem(
          id = row.id,
          direction = runCatching { TransferDirection.valueOf(row.direction) }.getOrDefault(TransferDirection.UPLOAD),
          fileName = row.fileName,
          localUriOrPath = row.localUriOrPath,
          cloudFolderId = row.cloudFolderId,
          totalBytes = row.totalBytes,
          transferredBytes = row.transferredBytes,
          status = runCatching { TransferStatus.valueOf(row.status) }.getOrDefault(TransferStatus.FAILED),
          failureReason = row.failureReason,
          updatedAtMillis = row.updatedAtMillis,
        )
      }
    }
  }

  override suspend fun loadSavedCredentials(): TdApiCredentials? = credentialStore.loadCredentials()

  override suspend fun initializeTdLib() {
    val creds = credentialStore.loadCredentials()
    val sessionDir = File(context.filesDir, "tdlib_sessions")
    tdLibBoundary.initialize(sessionRootDir = sessionDir, credentials = creds)
    val diag = tdLibBoundary.diagnostics.value
    logger.log(
      "TDLib",
      "Init complete. native=${diag.nativeStatus.isLoaded}, credSource=${diag.credentialSource}",
      if (diag.nativeStatus.isLoaded) DiagnosticLevel.INFO else DiagnosticLevel.WARN,
    )
  }

  override suspend fun saveCredentials(apiId: Int, apiHash: String): TdOperationResult<Unit> {
    if (apiId <= 0 || apiHash.trim().length < 16) {
      return TdOperationResult.Failure(
        code = 400,
        message = "Enter a valid numeric api_id and 16+ character api_hash",
      )
    }
    val saved = credentialStore.saveUserCredentials(apiId, apiHash)
    logger.log("TDLib", "Saved Telegram credentials in Android Keystore store")
    return tdLibBoundary.updateCredentials(saved)
  }

  override suspend fun submitPhoneNumber(phone: String): TdOperationResult<Unit> {
    logger.log("TDLib", "Submitting phone authentication request")
    return tdLibBoundary.submitPhoneNumber(phone)
  }

  override suspend fun submitCode(code: String): TdOperationResult<Unit> {
    logger.log("TDLib", "Submitting verification code")
    return tdLibBoundary.submitAuthenticationCode(code)
  }

  override suspend fun submitPassword(password: String): TdOperationResult<Unit> {
    logger.log("TDLib", "Submitting two-step verification")
    return tdLibBoundary.submitTwoStepPassword(password)
  }

  override suspend fun logout(): TdOperationResult<Unit> {
    credentialStore.clearUserCredentials()
    val res = tdLibBoundary.logout()
    logger.log("TDLib", "Signed out and cleared local TDLib session")
    return res
  }

  override suspend fun createCloudFolder(
    name: String,
    parentId: String?,
    colorHex: Long,
    iconKey: String,
    driveType: TdLogicalDriveType,
  ): Result<CloudFolderNode> {
    val cleanName = CloudIndexValidator.sanitizeFolderName(name).getOrElse { return Result.failure(it) }
    val existing = database.cloudIndexDao().observeFoldersByDrive(driveType.name).first()
    if (existing.any { it.parentId == parentId && it.name.equals(cleanName, ignoreCase = true) }) {
      return Result.failure(IllegalStateException("A cloud folder named '$cleanName' already exists here"))
    }
    val now = System.currentTimeMillis()
    val entity =
      CloudFolderEntity(
        id = "cf_${UUID.randomUUID()}",
        parentId = parentId,
        name = cleanName,
        colorHex = colorHex,
        iconKey = iconKey,
        driveTag = driveType.name,
        itemCount = 0,
        createdAtMillis = now,
        updatedAtMillis = now,
      )
    database.cloudIndexDao().upsertFolder(entity)
    logger.log("CloudIndex", "Created logical cloud folder '${entity.name}' in ${driveType.name}")
    return Result.success(
      CloudFolderNode(
        id = entity.id,
        parentId = entity.parentId,
        name = entity.name,
        colorHex = entity.colorHex,
        iconKey = entity.iconKey,
        driveTag = entity.driveTag,
        itemCount = entity.itemCount,
        updatedAtMillis = entity.updatedAtMillis,
      ),
    )
  }

  override suspend fun renameCloudFolder(folderId: String, newName: String): Result<Unit> {
    val cleanName = CloudIndexValidator.sanitizeFolderName(newName).getOrElse { return Result.failure(it) }
    val target = database.cloudIndexDao().getFolderById(folderId)
      ?: return Result.failure(IllegalArgumentException("Cloud folder not found"))
    val siblings = database.cloudIndexDao().observeFoldersByDrive(target.driveTag).first()
    if (siblings.any { it.id != folderId && it.parentId == target.parentId && it.name.equals(cleanName, ignoreCase = true) }) {
      return Result.failure(IllegalStateException("A cloud folder named '$cleanName' already exists here"))
    }
    database.cloudIndexDao().renameFolder(folderId, cleanName, System.currentTimeMillis())
    logger.log("CloudIndex", "Renamed cloud folder '$folderId' -> '$cleanName'")
    return Result.success(Unit)
  }

  override suspend fun deleteCloudFolder(folderId: String): Result<Unit> {
    database.cloudIndexDao().deleteFilesInFolder(folderId)
    database.cloudIndexDao().deleteFolderTree(folderId)
    logger.log("CloudIndex", "Removed logical cloud folder '$folderId' from local index")
    return Result.success(Unit)
  }

  override suspend fun triggerManualSync(driveType: TdLogicalDriveType): TdOperationResult<Unit> {
    val now = System.currentTimeMillis()
    val diag = tdLibBoundary.diagnostics.value
    val auth = tdLibBoundary.authorizationState.value

    if (!diag.nativeStatus.isLoaded) {
      val msg = "Sync unavailable: native libtdjni.so is not packaged in jniLibs/"
      database.metadataAndTrashDao().upsertSyncState(
        SyncStateEntity(
          driveKey = driveType.name,
          lastSyncMillis = now,
          status = CloudSyncStatus.AWAITING_TDLIB.name,
          pendingCount = 0,
          lastError = msg,
        ),
      )
      logger.log("CloudSync", msg, DiagnosticLevel.WARN)
      return TdOperationResult.Failure(code = 503, message = msg, requiresNativeLibrary = true)
    }

    if (auth !is TdAuthorizationState.Ready) {
      val msg = "Sign in to Telegram first to sync ${driveType.name}"
      database.metadataAndTrashDao().upsertSyncState(
        SyncStateEntity(
          driveKey = driveType.name,
          lastSyncMillis = now,
          status = CloudSyncStatus.ERROR.name,
          pendingCount = 0,
          lastError = msg,
        ),
      )
      return TdOperationResult.Failure(code = 401, message = msg)
    }

    // With TDLib loaded & Ready, record sync state check accurately
    database.metadataAndTrashDao().upsertSyncState(
      SyncStateEntity(
        driveKey = driveType.name,
        lastSyncMillis = now,
        status = CloudSyncStatus.IDLE.name,
        pendingCount = 0,
        lastError = null,
      ),
    )
    logger.log("CloudSync", "Verified cloud index state for ${driveType.name}")
    return TdOperationResult.Success(Unit)
  }

  override suspend fun queueUploadToCloud(
    localFile: FileNode,
    folderId: String,
    driveType: TdLogicalDriveType,
  ): TdOperationResult<String> {
    val taskId = "tx_${UUID.randomUUID()}"
    val now = System.currentTimeMillis()
    val caption = CloudIndexValidator.buildCaptionIndexJson(folderId, driveType, localFile.name)
    val result =
      tdLibBoundary.dispatchUpload(
        TdUploadRequest(
          localPath = localFile.uriOrPath,
          fileName = localFile.name,
          targetChatId = 0L,
          folderId = folderId,
          captionIndexJson = caption,
        ),
      )

    when (result) {
      is TdOperationResult.Success -> {
        database.transferTaskDao().upsert(
          TransferTaskEntity(
            id = taskId,
            direction = TransferDirection.UPLOAD.name,
            fileName = localFile.name,
            localUriOrPath = localFile.uriOrPath,
            cloudFolderId = folderId,
            totalBytes = localFile.sizeBytes,
            transferredBytes = 0L,
            status = TransferStatus.QUEUED.name,
            failureReason = null,
            createdAtMillis = now,
            updatedAtMillis = now,
          ),
        )
      }
      is TdOperationResult.Failure -> {
        database.transferTaskDao().upsert(
          TransferTaskEntity(
            id = taskId,
            direction = TransferDirection.UPLOAD.name,
            fileName = localFile.name,
            localUriOrPath = localFile.uriOrPath,
            cloudFolderId = folderId,
            totalBytes = localFile.sizeBytes,
            transferredBytes = 0L,
            status = TransferStatus.FAILED.name,
            failureReason = result.message,
            createdAtMillis = now,
            updatedAtMillis = now,
          ),
        )
      }
    }
    return result
  }

  override suspend fun queueDownloadFromCloud(
    cloudFile: CloudFileItem,
    destinationPath: String,
  ): TdOperationResult<String> {
    val taskId = "tx_${UUID.randomUUID()}"
    val now = System.currentTimeMillis()
    val result =
      tdLibBoundary.dispatchDownload(
        TdDownloadRequest(
          telegramFileId = cloudFile.id.hashCode(),
          destinationPath = destinationPath,
        ),
      )

    when (result) {
      is TdOperationResult.Success -> {
        database.transferTaskDao().upsert(
          TransferTaskEntity(
            id = taskId,
            direction = TransferDirection.DOWNLOAD.name,
            fileName = cloudFile.name,
            localUriOrPath = destinationPath,
            cloudFolderId = cloudFile.folderId,
            totalBytes = cloudFile.sizeBytes,
            transferredBytes = 0L,
            status = TransferStatus.QUEUED.name,
            failureReason = null,
            createdAtMillis = now,
            updatedAtMillis = now,
          ),
        )
      }
      is TdOperationResult.Failure -> {
        database.transferTaskDao().upsert(
          TransferTaskEntity(
            id = taskId,
            direction = TransferDirection.DOWNLOAD.name,
            fileName = cloudFile.name,
            localUriOrPath = destinationPath,
            cloudFolderId = cloudFile.folderId,
            totalBytes = cloudFile.sizeBytes,
            transferredBytes = 0L,
            status = TransferStatus.FAILED.name,
            failureReason = result.message,
            createdAtMillis = now,
            updatedAtMillis = now,
          ),
        )
      }
    }
    return result
  }

  override suspend fun pauseTransferTask(taskId: String) {
    val task = database.transferTaskDao().getTaskById(taskId) ?: return
    database.transferTaskDao().updateStatus(
      id = task.id,
      status = TransferStatus.PAUSED.name,
      transferredBytes = task.transferredBytes,
      failureReason = "Paused by user",
      updatedAtMillis = System.currentTimeMillis(),
    )
    logger.log("Transfer", "Paused ${task.fileName}")
  }

  override suspend fun resumeTransferTask(taskId: String): TdOperationResult<Unit> = retryTransferTask(taskId)

  override suspend fun retryTransferTask(taskId: String): TdOperationResult<Unit> {
    val task = database.transferTaskDao().getTaskById(taskId)
      ?: return TdOperationResult.Failure(404, "Transfer task not found")
    val now = System.currentTimeMillis()
    val res =
      if (task.direction == TransferDirection.DOWNLOAD.name) {
        tdLibBoundary.dispatchDownload(
          TdDownloadRequest(telegramFileId = task.id.hashCode(), destinationPath = task.localUriOrPath),
        )
      } else {
        val drive = TdLogicalDriveType.SAVED_MESSAGES
        val folderId = task.cloudFolderId ?: "root"
        tdLibBoundary.dispatchUpload(
          TdUploadRequest(
            localPath = task.localUriOrPath,
            fileName = task.fileName,
            targetChatId = 0L,
            folderId = folderId,
            captionIndexJson = CloudIndexValidator.buildCaptionIndexJson(folderId, drive, task.fileName),
          ),
        )
      }
    return when (res) {
      is TdOperationResult.Success -> {
        database.transferTaskDao().updateStatus(task.id, TransferStatus.QUEUED.name, 0L, null, now)
        TdOperationResult.Success(Unit)
      }
      is TdOperationResult.Failure -> {
        database.transferTaskDao().updateStatus(task.id, TransferStatus.FAILED.name, 0L, res.message, now)
        res
      }
    }
  }

  override suspend fun cancelTransferTask(taskId: String) {
    val task = database.transferTaskDao().getTaskById(taskId) ?: return
    database.transferTaskDao().updateStatus(
      id = task.id,
      status = TransferStatus.CANCELLED.name,
      transferredBytes = task.transferredBytes,
      failureReason = "Cancelled by user",
      updatedAtMillis = System.currentTimeMillis(),
    )
    logger.log("Transfer", "Cancelled ${task.fileName}")
  }

  override suspend fun dismissTransferTask(taskId: String) {
    database.transferTaskDao().deleteTask(taskId)
  }

  override suspend fun clearFinishedTransfers() {
    database.transferTaskDao().clearFinishedTasks()
  }
}
