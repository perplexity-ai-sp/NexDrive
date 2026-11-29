package com.example.feature.cloud

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.common.FileCategoryClassifier
import com.example.core.designsystem.isTextPreviewable
import com.example.domain.CloudFileItem
import com.example.domain.CloudFolderNode
import com.example.domain.CloudRepository
import com.example.domain.CloudSyncInfo
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.FileSource
import com.example.domain.PreferencesRepository
import com.example.domain.SortDirection
import com.example.domain.SortField
import com.example.domain.StorageRepository
import com.example.domain.TransferTaskItem
import com.example.domain.ViewLayoutMode
import com.example.feature.files.FilePreviewUiState
import com.nexdrive.telegram.tdlib.TdAuthorizationState
import com.nexdrive.telegram.tdlib.TdChannelInfo
import com.nexdrive.telegram.tdlib.TdChatSummary
import com.nexdrive.telegram.tdlib.TdConnectionState
import com.nexdrive.telegram.tdlib.TdCredentialSource
import com.nexdrive.telegram.tdlib.TdLibDiagnostics
import com.nexdrive.telegram.tdlib.TdLogicalDriveType
import com.nexdrive.telegram.tdlib.TdOperationResult
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CloudViewStage {
  ONBOARDING,
  AUTH_FLOW,
}

data class CloudUiState(
  val stage: CloudViewStage = CloudViewStage.ONBOARDING,
  val activeDrive: TdLogicalDriveType = TdLogicalDriveType.SAVED_MESSAGES,
  val privateChannelChatId: Long = 0L,
  val privateChannelTitle: String = "",
  val availableChannels: List<TdChannelInfo> = emptyList(),
  val availableConversations: List<TdChatSummary> = emptyList(),
  val isLoadingChannels: Boolean = false,
  val isUploading: Boolean = false,
  val isSubmittingAuth: Boolean = false,
  val currentFolderId: String? = null,
  val breadcrumbs: List<CloudFolderNode> = emptyList(),
  val authState: TdAuthorizationState = TdAuthorizationState.CheckingNativeLibrary,
  val connectionState: TdConnectionState = TdConnectionState.DISCONNECTED,
  val diagnostics: TdLibDiagnostics? = null,
  val credentialSource: TdCredentialSource = TdCredentialSource.NONE,
  val folders: List<CloudFolderNode> = emptyList(),
  val files: List<CloudFileItem> = emptyList(),
  val thumbnailPaths: Map<String, String> = emptyMap(),
  val syncInfo: CloudSyncInfo? = null,
  val transfers: List<TransferTaskItem> = emptyList(),
  val sortField: SortField = SortField.DATE,
  val sortDirection: SortDirection = SortDirection.DESC,
  val viewMode: ViewLayoutMode = ViewLayoutMode.GRID,
  val searchQuery: String = "",
  val categoryFilter: FileCategory? = null,
  val feedbackMessage: String? = null,
  val isFeedbackError: Boolean = false,
  val previewState: FilePreviewUiState? = null,
)

private data class FeedbackBannerState(
  val message: String,
  val isError: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
class CloudViewModel(
  private val cloudRepository: CloudRepository,
  private val preferencesRepository: PreferencesRepository,
  private val storageRepository: StorageRepository,
  private val downloadsDirPath: String,
) : ViewModel() {

  private val feedbackState = MutableStateFlow<FeedbackBannerState?>(null)
  private val stageState = MutableStateFlow(CloudViewStage.ONBOARDING)
  private val currentFolderIdState = MutableStateFlow<String?>(null)
  private val sortState = MutableStateFlow(SortField.DATE to SortDirection.DESC)
  private val viewModeState = MutableStateFlow(ViewLayoutMode.GRID)
  private val searchQueryState = MutableStateFlow("")
  private val categoryFilterState = MutableStateFlow<FileCategory?>(null)
  private val availableChannelsState = MutableStateFlow<List<TdChannelInfo>>(emptyList())
  private val availableConversationsState = MutableStateFlow<List<TdChatSummary>>(emptyList())
  private val loadingChannelsState = MutableStateFlow(false)
  private val uploadingState = MutableStateFlow(false)
  private val submittingAuthState = MutableStateFlow(false)
  private val previewUiState = MutableStateFlow<FilePreviewUiState?>(null)
  private val thumbnailRefreshTick = MutableStateFlow(0L)

  private val foldersFlow =
    preferencesRepository.preferences.flatMapLatest { prefs ->
      cloudRepository.observeCloudFolders(prefs.activeCloudDrive)
    }

  private val filesFlow =
    combine(currentFolderIdState, preferencesRepository.preferences, searchQueryState) { folderId, prefs, query ->
      Triple(folderId, prefs, query)
    }.flatMapLatest { (folderId, prefs, query) ->
      if (query.isNotBlank()) {
        cloudRepository.observeCloudFiles(null)
      } else {
        val targetFolderId =
          folderId ?: if (prefs.activeCloudDrive == TdLogicalDriveType.PRIVATE_CHANNEL) "root_channel" else "root"
        cloudRepository.observeCloudFiles(targetFolderId)
      }
    }

  private val syncInfoFlow =
    preferencesRepository.preferences.flatMapLatest { prefs ->
      cloudRepository.observeSyncState(prefs.activeCloudDrive)
    }

  val uiState: StateFlow<CloudUiState> =
    combine(
        combine(
          stageState,
          preferencesRepository.preferences,
          currentFolderIdState,
          sortState,
          combine(categoryFilterState, viewModeState, searchQueryState) { cat, mode, query ->
            FilterAndView(cat, mode, query)
          },
        ) { stage, prefs, folderId, sort, filterAndView ->
          NavArgs(stage, prefs, folderId, sort, filterAndView)
        },
        combine(
          cloudRepository.authorizationState,
          cloudRepository.connectionState,
          cloudRepository.diagnostics,
          syncInfoFlow,
          feedbackState,
        ) { auth, conn, diag, sync, feedback ->
          StatusArgs(auth, conn, diag, sync, feedback)
        },
        combine(
          foldersFlow,
          filesFlow,
          cloudRepository.observeTransfers(),
          combine(availableChannelsState, availableConversationsState) { ch, conv -> ch to conv },
          combine(loadingChannelsState, uploadingState, submittingAuthState, previewUiState, thumbnailRefreshTick) {
            loadingCh,
            uploading,
            submittingAuth,
            preview,
            _ ->
            UiFlags(loadingCh, uploading, submittingAuth, preview)
          },
        ) { folders, files, transfers, chatsPair, flags ->
          DataSlice(
            folders = folders,
            files = files,
            transfers = transfers,
            channels = chatsPair.first,
            conversations = chatsPair.second,
            flags = flags,
          )
        },
      ) { navArgs, statusArgs, dataArgs ->
        val drive = navArgs.prefs.activeCloudDrive
        val effectiveStage =
          if (
            statusArgs.auth is TdAuthorizationState.Ready ||
              statusArgs.auth is TdAuthorizationState.WaitingCode ||
              statusArgs.auth is TdAuthorizationState.WaitingPassword ||
              statusArgs.auth is TdAuthorizationState.WaitingEmailAddress ||
              statusArgs.auth is TdAuthorizationState.WaitingEmailCode ||
              statusArgs.auth is TdAuthorizationState.WaitingRegistration ||
              statusArgs.auth is TdAuthorizationState.Error ||
              statusArgs.auth is TdAuthorizationState.Closed
          ) {
            CloudViewStage.AUTH_FLOW
          } else {
            navArgs.requestedStage
          }

        val q = navArgs.filterAndView.searchQuery.trim()
        val childFolders =
          dataArgs.folders.filter { folder ->
            if (q.isNotEmpty()) folder.name.contains(q, ignoreCase = true)
            else folder.parentId == navArgs.currentFolderId
          }
        val sortedFolders =
          when (navArgs.sort.first) {
            SortField.NAME,
            SortField.TYPE -> childFolders.sortedBy { it.name.lowercase() }
            SortField.DATE -> childFolders.sortedBy { it.updatedAtMillis }
            SortField.SIZE -> childFolders.sortedBy { it.itemCount }
          }.let { if (navArgs.sort.second == SortDirection.DESC) it.reversed() else it }

        val targetRootId = if (drive == TdLogicalDriveType.PRIVATE_CHANNEL) "root_channel" else "root"
        val filteredFiles =
          dataArgs.files
            .filter { file ->
              val catMatch =
                navArgs.filterAndView.categoryFilter == null || file.category == navArgs.filterAndView.categoryFilter
              val queryMatch = q.isEmpty() || file.name.contains(q, ignoreCase = true)
              val driveMatch =
                if (q.isNotEmpty()) {
                  drive == TdLogicalDriveType.SAVED_MESSAGES && !file.folderId.startsWith("root_channel") ||
                    drive == TdLogicalDriveType.PRIVATE_CHANNEL &&
                    (file.telegramChatId == navArgs.prefs.privateChannelChatId || file.folderId == targetRootId)
                } else {
                  true
                }
              catMatch && queryMatch && driveMatch
            }
            .let { list ->
              when (navArgs.sort.first) {
                SortField.NAME -> list.sortedBy { it.name.lowercase() }
                SortField.DATE -> list.sortedBy { it.updatedAtMillis }
                SortField.SIZE -> list.sortedBy { it.sizeBytes }
                SortField.TYPE -> list.sortedWith(compareBy({ it.category.name }, { it.mimeType.lowercase() }, { it.name.lowercase() }))
              }
            }
            .let { if (navArgs.sort.second == SortDirection.DESC) it.reversed() else it }

        val breadcrumbs = buildBreadcrumbs(dataArgs.folders, navArgs.currentFolderId)
        val thumbPaths =
          buildMap(filteredFiles.size) {
            for (file in filteredFiles) {
              if (file.telegramChatId != 0L && file.telegramMessageId != 0L) {
                val candidate = cloudRepository.cloudThumbnailFileFor(file.telegramChatId, file.telegramMessageId)
                if (candidate.exists() && candidate.length() > 0L) {
                  put(file.id, candidate.absolutePath)
                }
              }
            }
          }

        CloudUiState(
          stage = effectiveStage,
          activeDrive = drive,
          privateChannelChatId = navArgs.prefs.privateChannelChatId,
          privateChannelTitle = navArgs.prefs.privateChannelTitle,
          availableChannels = dataArgs.channels,
          availableConversations = dataArgs.conversations,
          isLoadingChannels = dataArgs.flags.isLoadingChannels,
          isUploading = dataArgs.flags.isUploading,
          isSubmittingAuth = dataArgs.flags.isSubmittingAuth,
          currentFolderId = navArgs.currentFolderId,
          breadcrumbs = breadcrumbs,
          authState = statusArgs.auth,
          connectionState = statusArgs.conn,
          diagnostics = statusArgs.diag,
          credentialSource = statusArgs.diag.credentialSource,
          folders = sortedFolders,
          files = filteredFiles,
          thumbnailPaths = thumbPaths,
          syncInfo = statusArgs.syncInfo,
          transfers = dataArgs.transfers,
          sortField = navArgs.sort.first,
          sortDirection = navArgs.sort.second,
          viewMode = navArgs.filterAndView.viewMode,
          searchQuery = navArgs.filterAndView.searchQuery,
          categoryFilter = navArgs.filterAndView.categoryFilter,
          feedbackMessage = statusArgs.feedback?.message,
          isFeedbackError = statusArgs.feedback?.isError ?: false,
          previewState = dataArgs.flags.preview,
        )
      }
      .flowOn(Dispatchers.IO)
      .distinctUntilChanged()
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = CloudUiState(),
      )

  init {
    viewModelScope.launch { runCatching { cloudRepository.initializeTdLib() } }
  }

  fun startConnectFlow() {
    feedbackState.value = null
    stageState.value = CloudViewStage.AUTH_FLOW
  }

  fun backToOnboarding() {
    feedbackState.value = null
    cloudRepository.clearRecoverableAuthError()
    stageState.value = CloudViewStage.ONBOARDING
  }

  fun reconnect() {
    if (submittingAuthState.value) return
    viewModelScope.launch {
      submittingAuthState.value = true
      feedbackState.value = null
      try {
        when (val res = cloudRepository.reconnectTdLib()) {
          is TdOperationResult.Success -> feedbackState.value = null
          is TdOperationResult.Failure -> feedbackState.value = FeedbackBannerState(res.message, isError = true)
        }
      } finally {
        submittingAuthState.value = false
      }
    }
  }

  fun selectDrive(driveType: TdLogicalDriveType) {
    currentFolderIdState.value = null
    feedbackState.value = null
    viewModelScope.launch {
      preferencesRepository.setActiveCloudDrive(driveType)
      cloudRepository.triggerManualSync(driveType)
    }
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

  fun toggleViewMode() {
    viewModeState.value =
      if (viewModeState.value == ViewLayoutMode.GRID) ViewLayoutMode.LIST
      else ViewLayoutMode.GRID
  }

  fun updateSearchQuery(query: String) {
    searchQueryState.value = query
  }

  fun setSort(field: SortField) {
    val current = sortState.value
    val nextDir =
      if (current.first == field) {
        if (current.second == SortDirection.ASC) SortDirection.DESC else SortDirection.ASC
      } else {
        if (field == SortField.DATE || field == SortField.SIZE) SortDirection.DESC else SortDirection.ASC
      }
    sortState.value = field to nextDir
  }

  fun setCategoryFilter(category: FileCategory?) {
    categoryFilterState.value = category
  }

  fun clearFeedback() {
    feedbackState.value = null
  }

  fun getThumbnailFile(file: CloudFileItem): File? {
    val candidate = cloudRepository.cloudThumbnailFileFor(file.telegramChatId, file.telegramMessageId)
    return if (candidate.exists() && candidate.length() > 0L) candidate else null
  }

  fun toggleCloudFavorite(file: CloudFileItem) {
    viewModelScope.launch {
      cloudRepository.toggleCloudFavorite(file)
    }
  }

  fun findLocalDownloadedCopy(file: CloudFileItem): File? {
    val cleanName = file.name.replace('/', '_').replace('\\', '_').ifBlank { return null }
    val dir = File(downloadsDirPath)
    val exact = File(dir, cleanName)
    if (exact.exists() && exact.length() > 0L) return exact
    return null
  }

  fun openDownloadedPreview(file: CloudFileItem) {
    val local = findLocalDownloadedCopy(file) ?: return
    val node =
      FileNode(
        id = file.id,
        name = local.name,
        uriOrPath = local.absolutePath,
        parentUriOrPath = local.parent ?: downloadsDirPath,
        isDirectory = false,
        sizeBytes = local.length(),
        lastModifiedMillis = local.lastModified(),
        mimeType = file.mimeType,
        extension = FileCategoryClassifier.extensionOf(local.name),
        category = file.category,
        source = FileSource.LOCAL_WORKSPACE,
        isHidden = local.name.startsWith("."),
        isFavorite = file.isFavorite,
      )
    val isText = isTextPreviewable(node)
    previewUiState.value = FilePreviewUiState(file = node, isLoadingText = isText)
    if (isText) {
      viewModelScope.launch {
        val text = storageRepository.readTextPreview(node).getOrElse { it.message.orEmpty() }
        previewUiState.update { current ->
          if (current?.file?.id == node.id) current.copy(textContent = text, isLoadingText = false)
          else current
        }
      }
    }
  }

  fun dismissPreview() {
    previewUiState.value = null
  }

  fun createPrivateChannel(title: String, successTemplate: String) {
    viewModelScope.launch {
      loadingChannelsState.value = true
      when (val res = cloudRepository.createPrivateChannel(title)) {
        is TdOperationResult.Success -> {
          currentFolderIdState.value = null
          feedbackState.value = FeedbackBannerState(String.format(successTemplate, res.data.title), isError = false)
          loadAvailableChannelsInternal()
          loadAvailableConversationsInternal()
        }
        is TdOperationResult.Failure -> {
          feedbackState.value = FeedbackBannerState(res.message, isError = true)
        }
      }
      loadingChannelsState.value = false
    }
  }

  fun loadAvailableChannels() {
    viewModelScope.launch {
      loadingChannelsState.value = true
      loadAvailableChannelsInternal()
      loadingChannelsState.value = false
    }
  }

  fun loadAvailableConversations() {
    viewModelScope.launch {
      loadingChannelsState.value = true
      loadAvailableConversationsInternal()
      loadingChannelsState.value = false
    }
  }

  private suspend fun loadAvailableChannelsInternal() {
    when (val res = cloudRepository.listPrivateChannels()) {
      is TdOperationResult.Success -> availableChannelsState.value = res.data
      is TdOperationResult.Failure -> feedbackState.value = FeedbackBannerState(res.message, isError = true)
    }
  }

  private suspend fun loadAvailableConversationsInternal() {
    when (val res = cloudRepository.listAvailableConversations()) {
      is TdOperationResult.Success -> availableConversationsState.value = res.data
      is TdOperationResult.Failure -> feedbackState.value = FeedbackBannerState(res.message, isError = true)
    }
  }

  fun selectPrivateChannel(channel: TdChannelInfo, successTemplate: String) {
    viewModelScope.launch {
      preferencesRepository.setPrivateChannel(channel.chatId, channel.title)
      currentFolderIdState.value = null
      feedbackState.value = FeedbackBannerState(String.format(successTemplate, channel.title), isError = false)
      cloudRepository.triggerManualSync(TdLogicalDriveType.PRIVATE_CHANNEL)
    }
  }

  fun selectConversation(chat: TdChatSummary, successTemplate: String) {
    viewModelScope.launch {
      currentFolderIdState.value = null
      if (chat.isSavedMessages) {
        preferencesRepository.setActiveCloudDrive(TdLogicalDriveType.SAVED_MESSAGES)
        feedbackState.value = FeedbackBannerState(String.format(successTemplate, chat.title), isError = false)
        cloudRepository.triggerManualSync(TdLogicalDriveType.SAVED_MESSAGES)
      } else {
        preferencesRepository.setPrivateChannel(chat.chatId, chat.title)
        feedbackState.value = FeedbackBannerState(String.format(successTemplate, chat.title), isError = false)
        cloudRepository.triggerManualSync(TdLogicalDriveType.PRIVATE_CHANNEL)
      }
    }
  }

  fun uploadPickedUris(uris: List<Uri>, successTemplate: String) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      uploadingState.value = true
      val prefs = preferencesRepository.preferences.first()
      val drive = prefs.activeCloudDrive
      val targetFolder =
        currentFolderIdState.value
          ?: if (drive == TdLogicalDriveType.PRIVATE_CHANNEL) "root_channel" else "root"
      when (val res = cloudRepository.uploadContentUris(uris, targetFolder, drive)) {
        is TdOperationResult.Success -> {
          thumbnailRefreshTick.value++
          feedbackState.value = FeedbackBannerState(String.format(successTemplate, res.data), isError = false)
        }
        is TdOperationResult.Failure -> {
          feedbackState.value = FeedbackBannerState(res.message, isError = true)
        }
      }
      uploadingState.value = false
    }
  }

  fun downloadCloudFile(cloudFile: CloudFileItem, successTemplate: String) {
    viewModelScope.launch {
      val dir = File(downloadsDirPath).apply { mkdirs() }
      val destFile = resolveUniqueFile(dir, cloudFile.name)
      when (val res = cloudRepository.queueDownloadFromCloud(cloudFile, destFile.absolutePath)) {
        is TdOperationResult.Success -> {
          runCatching { storageRepository.refreshStorageIndex() }
          feedbackState.value = FeedbackBannerState(String.format(successTemplate, destFile.name), isError = false)
        }
        is TdOperationResult.Failure -> {
          feedbackState.value = FeedbackBannerState(res.message, isError = true)
        }
      }
    }
  }

  fun deleteCloudFile(fileId: String) {
    viewModelScope.launch {
      cloudRepository.deleteCloudFile(fileId)
    }
  }

  private fun resolveUniqueFile(dir: File, fileName: String): File {
    val cleanName = fileName.replace('/', '_').replace('\\', '_').ifBlank { "download.bin" }
    var candidate = File(dir, cleanName)
    if (!candidate.exists()) return candidate
    val dot = cleanName.lastIndexOf('.')
    val base = if (dot > 0) cleanName.substring(0, dot) else cleanName
    val ext = if (dot > 0) cleanName.substring(dot) else ""
    var idx = 1
    while (candidate.exists()) {
      candidate = File(dir, "$base ($idx)$ext")
      idx++
    }
    return candidate
  }

  fun createCloudFolder(
    name: String,
    colorHex: Long,
    iconKey: String,
    successTemplate: String,
  ) {
    viewModelScope.launch {
      val activeDrive = preferencesRepository.preferences.first().activeCloudDrive
      cloudRepository
        .createCloudFolder(
          name = name,
          parentId = currentFolderIdState.value,
          colorHex = colorHex,
          iconKey = iconKey,
          driveType = activeDrive,
        )
        .onSuccess { created ->
          feedbackState.value = FeedbackBannerState(String.format(successTemplate, created.name), isError = false)
        }
        .onFailure { err ->
          feedbackState.value = FeedbackBannerState(err.message ?: "Failed to create cloud folder", isError = true)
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
        .onSuccess { feedbackState.value = FeedbackBannerState(String.format(successTemplate, newName.trim()), isError = false) }
        .onFailure { err -> feedbackState.value = FeedbackBannerState(err.message ?: "Rename failed", isError = true) }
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
          feedbackState.value = FeedbackBannerState(successMessage, isError = false)
        }
        .onFailure { err -> feedbackState.value = FeedbackBannerState(err.message ?: "Delete failed", isError = true) }
    }
  }

  fun triggerSync() {
    viewModelScope.launch {
      val drive = preferencesRepository.preferences.first().activeCloudDrive
      when (val res = cloudRepository.triggerManualSync(drive)) {
        is TdOperationResult.Success -> {
          thumbnailRefreshTick.value++
          feedbackState.value = null
        }
        is TdOperationResult.Failure -> feedbackState.value = FeedbackBannerState(res.message, isError = true)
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
        is TdOperationResult.Failure -> feedbackState.value = FeedbackBannerState(res.message, isError = true)
      }
    }
  }

  fun retryTransfer(taskId: String) {
    viewModelScope.launch {
      when (val res = cloudRepository.retryTransferTask(taskId)) {
        is TdOperationResult.Success -> feedbackState.value = null
        is TdOperationResult.Failure -> feedbackState.value = FeedbackBannerState(res.message, isError = true)
      }
    }
  }

  fun cancelTransfer(taskId: String) {
    viewModelScope.launch { cloudRepository.cancelTransferTask(taskId) }
  }

  fun clearFinishedTransfers() {
    viewModelScope.launch { cloudRepository.clearFinishedTransfers() }
  }

  fun submitPhone(phone: String) {
    if (submittingAuthState.value) return
    viewModelScope.launch {
      submittingAuthState.value = true
      feedbackState.value = null
      try {
        when (val res = cloudRepository.submitPhoneNumber(phone)) {
          is TdOperationResult.Success -> feedbackState.value = null
          is TdOperationResult.Failure -> feedbackState.value = FeedbackBannerState(res.message, isError = true)
        }
      } finally {
        submittingAuthState.value = false
      }
    }
  }

  fun submitEmail(email: String) {
    if (submittingAuthState.value) return
    viewModelScope.launch {
      submittingAuthState.value = true
      feedbackState.value = null
      try {
        when (val res = cloudRepository.submitEmailAddress(email)) {
          is TdOperationResult.Success -> feedbackState.value = null
          is TdOperationResult.Failure -> feedbackState.value = FeedbackBannerState(res.message, isError = true)
        }
      } finally {
        submittingAuthState.value = false
      }
    }
  }

  fun submitEmailCode(code: String) {
    if (submittingAuthState.value) return
    viewModelScope.launch {
      submittingAuthState.value = true
      feedbackState.value = null
      try {
        when (val res = cloudRepository.submitEmailCode(code)) {
          is TdOperationResult.Success -> feedbackState.value = null
          is TdOperationResult.Failure -> feedbackState.value = FeedbackBannerState(res.message, isError = true)
        }
      } finally {
        submittingAuthState.value = false
      }
    }
  }

  fun submitCode(code: String) {
    if (submittingAuthState.value) return
    viewModelScope.launch {
      submittingAuthState.value = true
      feedbackState.value = null
      try {
        when (val res = cloudRepository.submitCode(code)) {
          is TdOperationResult.Success -> feedbackState.value = null
          is TdOperationResult.Failure -> feedbackState.value = FeedbackBannerState(res.message, isError = true)
        }
      } finally {
        submittingAuthState.value = false
      }
    }
  }

  fun submitPassword(password: String) {
    if (submittingAuthState.value) return
    viewModelScope.launch {
      submittingAuthState.value = true
      feedbackState.value = null
      try {
        when (val res = cloudRepository.submitPassword(password)) {
          is TdOperationResult.Success -> feedbackState.value = null
          is TdOperationResult.Failure -> feedbackState.value = FeedbackBannerState(res.message, isError = true)
        }
      } finally {
        submittingAuthState.value = false
      }
    }
  }

  fun registerUser(firstName: String, lastName: String) {
    if (submittingAuthState.value) return
    viewModelScope.launch {
      submittingAuthState.value = true
      feedbackState.value = null
      try {
        when (val res = cloudRepository.registerUser(firstName, lastName)) {
          is TdOperationResult.Success -> feedbackState.value = null
          is TdOperationResult.Failure -> feedbackState.value = FeedbackBannerState(res.message, isError = true)
        }
      } finally {
        submittingAuthState.value = false
      }
    }
  }

  fun logout() {
    viewModelScope.launch {
      cloudRepository.logout()
      stageState.value = CloudViewStage.ONBOARDING
      feedbackState.value = FeedbackBannerState("Session cleared", isError = false)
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

  private data class FilterAndView(
    val categoryFilter: FileCategory?,
    val viewMode: ViewLayoutMode,
    val searchQuery: String,
  )

  private data class NavArgs(
    val requestedStage: CloudViewStage,
    val prefs: com.example.domain.UserPreferences,
    val currentFolderId: String?,
    val sort: Pair<SortField, SortDirection>,
    val filterAndView: FilterAndView,
  )

  private data class StatusArgs(
    val auth: TdAuthorizationState,
    val conn: TdConnectionState,
    val diag: TdLibDiagnostics,
    val syncInfo: CloudSyncInfo?,
    val feedback: FeedbackBannerState?,
  )

  private data class UiFlags(
    val isLoadingChannels: Boolean,
    val isUploading: Boolean,
    val isSubmittingAuth: Boolean,
    val preview: FilePreviewUiState?,
  )

  private data class DataSlice(
    val folders: List<CloudFolderNode>,
    val files: List<CloudFileItem>,
    val transfers: List<TransferTaskItem>,
    val channels: List<TdChannelInfo>,
    val conversations: List<TdChatSummary>,
    val flags: UiFlags,
  )

  class Factory(
    private val cloudRepository: CloudRepository,
    private val preferencesRepository: PreferencesRepository,
    private val storageRepository: StorageRepository,
    private val downloadsDirPath: String,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      CloudViewModel(
        cloudRepository = cloudRepository,
        preferencesRepository = preferencesRepository,
        storageRepository = storageRepository,
        downloadsDirPath = downloadsDirPath,
      ) as T
  }
}
