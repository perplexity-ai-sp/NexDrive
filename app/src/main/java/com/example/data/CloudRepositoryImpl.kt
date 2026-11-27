package com.example.data

import android.content.Context
import com.example.core.common.DiagnosticLevel
import com.example.core.common.DiagnosticLogger
import com.example.core.database.NexDriveDatabase
import com.example.core.security.SecureCredentialStore
import com.example.domain.CloudFileItem
import com.example.domain.CloudFolderNode
import com.example.domain.CloudRepository
import com.example.domain.CloudSummary
import com.example.domain.FileCategory
import com.nexdrive.telegram.tdlib.TdApiCredentials
import com.nexdrive.telegram.tdlib.TdAuthorizationState
import com.nexdrive.telegram.tdlib.TdConnectionState
import com.nexdrive.telegram.tdlib.TdCredentialSource
import com.nexdrive.telegram.tdlib.TdLibClientBoundary
import com.nexdrive.telegram.tdlib.TdLibDiagnostics
import com.nexdrive.telegram.tdlib.TdOperationResult
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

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

  override fun observeCloudFolders(): Flow<List<CloudFolderNode>> {
    return database.cloudIndexDao().observeFolders().map { folders ->
      folders.map { folder ->
        CloudFolderNode(
          id = folder.id,
          parentId = folder.parentId,
          name = folder.name,
          colorHex = folder.colorHex,
          iconKey = folder.iconKey,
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
}
