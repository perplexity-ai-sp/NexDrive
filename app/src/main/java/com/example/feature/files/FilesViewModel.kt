package com.example.feature.files

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.designsystem.isTextPreviewable
import com.example.domain.BreadcrumbNode
import com.example.domain.CloudRepository
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.PreferencesRepository
import com.example.domain.SafRootInfo
import com.example.domain.SortDirection
import com.example.domain.SortField
import com.example.domain.StorageRepository
import com.example.domain.UserPreferences
import com.example.domain.ViewLayoutMode
import com.nexdrive.telegram.tdlib.TdLogicalDriveType
import com.nexdrive.telegram.tdlib.TdOperationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TransferOperationMode {
  COPY,
  MOVE,
}

data class DestinationPickerState(
  val mode: TransferOperationMode,
  val items: List<FileNode>,
  val breadcrumbs: List<BreadcrumbNode>,
  val subfolders: List<FileNode>,
  val isLoading: Boolean = false,
)

data class FilePreviewUiState(
  val file: FileNode,
  val textContent: String? = null,
  val isLoadingText: Boolean = false,
)

data class FilesUiState(
  val isLoading: Boolean = true,
  val errorMessage: String? = null,
  val isPermissionDenied: Boolean = false,
  val safRoots: List<SafRootInfo> = emptyList(),
  val activeRootUri: String? = null,
  val breadcrumbs: List<BreadcrumbNode> = emptyList(),
  val items: List<FileNode> = emptyList(),
  val selectedIds: Set<String> = emptySet(),
  val selectedCategory: FileCategory? = null,
  val searchQuery: String = "",
  val viewMode: ViewLayoutMode = ViewLayoutMode.LIST,
  val showHidden: Boolean = false,
  val sortField: SortField = SortField.NAME,
  val sortDirection: SortDirection = SortDirection.ASC,
  val destinationPicker: DestinationPickerState? = null,
  val sha256Cache: Map<String, String> = emptyMap(),
  val operationBanner: String? = null,
  val previewState: FilePreviewUiState? = null,
) {
  val isSelectionMode: Boolean
    get() = selectedIds.isNotEmpty()

  val selectedItems: List<FileNode>
    get() = items.filter { it.id in selectedIds }
}

class FilesViewModel(
  private val storageRepository: StorageRepository,
  private val preferencesRepository: PreferencesRepository,
  private val cloudRepository: CloudRepository,
) : ViewModel() {

  private val rawItems = MutableStateFlow<List<FileNode>>(emptyList())
  private val loadingState = MutableStateFlow(true)
  private val errorState = MutableStateFlow<String?>(null)
  private val permissionDeniedState = MutableStateFlow(false)
  private val activeRootState = MutableStateFlow<String?>(null)
  private val breadcrumbsState = MutableStateFlow<List<BreadcrumbNode>>(emptyList())
  private val categoryFilterState = MutableStateFlow<FileCategory?>(null)
  private val searchQueryState = MutableStateFlow("")
  private val selectedIdsState = MutableStateFlow<Set<String>>(emptySet())
  private val destinationPickerState = MutableStateFlow<DestinationPickerState?>(null)
  private val sha256CacheState = MutableStateFlow<Map<String, String>>(emptyMap())
  private val operationBannerState = MutableStateFlow<String?>(null)
  private val previewUiState = MutableStateFlow<FilePreviewUiState?>(null)

  private val _uiState = MutableStateFlow(FilesUiState())
  val uiState: StateFlow<FilesUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      val baseFlow =
        combine(
          preferencesRepository.preferences,
          preferencesRepository.safRoots,
          rawItems,
          loadingState,
          errorState,
        ) { prefs, roots, items, loading, error ->
          BaseSlice(prefs, roots, items, loading, error)
        }
      val filterFlow =
        combine(
          permissionDeniedState,
          activeRootState,
          breadcrumbsState,
          categoryFilterState,
          searchQueryState,
        ) { permDenied, activeRoot, crumbs, catFilter, query ->
          FilterSlice(permDenied, activeRoot, crumbs, catFilter, query)
        }
      val actionFlow =
        combine(
          selectedIdsState,
          destinationPickerState,
          sha256CacheState,
          operationBannerState,
          previewUiState,
        ) { selectedIds, picker, shaCache, banner, preview ->
          ActionSlice(selectedIds, picker, shaCache, banner, preview)
        }

      combine(baseFlow, filterFlow, actionFlow) { base, filter, action ->
        val filtered =
          base.items
            .filter { node ->
              (filter.catFilter == null || node.isDirectory || node.category == filter.catFilter) &&
                (filter.query.isBlank() || node.name.contains(filter.query.trim(), ignoreCase = true))
            }
            .sortedWith(buildComparator(base.prefs.sortField, base.prefs.sortDirection))

        FilesUiState(
          isLoading = base.loading,
          errorMessage = base.error,
          isPermissionDenied = filter.permDenied,
          safRoots = base.roots,
          activeRootUri = filter.activeRoot,
          breadcrumbs = filter.crumbs,
          items = filtered,
          selectedIds = action.selectedIds,
          selectedCategory = filter.catFilter,
          searchQuery = filter.query,
          viewMode = base.prefs.defaultViewMode,
          showHidden = base.prefs.showHiddenFiles,
          sortField = base.prefs.sortField,
          sortDirection = base.prefs.sortDirection,
          destinationPicker = action.picker,
          sha256Cache = action.shaCache,
          operationBanner = action.banner,
          previewState = action.preview,
        )
      }
        .flowOn(Dispatchers.Default)
        .collect { _uiState.value = it }
    }
    loadDirectory(null, rootLabel = "Workspace")
  }

  fun applyCategoryFilter(category: FileCategory?) {
    categoryFilterState.value = category
  }

  fun updateSearchQuery(query: String) {
    searchQueryState.value = query
  }

  fun toggleSelection(fileId: String) {
    selectedIdsState.update { current ->
      if (fileId in current) current - fileId else current + fileId
    }
  }

  fun selectAll() {
    selectedIdsState.value = _uiState.value.items.map { it.id }.toSet()
  }

  fun clearSelection() {
    selectedIdsState.value = emptySet()
  }

  fun dismissBanner() {
    operationBannerState.value = null
  }

  fun toggleViewMode() {
    viewModelScope.launch {
      val next =
        if (_uiState.value.viewMode == ViewLayoutMode.LIST) ViewLayoutMode.GRID
        else ViewLayoutMode.LIST
      preferencesRepository.setDefaultViewMode(next)
    }
  }

  fun toggleShowHidden() {
    viewModelScope.launch {
      val next = !_uiState.value.showHidden
      preferencesRepository.setShowHiddenFiles(next)
      reloadCurrentDirectory(next)
    }
  }

  fun setSort(field: SortField) {
    viewModelScope.launch {
      val currentField = _uiState.value.sortField
      val nextDirection =
        if (currentField == field && _uiState.value.sortDirection == SortDirection.ASC) {
          SortDirection.DESC
        } else {
          SortDirection.ASC
        }
      preferencesRepository.setSort(field, nextDirection)
    }
  }

  fun selectSafRoot(root: SafRootInfo) {
    clearSelection()
    activeRootState.value = root.uriString
    breadcrumbsState.value = listOf(BreadcrumbNode(root.displayName, root.uriString))
    loadDirectory(root.uriString, resetCrumbs = false)
  }

  fun selectWorkspace(label: String) {
    clearSelection()
    activeRootState.value = null
    breadcrumbsState.value = listOf(BreadcrumbNode(label, ""))
    loadDirectory(null, resetCrumbs = false)
  }

  fun openDownloadsFolder(workspaceLabel: String, downloadsLabel: String, downloadsPath: String) {
    clearSelection()
    activeRootState.value = null
    java.io.File(downloadsPath).mkdirs()
    breadcrumbsState.value =
      listOf(
        BreadcrumbNode(workspaceLabel, ""),
        BreadcrumbNode(downloadsLabel, downloadsPath),
      )
    loadDirectory(downloadsPath, resetCrumbs = false)
  }

  fun openFolder(folder: FileNode) {
    clearSelection()
    val updated = breadcrumbsState.value + BreadcrumbNode(folder.name, folder.uriOrPath)
    breadcrumbsState.value = updated
    loadDirectory(folder.uriOrPath, resetCrumbs = false)
  }

  fun navigateBreadcrumb(index: Int) {
    val current = breadcrumbsState.value
    if (index !in current.indices) return
    clearSelection()
    val target = current[index]
    breadcrumbsState.value = current.take(index + 1)
    loadDirectory(target.uriOrPath.ifBlank { null }, resetCrumbs = false)
  }

  fun navigateUp(): Boolean {
    if (selectedIdsState.value.isNotEmpty()) {
      clearSelection()
      return true
    }
    val current = breadcrumbsState.value
    if (current.size <= 1) return false
    navigateBreadcrumb(current.lastIndex - 1)
    return true
  }

  fun registerSafRoot(uri: Uri, displayName: String) {
    viewModelScope.launch {
      val root =
        SafRootInfo(
          uriString = uri.toString(),
          displayName = displayName,
          addedAtMillis = System.currentTimeMillis(),
        )
      preferencesRepository.addSafRoot(root)
      selectSafRoot(root)
      storageRepository.refreshStorageIndex()
    }
  }

  fun createFolder(name: String) {
    viewModelScope.launch {
      val currentPath = breadcrumbsState.value.lastOrNull()?.uriOrPath?.ifBlank { null }
      val result = storageRepository.createFolder(currentPath, name)
      if (result.isSuccess) {
        reloadCurrentDirectory(_uiState.value.showHidden)
      } else {
        errorState.value = result.exceptionOrNull()?.message ?: "Failed to create folder"
      }
    }
  }

  fun createFile(fileName: String, content: String = "") {
    viewModelScope.launch {
      val currentPath = breadcrumbsState.value.lastOrNull()?.uriOrPath?.ifBlank { null }
      val result = storageRepository.createFile(currentPath, fileName, content)
      result
        .onSuccess { created ->
          operationBannerState.value = "Created ${created.name}"
          reloadCurrentDirectory(_uiState.value.showHidden)
        }
        .onFailure { err -> errorState.value = err.message ?: "Failed to create file" }
    }
  }

  fun renameItem(file: FileNode, newName: String) {
    viewModelScope.launch {
      storageRepository
        .renameItem(file, newName)
        .onSuccess { renamed ->
          operationBannerState.value = "Renamed to ${renamed.name}"
          reloadCurrentDirectory(_uiState.value.showHidden)
        }
        .onFailure { err -> errorState.value = err.message ?: "Failed to rename item" }
    }
  }

  fun openDestinationPicker(mode: TransferOperationMode, items: List<FileNode>, workspaceLabel: String) {
    if (items.isEmpty()) return
    val initialCrumbs = listOf(BreadcrumbNode(workspaceLabel, ""))
    destinationPickerState.value =
      DestinationPickerState(
        mode = mode,
        items = items,
        breadcrumbs = initialCrumbs,
        subfolders = emptyList(),
        isLoading = true,
      )
    loadPickerDirectory(null)
  }

  fun selectPickerRoot(uriOrPath: String?, label: String) {
    val current = destinationPickerState.value ?: return
    destinationPickerState.value =
      current.copy(breadcrumbs = listOf(BreadcrumbNode(label, uriOrPath.orEmpty())), isLoading = true)
    loadPickerDirectory(uriOrPath)
  }

  fun enterPickerFolder(folder: FileNode) {
    val current = destinationPickerState.value ?: return
    destinationPickerState.value =
      current.copy(
        breadcrumbs = current.breadcrumbs + BreadcrumbNode(folder.name, folder.uriOrPath),
        isLoading = true,
      )
    loadPickerDirectory(folder.uriOrPath)
  }

  fun navigatePickerBreadcrumb(index: Int) {
    val current = destinationPickerState.value ?: return
    if (index !in current.breadcrumbs.indices) return
    val target = current.breadcrumbs[index]
    destinationPickerState.value =
      current.copy(breadcrumbs = current.breadcrumbs.take(index + 1), isLoading = true)
    loadPickerDirectory(target.uriOrPath.ifBlank { null })
  }

  fun dismissDestinationPicker() {
    destinationPickerState.value = null
  }

  fun confirmDestinationOperation() {
    val picker = destinationPickerState.value ?: return
    val destPath = picker.breadcrumbs.lastOrNull()?.uriOrPath?.ifBlank { null }
    destinationPickerState.value = null
    viewModelScope.launch {
      val result =
        if (picker.mode == TransferOperationMode.COPY) {
          storageRepository.copyItems(picker.items, destPath)
        } else {
          storageRepository.moveItems(picker.items, destPath)
        }
      result
        .onSuccess { count ->
          clearSelection()
          val verb = if (picker.mode == TransferOperationMode.COPY) "Copied" else "Moved"
          operationBannerState.value = "$verb $count item(s)"
          reloadCurrentDirectory(_uiState.value.showHidden)
        }
        .onFailure { err -> errorState.value = err.message ?: "Operation failed" }
    }
  }

  fun deleteItems(items: List<FileNode>, moveToTrash: Boolean) {
    if (items.isEmpty()) return
    viewModelScope.launch {
      storageRepository
        .deleteItems(items, moveToTrash)
        .onSuccess { count ->
          clearSelection()
          operationBannerState.value = "Deleted $count item(s)"
          reloadCurrentDirectory(_uiState.value.showHidden)
        }
        .onFailure { err -> errorState.value = err.message ?: "Delete failed" }
    }
  }

  fun computeSha256(file: FileNode) {
    viewModelScope.launch {
      storageRepository.computeSha256(file).onSuccess { hash ->
        sha256CacheState.update { it + (file.id to hash) }
      }
    }
  }

  fun importMedia(uri: Uri) {
    viewModelScope.launch {
      val currentPath = breadcrumbsState.value.lastOrNull()?.uriOrPath?.ifBlank { null }
      val result = storageRepository.importMediaUri(currentPath, uri)
      if (result.isSuccess) {
        reloadCurrentDirectory(_uiState.value.showHidden)
      } else {
        errorState.value = result.exceptionOrNull()?.message ?: "Failed to import media"
      }
    }
  }

  fun onFileOpened(file: FileNode) {
    viewModelScope.launch { storageRepository.recordRecentAccess(file) }
  }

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

  fun uploadToCloud(items: List<FileNode>) {
    val files = items.filter { !it.isDirectory }
    if (files.isEmpty()) return
    viewModelScope.launch {
      val prefs = preferencesRepository.preferences.first()
      val activeDrive = prefs.activeCloudDrive
      val targetFolder =
        if (activeDrive == TdLogicalDriveType.PRIVATE_CHANNEL) "root_channel"
        else "root"
      var queued = 0
      var lastFailure: String? = null
      for (file in files) {
        when (val res = cloudRepository.queueUploadToCloud(file, targetFolder, activeDrive)) {
          is TdOperationResult.Success -> queued++
          is TdOperationResult.Failure -> lastFailure = res.message
        }
      }
      clearSelection()
      operationBannerState.value =
        if (queued > 0) "Queued $queued upload(s) in Telegram Cloud"
        else lastFailure ?: "Upload requires TDLib sign-in in Cloud"
    }
  }

  fun compressToZip(items: List<FileNode>, archiveName: String) {
    if (items.isEmpty()) return
    viewModelScope.launch {
      storageRepository
        .compressToZip(items, archiveName)
        .onSuccess { created ->
          clearSelection()
          operationBannerState.value = "Created archive ${created.name}"
          reloadCurrentDirectory(_uiState.value.showHidden)
        }
        .onFailure { err -> errorState.value = err.message ?: "ZIP creation failed" }
    }
  }

  fun encryptFile(file: FileNode, passphrase: CharArray) {
    viewModelScope.launch {
      storageRepository
        .encryptFileWithPassphrase(file, passphrase)
        .onSuccess { encrypted ->
          operationBannerState.value = "Encrypted to ${encrypted.name}"
          reloadCurrentDirectory(_uiState.value.showHidden)
        }
        .onFailure { err -> errorState.value = err.message ?: "Encryption failed" }
    }
  }

  fun decryptFile(file: FileNode, passphrase: CharArray) {
    viewModelScope.launch {
      storageRepository
        .decryptFileWithPassphrase(file, passphrase)
        .onSuccess { decrypted ->
          operationBannerState.value = "Decrypted to ${decrypted.name}"
          reloadCurrentDirectory(_uiState.value.showHidden)
        }
        .onFailure { err -> errorState.value = err.message ?: "Incorrect passphrase or invalid file" }
    }
  }

  fun toggleFavorite(file: FileNode) {
    viewModelScope.launch {
      storageRepository.toggleFavorite(file)
      rawItems.update { list ->
        list.map { if (it.id == file.id) it.copy(isFavorite = !it.isFavorite) else it }
      }
    }
  }

  fun reloadCurrentDirectory(showHidden: Boolean = _uiState.value.showHidden) {
    val currentPath = breadcrumbsState.value.lastOrNull()?.uriOrPath?.ifBlank { null }
    loadDirectory(currentPath, resetCrumbs = false, showHiddenOverride = showHidden)
  }

  private fun loadPickerDirectory(uriOrPath: String?) {
    viewModelScope.launch {
      val res = storageRepository.listDirectory(uriOrPath, showHidden = false)
      val folders = res.getOrDefault(emptyList()).filter { it.isDirectory }
      destinationPickerState.update { current ->
        current?.copy(subfolders = folders, isLoading = false)
      }
    }
  }

  private fun loadDirectory(
    uriOrPath: String?,
    rootLabel: String = "Workspace",
    resetCrumbs: Boolean = true,
    showHiddenOverride: Boolean? = null,
  ) {
    if (resetCrumbs) {
      breadcrumbsState.value = listOf(BreadcrumbNode(rootLabel, uriOrPath.orEmpty()))
    }
    viewModelScope.launch {
      loadingState.value = true
      errorState.value = null
      permissionDeniedState.value = false
      val showHidden = showHiddenOverride ?: _uiState.value.showHidden
      val result = storageRepository.listDirectory(uriOrPath, showHidden)
      loadingState.value = false
      result
        .onSuccess { list -> rawItems.value = list }
        .onFailure { err ->
          val msg = err.message.orEmpty()
          if (msg.contains("Permission", ignoreCase = true)) {
            permissionDeniedState.value = true
          } else {
            errorState.value = msg.ifBlank { "Unable to read folder" }
          }
        }
    }
  }

  private fun buildComparator(field: SortField, direction: SortDirection): Comparator<FileNode> {
    return Comparator { a, b ->
      if (a.isDirectory != b.isDirectory) {
        return@Comparator if (a.isDirectory) -1 else 1
      }
      val base =
        when (field) {
          SortField.NAME -> a.name.lowercase().compareTo(b.name.lowercase())
          SortField.DATE -> a.lastModifiedMillis.compareTo(b.lastModifiedMillis)
          SortField.SIZE -> a.sizeBytes.compareTo(b.sizeBytes)
          SortField.TYPE ->
            compareValuesBy(a, b, { it.category.name }, { it.extension.lowercase() }, { it.name.lowercase() })
        }
      if (direction == SortDirection.ASC) base else -base
    }
  }

  private data class BaseSlice(
    val prefs: UserPreferences,
    val roots: List<SafRootInfo>,
    val items: List<FileNode>,
    val loading: Boolean,
    val error: String?,
  )

  private data class FilterSlice(
    val permDenied: Boolean,
    val activeRoot: String?,
    val crumbs: List<BreadcrumbNode>,
    val catFilter: FileCategory?,
    val query: String,
  )

  private data class ActionSlice(
    val selectedIds: Set<String>,
    val picker: DestinationPickerState?,
    val shaCache: Map<String, String>,
    val banner: String?,
    val preview: FilePreviewUiState?,
  )

  class Factory(
    private val storageRepository: StorageRepository,
    private val preferencesRepository: PreferencesRepository,
    private val cloudRepository: CloudRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      FilesViewModel(storageRepository, preferencesRepository, cloudRepository) as T
  }
}
