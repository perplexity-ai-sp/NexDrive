package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.example.core.common.DiagnosticLevel
import com.example.core.common.DiagnosticLogger
import com.example.core.common.FileCategoryClassifier
import com.example.core.database.CloudFileEntity
import com.example.core.database.CloudFolderEntity
import com.example.core.database.FavoriteEntity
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
import com.example.domain.PreferencesRepository
import com.example.domain.TransferDirection
import com.example.domain.TransferStatus
import com.example.domain.TransferTaskItem
import com.nexdrive.telegram.tdlib.TdApiCredentials
import com.nexdrive.telegram.tdlib.TdAuthorizationState
import com.nexdrive.telegram.tdlib.TdChannelInfo
import com.nexdrive.telegram.tdlib.TdChatSummary
import com.nexdrive.telegram.tdlib.TdConnectionState
import com.nexdrive.telegram.tdlib.TdDownloadRequest
import com.nexdrive.telegram.tdlib.TdLibClientBoundary
import com.nexdrive.telegram.tdlib.TdLibDiagnostics
import com.nexdrive.telegram.tdlib.TdLogicalDriveType
import com.nexdrive.telegram.tdlib.TdMessageSendEvent
import com.nexdrive.telegram.tdlib.TdOperationResult
import com.nexdrive.telegram.tdlib.TdUploadRequest
import com.nexdrive.telegram.tdlib.TdUploadResult
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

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
  private val preferencesRepository: PreferencesRepository,
  private val logger: DiagnosticLogger,
) : CloudRepository {

  private data class ActiveUploadTrack(
    val taskId: String,
    val cloudFileId: String,
    val folderId: String,
    val stagedFilePath: String?,
    val stagedThumbPath: String?,
    val totalBytes: Long,
  )

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val stagingDir = File(context.filesDir, "tdlib_staging").apply { mkdirs() }
  private val thumbsDir = File(context.filesDir, "cloud_thumbs").apply { mkdirs() }
  private val activeByTdFileId = ConcurrentHashMap<Int, ActiveUploadTrack>()
  private val activeByMessageKey = ConcurrentHashMap<String, ActiveUploadTrack>()
  private val earlySendEvents = ConcurrentHashMap<String, TdMessageSendEvent>()
  private val lastProgressPersistMs = ConcurrentHashMap<String, Long>()
  private val syncMutex = Mutex()
  @Volatile
  private var lastAutoSyncedUserId: Long = 0L
  @Volatile
  private var lastSuccessfulSyncAtMs: Long = 0L
  @Volatile
  private var lastSuccessfulSyncDrive: TdLogicalDriveType? = null

  init {
    scope.launch {
      pruneStaleStagingFiles()
    }

    scope.launch {
      tdLibBoundary.authorizationState.collect { authState ->
        if (authState is TdAuthorizationState.Ready && authState.userId != 0L) {
          val switched = preferencesRepository.syncTelegramAccount(authState.userId)
          if (switched) {
            logger.log("CloudChannel", "Detected different Telegram account; reset previous channel link")
          }
          val isNewLoginUser = lastAutoSyncedUserId != authState.userId
          if (isNewLoginUser) {
            lastAutoSyncedUserId = authState.userId
            val activeDrive = runCatching { preferencesRepository.preferences.first().activeCloudDrive }
              .getOrDefault(TdLogicalDriveType.SAVED_MESSAGES)
            val ageMs = System.currentTimeMillis() - lastSuccessfulSyncAtMs
            val hasCachedFiles = runCatching { database.cloudIndexDao().observeFileCount().first() > 0 }.getOrDefault(false)
            if (!hasCachedFiles || lastSuccessfulSyncDrive != activeDrive || ageMs > 120_000L) {
              runCatching { triggerManualSync(activeDrive) }
            }
          }
        } else if (authState !is TdAuthorizationState.Ready) {
          lastAutoSyncedUserId = 0L
        }
      }
    }

    scope.launch {
      tdLibBoundary.uploadProgressEvents.collect { event ->
        val track = activeByTdFileId[event.telegramFileId] ?: return@collect
        val now = System.currentTimeMillis()
        val lastWrite = lastProgressPersistMs[track.taskId] ?: 0L
        if (!event.isUploadingCompleted && now - lastWrite < 250L) {
          return@collect
        }
        lastProgressPersistMs[track.taskId] = now
        val existingTask = database.transferTaskDao().getTaskById(track.taskId)
        if (existingTask != null && existingTask.status != TransferStatus.FAILED.name && existingTask.status != TransferStatus.CANCELLED.name) {
          val total = track.totalBytes.coerceAtLeast(event.totalBytes)
          val bytes = if (event.isUploadingCompleted && total > 0L) total else event.uploadedBytes.coerceAtMost(total.coerceAtLeast(event.uploadedBytes))
          val nextStatus = if (event.isUploadingCompleted) TransferStatus.COMPLETED.name else TransferStatus.RUNNING.name
          database.transferTaskDao().updateStatus(
            id = track.taskId,
            status = nextStatus,
            transferredBytes = bytes,
            failureReason = null,
            updatedAtMillis = now,
          )
        }
      }
    }

    scope.launch {
      tdLibBoundary.messageSendEvents.collect { event ->
        val key = "${event.chatId}_${event.oldMessageId}"
        val track = activeByMessageKey.remove(key) ?: activeByTdFileId.remove(event.telegramFileId)
        if (track == null) {
          if (earlySendEvents.size > 64) earlySendEvents.clear()
          earlySendEvents[key] = event
          return@collect
        }
        activeByTdFileId.remove(event.telegramFileId)
        lastProgressPersistMs.remove(track.taskId)
        reconcileMessageSendEvent(track, event)
      }
    }
  }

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
          telegramChatId = file.telegramChatId,
          telegramMessageId = file.telegramMessageId,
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

  override suspend fun reconnectTdLib(): TdOperationResult<Unit> {
    logger.log("TDLib", "Reconnecting TDLib session")
    return tdLibBoundary.reconnect()
  }

  override fun clearRecoverableAuthError() {
    tdLibBoundary.resetRecoverableError()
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

  override suspend fun submitEmailAddress(email: String): TdOperationResult<Unit> {
    logger.log("TDLib", "Submitting email address for authentication")
    return tdLibBoundary.submitEmailAddress(email)
  }

  override suspend fun submitEmailCode(code: String): TdOperationResult<Unit> {
    logger.log("TDLib", "Submitting email verification code")
    return tdLibBoundary.submitEmailCode(code)
  }

  override suspend fun submitCode(code: String): TdOperationResult<Unit> {
    logger.log("TDLib", "Submitting verification code")
    return tdLibBoundary.submitAuthenticationCode(code)
  }

  override suspend fun submitPassword(password: String): TdOperationResult<Unit> {
    logger.log("TDLib", "Submitting two-step verification")
    return tdLibBoundary.submitTwoStepPassword(password)
  }

  override suspend fun registerUser(firstName: String, lastName: String): TdOperationResult<Unit> {
    logger.log("TDLib", "Submitting Telegram user registration")
    return tdLibBoundary.registerUser(firstName, lastName)
  }

  override suspend fun logout(): TdOperationResult<Unit> {
    activeByTdFileId.clear()
    activeByMessageKey.clear()
    earlySendEvents.clear()
    lastProgressPersistMs.clear()
    lastAutoSyncedUserId = 0L
    runCatching { stagingDir.listFiles()?.forEach { it.delete() } }
    runCatching { thumbsDir.listFiles()?.forEach { it.delete() } }
    preferencesRepository.clearPrivateChannel()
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

  override suspend fun createPrivateChannel(
    title: String,
    description: String,
  ): TdOperationResult<TdChannelInfo> {
    val res = tdLibBoundary.createPrivateChannel(title = title, description = description)
    if (res is TdOperationResult.Success) {
      preferencesRepository.setPrivateChannel(res.data.chatId, res.data.title)
      logger.log("CloudChannel", "Created & linked private Telegram channel '${res.data.title}'")
    } else if (res is TdOperationResult.Failure) {
      logger.log("CloudChannel", "Create private channel failed: ${res.message}", DiagnosticLevel.WARN)
    }
    return res
  }

  override suspend fun listPrivateChannels(): TdOperationResult<List<TdChannelInfo>> {
    return tdLibBoundary.listPrivateChannels()
  }

  override suspend fun listAvailableConversations(): TdOperationResult<List<TdChatSummary>> {
    return tdLibBoundary.listAvailableConversations()
  }

  override suspend fun toggleCloudFavorite(cloudFile: CloudFileItem) {
    val key = "cloud:${cloudFile.id}"
    if (database.favoriteDao().isFavorite(key)) {
      database.favoriteDao().remove(key)
    } else {
      database.favoriteDao().upsert(
        FavoriteEntity(
          itemId = key,
          name = cloudFile.name,
          uriOrPath = "tg://${cloudFile.telegramChatId}/${cloudFile.telegramMessageId}",
          parentUriOrPath = cloudFile.folderId,
          isDirectory = false,
          sizeBytes = cloudFile.sizeBytes,
          mimeType = cloudFile.mimeType,
          category = cloudFile.category.name,
          source = com.example.domain.FileSource.TELEGRAM_CLOUD.name,
          addedAtMillis = System.currentTimeMillis(),
        ),
      )
    }
  }

  override fun cloudThumbnailFileFor(chatId: Long, messageId: Long): File {
    thumbsDir.mkdirs()
    return File(thumbsDir, "${chatId}_${messageId}.jpg")
  }

  override suspend fun triggerManualSync(driveType: TdLogicalDriveType): TdOperationResult<Unit> =
    syncMutex.withLock {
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
        return@withLock TdOperationResult.Failure(code = 503, message = msg, requiresNativeLibrary = true)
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
        return@withLock TdOperationResult.Failure(code = 401, message = msg)
      }

      database.metadataAndTrashDao().upsertSyncState(
        SyncStateEntity(
          driveKey = driveType.name,
          lastSyncMillis = now,
          status = CloudSyncStatus.SYNCING.name,
          pendingCount = 0,
          lastError = null,
        ),
      )

      val targetChatId =
        when (val chatRes = resolveTargetChatId(driveType)) {
          is TdOperationResult.Success -> chatRes.data
          is TdOperationResult.Failure -> {
            database.metadataAndTrashDao().upsertSyncState(
              SyncStateEntity(
                driveKey = driveType.name,
                lastSyncMillis = now,
                status = CloudSyncStatus.IDLE.name,
                pendingCount = 0,
                lastError = null,
              ),
            )
            return@withLock TdOperationResult.Success(Unit)
          }
        }

      val historyRes = tdLibBoundary.syncChatHistory(targetChatId = targetChatId, limit = 100)
      if (historyRes is TdOperationResult.Failure) {
        database.metadataAndTrashDao().upsertSyncState(
          SyncStateEntity(
            driveKey = driveType.name,
            lastSyncMillis = System.currentTimeMillis(),
            status = CloudSyncStatus.ERROR.name,
            pendingCount = 0,
            lastError = historyRes.message,
          ),
        )
        logger.log("CloudSync", "Sync failed: ${historyRes.message}", DiagnosticLevel.WARN)
        return@withLock historyRes
      }

      val syncedMessages = (historyRes as TdOperationResult.Success).data
      val defaultRootId = if (driveType == TdLogicalDriveType.PRIVATE_CHANNEL) "root_channel" else "root"
      val existingFiles = database.cloudIndexDao().observeAllFiles().first()
      val existingByRef =
        existingFiles
          .filter { it.telegramChatId != 0L && it.telegramMessageId != 0L }
          .associateBy { it.telegramChatId to it.telegramMessageId }
      val validFolderIds =
        database.cloudIndexDao().observeFoldersByDrive(driveType.name).first().map { it.id }.toSet()

      val touchedFolderIds = mutableSetOf<String>()
      val upserts = mutableListOf<CloudFileEntity>()
      for (msg in syncedMessages) {
        val existing = existingByRef[msg.chatId to msg.messageId]
        val parsedCaption = parseCaptionMetadata(msg.caption)
        val resolvedFolderId =
          when {
            existing != null -> existing.folderId
            parsedCaption.folderId != null && parsedCaption.folderId in validFolderIds -> parsedCaption.folderId
            else -> defaultRootId
          }
        val resolvedName = parsedCaption.fileName?.ifBlank { null } ?: msg.fileName
        val entityId = existing?.id ?: "tg_${msg.chatId}_${msg.messageId}"
        upserts.add(
          CloudFileEntity(
            id = entityId,
            folderId = resolvedFolderId,
            telegramChatId = msg.chatId,
            telegramMessageId = msg.messageId,
            name = resolvedName,
            sizeBytes = msg.sizeBytes.coerceAtLeast(existing?.sizeBytes ?: 0L),
            mimeType = msg.mimeType,
            category = FileCategoryClassifier.classify(resolvedName).name,
            sha256 = parsedCaption.sha256 ?: existing?.sha256,
            updatedAtMillis = msg.dateMillis,
          ),
        )
        if (!resolvedFolderId.startsWith("root")) {
          touchedFolderIds.add(resolvedFolderId)
        }
      }

      if (upserts.isNotEmpty()) {
        database.cloudIndexDao().upsertFiles(upserts)
        touchedFolderIds.forEach { syncFolderItemCount(it) }
      }

      // Fetch missing thumbnails for synced media/documents (bounded to 10 per sync to avoid post-login RPC burst)
      var thumbsFetched = 0
      for (msg in syncedMessages) {
        if (thumbsFetched >= 10) break
        if (msg.thumbnailFileId == 0) continue
        val thumbDest = cloudThumbnailFileFor(msg.chatId, msg.messageId)
        if (!thumbDest.exists() || thumbDest.length() == 0L) {
          val dl = tdLibBoundary.downloadThumbnail(msg.thumbnailFileId, thumbDest.absolutePath)
          if (dl is TdOperationResult.Success) {
            thumbsFetched++
          }
        }
      }

      val completedAt = System.currentTimeMillis()
      lastSuccessfulSyncAtMs = completedAt
      lastSuccessfulSyncDrive = driveType
      database.metadataAndTrashDao().upsertSyncState(
        SyncStateEntity(
          driveKey = driveType.name,
          lastSyncMillis = completedAt,
          status = CloudSyncStatus.IDLE.name,
          pendingCount = 0,
          lastError = null,
        ),
      )
      logger.log("CloudSync", "Synced ${upserts.size} items (${thumbsFetched} thumbnails) for ${driveType.name}")
      TdOperationResult.Success(Unit)
    }

  override suspend fun uploadContentUris(
    uris: List<Uri>,
    folderId: String,
    driveType: TdLogicalDriveType,
  ): TdOperationResult<Int> {
    if (uris.isEmpty()) return TdOperationResult.Failure(400, "No files selected")
    if (tdLibBoundary.authorizationState.value !is TdAuthorizationState.Ready) {
      return TdOperationResult.Failure(401, "Connect your Telegram account first")
    }
    val targetChatId =
      when (val chatRes = resolveTargetChatId(driveType)) {
        is TdOperationResult.Success -> chatRes.data
        is TdOperationResult.Failure -> return chatRes
      }

    var uploadedCount = 0
    var lastError = "Failed to upload selected file(s)"
    for (uri in uris) {
      runCatching {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      val taskId = "tx_${UUID.randomUUID()}"
      val staged = stageUriToTempFile(uri = uri, taskIdPrefix = taskId)
      if (staged.isFailure) {
        val msg = staged.exceptionOrNull()?.message ?: "Selected file is empty or unreadable"
        lastError = msg
        val fallbackDisplay = queryUriDisplayName(uri) ?: "upload_file"
        recordFailedUploadTask(
          fileName = fallbackDisplay,
          localPath = uri.toString(),
          folderId = folderId,
          sizeBytes = 0L,
          message = msg,
          taskId = taskId,
        )
        continue
      }
      val meta = staged.getOrThrow()
      val res =
        performUploadDispatch(
          existingTaskId = taskId,
          dispatchLocalPath = meta.stagedFile.absolutePath,
          persistentSourcePath = uri.toString(),
          stagedFilePath = meta.stagedFile.absolutePath,
          displayName = meta.displayName,
          mimeType = meta.mimeType,
          sizeBytes = meta.sizeBytes,
          folderId = folderId,
          driveType = driveType,
          targetChatId = targetChatId,
        )
      when (res) {
        is TdOperationResult.Success -> uploadedCount++
        is TdOperationResult.Failure -> {
          // Keep the staged file under taskId so Retry works even if the temporary photo-picker grant expires.
          lastError = res.message
        }
      }
    }

    return if (uploadedCount > 0) {
      TdOperationResult.Success(uploadedCount)
    } else {
      TdOperationResult.Failure(500, lastError)
    }
  }

  override suspend fun queueUploadToCloud(
    localFile: FileNode,
    folderId: String,
    driveType: TdLogicalDriveType,
  ): TdOperationResult<String> {
    if (tdLibBoundary.authorizationState.value !is TdAuthorizationState.Ready) {
      return TdOperationResult.Failure(401, "Connect your Telegram account first")
    }
    val targetChatId =
      when (val chatRes = resolveTargetChatId(driveType)) {
        is TdOperationResult.Success -> chatRes.data
        is TdOperationResult.Failure -> return chatRes
      }

    val taskId = "tx_${UUID.randomUUID()}"
    val (dispatchPath, stagedPath, actualSize) =
      if (localFile.uriOrPath.startsWith("content://")) {
        val staged = stageUriToTempFile(Uri.parse(localFile.uriOrPath), fallbackName = localFile.name, taskIdPrefix = taskId)
        if (staged.isFailure) {
          val msg = staged.exceptionOrNull()?.message ?: "Selected file is empty or unreadable"
          recordFailedUploadTask(localFile.name, localFile.uriOrPath, folderId, localFile.sizeBytes, msg, taskId)
          return TdOperationResult.Failure(500, msg)
        }
        val meta = staged.getOrThrow()
        Triple(meta.stagedFile.absolutePath, meta.stagedFile.absolutePath, meta.sizeBytes)
      } else {
        val f = File(localFile.uriOrPath)
        if (!f.exists() || !f.isFile || !f.canRead() || f.length() <= 0L) {
          val msg = "Selected file is empty or unreadable"
          recordFailedUploadTask(localFile.name, localFile.uriOrPath, folderId, localFile.sizeBytes, msg, taskId)
          return TdOperationResult.Failure(404, msg)
        }
        Triple(f.absolutePath, null, f.length())
      }

    return performUploadDispatch(
      existingTaskId = taskId,
      dispatchLocalPath = dispatchPath,
      persistentSourcePath = localFile.uriOrPath,
      stagedFilePath = stagedPath,
      displayName = localFile.name,
      mimeType = localFile.mimeType,
      sizeBytes = actualSize,
      folderId = folderId,
      driveType = driveType,
      targetChatId = targetChatId,
    )
  }

  private suspend fun performUploadDispatch(
    existingTaskId: String = "tx_${UUID.randomUUID()}",
    dispatchLocalPath: String,
    persistentSourcePath: String,
    stagedFilePath: String?,
    displayName: String,
    mimeType: String,
    sizeBytes: Long,
    folderId: String,
    driveType: TdLogicalDriveType,
    targetChatId: Long,
  ): TdOperationResult<String> {
    val taskId = existingTaskId
    val stagedCheck = File(dispatchLocalPath)
    if (!stagedCheck.exists() || !stagedCheck.isFile || !stagedCheck.canRead() || stagedCheck.length() <= 0L) {
      val msg = "Selected file is empty or unreadable"
      recordFailedUploadTask(displayName, persistentSourcePath, folderId, sizeBytes, msg, taskId)
      return TdOperationResult.Failure(404, msg)
    }
    val cloudFileId = "cf_item_${UUID.randomUUID()}"
    val now = System.currentTimeMillis()
    val caption = CloudIndexValidator.buildCaptionIndexJson(folderId, driveType, displayName)
    val thumbMeta = createUploadThumbnailFile(stagedCheck.absolutePath, mimeType, displayName, taskId)

    val result =
      tdLibBoundary.dispatchUploadDetailed(
        TdUploadRequest(
          localPath = stagedCheck.absolutePath,
          fileName = displayName,
          targetChatId = targetChatId,
          folderId = folderId,
          captionIndexJson = caption,
          thumbnailPath = thumbMeta?.first?.absolutePath,
          thumbnailWidth = thumbMeta?.second ?: 0,
          thumbnailHeight = thumbMeta?.third ?: 0,
        ),
      )

    return when (result) {
      is TdOperationResult.Success -> {
        val uploadResult = result.data
        val thumbFile = thumbMeta?.first
        if (thumbFile != null && thumbFile.exists() && uploadResult.chatId != 0L && uploadResult.messageId != 0L) {
          runCatching {
            thumbFile.copyTo(cloudThumbnailFileFor(uploadResult.chatId, uploadResult.messageId), overwrite = true)
          }
        }
        val category = FileCategoryClassifier.classify(displayName)
        database.cloudIndexDao().upsertFiles(
          listOf(
            CloudFileEntity(
              id = cloudFileId,
              folderId = folderId,
              telegramChatId = uploadResult.chatId,
              telegramMessageId = uploadResult.messageId,
              name = displayName,
              sizeBytes = sizeBytes,
              mimeType = mimeType,
              category = category.name,
              sha256 = null,
              updatedAtMillis = now,
            ),
          ),
        )
        syncFolderItemCount(folderId)

        val initialStatus =
          if (uploadResult.isUploadAlreadyCompleted) TransferStatus.COMPLETED.name
          else TransferStatus.RUNNING.name
        val initialBytes = if (uploadResult.isUploadAlreadyCompleted) sizeBytes else 0L

        database.transferTaskDao().upsert(
          TransferTaskEntity(
            id = taskId,
            direction = TransferDirection.UPLOAD.name,
            fileName = displayName,
            localUriOrPath = persistentSourcePath,
            cloudFolderId = folderId,
            totalBytes = sizeBytes,
            transferredBytes = initialBytes,
            status = initialStatus,
            failureReason = null,
            createdAtMillis = now,
            updatedAtMillis = now,
          ),
        )

        val track =
          ActiveUploadTrack(
            taskId = taskId,
            cloudFileId = cloudFileId,
            folderId = folderId,
            stagedFilePath = stagedFilePath,
            stagedThumbPath = thumbFile?.absolutePath,
            totalBytes = sizeBytes,
          )
        val msgKey = "${uploadResult.chatId}_${uploadResult.messageId}"
        val earlyEvent = earlySendEvents.remove(msgKey)
        if (earlyEvent != null) {
          reconcileMessageSendEvent(track, earlyEvent)
        } else if (uploadResult.isUploadAlreadyCompleted) {
          cleanupStagedFilesForTask(taskId, stagedFilePath)
        } else {
          if (uploadResult.telegramFileId != 0) {
            activeByTdFileId[uploadResult.telegramFileId] = track
          }
          activeByMessageKey[msgKey] = track
        }

        logger.log("CloudUpload", "Queued '$displayName' to ${driveType.name} (chat=${uploadResult.chatId})")
        TdOperationResult.Success(uploadResult.messageKey)
      }
      is TdOperationResult.Failure -> {
        thumbMeta?.first?.let { runCatching { it.delete() } }
        val friendlyMessage = formatUploadError(result.message)
        recordFailedUploadTask(displayName, persistentSourcePath, folderId, sizeBytes, friendlyMessage, taskId)
        logger.log("CloudUpload", "Failed '$displayName': $friendlyMessage", DiagnosticLevel.WARN)
        TdOperationResult.Failure(result.code, friendlyMessage, result.requiresNativeLibrary)
      }
    }
  }

  override suspend fun queueDownloadFromCloud(
    cloudFile: CloudFileItem,
    destinationPath: String,
  ): TdOperationResult<String> {
    val taskId = "tx_${UUID.randomUUID()}"
    val now = System.currentTimeMillis()
    database.transferTaskDao().upsert(
      TransferTaskEntity(
        id = taskId,
        direction = TransferDirection.DOWNLOAD.name,
        fileName = cloudFile.name,
        localUriOrPath = destinationPath,
        cloudFolderId = cloudFile.folderId,
        totalBytes = cloudFile.sizeBytes,
        transferredBytes = 0L,
        status = TransferStatus.RUNNING.name,
        failureReason = null,
        createdAtMillis = now,
        updatedAtMillis = now,
      ),
    )

    val result =
      tdLibBoundary.dispatchDownload(
        TdDownloadRequest(
          telegramFileId = cloudFile.id.hashCode(),
          destinationPath = destinationPath,
          chatId = cloudFile.telegramChatId,
          messageId = cloudFile.telegramMessageId,
        ),
      )

    when (result) {
      is TdOperationResult.Success -> {
        val outFile = File(result.data)
        val completedBytes = outFile.length().takeIf { it > 0L } ?: cloudFile.sizeBytes
        database.transferTaskDao().updateStatus(
          id = taskId,
          status = TransferStatus.COMPLETED.name,
          transferredBytes = completedBytes,
          failureReason = null,
          updatedAtMillis = System.currentTimeMillis(),
        )
        logger.log("CloudDownload", "Downloaded '${cloudFile.name}' to Downloads")
      }
      is TdOperationResult.Failure -> {
        database.transferTaskDao().updateStatus(
          id = taskId,
          status = TransferStatus.FAILED.name,
          transferredBytes = 0L,
          failureReason = result.message,
          updatedAtMillis = System.currentTimeMillis(),
        )
        logger.log("CloudDownload", "Download failed '${cloudFile.name}': ${result.message}", DiagnosticLevel.WARN)
      }
    }
    return result
  }

  override suspend fun deleteCloudFile(fileId: String): Result<Unit> {
    val entity = database.cloudIndexDao().getFileById(fileId)
    database.cloudIndexDao().deleteFile(fileId)
    if (entity != null) {
      syncFolderItemCount(entity.folderId)
    }
    logger.log("CloudIndex", "Removed cloud file '$fileId' from local index")
    return Result.success(Unit)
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
    if (tdLibBoundary.authorizationState.value !is TdAuthorizationState.Ready) {
      val msg = "Connect your Telegram account first"
      database.transferTaskDao().updateStatus(task.id, TransferStatus.FAILED.name, 0L, msg, now)
      return TdOperationResult.Failure(401, msg)
    }

    if (task.direction == TransferDirection.DOWNLOAD.name) {
      val matchingFiles =
        task.cloudFolderId?.let { database.cloudIndexDao().observeFilesInFolder(it).first() }
          ?: database.cloudIndexDao().observeAllFiles().first()
      val matched =
        matchingFiles.firstOrNull { it.name == task.fileName && it.telegramMessageId != 0L }
          ?: database.cloudIndexDao().observeAllFiles().first().firstOrNull {
            it.name == task.fileName && it.telegramMessageId != 0L
          }
      if (matched == null) {
        val msg = "Cloud file reference not found for download"
        database.transferTaskDao().updateStatus(task.id, TransferStatus.FAILED.name, 0L, msg, now)
        return TdOperationResult.Failure(404, msg)
      }
      database.transferTaskDao().updateStatus(task.id, TransferStatus.RUNNING.name, 0L, null, now)
      return when (
        val res =
          tdLibBoundary.dispatchDownload(
            TdDownloadRequest(
              telegramFileId = matched.id.hashCode(),
              destinationPath = task.localUriOrPath,
              chatId = matched.telegramChatId,
              messageId = matched.telegramMessageId,
            ),
          )
      ) {
        is TdOperationResult.Success -> {
          val outFile = File(res.data)
          val completedBytes = outFile.length().takeIf { it > 0L } ?: task.totalBytes
          database.transferTaskDao().updateStatus(
            id = task.id,
            status = TransferStatus.COMPLETED.name,
            transferredBytes = completedBytes,
            failureReason = null,
            updatedAtMillis = System.currentTimeMillis(),
          )
          TdOperationResult.Success(Unit)
        }
        is TdOperationResult.Failure -> {
          database.transferTaskDao().updateStatus(
            id = task.id,
            status = TransferStatus.FAILED.name,
            transferredBytes = 0L,
            failureReason = res.message,
            updatedAtMillis = System.currentTimeMillis(),
          )
          res
        }
      }
    }

    val prefs = preferencesRepository.preferences.first()
    val drive = prefs.activeCloudDrive
    val targetChatId =
      when (val chatRes = resolveTargetChatId(drive)) {
        is TdOperationResult.Success -> chatRes.data
        is TdOperationResult.Failure -> {
          database.transferTaskDao().updateStatus(task.id, TransferStatus.FAILED.name, 0L, chatRes.message, now)
          return chatRes
        }
      }
    val folderId =
      task.cloudFolderId
        ?: if (drive == TdLogicalDriveType.PRIVATE_CHANNEL) "root_channel" else "root"

    val existingStaged = findStagedFileForTask(task.id)
    val (dispatchPath, persistentPath, stagedPath, resolvedMime, resolvedSize) =
      when {
        !task.localUriOrPath.startsWith("content://") && !task.localUriOrPath.startsWith(stagingDir.absolutePath) -> {
          val file = File(task.localUriOrPath)
          if (!file.exists() || !file.isFile || !file.canRead() || file.length() <= 0L) {
            val msg = "Selected file is empty or unreadable"
            database.transferTaskDao().updateStatus(task.id, TransferStatus.FAILED.name, 0L, msg, now)
            return TdOperationResult.Failure(404, msg)
          }
          Tuple5(file.absolutePath, task.localUriOrPath, null, mimeTypeForFileName(task.fileName), file.length())
        }
        existingStaged != null && existingStaged.exists() && existingStaged.length() > 0L -> {
          Tuple5(
            existingStaged.absolutePath,
            task.localUriOrPath,
            existingStaged.absolutePath,
            mimeTypeForFileName(task.fileName),
            existingStaged.length(),
          )
        }
        task.localUriOrPath.startsWith("content://") -> {
          val staged =
            stageUriToTempFile(
              uri = Uri.parse(task.localUriOrPath),
              fallbackName = task.fileName,
              taskIdPrefix = task.id,
            )
          if (staged.isFailure) {
            val msg = staged.exceptionOrNull()?.message ?: "Selected file is empty or unreadable"
            database.transferTaskDao().updateStatus(task.id, TransferStatus.FAILED.name, 0L, msg, now)
            return TdOperationResult.Failure(404, msg)
          }
          val meta = staged.getOrThrow()
          Tuple5(
            meta.stagedFile.absolutePath,
            task.localUriOrPath,
            meta.stagedFile.absolutePath,
            meta.mimeType,
            meta.sizeBytes,
          )
        }
        else -> {
          val legacyFile = File(task.localUriOrPath)
          if (legacyFile.exists() && legacyFile.canRead() && legacyFile.length() > 0L) {
            Tuple5(
              legacyFile.absolutePath,
              task.localUriOrPath,
              legacyFile.absolutePath,
              mimeTypeForFileName(task.fileName),
              legacyFile.length(),
            )
          } else {
            val msg = "Temporary file expired. Please re-select the file to upload."
            database.transferTaskDao().updateStatus(task.id, TransferStatus.FAILED.name, 0L, msg, now)
            return TdOperationResult.Failure(404, msg)
          }
        }
      }

    return when (
      val res =
        performUploadDispatch(
          existingTaskId = task.id,
          dispatchLocalPath = dispatchPath,
          persistentSourcePath = persistentPath,
          stagedFilePath = stagedPath,
          displayName = task.fileName,
          mimeType = resolvedMime,
          sizeBytes = resolvedSize.takeIf { it > 0L } ?: task.totalBytes,
          folderId = folderId,
          driveType = drive,
          targetChatId = targetChatId,
        )
    ) {
      is TdOperationResult.Success -> TdOperationResult.Success(Unit)
      is TdOperationResult.Failure -> res
    }
  }

  override suspend fun cancelTransferTask(taskId: String) {
    val task = database.transferTaskDao().getTaskById(taskId) ?: return
    cleanupStagedFilesForTask(taskId, null)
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
    cleanupStagedFilesForTask(taskId, null)
    database.transferTaskDao().deleteTask(taskId)
  }

  override suspend fun clearFinishedTransfers() {
    val recent = database.transferTaskDao().observeRecentTransfers(100).first()
    recent
      .filter {
        it.status == TransferStatus.COMPLETED.name ||
          it.status == TransferStatus.FAILED.name ||
          it.status == TransferStatus.CANCELLED.name
      }
      .forEach { cleanupStagedFilesForTask(it.id, null) }
    database.transferTaskDao().clearFinishedTasks()
  }

  private suspend fun resolveTargetChatId(driveType: TdLogicalDriveType): TdOperationResult<Long> {
    if (driveType == TdLogicalDriveType.SAVED_MESSAGES) {
      return TdOperationResult.Success(0L)
    }
    val prefs = preferencesRepository.preferences.first()
    val channelId = prefs.privateChannelChatId
    if (channelId == 0L) {
      return TdOperationResult.Failure(
        code = 412,
        message = "Please create or select a Private Cloud Channel first",
      )
    }
    return TdOperationResult.Success(channelId)
  }

  private suspend fun syncFolderItemCount(folderId: String) {
    if (folderId.startsWith("root")) return
    val folder = database.cloudIndexDao().getFolderById(folderId) ?: return
    val count = database.cloudIndexDao().countFilesInFolder(folderId)
    database.cloudIndexDao().updateFolderItemCount(folder.id, count, System.currentTimeMillis())
  }

  private suspend fun reconcileMessageSendEvent(
    track: ActiveUploadTrack,
    event: TdMessageSendEvent,
  ) {
    val now = System.currentTimeMillis()
    if (event.succeeded) {
      if (event.chatId != 0L && event.newMessageId != 0L) {
        val tempThumb = track.stagedThumbPath?.let { File(it) }
        if (tempThumb != null && tempThumb.exists()) {
          runCatching {
            tempThumb.copyTo(cloudThumbnailFileFor(event.chatId, event.newMessageId), overwrite = true)
          }
        } else if (event.oldMessageId != 0L) {
          val oldThumb = cloudThumbnailFileFor(event.chatId, event.oldMessageId)
          if (oldThumb.exists()) {
            runCatching {
              oldThumb.copyTo(cloudThumbnailFileFor(event.chatId, event.newMessageId), overwrite = true)
              oldThumb.delete()
            }
          }
        }
      }
      database.cloudIndexDao().updateFileMessageRef(
        id = track.cloudFileId,
        chatId = event.chatId,
        newMessageId = event.newMessageId,
        updatedAtMillis = now,
      )
      database.transferTaskDao().updateStatus(
        id = track.taskId,
        status = TransferStatus.COMPLETED.name,
        transferredBytes = track.totalBytes,
        failureReason = null,
        updatedAtMillis = now,
      )
      cleanupStagedFilesForTask(track.taskId, track.stagedFilePath)
    } else {
      val friendlyError = formatUploadError(event.errorMessage ?: "Telegram upload failed")
      database.transferTaskDao().updateStatus(
        id = track.taskId,
        status = TransferStatus.FAILED.name,
        transferredBytes = 0L,
        failureReason = friendlyError,
        updatedAtMillis = now,
      )
      database.cloudIndexDao().deleteFile(track.cloudFileId)
      syncFolderItemCount(track.folderId)
      // Keep staged file for Retry until task is dismissed, cancelled, or completes.
    }
  }

  private fun formatUploadError(raw: String): String {
    return if (raw.contains("Chat not found", ignoreCase = true)) {
      "Private channel not found in this Telegram account. Switch to Saved Messages or select a valid channel."
    } else {
      raw
    }
  }

  private suspend fun recordFailedUploadTask(
    fileName: String,
    localPath: String,
    folderId: String,
    sizeBytes: Long,
    message: String,
    taskId: String = "tx_${UUID.randomUUID()}",
  ) {
    val now = System.currentTimeMillis()
    database.transferTaskDao().upsert(
      TransferTaskEntity(
        id = taskId,
        direction = TransferDirection.UPLOAD.name,
        fileName = fileName,
        localUriOrPath = localPath,
        cloudFolderId = folderId,
        totalBytes = sizeBytes,
        transferredBytes = 0L,
        status = TransferStatus.FAILED.name,
        failureReason = message,
        createdAtMillis = now,
        updatedAtMillis = now,
      ),
    )
  }

  private fun findStagedFileForTask(taskId: String): File? {
    val prefix = "${taskId}_"
    return stagingDir
      .listFiles { file -> file.isFile && file.name.startsWith(prefix) && file.length() > 0L }
      ?.firstOrNull()
  }

  private fun cleanupStagedFilesForTask(taskId: String, explicitPath: String?) {
    if (!explicitPath.isNullOrBlank()) {
      runCatching {
        val f = File(explicitPath)
        if (f.parentFile?.absolutePath == stagingDir.absolutePath && f.exists()) {
          f.delete()
        }
      }
    }
    val prefix = "${taskId}_"
    runCatching {
      stagingDir.listFiles { file -> file.name.startsWith(prefix) }?.forEach { it.delete() }
    }
  }

  private suspend fun pruneStaleStagingFiles() {
    val cutoff = System.currentTimeMillis() - 48L * 60L * 60L * 1000L
    val activeTaskIds =
      runCatching {
        database.transferTaskDao().observeRecentTransfers(100).first()
          .filter {
            it.status == TransferStatus.FAILED.name ||
              it.status == TransferStatus.PAUSED.name ||
              it.status == TransferStatus.QUEUED.name ||
              it.status == TransferStatus.RUNNING.name
          }
          .map { it.id }
          .toSet()
      }.getOrDefault(emptySet())
    runCatching {
      stagingDir.listFiles()?.forEach { file ->
        if (file.isFile && file.lastModified() < cutoff) {
          val linked = activeTaskIds.any { id -> file.name.startsWith("${id}_") }
          if (!linked) {
            file.delete()
          }
        }
      }
    }
  }

  private fun mimeTypeForFileName(fileName: String): String {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
  }

  private fun queryUriDisplayName(uri: Uri): String? =
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
        } else null
      }
    }.getOrNull()

  private data class StagedUriMeta(
    val stagedFile: File,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
  )

  private data class Tuple5<A, B, C, D, E>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E,
  )

  private suspend fun stageUriToTempFile(
    uri: Uri,
    fallbackName: String? = null,
    taskIdPrefix: String = UUID.randomUUID().toString(),
  ): Result<StagedUriMeta> = withContext(Dispatchers.IO) {
    runCatching {
      val resolver = context.contentResolver
      var name = fallbackName
      var reportedSize = 0L
      resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
          if (nameIdx >= 0) name = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: name
          if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) reportedSize = cursor.getLong(sizeIdx)
        }
      }
      val mimeType = resolver.getType(uri)?.ifBlank { null } ?: "application/octet-stream"
      val rawName = name?.ifBlank { null } ?: run {
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)?.let { ".$it" }.orEmpty()
        "upload_${System.currentTimeMillis()}$ext"
      }
      val cleanName = rawName.replace('/', '_').replace('\\', '_')
      stagingDir.mkdirs()
      val stagedFile = File(stagingDir, "${taskIdPrefix}_$cleanName")
      val input = resolver.openInputStream(uri) ?: error("Selected file is empty or unreadable")
      try {
        input.use { inStream ->
          FileOutputStream(stagedFile).use { out ->
            inStream.copyTo(out)
            out.flush()
            runCatching { out.fd.sync() }
          }
        }
      } catch (t: Throwable) {
        stagedFile.delete()
        throw t
      }
      val copiedBytes = stagedFile.length()
      if (!stagedFile.exists() || copiedBytes <= 0L) {
        stagedFile.delete()
        error("Selected file is empty or unreadable")
      }
      val actualSize = copiedBytes.takeIf { it > 0L } ?: reportedSize
      StagedUriMeta(
        stagedFile = stagedFile,
        displayName = cleanName,
        mimeType = mimeType,
        sizeBytes = actualSize,
      )
    }
  }

  private data class ParsedCaptionMeta(
    val folderId: String? = null,
    val fileName: String? = null,
    val sha256: String? = null,
  )

  private fun parseCaptionMetadata(caption: String): ParsedCaptionMeta {
    val trimmed = caption.trim()
    if (trimmed.isEmpty()) return ParsedCaptionMeta()
    if (trimmed.startsWith("{")) {
      runCatching {
        val obj = JSONObject(trimmed)
        return ParsedCaptionMeta(
          folderId = obj.optString("folderId").takeIf { it.isNotBlank() },
          fileName = obj.optString("name").takeIf { it.isNotBlank() },
          sha256 = obj.optString("sha256").takeIf { it.isNotBlank() },
        )
      }
    }
    return ParsedCaptionMeta()
  }

  private fun createUploadThumbnailFile(
    sourcePath: String,
    mimeType: String,
    fileName: String,
    taskId: String,
  ): Triple<File, Int, Int>? {
    val category = FileCategoryClassifier.classify(fileName)
    val isImg = category == FileCategory.IMAGES || mimeType.startsWith("image/")
    val isVid = category == FileCategory.VIDEOS || mimeType.startsWith("video/")
    if (!isImg && !isVid) return null

    return runCatching {
      val bitmap: Bitmap? =
        if (isImg) {
          val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
          BitmapFactory.decodeFile(sourcePath, bounds)
          val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
          var sample = 1
          while (maxDim / sample > 640) sample *= 2
          val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
          BitmapFactory.decodeFile(sourcePath, decodeOpts)
        } else {
          val retriever = MediaMetadataRetriever()
          try {
            retriever.setDataSource(sourcePath)
            retriever.getFrameAtTime(0L)
          } finally {
            runCatching { retriever.release() }
          }
        }
      if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) return@runCatching null

      val scale = minOf(320f / bitmap.width.toFloat(), 320f / bitmap.height.toFloat(), 1f)
      val outW = (bitmap.width * scale).toInt().coerceAtLeast(1)
      val outH = (bitmap.height * scale).toInt().coerceAtLeast(1)
      val scaled =
        if (scale < 1f) Bitmap.createScaledBitmap(bitmap, outW, outH, true) else bitmap
      stagingDir.mkdirs()
      val thumbFile = File(stagingDir, "${taskId}_thumb.jpg")
      FileOutputStream(thumbFile).use { fos ->
        scaled.compress(Bitmap.CompressFormat.JPEG, 80, fos)
      }
      if (scaled !== bitmap) scaled.recycle()
      bitmap.recycle()
      if (thumbFile.exists() && thumbFile.length() > 0L) Triple(thumbFile, outW, outH) else null
    }.getOrNull()
  }
}
