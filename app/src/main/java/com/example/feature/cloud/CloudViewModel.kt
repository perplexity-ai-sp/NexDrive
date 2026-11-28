package com.example.feature.cloud

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.CloudFileItem
import com.example.domain.CloudFolderNode
import com.example.domain.CloudRepository
import com.example.domain.CloudSyncInfo
import com.example.domain.FileCategory
import com.example.domain.SortDirection
import com.example.domain.SortField
import com.example.domain.TransferTaskItem
import com.nexdrive.telegram.tdlib.TdAuthorizationState
import com.nexdrive.telegram.tdlib.TdConnectionState
import com.nexdrive.telegram.tdlib.TdCredentialSource
import com.nexdrive.telegram.tdlib.TdLibDiagnostics
import com.nexdrive.telegram.tdlib.TdLogicalDriveType
import com.nexdrive.telegram.tdlib.TdOperationResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class CloudViewStage {
  ONBOARDING,
  AUTH_FLOW,
  API_CONFIG,
}

data class CloudUiState(
  val stage: CloudViewStage = CloudViewStage.ONBOARDING,
  val activeDrive: TdLogicalDriveType = TdLogicalDriveType.SAVED_MESSAGES,
  val currentFolderId: String? = null,
  val breadcrumbs: List<CloudFolderNode> = emptyList(),
  val authState: TdAuthorizationState = TdAuthorizationState.CheckingNativeLibrary,
  val connectionState: TdConnectionState = TdConnectionState.DISCONNECTED,
  val diagnostics: TdLibDiagnostics? = null,
  val credentialSource: TdCredentialSource = TdCredentialSource.NONE,
  val folders: List<CloudFolderNode> = emptyList(),
  val files: List<CloudFileItem> = emptyList(),
  val syncInfo: CloudSyncInfo? = null,
  val transfers: List<TransferTaskItem> = emptyList(),
  val sortField: SortField = SortField.NAME,
  val sortDirection: SortDirection = SortDirection.ASC,
  val categoryFilter: FileCategory? = null,
  val feedbackMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class CloudViewModel(
  private val cloudRepository: CloudRepository,
) : ViewModel() {

  private val feedbackState = MutableStateFlow<String?>(null)
  private val stageState = MutableStateFlow(CloudViewStage.ONBOARDING)
  private val driveState = MutableStateFlow(TdLogicalDriveType.SAVED_MESSAGES)
  private val currentFolderIdState = MutableStateFlow<String?>(null)
  private val sortState = MutableStateFlow(SortField.NAME to SortDirection.ASC)
  private val categoryFilterState = MutableStateFlow<FileCategory?>(null)

  private val foldersFlow = driveState.flatMapLatest { drive -> cloudRepository.observeCloudFolders(drive) }
  private val filesFlow = currentFolderIdState.flatMapLatest { folderId -> cloudRepository.observeCloudFiles(folderId) }
  private val syncInfoFlow = driveState.flatMapLatest { drive -> cloudRepository.observeSyncState(drive) }

  val uiState: StateFlow<CloudUiState> =
    combine(
        combine(stageState, driveState, currentFolderIdState, sortState, categoryFilterState) {
          stage,
          drive,
          folderId,
          sort,
          category ->
          Tuple5(stage, drive, folderId, sort, category)
        },
        combine(
          cloudRepository.authorizationState,
          cloudRepository.connectionState,
          cloudRepository.diagnostics,
          syncInfoFlow,
          feedbackState,
        ) { auth, conn, diag, sync, feedback ->
          Tuple5(auth, conn, diag, sync, feedback)
        },
        combine(foldersFlow, filesFlow, cloudRepository.observeTransfers()) { folders, files, transfers ->
          Triple(folders, files, transfers)
        },
      ) { navArgs, statusArgs, dataArgs ->
        val (requestedStage, drive, currentFolderId, sortPair, categoryFilter) = navArgs
        val (auth, conn, diag, syncInfo, feedback) = statusArgs
        val (allDriveFolders, rawFiles, transfers) = dataArgs

        val effectiveStage =
          if (auth is TdAuthorizationState.Ready) CloudViewStage.AUTH_FLOW
          else requestedStage

        val childFolders = allDriveFolders.filter { it.parentId == currentFolderId }
        val sortedFolders =
          when (sortPair.first) {
            SortField.NAME -> childFolders.sortedBy { it.name.lowercase() }
            SortField.DATE -> childFolders.sortedBy { it.updatedAtMillis }
            SortField.SIZE -> childFolders.sortedBy { it.itemCount }
          }.let { if (sortPair.second == SortDirection.DESC) it.reversed() else it }

        val filteredFiles =
          rawFiles
            .filter { categoryFilter == null || it.category == categoryFilter }
            .let { list ->
              when (sortPair.first) {
                SortField.NAME -> list.sortedBy { it.name.lowercase() }
                SortField.DATE -> list.sortedBy { it.updatedAtMillis }
                SortField.SIZE -> list.sortedBy { it.sizeBytes }
              }
            }
            .let { if (sortPair.second == SortDirection.DESC) it.reversed() else it }

        val breadcrumbs = buildBreadcrumbs(allDriveFolders, currentFolderId)

        CloudUiState(
          stage = effectiveStage,
          activeDrive = drive,
          currentFolderId = currentFolderId,
          breadcrumbs = breadcrumbs,
          authState = auth,
          connectionState = conn,
          diagnostics = diag,
          credentialSource = diag.credentialSource,
          folders = sortedFolders,
          files = filteredFiles,
          syncInfo = syncInfo,
          transfers = transfers,
          sortField = sortPair.first,
          sortDirection = sortPair.second,
          categoryFilter = categoryFilter,
          feedbackMessage = feedback,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CloudUiState(),
      )

  init {
    viewModelScope.launch { cloudRepository.initializeTdLib() }
  }

  fun startConnectFlow() {
    feedbackState.value = null
    stageState.value = CloudViewStage.AUTH_FLOW
  }

  fun openApiConfig() {
    feedbackState.value = null
    stageState.value = CloudViewStage.API_CONFIG
  }

  fun backToOnboarding() {
    feedbackState.value = null
    stageState.value = CloudViewStage.ONBOARDING
  }

  fun selectDrive(driveType: TdLogicalDriveType) {
    driveState.value = driveType
    currentFolderIdState.value = null
    feedbackState.value = null
  }

  fun openFolder(folderId: String?) {
    currentFolderIdState.value = folderId
  }

  fun navigateUpFolder(): Boolean {
    val active = currentFolderIdState.value ?: return false
    val current = uiState.value.breadcrumbs.lastOrNull { it.id == active }
    currentFolderIdState.value = current?.parentId
    return true
  }

  fun setSort(field: SortField) {
    val current = sortState.value
    val nextDir =
      if (current.first == field) {
        if (current.second == SortDirection.ASC) SortDirection.DESC else SortDirection.ASC
      } else {
        SortDirection.ASC
      }
    sortState.value = field to nextDir
  }

  fun setCategoryFilter(category: FileCategory?) {
    categoryFilterState.value = category
  }

  fun clearFeedback() {
    feedbackState.value = null
  }

  fun createCloudFolder(
    name: String,
    colorHex: Long,
    iconKey: String,
    successTemplate: String,
  ) {
    viewModelScope.launch {
      cloudRepository
        .createCloudFolder(
          name = name,
          parentId = currentFolderIdState.value,
          colorHex = colorHex,
          iconKey = iconKey,
          driveType = driveState.value,
        )
        .onSuccess { created ->
          feedbackState.value = String.format(successTemplate, created.name)
        }
        .onFailure { err ->
          feedbackState.value = err.message ?: "Failed to create cloud folder"
        }
    }
  }

  fun renameCloudFolder(
    folderId: String,
    newName: String,
    successTemplate: String,
  ) {
    viewModelScope.launch {
      cloudRepository
        .renameCloudFolder(folderId, newName)
        .onSuccess { feedbackState.value = String.format(successTemplate, newName.trim()) }
        .onFailure { err -> feedbackState.value = err.message ?: "Rename failed" }
    }
  }

  fun deleteCloudFolder(folderId: String, successMessage: String) {
    viewModelScope.launch {
      cloudRepository
        .deleteCloudFolder(folderId)
        .onSuccess {
          if (currentFolderIdState.value == folderId) {
            currentFolderIdState.value = null
          }
          feedbackState.value = successMessage
        }
        .onFailure { err -> feedbackState.value = err.message ?: "Delete failed" }
    }
  }

  fun triggerSync() {
    viewModelScope.launch {
      when (val res = cloudRepository.triggerManualSync(driveState.value)) {
        is TdOperationResult.Success -> feedbackState.value = null
        is TdOperationResult.Failure -> feedbackState.value = res.message
      }
    }
  }

  fun dismissTransfer(taskId: String) {
    viewModelScope.launch { cloudRepository.dismissTransferTask(taskId) }
  }

  fun pauseTransfer(taskId: String) {
    viewModelScope.launch { cloudRepository.pauseTransferTask(taskId) }
  }

  fun resumeTransfer(taskId: String) {
    viewModelScope.launch {
      when (val res = cloudRepository.resumeTransferTask(taskId)) {
        is TdOperationResult.Success -> feedbackState.value = null
        is TdOperationResult.Failure -> feedbackState.value = res.message
      }
    }
  }

  fun retryTransfer(taskId: String) {
    viewModelScope.launch {
      when (val res = cloudRepository.retryTransferTask(taskId)) {
        is TdOperationResult.Success -> feedbackState.value = null
        is TdOperationResult.Failure -> feedbackState.value = res.message
      }
    }
  }

  fun cancelTransfer(taskId: String) {
    viewModelScope.launch { cloudRepository.cancelTransferTask(taskId) }
  }

  fun clearFinishedTransfers() {
    viewModelScope.launch { cloudRepository.clearFinishedTransfers() }
  }

  fun saveCredentials(apiIdText: String, apiHash: String) {
    val parsedId = apiIdText.trim().toIntOrNull() ?: 0
    viewModelScope.launch {
      when (val res = cloudRepository.saveCredentials(parsedId, apiHash)) {
        is TdOperationResult.Success -> {
          feedbackState.value = "Telegram API credentials saved securely"
          stageState.value = CloudViewStage.AUTH_FLOW
        }
        is TdOperationResult.Failure -> {
          feedbackState.value = res.message
        }
      }
    }
  }

  fun submitPhone(phone: String) {
    viewModelScope.launch {
      when (val res = cloudRepository.submitPhoneNumber(phone)) {
        is TdOperationResult.Success -> feedbackState.value = null
        is TdOperationResult.Failure -> feedbackState.value = res.message
      }
    }
  }

  fun submitCode(code: String) {
    viewModelScope.launch {
      when (val res = cloudRepository.submitCode(code)) {
        is TdOperationResult.Success -> feedbackState.value = null
        is TdOperationResult.Failure -> feedbackState.value = res.message
      }
    }
  }

  fun submitPassword(password: String) {
    viewModelScope.launch {
      when (val res = cloudRepository.submitPassword(password)) {
        is TdOperationResult.Success -> feedbackState.value = null
        is TdOperationResult.Failure -> feedbackState.value = res.message
      }
    }
  }

  fun logout() {
    viewModelScope.launch {
      cloudRepository.logout()
      stageState.value = CloudViewStage.ONBOARDING
      feedbackState.value = "Session cleared"
    }
  }

  private fun buildBreadcrumbs(
    allFolders: List<CloudFolderNode>,
    targetId: String?,
  ): List<CloudFolderNode> {
    if (targetId == null) return emptyList()
    val byId = allFolders.associateBy { it.id }
    val chain = mutableListOf<CloudFolderNode>()
    var cursor = byId[targetId]
    var guard = 0
    while (cursor != null && guard < 16) {
      chain.add(cursor)
      cursor = cursor.parentId?.let { byId[it] }
      guard++
    }
    return chain.reversed()
  }

  private data class Tuple5<A, B, C, D, E>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E,
  )

  class Factory(private val cloudRepository: CloudRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      CloudViewModel(cloudRepository) as T
  }
}
