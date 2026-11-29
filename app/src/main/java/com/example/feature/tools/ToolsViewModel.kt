package com.example.feature.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.designsystem.isTextPreviewable
import com.example.core.security.AppSecurityManager
import com.example.domain.BackupConfiguration
import com.example.domain.BackupFrequency
import com.example.domain.BackupHistoryItem
import com.example.domain.BackupRepository
import com.example.domain.DeviceStorageOverview
import com.example.domain.DuplicateGroup
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.FileSource
import com.example.domain.PreferencesRepository
import com.example.domain.StorageRepository
import com.example.domain.TrashItemNode
import com.example.domain.UserPreferences
import com.example.domain.ZipEntryInfo
import com.example.feature.files.FilePreviewUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ToolsUiState(
  val storageOverview: DeviceStorageOverview? = null,
  val recycleBinCount: Int = 0,
  val trashItems: List<TrashItemNode> = emptyList(),
  val lastFreedCacheBytes: Long? = null,
  val largeFilesMinBytes: Long = 10_485_760L,
  val largeFiles: List<FileNode> = emptyList(),
  val isScanningLargeFiles: Boolean = false,
  val duplicateGroups: List<DuplicateGroup> = emptyList(),
  val isScanningDuplicates: Boolean = false,
  val emptyFolders: List<FileNode> = emptyList(),
  val isScanningEmptyFolders: Boolean = false,
  val zipArchives: List<FileNode> = emptyList(),
  val galleryMedia: List<FileNode> = emptyList(),
  val vaultCandidateFiles: List<FileNode> = emptyList(),
  val inspectedArchive: FileNode? = null,
  val inspectedEntries: List<ZipEntryInfo> = emptyList(),
  val backupConfigs: List<BackupConfiguration> = emptyList(),
  val backupHistory: List<BackupHistoryItem> = emptyList(),
  val isRunningBackup: Boolean = false,
  val preferences: UserPreferences = UserPreferences(),
  val hasPinConfigured: Boolean = false,
  val isBiometricAvailable: Boolean = false,
  val feedbackMessage: String? = null,
  val previewState: FilePreviewUiState? = null,
)

class ToolsViewModel(
  private val storageRepository: StorageRepository,
  private val backupRepository: BackupRepository,
  private val preferencesRepository: PreferencesRepository,
  private val appSecurityManager: AppSecurityManager,
) : ViewModel() {

  private val lastFreedCache = MutableStateFlow<Long?>(null)
  private val largeMinBytesState = MutableStateFlow(10_485_760L)
  private val largeFilesState = MutableStateFlow<List<FileNode>>(emptyList())
  private val scanningLargeState = MutableStateFlow(false)
  private val duplicateGroupsState = MutableStateFlow<List<DuplicateGroup>>(emptyList())
  private val scanningDuplicatesState = MutableStateFlow(false)
  private val emptyFoldersState = MutableStateFlow<List<FileNode>>(emptyList())
  private val scanningEmptyState = MutableStateFlow(false)
  private val inspectedArchiveState = MutableStateFlow<Pair<FileNode, List<ZipEntryInfo>>?>(null)
  private val runningBackupState = MutableStateFlow(false)
  private val hasPinState = MutableStateFlow(appSecurityManager.hasPinConfigured())
  private val feedbackState = MutableStateFlow<String?>(null)
  private val previewUiState = MutableStateFlow<FilePreviewUiState?>(null)

  private val baseStorageFlow =
    combine(
      storageRepository.observeDeviceOverview(),
      storageRepository.observeRecycleBinCount(),
      storageRepository.observeTrashItems(),
      storageRepository.observeAllLocalFiles(),
      lastFreedCache,
    ) { overview, trashCount, trashItems, allFiles, freed ->
      StorageSlice(overview, trashCount, trashItems, allFiles, freed)
    }

  private val analysisFlow =
    combine(
      largeMinBytesState,
      largeFilesState,
      scanningLargeState,
      duplicateGroupsState,
      scanningDuplicatesState,
    ) { minBytes, large, scanLarge, dups, scanDups ->
      AnalysisSlice(minBytes, large, scanLarge, dups, scanDups)
    }

  private val extrasFlow =
    combine(
      emptyFoldersState,
      scanningEmptyState,
      inspectedArchiveState,
      backupRepository.observeConfigurations(),
      backupRepository.observeHistory(),
    ) { empty, scanEmpty, inspected, configs, history ->
      ExtrasSlice(empty, scanEmpty, inspected, configs, history)
    }

  private val securityFlow =
    combine(
      preferencesRepository.preferences,
      hasPinState,
      runningBackupState,
      feedbackState,
      previewUiState,
    ) { prefs, hasPin, runningBackup, feedback, preview ->
      SecuritySlice(prefs, hasPin, runningBackup, feedback, preview)
    }

  val uiState: StateFlow<ToolsUiState> =
    combine(baseStorageFlow, analysisFlow, extrasFlow, securityFlow) {
        storage,
        analysis,
        extras,
        security ->
        val localFiles = storage.allFiles.filter { !it.isDirectory && it.source != FileSource.TELEGRAM_CLOUD }
        val zips = localFiles.filter { it.extension.equals("zip", ignoreCase = true) }
        val media =
          localFiles
            .filter { it.category == FileCategory.IMAGES || it.category == FileCategory.VIDEOS }
            .sortedByDescending { it.lastModifiedMillis }
        val vaultCandidates =
          localFiles
            .sortedWith(
              compareByDescending<FileNode> { it.name.endsWith(".nxenc", ignoreCase = true) }
                .thenByDescending { it.lastModifiedMillis },
            )

        ToolsUiState(
          storageOverview = storage.overview,
          recycleBinCount = storage.trashCount,
          trashItems = storage.trashItems,
          lastFreedCacheBytes = storage.freed,
          largeFilesMinBytes = analysis.minBytes,
          largeFiles = analysis.large,
          isScanningLargeFiles = analysis.scanLarge,
          duplicateGroups = analysis.dups,
          isScanningDuplicates = analysis.scanDups,
          emptyFolders = extras.empty,
          isScanningEmptyFolders = extras.scanEmpty,
          zipArchives = zips,
          galleryMedia = media,
          vaultCandidateFiles = vaultCandidates,
          inspectedArchive = extras.inspected?.first,
          inspectedEntries = extras.inspected?.second.orEmpty(),
          backupConfigs = extras.configs,
          backupHistory = extras.history,
          isRunningBackup = security.runningBackup,
          preferences = security.prefs,
          hasPinConfigured = security.hasPin,
          isBiometricAvailable = appSecurityManager.isBiometricAvailable(),
          feedbackMessage = security.feedback,
          previewState = security.preview,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ToolsUiState(
          hasPinConfigured = appSecurityManager.hasPinConfigured(),
          isBiometricAvailable = appSecurityManager.isBiometricAvailable(),
        ),
      )

  fun clearFeedback() {
    feedbackState.value = null
  }

  fun clearAppCache() {
    viewModelScope.launch {
      val freed = storageRepository.clearAppCache()
      lastFreedCache.value = freed
    }
  }

  fun toggleShowHidden(enabled: Boolean) {
    viewModelScope.launch {
      preferencesRepository.setShowHiddenFiles(enabled)
    }
  }

  fun restoreTrashItem(itemId: String) {
    viewModelScope.launch { storageRepository.restoreTrashItem(itemId) }
  }

  fun deleteTrashItemForever(itemId: String) {
    viewModelScope.launch { storageRepository.deleteTrashItemForever(itemId) }
  }

  fun emptyTrash() {
    viewModelScope.launch { storageRepository.emptyTrash() }
  }

  // Phase 5: Large files, Duplicates, Empty folders
  fun scanLargeFiles(minBytes: Long = largeMinBytesState.value) {
    largeMinBytesState.value = minBytes
    viewModelScope.launch {
      scanningLargeState.value = true
      storageRepository
        .findLargeFiles(minBytes)
        .onSuccess { largeFilesState.value = it }
        .onFailure { feedbackState.value = it.message ?: "Scan failed" }
      scanningLargeState.value = false
    }
  }

  fun deleteFilesFromTools(items: List<FileNode>) {
    if (items.isEmpty()) return
    viewModelScope.launch {
      storageRepository
        .deleteItems(items, moveToTrash = true)
        .onSuccess { count ->
          feedbackState.value = "Removed $count item(s)"
          scanLargeFiles(largeMinBytesState.value)
        }
        .onFailure { feedbackState.value = it.message ?: "Delete failed" }
    }
  }

  fun scanDuplicates() {
    viewModelScope.launch {
      scanningDuplicatesState.value = true
      storageRepository
        .findDuplicateFiles()
        .onSuccess { duplicateGroupsState.value = it }
        .onFailure { feedbackState.value = it.message ?: "Duplicate scan failed" }
      scanningDuplicatesState.value = false
    }
  }

  fun cleanDuplicateExtras(group: DuplicateGroup) {
    val extras = group.files.drop(1)
    if (extras.isEmpty()) return
    viewModelScope.launch {
      storageRepository
        .deleteItems(extras, moveToTrash = true)
        .onSuccess { count ->
          feedbackState.value = "Removed $count duplicate copy(ies)"
          scanDuplicates()
        }
        .onFailure { feedbackState.value = it.message ?: "Cleanup failed" }
    }
  }

  fun scanEmptyFolders() {
    viewModelScope.launch {
      scanningEmptyState.value = true
      storageRepository
        .findEmptyFolders()
        .onSuccess { emptyFoldersState.value = it }
        .onFailure { feedbackState.value = it.message ?: "Folder scan failed" }
      scanningEmptyState.value = false
    }
  }

  fun deleteAllEmptyFolders() {
    val current = emptyFoldersState.value
    if (current.isEmpty()) return
    viewModelScope.launch {
      storageRepository
        .deleteItems(current, moveToTrash = false)
        .onSuccess { count ->
          feedbackState.value = "Removed $count empty folder(s)"
          scanEmptyFolders()
        }
        .onFailure { feedbackState.value = it.message ?: "Failed to remove empty folders" }
    }
  }

  // Phase 5: Archive Manager
  fun inspectArchive(file: FileNode) {
    viewModelScope.launch {
      storageRepository
        .inspectZipArchive(file)
        .onSuccess { entries -> inspectedArchiveState.value = file to entries }
        .onFailure { feedbackState.value = it.message ?: "Could not inspect archive" }
    }
  }

  fun clearInspectedArchive() {
    inspectedArchiveState.value = null
  }

  fun extractArchive(file: FileNode) {
    viewModelScope.launch {
      val folderName = file.name.substringBeforeLast('.').ifBlank { "extracted" }
      storageRepository
        .extractZipArchive(file, folderName)
        .onSuccess { folder ->
          feedbackState.value = "Extracted to ${folder.name}"
          inspectedArchiveState.value = null
        }
        .onFailure { feedbackState.value = it.message ?: "Extraction failed" }
    }
  }

  fun compressArchive(files: List<FileNode>, archiveName: String) {
    if (files.isEmpty()) return
    viewModelScope.launch {
      storageRepository
        .compressToZip(files, archiveName)
        .onSuccess { created -> feedbackState.value = "Created ${created.name}" }
        .onFailure { feedbackState.value = it.message ?: "Compression failed" }
    }
  }

  // Phase 4: Automatic Backup
  fun saveBackupConfig(
    folderUri: String,
    folderDisplayName: String,
    wifiOnly: Boolean,
    chargingOnly: Boolean,
    frequency: BackupFrequency,
    excludedExtensionsCsv: String,
  ) {
    viewModelScope.launch {
      backupRepository
        .saveConfiguration(
          folderUri = folderUri,
          folderDisplayName = folderDisplayName,
          wifiOnly = wifiOnly,
          chargingOnly = chargingOnly,
          frequency = frequency,
          excludedExtensionsCsv = excludedExtensionsCsv,
          maxConcurrentTransfers = 2,
        )
        .onSuccess { feedbackState.value = "Saved backup rule for ${it.folderDisplayName}" }
        .onFailure { feedbackState.value = it.message ?: "Could not save rule" }
    }
  }

  fun toggleBackupConfig(configId: String, enabled: Boolean) {
    viewModelScope.launch { backupRepository.setConfigurationEnabled(configId, enabled) }
  }

  fun deleteBackupConfig(configId: String) {
    viewModelScope.launch { backupRepository.deleteConfiguration(configId) }
  }

  fun runBackupNow(configId: String) {
    viewModelScope.launch {
      runningBackupState.value = true
      backupRepository
        .runBackupNow(configId)
        .onSuccess { item -> feedbackState.value = item.summary }
        .onFailure { feedbackState.value = it.message ?: "Backup run failed" }
      runningBackupState.value = false
    }
  }

  // Phase 7: App Lock & Encryption Vault
  fun savePin(pin: String) {
    val res = appSecurityManager.savePin(pin)
    res
      .onSuccess {
        hasPinState.value = true
        viewModelScope.launch { preferencesRepository.setAppLockEnabled(true) }
        feedbackState.value = "PIN configured & App Lock enabled"
      }
      .onFailure { feedbackState.value = it.message ?: "Invalid PIN" }
  }

  fun toggleAppLock(enabled: Boolean) {
    if (enabled && !appSecurityManager.hasPinConfigured()) {
      feedbackState.value = "Please set a 4–8 digit PIN first"
      return
    }
    viewModelScope.launch { preferencesRepository.setAppLockEnabled(enabled) }
  }

  fun toggleBiometric(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setBiometricUnlockEnabled(enabled) }
  }

  fun encryptFile(file: FileNode, passphrase: CharArray) {
    viewModelScope.launch {
      storageRepository
        .encryptFileWithPassphrase(file, passphrase)
        .onSuccess { out -> feedbackState.value = "Encrypted to ${out.name}" }
        .onFailure { feedbackState.value = it.message ?: "Encryption failed" }
    }
  }

  fun decryptFile(file: FileNode, passphrase: CharArray) {
    viewModelScope.launch {
      storageRepository
        .decryptFileWithPassphrase(file, passphrase)
        .onSuccess { out -> feedbackState.value = "Decrypted to ${out.name}" }
        .onFailure { feedbackState.value = it.message ?: "Decryption failed" }
    }
  }

  // Preview helper for Large Files & Smart Gallery
  fun openPreview(file: FileNode) {
    if (file.isDirectory) return
    val isText = isTextPreviewable(file)
    previewUiState.value = FilePreviewUiState(file = file, isLoadingText = isText)
    if (isText) {
      viewModelScope.launch {
        val text = storageRepository.readTextPreview(file).getOrElse { it.message.orEmpty() }
        previewUiState.update { current ->
          if (current?.file?.id == file.id) current.copy(textContent = text, isLoadingText = false)
          else current
        }
      }
    }
  }

  fun dismissPreview() {
    previewUiState.value = null
  }

  private data class StorageSlice(
    val overview: DeviceStorageOverview,
    val trashCount: Int,
    val trashItems: List<TrashItemNode>,
    val allFiles: List<FileNode>,
    val freed: Long?,
  )

  private data class AnalysisSlice(
    val minBytes: Long,
    val large: List<FileNode>,
    val scanLarge: Boolean,
    val dups: List<DuplicateGroup>,
    val scanDups: Boolean,
  )

  private data class ExtrasSlice(
    val empty: List<FileNode>,
    val scanEmpty: Boolean,
    val inspected: Pair<FileNode, List<ZipEntryInfo>>?,
    val configs: List<BackupConfiguration>,
    val history: List<BackupHistoryItem>,
  )

  private data class SecuritySlice(
    val prefs: UserPreferences,
    val hasPin: Boolean,
    val runningBackup: Boolean,
    val feedback: String?,
    val preview: FilePreviewUiState?,
  )

  class Factory(
    private val storageRepository: StorageRepository,
    private val backupRepository: BackupRepository,
    private val preferencesRepository: PreferencesRepository,
    private val appSecurityManager: AppSecurityManager,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      ToolsViewModel(
        storageRepository = storageRepository,
        backupRepository = backupRepository,
        preferencesRepository = preferencesRepository,
        appSecurityManager = appSecurityManager,
      ) as T
  }
}
